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
            T("Общи съвети за хора, които се чувстват добре. Ако някой в семейството е болен от това или ти самият имаш болест – по-често, както каже лекарят. Прегледите и изследванията, които записваш, се отчитат сами.",
                12.sp, 500, C.muted, line = 17.sp, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

