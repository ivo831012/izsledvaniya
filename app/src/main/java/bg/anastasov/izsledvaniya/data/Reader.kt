package bg.anastasov.izsledvaniya.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** Turns photos and PDFs into plain text, all on the phone. */
object Reader {
    private fun tessDir(ctx: Context): File {
        val dir = File(ctx.filesDir, "ocr")
        val td = File(dir, "tessdata").apply { mkdirs() }
        for (lang in listOf("bul", "eng")) {
            val f = File(td, "$lang.traineddata")
            if (!f.exists() || f.length() == 0L) {
                ctx.assets.open("tessdata/$lang.traineddata").use { inp -> f.outputStream().use { inp.copyTo(it) } }
            }
        }
        return dir
    }

    /** Loads a photo upright, at a size OCR likes, in high-contrast grey. */
    fun loadBitmap(ctx: Context, uri: Uri, maxSide: Int = 2400): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / sample > maxSide * 2) sample *= 2
        val raw = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rot = ctx.contentResolver.openInputStream(uri)?.use { rotationOf(it) } ?: 0
        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(rot.toFloat()) }
        val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        val grey = Bitmap.createBitmap(upright.width, upright.height, Bitmap.Config.ARGB_8888)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.35f; val t = (1f - contrast) * 128f
        cm.postConcat(ColorMatrix(floatArrayOf(contrast, 0f, 0f, 0f, t, 0f, contrast, 0f, 0f, t, 0f, 0f, contrast, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        Canvas(grey).drawBitmap(upright, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        grey
    }.getOrNull()

    private fun rotationOf(s: InputStream): Int = runCatching {
        when (ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    /** Един бърз прочит (кирилица + латиница) – за кутии на лекарства, по редове. */
    suspend fun ocrPlain(ctx: Context, uri: Uri): String = boxLines(ctx, uri).joinToString("\n") { it.first }

    /**
     * Кутия на лекарство: редовете с височината на буквите (едрият надпис е името).
     * Ако изправена не се чете нищо смислено – опитва завъртяна на 90° и 270°.
     */
    suspend fun boxLines(ctx: Context, uri: Uri): List<Pair<String, Int>> = withContext(Dispatchers.Default) {
        val bmp = loadBitmap(ctx, uri, 1800) ?: return@withContext emptyList()
        val api = TessBaseAPI()
        try {
            if (!api.init(tessDir(ctx).absolutePath, "bul+eng")) return@withContext emptyList()
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            fun read(b: Bitmap): List<Pair<String, Int>> {
                api.setImage(b); api.getUTF8Text()
                val out = ArrayList<Pair<String, Int>>()
                val it = api.resultIterator ?: return out
                it.begin()
                do {
                    val t = it.getUTF8Text(com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)?.trim().orEmpty()
                    val r = it.getBoundingRect(com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                    val conf = it.confidence(com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                    if (t.isNotEmpty() && conf > 40) out += t to (r?.height() ?: 0)
                } while (it.next(com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE))
                it.delete()
                return out
            }
            fun good(l: List<Pair<String, Int>>) = l.sumOf { (t, _) -> t.count { c -> c.isLetter() } }
            var best = read(bmp)
            if (good(best) < 12) for (deg in listOf(90f, 270f)) {
                val rot = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
                val r = read(rot)
                if (good(r) > good(best)) best = r
            }
            best
        } catch (e: Exception) { emptyList() } finally { api.recycle() }
    }

    /** Баркод или DataMatrix от снимката (без мрежа). */
    suspend fun barcodes(ctx: Context, uri: Uri): List<String> {
        val bmp = withContext(Dispatchers.Default) { loadBitmap(ctx, uri, 2000) } ?: return emptyList()
        val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(
            Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_UPC_A, Barcode.FORMAT_CODE_128).build())
        return try {
            suspendCancellableCoroutine { cont ->
                scanner.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { l -> cont.resume(l.mapNotNull { it.rawValue }) }
                    .addOnFailureListener { cont.resume(emptyList()) }
            }
        } catch (e: Exception) { emptyList() } finally { scanner.close() }
    }

    suspend fun ocr(ctx: Context, uri: Uri): String = withContext(Dispatchers.Default) {
        val bmp = loadBitmap(ctx, uri) ?: return@withContext ""
        val api = TessBaseAPI()
        try {
            if (!api.init(tessDir(ctx).absolutePath, "bul+eng")) return@withContext ""
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            fun read(b: Bitmap): String { api.setImage(b); return api.getUTF8Text().orEmpty() }
            var best = read(bmp)
            var score = Parser.parse(best).readings.size
            // A sheet photographed sideways reads as nonsense: turn it and try again, keep the best.
            if (score < 6) {
                for (deg in listOf(90f, 270f, 180f)) {
                    val m = Matrix().apply { postRotate(deg) }
                    val t = read(Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true))
                    val sc = Parser.parse(t).readings.size
                    if (sc > score) { best = t; score = sc }
                    if (score >= 10) break
                }
            }
            best
        } finally {
            api.recycle()
        }
    }

    /** Google's on-device text reader: much surer of digits than Tesseract (a dotted 0 is not an 8). Latin letters only. */
    suspend fun mlText(ctx: Context, uri: Uri): String {
        val bmp = withContext(Dispatchers.Default) { loadBitmap(ctx, uri, 2000) } ?: return ""
        val rec = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { cont ->
                rec.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { cont.resume(it.text) }
                    .addOnFailureListener { cont.resume("") }
            }
        } catch (e: Exception) { "" } finally { rec.close() }
    }

    /**
     * ML Kit's lines put back into the rows of the sheet (a photo is often a little turned): the text of each table row
     * from left to right. ML Kit reads digits and decimal points far better than Tesseract.
     */
    suspend fun mlRows(ctx: Context, uri: Uri): String {
        val bmp = withContext(Dispatchers.Default) { loadBitmap(ctx, uri, 2400) } ?: return ""
        val rec = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
        val lines: List<com.google.mlkit.vision.text.Text.Line> = try {
            suspendCancellableCoroutine { cont ->
                rec.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { t -> cont.resume(t.textBlocks.flatMap { it.lines }) }
                    .addOnFailureListener { cont.resume(emptyList()) }
            }
        } catch (e: Exception) { emptyList() } finally { rec.close() }
        return Rows.join(lines.mapNotNull { l ->
            val p = l.cornerPoints ?: return@mapNotNull null
            if (p.size < 4) return@mapNotNull null
            Rows.Piece(l.text, p[0].x.toDouble(), p[0].y.toDouble(), p[1].x.toDouble(), p[1].y.toDouble(), p[3].y.toDouble() - p[0].y.toDouble())
        })
    }

    /** Words with their place on the photo (ML Kit), for slips where the labels do not read well. */
    suspend fun mlWords(ctx: Context, uri: Uri): List<Word> {
        val bmp = withContext(Dispatchers.Default) { loadBitmap(ctx, uri, 2000) } ?: return emptyList()
        val rec = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { cont ->
                rec.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { t ->
                        cont.resume(t.textBlocks.flatMap { b -> b.lines.flatMap { l -> l.elements } }.mapNotNull { e ->
                            val r = e.boundingBox ?: return@mapNotNull null
                            Word(e.text, r.left, r.top, r.right, r.bottom)
                        })
                    }
                    .addOnFailureListener { cont.resume(emptyList()) }
            }
        } catch (e: Exception) { emptyList() } finally { rec.close() }
    }

    /** The QR code on a lab slip, if there is one (often a link straight to the results). */
    suspend fun qr(ctx: Context, uri: Uri): String? {
        val bmp = withContext(Dispatchers.Default) { loadBitmap(ctx, uri, 1600) } ?: return null
        val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
        return try {
            suspendCancellableCoroutine { cont ->
                scanner.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { list -> cont.resume(list.firstOrNull()?.rawValue) }
                    .addOnFailureListener { cont.resume(null) }
            }
        } catch (e: Exception) { null } finally { scanner.close() }
    }

    suspend fun pdfText(ctx: Context, input: () -> InputStream?): String = withContext(Dispatchers.IO) {
        runCatching {
            PDFBoxResourceLoader.init(ctx.applicationContext)
            input()?.use { s ->
                PDDocument.load(s).use { doc ->
                    PDFTextStripper().apply { setSortByPosition(true) }.getText(doc)
                }
            }.orEmpty()
        }.getOrDefault("")
    }
}
