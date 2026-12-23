package bg.anastasov.izsledvaniya.ui

import androidx.compose.foundation.horizontalScroll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Sys
import bg.anastasov.izsledvaniya.data.status

/** One system up close: the latest value of every marker (with its date), every test over time, sharing. */
@Composable
fun SystemScreen(sys: Sys) {
    val pid = Store.current.value
    val sum = summaries(pid).firstOrNull { it.sys == sys }
    val readings = sum?.readings.orEmpty().sortedBy { (r, _) -> if (r.status() == Status.LOW || r.status() == Status.HIGH) 0 else 1 }
    val hist = remember(pid, sys, Store.tests.size) { bg.anastasov.izsledvaniya.data.Report.sysHistory(pid, sys) }
    var focus by remember(sys) { mutableStateOf(readings.firstOrNull()?.first?.markerId) }
    var all by remember(sys) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop(
            sys.title,
            if (sum == null) "Няма данни" else if (sum.isBad) "${sum.bad.size} от ${readings.size} за внимание" else "Всичко е в норма",
            Ico.forSys(sys.icon), sum?.isBad == true
        )
        if (readings.isNotEmpty()) ShareChoices(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), listOf(
            "Последните – картинка" to { c: android.content.Context -> bg.anastasov.izsledvaniya.data.Report.shareImage(c, bg.anastasov.izsledvaniya.data.Report.sysLatestImage(c, pid, sys)) },
            "Всички – таблица" to { c: android.content.Context -> bg.anastasov.izsledvaniya.data.Report.shareImage(c, bg.anastasov.izsledvaniya.data.Report.sysTableImage(c, pid, sys)) },
            "Текст" to { c: android.content.Context -> bg.anastasov.izsledvaniya.data.Report.shareText(c, bg.anastasov.izsledvaniya.data.Report.sysText(pid, sys)) },
        ))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (readings.isNotEmpty()) {
                SectionTitle("Последни стойности", sum?.lastDate?.let { "последно изследване ${dateBg(it)}" } ?: "")
                readings.forEachIndexed { i, (r, t) ->
                    RangeCard(r, Modifier.appear(i), caption = "${dateBg(t.date)}${if (t.lab.isNotBlank()) " · " + t.lab else ""}") { Ui.go(Screen.Marker(r.markerId)) }
                }
            }
            focus?.let { id ->
                val h = Store.history(pid, id)
                if (h.isNotEmpty()) {
                    // A chart only makes sense for numbers, not for "отрицателен".
                    if (h.any { it.first.text == null || it.first.text!!.any { c -> c.isDigit() } }) HistoryCard(Markers.nameOf(id), h)
                    MeaningCard(Markers.nameOf(id), h.last().first, h)
                }
            }
            if (hist.isNotEmpty()) {
                SectionTitle("Всички изследвания", if (hist.size == 1) "1 изследване" else "${hist.size} изследвания")
                val shown = if (all || hist.size <= 6) hist else hist.take(6)
                shown.forEachIndexed { i, (t, rs) -> SysTestCard(t, rs, Modifier.appear(i)) }
                if (hist.size > 6) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Pill(if (all) "По-малко" else "Още ${hist.size - 6}", false, { all = !all })
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        T(title, 20.sp, 900, C.ink, Modifier.weight(1f))
        if (sub.isNotEmpty()) T(sub, 12.sp, 700, C.blueText, maxLines = 1)
    }
}

