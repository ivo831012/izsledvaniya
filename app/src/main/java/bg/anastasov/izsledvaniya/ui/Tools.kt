package bg.anastasov.izsledvaniya.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import bg.anastasov.izsledvaniya.data.Calc
import bg.anastasov.izsledvaniya.data.Conditions
import bg.anastasov.izsledvaniya.data.Health
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.MarkerDb
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Med
import bg.anastasov.izsledvaniya.data.Panels
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Growth
import bg.anastasov.izsledvaniya.data.HabitsStore
import bg.anastasov.izsledvaniya.data.Vital
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

// ───────────── How the test was taken ─────────────

/** "Може да е от това" — shown under a value that the day of the test may have moved. */
@Composable
fun ConditionHint(lines: List<String>) {
    if (lines.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFF4D6)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        T("Може да е от деня на изследването", 15.sp, 900, Color(0xFF7A5200))
        lines.forEach { T("• $it", 14.sp, 500, Color(0xFF5C3D00), line = 20.sp) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConditionChips(sel: List<String>, cycle: String, onToggle: (String) -> Unit, onCycle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Conditions.all.forEach { c ->
            val on = c.key in sel
            Box(
                Modifier.height(40.dp).clip(CircleShape).then(if (on) Modifier.background(C.ink) else Modifier.border(2.dp, C.line, CircleShape))
                    .tap { onToggle(c.key) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { T("${c.emoji} ${c.label}", 14.sp, 700, if (on) C.paper else C.ink) }
        }
    }
    if ("period" in sel) Box(Modifier.padding(top = 10.dp)) {
        Field("Ден от цикъла", cycle, { onCycle(it.filter { c -> c.isDigit() }.take(2)) }, keyboard = KeyboardType.Number)
    }
}

/** On a saved test: how it was taken, editable. */
@Composable
fun TestConditionsCard(t: LabTest) {
    var open by remember(t.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.tap(scaleTo = 0.99f) { open = !open }) {
            T("🧪", 18.sp, 500, C.ink)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                T("Денят на изследването", 15.sp, 700, C.ink)
                T(
                    if (t.cond.isEmpty()) "На гладно, сутрин, без нищо особено"
                    else t.cond.mapNotNull { Conditions.of(it)?.label }.joinToString(" · ") + (t.cycleDay?.let { " ($it-и ден)" } ?: ""),
                    13.sp, 500, C.muted, line = 18.sp
                )
            }
            T(if (open) "Готово" else "Промени", 14.sp, 700, C.blueText)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 12.dp)) {
                ConditionChips(t.cond, t.cycleDay?.toString() ?: "", { k ->
                    Store.setConditions(t.id, if (k in t.cond) t.cond - k else t.cond + k, t.cycleDay)
                }, { d -> Store.setConditions(t.id, t.cond, d.toIntOrNull()) })
            }
        }
    }
}

// ───────────── Unknown markers ─────────────

/** For a marker the app does not know: connect it to a known one, or send it to be added to the base. */
@Composable
fun UnknownCard(id: String, t: LabTest?) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.ink).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Още не познавам този показател", 17.sp, 900, C.paper)
        T("Ако знаеш какво е, свържи го — ще го разпознавам винаги. Или го изпрати да го добавим в базата с описание.", 13.sp, 500, C.inkSoft, line = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton("Това е…", Ico.SEARCH, onClick = {
                Ui.pick = Markers.nameOf(id) to { real ->
                    Store.learn(id, real)
                    Ui.back(); Ui.go(Screen.Marker(real))
                    Ui.toast = "Запомних. Ако е грешка — Настройки → Запомнени връзки"
                }
            }, modifier = Modifier.weight(1f), bg = C.sky, fg = C.ink)
            BigButton("Изпрати", Ico.SHARE, onClick = {
                val unit = t?.readings?.firstOrNull { it.markerId == id }?.unit ?: ""
                openUrl(ctx, MarkerDb.issueUrl(listOf(Triple(Markers.nameOf(id), unit, t?.lab ?: ""))))
            }, modifier = Modifier.weight(1f), bg = C.paper, fg = C.ink)
        }
    }
}

fun openUrl(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Ui.toast = "Не успях да отворя браузъра" }
}

