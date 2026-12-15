package bg.anastasov.izsledvaniya.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.FeelEntry
import bg.anastasov.izsledvaniya.data.Icd
import bg.anastasov.izsledvaniya.data.Screening
import bg.anastasov.izsledvaniya.data.Store
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// ───────────── Voice ─────────────

/** A microphone that turns speech into text (Bulgarian), for notes right after the doctor's office. */
@Composable
fun VoiceButton(onText: (String) -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { onText(it) }
    }
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(C.red).tap {
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bg-BG")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Кажи какво каза лекарят")
            runCatching { launcher.launch(i) }.onFailure { Ui.toast = "Няма разпознаване на говор на този телефон" }
        },
        contentAlignment = Alignment.Center
    ) { Icon(Ico.MIC, Color.White, 20.dp, 2.2f) }
}

// ───────────── Diagnoses ─────────────

/** Diagnosis codes (МКБ-10) found in a text, each with its name and a plain explanation. */
@Composable
fun DiagnosesCard(text: String) {
    val dx = Icd.find(text)
    if (dx.isEmpty()) return
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.blueSoft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Диагнози", 16.sp, 900, C.ink)
        dx.forEach { d ->
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(C.ink).padding(horizontal = 8.dp, vertical = 3.dp)) { T(d.code, 13.sp, 900, C.paper) }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    T(d.name, 14.sp, 700, C.ink, line = 19.sp)
                    if (d.about.isNotEmpty()) T(d.about, 13.sp, 500, C.muted, line = 18.sp)
                    else if (!d.known) T("Още нямам обяснение за този код — показвам раздела му.", 12.sp, 500, C.muted)
                }
            }
        }
    }
}

// ───────────── Screening ─────────────

