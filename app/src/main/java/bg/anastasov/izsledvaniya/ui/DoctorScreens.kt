package bg.anastasov.izsledvaniya.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.*
import java.time.LocalDate

/** Едно нещо за „Сега“ на таблото. */
private class Todo(val icon: String, val title: String, val sub: String, val urgent: Boolean, val go: () -> Unit)

/** Какво е важно сега – общо за таблото и за картата на началния екран. */
@Composable
private fun todos(pid: String): List<Todo> {
    val ctx = LocalContext.current
    return remember(pid, Store.tests.size, Store.visits.size, Store.vitals.size, Store.extra.size) {
        val out = ArrayList<Todo>()
        bg.anastasov.izsledvaniya.data.Critical.now(pid).forEach { h ->
            out += Todo(Ico.ALERT, "Обади се на лекар днес: ${h.name} ${h.shown}", h.why, true) { Ui.go(Screen.Marker(h.markerId)) }
        }
        val (stale, drift) = runCatching { Drift.of(pid) }.getOrDefault(emptyList()).partition { it.old }
        if (stale.isNotEmpty()) out += Todo(Ico.REFRESH, "Провери пак: " + stale.take(3).joinToString(", ") { Markers.nameOf(it.markerId) },
            "Влошаваше се 3 поредни пъти до ${stale.maxOf { it.lastTest.date }.take(4)} г. и оттогава не е изследвано", false) { Ui.go(Screen.Marker(stale.first().markerId)) }
        if (drift.isNotEmpty()) out += Todo(Ico.UP, "Влошава се: " + drift.take(3).joinToString(", ") { Markers.nameOf(it.markerId) },
            "3 поредни изследвания в лоша посока", drift.any { it.outside }) { Ui.go(Screen.Marker(drift.first().markerId)) }
        val next = NextTests.of(pid)
        if (next.isNotEmpty()) out += Todo(Ico.LIST, "Време е за изследване (${next.size})", next.take(3).joinToString(", ") { Markers.nameOf(it.markerId) }, false) { Ui.go(Screen.NextTests) }
        val taking = Store.medsOf(pid).filter { it.end == null }.map { it.name }
        val clash = Interactions.check(taking).firstOrNull()
        if (clash != null) out += Todo(Ico.SHIELD, "${clash.a} + ${clash.b}", clash.text, clash.level == Interactions.Level.HIGH) { openTaking() }
        // Аптечката: изтичащи и свършващи.
        runCatching {
            val db = bg.anastasov.izsledvaniya.apt.AptStore.load(ctx)
            val mine = db.meds.filter { it.owner.isEmpty() || it.owner == pid }
            val expired = mine.count { it.state() == bg.anastasov.izsledvaniya.apt.Exp.EXPIRED }
            val soon = mine.count { it.state() == bg.anastasov.izsledvaniya.apt.Exp.SOON }
            if (expired + soon > 0) out += Todo(Ico.KIT, if (expired > 0) "Изтекли лекарства: $expired" else "Изтичат до 2 месеца: $soon", "Провери аптечката", expired > 0) {
                bg.anastasov.izsledvaniya.apt.Apt.want = "cabinet"; Ui.tab(Screen.Apteka)
            }
            mine.mapNotNull { m -> RunOut.days(m)?.takeIf { it <= 7 }?.let { m to it } }.minByOrNull { it.second }?.let { (m, d) ->
                out += Todo(Ico.PILL, if (d <= 0) "${m.name} свърши" else "${m.name} свършва след $d ${if (d == 1) "ден" else "дни"}", "Купи или поискай рецепта", d <= 2) {
                    bg.anastasov.izsledvaniya.apt.Apt.want = "cabinet"; Ui.tab(Screen.Apteka)
                }
            }
        }
        // Предстоящ преглед.
        val today = LocalDate.now().toString(); val in14 = LocalDate.now().plusDays(14).toString()
        Store.visitsOf(pid).filter { it.next != null && it.next >= today && it.next <= in14 }.minByOrNull { it.next!! }?.let { v ->
            val q = Questions.of(v.id).count { it.answer.isBlank() }
            out += Todo(Ico.STETH, "Преглед на ${dateBg(v.next!!)}" + (if (v.nextTime.isNotEmpty()) " в ${v.nextTime}" else "") + (v.specialty.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                if (q > 0) "$q въпроса към лекаря" else "Подготви въпросите към лекаря", false) { Ui.go(Screen.Visit(v.id)) }
        }
        if (HabitsStore.due(pid)) out += Todo(Ico.SMILE, "Навици – попълни за месеца", "Пушене, сън, движение, талия – за оценките на риска", false) { Ui.go(Screen.Habits) }
        Risk.all(pid).filter { it.level == 2 }.forEach { r -> out += Todo(Ico.HEART, "${r.title}: ${r.value}", r.text, true) { Ui.go(Screen.Doctor) } }
        val sc = runCatching { Screening.dueCount(pid) }.getOrDefault(0)
        if (sc > 0) out += Todo(Ico.SHIELD, "Профилактика: $sc за правене", "Прегледи и изследвания според възрастта", false) { Ui.go(Screen.Screening) }
        out.sortedByDescending { it.urgent }
    }
}

/** Картата на началния екран: „Личният ти лекар“. */
@Composable
fun DoctorCard(pid: String, modifier: Modifier = Modifier) {
    val list = todos(pid)
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().appear(0).soft(shape).clip(shape).background(C.ink).tap(scaleTo = 0.98f) { Ui.go(Screen.Doctor) }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(C.sky), contentAlignment = Alignment.Center) { Icon(Ico.STETH, C.ink, 20.dp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                T("Личният ти лекар", 17.sp, 900, C.paper)
                T(if (list.isEmpty()) "Всичко е наред за днес" else "${list.size} ${if (list.size == 1) "нещо" else "неща"} за внимание", 13.sp, 500, C.paper.copy(alpha = 0.8f))
            }
            Icon(Ico.BACK, C.paper, 18.dp, modifier = Modifier.rotate(180f))
        }
        list.take(3).forEach { t ->
            Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).tap(onClick = t.go), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (t.urgent) C.red else C.sky))
                T(t.title, 13.sp, 700, C.paper, Modifier.padding(start = 8.dp), maxLines = 1)
            }
        }
        // Обобщението – вътре в същата карта.
        val ch = remember(pid, Store.tests.size) { Insights.changes(pid) }
        val better = ch.count { it.trend == Trend.BETTER }
        val worse = ch.count { it.trend == Trend.WORSE && it.now.bad() }
        if (ch.isNotEmpty()) Row(
            Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.paper.copy(alpha = 0.1f)).tap { Ui.go(Screen.Summary) }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Ico.SUMMARY, C.sky, 18.dp)
            T("  Обобщение: " + listOfNotNull(better.takeIf { it > 0 }?.let { "$it по-добре" }, worse.takeIf { it > 0 }?.let { "$it по-зле" }).joinToString(" · ").ifEmpty { "без промени" } + " · PDF",
                13.sp, 700, C.paper, Modifier.weight(1f), maxLines = 1)
        }
    }
}

