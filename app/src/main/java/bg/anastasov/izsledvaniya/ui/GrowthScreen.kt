package bg.anastasov.izsledvaniya.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Growth
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Vital
import java.time.LocalDate

/** Растеж при деца: ръст и тегло с кривите на връстниците. */
@Composable
fun GrowthScreen() {
    val pid = Store.current.value
    val p = Store.profile(pid)
    var bornText by remember(pid) { mutableStateOf(p.born.takeIf { it.isNotEmpty() }?.let { dateBg(it) } ?: "") }
    var sex by remember(pid) { mutableStateOf(p.sex) }
    var h by remember { mutableStateOf("") }
    var w by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(dateBg(LocalDate.now().toString())) }
    var showWeight by remember { mutableStateOf(false) }

    fun parseDate(s: String): LocalDate? = runCatching {
        val (d, m, y) = s.trim().split('.', '/', '-').map { it.trim().toInt() }
        LocalDate.of(if (y < 100) 2000 + y else y, m, d)
    }.getOrNull()

    val heights = Store.vitalsOf(pid, "height")
    val weights = Store.vitalsOf(pid, "weight")
    val ready = p.born.isNotEmpty() && (p.sex == "m" || p.sex == "f")
    val female = p.sex == "f"

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        val age = p.ageAt(LocalDate.now())
        ScreenTop("Растеж", p.name + (age?.let { " · " + ageWords(it) } ?: ""), Ico.UP)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!ready) {
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("За кривите трябват датата на раждане и полът", 16.sp, 700, C.ink)
                    Field("Роден/а на (дд.мм.гггг)", bornText, { bornText = it.take(10) }, keyboard = KeyboardType.Number)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Момче", sex == "m", { sex = "m" })
                        Pill("Момиче", sex == "f", { sex = "f" })
                    }
                    Pill("Запази", true, {
                        val b = parseDate(bornText)
                        when {
                            b == null || b.isAfter(LocalDate.now()) -> Ui.toast = "Провери датата на раждане"
                            sex.isEmpty() -> Ui.toast = "Избери момче или момиче"
                            else -> Store.updateProfile(p.copy(born = b.toString(), birthYear = b.year.toString(), sex = sex))
                        }
                    })
                }
            } else {
                // Последното и къде е спрямо връстниците.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(heights.lastOrNull() to false, weights.lastOrNull() to true).forEach { (v, isW) ->
                        val shape = RoundedCornerShape(22.dp)
                        Column(Modifier.weight(1f).soft(shape).clip(shape).background(if (isW == showWeight) C.sky else C.card).tap { showWeight = isW }.padding(14.dp)) {
                            T(if (isW) "ТЕГЛО" else "РЪСТ", 11.sp, 700, C.ink, spacing = 1.sp)
                            if (v == null) T("—", 28.sp, 900, C.ink)
                            else {
                                T(fmt(v.a) + if (isW) " кг" else " см", 26.sp, 900, C.ink)
                                val a = p.ageAt(LocalDate.parse(v.time.take(10)))
                                if (a != null && a <= Growth.MAX_AGE) {
                                    val z = if (isW) Growth.zWeight(a, female, v.a) else Growth.zHeight(a, female, v.a)
                                    val pc = Growth.pct(z)
                                    T("$pc-и перцентил", 13.sp, 700, C.ink)
                                    T(Growth.word(pc), 11.sp, 500, C.ink, line = 14.sp)
                                }
                            }
                        }
                    }
                }
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp)) {
                    T(if (showWeight) "Тегло по възраст" else "Ръст по възраст", 17.sp, 900, C.ink)
                    T("Линиите са 3, 15, 50, 85 и 97 перцентил – между 3 и 97 е нормално.", 12.sp, 500, C.muted)
                    GrowthChart(p, if (showWeight) weights else heights, showWeight, female, Modifier.fillMaxWidth().height(260.dp).padding(top = 10.dp))
                }
                // Ново измерване.
                Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("Ново измерване", 17.sp, 900, C.ink)
                    Field("Дата", dateText, { dateText = it.take(10) }, keyboard = KeyboardType.Number)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { Field("Ръст, см", h, { h = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(5) }, keyboard = KeyboardType.Decimal) }
                        Box(Modifier.weight(1f)) { Field("Тегло, кг", w, { w = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(5) }, keyboard = KeyboardType.Decimal) }
                    }
                    Pill("Запиши", true, {
                        val d = parseDate(dateText)
                        val hv = h.replace(',', '.').toDoubleOrNull(); val wv = w.replace(',', '.').toDoubleOrNull()
                        when {
                            d == null || d.isAfter(LocalDate.now()) -> Ui.toast = "Провери датата"
                            hv == null && wv == null -> Ui.toast = "Напиши ръст или тегло"
                            hv != null && (hv < 30 || hv > 230) -> Ui.toast = "Ръстът е в сантиметри"
                            wv != null && (wv < 1 || wv > 200) -> Ui.toast = "Теглото е в килограми"
                            else -> {
                                val t = d.toString() + "T12:00"
                                Store.addVitals(listOfNotNull(
                                    hv?.let { Vital(Store.id(), pid, t, "height", it, null, "Ръчно") },
                                    wv?.let { Vital(Store.id(), pid, t, "weight", it, null, "Ръчно") }
                                ))
                                h = ""; w = ""; Ui.toast = "Записано"
                            }
                        }
                    })
                }
                // История.
                val rows = (heights.map { it.time.take(10) } + weights.map { it.time.take(10) }).distinct().sortedDescending()
                rows.take(12).forEach { d ->
                    val hv = heights.lastOrNull { it.time.startsWith(d) }; val wv = weights.lastOrNull { it.time.startsWith(d) }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(dateBg(d), 14.sp, 700, C.ink, Modifier.weight(1f))
                        T(listOfNotNull(hv?.let { fmt(it.a) + " см" }, wv?.let { fmt(it.a) + " кг" }).joinToString(" · "), 14.sp, 500, C.muted)
                        Box(Modifier.padding(start = 6.dp).size(32.dp).clip(CircleShape).tap {
                            hv?.let { Store.deleteVital(it.id) }; wv?.let { Store.deleteVital(it.id) }
                        }, contentAlignment = Alignment.Center) { Icon(Ico.TRASH, C.muted, 16.dp) }
                    }
                }
                T("Кривите са приблизителни (СЗО до 5 г. и сходни данни до 19 г.). Педиатърът гледа и родителите, и темпа на растеж.", 12.sp, 500, C.muted, line = 17.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun ageWords(a: Double): String {
    val y = a.toInt(); val m = ((a - y) * 12).toInt()
    return when {
        y == 0 -> "$m мес."
        y < 3 && m > 0 -> "$y г. и $m мес."
        else -> "$y г."
    }
}

@Composable
private fun GrowthChart(p: bg.anastasov.izsledvaniya.data.Profile, list: List<Vital>, weight: Boolean, female: Boolean, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val pts = list.mapNotNull { v -> p.ageAt(LocalDate.parse(v.time.take(10)))?.takeIf { it in 0.0..Growth.MAX_AGE }?.let { it to v.a } }
    val now = p.ageAt(LocalDate.now()) ?: 5.0
    val a0 = ((pts.minOfOrNull { it.first } ?: now) - 1.5).coerceAtLeast(0.0)
    val a1 = ((pts.maxOfOrNull { it.first } ?: now) + 1.5).coerceAtMost(Growth.MAX_AGE).coerceAtLeast(a0 + 2)
    fun ref(a: Double, z: Double) = if (weight) Growth.weight(a, female, z) else Growth.height(a, female, z)
    val lo = minOf(ref(a0, -2.2), pts.minOfOrNull { it.second } ?: Double.MAX_VALUE)
    val hi = maxOf(ref(a1, 2.2), pts.maxOfOrNull { it.second } ?: 0.0)
    val small = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 10.sp, color = C.muted)
    val line = C.blueText; val zone = C.zone; val ink = C.ink; val card = C.card; val red = C.red
    Canvas(modifier) {
        val left = 4.dp.toPx(); val right = size.width - 26.dp.toPx(); val top = 6.dp.toPx(); val bottom = size.height - 18.dp.toPx()
        fun x(a: Double) = (left + (a - a0) / (a1 - a0) * (right - left)).toFloat()
        fun y(v: Double) = (bottom - (v - lo) / (hi - lo) * (bottom - top)).toFloat()
        val steps = 60
        // Зоната между 15 и 85 перцентил.
        val band = Path()
        for (i in 0..steps) { val a = a0 + (a1 - a0) * i / steps; if (i == 0) band.moveTo(x(a), y(ref(a, 1.036))) else band.lineTo(x(a), y(ref(a, 1.036))) }
        for (i in steps downTo 0) { val a = a0 + (a1 - a0) * i / steps; band.lineTo(x(a), y(ref(a, -1.036))) }
        band.close(); drawPath(band, zone.copy(alpha = 0.6f))
        Growth.lines.forEach { (z, label) ->
            val path = Path()
            for (i in 0..steps) { val a = a0 + (a1 - a0) * i / steps; if (i == 0) path.moveTo(x(a), y(ref(a, z))) else path.lineTo(x(a), y(ref(a, z))) }
            drawPath(path, line.copy(alpha = if (z == 0.0) 0.9f else 0.4f), style = Stroke((if (z == 0.0) 2f else 1.2f).dp.toPx(),
                pathEffect = if (z == 0.0) null else PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
            drawText(measurer, label, Offset(right + 4.dp.toPx(), y(ref(a1, z)) - 7.dp.toPx()), small)
        }
        // Години отдолу.
        var yr = kotlin.math.ceil(a0).toInt()
        val every = if (a1 - a0 > 8) 2 else 1
        while (yr <= a1) {
            if (yr % every == 0) drawText(measurer, "$yr г.", Offset(x(yr.toDouble()) - 8.dp.toPx(), bottom + 3.dp.toPx()), small)
            yr++
        }
        if (pts.isNotEmpty()) {
            val path = Path()
            pts.forEachIndexed { i, (a, v) -> if (i == 0) path.moveTo(x(a), y(v)) else path.lineTo(x(a), y(v)) }
            drawPath(path, ink, style = Stroke(2.5f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            pts.forEach { (a, v) ->
                val z = if (weight) Growth.zWeight(a, female, v) else Growth.zHeight(a, female, v)
                drawCircle(card, 6.dp.toPx(), Offset(x(a), y(v)))
                drawCircle(if (z < -1.881 || z > 1.881) red else ink, 4.dp.toPx(), Offset(x(a), y(v)))
            }
        }
    }
}