/** Full-screen list of every known marker, with search. */
@Composable
fun MarkerPicker(hint: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val needle = q.trim().lowercase()
    val list = Markers.all.filter { m ->
        needle.isEmpty() || m.name.lowercase().contains(needle) || m.aliases.any { it.lowercase().contains(needle) } || m.sys.title.lowercase().contains(needle)
    }.sortedBy { it.name }
    Column(Modifier.fillMaxSize().background(C.paper).imePadding()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoundButton(Ico.CLOSE, "Затвори", onClose)
            Column(Modifier.weight(1f)) {
                T("Какво е „$hint“?", 20.sp, 900, C.ink, maxLines = 2)
                T("Избери показателя", 13.sp, 500, C.muted)
            }
        }
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().height(50.dp).clip(CircleShape).background(C.card).border(2.dp, C.sky, CircleShape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Ico.SEARCH, C.muted, 18.dp)
            Box(Modifier.weight(1f).padding(start = 10.dp)) {
                if (q.isEmpty()) T("Търси", 16.sp, 500, C.muted)
                BasicTextField(q, { q = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    textStyle = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 16.sp, color = C.ink), cursorBrush = SolidColor(C.sky))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).tap(scaleTo = 0.98f) { onPick(m.id) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    T(m.name, 15.sp, 700, C.ink, Modifier.weight(1f), maxLines = 1)
                    T(m.sys.title, 12.sp, 500, C.muted)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ───────────── Home: tools ─────────────

@Composable
fun ToolsGrid(pid: String, modifier: Modifier = Modifier) {
    val bp = Store.vitalsOf(pid, "bp").lastOrNull()
    val w = Store.vitalsOf(pid, "weight").lastOrNull()
    val meds = Store.medsOf(pid).count { it.end == null }
    val today = LocalDate.now()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NextVisit(pid)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(Ico.HEART, "Кръвно и тегло",
                listOfNotNull(bp?.let { "${fmt(it.a)}/${fmt(it.b ?: 0.0)}" }, w?.let { "${fmt(it.a)} кг" }).joinToString(" · ").ifEmpty { "Запиши или вземи от телефона" },
                Modifier.weight(1f).appear(0)) { Ui.go(Screen.Vitals) }
            ToolTile(Ico.PILL, "Лекарства", if (meds == 0) "Какво взимаш и от кога" else "$meds в момента", Modifier.weight(1f).appear(1)) { Ui.go(Screen.Meds) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val next = bg.anastasov.izsledvaniya.data.Donor.next(pid)
            ToolTile(Ico.DROP, "Кръводаряване",
                when { next == null -> "Кога и как влияе"; !next.isAfter(LocalDate.now()) -> "Можеш да дариш"; else -> "След ${dateBg(next.toString())}" },
                Modifier.weight(1f).appear(2)) { Ui.go(Screen.Donations) }
            val vs = Store.visitsOf(pid)
            ToolTile(Ico.STETH, "Прегледи", if (vs.isEmpty()) "При лекари, с файлове" else "${vs.size} · последен ${dateBg(vs.first().date)}", Modifier.weight(1f).appear(3)) { Ui.go(Screen.Visits) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val due = bg.anastasov.izsledvaniya.data.Screening.dueCount(pid)
            ToolTile(Ico.SHIELD, "Профилактика", if (due == 0) "Всичко е навреме" else "$due за правене", Modifier.weight(1f).appear(4)) { Ui.go(Screen.Screening) }
            val docs = Store.visitsOf(pid).sumOf { it.files.size }
            ToolTile(Ico.FILE, "Документи", if (docs == 0) "Епикризи, направления, рецепти" else "$docs файла · търсене", Modifier.weight(1f).appear(5)) { Ui.go(Screen.Docs) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(Ico.DOCTOR, "Личният ти лекар", "Какво е важно сега, рискове", Modifier.weight(1f).appear(6)) { Ui.go(Screen.Doctor) }
            ToolTile(Ico.ALERT, "Какво да правя при…", "Кога вкъщи, кога 112", Modifier.weight(1f).appear(7)) { Ui.go(Screen.Triage) }
        }
        // Растеж – за деца (и когато възрастта още не е въведена).
        val pa = Store.profile(pid).ageAt(LocalDate.now())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(Ico.CAL, "Календар на приема", "Какво кога си пил", Modifier.weight(1f).appear(8)) { Ui.go(Screen.MedCal) }
            ToolTile(Ico.SMILE, "Навици", HabitsStore.of(pid)?.date?.let { "Последно ${dateBg(it)}" } ?: "Веднъж месечно", Modifier.weight(1f).appear(8)) { Ui.go(Screen.Habits) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (pa == null || pa < Growth.MAX_AGE) {
                val last = Store.vitalsOf(pid, "height").lastOrNull()
                ToolTile(Ico.UP, "Растеж", last?.let { "${fmt(it.a)} см · ${dateBg(it.time.take(10))}" } ?: "Ръст и тегло на детето", Modifier.weight(1f).appear(9)) { Ui.go(Screen.Growth) }
            }
            ToolTile(Ico.FLASK, "Следващото изследване", "Какво да поискаш", Modifier.weight(1f).appear(9)) { Ui.go(Screen.NextTests) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(Ico.CALC, "Калкулатори", "HOMA, eGFR, единици…", Modifier.weight(1f).appear(2)) { Ui.go(Screen.Calc) }
            ToolTile(Ico.CUBE, "Пакети", "Какво да изследвам", Modifier.weight(1f).appear(3)) { Ui.go(Screen.Panels) }
        }
    }
}

@Composable
private fun ToolTile(d: String, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.height(112.dp).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.97f, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        IconTile(d, false)
        Column {
            T(title, 16.sp, 700, C.ink, maxLines = 1)
            T(sub, 12.sp, 500, C.muted, maxLines = 1)
        }
    }
}

// ───────────── Calculators ─────────────

private fun latest(pid: String, id: String): String = Store.latest(pid)[id]?.first?.takeIf { it.text == null }?.let { fmt(it.value) } ?: ""
private fun num(s: String) = s.replace(',', '.').trim().toDoubleOrNull()

@Composable
fun CalcScreen() {
    val pid = Store.current.value
    val p = Store.profile(pid)
    val female = p.sex == "f"
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Калкулатори", "Попълнени са с последните ти стойности — можеш да ги промениш", Ico.CALC)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            run {
                var g by remember { mutableStateOf(latest(pid, "glu")) }
                var i by remember { mutableStateOf(latest(pid, "ins")) }
                val v = num(g)?.let { a -> num(i)?.let { b -> Calc.homa(a, b) } }
                CalcCard("HOMA-IR", "Инсулинова резистентност. Глюкоза и инсулин на гладно, от едно изследване.",
                    listOf(Triple("Глюкоза, mmol/L", g) { x: String -> g = x }, Triple("Инсулин, mU/L", i) { x: String -> i = x }),
                    v?.let { fmt(Math.round(it * 100) / 100.0) }, v?.let { Calc.homaWord(it) }, v != null && v >= 2.0)
            }
            run {
                var tg by remember { mutableStateOf(latest(pid, "tg")) }
                var hdl by remember { mutableStateOf(latest(pid, "hdl")) }
                val v = num(tg)?.let { a -> num(hdl)?.takeIf { it > 0 }?.let { b -> Calc.tgHdl(a, b) } }
                CalcCard("Триглицериди / HDL", "Бърз знак за инсулинова резистентност и „лош“ вид LDL.",
                    listOf(Triple("Триглицериди, mmol/L", tg) { x: String -> tg = x }, Triple("HDL, mmol/L", hdl) { x: String -> hdl = x }),
                    v?.let { fmt(Math.round(it * 100) / 100.0) }, v?.let { Calc.tgHdlWord(it) }, v != null && v >= 1.3)
            }
            run {
                var ch by remember { mutableStateOf(latest(pid, "chol")) }
                var hdl by remember { mutableStateOf(latest(pid, "hdl")) }
                var tg by remember { mutableStateOf(latest(pid, "tg")) }
                val c = num(ch); val h = num(hdl)?.takeIf { it > 0 }; val t = num(tg)
                val ratio = if (c != null && h != null) Calc.castelli(c, h) else null
                val non = if (c != null && h != null) Calc.nonHdl(c, h) else null
                val ldl = if (c != null && h != null && t != null) Calc.ldlFriedewald(c, h, t) else null
                val res = listOfNotNull(
                    ratio?.let { "Холестерол/HDL: ${fmt(Math.round(it * 10) / 10.0)} — ${Calc.castelliWord(it, female)}" },
                    non?.let { "Не-HDL: ${fmt(Math.round(it * 100) / 100.0)} mmol/L — ${Calc.nonHdlWord(it)}" },
                    ldl?.let { "Изчислен LDL: ${fmt(Math.round(it * 100) / 100.0)} mmol/L" },
                    if (t != null && t >= 4.5) "LDL не се изчислява при триглицериди 4,5 и над" else null
                )
                CalcCard("Холестерол", "Съотношения, които показват риска за съдовете по-добре от общия холестерол.",
                    listOf(Triple("Общ холестерол", ch) { x: String -> ch = x }, Triple("HDL", hdl) { x: String -> hdl = x }, Triple("Триглицериди", tg) { x: String -> tg = x }),
                    if (res.isEmpty()) null else "", res.joinToString("\n").ifEmpty { null }, (ratio ?: 0.0) >= (if (female) 4.5 else 5.0))
            }
            run {
                var cr by remember { mutableStateOf(latest(pid, "crea")) }
                var age by remember { mutableStateOf(p.age?.toString() ?: "") }
                var fem by remember { mutableStateOf(female) }
                val v = num(cr)?.let { a -> age.toIntOrNull()?.let { b -> Calc.egfr(a, b, fem) } }
                CalcCard("eGFR — бъбреци", "Колко добре филтрират бъбреците (CKD-EPI 2021). Креатинин в µmol/L.",
                    listOf(Triple("Креатинин, µmol/L", cr) { x: String -> cr = x }, Triple("Възраст", age) { x: String -> age = x.filter { it.isDigit() } }),
                    v?.let { "${Math.round(it)} mL/min" }, v?.let { Calc.egfrWord(it) }, v != null && v < 60,
                    extra = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Мъж", !fem, { fem = false }); Pill("Жена", fem, { fem = true }) } })
            }
            run {
                val lastW = Store.vitalsOf(pid, "weight").lastOrNull()?.a?.let { fmt(it) }
                var kg by remember { mutableStateOf(lastW ?: p.weight) }
                var cm by remember { mutableStateOf(p.height) }
                val v = num(kg)?.let { a -> num(cm)?.takeIf { it > 80 }?.let { b -> Calc.bmi(a, b) } }
                CalcCard("Индекс на телесна маса", "Тегло спрямо ръста.",
                    listOf(Triple("Тегло, кг", kg) { x: String -> kg = x }, Triple("Ръст, см", cm) { x: String -> cm = x }),
                    v?.let { fmt(Math.round(it * 10) / 10.0) },
                    v?.let { when { it < 18.5 -> "под нормата"; it < 25 -> "нормално"; it < 30 -> "наднормено"; else -> "затлъстяване" } }, v != null && (v < 18.5 || v >= 25))
            }
            UnitCard()
            T("Калкулаторите са за ориентир. Резултатите ги тълкува лекарят.", 12.sp, 500, C.muted, Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun CalcCard(
    title: String, sub: String, fields: List<Triple<String, String, (String) -> Unit>>, value: String?, word: String?, bad: Boolean,
    extra: (@Composable () -> Unit)? = null
) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T(title, 17.sp, 900, C.ink)
        T(sub, 13.sp, 500, C.muted, line = 18.sp)
        fields.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (l, v, set) -> Box(Modifier.weight(1f)) { Field(l, v, { set(it.filter { c -> c.isDigit() || c == ',' || c == '.' }) }, keyboard = KeyboardType.Decimal) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        extra?.invoke()
        if (word != null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (bad) C.redSoft else C.blueSoft).padding(14.dp)) {
                if (!value.isNullOrEmpty()) T(value, 28.sp, 900, if (bad) C.redText else C.blueText, line = 30.sp)
                T(word, 14.sp, 700, if (bad) C.redText else C.blueText, line = 20.sp)
            }
        }
    }
}

@Composable
private fun UnitCard() {
    var pick by remember { mutableStateOf(0) }
    var fwd by remember { mutableStateOf(true) }
    var v by remember { mutableStateOf("") }
    val c = Calc.conversions[pick]
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Мерни единици", 17.sp, 900, C.ink)
        T("За статии и сайтове, които пишат в mg/dL.", 13.sp, 500, C.muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Calc.conversions.forEachIndexed { i, x -> Pill(x.name, i == pick, { pick = i }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { Field(if (fwd) c.from else c.to, v, { v = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, keyboard = KeyboardType.Decimal) }
            Box(Modifier.padding(top = 20.dp).size(44.dp).clip(CircleShape).background(C.blueSoft).tap { fwd = !fwd }, contentAlignment = Alignment.Center) {
                Icon(Ico.COMPARE, C.blueText, 20.dp)
            }
        }
        num(v)?.let { x ->
            val r = Calc.convert(c, x, fwd)
            T("= ${fmt(Math.round(r * 100) / 100.0)} ${if (fwd) c.to else c.from}", 24.sp, 900, C.blueText)
        }
    }
}

// ───────────── Panels ─────────────

@Composable
fun PanelsScreen() {
    val pid = Store.current.value
    val latest = Store.latest(pid)
    val yearAgo = LocalDate.now().minusYears(1).toString()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Пакети", "Какво да изследваш и какво вече имаш", Ico.CUBE)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Panels.all.forEachIndexed { i, p ->
                val tracked = p.items.filter { it.ids.isNotEmpty() }
                val fresh = tracked.count { it.ids.any { id -> (latest[id]?.second?.date ?: "") >= yearAgo } }
                val shape = RoundedCornerShape(20.dp)
                Row(
                    Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Panel(p.id)) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        T(p.title, 17.sp, 900, C.ink)
                        T(p.why, 13.sp, 500, C.muted, maxLines = 2, line = 18.sp)
                    }
                    Box(Modifier.clip(CircleShape).background(if (fresh == tracked.size) C.blueSoft else C.paper).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        T("$fresh/${tracked.size}", 14.sp, 900, if (fresh == tracked.size) C.blueText else C.muted)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun PanelScreen(id: String) {
    val p = Panels.all.firstOrNull { it.id == id } ?: run { LaunchedEffect(Unit) { Ui.back() }; return }
    val pid = Store.current.value
    val latest = Store.latest(pid)
    val yearAgo = LocalDate.now().minusYears(1).toString()
    var show by remember { mutableStateOf(false) }
    var onlyMissing by remember { mutableStateOf(true) }
    fun state(ids: List<String>): Pair<String, Int> {
        if (ids.isEmpty()) return "Не се следи в приложението" to 0
        val hit = ids.mapNotNull { latest[it] }.maxByOrNull { it.second.date } ?: return "Нямаш го" to 1
        return (if (hit.second.date >= yearAgo) "✓ " else "Старо · ") + dateBg(hit.second.date) to (if (hit.second.date >= yearAgo) 2 else 1)
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            ScreenTop(p.title, p.why, Ico.LIST)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.items.forEachIndexed { i, it ->
                    val (txt, lvl) = state(it.ids)
                    Row(
                        Modifier.fillMaxWidth().appear(i).clip(RoundedCornerShape(16.dp)).background(C.card)
                            .tap(scaleTo = 0.98f) { if (it.ids.size == 1) Ui.go(Screen.Marker(it.ids[0])) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        T(it.label, 15.sp, 700, C.ink, Modifier.weight(1f), line = 20.sp)
                        T(txt, 12.sp, 700, when (lvl) { 2 -> C.blueText; 1 -> C.redText; else -> C.muted })
                    }
                }
                BigButton("Покажи в лабораторията", Ico.LIST, onClick = { show = true }, modifier = Modifier.padding(top = 8.dp), bg = C.ink, fg = C.paper)
                Spacer(Modifier.height(24.dp))
            }
        }
        // Big black-on-white list to show at the counter.
        AnimatedVisibility(show, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Моля, изследвания:", 26.sp, 900, Color.Black, Modifier.weight(1f))
                    RoundButton(Ico.CLOSE, "Затвори", { show = false })
                }
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Само липсващите", onlyMissing, { onlyMissing = true })
                    Pill("Всички", !onlyMissing, { onlyMissing = false })
                }
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    p.items.filter { !onlyMissing || state(it.ids).second < 2 }.forEach { T("• " + it.label, 24.sp, 700, Color.Black, line = 30.sp) }
                }
            }
        }
    }
}

