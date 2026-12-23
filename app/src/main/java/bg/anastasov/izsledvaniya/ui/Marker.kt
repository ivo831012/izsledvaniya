package bg.anastasov.izsledvaniya.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import bg.anastasov.izsledvaniya.data.Advice
import bg.anastasov.izsledvaniya.data.Info
import bg.anastasov.izsledvaniya.data.Conditions
import bg.anastasov.izsledvaniya.data.Med
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.Reminder
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.status
import java.time.LocalDate

fun Reading.bad() = status().let { it == Status.LOW || it == Status.HIGH }

/** Asks for the notification permission (Android 13+) and then runs [then]. */
@Composable
fun rememberNotifyAsk(): (() -> Unit) -> Unit {
    val ctx = LocalContext.current
    var after by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Ui.toast = "Без разрешение за известия няма да видиш напомнянето"
        after?.invoke(); after = null
    }
    return { then ->
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            after = then; launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else then()
    }
}

/** One marker in depth: chart with the norm, goal and trend, notes, tips and a reminder. */
@Composable
fun MarkerScreen(id: String) {
    val pid = Store.current.value
    val hist = Store.history(pid, id)
    val person = Store.profile(pid)
    val m = Markers.byId[id]
    val name = Markers.nameOf(id)
    val sys = Markers.sysOf(id)
    val last = hist.lastOrNull()?.first
    val fav = id in person.favorites
    val numeric = hist.filter { it.first.text == null }
    var picked by remember(id) { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop(name, "${sys.title} · " + when (hist.size) { 0 -> "няма измервания"; 1 -> "1 измерване"; else -> "${hist.size} измервания" },
            Ico.forSys(sys.icon), last?.bad() == true, action = {
                Box(
                    Modifier.size(44.dp).soft(CircleShape).clip(CircleShape).background(if (fav) C.ink else C.card)
                        .tap { Store.toggleFavorite(id); Ui.toast = if (fav) "Махнат от любимите" else "Добавен в любимите на началния екран" },
                    contentAlignment = Alignment.Center
                ) { Icon(Ico.STAR, if (fav) Color(0xFFFFC53D) else C.ink, 20.dp, 2f, fill = fav) }
            })

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Markers.isCustom(id)) UnknownCard(id, hist.lastOrNull()?.second)
            if (last != null) CriticalCard(listOf(last), hist.last().second.date, pid)
            if (last != null) BigValue(last, hist)
            if (id == "glu") Store.vitalsOf(pid, "glucose").takeIf { it.isNotEmpty() }?.let { home ->
                val from = LocalDate.now().minusDays(30).toString()
                val recent = home.filter { it.time >= from }
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(C.blueSoft).tap(scaleTo = 0.98f) { Ui.go(Screen.Vitals) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        T("Измервания с глюкомер", 15.sp, 700, C.ink)
                        T("последно ${fmt(home.last().a)} на ${dateBg(home.last().time.take(10))}" +
                            (if (recent.size >= 3) " · средно за 30 дни ${fmt(Math.round(recent.map { it.a }.average() * 10) / 10.0)}" else ""), 13.sp, 500, C.muted, line = 18.sp)
                    }
                    T("mmol/L", 12.sp, 700, C.blueText)
                }
            }
            if (last != null) ConditionHint(bg.anastasov.izsledvaniya.data.Personal.why(pid, hist.last().second, id))

            if (numeric.isNotEmpty()) {
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T("Във времето", 17.sp, 900, C.ink, Modifier.weight(1f))
                        Legend(C.zone, "норма")
                        if (person.targets[id] != null) { Spacer(Modifier.width(10.dp)); Legend(C.red, "цел") }
                        if (numeric.size >= 3) { Spacer(Modifier.width(10.dp)); Legend(C.sky, "посока") }
                    }
                    LineChart(numeric, person.targets[id], picked, { picked = it }, Modifier.padding(top = 12.dp).fillMaxWidth(), Store.medsOf(pid))
                    LabLegend(numeric)
                    fun img(n: Int): (android.content.Context) -> Unit = { c ->
                        bg.anastasov.izsledvaniya.data.Report.markerImage(c, pid, id, n)?.let { bg.anastasov.izsledvaniya.data.Report.shareImage(c, it) }
                    }
                    ShareChoices(Modifier.padding(top = 10.dp), listOfNotNull(
                        "Последното" to img(1),
                        ("Последните 3" to img(3)).takeIf { numeric.size > 3 },
                        ("Последните 5" to img(5)).takeIf { numeric.size > 5 },
                        "Всички (${numeric.size})" to img(0),
                    ))
                    val sel = picked?.let { numeric.getOrNull(it) } ?: numeric.last()
                    PointDetail(sel.first, sel.second)
                }
            }

            InfoCard(id, last)
            TargetCard(id, last)
            if (last != null) {
                MeaningCard(name, last, hist)
                val tips = bg.anastasov.izsledvaniya.data.Personal.tips(pid, id, last, hist.last().second)
                if (tips.isNotEmpty()) TipsCard(tips)
            }
            RemindCard(id, name, last)

            if (hist.isNotEmpty()) {
                T("Всички измервания", 18.sp, 900, C.ink, Modifier.padding(top = 6.dp))
                hist.reversed().forEachIndexed { i, (conv, t) ->
                    // В списъка – както го е написала лабораторията; в графиката всичко е в една единица.
                    val r = t.readings.firstOrNull { it.markerId == id } ?: conv
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Test(t.id)) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            T(dateBg(t.date), 16.sp, 700, C.ink)
                            T(t.lab + (if (t.note.isNotBlank()) " · " + t.note else ""), 12.sp, 500, C.muted, maxLines = 1)
                        }
                        T(r.text ?: fmt(r.value), 18.sp, 900, if (r.bad()) C.redText else C.blueText)
                        if (r.unit.isNotEmpty()) T(" " + r.unit, 12.sp, 500, C.muted)
                    }
                }
            }
            if (m == null && !Markers.isCustom(id)) T("Непознат показател.", 14.sp, 500, C.muted)
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        T(" $label", 11.sp, 700, C.muted)
    }
}

