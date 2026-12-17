package bg.anastasov.izsledvaniya.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateContentSize

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Sys
import bg.anastasov.izsledvaniya.data.status

/** A body system with its newest readings, for the home grid. */
class SysSummary(val sys: Sys, val readings: List<Pair<Reading, LabTest>>) {
    val bad = readings.filter { it.first.status().let { s -> s == Status.LOW || s == Status.HIGH } }
    val known = readings.count { it.first.status() != Status.UNKNOWN }
    val okCount = readings.count { it.first.status() == Status.OK }
    val isBad get() = bad.isNotEmpty()
    val note: String get() = when {
        bad.size == 1 -> { val r = bad[0].first; (if (r.status() == Status.LOW) "Ниско: " else "Високо: ") + Markers.nameOf(r.markerId) }
        bad.size > 1 -> "${bad.size} за внимание"
        known == 0 -> "${readings.size} без норма"
        else -> "$okCount от $known в норма"
    }
    val score: String get() = if (isBad) "!" else "$okCount/$known"
}

fun summaries(profileId: String): List<SysSummary> {
    val latest = Store.latest(profileId)
    return Sys.entries.mapNotNull { s ->
        val rs = latest.values.filter { Markers.sysOf(it.first.markerId) == s }
        if (rs.isEmpty()) null else SysSummary(s, rs)
    }.sortedBy { if (it.isBad) 0 else 1 }
}

private fun ago(ms: Long): String {
    val min = ((System.currentTimeMillis() - ms) / 60000).coerceAtLeast(0)
    return when {
        min < 1 -> "току-що"
        min < 60 -> "преди $min мин"
        min < 60 * 24 -> "преди ${min / 60} ч"
        else -> "преди ${min / 60 / 24} дни"
    }
}

@Composable
fun HomeScreen() {
    val pid = Store.current.value
    val tests = Store.testsOf(pid)
    val last = tests.firstOrNull()
    val newest = Store.tests.filter { it.profileId == pid }.maxByOrNull { it.added }
    val sums = summaries(pid)
    val person = Store.profiles.firstOrNull { it.id == pid }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // Синята плочка (вариант В): човекът, лекарствата за днес за отмятане и бързите бутони.
            HomeTile(pid)

            UpdateCard(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp))

            if (newest != null && System.currentTimeMillis() - newest.added < 3L * 24 * 3600 * 1000) {
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).fillMaxWidth().soft(shape).clip(shape).background(C.card)
                        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp).appear(0),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(C.red))
                    Column(Modifier.weight(1f)) {
                        T("Нови резултати", 15.sp, 700, C.ink)
                        T("${newest.lab} · ${if (newest.source == "Сайт") "свалени" else "добавени"} ${ago(newest.added)}", 12.sp, 500, C.muted)
                        val what = androidx.compose.runtime.remember(newest.id) { newsInWords(newest) }
                        if (what.isNotEmpty()) T(what, 13.sp, 700, C.ink, Modifier.padding(top = 4.dp), line = 18.sp)
                    }
                    Box(Modifier.clip(CircleShape).background(C.ink).tap { Ui.go(Screen.Test(newest.id)) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        T("Отвори", 14.sp, 700, C.paper)
                    }
                }
            }

            if (sums.isEmpty()) {
                EmptyHome()
            } else {
                SearchBar(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp))
                DoctorCard(pid, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
                Favorites(pid)
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                    T("По системи", 22.sp, 900, C.ink, Modifier.weight(1f))
                    val labs = tests.map { it.lab }.distinct().size
                    T(if (labs == 1) "1 лаборатория" else "$labs лаборатории", 13.sp, 700, C.blueText)
                }
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sums.chunked(2).forEachIndexed { row, pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEachIndexed { i, s -> SysTile(s, Modifier.weight(1f).appear(row * 2 + i + 1)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            NextVisit(pid, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp))
            Spacer(Modifier.height(20.dp))
        }
        BottomBar(active = "home")
    }
}