// ───────────── Medicines ─────────────

/** Лекарство от аптечката, предложено за списъка с приеманите. */
private class AptMed(val name: String, val dose: String, val member: String, val since: String, val taking: Boolean)

@Composable
fun MedsScreen() {
    val ctx = LocalContext.current
    val pid = Store.current.value
    val meds = Store.medsOf(pid)
    // Лекарствата от аптечката (в същото приложение): с напомняне за прием са отбелязани предварително.
    val cabinet = remember(pid) {
        val db = bg.anastasov.izsledvaniya.apt.AptStore.load(ctx)
        db.meds.filter { m -> m.plan == null && (m.owner.isEmpty() || m.owner == pid) }.map { m ->
            val p = m.plan
            val dose = listOfNotNull(
                p?.let { "${it.amount} ${m.form.unit}" },
                p?.times?.sorted()?.takeIf { it.isNotEmpty() }?.joinToString(", ") { bg.anastasov.izsledvaniya.apt.Slots.hm(it) }
            ).joinToString(" · ")
            val since = java.time.Instant.ofEpochMilli(m.added).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
            AptMed(m.name, dose, if (m.owner == pid) Store.profile(pid).name else "", since, p != null || m.cat == "Витамини")
        }.distinctBy { it.name.lowercase() }
    }
    val offered = remember { androidx.compose.runtime.mutableStateListOf<AptMed>() }
    val chosen = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    fun openCabinet() {
        offered.clear(); chosen.clear()
        offered += cabinet.filter { m -> meds.none { it.name.equals(m.name, true) && it.end == null } }
        offered.filter { it.taking }.forEach { chosen += it.name }
        if (offered.isEmpty()) Ui.toast = "Всичко от аптечката вече е тук"
    }
    var adding by remember { mutableStateOf(meds.isEmpty()) }
    var name by remember { mutableStateOf("") }
    var dose by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(dateBg(LocalDate.now().toString())) }
    var end by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Лекарства", "И добавки — виждат се като ленти под графиките", Ico.PILL, action = {
            RoundButton(Ico.LIST, "Календар", { Ui.go(Screen.MedCal) })
        })
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Какво не върви заедно сред лекарствата, които взимаш сега.
            val clashes = bg.anastasov.izsledvaniya.data.Interactions.check(meds.filter { it.end == null }.map { it.name })
            clashes.forEach { h ->
                val high = h.level == bg.anastasov.izsledvaniya.data.Interactions.Level.HIGH
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (high) C.redSoft else C.blueSoft).padding(14.dp)) {
                    Icon(Ico.SHIELD, if (high) C.redText else C.blueText, 20.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        T("${h.a} + ${h.b}", 14.sp, 700, if (high) C.redText else C.ink)
                        T(h.text, 13.sp, 500, C.ink, line = 18.sp)
                    }
                }
            }
            // Кои изследвания е време да се повторят заради лекарствата.
            val dueNow = meds.filter { it.end == null }.flatMap { m -> bg.anastasov.izsledvaniya.data.MedWatch.due(pid, m.name).map { m.name to it } }
                .distinctBy { it.second.marker }
            if (dueNow.isNotEmpty()) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.blueSoft).padding(14.dp)) {
                Icon(Ico.BELL, C.blueText, 20.dp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    T("Време е за контролно изследване", 14.sp, 700, C.ink)
                    T(dueNow.joinToString(", ") { (_, d) -> Markers.nameOf(d.marker) } + " — заради " + dueNow.map { it.first }.distinct().joinToString(", "), 13.sp, 500, C.ink, line = 18.sp)
                }
            }
            meds.forEachIndexed { i, m ->
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card).padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val fromApt = m.id.startsWith("apt:")
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (m.end == null) C.sky else C.line))
                    Column(Modifier.weight(1f).padding(start = 6.dp)) {
                        T(m.name, 16.sp, 700, C.ink, maxLines = 1)
                        if (m.dose.isNotBlank()) T(m.dose, 13.sp, 500, C.ink, maxLines = 2)
                        T((if (fromApt) "от аптечката · " else "") + "от ${dateBg(m.start)} · " + (m.end?.let { "до ${dateBg(it)}" } ?: "още го взимаш"), 12.sp, 500, if (fromApt) C.blueText else C.muted)
                    }
                    if (fromApt) Box(Modifier.height(36.dp).clip(CircleShape).border(2.dp, C.ink, CircleShape).tap {
                        bg.anastasov.izsledvaniya.apt.Apt.want = "cabinet"; Ui.tab(Screen.Apteka)
                    }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { T("Аптечка", 13.sp, 700, C.ink) }
                    else if (m.end == null) Box(Modifier.height(36.dp).clip(CircleShape).border(2.dp, C.ink, CircleShape).tap {
                        Store.saveMed(m.copy(end = LocalDate.now().toString())); Ui.toast = "Отбелязах, че спря ${m.name}"
                    }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { T("Спрях", 13.sp, 700, C.ink) }
                    if (!fromApt) Box(Modifier.size(36.dp).clip(CircleShape).tap { Store.removeMed(m.id)?.let { back -> Ui.deleted("${m.name} е махнато", back) } }, contentAlignment = Alignment.Center) { Icon(Ico.TRASH, C.muted, 18.dp) }
                }
            }
            if (cabinet.isNotEmpty()) {
                if (offered.isEmpty()) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.blueSoft).tap(scaleTo = 0.98f) { openCabinet() }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Ico.PILL, C.blueText, 22.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        T("Избери от аптечката", 15.sp, 700, C.ink)
                        T("Отбележи какво взимаш в момента", 12.sp, 500, C.muted)
                    }
                    T("›", 20.sp, 900, C.blueText)
                } else {
                    val shape = RoundedCornerShape(22.dp)
                    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("От аптечката", 17.sp, 900, C.ink)
                        T("Отбележи какво взимаш сега. Тези с напомняне за прием вече са в списъка.", 12.sp, 500, C.muted, line = 16.sp)
                        offered.forEach { m ->
                            val on = m.name in chosen
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) C.blueSoft else C.paper)
                                    .tap { if (on) chosen.remove(m.name) else chosen += m.name }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(22.dp).clip(CircleShape).background(if (on) C.blueText else C.line), contentAlignment = Alignment.Center) {
                                    if (on) T("✓", 13.sp, 900, Color.White)
                                }
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    T(m.name, 15.sp, 700, C.ink, maxLines = 1)
                                    T(listOf(m.dose, m.member, m.since.takeIf { it.isNotEmpty() }?.let { "от ${dateBg(it)}" } ?: "").filter { it.isNotEmpty() }.joinToString(" · "), 12.sp, 500, C.muted, maxLines = 1)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Добави ${chosen.size}", true, {
                                offered.filter { it.name in chosen }.forEach { m ->
                                    Store.saveMed(Med(Store.id(), pid, m.name, m.dose, m.since.ifEmpty { LocalDate.now().toString() }, null))
                                }
                                Ui.toast = "Добавих ${chosen.size}"; offered.clear(); chosen.clear()
                            })
                            Pill("Отказ", false, { offered.clear(); chosen.clear() })
                        }
                        T("Началната дата е кога е добавено в аптечката — поправи я, ако го взимаш от по-рано.", 12.sp, 500, C.muted, line = 16.sp)
                    }
                }
            }
            if (adding) {
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("Добави", 17.sp, 900, C.ink)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Витамин D3", "Желязо", "B12", "Магнезий", "Омега-3", "Фолиева киселина", "Статин", "Тироксин", "Метформин", "Противозачатъчни")
                            .forEach { s -> Pill(s, name == s, { name = s }) }
                    }
                    Field("Име", name, { name = it })
                    Field("Доза (например 2000 IU)", dose, { dose = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { Field("От", start, { start = it }, keyboard = KeyboardType.Number) }
                        Box(Modifier.weight(1f)) { Field("До (празно = още)", end, { end = it }, keyboard = KeyboardType.Number) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Запази", true, {
                            val s = parseDate(start); val e = if (end.isBlank()) null else parseDate(end)
                            when {
                                name.isBlank() -> Ui.toast = "Напиши име"
                                s == null -> Ui.toast = "Напиши датата като 01.10.2026"
                                end.isNotBlank() && e == null -> Ui.toast = "Напиши крайната дата като 01.12.2026"
                                else -> {
                                    Store.saveMed(Med(Store.id(), pid, name.trim(), dose.trim(), s, e))
                                    name = ""; dose = ""; end = ""; adding = false
                                }
                            }
                        })
                        if (meds.isNotEmpty()) Pill("Отказ", false, { adding = false })
                    }
                }
            } else BigButton("Добави лекарство или добавка", Ico.PLUS, onClick = { adding = true }, bg = C.ink, fg = C.paper)
            T("Така на графиката на витамин D ще видиш кога си взимал D3 и как се е променило.", 13.sp, 500, C.muted, line = 18.sp, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

// ───────────── Blood pressure, weight, pulse ─────────────

private fun bpWord(s: Double, d: Double) = when {
    s >= 180 || d >= 110 -> "много високо — потърси лекар" to true
    s >= 140 || d >= 90 -> "високо" to true
    s >= 130 || d >= 85 -> "високо нормално" to true
    s < 90 || d < 60 -> "ниско" to true
    s < 120 && d < 80 -> "оптимално" to false
    else -> "нормално" to false
}

@Composable
fun VitalsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pid = Store.current.value
    var kind by remember { mutableStateOf("bp") }
    val list = Store.vitalsOf(pid, kind)
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var pulse by remember { mutableStateOf("") }
    val hcAvailable = remember { runCatching { Health.available(ctx) }.getOrDefault(false) }
    val perm = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { got ->
        if (got.isEmpty()) Ui.toast = "Не даде достъп до Health Connect"
        else scope.launch {
            Ui.busy = "Взимам данните…"
            val n = runCatching { Health.import(ctx, pid) }.getOrDefault(-1)
            Ui.busy = null
            Ui.toast = when { n < 0 -> "Не успях да прочета Health Connect"; n == 0 -> "Няма нови записи"; else -> "Добавих $n записа" }
        }
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Кръвно, тегло, движение", "Ръчно или от Samsung Health, Mi Fitness и др.", Ico.HEART)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bp" to "Кръвно", "weight" to "Тегло", "pulse" to "Пулс", "steps" to "Крачки", "kcal" to "Калории", "sleep" to "Сън",
                    "glucose" to "Захар", "spo2" to "Кислород").forEach { (k, l) ->
                    Pill(l, kind == k, { kind = k; a = ""; b = "" })
                }
            }
            if (kind in listOf("steps", "kcal", "sleep")) bg.anastasov.izsledvaniya.data.Activity.avg(pid, kind)?.let { av ->
                T("Средно за 30 дни: " + when (kind) { "steps" -> "${Math.round(av)} крачки"; "kcal" -> "${Math.round(av)} активни ккал"; else -> "${fmt(Math.round(av * 10) / 10.0)} часа сън" },
                    15.sp, 700, C.blueText)
            }
            list.lastOrNull()?.let { v ->
                val (word, bad) = when (kind) {
                    "bp" -> bpWord(v.a, v.b ?: 0.0)
                    "pulse" -> when { v.a < 50 -> "нисък" to true; v.a > 100 -> "висок" to true; else -> "в норма" to false }
                    "steps" -> when { v.a < 5000 -> "малко движение" to true; v.a < 7500 -> "добре е, още малко" to false; else -> "отлично" to false }
                    "sleep" -> when { v.a < 6.5 -> "малко сън" to true; v.a > 9.5 -> "много сън" to false; else -> "добре" to false }
                    "kcal" -> "калории за деня" to false
                    "glucose" -> when { v.a < 3.9 -> "ниска" to true; v.a < 5.6 -> "добре (на гладно)" to false; v.a < 7.8 -> "добре след храна, висока на гладно" to false; else -> "висока" to true }
                    "spo2" -> when { v.a >= 95 -> "нормално" to false; v.a >= 92 -> "леко ниско" to true; else -> "ниско — при задух към лекар" to true }
                    else -> {
                        val h = num(Store.profile(pid).height)
                        if (h != null && h > 80) Calc.bmi(v.a, h).let { "ИТМ ${fmt(Math.round(it * 10) / 10.0)}" to (it < 18.5 || it >= 25) } else "" to false
                    }
                }
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(if (bad) C.red else C.sky).padding(18.dp)) {
                    T("ПОСЛЕДНО · ${dateBg(v.time.take(10))} ${v.time.drop(11).take(5)}", 12.sp, 700, if (bad) Color.White else C.ink, spacing = 1.sp)
                    T(vitalText(kind, v), 44.sp, 900, if (bad) Color.White else C.ink, line = 48.sp, spacing = (-1).sp)
                    if (word.isNotEmpty()) T(word, 15.sp, 700, if (bad) Color.White else C.ink)
                }
            }
            if (list.size >= 2) {
                val shape = RoundedCornerShape(22.dp)
                Box(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp)) {
                    VitalChart(list.takeLast(60), kind, Modifier.fillMaxWidth().height(200.dp))
                }
            }
            // Add by hand
            val shape = RoundedCornerShape(22.dp)
            Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                T("Запиши сега", 17.sp, 900, C.ink)
                when (kind) {
                    "bp" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { Field("Горно", a, { a = it.filter { c -> c.isDigit() }.take(3) }, keyboard = KeyboardType.Number) }
                        Box(Modifier.weight(1f)) { Field("Долно", b, { b = it.filter { c -> c.isDigit() }.take(3) }, keyboard = KeyboardType.Number) }
                        Box(Modifier.weight(1f)) { Field("Пулс", pulse, { pulse = it.filter { c -> c.isDigit() }.take(3) }, keyboard = KeyboardType.Number) }
                    }
                    "weight" -> Field("Тегло, кг", a, { a = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, keyboard = KeyboardType.Decimal)
                    "steps" -> Field("Крачки днес", a, { a = it.filter { c -> c.isDigit() }.take(6) }, keyboard = KeyboardType.Number)
                    "kcal" -> Field("Активни калории днес", a, { a = it.filter { c -> c.isDigit() }.take(5) }, keyboard = KeyboardType.Number)
                    "glucose" -> Field("Кръвна захар, mmol/L", a, { a = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, keyboard = KeyboardType.Decimal)
                    "spo2" -> Field("Кислород, %", a, { a = it.filter { c -> c.isDigit() }.take(3) }, keyboard = KeyboardType.Number)
                    "sleep" -> Field("Часове сън тази нощ", a, { a = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, keyboard = KeyboardType.Decimal)
                    else -> Field("Пулс в покой, уд/мин", a, { a = it.filter { c -> c.isDigit() }.take(3) }, keyboard = KeyboardType.Number)
                }
                Pill("Запиши", true, {
                    val now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).toString()
                    val x = num(a); val y = num(b)
                    val out = ArrayList<Vital>()
                    when {
                        x == null -> Ui.toast = "Напиши стойност"
                        kind == "bp" && (y == null || x < 50 || x > 260 || y < 30 || y > 160) -> Ui.toast = "Провери горното и долното"
                        else -> {
                            val time = if (kind in listOf("steps", "kcal", "sleep")) LocalDate.now().toString() + "T00:00" else now
                            out += Vital(Store.id(), pid, time, kind, x, if (kind == "bp") y else null, "Ръчно")
                            if (kind == "bp") num(pulse)?.let { out += Vital(Store.id(), pid, now, "pulse", it, null, "Ръчно") }
                            Store.addVitals(out)
                            if (kind == "weight") Store.updateProfile(Store.profile(pid).copy(weight = fmt(x)))
                            a = ""; b = ""; pulse = ""; Ui.toast = "Записано"
                        }
                    }
                })
            }
            // Health Connect
            Column(Modifier.fillMaxWidth().clip(shape).background(C.blueSoft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                T("От Samsung Health, Mi Fitness, часовник, кантар", 16.sp, 900, C.ink)
                T("Health Connect събира данните от приложенията за здраве на телефона. Взимам кръвно, тегло, пулс в покой, крачки, активни калории и сън — и ги отчитам в съветите.", 13.sp, 500, C.muted, line = 18.sp)
                if (hcAvailable) BigButton("Вземи от Health Connect", Ico.DOWN, onClick = {
                    scope.launch {
                        if (Health.granted(ctx).containsAll(Health.permissions)) {
                            Ui.busy = "Взимам данните…"
                            val n = runCatching { Health.import(ctx, pid) }.getOrDefault(-1)
                            Ui.busy = null
                            Ui.toast = when { n < 0 -> "Не успях да прочета Health Connect"; n == 0 -> "Няма нови записи"; else -> "Добавих $n записа" }
                        } else perm.launch(Health.permissions)
                    }
                }, bg = C.ink, fg = C.paper)
                else BigButton("Инсталирай Health Connect", Ico.DOWN, onClick = {
                    openUrl(ctx, "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")
                }, bg = C.ink, fg = C.paper)
                HealthHelp()
            }
            if (list.isNotEmpty()) {
                T("Записи", 18.sp, 900, C.ink, Modifier.padding(top = 4.dp))
                list.reversed().take(30).forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            T(vitalText(kind, v), 16.sp, 900, C.ink)
                            T("${dateBg(v.time.take(10))} ${v.time.drop(11).take(5)} · ${v.src}", 12.sp, 500, C.muted)
                        }
                        Box(Modifier.size(40.dp).clip(CircleShape).tap { Store.deleteVital(v.id) }, contentAlignment = Alignment.Center) { Icon(Ico.TRASH, C.muted, 16.dp) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Blood pressure (two lines, 140/90 marked) or a single line, on a time axis. */
@Composable
private fun VitalChart(list: List<Vital>, kind: String, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val small = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 10.sp, color = C.muted)
    val times = list.map { runCatching { LocalDateTime.parse(it.time).toLocalDate().toEpochDay().toDouble() + LocalDateTime.parse(it.time).hour / 24.0 }.getOrDefault(0.0) }
    val all = list.map { it.a } + list.mapNotNull { it.b } + (if (kind == "bp") listOf(140.0, 90.0) else emptyList())
    var min = all.min(); var max = all.max()
    if (max - min < 1e-9) { max += 1; min -= 1 }
    val pad = (max - min) * 0.12; min -= pad; max += pad
    Canvas(modifier) {
        val t0 = times.min(); val t1 = times.max().let { if (it - t0 < 1) t0 + 1 else it }
        fun x(t: Double) = ((t - t0) / (t1 - t0) * (size.width - 16.dp.toPx())).toFloat() + 8.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        fun y(v: Double) = (bottom - (v - min) / (max - min) * (bottom - 8.dp.toPx())).toFloat()
        if (kind == "bp") listOf(140.0, 90.0).forEach { v ->
            drawLine(C.red.copy(alpha = 0.6f), Offset(0f, y(v)), Offset(size.width, y(v)), 1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            drawText(measurer, fmt(v), Offset(size.width - 26.dp.toPx(), y(v) - 14.dp.toPx()), small.copy(color = C.redText))
        }
        fun line(vals: List<Double>, col: Color) {
            val p = Path()
            vals.forEachIndexed { i, v -> if (i == 0) p.moveTo(x(times[i]), y(v)) else p.lineTo(x(times[i]), y(v)) }
            drawPath(p, col, style = Stroke(2.5f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            vals.forEachIndexed { i, v -> drawCircle(col, 3.dp.toPx(), Offset(x(times[i]), y(v))) }
        }
        line(list.map { it.a }, C.ink)
        if (kind == "bp") line(list.map { it.b ?: it.a }, C.blueText)
        drawText(measurer, dateBg(list.first().time.take(10)), Offset(0f, bottom + 4.dp.toPx()), small)
        val last = dateBg(list.last().time.take(10)); val w = measurer.measure(last, small).size.width
        drawText(measurer, last, Offset(size.width - w, bottom + 4.dp.toPx()), small)
    }
}

private fun vitalText(kind: String, v: Vital) = when (kind) {
    "glucose" -> "${fmt(v.a)} mmol/L"
    "spo2" -> "${fmt(v.a)} %"
    "bp" -> "${fmt(v.a)}/${fmt(v.b ?: 0.0)}"
    "weight" -> "${fmt(v.a)} кг"
    "steps" -> "${Math.round(v.a)} крачки"
    "kcal" -> "${Math.round(v.a)} ккал"
    "sleep" -> "${fmt(v.a)} ч сън"
    else -> "${fmt(v.a)} уд/мин"
}

// ───────────── Blood donation ─────────────

@Composable
fun DonationsScreen() {
    val pid = Store.current.value
    val p = Store.profile(pid)
    val female = p.sex == "f"
    val list = Store.donationsOf(pid)
    val next = bg.anastasov.izsledvaniya.data.Donor.next(pid)
    val today = LocalDate.now()
    val ask = rememberNotifyAsk()
    var date by remember { mutableStateOf(dateBg(today.toString())) }
    var type by remember { mutableStateOf("whole") }
    var place by remember { mutableStateOf("") }
    val latest = Store.latest(pid)

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Кръводаряване", if (list.isEmpty()) "Кога може и как влияе на изследванията" else "${list.size} дарявания", Ico.DROP)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val canNow = next == null || !next.isAfter(today)
            val shape = RoundedCornerShape(22.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(if (canNow) C.sky else C.red).padding(18.dp)) {
                T(if (canNow) "МОЖЕШ ДА ДАРИШ" else "СЛЕДВАЩО ДАРЯВАНЕ", 12.sp, 700, if (canNow) C.ink else Color.White, spacing = 1.sp)
                T(if (canNow) "Днес" else dateBg(next.toString()), 44.sp, 900, if (canNow) C.ink else Color.White, line = 48.sp, spacing = (-1).sp)
                val yearAgo = today.minusYears(1).toString()
                val n = list.count { it.type == "whole" && it.date > yearAgo }
                T("Цяла кръв за последните 12 месеца: $n от ${bg.anastasov.izsledvaniya.data.Donor.perYear(female)}" + if (p.sex.isEmpty()) " (сложи пол в профила)" else "",
                    14.sp, 700, if (canNow) C.ink else Color.White)
            }
            // Eligibility from what the app knows
            Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T("Проверка по твоите данни", 17.sp, 900, C.ink)
                val hgb = latest["hgb"]?.first?.takeIf { it.text == null }
                val ferr = latest["ferr"]?.first?.takeIf { it.text == null }
                val weight = Store.vitalsOf(pid, "weight").lastOrNull()?.a ?: num(p.weight)
                Check("Възраст 18–65", p.age?.let { it in 18..65 }, p.age?.let { "$it г." } ?: "сложи година на раждане")
                Check("Тегло над 50 кг", weight?.let { it >= 50 }, weight?.let { "${fmt(it)} кг" } ?: "запиши тегло")
                val min = bg.anastasov.izsledvaniya.data.Donor.minHgb(female)
                Check("Хемоглобин поне ${fmt(min)} g/L", hgb?.let { it.value >= min }, hgb?.let { "${fmt(it.value)} от ${dateBg(latest["hgb"]!!.second.date)}" } ?: "няма изследване")
                if (ferr != null && ferr.value < 30) T("Феритинът ти е ${fmt(ferr.value)} — запасите от желязо са ниски. Добре е първо да ги възстановиш.", 13.sp, 700, C.redText, line = 18.sp)
                T("На място лекарят мери хемоглобина с капка от пръста и решава.", 12.sp, 500, C.muted)
            }
            // Add
            Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                T("Запиши даряване", 17.sp, 900, C.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Цяла кръв", type == "whole", { type = "whole" })
                    Pill("Плазма", type == "plasma", { type = "plasma" })
                    Pill("Тромбоцити", type == "platelets", { type = "platelets" })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { Field("Дата", date, { date = it }, keyboard = KeyboardType.Number) }
                    Box(Modifier.weight(1f)) { Field("Къде (по желание)", place, { place = it }) }
                }
                Pill("Запиши", true, {
                    val d = parseDate(date)
                    if (d == null) Ui.toast = "Напиши датата като 14.12.2026" else ask {
                        Store.addDonation(bg.anastasov.izsledvaniya.data.Donation(Store.id(), pid, d, type, place.trim()))
                        bg.anastasov.izsledvaniya.data.Donor.next(pid)?.takeIf { it.isAfter(today) }?.let { n ->
                            Store.addReminder(bg.anastasov.izsledvaniya.data.Reminder(Store.id(), pid, n.toString(), "Можеш отново да дариш кръв"))
                            Ui.toast = "Записано. Ще ти напомня на ${dateBg(n.toString())}"
                        } ?: run { Ui.toast = "Записано" }
                        place = ""
                    }
                })
            }
            list.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Ico.DROP, C.redText, 18.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        T(dateBg(d.date), 16.sp, 900, C.ink)
                        T(when (d.type) { "plasma" -> "Плазма"; "platelets" -> "Тромбоцити"; else -> "Цяла кръв" } + if (d.place.isNotEmpty()) " · " + d.place else "", 12.sp, 500, C.muted)
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).tap { Store.deleteDonation(d.id) }, contentAlignment = Alignment.Center) { Icon(Ico.TRASH, C.muted, 16.dp) }
                }
            }
            DonationInfo(female)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Check(label: String, ok: Boolean?, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(when (ok) { true -> C.blueSoft; false -> C.redSoft; null -> C.paper }), contentAlignment = Alignment.Center) {
            T(when (ok) { true -> "✓"; false -> "✕"; null -> "?" }, 13.sp, 900, when (ok) { true -> C.blueText; false -> C.redText; null -> C.muted })
        }
        T("  $label", 15.sp, 700, C.ink, Modifier.weight(1f))
        T(sub, 12.sp, 500, C.muted)
    }
}