/** The newest value, big, with the change since the previous test. */
@Composable
private fun BigValue(r: Reading, hist: List<Pair<Reading, LabTest>>) {
    val prev = hist.dropLast(1).lastOrNull()?.first
    val shape = RoundedCornerShape(22.dp)
    val bad = r.bad()
    Column(Modifier.fillMaxWidth().clip(shape).background(if (bad) C.red else C.sky).padding(18.dp)) {
        T("ПОСЛЕДНО · ${dateBg(hist.last().second.date)}", 12.sp, 700, if (bad) Color.White else C.ink, spacing = 1.sp)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            T(r.text ?: fmt(r.value), 48.sp, 900, if (bad) Color.White else C.ink, line = 52.sp, spacing = (-1).sp)
            if (r.unit.isNotEmpty()) T("  " + r.unit, 16.sp, 700, if (bad) Color.White else C.ink, Modifier.padding(bottom = 8.dp))
        }
        val norm = when {
            r.lo != null && r.hi != null -> "норма ${fmt(r.lo)}–${fmt(r.hi)}"
            r.hi != null -> "норма под ${fmt(r.hi)}"
            r.lo != null -> "норма над ${fmt(r.lo)}"
            else -> "без норма"
        }
        val delta = if (prev != null && r.text == null && prev.text == null && prev.value != 0.0) {
            val pct = (r.value - prev.value) / Math.abs(prev.value) * 100
            val arrow = if (pct > 0.5) "↑" else if (pct < -0.5) "↓" else "="
            " · $arrow ${fmt(Math.abs(pct))}% спрямо ${dateBg(hist[hist.size - 2].second.date)}"
        } else ""
        T(statusWord(r.status()) + " · " + norm + delta, 14.sp, 700, if (bad) Color.White else C.ink, line = 19.sp)
    }
}

