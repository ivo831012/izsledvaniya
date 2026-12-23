package bg.anastasov.izsledvaniya.ui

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Change
import bg.anastasov.izsledvaniya.data.Insights
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.Report
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Trend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What changed since last time: better, worse, and what keeps being out of range. */
@Composable
fun SummaryScreen(top: Boolean = true) {
    val pid = Store.current.value
    val changes = Insights.changes(pid)
    val worse = changes.filter { it.trend == Trend.WORSE && it.now.bad() }
    val stuck = changes.filter { it.streak >= 2 && it !in worse }
    val newBad = changes.filter { it.trend == Trend.NEW && it.now.bad() }
    val better = changes.filter { it.trend == Trend.BETTER }
    val okNow = changes.count { !it.now.bad() }
    val person = Store.profile(pid)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        if (top) ScreenTop("Обобщение", "${person.name} · ${changes.size} показателя", Ico.SUMMARY)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CountTile("${better.size}", "по-добре", C.blueText, C.blueSoft, Modifier.weight(1f).appear(0))
                CountTile("${worse.size}", "по-зле", C.redText, C.redSoft, Modifier.weight(1f).appear(1))
                CountTile("$okNow", "в норма", C.ink, C.card, Modifier.weight(1f).appear(2))
            }
            ReportCard()
            if (changes.isEmpty()) EmptyNote(Ico.SUMMARY, "Обобщението се прави от изследванията ти. Добави първото.", "Добави изследване") { Ui.sheet = true }
            Section("По-зле от миналия път", "Отдалечиха се от нормата", worse, 3)
            Section("Трайно извън нормата", "В поне две изследвания подред", stuck, 3 + worse.size)
            Section("Нови извън нормата", "Мерени за първи път", newBad, 3 + worse.size + stuck.size)
            Section("По-добре", "Приближиха се или влязоха в нормата", better, 3 + worse.size + stuck.size + newBad.size)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CountTile(n: String, label: String, fg: Color, bg: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.soft(shape).clip(shape).background(bg).padding(14.dp)) {
        T(n, 32.sp, 900, fg, line = 34.sp)
        T(label, 13.sp, 700, fg)
    }
}

@Composable
private fun Section(title: String, sub: String, items: List<Change>, start: Int) {
    if (items.isEmpty()) return
    Column(Modifier.padding(top = 8.dp)) {
        T(title, 18.sp, 900, C.ink)
        T(sub, 13.sp, 500, C.muted)
    }
    items.sortedByDescending { Insights.distance(it.now) }.forEachIndexed { i, c -> ChangeRow(c, Modifier.appear(start + i)) }
}

@Composable
fun ChangeRow(c: Change, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val bad = c.now.bad()
    Row(
        modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Marker(c.markerId)) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val up = c.before != null && c.now.text == null && c.before.text == null && c.now.value > c.before.value
        val down = c.before != null && c.now.text == null && c.before.text == null && c.now.value < c.before.value
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(when (c.trend) { Trend.BETTER -> C.blueSoft; Trend.WORSE -> C.redSoft; else -> C.paper }),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (up) Ico.UP else if (down) Ico.DOWNARROW else Ico.DOTS, when (c.trend) { Trend.BETTER -> C.blueText; Trend.WORSE -> C.redText; else -> C.muted }, 18.dp, 2.4f)
        }
        Column(Modifier.weight(1f)) {
            T(Markers.nameOf(c.markerId), 15.sp, 700, C.ink, maxLines = 1)
            T(
                (if (c.before != null) "беше ${c.before.text ?: fmt(c.before.value)} → " else "") + dateBg(c.nowTest.date) +
                    (if (c.streak >= 2) " · ${c.streak}× подред" else ""),
                12.sp, 500, C.muted, maxLines = 1
            )
        }
        T(c.now.text ?: fmt(c.now.value), 18.sp, 900, if (bad) C.redText else C.blueText)
    }
}