@Composable
fun SysTile(s: SysSummary, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    val col = if (s.isBad) C.redText else C.blueText
    Column(
        modifier.height(118.dp).soft(shape).clip(shape).background(C.card)
            .border(2.dp, if (s.isBad) C.red else C.card, shape)
            .tap(scaleTo = 0.97f) { Ui.go(Screen.System(s.sys)) }.padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            IconTile(Ico.forSys(s.sys.icon), s.isBad)
            Spacer(Modifier.weight(1f))
            T(s.score, 20.sp, 900, col)
        }
        Column {
            T(s.sys.title, 16.sp, 700, C.ink, maxLines = 1)
            T(s.note, 12.sp, 500, if (s.isBad) C.redText else C.muted, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyHome() {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Как да добавиш изследване", 22.sp, 900, C.ink, Modifier.padding(bottom = 4.dp))
        val a = LocalAdd.current
        AddOption(Ico.SLIP, "Снимай картончето", "Приложението само влиза в сайта на лабораторията и взима резултатите", 0) { a.slip() }
        AddOption(Ico.CAMERA, "Снимай резултата", "Хартиеният лист с резултатите — разпознавам показателите", 1) { a.result() }
        AddOption(Ico.FILE, "PDF от имейла", "Избери PDF файла. Или натисни „Сподели“ върху него и избери Изследвания", 2) { a.pdf() }
    }
}

@Composable
fun AddOption(d: String, title: String, sub: String, index: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().appear(index).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        IconTile(d, false, 44.dp)
        Column(Modifier.weight(1f)) {
            T(title, 16.sp, 700, C.ink)
            T(sub, 13.sp, 500, C.muted, line = 18.sp)
        }
    }
}

@Composable
private fun SearchBar(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(50.dp).soft(CircleShape).clip(CircleShape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Search) }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Ico.SEARCH, C.muted, 18.dp)
        T("  Търси показател", 15.sp, 500, C.muted)
    }
}

/** "От миналия път: 3 по-добре, 1 по-зле" — opens the full summary and the report for the doctor. */
@Composable
private fun SummaryCard(pid: String, modifier: Modifier = Modifier) {
    val ch = bg.anastasov.izsledvaniya.data.Insights.changes(pid)
    val better = ch.count { it.trend == bg.anastasov.izsledvaniya.data.Trend.BETTER }
    val worse = ch.count { it.trend == bg.anastasov.izsledvaniya.data.Trend.WORSE && it.now.bad() }
    val stuck = ch.count { it.streak >= 2 }
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.fillMaxWidth().appear(0).clip(shape).background(C.ink).tap(scaleTo = 0.98f) { Ui.go(Screen.Summary) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.weight(1f)) {
            T("Обобщение и справка", 17.sp, 900, C.paper)
            val parts = listOfNotNull(
                better.takeIf { it > 0 }?.let { "$it по-добре" },
                worse.takeIf { it > 0 }?.let { "$it по-зле" },
                stuck.takeIf { it > 0 }?.let { "$it трайно извън" }
            )
            T(if (parts.isEmpty()) "Какво се промени · PDF за лекаря" else parts.joinToString(" · "), 13.sp, 500, C.inkSoft, maxLines = 1)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(C.sky), contentAlignment = Alignment.Center) { Icon(Ico.SUMMARY, C.ink, 20.dp, 2.4f) }
    }
}

/** „HDL падна · Витамин D се вдигна · 3 извън нормата“ – новото изследване спрямо предишното. */
fun newsInWords(t: bg.anastasov.izsledvaniya.data.LabTest): String {
    val parts = ArrayList<String>()
    var worse = 0; var better = 0
    val moves = ArrayList<String>()
    t.readings.filter { it.text == null }.forEach { r ->
        val prev = Store.history(t.profileId, r.markerId).lastOrNull { it.second.date < t.date }?.first ?: return@forEach
        val was = prev.status(); val now = r.status()
        val bad = { st: bg.anastasov.izsledvaniya.data.Status -> st == bg.anastasov.izsledvaniya.data.Status.LOW || st == bg.anastasov.izsledvaniya.data.Status.HIGH }
        when {
            !bad(was) && bad(now) -> { worse++; if (moves.size < 2) moves += "${Markers.nameOf(r.markerId)} ${if (r.value > prev.value) "се вдигна" else "падна"} извън нормата" }
            bad(was) && !bad(now) -> { better++; if (moves.size < 3) moves += "${Markers.nameOf(r.markerId)} се оправи" }
        }
    }
    parts += moves
    val out = t.readings.count { val st = it.status(); st == bg.anastasov.izsledvaniya.data.Status.LOW || st == bg.anastasov.izsledvaniya.data.Status.HIGH }
    if (out > 0) parts += "$out извън нормата – покажи ги на лекаря"
    else parts += "всичко е в норма"
    return parts.joinToString(" · ")
}