@Composable
private fun PointDetail(r: Reading, t: LabTest) {
    Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.paper).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            T("${dateBg(t.date)} · ${t.lab}", 13.sp, 700, C.ink)
            if (t.note.isNotBlank()) T("📝 " + t.note, 13.sp, 500, C.muted, line = 18.sp)
            bg.anastasov.izsledvaniya.data.Personal.why(Store.current.value, t, r.markerId).forEach { T("⚠ $it", 12.sp, 500, C.muted, line = 16.sp) }
        }
        T(fmt(r.value), 18.sp, 900, if (r.bad()) C.redText else C.blueText)
    }
}

/**
 * The marker over time, on a real time axis: the lab's norm as a soft band, the personal goal as a dashed line,
 * the direction as a straight trend line, a ring on tests that have a note, and medicines as bands underneath.
 */
/** Цвят за всяка лаборатория – само ако в графиката има повече от една. */
fun labColors(hist: List<Pair<Reading, LabTest>>): Map<String, Color> {
    val labs = hist.map { it.second.lab.trim() }.distinct()
    if (labs.size < 2) return emptyMap()
    val pal = listOf(Color(0xFF2C99D6), Color(0xFFE08A1E), Color(0xFF7C5CD6), Color(0xFF1E9E6A), Color(0xFFD6457C), Color(0xFF52657A))
    return labs.mapIndexed { i, l -> l to pal[i % pal.size] }.toMap()
}

@Composable
fun LabLegend(hist: List<Pair<Reading, LabTest>>) {
    val cols = labColors(hist)
    if (cols.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        cols.forEach { (lab, c) ->
            Box(Modifier.size(10.dp).clip(CircleShape).border(2.5.dp, c, CircleShape))
            T(lab.ifEmpty { "Без лаборатория" }, 11.sp, 700, C.muted, Modifier.padding(start = 4.dp, end = 12.dp), maxLines = 1)
        }
    }
    T("Кръгчето е в цвета на лабораторията – различните лаборатории мерят малко различно.", 11.sp, 500, C.muted, Modifier.padding(top = 2.dp), line = 15.sp)
}