/** Едно изследване в историята на системата: дата, лаборатория и стойностите само от тази система. */
@Composable
private fun SysTestCard(t: LabTest, rs: List<Reading>, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val bad = rs.count { it.status() == Status.LOW || it.status() == Status.HIGH }
    Column(
        modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Test(t.id)) }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(dateBg(t.date), 18.sp, 900, C.ink)
                T(t.lab.ifBlank { "Без лаборатория" }, 13.sp, 500, C.muted, maxLines = 1)
            }
            Box(Modifier.clip(CircleShape).background(if (bad > 0) C.redSoft else C.blueSoft).padding(horizontal = 12.dp, vertical = 6.dp)) {
                T(if (bad > 0) "$bad за внимание" else "В норма", 12.sp, 700, if (bad > 0) C.redText else C.blueText)
            }
        }
        Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(1.dp).background(C.line))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rs.forEach { r ->
                val st = r.status()
                val b = st == Status.LOW || st == Status.HIGH
                Row(verticalAlignment = Alignment.Bottom) {
                    T(Markers.nameOf(r.markerId), 14.sp, 600, C.ink, Modifier.weight(1f), maxLines = 1)
                    T((r.text ?: fmt(r.value)) + (if (st == Status.HIGH) " ↑" else if (st == Status.LOW) " ↓" else ""), 15.sp, 900, if (b) C.redText else C.blueText, maxLines = 1)
                    if (r.unit.isNotEmpty()) T(" " + r.unit, 11.sp, 500, C.muted, Modifier.padding(bottom = 1.dp), maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun HistoryCard(name: String, hist: List<Pair<Reading, LabTest>>) {
    val shape = RoundedCornerShape(18.dp)
    val shown = hist.takeLast(5)
    val max = shown.maxOf { it.first.value }.coerceAtLeast(1e-6)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(horizontal = 16.dp, vertical = 14.dp)) {
        T("$name във времето", 15.sp, 700, C.ink, Modifier.padding(bottom = 10.dp))
        Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            shown.forEachIndexed { i, (r, t) ->
                val st = r.status()
                val bad = st == Status.LOW || st == Status.HIGH
                val last = i == shown.lastIndex
                val bar = when { bad && last -> C.red; bad -> C.redBar; else -> C.zone }
                val grow = remember(r) { Animatable(0f) }
                LaunchedEffect(r) { grow.animateTo(1f, tween(500, delayMillis = 80 * i, easing = FastOutSlowInEasing)) }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    T(r.text ?: fmt(r.value), 14.sp, 900, if (bad) C.redText else C.blueText, maxLines = 1)
                    Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height((56f * (r.value / max).toFloat() * grow.value).coerceAtLeast(6f).dp).clip(RoundedCornerShape(10.dp)).background(bar))
                    T("${monthBg(t.date)} ${t.date.take(4)} · ${t.lab}", 11.sp, 500, C.muted, maxLines = 1, align = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun MeaningCard(name: String, r: Reading, hist: List<Pair<Reading, LabTest>>) {
    val m = Markers.byId[r.markerId]
    val st = r.status()
    val trend = if (hist.size >= 3) {
        val v = hist.takeLast(3).map { it.first.value }
        when {
            v[0] > v[1] && v[1] > v[2] -> "$name пада за трети път подред. "
            v[0] < v[1] && v[1] < v[2] -> "$name расте за трети път подред. "
            else -> ""
        }
    } else ""
    val body = buildString {
        val info = bg.anastasov.izsledvaniya.data.Info.of(r.markerId)
        append(m?.about ?: "Този показател го взех както е написан в резултата.").append(' ')
        append(trend)
        when (st) {
            Status.LOW -> if (!info?.low.isNullOrEmpty()) append(info!!.low).append(' ') else if (!m?.low.isNullOrEmpty()) append(m!!.low).append(' ') else append("Стойността е под нормата на лабораторията. ")
            Status.HIGH -> if (!info?.high.isNullOrEmpty()) append(info!!.high).append(' ') else if (!m?.high.isNullOrEmpty()) append(m!!.high).append(' ') else append("Стойността е над нормата на лабораторията. ")
            else -> {}
        }
        if (st == Status.LOW || st == Status.HIGH) append("Покажи графиката на личния лекар.")
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.ink).padding(horizontal = 16.dp, vertical = 14.dp)) {
        T("Какво значи това", 15.sp, 700, C.paper)
        T(body.trim(), 14.sp, 500, C.inkSoft, Modifier.padding(top = 4.dp), line = 20.sp)
    }
}

/** Every test, newest first. */
@Composable
fun ResultsScreen() {
    val pid = Store.current.value
    val allTests = Store.testsOf(pid)
    val labs = allTests.map { it.lab.trim().ifEmpty { "Без лаборатория" } }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }
    var lab by remember(pid) { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    val tests = if (lab.isEmpty()) allTests else allTests.filter { it.lab.trim().ifEmpty { "Без лаборатория" } == lab }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 22.dp)) {
                T("Резултати", 40.sp, 900, C.ink, line = 44.sp, spacing = (-1).sp)
                T(if (allTests.isEmpty()) "Още няма изследвания" else "${tests.size} изследвания · ${Store.profiles.firstOrNull { it.id == pid }?.name}", 15.sp, 500, C.muted, Modifier.padding(top = 2.dp, bottom = 16.dp))
            }
            if (allTests.isEmpty()) EmptyNote(Ico.FLASK, "Снимай листа от лабораторията, качи PDF или ги вземи направо от сайта ѝ.", "Добави изследване",
                Modifier.padding(horizontal = 20.dp)) { Ui.sheet = true }
            // Двойни изследвания: предложи да се слеят.
            val dups = remember(pid, Store.tests.size) { Store.dupPairs(pid) }
            dups.firstOrNull()?.let { (newer, older) ->
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.blueSoft).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(if (dups.size == 1) "Едно изследване е вкарано два пъти" else "${dups.size} изследвания са вкарани по два пъти", 15.sp, 700, C.ink)
                    T("${dateBg(older.date)} · ${sourceOf(older.source).second.lowercase()} и ${sourceOf(newer.source).second.lowercase()}. Ще ги слея в едно, без да губя показатели.", 13.sp, 500, C.ink, line = 18.sp)
                    Pill("Слей", true, {
                        val n = Store.mergeInto(older, newer.readings)
                        Store.deleteTest(newer.id)
                        Ui.toast = if (n == 0) "Слях ги" else "Слях ги – добавих $n показателя"
                    })
                }
            }
            // Филтър по клиника – падащо меню.
            if (labs.size > 1) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.card).animateContentSize()) {
                val arrow by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, label = "arr")
                Row(Modifier.fillMaxWidth().tap(scaleTo = 0.99f) { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ico.FILE, C.blueText, 20.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        T("Клиника", 12.sp, 700, C.muted)
                        T(lab.ifEmpty { "Всички клиники" }, 16.sp, 700, C.ink, maxLines = 1)
                    }
                    Icon(Ico.DOWN, C.muted, 18.dp, modifier = Modifier.graphicsLayer { rotationZ = arrow })
                }
                if (open) (listOf("" to allTests.size) + labs).forEach { (name, n) ->
                    val on = name == lab
                    Row(
                        Modifier.fillMaxWidth().background(if (on) C.blueSoft else androidx.compose.ui.graphics.Color.Transparent).tap { lab = name; open = false }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        T(name.ifEmpty { "Всички клиники" }, 15.sp, if (on) 700 else 500, if (on) C.blueText else C.ink, Modifier.weight(1f), maxLines = 1)
                        T("$n", 13.sp, 700, C.muted)
                        if (on) Icon(Ico.CHECK, C.blueText, 16.dp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tests.isNotEmpty() || Store.visitsOf(pid).isNotEmpty())
                    BigButton("Хронология — всичко подред", Ico.LIST, onClick = { Ui.go(Screen.Timeline) }, bg = C.blueSoft, fg = C.blueText)
                tests.forEachIndexed { i, t ->
                    val bad = t.readings.count { it.status() == Status.LOW || it.status() == Status.HIGH }
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Test(t.id)) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            T(dateBg(t.date), 22.sp, 900, C.ink)
                            T("${t.lab} · ${t.readings.size} показателя", 13.sp, 500, C.muted)
                            SourceLine(t.source, t.added, Modifier.padding(top = 4.dp))
                        }
                        Box(Modifier.clip(CircleShape).background(if (bad > 0) C.redSoft else C.blueSoft).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            T(if (bad > 0) "$bad за внимание" else "В норма", 13.sp, 700, if (bad > 0) C.redText else C.blueText)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
        BottomBar(active = "results")
    }
}

