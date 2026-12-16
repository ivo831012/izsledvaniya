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
)

object Scan {
    /** Сканира баркод с екрана на Google (без разрешение за камерата). */
    suspend fun barcode(ctx: Context): String? = runCatching {
        val opts = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_CODE_128, Barcode.FORMAT_QR_CODE)
            .build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan().await().rawValue
    }.getOrNull()

    /** Разчита GS1 кода от опаковката: (01) GTIN, (17) срок ГГММДД. */
    fun gs1(raw: String): Found {
        val s = raw.removePrefix("]d2").removePrefix("]C1").removePrefix("]Q3")
        if (s.all { it.isDigit() } && (s.length == 13 || s.length == 8)) return Found(gtin = s, source = "баркод")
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
                "01" -> { i += 2; gtin = field(14) }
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

    /** Чете текста от снимката и предлага име и срок. */
    suspend fun photo(ctx: Context, uri: Uri, id: Long): Found = withContext(Dispatchers.IO) {
        val saved = savePhoto(ctx, uri, id)
        val text = runCatching {
            val img = InputImage.fromFilePath(ctx, uri)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(img).await()
        }.getOrNull()
        if (text == null) return@withContext Found(photo = saved, source = "снимка")
        val lines = text.textBlocks.flatMap { it.lines }
        val (y, m) = expiry(text.text)
        val name = lines
            .filter { l -> l.text.count { it.isLetter() } >= 4 && !Regex("(?i)exp|lot|годен|партида|mg|мг|ml|мл|\\d{2}/\\d{2}").containsMatchIn(l.text) }
            .maxByOrNull { (it.boundingBox?.height() ?: 0) * 10 + it.text.length }
            ?.text?.trim()?.let { pretty(it) } ?: ""
        Found(name = name, expY = y, expM = m, photo = saved, source = "снимка", strength = strength(text.text), kind = kindOf(text.text), text = text.text)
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
