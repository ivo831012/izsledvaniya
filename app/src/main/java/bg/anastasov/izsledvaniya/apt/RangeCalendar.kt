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

/**
 * Периодът на прием. Горе два бутона – „От“ и „До“: избираш кой сменяш, после докосваш ден в календара.
 * След „От“ сам минава на „До“. „Постоянно“ = без край.
 */
@Composable
fun RangeCalendar(from: String, to: String, onChange: (String, String) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(runCatching { LocalDate.parse(from) }.getOrDefault(LocalDate.now()))) }
    var target by remember { mutableStateOf("from") }
    val today = LocalDate.now().toString()

    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("from" to ("От" to dmy(from)), "to" to ("До" to (if (to.isEmpty()) "постоянно" else dmy(to)))).forEach { (k, lv) ->
                val on = target == k
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) C.primary else C.soft)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            target = k
                            val d = if (k == "to" && to.isNotEmpty()) to else from
                            runCatching { month = YearMonth.from(LocalDate.parse(d)) }
                        }.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    T(lv.first, 12.sp, if (on) C.onPrimary else C.mute, 700)
                    T(lv.second, 17.sp, if (on) C.onPrimary else C.ink, 800)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Постоянно", to.isEmpty()) { onChange(from, ""); target = "from" }
            listOf(7 to "7 дни", 30 to "1 мес.", 90 to "3 мес.").forEach { (n, t) ->
                val end = runCatching { LocalDate.parse(from).plusDays(n - 1L).toString() }.getOrDefault("")
                Chip(t, to == end) { onChange(from, end) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth(), pad = PaddingValues(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Ic.BACK, size = 36.dp) { month = month.minusMonths(1) }
                T("${MonthNames[month.monthValue - 1]} ${month.year}", 16.sp, C.ink, 800, Modifier.weight(1f), align = TextAlign.Center)
                RoundBtn(Ic.CHEV, size = 36.dp) { month = month.plusMonths(1) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) { WeekShort.forEach { T(it, 12.sp, C.mute, 700, Modifier.weight(1f), align = TextAlign.Center) } }
            val lead = month.atDay(1).dayOfWeek.value - 1
            val rows = (lead + month.lengthOfMonth() + 6) / 7
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    for (c in 0 until 7) {
                        val i = r * 7 + c - lead
                        if (i < 0 || i >= month.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(40.dp)); continue }
                        val d = month.atDay(i + 1).toString()
                        val isFrom = d == from
                        val isTo = d == to
                        val end = if (to.isEmpty()) today else to
                        val inside = d > from && d < end || (to.isEmpty() && d == today && d > from)
                        val band = when {
                            isFrom && end > from -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                            isTo && from != to -> RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Box(
                            Modifier.weight(1f).height(40.dp)
                                .background(if (inside || (isFrom && end > from) || (isTo && from != to)) C.primarySoft else Color.Transparent, band)
                                .clickable(remember { MutableInteractionSource() }, null) {
                                    if (target == "from") {
                                        onChange(d, if (to.isNotEmpty() && to < d) "" else to); target = "to"
                                    } else {
                                        if (d >= from) onChange(from, d) else { onChange(d, ""); target = "to" }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(if (isFrom || isTo) C.primary else Color.Transparent), contentAlignment = Alignment.Center) {
                                T("${i + 1}", 14.sp, when { isFrom || isTo -> C.onPrimary; d == today -> C.primaryText; d > today && to.isEmpty() && d > from -> C.mute; else -> C.ink },
                                    if (isFrom || isTo || d == today) 800 else 600)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            T(if (target == "from") "Докосни деня, от който го приемаш" else "Докосни последния ден – или остави „постоянно“", 12.sp, C.mute, 600)
        }
    }
}