@Composable
fun ScreeningScreen() {
    val pid = Store.current.value
    val p = Store.profile(pid)
    val items = Screening.forPerson(p).map { Screening.state(pid, it) }.sortedBy { it.due }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Профилактика", if (p.age == null || p.sex.isEmpty()) "Сложи година на раждане и пол в профила — списъкът ще е точен" else "${p.name} · ${p.age} г.", Ico.SHIELD)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (p.age == null || p.sex.isEmpty()) Pill("Попълни профила", true, { Ui.go(Screen.Profile(pid)) })
            items.forEachIndexed { i, st ->
                val due = !st.due.isAfter(today)
                val soon = !due && ChronoUnit.DAYS.between(today, st.due) < 60
                var open by remember(st.item.id) { mutableStateOf(false) }
                val shape = RoundedCornerShape(20.dp)
                Column(
                    Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.99f) { open = !open }.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(when { due -> C.red; soon -> Color(0xFFF2A93B); else -> C.sky }))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            T(st.item.title, 15.sp, 700, C.ink, line = 20.sp)
                            T(
                                when {
                                    st.last == null -> "Няма запис — време е"
                                    due -> "Последно ${dateBg(st.last)} (${st.source}) · време е"
                                    else -> "Последно ${dateBg(st.last)} · следващо ${dateBg(st.due.toString())}"
                                }, 12.sp, 500, if (due) C.redText else C.muted
                            )
                        }
                    }
                    if (open) {
                        T(st.item.why, 14.sp, 500, C.ink, line = 20.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Направено днес", true, { Store.markScreen(pid, st.item.id, today.toString()); Ui.toast = "Отбелязах" })
                            Pill("Запиши преглед", false, { Ui.go(Screen.Visit(null)) })
                        }
                    }
                }
            }
            T("Ориентировъчни препоръки за хора без оплаквания. При фамилна обремененост или болест — по-често, по преценка на лекаря. Прегледите и изследванията, които записваш, се отчитат сами.",
                12.sp, 500, C.muted, line = 17.sp, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

// ───────────── How I feel ─────────────

object Feel {
    val keys = listOf("energy" to "Енергия", "sleep" to "Сън", "mood" to "Настроение", "head" to "Главоболие", "pain" to "Болки", "stress" to "Стрес")
    /** For these, 5 is bad (много главоболие); for the rest 5 is good. */
    val badHigh = setOf("head", "pain", "stress")
    val colors = mapOf("energy" to Color(0xFF2C99D6), "sleep" to Color(0xFF7C5CD6), "mood" to Color(0xFF1E9E6A), "head" to Color(0xFFEB2F33), "pain" to Color(0xFFE08A1E), "stress" to Color(0xFF0B2236))
}

@Composable
fun FeelScreen() {
    val pid = Store.current.value
    val today = LocalDate.now().toString()
    val existing = Store.feelOf(pid).firstOrNull { it.date == today }
    val vals = remember { mutableStateMapOf<String, Int>().apply { existing?.v?.let { putAll(it) } } }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var show by remember { mutableStateOf("energy") }
    val list = Store.feelOf(pid)

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop("Самочувствие", "Как си днес — 10 секунди", Ico.SMILE)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Feel.keys.forEach { (k, label) ->
                        Column {
                            T(label + if (k in Feel.badHigh) " (5 = силно)" else " (5 = отлично)", 14.sp, 700, C.ink, Modifier.padding(bottom = 6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                (1..5).forEach { n ->
                                    val on = vals[k] == n
                                    val sc by animateFloatAsState(if (on) 1.12f else 1f, spring(dampingRatio = 0.45f), label = "dot")
                                    Box(
                                        Modifier.weight(1f).height(44.dp).scale(sc).clip(RoundedCornerShape(14.dp))
                                            .background(if (on) Feel.colors[k] ?: C.ink else C.paper)
                                            .border(2.dp, if (on) Color.Transparent else C.line, RoundedCornerShape(14.dp))
                                            .tap { if (vals[k] == n) vals.remove(k) else vals[k] = n },
                                        contentAlignment = Alignment.Center
                                    ) { T("$n", 16.sp, 900, if (on) Color.White else C.muted) }
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { NoteField("Бележка", note, { note = it }, "например: настинка, тежък ден, нова диета") }
                        VoiceButton { t -> note = (note + " " + t).trim() }
                    }
                }
                if (list.size >= 2) {
                    T("Във времето", 18.sp, 900, C.ink, Modifier.padding(top = 4.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Feel.keys.forEach { (k, l) -> Pill(l, show == k, { show = k }) }
                    }
                    Box(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp)) {
                        FeelChart(list.takeLast(90), show, Modifier.fillMaxWidth().height(160.dp))
                    }
                    T("Червените черти са датите на изследванията.", 12.sp, 500, C.muted)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        Box(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 8.dp)) {
            BigButton(if (existing == null) "Запиши за днес" else "Обнови днешния запис", Ico.CHECK, onClick = {
                if (vals.isEmpty()) Ui.toast = "Избери поне едно"
                else { Store.saveFeel(FeelEntry(existing?.id ?: Store.id(), pid, today, vals.toMap(), note.trim())); Ui.toast = "Записано"; Ui.back() }
            }, bg = C.ink, fg = C.paper)
        }
    }
}

@Composable
private fun FeelChart(list: List<FeelEntry>, key: String, modifier: Modifier) {
    val pts = list.mapNotNull { e -> e.v[key]?.let { LocalDate.parse(e.date).toEpochDay() to it } }
    val tests = Store.testsOf(Store.current.value).map { LocalDate.parse(it.date).toEpochDay() }
    val col = Feel.colors[key] ?: C.ink
    Canvas(modifier) {
        if (pts.isEmpty()) return@Canvas
        val d0 = pts.first().first.toFloat(); val d1 = maxOf(pts.last().first.toFloat(), d0 + 1)
        fun x(d: Long) = (d - d0) / (d1 - d0) * size.width
        fun y(v: Int) = size.height - (v - 1) / 4f * size.height
        tests.filter { it >= d0 && it <= d1 }.forEach { t -> drawLine(C.red.copy(alpha = 0.5f), Offset(x(t), 0f), Offset(x(t), size.height), 2.dp.toPx()) }
        (1..5).forEach { v -> drawLine(C.line, Offset(0f, y(v)), Offset(size.width, y(v)), 1f) }
        val p = Path()
        pts.forEachIndexed { i, (d, v) -> if (i == 0) p.moveTo(x(d), y(v)) else p.lineTo(x(d), y(v)) }
        drawPath(p, col, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        pts.forEach { (d, v) -> drawCircle(col, 4.dp.toPx(), Offset(x(d), y(v))) }
    }
}

/** On a marker: how one felt in the week around the latest test. */
@Composable
fun FeelAroundTest(pid: String, date: String) {
    val d = LocalDate.parse(date)
    val near = Store.feelOf(pid).filter { Math.abs(ChronoUnit.DAYS.between(d, LocalDate.parse(it.date))) <= 7 }
    if (near.isEmpty()) return
    val avg = Feel.keys.mapNotNull { (k, l) -> near.mapNotNull { it.v[k] }.takeIf { it.isNotEmpty() }?.let { l to it.average() } }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Feel) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Ico.SMILE, C.blueText, 22.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            T("Самочувствие около изследването", 14.sp, 700, C.ink)
            T(avg.joinToString(" · ") { (l, v) -> "$l ${fmt(Math.round(v * 10) / 10.0)}" }, 12.sp, 500, C.muted, line = 17.sp)
        }
    }
}