/** A PDF for the doctor: period, what to include, then share it (Viber, имейл, печат). */
@Composable
fun ReportCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var years by remember { mutableStateOf(3) }
    var flagged by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.ink).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Справка за лекаря", 18.sp, 900, C.paper)
        T("PDF с профила, всички стойности спрямо нормата, предишните резултати и графики.", 13.sp, 500, C.inkSoft, line = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "1 година", 3 to "3 години", 0 to "Всичко").forEach { (y, l) -> DarkPill(l, years == y) { years = y } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DarkPill("Всички показатели", !flagged) { flagged = false }
            DarkPill("Само извън нормата", flagged) { flagged = true }
        }
        BigButton("Направи и изпрати", Ico.SHARE, onClick = {
            scope.launch {
                Ui.busy = "Правя справката…"
                val f = runCatching { withContext(Dispatchers.IO) { Report.build(ctx, Store.current.value, years, flagged) } }.getOrNull()
                Ui.busy = null
                if (f == null) Ui.toast = "Справката не стана — опитай пак" else Report.share(ctx, f)
            }
        })
    }
}

@Composable
private fun DarkPill(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(38.dp).clip(CircleShape).then(if (on) Modifier.background(C.sky) else Modifier.border(1.5.dp, C.inkSoft.copy(alpha = 0.5f), CircleShape))
            .tap(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { T(text, 13.sp, 700, if (on) C.ink else C.paper) }
}

/** Two tests side by side, marker by marker, with the change in %. */
@Composable
fun CompareScreen(a: String, b: String?) {
    val pid = Store.current.value
    val ta = Store.tests.firstOrNull { it.id == a } ?: run { LaunchedEffect(Unit) { Ui.back() }; return }
    val others = Store.testsOf(pid).filter { it.id != a }
    var pick by remember(a) { mutableStateOf(b ?: others.firstOrNull { it.date < ta.date }?.id ?: others.firstOrNull()?.id) }
    val tb = Store.tests.firstOrNull { it.id == pick }
    // Older on the left, newer on the right.
    val old: LabTest?
    val new: LabTest
    if (tb == null || tb.date + tb.added <= ta.date + ta.added) { old = tb; new = ta } else { old = ta; new = tb }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Сравнение", if (old == null) "Няма друго изследване за сравнение" else "${dateBg(old.date)} → ${dateBg(new.date)}", Ico.COMPARE)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (others.isNotEmpty()) {
                T("Сравни с", 13.sp, 700, C.muted)
                Row(Modifier.fillMaxWidth().then(Modifier), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(others.size) { i -> val t = others[i]; Pill("${dateBg(t.date)} · ${t.lab}", t.id == pick, { pick = t.id }) }
                    }
                }
            }
            if (old != null) {
                val ids = (new.readings.map { it.markerId } + old.readings.map { it.markerId }).distinct()
                    .sortedWith(compareBy({ Markers.sysOf(it).ordinal }, { Markers.nameOf(it) }))
                val both = ids.count { id -> old.readings.any { it.markerId == id } && new.readings.any { it.markerId == id } }
                T("$both общи показателя", 13.sp, 700, C.blueText, Modifier.padding(top = 4.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    T("", 12.sp, 700, C.muted, Modifier.weight(1f))
                    T(dateBg(old.date), 12.sp, 700, C.muted, Modifier.width(78.dp))
                    T(dateBg(new.date), 12.sp, 700, C.muted, Modifier.width(78.dp))
                    T("", 12.sp, 700, C.muted, Modifier.width(56.dp))
                }
                ids.forEachIndexed { i, id ->
                    CompareRow(id, old.readings.firstOrNull { it.markerId == id }, new.readings.firstOrNull { it.markerId == id }, Modifier.appear(i))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CompareRow(id: String, old: Reading?, n: Reading?, modifier: Modifier) {
    // Две лаборатории с различни единици: старата стойност в единицата на новата.
    val o = if (old != null && n != null) bg.anastasov.izsledvaniya.data.Units.to(old, n.unit) else old
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Marker(id)) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        T(Markers.nameOf(id), 14.sp, 700, C.ink, Modifier.weight(1f), maxLines = 1)
        T(o?.let { it.text ?: fmt(it.value) } ?: "—", 15.sp, 700, if (o?.bad() == true) C.redText else C.muted, Modifier.width(64.dp), maxLines = 1)
        T(n?.let { it.text ?: fmt(it.value) } ?: "—", 15.sp, 900, if (n?.bad() == true) C.redText else C.ink, Modifier.width(64.dp), maxLines = 1)
        val pct = if (o != null && n != null && o.text == null && n.text == null && o.value != 0.0) (n.value - o.value) / Math.abs(o.value) * 100 else null
        val better = if (o != null && n != null) Insights.distance(n) < Insights.distance(o) else null
        val worse = if (o != null && n != null) Insights.distance(n) > Insights.distance(o) else null
        Box(Modifier.width(56.dp), contentAlignment = Alignment.CenterEnd) {
            if (pct != null) {
                val col = when { better == true -> C.blueText; worse == true -> C.redText; else -> C.muted }
                val bg = when { better == true -> C.blueSoft; worse == true -> C.redSoft; else -> C.paper }
                Box(Modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    T((if (pct > 0) "+" else if (pct < 0) "−" else "") + fmt(Math.abs(Math.round(pct).toDouble())) + "%", 12.sp, 900, col, maxLines = 1)
                }
            }
        }
    }
}

/** Find any marker by name or nickname. */
@Composable
fun SearchScreen() {
    val pid = Store.current.value
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val latest = Store.latest(pid)
    val needle = q.trim().lowercase()
    fun match(id: String): Boolean {
        if (needle.isEmpty()) return true
        val m = Markers.byId[id]
        return Markers.nameOf(id).lowercase().contains(needle) || id.contains(needle) ||
            (m?.aliases?.any { it.lowercase().contains(needle) } == true)
    }
    val have = latest.keys.filter(::match).sortedBy { Markers.nameOf(it) }
    val rest = if (needle.isEmpty()) emptyList() else Markers.all.map { it.id }.filter { it !in latest && match(it) }.take(20)
    // Търсене навсякъде: лекарства (и от аптечката), прегледи и текст в документите.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cabinet = remember { runCatching { bg.anastasov.izsledvaniya.apt.AptStore.load(ctx).meds }.getOrDefault(emptyList()) }
    val medHits = if (needle.length < 2) emptyList() else
        (Store.medsOf(pid).map { it.name to (it.dose.ifBlank { "Лекарства" }) } +
            cabinet.map { it.name to (listOf(it.kind.title, it.strength).filter { s -> s.isNotBlank() }.joinToString(" · ") + " · в аптечката") })
            .filter { it.first.lowercase().contains(needle) }.distinctBy { it.first.lowercase() }.take(8)
    val visitHits = if (needle.length < 2) emptyList() else Store.visitsOf(pid).filter { v ->
        listOf(v.specialty, v.kind, v.doctor, v.place, v.reason, v.notes).any { it.lowercase().contains(needle) }
    }.take(8)
    val docHits = if (needle.length < 3) emptyList() else Store.visitsOf(pid).flatMap { v -> v.files.map { v to it } }
        .filter { (_, a) -> a.text.lowercase().contains(needle) || a.name.lowercase().contains(needle) }.take(8)

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoundButton(Ico.BACK, "Назад", { Ui.back() })
            Row(
                Modifier.weight(1f).height(50.dp).clip(CircleShape).background(C.card).border(2.dp, C.sky, CircleShape).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Ico.SEARCH, C.muted, 18.dp)
                Box(Modifier.weight(1f).padding(start = 10.dp)) {
                    if (q.isEmpty()) T("Показател, лекарство, преглед…", 16.sp, 500, C.muted, maxLines = 1)
                    BasicTextField(
                        q, { q = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                        textStyle = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 16.sp, color = C.ink),
                        cursorBrush = SolidColor(C.sky)
                    )
                }
                if (q.isNotEmpty()) Box(Modifier.size(32.dp).clip(CircleShape).tap { q = "" }, contentAlignment = Alignment.Center) { Icon(Ico.CLOSE, C.muted, 14.dp) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (have.isEmpty() && rest.isEmpty() && medHits.isEmpty() && visitHits.isEmpty() && docHits.isEmpty())
                T(if (latest.isEmpty() && needle.isEmpty()) "Търси показател, лекарство, преглед или дума в документите." else "Нищо не намерих за „$q“.", 15.sp, 500, C.muted, Modifier.padding(top = 12.dp))
            if (medHits.isNotEmpty()) {
                T("Лекарства и добавки", 13.sp, 700, C.muted, Modifier.padding(top = 6.dp))
                medHits.forEach { (n, sub) -> SearchHit(Ico.PILL, n, sub) {
                    if (sub.endsWith("в аптечката")) { bg.anastasov.izsledvaniya.apt.Apt.want = "cabinet"; Ui.tab(Screen.Apteka) } else openTaking()
                } }
            }
            if (visitHits.isNotEmpty()) {
                T("Прегледи", 13.sp, 700, C.muted, Modifier.padding(top = 6.dp))
                visitHits.forEach { v -> SearchHit(Ico.STETH, listOf(v.specialty, v.kind).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "Преглед" },
                    listOf(dateBg(v.date), v.doctor, v.reason).filter { it.isNotBlank() }.joinToString(" · ")) { Ui.go(Screen.Visit(v.id)) } }
            }
            if (docHits.isNotEmpty()) {
                T("В документите", 13.sp, 700, C.muted, Modifier.padding(top = 6.dp))
                docHits.forEach { (v, a) ->
                    val i = a.text.lowercase().indexOf(needle)
                    val snip = if (i < 0) a.name else "…" + a.text.substring((i - 30).coerceAtLeast(0), (i + needle.length + 50).coerceAtMost(a.text.length)).replace('\n', ' ') + "…"
                    SearchHit(Ico.FILE, (v.specialty.ifBlank { v.kind }) + " · " + dateBg(v.date), snip) { openFile(ctx, a) }
                }
            }
            if (have.isNotEmpty() && (medHits.isNotEmpty() || visitHits.isNotEmpty() || docHits.isNotEmpty())) T("Показатели", 13.sp, 700, C.muted, Modifier.padding(top = 6.dp))
            have.forEachIndexed { i, id ->
                val (r, t) = latest.getValue(id)
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().appear(i).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Marker(id)) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        T(Markers.nameOf(id), 15.sp, 700, C.ink, maxLines = 1)
                        T("${Markers.sysOf(id).title} · ${dateBg(t.date)}", 12.sp, 500, C.muted, maxLines = 1)
                    }
                    T(r.text ?: fmt(r.value), 17.sp, 900, if (r.bad()) C.redText else C.blueText)
                    if (id in Store.profile(pid).favorites) Icon(Ico.STAR, Color(0xFFFFC53D), 16.dp, 2f, Modifier.padding(start = 8.dp), fill = true)
                }
            }
            if (rest.isNotEmpty()) {
                T("Още не са мерени", 13.sp, 700, C.muted, Modifier.padding(top = 10.dp))
                rest.forEach { id ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        T(Markers.nameOf(id), 14.sp, 500, C.muted, Modifier.weight(1f))
                        T(Markers.sysOf(id).title, 12.sp, 500, C.muted)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}


@Composable
private fun SearchHit(ic: String, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).tap(scaleTo = 0.98f, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(ic, C.blueText, 20.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            T(title, 15.sp, 700, C.ink, maxLines = 1)
            T(sub, 12.sp, 500, C.muted, maxLines = 2)
        }
    }
}