/** Оранжево „внимание“ – светло и тъмно. */
private val warnBg get() = if (Theme.dark) Color(0xFF3A2A1E) else Color(0xFFFDE9DF)
private val warnFg get() = if (Theme.dark) Color(0xFFF5A87A) else Color(0xFFA3501F)

/** Таблото „Личният ти лекар“. */
@Composable
fun DoctorScreen(top: Boolean = true) {
    val pid = Store.current.value
    val list = todos(pid)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (top) ScreenTop("Личният ти лекар", Store.profile(pid).name + " · " + dateBg(LocalDate.now().toString()), Ico.DOCTOR)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("СЕГА", 12.sp, 700, C.muted, spacing = 1.sp)
            if (list.isEmpty()) EmptyNote(Ico.CHECK, "Нищо спешно. Попълвай навиците веднъж месечно – съветите стават по-точни.", "Попълни навиците") { Ui.go(Screen.Habits) }
            list.forEachIndexed { i, t ->
                val shape = RoundedCornerShape(18.dp)
                Row(Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f, onClick = t.go).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(if (t.urgent) C.redSoft else C.blueSoft), contentAlignment = Alignment.Center) {
                        Icon(t.icon, if (t.urgent) C.redText else C.blueText, 18.dp)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        T(t.title, 15.sp, 700, C.ink, maxLines = 2)
                        T(t.sub, 12.sp, 500, C.muted, maxLines = 3, line = 16.sp)
                    }
                }
            }

            val drift = remember(pid, Store.tests.size) { runCatching { Drift.of(pid) }.getOrDefault(emptyList()) }
            if (drift.isNotEmpty()) {
                T("3 ПОРЕДНИ ПЪТИ В ЛОША ПОСОКА", 12.sp, 700, C.muted, Modifier.padding(top = 10.dp), spacing = 1.sp)
                drift.take(6).forEach { h ->
                    val shape = RoundedCornerShape(18.dp)
                    val last = Store.history(pid, h.markerId).lastOrNull()?.first
                    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Marker(h.markerId)) }.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T(Markers.nameOf(h.markerId) + (if (h.old) " · до ${h.lastTest.date.take(4)}" else ""), 15.sp, 700, C.ink, Modifier.weight(1f), maxLines = 1)
                            T(h.values.joinToString(" → ") { fmt(it) } + if (h.up) " ↑" else " ↓", 13.sp, 900, if (h.outside) C.redText else C.blueText)
                        }
                        if (last != null) RangeBar(last, if (h.outside) C.red else C.sky, Modifier.padding(top = 10.dp).fillMaxWidth())
                    }
                }
            }

            T("ОЦЕНКИ НА РИСКА", 12.sp, 700, C.muted, Modifier.padding(top = 10.dp), spacing = 1.sp)
            Risk.all(pid).forEach { r -> RiskCard(r) }
            T("Оценките са по общоприети скали (ESC SCORE2, FINDRISC, FIB-4) и не заместват лекар.", 11.sp, 500, C.muted, line = 15.sp)

            T("ОЩЕ", 12.sp, 700, C.muted, Modifier.padding(top = 10.dp), spacing = 1.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniTile(Ico.LIST, "Следващото изследване", Modifier.weight(1f)) { Ui.go(Screen.NextTests) }
                MiniTile(Ico.SMILE, "Навици", Modifier.weight(1f)) { Ui.go(Screen.Habits) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniTile(Ico.SHIELD, "Какво да правя при…", Modifier.weight(1f)) { Ui.go(Screen.Triage) }
                MiniTile(Ico.STETH, "Прегледи и въпроси", Modifier.weight(1f)) { Ui.go(Screen.Visits) }
            }
            HabitsStore.of(pid)?.let { h -> HabitsStore.tips(h).takeIf { it.isNotEmpty() } }?.let { tips ->
                T("СЪВЕТИ ОТ НАВИЦИТЕ", 12.sp, 700, C.muted, Modifier.padding(top = 10.dp), spacing = 1.sp)
                tips.forEach { tip ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.blueSoft).padding(12.dp)) { T(tip, 13.sp, 500, C.ink, line = 18.sp) }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun RiskCard(r: Risk.Result) {
    val shape = RoundedCornerShape(20.dp)
    val (fg, bg) = when (r.level) { 2 -> C.redText to C.redSoft; 1 -> warnFg to warnBg; 0 -> C.blueText to C.blueSoft; else -> C.muted to C.line }
    Row(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(r.title, 15.sp, 700, C.ink)
            T(r.text, 12.sp, 500, C.muted, line = 16.sp)
            if (r.missing.any { it.contains("Навици") }) T("Попълни навиците →", 12.sp, 700, C.blueText, Modifier.padding(top = 4.dp).tap { Ui.go(Screen.Habits) })
        }
        Box(Modifier.padding(start = 10.dp).clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 12.dp, vertical = 8.dp)) { T(r.value, 16.sp, 900, fg) }
    }
}