@Composable
private fun DonationInfo(female: Boolean) {
    val parts = listOf(
        "Колко често" to "В България мъжете могат да даряват цяла кръв до 5 пъти в годината, жените — до 4, с поне 8 седмици между две дарявания. Плазма и тромбоцити — по-често, по преценка на центъра." +
            (if (female) " При млади жени с обилна менструация е по-разумно 1–2 пъти в годината — железните запаси се изчерпват най-лесно." else ""),
        "Кой може" to "На 18–65 години, над 50 кг, здрав в момента, хемоглобин поне 135 g/L за мъже и 125 g/L за жени. Не се дарява при бременност, кърмене, менструация, до 6 месеца след татуировка или пиърсинг.",
        "Как влияе на изследванията" to "Даряват се 450 мл кръв. Хемоглобинът пада малко и се възстановява за 4–8 седмици. Феритинът (запасът от желязо) пада повече и се възстановява за 2–4 месеца. Приложението отчита това: ако изследването е до 4 месеца след даряване, ще ти каже, че ниският хемоглобин или феритин може да е от него.",
        "Полезно ли е за теб" to "Основната полза е за болния, който получава кръвта. За теб: безплатна проверка на кръвната група, хемоглобина и за някои инфекции. При натрупване на желязо (хемохроматоза) редовното кръвопускане е лечение. Твърденията, че даряването пази сърцето на здрави хора, не са доказани.",
        "Кога да не даряваш" to "Ако феритинът ти е нисък, хемоглобинът е на границата, имаш анемия или се чувстваш уморен след предишното даряване. Тогава първо възстанови желязото.",
        "Преди и след" to "Преди: наспи се, хапни леко (не на гладно) и пий много вода. След: още течности, без тежки усилия и алкохол до края на деня, превръзката — поне 2 часа."
    )
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Какво да знаеш", 17.sp, 900, C.ink)
        parts.forEach { (h, b) ->
            var open by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.paper).tap(scaleTo = 0.99f) { open = !open }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(h, 15.sp, 700, C.ink, Modifier.weight(1f))
                    T(if (open) "−" else "+", 18.sp, 900, C.muted)
                }
                AnimatedVisibility(open) { T(b, 14.sp, 500, C.ink, Modifier.padding(top = 8.dp), line = 20.sp) }
            }
        }
        T("Източник: изискванията на центровете по трансфузионна хематология в България. Решението на място е на лекаря.", 12.sp, 500, C.muted, line = 16.sp)
    }
}

