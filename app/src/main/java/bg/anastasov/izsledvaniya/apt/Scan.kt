package bg.anastasov.izsledvaniya.apt

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** Какво сме разпознали от кутията. */
data class Found(
    val name: String = "",
    val expY: Int = 0,
    val expM: Int = 0,
    val gtin: String = "",
    val photo: String = "",
    val source: String = "",
    val strength: String = "",
    val kind: MedKind? = null,
    val text: String = "",
) {
    fun hasExp() = expY > 0 && expM in 1..12
}

object Scan {
    /** Сканира баркод с екрана на Google (без разрешение за камерата). */
    suspend fun barcode(ctx: Context): String? = runCatching {
        val opts = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_CODE_128, Barcode.FORMAT_QR_CODE)
            .build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan().await().rawValue
    }.getOrNull()

    /** Като [barcode], но казва и защо не е станало: null = отказ от потребителя, "err" = скенерът не работи. */
    suspend fun barcodeOrError(ctx: Context): Pair<String?, Boolean> = try {
        val opts = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_CODE_128, Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan().await().rawValue to false
    } catch (e: Exception) {
        // Отказ (назад) идва като CANCELED – тогава не е грешка.
        null to !(e.message ?: "").contains("cancel", true)
    }

    /** Разчита GS1 кода от опаковката: (01) GTIN, (17) срок ГГММДД. */
    fun gs1(raw: String): Found {
        val s = raw.removePrefix("]d2").removePrefix("]C1").removePrefix("]Q3")
        if (s.all { it.isDigit() } && (s.length == 13 || s.length == 8)) return Found(gtin = s, source = "баркод")
        // UPC-A (12 цифри) = EAN-13 с 0 отпред; GTIN-14 с 0 отпред = EAN-13.
        if (s.all { it.isDigit() } && s.length == 12) return Found(gtin = "0$s", source = "баркод")
        if (s.all { it.isDigit() } && s.length == 14) return Found(gtin = if (s.startsWith("0")) s.drop(1) else s, source = "баркод")
        var i = 0
        var gtin = ""; var y = 0; var m = 0
        val gs = '\u001d'
        fun field(len: Int?): String {
            val start = i
            if (len != null) { i = minOf(s.length, i + len); return s.substring(start, i) }
            val end = s.indexOf(gs, i).let { if (it < 0) s.length else it }
            i = end; return s.substring(start, end)
        }
        var guard = 0
        while (i < s.length && guard++ < 20) {
            if (s[i] == gs) { i++; continue }
            if (i + 2 > s.length) break
            when (s.substring(i, i + 2)) {
                "01" -> { i += 2; gtin = field(14).let { g -> if (g.length == 14 && g.startsWith("0")) g.drop(1) else g } }
                "17", "15", "16" -> { i += 2; val d = field(6); if (d.length == 6) { y = 2000 + d.substring(0, 2).toInt(); m = d.substring(2, 4).toInt() } }
                "10", "21" -> { i += 2; field(null) }
                else -> {
                    // 240, 710 и други: до разделителя
                    i += 2; field(null)
                }
            }
        }
        return Found(gtin = gtin.trimStart('0').ifEmpty { gtin }, expY = y, expM = if (m in 1..12) m else 0, source = "баркод")
    }

    /** Чете кутията: текст на кирилица и латиница, баркод/DataMatrix от самата снимка; предлага име, срок и сила. */
    suspend fun photo(ctx: Context, uri: Uri, id: Long): Found = withContext(Dispatchers.IO) {
        val saved = savePhoto(ctx, uri, id)
        val ml = runCatching {
            val img = InputImage.fromFilePath(ctx, uri)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(img).await()
        }.getOrNull()
        val tessLines = runCatching { bg.anastasov.izsledvaniya.data.Reader.boxLines(ctx, uri) }.getOrDefault(emptyList())
        val tess = tessLines.joinToString("\n") { it.first }
        val codes = runCatching { bg.anastasov.izsledvaniya.data.Reader.barcodes(ctx, uri) }.getOrDefault(emptyList())
        val code = codes.map { gs1(it) }.firstOrNull { it.gtin.isNotEmpty() }
        val all = tess + "\n" + (ml?.text ?: "")
        val (y0, m0) = expiry(all)
        val y = if (y0 > 0) y0 else code?.expY ?: 0
        val m = if (y0 > 0) m0 else code?.expM ?: 0

        val skip = Regex("(?i)exp|lot|годен|партида|mg|мг|ml|мл|таблетк|капсул|филмиран|перорал|опаковк|съдържа|tablet|capsul|film|\\d{2}/\\d{2}|www|http|рецепт|лекарствен продукт")
        fun cyr(t: String) = t.count { it in 'а'..'я' || it in 'А'..'Я' }
        // Кирилица (Tesseract): най-едрият смислен надпис е името.
        val tessName = tessLines.withIndex()
            .filter { (_, p) -> val l = p.first; l.count { it.isLetter() } >= 4 && !skip.containsMatchIn(l) && l.count { it.isLetter() } >= l.length * 0.6 }
            .maxByOrNull { (i, p) ->
                val letters = p.first.filter { it.isLetter() }
                val caps = letters.count { it.isUpperCase() }.toDouble() / letters.length.coerceAtLeast(1)
                p.second * 2.0 + letters.length.coerceAtMost(16) + (if (caps > 0.7) 8 else 0) - i * 0.5
            }?.value?.first ?: ""
        // Латиница (ML Kit): най-едрият надпис.
        val mlName = ml?.textBlocks?.flatMap { it.lines }
            ?.filter { l -> l.text.count { it.isLetter() } >= 4 && !skip.containsMatchIn(l.text) }
            ?.maxByOrNull { (it.boundingBox?.height() ?: 0) * 10 + it.text.length }?.text?.trim() ?: ""
        var name = when {
            cyr(tessName) >= 3 -> tessName
            mlName.isNotEmpty() -> mlName
            else -> tessName
        }.let { pretty(it) }
        // Ако справочникът познава нещо в текста, а името е празно – вземи неговото.
        val probe = Med(0, all)
        val base = MedInfo.local(ctx, probe)
        if (name.isBlank() && base != null && base.id != "homeo") name = base.title
        Found(
            name = name, expY = y, expM = m, photo = saved, source = "снимка",
            gtin = code?.gtin ?: "", strength = strength(all), kind = kindOf(all), text = all
        )
    }

    /** Силата от кутията: „2000 IU“, „500 mg“, „C30“. */
    fun strength(t: String): String {
        Regex("(?i)(?<![\\p{L}\\d])(\\d+(?:[.,]\\d+)?)\\s*(IU|МЕ|ME|mg|мг|mcg|µg|μg|мкг|g|г)(?![\\p{L}])").find(t)?.let {
            val u = when (it.groupValues[2].lowercase()) { "iu", "ме", "me" -> "IU"; "mg", "мг" -> "мг"; "mcg", "µg", "μg", "мкг" -> "мкг"; else -> "г" }
            return "${it.groupValues[1]} $u"
        }
        Regex("(?<![\\p{L}\\d])(\\d{1,3})\\s*(CH|DH|C|D)(?![\\p{L}\\d])").find(t)?.let { return "${it.groupValues[1]} ${it.groupValues[2]}" }
        return ""
    }

    /** Добавка или хомеопатия по надписите на кутията. */
    fun kindOf(t: String): MedKind? {
        val l = t.lowercase()
        return when {
            Regex("хомеопат|homeopath|boiron|буаронс|гранули|\\b\\d{1,3}\\s?ch\\b").containsMatchIn(l) -> MedKind.HOMEO
            Regex("хранителна добавка|food supplement|dietary supplement|nahrungsergänzung|добавка").containsMatchIn(l) -> MedKind.SUPP
            else -> null
        }
    }

    private fun pretty(s: String): String {
        val t = s.replace(Regex("[®™©]"), "").trim()
        return if (t == t.uppercase()) t.lowercase().replaceFirstChar { it.uppercase() } else t
    }

    /** Намира срок като 03/2028, 03.28, 2028-03, EXP 03 2028. */
    fun expiry(text: String): Pair<Int, Int> {
        val now = LocalDate.now().year
        val cands = mutableListOf<Pair<Int, Int>>()
        Regex("(?<!\\d)(0?[1-9]|1[0-2])\\s*[./\\-\\s]\\s*(20\\d{2})(?!\\d)").findAll(text).forEach { cands += it.groupValues[2].toInt() to it.groupValues[1].toInt() }
        Regex("(?<!\\d)(20\\d{2})\\s*[./\\-]\\s*(0?[1-9]|1[0-2])(?!\\d)").findAll(text).forEach { cands += it.groupValues[1].toInt() to it.groupValues[2].toInt() }
        Regex("(?i)(?:exp|годен|г\\.\\s*до|до)[^0-9]{0,8}(0?[1-9]|1[0-2])\\s*[./\\-]\\s*(\\d{2})(?!\\d)").findAll(text).forEach { cands += (2000 + it.groupValues[2].toInt()) to it.groupValues[1].toInt() }
        return cands.filter { it.first in (now - 3)..(now + 10) }.maxByOrNull { it.first * 12 + it.second } ?: (0 to 0)
    }

    /** Пази малко копие на снимката в паметта на приложението. */
    fun savePhoto(ctx: Context, uri: Uri, id: Long): String = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1400) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: return@runCatching ""
        val rot = ctx.contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val out = if (rot != 0f) Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true) else bmp
        val f = File(AptStore.photoDir(ctx), "$id.jpg")
        f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        f.absolutePath
    }.getOrDefault("")
}