@Composable
private fun MiniTile(icon: String, title: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.97f, onClick = onClick).padding(14.dp)) {
        Icon(icon, C.blueText, 22.dp)
        T(title, 14.sp, 700, C.ink, Modifier.padding(top = 8.dp), maxLines = 2)
    }
}

/** Следващото изследване: какво да поискаш и защо. */
@Composable
fun NextTestsScreen(top: Boolean = true) {
    val ctx = LocalContext.current
    val pid = Store.current.value
    val list = remember(pid, Store.tests.size) { NextTests.of(pid) }
    var counter by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (top) ScreenTop("Следващото изследване", if (list.isEmpty()) "Засега нищо не е наложително" else "${list.size} показателя", Ico.FLASK)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (list.isEmpty()) EmptyNote(Ico.FLASK, "Нищо не чака повторно изследване. Виж профилактиката според възрастта.", "Профилактика") { Ui.go(Screen.Screening) }
                list.forEachIndexed { i, it ->
                    Row(Modifier.fillMaxWidth().appear(i).clip(RoundedCornerShape(16.dp)).background(C.card).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            T(Markers.nameOf(it.markerId), 15.sp, 700, C.ink)
                            T(it.why, 12.sp, 500, C.muted)
                            Store.history(pid, it.markerId).lastOrNull()?.first?.takeIf { r -> r.text == null }?.let { r ->
                                RangeBar(r, if (r.bad()) C.red else C.sky, Modifier.padding(top = 8.dp).fillMaxWidth())
                            }
                        }
                    }
                }
                if (list.isNotEmpty()) {
                    BigButton("Покажи на гишето", Ico.SEARCH, { counter = true }, Modifier.fillMaxWidth().padding(top = 8.dp), bg = C.ink, fg = C.paper)
                    BigButton("Изпрати", Ico.SHARE, {
                        runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, NextTests.shareText(pid)), "Изпрати")) }
                    }, Modifier.fillMaxWidth(), bg = C.blueSoft, fg = C.blueText)
                    T("Лабораторията може да предложи пакет – често излиза по-евтино.", 12.sp, 500, C.muted)
                }
                PanelsList()
                Spacer(Modifier.height(24.dp))
            }
        }
        // Голям текст за гишето – бяло на тъмно, без нищо друго.
        if (counter) Column(Modifier.fillMaxSize().background(Color.White).tap(scaleTo = 1f) { counter = false }.statusBarsPadding().padding(24.dp).verticalScroll(rememberScrollState())) {
            T("Моля, изследвания:", 22.sp, 900, Color(0xFF0B2236))
            list.forEach { T("• " + Markers.nameOf(it.markerId), 28.sp, 900, Color(0xFF0B2236), Modifier.padding(top = 10.dp), line = 32.sp) }
            T("Докосни, за да затвориш", 13.sp, 500, Color(0xFF52657A), Modifier.padding(top = 24.dp))
        }
    }
}

