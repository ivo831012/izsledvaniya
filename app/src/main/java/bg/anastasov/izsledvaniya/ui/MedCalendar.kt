package bg.anastasov.izsledvaniya.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.status
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Един и същ цвят за едно лекарство навсякъде – календар, графики. */
fun medColor(name: String): Color {
    val pal = listOf(0xFF7C5CD6, 0xFF1E9E6A, 0xFFE08A1E, 0xFFD6457C, 0xFF2C99D6, 0xFF8A6D3B, 0xFF0F8B8D, 0xFFB5523B)
    return Color(pal[Math.floorMod(name.trim().lowercase().hashCode(), pal.size)])
}

/** Данните за календара на един човек. */
private class CalData(
    val lanes: List<Lane>,
    /** ден → дози: (име, час, изпито?) – само за лекарствата с напомняне от аптечката. */
    val doses: (LocalDate) -> List<Triple<String, String, Boolean>>,
)

private class Lane(val name: String, val dose: String, val start: LocalDate, val end: LocalDate?) {
    fun on(d: LocalDate) = !d.isBefore(start) && (end == null || !d.isAfter(end))
}

private fun load(ctx: android.content.Context, pid: String): CalData {
    fun day(s: String) = runCatching { LocalDate.parse(s) }.getOrNull()
    val lanes = Store.medsOf(pid).mapNotNull { m -> day(m.start)?.let { Lane(m.name, m.dose, it, m.end?.let { e -> day(e) }) } }
        .sortedBy { it.start }
    val db = runCatching { bg.anastasov.izsledvaniya.apt.AptStore.load(ctx) }.getOrNull()
    val main = Store.profiles.firstOrNull()?.id
    val mine = db?.let { (it.meds + it.used).filter { m -> m.plan != null && (m.owner == pid || (m.owner.isEmpty() && pid == main)) } } ?: emptyList()
    val one = bg.anastasov.izsledvaniya.apt.Db(meds = mine, takes = db?.takes ?: emptyList())
    val now = LocalDateTime.now()
    val doses: (LocalDate) -> List<Triple<String, String, Boolean>> = { d ->
        if (d.isAfter(now.toLocalDate())) emptyList() else
            bg.anastasov.izsledvaniya.apt.Slots.day(one, d)
                .filter { dose ->
                    val added = java.time.Instant.ofEpochMilli(dose.med.added).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    !d.isBefore(added) && bg.anastasov.izsledvaniya.apt.Slots.time(dose.slot).isBefore(now)
                }
                .map { dose ->
                    val t = bg.anastasov.izsledvaniya.apt.Slots.taken(one, dose.med.id, dose.slot)
                    val tm = bg.anastasov.izsledvaniya.apt.Slots.time(dose.slot)
                    Triple(dose.med.name, "%d:%02d".format(tm.hour, tm.minute), t != null && !t.skipped)
                }
    }
    return CalData(lanes, doses)
}

