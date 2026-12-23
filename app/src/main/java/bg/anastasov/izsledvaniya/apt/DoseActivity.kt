package bg.anastasov.izsledvaniya.apt

import android.app.NotificationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime

/** Екранът „Време за лекарство“ – показва се на цял екран, дори при заключен телефон. */
class DoseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        Th.c = DarkPal
        val db = AptStore.load(this)
        var slot = intent.getLongExtra("slot", 0)
        if (slot == 0L) slot = Slots.next(db, LocalDateTime.now().minusDays(1)) ?: 0
        val doses = if (slot == 0L) emptyList() else Slots.day(db, Slots.time(slot).toLocalDate())
            .filter { it.slot == slot && Slots.taken(db, it.med.id, slot) == null }
        if (doses.isEmpty()) { finish(); return }
        val t = Slots.time(slot)
        val who = doses.map { it.med.owner }.distinct().singleOrNull()?.takeIf { it.isNotEmpty() }?.let { Logic.ownerName(db, it) }
        setContent {
            DoseScreen(
                "%d:%02d · %s".format(t.hour, t.minute, Slots.partOfDay(t.hour * 60 + t.minute)) + (who?.let { " · $it" } ?: ""),
                doses,
                onTake = { Notify.takeAll(this, slot, doses.map { it.med.id }.toLongArray()); finish() },
                onSkip = { Notify.takeAll(this, slot, doses.map { it.med.id }.toLongArray(), skipped = true); finish() },
                onSnooze = { Notify.snooze(this, slot, doses.map { it.med.id }.toLongArray()); finish() }
            )
        }
    }

    /** Друга доза, докато екранът още стои отворен: показва новата. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent); setIntent(intent); recreate()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { getSystemService(NotificationManager::class.java) }
    }
}

@Composable
private fun DoseScreen(title: String, doses: List<Dose>, onTake: () -> Unit, onSkip: () -> Unit, onSnooze: () -> Unit) {
    val p = DarkPal
    val inf = rememberInfiniteTransition(label = "pulse")
    val s by inf.animateFloat(1f, 1.08f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    val ring by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearOutSlowInEasing)), label = "r")
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0F1E1B)).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        T(title, 18.sp, p.mute, 700, align = TextAlign.Center)
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(220.dp).scale(0.7f + ring * 0.5f).clip(CircleShape).background(p.primary.copy(alpha = 0.25f * (1f - ring))))
                Box(Modifier.size(150.dp).scale(s).clip(CircleShape).background(p.primary), contentAlignment = Alignment.Center) {
                    Ico(Ic.PILL, p.onPrimary, 72.dp, 1.8f)
                }
            }
            Spacer(Modifier.height(28.dp))
            doses.forEach { d ->
                T(d.med.name, if (doses.size > 2) 26.sp else 34.sp, p.ink, 800, align = TextAlign.Center, lineHeight = if (doses.size > 2) 32.sp else 40.sp)
                T("${d.amount} ${d.med.form.unit}" + if (d.med.note.isNotBlank()) " · ${d.med.note}" else "", 20.sp, p.mute, 600, align = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
            }
        }
        Jelly("Изпих го", Modifier.fillMaxWidth(), Ic.CHECK, height = 72.dp, onClick = onTake)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().press(onClick = onSnooze).height(60.dp).clip(RoundedCornerShape(30.dp)).background(Color.White.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) { T("Напомни след 15 мин", 18.sp, Color.White, 700) }
        Box(Modifier.padding(top = 6.dp).press(onClick = onSkip).height(48.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) { T("Пропускам тази доза", 16.sp, p.mute, 700) }
    }
}