/** Навици: веднъж месечно, за съветите и оценките на риска. */
@Composable
fun HabitsScreen() {
    val pid = Store.current.value
    val old = HabitsStore.of(pid) ?: Habits()
    var smoke by remember(pid) { mutableStateOf(old.smoke) }
    var alcohol by remember(pid) { mutableStateOf(if (old.alcohol >= 0) old.alcohol.toString() else "") }
    var sleep by remember(pid) { mutableStateOf(if (old.sleep >= 0) fmt(old.sleep) else "") }
    var active by remember(pid) { mutableStateOf(old.active) }
    var veg by remember(pid) { mutableStateOf(old.veg) }
    var stress by remember(pid) { mutableStateOf(old.stress) }
    var waist by remember(pid) { mutableStateOf(if (old.waist > 0) old.waist.toString() else "") }
    var fam by remember(pid) { mutableStateOf(old.familyDiabetes) }
    var heart by remember(pid) { mutableStateOf(old.familyHeart) }
    var bpMeds by remember(pid) { mutableStateOf(old.bpMeds) }
    var high by remember(pid) { mutableStateOf(old.highSugar) }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop("Навици", old.date.takeIf { it.isNotEmpty() }?.let { "Последно: ${dateBg(it)}" } ?: "Веднъж месечно – 1 минута", Ico.SMILE)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Q("Пушиш ли?") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Не", smoke == "no", { smoke = "no" }); Pill("Отказал/а съм", smoke == "past", { smoke = "past" }); Pill("Да", smoke == "yes", { smoke = "yes" })
                } }
                Q("Колко питиета алкохол седмично?") { Field("Брой (бира, чаша вино, 50 мл твърд)", alcohol, { alcohol = it.filter { c -> c.isDigit() }.take(2) }, keyboard = KeyboardType.Number) }
                Q("Колко часа спиш средно?") { Field("Часове", sleep, { sleep = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(4) }, keyboard = KeyboardType.Decimal) }
                Q("Поне 30 минути движение на ден?") { YesNo(active) { active = it } }
                Q("Зеленчуци или плодове всеки ден?") { YesNo(veg) { veg = it } }
                Q("Колко стрес имаш?") { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { n -> Pill(listOf("", "Малко", "", "Средно", "", "Много")[n].ifEmpty { "$n" }, stress == n, { stress = n }) }
                } }
                Q("Обиколка на талията (на нивото на пъпа)") { Field("см", waist, { waist = it.filter { c -> c.isDigit() }.take(3) }, keyboard = KeyboardType.Number) }
                Q("Диабет в семейството?") { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Няма", fam == "none", { fam = "none" }); Pill("Баба, дядо, леля", fam == "far", { fam = "far" }); Pill("Родител, брат, дете", fam == "near", { fam = "near" })
                } }
                Q("Инфаркт или инсулт при родител/брат/сестра преди 55–65 г.?") { YesNo(heart) { heart = it } }
                Q("Пиеш ли лекарство за кръвно?") { YesNo(bpMeds) { bpMeds = it } }
                Q("Имал/а ли си някога висока кръвна захар?") { YesNo(high) { high = it } }
                Spacer(Modifier.height(10.dp))
            }
        }
        BigButton("Запази", Ico.CHECK, {
            HabitsStore.save(pid, Habits(
                smoke = smoke, alcohol = alcohol.toIntOrNull() ?: -1, sleep = sleep.replace(',', '.').toDoubleOrNull() ?: -1.0,
                active = active, veg = veg, stress = stress, waist = waist.toIntOrNull() ?: 0, familyDiabetes = fam,
                familyHeart = heart, bpMeds = bpMeds, highSugar = high
            ))
            Ui.back(); Ui.toast = "Запазено – оценките са обновени"
        }, Modifier.navigationBarsPadding().padding(20.dp))
    }
}