/** Календар на приема: кое лекарство кога е пито, пропуснатите дози и изследванията. */
@Composable
fun MedCalendarScreen() {
    val ctx = LocalContext.current
    var pid by remember { mutableStateOf(Store.current.value) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var picked by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    val data = remember(pid, Store.meds.size) { load(ctx, pid) }
    val tests = Store.testsOf(pid).groupBy { it.date }
    val today = LocalDate.now()

    // Изпити дози за месеца.
    val (took, all) = remember(pid, month) {
        var a = 0; var t = 0
        for (i in 1..month.lengthOfMonth()) {
            val d = month.atDay(i); if (d.isAfter(today)) break
            data.doses(d).forEach { a++; if (it.third) t++ }
        }
        t to a
    }
    val lanesInMonth = data.lanes.filter { l -> !l.start.isAfter(month.atEndOfMonth()) && (l.end == null || !l.end.isBefore(month.atDay(1))) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTop("Календар на приема", "Какво кога си пил и изследванията", Ico.PILL)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (Store.profiles.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Store.profiles.forEach { p -> Pill(p.name, p.id == pid, { pid = p.id; picked = null }) }
            }
            val shape = RoundedCornerShape(22.dp)
            Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(C.blueSoft).tap { month = month.minusMonths(1) }, contentAlignment = Alignment.Center) { Icon(Ico.BACK, C.blueText, 16.dp) }
                    T("${bg.anastasov.izsledvaniya.apt.MonthNames[month.monthValue - 1]} ${month.year}", 17.sp, 900, C.ink, Modifier.weight(1f), align = TextAlign.Center)
                    Box(Modifier.size(36.dp).clip(CircleShape).background(C.blueSoft).tap { month = month.plusMonths(1) }, contentAlignment = Alignment.Center) {
                        Icon(Ico.BACK, C.blueText, 16.dp, modifier = Modifier.rotate(180f))
                    }
                }
                if (all > 0) T("Изпити дози: $took от $all (${took * 100 / all}%)", 12.sp, 700, if (took * 100 / all >= 90) C.blueText else C.redText,
                    Modifier.fillMaxWidth().padding(top = 6.dp), align = TextAlign.Center)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    bg.anastasov.izsledvaniya.apt.WeekShort.forEach { T(it, 11.sp, 700, C.muted, Modifier.weight(1f), align = TextAlign.Center) }
                }
                val lead = month.atDay(1).dayOfWeek.value - 1
                val rows = (lead + month.lengthOfMonth() + 6) / 7
                for (r in 0 until rows) Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    for (c in 0 until 7) {
                        val i = r * 7 + c - lead
                        if (i < 0 || i >= month.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(58.dp)); continue }
                        val d = month.atDay(i + 1)
                        val on = lanesInMonth.filter { it.on(d) }
                        val ds = data.doses(d)
                        val missed = ds.any { !it.third }
                        val hasTest = tests.containsKey(d.toString())
                        val sel = picked == d
                        Column(
                            Modifier.weight(1f).height(58.dp).padding(1.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) C.blueSoft else Color.Transparent).tap(scaleTo = 0.94f) { picked = d },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier.padding(top = 3.dp).size(26.dp).clip(CircleShape)
                                    .background(if (d == today) C.ink else Color.Transparent)
                                    .then(if (missed) Modifier.border(2.dp, C.red, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center
                            ) { T("${i + 1}", 12.sp, if (d == today) 900 else 700, if (d == today) C.paper else C.ink) }
                            Column(Modifier.padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                on.take(3).forEach { l ->
                                    // Лента: свързва се със съседните дни, ако лекарството продължава.
                                    val startCap = !l.on(d.minusDays(1)) || c == 0
                                    val endCap = !l.on(d.plusDays(1)) || c == 6
                                    Box(Modifier.fillMaxWidth().padding(start = if (startCap) 3.dp else 0.dp, end = if (endCap) 3.dp else 0.dp).height(4.dp)
                                        .clip(RoundedCornerShape(if (startCap || endCap) 2.dp else 0.dp)).background(medColor(l.name)))
                                }
                            }
                            if (hasTest) Box(Modifier.padding(top = 2.dp).size(6.dp).clip(CircleShape).background(C.sky))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(C.sky)); T(" изследване   ", 11.sp, 500, C.muted)
                    Box(Modifier.size(10.dp).clip(CircleShape).border(2.dp, C.red, CircleShape)); T(" пропусната доза", 11.sp, 500, C.muted)
                }
            }
            // Легенда: лекарствата през месеца.
            if (lanesInMonth.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lanesInMonth.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = 18.dp, height = 6.dp).clip(RoundedCornerShape(3.dp)).background(medColor(l.name)))
                        T(l.name, 13.sp, 700, C.ink, Modifier.padding(start = 8.dp).weight(1f), maxLines = 1)
                        T("от ${dateBg(l.start.toString())}" + (l.end?.let { " до ${dateBg(it.toString())}" } ?: ""), 11.sp, 500, C.muted)
                    }
                }
            } else T("Няма записани лекарства за този месец. Добави напомняне за прием в аптечката или запис в Лекарства.", 13.sp, 500, C.muted, line = 18.sp)

            picked?.let { d -> DayDetail(d, data, tests[d.toString()].orEmpty(), data.lanes.filter { it.on(d) }) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DayDetail(d: LocalDate, data: CalData, tests: List<LabTest>, lanes: List<Lane>) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T(dateBg(d.toString()), 18.sp, 900, C.ink)
        val ds = data.doses(d)
        if (lanes.isEmpty() && ds.isEmpty()) T("Не е пито нищо записано.", 13.sp, 500, C.muted)
        lanes.forEach { l ->
            val mine = ds.filter { it.first.equals(l.name, true) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(medColor(l.name)))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    T(l.name, 14.sp, 700, C.ink, maxLines = 1)
                    if (l.dose.isNotBlank()) T(l.dose, 11.sp, 500, C.muted, maxLines = 1)
                }
                mine.forEach { (_, t, ok) ->
                    Box(Modifier.padding(start = 4.dp).clip(CircleShape).background(if (ok) C.blueSoft else C.redSoft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        T((if (ok) "✓ " else "✗ ") + t, 11.sp, 700, if (ok) C.blueText else C.redText)
                    }
                }
            }
        }
        // Изследване в този ден: най-важното от него.
        tests.forEach { t ->
            Spacer(Modifier.height(4.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.blueSoft).tap(scaleTo = 0.98f) { Ui.go(Screen.Test(t.id)) }.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T("Изследване · ${t.lab} · ${t.readings.size} показателя", 14.sp, 900, C.ink)
                val bad = t.readings.filter { it.status() == Status.LOW || it.status() == Status.HIGH }
                if (bad.isEmpty()) T("Всичко е в норма.", 13.sp, 700, C.blueText)
                else bad.take(6).forEach { r ->
                    Row {
                        T(Markers.nameOf(r.markerId), 13.sp, 500, C.ink, Modifier.weight(1f), maxLines = 1)
                        T((r.text ?: fmt(r.value)) + (if (r.status() == Status.HIGH) " ↑" else " ↓"), 13.sp, 900, C.redText)
                    }
                }
                if (bad.size > 6) T("…и още ${bad.size - 6} извън нормата", 12.sp, 500, C.muted)
                if (lanes.isNotEmpty()) T("Тогава си взимал: " + lanes.joinToString(", ") { it.name }, 12.sp, 500, C.muted, line = 16.sp)
                T("Отвори изследването →", 12.sp, 700, C.blueText)
            }
        }
    }
}
