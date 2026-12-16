package bg.anastasov.izsledvaniya.apt

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

val MonthNames = listOf("Януари", "Февруари", "Март", "Април", "Май", "Юни", "Юли", "Август", "Септември", "Октомври", "Ноември", "Декември")
val WeekShort = listOf("П", "В", "С", "Ч", "П", "С", "Н")

fun dmy(iso: String) = iso.split("-").takeIf { it.size == 3 }?.reversed()?.joinToString(".") ?: ""

/** „16.12.2026“ / „16.12.26“ / „16/12/2026“ → ISO; null ако не е дата. */
fun parseDmy(s: String): String? = runCatching {
    val p = s.trim().split('.', '/', '-', ' ').filter { it.isNotBlank() }.map { it.toInt() }
    if (p.size != 3) return null
    LocalDate.of(if (p[2] < 100) 2000 + p[2] else p[2], p[1], p[0]).toString()
}.getOrNull()

/** Само пълна дата с 4-цифрена година – да не скача, докато се пише. */
private fun full(t: String) = if (Regex("\\d{4}\\s*$").containsMatchIn(t)) parseDmy(t) else null

/**
 * Периодът на прием: от – до. Докосваш първия ден, после последния – дните между тях се оцветяват.
 * Датите може и да се напишат. Празно „до“ = постоянно.
 */
@Composable
fun RangeCalendar(from: String, to: String, onChange: (String, String) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(runCatching { LocalDate.parse(from) }.getOrDefault(LocalDate.now()))) }
    // Какво чака следващото докосване: началото или края.
    var pickingEnd by remember { mutableStateOf(false) }
    var fromText by remember(from) { mutableStateOf(dmy(from)) }
    var toText by remember(to) { mutableStateOf(dmy(to)) }

    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(fromText, { t -> fromText = t.take(10); full(t)?.let { iso -> onChange(iso, if (to.isNotEmpty() && to < iso) iso else to); month = YearMonth.from(LocalDate.parse(iso)) } },
                "Приемам от", Modifier.weight(1f), hint = "дд.мм.гггг")
            Field(toText, { t -> toText = t.take(10); if (t.isBlank()) onChange(from, "") else full(t)?.let { iso -> if (iso >= from) onChange(from, iso) } },
                "До", Modifier.weight(1f), hint = "постоянно")
        }
        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth(), pad = PaddingValues(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Ic.BACK, size = 36.dp) { month = month.minusMonths(1) }
                T("${MonthNames[month.monthValue - 1]} ${month.year}", 16.sp, C.ink, 800, Modifier.weight(1f), align = TextAlign.Center)
                RoundBtn(Ic.CHEV, size = 36.dp) { month = month.plusMonths(1) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) { WeekShort.forEach { T(it, 12.sp, C.mute, 700, Modifier.weight(1f), align = TextAlign.Center) } }
            val first = month.atDay(1)
            val lead = first.dayOfWeek.value - 1
            val cells = lead + month.lengthOfMonth()
            val rows = (cells + 6) / 7
            val today = LocalDate.now().toString()
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    for (c in 0 until 7) {
                        val i = r * 7 + c - lead
                        if (i < 0 || i >= month.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(40.dp)); continue }
                        val d = month.atDay(i + 1).toString()
                        val isFrom = d == from
                        val isTo = d == to
                        val inside = from.isNotEmpty() && d > from && (if (to.isEmpty()) d <= today else d < to)
                        val open = to.isEmpty() && d > from && d > today
                        // Лентата на периода: от началото до края (или до днес, ако е постоянно).
                        val band = when {
                            isFrom && (to.isNotEmpty() && to != from || to.isEmpty()) -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                            isTo && from != to -> RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Box(
                            Modifier.weight(1f).height(40.dp)
                                .background(if (inside || (isFrom && to != from) || (isTo && from != to)) C.primarySoft else Color.Transparent, band)
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    if (!pickingEnd) { onChange(d, ""); pickingEnd = true }
                                    else { if (d >= from) onChange(from, d) else onChange(d, ""); pickingEnd = d < from }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).background(if (isFrom || isTo) C.primary else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                T("${i + 1}", 14.sp, when { isFrom || isTo -> C.onPrimary; open -> C.mute.copy(alpha = 0.6f); d == today -> C.primaryText; else -> C.ink },
                                    if (isFrom || isTo || d == today) 800 else 600)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            T(
                when {
                    pickingEnd -> "Сега докосни последния ден (или остави „постоянно“)"
                    to.isEmpty() -> "От ${dmy(from)} – постоянно. Докосни ден, за да започнеш отначало."
                    else -> "От ${dmy(from)} до ${dmy(to)} · ${java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(from), LocalDate.parse(to)) + 1} дни"
                }, 12.sp, C.mute, 600
            )
        }
    }
}