/** How to let Samsung Health / Mi Fitness / Zepp send their data to Health Connect. */
@Composable
private fun HealthHelp() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    val apps = listOf(
        Triple("Samsung Health", listOf(
            "Отвори Samsung Health → менюто (☰ или Профил) → Настройки → Health Connect.",
            "Включи синхронизацията и разреши да споделя: крачки, сън, пулс, кръвно, тегло, кръвна захар, кислород, калории.",
            "В Samsung Health → Настройки → Синхронизиране с акаунта натисни „Синхронизирай сега“.",
            "Върни се тук и натисни „Вземи от Health Connect“."
        ), "com.sec.android.app.shealth"),
        Triple("Mi Fitness", listOf(
            "Отвори Mi Fitness → Профил → Свързани приложения (Third-party data) → Health Connect.",
            "Включи и разреши данните (крачки, сън, пулс, тегло).",
            "Върни се тук и натисни „Вземи от Health Connect“."
        ), "com.xiaomi.wearable"),
        Triple("Zepp / Amazfit", listOf(
            "Отвори Zepp → Профил → Добави акаунти → Health Connect.",
            "Разреши данните и се върни тук."
        ), "com.huami.watch.hmwatchmanager")
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("Как да свържа приложението си", 14.sp, 900, C.ink)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            apps.forEach { (n, _, _) -> Pill(n, open == n, { open = if (open == n) null else n }) }
        }
        apps.firstOrNull { it.first == open }?.let { (n, steps, pkg) ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEachIndexed { i, s -> T("${i + 1}. $s", 14.sp, 500, C.ink, line = 20.sp) }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Отвори $n", true, {
                        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
                        if (i != null) ctx.startActivity(i) else openUrl(ctx, "https://play.google.com/store/apps/details?id=$pkg")
                    })
                    Pill("Настройки на Health Connect", false, {
                        val tries = listOf("android.health.connect.action.HEALTH_HOME_SETTINGS", "androidx.health.ACTION_HEALTH_CONNECT_SETTINGS")
                        if (tries.none { a -> runCatching { ctx.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess })
                            Ui.toast = "Не намерих Health Connect"
                    })
                }
            }
        }
    }
}


