package bg.anastasov.izsledvaniya.apt

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.TextStyle
import java.util.Locale

private val BG = Locale.forLanguageTag("bg")

fun dateTitle(d: java.time.LocalDate) =
    d.dayOfWeek.getDisplayName(TextStyle.FULL, BG).replaceFirstChar { it.uppercase() } + ", " + d.dayOfMonth + " " + d.month.getDisplayName(TextStyle.FULL, BG)

@Composable
fun TodayScreen() {
    val a = LocalApp.current
    val db = a.db
    val doses = Slots.day(db, a.today)
    val nowSlot = Slots.of(a.now)
    val done = doses.count { Slots.taken(db, it.med.id, it.slot)?.skipped == false }
    val low = db.meds.filter { it.plan != null && it.qty in 0..5 }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 130.dp)) {
        Header(bottom = 64.dp) {
            AptTabs()
            T(dateTitle(a.today), 13.sp, C.mute, 600)
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Лекарства днес", 22.sp, C.onHeader, 800, Modifier.weight(1f))
                Btn("Календар", kind = Kind.SOFT, icon = Ic.CAL, height = 38.dp) { bg.anastasov.izsledvaniya.ui.Ui.go(bg.anastasov.izsledvaniya.ui.Screen.MedCal) }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp).offset(y = (-44).dp)) {
            Card(Modifier.fillMaxWidth(), float = true) {
                if (doses.isEmpty()) {
                    T("Днес няма напомняния", 17.sp, C.ink, 800)
                    T("Отвори лекарство от аптечката и натисни „Напомняне за прием“.", 13.sp, C.mute, 600)
                    Spacer(Modifier.height(12.dp))
                    Btn("Към аптечката", Modifier.fillMaxWidth(), Kind.SOFT) { a.tab = Tab.CABINET }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                            Ring(done.toFloat() / doses.size)
                            T("$done/${doses.size}", 13.sp, C.ink, 800)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            val next = doses.firstOrNull { it.slot >= nowSlot - 60 && Slots.taken(db, it.med.id, it.slot) == null }
                            T(if (done == doses.size) "Всичко за днес е изпито" else "Изпити $done от ${doses.size}", 17.sp, C.ink, 800)
                            T(next?.let { "Следващо: ${it.med.name} в ${Slots.hm(Slots.time(it.slot).let { t -> t.hour * 60 + t.minute })}" } ?: "Браво!", 13.sp, C.mute, 600, maxLines = 2)
                        }
                    }
                }
            }
            if (low.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Hint("Купи още: " + low.joinToString(", ") { "${it.name} (${Logic.qtyText(it)})" })
            }
            val parts = doses.groupBy { val t = Slots.time(it.slot); t.hour * 60 + t.minute }
            parts.forEach { (min, list) ->
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(Slots.hm(min), 17.sp, C.ink, 800)
                    Spacer(Modifier.width(8.dp))
                    T(Slots.partOfDay(min), 13.sp, C.mute, 600)
                }
                Spacer(Modifier.height(8.dp))
                list.forEach { d ->
                    DoseRow(d, nowSlot)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun Ring(p: Float) {
    val v by animateFloatAsState(p, spring(0.7f), label = "ring")
    val track = C.soft; val col = C.primary
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val st = androidx.compose.ui.graphics.drawscope.Stroke(6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(track, 0f, 360f, false, style = st, topLeft = androidx.compose.ui.geometry.Offset(3.dp.toPx(), 3.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()))
        drawArc(col, -90f, 360f * v, false, style = st, topLeft = androidx.compose.ui.geometry.Offset(3.dp.toPx(), 3.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()))
    }
}

@Composable
private fun DoseRow(d: Dose, nowSlot: Long) {
    val a = LocalApp.current
    val t = Slots.taken(a.db, d.med.id, d.slot)
    val taken = t != null && !t.skipped
    val missed = t == null && nowSlot > d.slot + 120
    val sub = when {
        taken -> "изпито в " + Slots.time(t!!.at / 60_000).let { "%d:%02d".format(it.hour, it.minute) }
        t?.skipped == true -> "пропуснато"
        missed -> "не е отбелязано"
        else -> "${d.amount} ${d.med.form.unit}"
    } + if (d.med.owner.isNotEmpty()) " · ${Logic.ownerName(a.db, d.med.owner)}" else ""
    Card(Modifier.fillMaxWidth(), radius = 18.dp, pad = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Check(taken, missed) { if (taken) a.undoTake(d.med.id, d.slot) else a.take(d.med.id, d.slot) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(d.med.name, 15.sp, C.ink, 700, maxLines = 1)
                T(sub, 12.sp, if (missed) C.warn else C.mute, 600, maxLines = 1)
            }
        }
    }
}

@Composable
fun Check(on: Boolean, warn: Boolean = false, size: androidx.compose.ui.unit.Dp = 36.dp, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) C.success else Color.Transparent, label = "chk")
    val s by animateFloatAsState(if (on) 1f else 0f, spring(0.45f, 500f), label = "chks")
    Box(
        Modifier.press(onClick = onClick).size(size).clip(CircleShape).background(bg)
            .border(if (on) 0.dp else 2.5.dp, if (warn) C.warn else C.mute, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.scale(s)) { Ico(Ic.CHECK, Color.White, size * 0.6f, 2.8f) }
    }
}

@Composable
fun Centered(text: String) = T(text, 15.sp, C.mute, 600, Modifier.fillMaxWidth().padding(24.dp), TextAlign.Center)

@Suppress("unused")
private val keep = RoundedCornerShape(0.dp)