/** Бутон „Сподели“ и под него възможностите. */
@Composable
fun ShareChoices(modifier: Modifier, options: List<Pair<String, (android.content.Context) -> Unit>>) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.clip(CircleShape).background(C.blueSoft).tap { open = !open }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.SHARE, C.blueText, 16.dp); T("  Сподели", 14.sp, 700, C.blueText)
        }
        if (open) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (label, act) -> Pill(label, false, { runCatching { act(ctx) }.onFailure { Ui.toast = "Не успях да го подготвя" }; open = false }) }
        }
    }
}

/** Откъде е изследването: иконка и надпис. */
fun sourceOf(src: String): Pair<String, String> = when (src) {
    "Сайт" -> Ico.GLOBE to "От сайта на лабораторията"
    "PDF" -> Ico.FILE to "От PDF"
    "Снимка" -> Ico.CAMERA to "От снимка"
    "Снимки" -> Ico.CAMERA to "От снимки"
    "Ръчно", "" -> Ico.EDIT to "Въведено ръчно"
    else -> Ico.FILE to src
}

/** „🌐 От сайта на лабораторията · добавено 16.12.2026, 10:23“ като малко хапче. */
@Composable
fun SourceLine(src: String, added: Long, modifier: Modifier = Modifier) {
    val (ic, label) = sourceOf(src)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(CircleShape).background(C.blueSoft).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ic, C.blueText, 13.dp)
            T(label, 11.sp, 700, C.blueText, Modifier.padding(start = 5.dp), maxLines = 1)
        }
        T("  ${addedAt(added)}", 11.sp, 500, C.muted, maxLines = 1)
    }
}