@Composable
fun LineChart(
    hist: List<Pair<Reading, LabTest>>, target: Pair<Double, Boolean>?, picked: Int?, onPick: (Int) -> Unit,
    modifier: Modifier = Modifier, meds: List<Med> = emptyList()
) {
    val measurer = rememberTextMeasurer()
    val grow = remember(hist.size) { Animatable(0f) }
    LaunchedEffect(hist.size) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val vals = hist.map { it.first.value }
    val days = hist.map { runCatching { LocalDate.parse(it.second.date).toEpochDay() }.getOrDefault(0L) }
    val today = LocalDate.now().toEpochDay()
    var d0 = days.min(); var d1 = days.max()
    if (d1 - d0 < 30) { d0 -= 15; d1 += 15 }
    val dPad = (d1 - d0) / 20; d0 -= dPad; d1 += dPad
    fun day(iso: String) = runCatching { LocalDate.parse(iso).toEpochDay() }.getOrNull()
    val lanes = meds.filter { m -> val s0 = day(m.start) ?: return@filter false; val e0 = m.end?.let { day(it) } ?: today; s0 <= d1 && e0 >= d0 }.take(4)
    val lo = hist.last().first.lo; val hi = hist.last().first.hi
    var min = (vals + listOfNotNull(lo, hi, target?.first)).min()
    var max = (vals + listOfNotNull(lo, hi, target?.first)).max()
    if (max - min < 1e-9) { max += 1; min -= 1 }
    val pad = (max - min) * 0.15; min -= pad; max += pad
    val small = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 10.sp, color = C.muted)
    val valStyle = TextStyle(fontFamily = Golos, fontWeight = FontWeight(900), fontSize = 12.sp, color = C.ink)
    val medColors = listOf(Color(0xFF7C5CD6), Color(0xFF1E9E6A), Color(0xFFE08A1E), Color(0xFFD6457C))
    val labCol = labColors(hist)

    Canvas(modifier.height((220 + lanes.size * 20).dp).pointerInput(hist.size) {
        detectTapGestures { o ->
            val left = 8.dp.toPx(); val right = size.width - 8.dp.toPx()
            val xs = days.map { left + (it - d0).toFloat() / (d1 - d0) * (right - left) }
            onPick(xs.indices.minByOrNull { Math.abs(xs[it] - o.x) } ?: 0)
        }
    }) {
        val left = 8.dp.toPx(); val right = size.width - 8.dp.toPx()
        val top = 18.dp.toPx(); val bottom = 198.dp.toPx()
        fun yOf(v: Double) = (bottom - (v - min) / (max - min) * (bottom - top)).toFloat()
        fun xOfDay(d: Long) = left + (d - d0).toFloat() / (d1 - d0) * (right - left)
        fun xOf(i: Int) = xOfDay(days[i])

        if (lo != null || hi != null) {
            val y1 = yOf(hi ?: max); val y2 = yOf(lo ?: min)
            drawRoundRect(C.zone.copy(alpha = 0.55f), Offset(0f, y1), Size(size.width, y2 - y1), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
            hi?.let { drawText(measurer, fmt(it), Offset(size.width - 30.dp.toPx(), yOf(it) + 2.dp.toPx()), small.copy(color = C.blueText)) }
            lo?.let { drawText(measurer, fmt(it), Offset(size.width - 30.dp.toPx(), yOf(it) - 14.dp.toPx()), small.copy(color = C.blueText)) }
        }
        // Medicine periods: a faint column over the chart and a labelled band underneath.
        lanes.forEachIndexed { k, m ->
            val col = medColor(m.name)
            val xs = xOfDay(day(m.start)!!).coerceIn(0f, size.width)
            val xe = xOfDay(m.end?.let { day(it) } ?: today).coerceIn(0f, size.width)
            drawRect(col.copy(alpha = 0.07f), Offset(xs, top), Size((xe - xs).coerceAtLeast(2f), bottom - top))
            val y = bottom + 26.dp.toPx() + k * 20.dp.toPx()
            drawRoundRect(col.copy(alpha = 0.85f), Offset(xs, y), Size((xe - xs).coerceAtLeast(6.dp.toPx()), 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            val label = m.name + if (m.dose.isNotBlank()) " " + m.dose else ""
            val w = measurer.measure(label, small).size.width
            drawText(measurer, label, Offset(xs.coerceIn(0f, (size.width - w).coerceAtLeast(0f)), y + 7.dp.toPx()), small.copy(color = col))
        }
        target?.let { (v, _) ->
            drawLine(C.red, Offset(0f, yOf(v)), Offset(size.width, yOf(v)), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        }
        if (hist.size >= 3) {
            val xs = days.map { it.toDouble() }
            val mx = xs.average(); val my = vals.average()
            val sxx = xs.sumOf { (it - mx) * (it - mx) }
            val k = if (sxx == 0.0) 0.0 else xs.indices.sumOf { (xs[it] - mx) * (vals[it] - my) } / sxx
            val b = my - k * mx
            val a0 = days.first(); val a1 = days.last()
            drawLine(C.sky, Offset(xOfDay(a0), yOf(b + k * a0)), Offset(xOfDay(a1), yOf(b + k * a1)), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(4f, 12f)))
        }
        clipRect(right = left + (right - left + 16.dp.toPx()) * grow.value) {
            val path = Path()
            hist.forEachIndexed { i, (r, _) -> if (i == 0) path.moveTo(xOf(i), yOf(r.value)) else path.lineTo(xOf(i), yOf(r.value)) }
            drawPath(path, C.ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            hist.forEachIndexed { i, (r, t) ->
                val c = Offset(xOf(i), yOf(r.value))
                val sel = picked == i || (picked == null && i == hist.lastIndex)
                if (t.note.isNotBlank() || t.cond.isNotEmpty()) drawCircle(C.ink, 11.dp.toPx(), c, style = Stroke(1.5f.dp.toPx()))
                labCol[t.lab.trim()]?.let { lc -> drawCircle(lc, (if (sel) 11 else 9).dp.toPx(), c, style = Stroke(2.5f.dp.toPx())) }
                drawCircle(C.card, (if (sel) 8 else 6).dp.toPx(), c)
                drawCircle(if (r.bad()) C.red else C.blueText, (if (sel) 6 else 4).dp.toPx(), c)
                if (sel || hist.size <= 6) {
                    val txt = fmt(r.value)
                    val w = measurer.measure(txt, valStyle).size.width
                    drawText(measurer, txt, Offset((c.x - w / 2).coerceIn(0f, size.width - w), c.y - 22.dp.toPx()), valStyle.copy(color = if (r.bad()) C.redText else C.ink))
                }
            }
        }
        val idx = listOfNotNull(0, hist.lastIndex.takeIf { it > 0 }, picked).distinct()
        idx.forEach { i ->
            val t = hist[i].second
            val txt = dateBg(t.date)
            val w = measurer.measure(txt, small).size.width
            drawText(measurer, txt, Offset((xOf(i) - w / 2).coerceIn(0f, size.width - w), bottom + 4.dp.toPx()), small)
        }
    }
}

/** A tiny line for the favourites row. */
@Composable
fun Sparkline(vals: List<Double>, bad: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (vals.isEmpty()) return@Canvas
        var min = vals.min(); var max = vals.max()
        if (max - min < 1e-9) { max += 1; min -= 1 }
        fun x(i: Int) = if (vals.size == 1) size.width / 2 else i * size.width / (vals.size - 1)
        fun y(v: Double) = (size.height - (v - min) / (max - min) * size.height).toFloat()
        val p = Path()
        vals.forEachIndexed { i, v -> if (i == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v)) }
        drawPath(p, if (bad) C.red else C.blueText, style = Stroke(2.5f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(if (bad) C.red else C.blueText, 3.5f.dp.toPx(), Offset(x(vals.lastIndex), y(vals.last())))
    }
}

/** "Искам LDL под 3" — shown on the chart. */
@Composable
private fun TargetCard(id: String, last: Reading?) {
    val p = Store.profile()
    val t = p.targets[id]
    var open by remember(id) { mutableStateOf(false) }
    var value by remember(id) { mutableStateOf(t?.first?.let { fmt(it) } ?: "") }
    var below by remember(id) { mutableStateOf(t?.second ?: (last?.status() != Status.LOW)) }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().tap(scaleTo = 0.99f) { open = !open }) {
            IconTile(Ico.TARGET, false)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                T("Лична цел", 16.sp, 700, C.ink)
                val reached = t != null && last != null && last.text == null && (if (t.second) last.value <= t.first else last.value >= t.first)
                T(
                    if (t == null) "Сложи цел и я следи на графиката"
                    else (if (t.second) "под " else "над ") + fmt(t.first) + (if (reached) " · постигната ✓" else if (last != null) " · още ${fmt(Math.abs(last.value - t.first))}" else ""),
                    13.sp, 500, if (reached) C.blueText else C.muted
                )
            }
            T(if (open) "Затвори" else if (t == null) "Сложи" else "Промени", 14.sp, 700, C.blueText)
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Под", below, { below = true })
                    Pill("Над", !below, { below = false })
                }
                Field("Стойност", value, { value = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, keyboard = KeyboardType.Decimal)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Запази", true, {
                        val v = value.replace(',', '.').toDoubleOrNull()
                        if (v == null) Ui.toast = "Напиши число" else { Store.setTarget(id, v to below); open = false }
                    })
                    if (t != null) Pill("Махни целта", false, { Store.setTarget(id, null); value = ""; open = false })
                }
            }
        }
    }
}