/** „Влошава се 3 поредни пъти“: показатели, които се движат към края на нормата или извън нея. */
@Composable
private fun DriftCard(pid: String, modifier: Modifier = Modifier) {
    val hits = androidx.compose.runtime.remember(pid, Store.tests.size) { bg.anastasov.izsledvaniya.data.Drift.of(pid) }
    if (hits.isEmpty()) return
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxWidth().appear(1).soft(shape).clip(shape).background(C.card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(C.redSoft), contentAlignment = Alignment.Center) { Icon(Ico.UP, C.redText, 18.dp, 2.4f) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                T("Влошава се 3 поредни пъти", 16.sp, 900, C.ink)
                T("Още може да е в норма — но посоката е лоша", 12.sp, 500, C.muted)
            }
        }
        hits.take(5).forEach { h ->
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(C.paper).tap(scaleTo = 0.98f) { Ui.go(Screen.Marker(h.markerId)) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    T(bg.anastasov.izsledvaniya.data.Markers.nameOf(h.markerId), 14.sp, 700, C.ink, maxLines = 1)
                    T(h.values.joinToString(" → ") { fmt(it) } + if (h.up) "  ↑" else "  ↓", 12.sp, 700, if (h.outside) C.redText else C.blueText, maxLines = 1)
                }
                if (h.outside) Box(Modifier.clip(CircleShape).background(C.redSoft).padding(horizontal = 10.dp, vertical = 4.dp)) { T("извън нормата", 11.sp, 700, C.redText) }
            }
        }
    }
}

/** The person's starred markers with a small line each. */
@Composable
private fun Favorites(pid: String) {
    val favs = Store.profile(pid).favorites.filter { Store.history(pid, it).isNotEmpty() }
    if (favs.isEmpty()) return
    T("Любими", 22.sp, 900, C.ink, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp))
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        favs.forEachIndexed { i, id ->
            val hist = Store.history(pid, id)
            val last = hist.last().first
            val bad = last.bad()
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.width(150.dp).appear(i).soft(shape).clip(shape).background(C.card)
                    .border(2.dp, if (bad) C.red else C.card, shape)
                    .tap(scaleTo = 0.97f) { Ui.go(Screen.Marker(id)) }.padding(14.dp)
            ) {
                T(Markers.nameOf(id), 13.sp, 700, C.muted, maxLines = 1)
                Row(verticalAlignment = Alignment.Bottom) {
                    T(last.text ?: fmt(last.value), 24.sp, 900, if (bad) C.redText else C.ink)
                    if (last.unit.isNotEmpty()) T(" " + last.unit, 11.sp, 500, C.muted, Modifier.padding(bottom = 3.dp), maxLines = 1)
                }
                Sparkline(hist.filter { it.first.text == null }.takeLast(8).map { it.first.value }, bad, Modifier.padding(top = 8.dp).fillMaxWidth().height(34.dp))
            }
        }
    }
}


/** Една доза за днес в синята плочка. */
private class DoseItem(val medId: Long, val slot: Long, val name: String, val time: String, val sub: String, val done: Boolean, val kind: bg.anastasov.izsledvaniya.apt.MedKind)