/** Кога е добавено изследването в приложението: „15.12.2026, 14:32“. */
fun addedAt(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm"))

/** One test with every value on its range. */
@Composable
fun TestScreen(id: String) {
    val t = Store.tests.firstOrNull { it.id == id }
    if (t == null) { LaunchedEffect(Unit) { Ui.back() }; return }
    var confirm by remember { mutableStateOf(false) }
    val groups = t.readings.groupBy { Markers.sysOf(it.markerId) }.toList().sortedBy { it.first.ordinal }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop(dateBg(t.date), "${t.lab} · ${t.readings.size} показателя", action = {
            RoundButton(Ico.TRASH, "Изтрий", { confirm = true }, fg = C.redText)
        })
        SourceLine(t.source, t.added, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp))
        ShareChoices(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), listOf(
            "Картинка" to { c: android.content.Context -> bg.anastasov.izsledvaniya.data.Report.shareImage(c, bg.anastasov.izsledvaniya.data.Report.testImage(c, t)) },
            "Само извън нормата" to { c: android.content.Context -> bg.anastasov.izsledvaniya.data.Report.shareImage(c, bg.anastasov.izsledvaniya.data.Report.testImage(c, t, onlyBad = true)) },
            "Текст" to { c: android.content.Context -> bg.anastasov.izsledvaniya.data.Report.shareText(c, bg.anastasov.izsledvaniya.data.Report.testText(t)) },
        ))
        if (confirm) {
            Row(
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.redSoft).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                T("Да изтрия ли изследването?", 15.sp, 700, C.redText, Modifier.weight(1f))
                Pill("Не", false, { confirm = false })
                Box(Modifier.height(40.dp).clip(CircleShape).background(C.red).tap {
                    val back = Store.removeTest(t.id); Ui.back()
                    back?.let { Ui.deleted("Изследването от ${dateBg(t.date)} е изтрито", it) }
                }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    T("Изтрий", 14.sp, 700, androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Редактирай", Ico.NOTE, onClick = { Ui.go(Screen.Review(Draft(t.readings, t.date, t.lab, t.source, null, editId = t.id))) },
                    modifier = Modifier.weight(1f), bg = C.blueSoft, fg = C.blueText)
            }
            CriticalCard(t.readings, t.date, t.profileId)
            ExplainCard(t)
            AlertsCard(t)
            DerivedCard(t)
            TestNoteCard(t.id, t.note)
            TestConditionsCard(t)
            if (Store.testsOf(t.profileId).size > 1) {
                BigButton("Сравни с друго изследване", Ico.COMPARE, onClick = { Ui.go(Screen.Compare(t.id)) }, bg = C.blueSoft, fg = C.blueText)
            }
            var i = 0
            groups.forEach { (sys, rs) ->
                T(sys.title, 18.sp, 900, C.ink, Modifier.padding(top = 6.dp))
                rs.forEach { r -> RangeCard(r, Modifier.appear(i++)) { Ui.go(Screen.Marker(r.markerId)) } }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}


/** What this test changed for the worse, with a tap to each marker. */
@Composable
fun AlertsCard(t: bg.anastasov.izsledvaniya.data.LabTest) {
    // Опасните стойности вече са в червената карта най-горе.
    val crit = bg.anastasov.izsledvaniya.data.Critical.of(t).map { it.markerId }
    val al = bg.anastasov.izsledvaniya.data.Alerts.forTest(t).filter { it.first !in crit }
    if (al.isEmpty()) return
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.redSoft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("Внимание", 17.sp, 900, C.redText)
        al.forEach { (id, text) ->
            Row(Modifier.fillMaxWidth().tap(scaleTo = 0.98f) { Ui.go(Screen.Marker(id)) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(C.red))
                T("  $text", 14.sp, 700, C.ink, Modifier.weight(1f), line = 19.sp)
                T("›", 18.sp, 900, C.redText)
            }
        }
        T("Едно отклонение често е случайно. Кажи на лекаря, ако се повтаря.", 12.sp, 500, C.muted, line = 16.sp)
    }
}