@Composable
fun TipsCard(tips: List<String>) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.blueSoft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("Какво помага", 16.sp, 900, C.ink)
        tips.forEach { tip ->
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 7.dp).size(7.dp).clip(CircleShape).background(C.blueText))
                T(tip, 14.sp, 500, C.ink, Modifier.padding(start = 10.dp), line = 20.sp)
            }
        }
        T("Общи съвети, не лечение. Промени в лекарствата — само с лекар.", 12.sp, 500, C.muted, line = 16.sp)
    }
}

/** "Напомни ми да го изследвам след 3 месеца". */
@Composable
private fun RemindCard(id: String, name: String, last: Reading?) {
    val pid = Store.current.value
    val ask = rememberNotifyAsk()
    val suggested = last?.let { Advice.recheckMonths(id, it.status()) } ?: 6
    val mine = Store.reminders.filter { it.profileId == pid && it.text.contains(name) }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Ico.BELL, false)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                T("Напомни ми", 16.sp, 700, C.ink)
                T("Препоръчително след $suggested месеца", 13.sp, 500, C.muted)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 6, 12).forEach { mo ->
                Pill(if (mo == 1) "1 месец" else "$mo месеца", mo == suggested, {
                    ask {
                        val d = LocalDate.now().plusMonths(mo.toLong()).toString()
                        Store.addReminder(Reminder(Store.id(), pid, d, "Изследвай $name"))
                        Ui.toast = "Ще ти напомня на ${dateBg(d)}"
                    }
                })
            }
        }
        mine.sortedBy { it.date }.forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.paper).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                T("🔔 " + dateBg(r.date), 14.sp, 700, C.ink, Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).tap { Store.doneReminder(r.id) }, contentAlignment = Alignment.Center) { Icon(Ico.CLOSE, C.muted, 16.dp) }
            }
        }
    }
}