/** „Какво да правя при…“ */
@Composable
fun TriageScreen() {
    var open by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTop("Какво да правя при…", "Кога вкъщи, кога при лекар, кога 112", Ico.ALERT)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Обади се на 112", null, { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) } }, Modifier.fillMaxWidth())
            Triage.topics.forEachIndexed { i, t ->
                val on = open == t.id
                val shape = RoundedCornerShape(18.dp)
                Column(Modifier.fillMaxWidth().appear(i.coerceAtMost(8)).soft(shape).clip(shape).background(C.card).animateContentSize()) {
                    Row(Modifier.fillMaxWidth().tap(scaleTo = 0.99f) { open = if (on) null else t.id }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(t.title, 16.sp, 700, C.ink, Modifier.weight(1f))
                        Icon(Ico.DOWN, C.muted, 16.dp)
                    }
                    if (on) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (t.now.isNotEmpty()) Block("Веднага 112", t.now, C.redSoft, C.redText)
                        if (t.doctor.isNotEmpty()) Block("При личния лекар (до 1–2 дни)", t.doctor, warnBg, warnFg)
                        if (t.home.isNotEmpty()) Block("Вкъщи", t.home, C.blueSoft, C.blueText)
                    }
                }
            }
            T("Общи насоки за възрастни. При деца, бременност, възрастни хора и хронични болести – по-рано при лекар. При съмнение – 112.", 12.sp, 500, C.muted, line = 17.sp)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Block(title: String, items: List<String>, bg: Color, fg: Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        T(title, 13.sp, 900, fg)
        items.forEach { T("• $it", 13.sp, 500, C.ink, line = 18.sp) }
    }
}

