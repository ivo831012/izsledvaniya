package bg.anastasov.izsledvaniya.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import bg.anastasov.izsledvaniya.R
import java.io.File
import java.time.LocalDate

/** A clean PDF for the doctor: who, the latest values against the norm, earlier values and charts. */
object Report {
    private const val W = 595; private const val H = 842; private const val M = 40f
    private val ink = Color.rgb(11, 34, 54); private val muted = Color.rgb(82, 101, 122)
    private val red = Color.rgb(200, 30, 36); private val blue = Color.rgb(26, 111, 160)
    private val sky = Color.rgb(44, 153, 214); private val zone = Color.rgb(191, 224, 242); private val line = Color.rgb(227, 237, 245)

    private fun fmt(v: Double): String = Num.show(v)
    private fun bg(iso: String) = iso.split("-").let { if (it.size == 3) "${it[2]}.${it[1]}.${it[0]}" else iso }
    private fun norm(r: Reading) = when {
        r.lo != null && r.hi != null -> "${fmt(r.lo)}–${fmt(r.hi)}"
        r.hi != null -> "< ${fmt(r.hi)}"
        r.lo != null -> "> ${fmt(r.lo)}"
        else -> ""
    }
    private fun shown(r: Reading) = r.text ?: fmt(r.value)

    /** Builds the PDF and returns it; [years] = 0 means everything. */
    fun build(ctx: Context, profileId: String, years: Int, onlyFlagged: Boolean): File {
        val face = runCatching { ResourcesCompat.getFont(ctx, R.font.golos) }.getOrNull() ?: Typeface.SANS_SERIF
        val p = Store.profile(profileId)
        val from = if (years > 0) LocalDate.now().minusYears(years.toLong()).toString() else "0000"
        val tests = Store.testsOf(profileId).filter { it.date >= from }
        val latest = LinkedHashMap<String, Pair<Reading, LabTest>>()
        for (t in tests) for (r in t.readings) if (!latest.containsKey(r.markerId)) latest[r.markerId] = r to t
        val bad = { r: Reading -> r.status() == Status.LOW || r.status() == Status.HIGH }
        val rows = latest.values.filter { !onlyFlagged || bad(it.first) }
            .sortedWith(compareBy({ Markers.sysOf(it.first.markerId).ordinal }, { Markers.nameOf(it.first.markerId) }))
        val dates = tests.map { it.date }.distinct().take(4)

        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        lateinit var c: Canvas
        var y = 0f
        fun paint(size: Float, color: Int = ink, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL); textSize = size; this.color = color
        }
        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            c = page!!.canvas
            c.drawRect(0f, 0f, W.toFloat(), 6f, Paint().apply { color = sky })
            c.drawText("Изследвания · ${p.name} · стр. $pageNo", M, H - 20f, paint(8f, muted))
            y = 40f
        }
        fun need(h: Float) { if (y + h > H - 40f) newPage() }

        newPage()
        c.drawText("Справка за изследвания", M, y + 18f, paint(22f, ink, true)); y += 34f
        val period = if (years > 0) "последните $years г." else "всички изследвания"
        c.drawText("${p.name} · $period · ${tests.size} изследвания · изготвена ${bg(LocalDate.now().toString())}", M, y, paint(10f, muted)); y += 18f
        val facts = listOfNotNull(
            p.blood.takeIf { it.isNotBlank() }?.let { "Кръвна група: $it" },
            p.height.takeIf { it.isNotBlank() }?.let { "Ръст: $it см" },
            p.weight.takeIf { it.isNotBlank() }?.let { "Тегло: $it кг" },
            p.allergies.takeIf { it.isNotBlank() }?.let { "Алергии: $it" },
            p.conditions.takeIf { it.isNotBlank() }?.let { "Заболявания: $it" },
            p.meds.takeIf { it.isNotBlank() }?.let { "Лекарства: $it" }
        )
        val extra = ArrayList<String>()
        Store.vitalsOf(profileId, "bp").takeLast(5).takeIf { it.isNotEmpty() }?.let { l ->
            extra += "Кръвно (последни): " + l.reversed().joinToString(", ") { "${fmt(it.a)}/${fmt(it.b ?: 0.0)} (${bg(it.time.take(10)).take(5)})" }
        }
        Store.vitalsOf(profileId, "weight").lastOrNull()?.let { extra += "Тегло: ${fmt(it.a)} кг (${bg(it.time.take(10))})" }
        if (p.diet.isNotEmpty()) extra += "Хранителен режим: ${Diet.label(p.diet)}"
        Activity.avg(profileId, "steps")?.let { extra += "Крачки (средно за 30 дни): ${Math.round(it)}" }
        Activity.avg(profileId, "sleep")?.let { extra += "Сън (средно за 30 дни): ${fmt(it)} ч" }
        Store.donationsOf(profileId).firstOrNull()?.let { d ->
            extra += "Кръводарител: ${Store.donationsOf(profileId).count { it.date > LocalDate.now().minusYears(1).toString() }} пъти за година, последно ${bg(d.date)}"
        }
        Store.medsOf(profileId).take(8).forEach { m ->
            extra += "• ${m.name}${if (m.dose.isNotBlank()) " " + m.dose else ""} — от ${bg(m.start)}" + (m.end?.let { " до ${bg(it)}" } ?: ", взима в момента")
        }
        (facts + extra).forEach { c.drawText(it.take(110), M, y, paint(10f)); y += 14f }
        val visits = Store.visitsOf(profileId).filter { it.date >= from }.take(12)
        if (visits.isNotEmpty()) {
            y += 8f; c.drawText("Прегледи", M, y, paint(11f, blue, true)); y += 14f
            visits.forEach { v ->
                need(14f)
                val what = listOf(v.kind.takeIf { it != "Преглед" }, v.specialty.ifBlank { null }, v.doctor.ifBlank { null }).filterNotNull().joinToString(", ")
                c.drawText("${bg(v.date)}  $what" + (if (v.notes.isNotBlank()) " — " + v.notes.replace('\n', ' ') else ""), M, y, paint(9f))
                y += 13f
            }
        }
        y += 10f

        // Table: name · newest · unit · norm · earlier dates
        val cols = floatArrayOf(M, 200f, 255f, 305f)
        val dateCols = dates.drop(1).take(3)
        fun header() {
            need(30f)
            val hp = paint(8.5f, muted, true)
            c.drawText("ПОКАЗАТЕЛ", cols[0], y, hp); c.drawText(dates.firstOrNull()?.let { bg(it) } ?: "", cols[1], y, hp)
            c.drawText("ЕД.", cols[2], y, hp); c.drawText("НОРМА", cols[3], y, hp)
            dateCols.forEachIndexed { i, d -> c.drawText(bg(d), 380f + i * 62f, y, hp) }
            y += 6f; c.drawLine(M, y, W - M, y, Paint().apply { color = line; strokeWidth = 1f }); y += 12f
        }
        var lastSys: Sys? = null
        header()
        for ((r, _) in rows) {
            val sys = Markers.sysOf(r.markerId)
            if (sys != lastSys) { need(24f); y += 4f; c.drawText(sys.title, M, y, paint(11f, blue, true)); y += 14f; lastSys = sys }
            need(16f)
            val flagged = bad(r)
            c.drawText(Markers.nameOf(r.markerId).take(32), cols[0], y, paint(9.5f))
            c.drawText(shown(r) + (if (r.status() == Status.HIGH) " ↑" else if (r.status() == Status.LOW) " ↓" else ""), cols[1], y, paint(9.5f, if (flagged) red else ink, true))
            c.drawText(r.unit, cols[2], y, paint(8.5f, muted)); c.drawText(norm(r), cols[3], y, paint(8.5f, muted))
            val hist = Store.history(profileId, r.markerId)
            dateCols.forEachIndexed { i, d ->
                hist.firstOrNull { it.second.date == d }?.first?.let { h -> c.drawText(shown(h), 380f + i * 62f, y, paint(9f, if (bad(h)) red else ink)) }
            }
            y += 15f
        }
        if (rows.isEmpty()) { c.drawText("Няма показатели за този период.", M, y, paint(10f, muted)); y += 16f }

        // Charts for markers with history: flagged first.
        val charted = rows.map { it.first.markerId }.filter { id -> Store.history(profileId, id).count { it.first.text == null } >= 2 }
            .sortedBy { id -> if (bad(latest[id]!!.first)) 0 else 1 }.take(12)
        if (charted.isNotEmpty()) {
            need(40f); y += 14f
            c.drawText("Във времето", M, y, paint(14f, ink, true)); y += 12f
            var col = 0
            for (id in charted) {
                val hist = Store.history(profileId, id).filter { it.first.text == null }
                val cw = (W - 2 * M - 16f) / 2; val ch = 110f
                if (col == 0) need(ch + 20f)
                val x0 = M + col * (cw + 16f); val y0 = y + 8f
                chart(c, RectF(x0, y0, x0 + cw, y0 + ch), Markers.nameOf(id), hist, ::paint)
                col++
                if (col == 2) { col = 0; y += ch + 20f }
            }
            if (col == 1) y += 130f
        }
        need(40f); y += 10f
        c.drawText("Справката е изготвена от приложението Изследвания по резултатите от лабораториите. Не е диагноза.", M, y, paint(8f, muted))
        page?.let { doc.finishPage(it) }

        val dir = File(ctx.cacheDir, "report").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "Spravka-${p.name.replace(Regex("[^\\p{L}\\d]"), "")}-${LocalDate.now()}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    private fun chart(c: Canvas, box: RectF, title: String, hist: List<Pair<Reading, LabTest>>, paint: (Float, Int, Boolean) -> Paint) {
        c.drawRoundRect(box, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 250, 252) })
        c.drawText(title.take(30), box.left + 10f, box.top + 16f, paint(9.5f, ink, true))
        val plot = RectF(box.left + 12f, box.top + 26f, box.right - 12f, box.bottom - 18f)
        val vals = hist.map { it.first.value }
        val lo = hist.last().first.lo; val hi = hist.last().first.hi
        var min = (vals + listOfNotNull(lo, hi)).min(); var max = (vals + listOfNotNull(lo, hi)).max()
        if (max - min < 1e-9) { max += 1; min -= 1 }
        val pad = (max - min) * 0.12; min -= pad; max += pad
        fun yOf(v: Double) = (plot.bottom - (v - min) / (max - min) * plot.height()).toFloat()
        fun xOf(i: Int) = if (hist.size == 1) plot.centerX() else plot.left + i * plot.width() / (hist.size - 1)
        if (lo != null || hi != null) {
            c.drawRect(plot.left, yOf(hi ?: max), plot.right, yOf(lo ?: min), Paint().apply { color = zone })
        }
        val path = Path()
        hist.forEachIndexed { i, (r, _) -> if (i == 0) path.moveTo(xOf(i), yOf(r.value)) else path.lineTo(xOf(i), yOf(r.value)) }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.STROKE; strokeWidth = 1.6f })
        hist.forEachIndexed { i, (r, t) ->
            val b = r.status() == Status.LOW || r.status() == Status.HIGH
            c.drawCircle(xOf(i), yOf(r.value), 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (b) red else blue })
            if (i == 0 || i == hist.lastIndex) {
                val tp = paint(7f, muted, false)
                c.drawText(t.date.take(7).replace('-', '.'), (xOf(i) - 14f).coerceIn(plot.left, plot.right - 28f), box.bottom - 6f, tp)
                c.drawText(fmt(r.value), xOf(i) - 8f, yOf(r.value) - 5f, paint(7.5f, if (b) red else ink, true))
            }
        }
    }

    /** One marker as a picture for Viber: name, last value against the norm, the chart over time. */
    fun markerImage(ctx: Context, profileId: String, markerId: String, lastN: Int = 0): File? {
        val all = Store.history(profileId, markerId).filter { it.first.text == null }
        val hist = if (lastN > 0) all.takeLast(lastN) else all
        if (hist.isEmpty()) return null
        val face = runCatching { ResourcesCompat.getFont(ctx, R.font.golos) }.getOrNull() ?: Typeface.SANS_SERIF
        fun paint(size: Float, color: Int = ink, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL); textSize = size; this.color = color
        }
        val w = 1080; val h = 1080
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(248, 250, 252))
        c.drawRect(0f, 0f, w.toFloat(), 16f, Paint().apply { color = sky })
        val last = hist.last()
        val r = last.first
        val bad = r.status() == Status.LOW || r.status() == Status.HIGH
        c.drawText(Markers.nameOf(markerId), 60f, 130f, paint(64f, ink, true))
        c.drawText("${fmt(r.value)} ${r.unit}", 60f, 260f, paint(110f, if (bad) red else blue, true))
        c.drawText("${bg(last.second.date)} · норма ${norm(r).ifEmpty { "—" }} · ${Store.profile(profileId).name}", 60f, 330f, paint(36f, muted))
        // Draw the chart into a box using the same drawing as the report, scaled up.
        c.save(); c.translate(40f, 380f); c.scale(2.6f, 2.6f)
        chart(c, RectF(0f, 0f, 384f, 230f), "", hist, ::paint)
        c.restore()
        c.drawText("Изследвания · ${hist.size} измервания", 60f, h - 50f, paint(30f, muted))
        val dir = File(ctx.cacheDir, "report").apply { mkdirs() }
        val f = File(dir, "pokazatel-${markerId.replace(':', '_')}.png")
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    /** Цяло изследване като картинка: лаборатория, дата, всеки показател със стойност и норма. */
    fun testImage(ctx: Context, t: LabTest, onlyBad: Boolean = false): File {
        val face = runCatching { ResourcesCompat.getFont(ctx, R.font.golos) }.getOrNull() ?: Typeface.SANS_SERIF
        fun paint(size: Float, color: Int = ink, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL); textSize = size; this.color = color
        }
        val rows = t.readings.filter { !onlyBad || it.status() == Status.LOW || it.status() == Status.HIGH }
        val w = 1080; val rowH = 78f; val top = 300f
        val h = (top + rows.size * rowH + 120f).toInt().coerceAtLeast(600)
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(248, 250, 252))
        c.drawRect(0f, 0f, w.toFloat(), 16f, Paint().apply { color = sky })
        c.drawText("${bg(t.date)} · ${t.lab}", 60f, 120f, paint(60f, ink, true))
        c.drawText(Store.profile(t.profileId).name + " · " + (if (onlyBad) "извън нормата: ${rows.size}" else "${rows.size} показателя"), 60f, 185f, paint(34f, muted))
        c.drawText("ПОКАЗАТЕЛ", 60f, 265f, paint(24f, muted, true))
        c.drawText("СТОЙНОСТ", 600f, 265f, paint(24f, muted, true))
        c.drawText("НОРМА", 830f, 265f, paint(24f, muted, true))
        rows.forEachIndexed { i, r ->
            val y = top + i * rowH + 50f
            if (i % 2 == 0) c.drawRect(40f, y - 50f, w - 40f, y + 22f, Paint().apply { color = Color.rgb(238, 244, 249) })
            val bad = r.status() == Status.LOW || r.status() == Status.HIGH
            var name = Markers.nameOf(r.markerId)
            val np = paint(34f, ink, true)
            while (np.measureText(name) > 520f && name.length > 4) name = name.dropLast(2) + "…"
            c.drawText(name, 60f, y, np)
            val v = (r.text ?: fmt(r.value)) + (if (r.status() == Status.HIGH) " ↑" else if (r.status() == Status.LOW) " ↓" else "")
            c.drawText(v, 600f, y, paint(34f, if (bad) red else blue, true))
            c.drawText(norm(r).ifEmpty { "—" }, 830f, y, paint(28f, muted))
        }
        c.drawText("Изследвания", 60f, h - 50f, paint(30f, muted))
        val dir = File(ctx.cacheDir, "report").apply { mkdirs() }
        val f = File(dir, "izsledvane-${t.date}.png")
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    // ---------- една система: последните стойности и всички изследвания ----------

    /** Изследванията с показатели от тази система, най-новото първо, и самите показатели. */
    fun sysHistory(profileId: String, sys: Sys): List<Pair<LabTest, List<Reading>>> =
        Store.testsOf(profileId).mapNotNull { t ->
            val rs = t.readings.filter { Markers.sysOf(it.markerId) == sys }
            if (rs.isEmpty()) null else t to rs
        }

    /** Последната стойност на всеки показател в системата и от кое изследване е. */
    fun sysLatest(profileId: String, sys: Sys): List<Pair<Reading, LabTest>> =
        Store.latest(profileId).values.filter { Markers.sysOf(it.first.markerId) == sys }
            .sortedWith(compareBy({ if (it.first.status() == Status.LOW || it.first.status() == Status.HIGH) 0 else 1 }, { Markers.nameOf(it.first.markerId) }))

    private fun arrow(r: Reading) = if (r.status() == Status.HIGH) " ↑" else if (r.status() == Status.LOW) " ↓" else ""
    private fun isBad(r: Reading) = r.status() == Status.LOW || r.status() == Status.HIGH

    private class Cell(val text: String, val color: Int = Color.rgb(11, 34, 54), val bold: Boolean = false, val size: Float = 32f)

    /** Обща таблица-картинка: заглавие, подзаглавие, колони с надписи (по 1–2 реда) и редове. */
    private fun tableImage(ctx: Context, title: String, sub: String, heads: List<List<String>>, colX: List<Float>, width: Int, rows: List<List<Cell>>, name: String): File {
        val face = runCatching { ResourcesCompat.getFont(ctx, R.font.golos) }.getOrNull() ?: Typeface.SANS_SERIF
        fun paint(size: Float, color: Int = ink, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL); textSize = size; this.color = color
        }
        val headLines = heads.maxOfOrNull { it.size } ?: 1
        val rowH = 78f; val top = 250f + headLines * 32f
        val h = (top + rows.size * rowH + 110f).toInt().coerceAtLeast(560)
        val bmp = android.graphics.Bitmap.createBitmap(width, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(248, 250, 252))
        c.drawRect(0f, 0f, width.toFloat(), 16f, Paint().apply { color = sky })
        c.drawText(title, 60f, 120f, paint(60f, ink, true))
        c.drawText(sub, 60f, 180f, paint(32f, muted))
        heads.forEachIndexed { i, lines ->
            lines.forEachIndexed { j, l -> c.drawText(l, colX[i], 250f + j * 32f, paint(if (j == 0) 24f else 21f, muted, j == 0)) }
        }
        rows.forEachIndexed { i, cells ->
            val y = top + i * rowH + 50f
            if (i % 2 == 0) c.drawRect(40f, y - 50f, width - 40f, y + 22f, Paint().apply { color = Color.rgb(238, 244, 249) })
            cells.forEachIndexed { k, cell ->
                val p = paint(cell.size, cell.color, cell.bold)
                val room = (colX.getOrNull(k + 1) ?: (width - 40f)) - colX[k] - 20f
                var t = cell.text
                while (p.measureText(t) > room && t.length > 3) t = t.dropLast(2) + "…"
                c.drawText(t, colX[k], y, p)
            }
        }
        c.drawText("Изследвания", 60f, h - 46f, paint(28f, muted))
        val dir = File(ctx.cacheDir, "report").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    /** Последните стойности на системата като картинка – всяка със своята дата. */
    fun sysLatestImage(ctx: Context, profileId: String, sys: Sys): File {
        val rows = sysLatest(profileId, sys).map { (r, t) ->
            listOf(
                Cell(Markers.nameOf(r.markerId), ink, true, 32f),
                Cell((r.text ?: fmt(r.value)) + arrow(r), if (isBad(r)) red else blue, true, 32f),
                Cell(norm(r).ifEmpty { "—" }, muted, false, 26f),
                Cell(bg(t.date), muted, false, 26f),
            )
        }
        return tableImage(ctx, sys.title, "${Store.profile(profileId).name} · последните стойности",
            listOf(listOf("ПОКАЗАТЕЛ"), listOf("СТОЙНОСТ"), listOf("НОРМА"), listOf("ДАТА")),
            listOf(60f, 500f, 700f, 880f), 1080, rows, "sistema-${sys.name.lowercase()}.png")
    }

    /** Всички изследвания на системата като таблица: показателите по редове, датите по колони (най-новото вляво). */
    fun sysTableImage(ctx: Context, profileId: String, sys: Sys, maxCols: Int = 12): File {
        val hist = sysHistory(profileId, sys).take(maxCols)
        val ids = hist.flatMap { (_, rs) -> rs.map { it.markerId } }.distinct().sortedBy { Markers.nameOf(it) }
        val colW = 190f; val nameW = 440f
        val width = (60f + nameW + hist.size * colW + 40f).toInt().coerceAtLeast(1080)
        val colX = listOf(60f) + hist.indices.map { 60f + nameW + it * colW }
        val heads = listOf(listOf("ПОКАЗАТЕЛ")) + hist.map { (t, _) -> listOf(bg(t.date), t.lab.ifBlank { "—" }) }
        val rows = ids.map { id ->
            listOf(Cell(Markers.nameOf(id), ink, true, 30f)) + hist.map { (_, rs) ->
                rs.firstOrNull { it.markerId == id }?.let { r -> Cell((r.text ?: fmt(r.value)) + arrow(r), if (isBad(r)) red else ink, isBad(r), 30f) }
                    ?: Cell("—", muted, false, 28f)
            }
        }
        return tableImage(ctx, sys.title, "${Store.profile(profileId).name} · ${hist.size} изследвания", heads, colX, width, rows,
            "sistema-${sys.name.lowercase()}-vsichki.png")
    }

    /** Системата като текст: всяко изследване с датата, лабораторията и стойностите. */
    fun sysText(profileId: String, sys: Sys): String = buildString {
        append(sys.title).append(" · ").append(Store.profile(profileId).name).append('\n')
        sysHistory(profileId, sys).forEach { (t, rs) ->
            append('\n').append(bg(t.date)).append(if (t.lab.isNotBlank()) " · ${t.lab}" else "").append('\n')
            rs.forEach { r ->
                append("${Markers.nameOf(r.markerId)}: ${r.text ?: fmt(r.value)} ${r.unit}".trim()).append(arrow(r))
                norm(r).takeIf { it.isNotEmpty() }?.let { append(" (норма $it)") }
                append('\n')
            }
        }
    }.trimEnd()

    /** Изследването като текст (за Viber, имейл). */
    fun testText(t: LabTest, onlyBad: Boolean = false): String =
        "${bg(t.date)} · ${t.lab} · ${Store.profile(t.profileId).name}\n" +
            t.readings.filter { !onlyBad || it.status() == Status.LOW || it.status() == Status.HIGH }.joinToString("\n") { r ->
                "${Markers.nameOf(r.markerId)}: ${r.text ?: fmt(r.value)} ${r.unit}".trim() +
                    (if (r.status() == Status.HIGH) " ↑" else if (r.status() == Status.LOW) " ↓" else "") +
                    norm(r).takeIf { it.isNotEmpty() }?.let { " (норма $it)" }.orEmpty()
            }

    fun shareText(ctx: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(send, "Изпрати").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareImage(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Изпрати графиката").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun share(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Изпрати справката").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