@Composable
private fun HomeTile(pid: String) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val apt = androidx.compose.runtime.remember { bg.anastasov.izsledvaniya.apt.Apt.state(ctx) }
    var people by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var all by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val person = Store.profile(pid)
    val main = Store.profiles.firstOrNull()?.id
    val today = java.time.LocalDate.now()
    // Дозите по график за днес – само за този човек (общите се броят към основния).
    val db = apt.db
    val mine = db.meds.filter { m -> m.plan != null && (m.owner == pid || (m.owner.isEmpty() && pid == main)) }
    val doses = bg.anastasov.izsledvaniya.apt.Slots.day(db.copy(meds = mine), today).map { d ->
        val t = bg.anastasov.izsledvaniya.apt.Slots.time(d.slot)
        val taken = bg.anastasov.izsledvaniya.apt.Slots.taken(db, d.med.id, d.slot)
        DoseItem(d.med.id, d.slot, d.med.name, "%d:%02d".format(t.hour, t.minute),
            listOf("${d.amount} ${d.med.form.unit}", d.med.strength).filter { it.isNotBlank() }.joinToString(" · "), taken != null, d.med.kind)
    }
    val done = doses.count { it.done }
    val days = listOf("Понеделник", "Вторник", "Сряда", "Четвъртък", "Петък", "Събота", "Неделя")
    val months = listOf("януари", "февруари", "март", "април", "май", "юни", "юли", "август", "септември", "октомври", "ноември", "декември")

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)).background(C.sky)
            .statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp)
            .animateContentSize()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).tap { people = !people }.padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(C.ink), contentAlignment = Alignment.Center) {
                    T(person.name.trim().take(1).uppercase(), 15.sp, 800, C.paper)
                }
                T(person.name.trim().split(" ").first().take(14), 15.sp, 700, C.ink, Modifier.padding(start = 10.dp, end = 4.dp), maxLines = 1)
                if (Store.profiles.size > 1) Icon(Ico.DOWN, C.ink, 16.dp, 2.4f)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).tap { Ui.go(Screen.MedCal) }, contentAlignment = Alignment.Center) { Icon(Ico.CAL, C.ink, 21.dp) }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).tap { Ui.go(Screen.Settings) }, contentAlignment = Alignment.Center) { Icon(Ico.GEAR, C.ink, 21.dp) }
        }
        if (people && Store.profiles.size > 1) Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.card)) {
            Store.profiles.forEach { p ->
                Row(Modifier.fillMaxWidth().tap { Store.current.value = p.id; Store.save(); people = false }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(p.name, 15.sp, if (p.id == pid) 900 else 600, C.ink, Modifier.weight(1f), maxLines = 1)
                    if (p.id == pid) Icon(Ico.CHECK, C.blueText, 16.dp)
                }
            }
        }

        T(if (doses.isEmpty()) "${days[today.dayOfWeek.value - 1].uppercase()}, ${today.dayOfMonth} ${months[today.monthValue - 1].uppercase()}" else "ЛЕКАРСТВА ДНЕС",
            13.sp, 800, C.ink, Modifier.padding(top = 22.dp), spacing = 1.sp)
        T(when {
            doses.isEmpty() -> "Днес"
            done == doses.size -> "Всичко е изпито"
            else -> "$done от ${doses.size} изпити"
        }, 44.sp, 900, C.ink, Modifier.padding(top = 2.dp), line = 48.sp, spacing = (-1).sp)

        if (doses.isEmpty()) {
            Row(
                Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).tap { Ui.tab(Screen.Apteka) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Ico.PILL, C.blueText, 20.dp)
                T("  Няма лекарства по график. Добави напомняне в аптечката.", 14.sp, 600, C.ink, Modifier.weight(1f), line = 19.sp)
            }
        } else Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = if (all) doses else doses.sortedBy { it.done }.take(4).sortedBy { it.slot }
            shown.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card)
                        .tap(scaleTo = 0.98f) { if (d.done) apt.undoTake(d.medId, d.slot) else apt.take(d.medId, d.slot) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Кръгче за отмятане – в цвета на вида.
                    val kc = when (d.kind) {
                        bg.anastasov.izsledvaniya.apt.MedKind.SUPP -> Color(0xFF17784B)
                        bg.anastasov.izsledvaniya.apt.MedKind.HOMEO -> Color(0xFF6A4BC4)
                        else -> C.blueText
                    }
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(if (d.done) kc else Color.Transparent).border(2.dp, kc, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { if (d.done) Icon(Ico.CHECK, Color.White, 16.dp, 3f) }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        T(d.name, 15.sp, 800, if (d.done) C.muted else C.ink, maxLines = 1)
                        T(d.sub, 12.sp, 500, C.muted, maxLines = 1)
                    }
                    T(d.time, 15.sp, 900, if (d.done) C.muted else C.ink)
                }
            }
            if (doses.size > 4) T(if (all) "По-малко" else "Още ${doses.size - 4}", 13.sp, 800, C.ink, Modifier.align(Alignment.CenterHorizontally).tap { all = !all }.padding(6.dp))
        }

        // Бързите бутони – четири еднакви.
        Row(Modifier.padding(top = 16.dp).fillMaxWidth()) {
            listOf(
                Triple(Ico.CHART, "Резултати") { Ui.tab(Screen.Results) },
                Triple(Ico.SUMMARY, "Обобщение") { Ui.go(Screen.Summary) },
                Triple(Ico.CAL, "Календар") { Ui.go(Screen.MedCal) },
                Triple(Ico.KIT, "Аптечка") { Ui.tab(Screen.Apteka) },
            ).forEach { (ic, label, go) ->
                Column(Modifier.weight(1f).tap(onClick = go), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(C.ink), contentAlignment = Alignment.Center) { Icon(ic, C.paper, 22.dp) }
                    T(label, 12.sp, 800, C.ink, Modifier.padding(top = 6.dp), maxLines = 1)
                }
            }
        }
    }
}