/** The next doctor's appointment within 30 days (shown on Начало and Инструменти). */
@Composable
fun NextVisit(pid: String, modifier: Modifier = Modifier) {
    val today = LocalDate.now()
    val v = Store.visitsOf(pid).filter { v -> v.next != null && v.next >= today.toString() && v.next <= today.plusDays(30).toString() }.minByOrNull { it.next!! } ?: return
    Column(modifier) {
        run {
            val shape = RoundedCornerShape(20.dp)
            Row(
                Modifier.fillMaxWidth().appear(0).clip(shape).background(C.ink).tap(scaleTo = 0.98f) { Ui.go(Screen.Visit(v.id)) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Ico.STETH, C.sky, 24.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    T((if (v.booked) "Час на " else "Запиши час до ") + dateBg(v.next!!), 16.sp, 900, C.paper)
                    T(listOf(v.specialty, v.doctor).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { v.kind }, 13.sp, 500, C.inkSoft, maxLines = 1)
                }
            }
        }
    }
}

/** Разделът „Инструменти“ в долното меню. */
@Composable
fun ToolsScreen() {
    val pid = Store.current.value
    Column(Modifier.fillMaxSize().background(C.paper)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
                T(Store.profile(pid).name, 13.sp, 700, C.muted)
                T("Инструменти", 28.sp, 900, C.ink)
                T("Кръвно, лекарства, прегледи, дарения и сметки", 14.sp, 500, C.muted, Modifier.padding(top = 2.dp))
            }
            ToolsGrid(pid, Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp))
            Spacer(Modifier.height(24.dp))
        }
        BottomBar(active = "tools")
    }
}