@Composable
private fun Q(title: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T(title, 15.sp, 700, C.ink); content()
    }
}

@Composable
private fun YesNo(v: Boolean?, set: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Да", v == true, { set(true) }); Pill("Не", v == false, { set(false) })
    }
}

/** Въпроси към лекаря: предложения от данните + твои; след прегледа – отговорите. */
@Composable
fun VisitQuestions(visitId: String, pid: String, specialty: String) {
    var list by remember(visitId) { mutableStateOf(Questions.of(visitId)) }
    var mine by remember { mutableStateOf("") }
    var showSug by remember { mutableStateOf(false) }
    val sugg = remember(pid, specialty, list.size) { Questions.suggest(pid, specialty).filter { s -> list.none { it.text == s } } }
    fun set(l: List<Questions.Q>) { list = l; Questions.save(visitId, l) }
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(14.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Въпроси към лекаря", 15.sp, 700, C.ink, Modifier.weight(1f))
            if (list.isNotEmpty()) T("${list.count { it.answer.isNotBlank() }}/${list.size} с отговор", 12.sp, 700, C.muted)
        }
        list.forEachIndexed { i, q ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.paper).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    T("${i + 1}. ${q.text}", 14.sp, 700, C.ink, Modifier.weight(1f), line = 19.sp)
                    Box(Modifier.size(28.dp).clip(CircleShape).tap { set(list.filterIndexed { k, _ -> k != i }) }, contentAlignment = Alignment.Center) { Icon(Ico.CLOSE, C.muted, 12.dp) }
                }
                NoteField("Отговор", q.answer, { a -> set(list.mapIndexed { k, x -> if (k == i) x.copy(answer = a) else x }) }, "какво каза лекарят")
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field("Твой въпрос", mine, { mine = it }) }
            Box(Modifier.size(50.dp).clip(CircleShape).background(C.sky).tap {
                if (mine.isNotBlank()) { set(list + Questions.Q(mine.trim())); mine = "" }
            }, contentAlignment = Alignment.Center) { Icon(Ico.PLUS, C.ink, 20.dp) }
        }
        if (sugg.isNotEmpty()) {
            T(if (showSug) "Скрий предложенията" else "Предложения от твоите данни (${sugg.size})", 13.sp, 700, C.blueText, Modifier.tap { showSug = !showSug })
            if (showSug) sugg.forEach { s ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, C.line, RoundedCornerShape(12.dp)).tap { set(list + Questions.Q(s)) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ico.PLUS, C.blueText, 14.dp)
                    T(s, 13.sp, 500, C.ink, Modifier.padding(start = 8.dp), line = 18.sp)
                }
            }
        }
    }
}


/** „Какво да правя сега“ – едно място вместо четири: важното, обобщението и какво да изследвам. */
@Composable
fun NowScreen(start: Int) {
    val pid = Store.current.value
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(start) }
    Column(Modifier.fillMaxSize()) {
        ScreenTop("Какво да правя сега", Store.profile(pid).name, Ico.DOCTOR)
        Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).fillMaxWidth().clip(CircleShape).background(C.card).padding(4.dp)) {
            listOf("Важно", "Обобщение", "Изследвай").forEachIndexed { i, label ->
                val on = tab == i
                Box(
                    Modifier.weight(1f).height(40.dp).clip(CircleShape).background(if (on) C.ink else Color.Transparent).tap { tab = i },
                    contentAlignment = Alignment.Center
                ) { T(label, 14.sp, 800, if (on) C.paper else C.ink, maxLines = 1) }
            }
        }
        Box(Modifier.weight(1f)) {
            androidx.compose.animation.Crossfade(tab, label = "now") { t ->
                when (t) {
                    0 -> DoctorScreen(top = false)
                    1 -> SummaryScreen(top = false)
                    else -> NextTestsScreen(top = false)
                }
            }
        }
    }
}