/** "Какво казва това изследване": one short paragraph in plain words. */
@Composable
fun ExplainCard(t: bg.anastasov.izsledvaniya.data.LabTest) {
    val nums = t.readings
    if (nums.isEmpty()) return
    val bad = nums.filter { it.status() == Status.LOW || it.status() == Status.HIGH }
    fun word(r: bg.anastasov.izsledvaniya.data.Reading): String {
        val d = bg.anastasov.izsledvaniya.data.Insights.distance(r)
        val how = when { r.text != null -> ""; d < 0.15 -> "леко "; d > 0.6 -> "силно "; else -> "" }
        return how + if (r.status() == Status.HIGH) (if (r.text != null) "положителен" else "висок") else "нисък"
    }
    val text = buildString {
        if (bad.isEmpty()) append("Всички ${nums.size} показателя са в норма. ")
        else {
            append("${nums.size - bad.size} от ${nums.size} показателя са в норма. ")
            append("Извън нормата: ")
            append(bad.sortedByDescending { bg.anastasov.izsledvaniya.data.Insights.distance(it) }.joinToString(", ") { "${Markers.nameOf(it.markerId).lowercase()} (${word(it)})" })
            append(". ")
            val systems = bad.map { Markers.sysOf(it.markerId).title }.distinct()
            if (systems.size == 1 && bad.size > 1) append("Всички са от една група — ${systems[0].lowercase()}. ")
            val strong = bad.filter { bg.anastasov.izsledvaniya.data.Insights.distance(it) > 0.6 || bg.anastasov.izsledvaniya.data.Critical.of(it) != null }
            if (strong.isNotEmpty()) append("Покажи резултата на лекар.") else append("Отклоненията са малки — често се оправят сами или с малки промени.")
        }
        val why = t.readings.flatMap { bg.anastasov.izsledvaniya.data.Personal.why(t.profileId, t, it.markerId) }
        if (why.isNotEmpty()) append(" Част от стойностите може да са от деня на изследването или от лекарствата.")
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (bad.isEmpty()) C.blueSoft else C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T("Какво казва изследването", 16.sp, 900, C.ink)
        T(text.trim(), 15.sp, 500, C.ink, line = 22.sp)
    }
}