/** За какво е · Ако е висок · Ако е нисък — the part that matches the latest value is opened and marked. */
@Composable
fun InfoCard(id: String, last: Reading?) {
    val info = Info.of(id) ?: return
    val st = last?.status()
    val text = last?.text != null
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        T("За показателя", 17.sp, 900, C.ink)
        T(info.about, 15.sp, 500, C.ink, line = 21.sp)
        if (info.high.isNotEmpty()) InfoPart(if (text) "Ако е положителен или повишен" else "Ако е висок", info.high, Ico.UP, st == Status.HIGH)
        if (info.low.isNotEmpty()) InfoPart("Ако е нисък", info.low, Ico.DOWNARROW, st == Status.LOW)
        T("Една стойност извън нормата често е случайна. Решенията ги взима лекарят.", 12.sp, 500, C.muted, line = 16.sp)
    }
}

@Composable
private fun InfoPart(title: String, body: String, icon: String, now: Boolean) {
    var open by remember(title, now) { mutableStateOf(now) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (now) C.redSoft else C.paper)
            .tap(scaleTo = 0.99f) { open = !open }.padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (now) C.red else C.blueSoft), contentAlignment = Alignment.Center) {
                Icon(icon, if (now) Color.White else C.blueText, 15.dp, 2.6f)
            }
            T("  $title", 15.sp, 700, if (now) C.redText else C.ink, Modifier.weight(1f))
            if (now) Box(Modifier.clip(CircleShape).background(C.red).padding(horizontal = 8.dp, vertical = 3.dp)) { T("сега", 11.sp, 900, Color.White) }
            T(if (open) "  −" else "  +", 18.sp, 900, C.muted)
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            T(body, 14.sp, 500, C.ink, Modifier.padding(top = 8.dp), line = 20.sp)
        }
    }
}
