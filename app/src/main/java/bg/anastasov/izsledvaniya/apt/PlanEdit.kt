package bg.anastasov.izsledvaniya.apt

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(id: Long) {
    val a = LocalApp.current
    val m = a.med(id) ?: run { LaunchedEffect(Unit) { a.back() }; return }
    var times by remember { mutableStateOf(m.plan?.times?.sorted() ?: listOf(8 * 60)) }
    var days by remember { mutableIntStateOf(m.plan?.days ?: 127) }
    var amount by remember { mutableIntStateOf(m.plan?.amount ?: 1) }
    var newTime by remember { mutableIntStateOf(20 * 60) }
    // Период на прием: от коя дата (по подразбиране днес) и до коя (празно = постоянно).
    var from by remember { mutableStateOf(m.plan?.from?.takeIf { it.isNotEmpty() } ?: java.time.LocalDate.now().toString()) }
    var to by remember { mutableStateOf(m.plan?.to ?: "") }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        Row(Modifier.statusBarsPadding().padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(Ic.BACK) { a.back() }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Напомняне за прием", 20.sp, C.ink, 800)
                T(m.name, 13.sp, C.mute, 600, maxLines = 1)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Label("В колко часа")
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                times.forEach { t ->
                    Row(
                        Modifier.clip(CircleShape).background(C.primary).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        T(Slots.hm(t), 17.sp, C.onPrimary, 800)
                        Spacer(Modifier.width(6.dp))
                        RoundBtn(Ic.CLOSE, bg = C.onPrimary.copy(alpha = 0.18f), fg = C.onPrimary, size = 30.dp) { times = times - t }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Card(Modifier.fillMaxWidth()) {
                T("Добави час", 13.sp, C.mute, 600)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stepper("%02d".format(newTime / 60), { newTime = (newTime - 60 + 1440) % 1440 }, { newTime = (newTime + 60) % 1440 }, wide = 36.dp)
                    T(":", 20.sp, C.ink, 800)
                    Stepper("%02d".format(newTime % 60), { newTime = newTime / 60 * 60 + (newTime % 60 + 45) % 60 }, { newTime = newTime / 60 * 60 + (newTime % 60 + 15) % 60 }, wide = 36.dp)
                }
                Spacer(Modifier.height(12.dp))
                Btn("Добави ${Slots.hm(newTime)}", Modifier.fillMaxWidth(), Kind.SOFT, Ic.PLUS) {
                    if (newTime !in times) times = (times + newTime).sorted()
                }
            }

            Spacer(Modifier.height(22.dp))
            Label("Кои дни")
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DayNames.forEachIndexed { i, d ->
                    val on = days and (1 shl i) != 0
                    val bg by animateColorAsState(if (on) C.primary else C.surface, label = "day")
                    Box(
                        Modifier.press { days = days xor (1 shl i) }.size(42.dp).clip(CircleShape).background(bg),
                        contentAlignment = Alignment.Center
                    ) { T(d, 13.sp, if (on) C.onPrimary else C.mute, 700) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Всеки ден", days == 127) { days = 127 }
                Chip("Делнични", days == 31) { days = 31 }
            }

            Spacer(Modifier.height(22.dp))
            Label("Приемам от")
            Spacer(Modifier.height(10.dp))
            DateStep(from) { from = it }
            Spacer(Modifier.height(16.dp))
            Label("До")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Постоянно", to.isEmpty()) { to = "" }
                listOf(7 to "7 дни", 14 to "2 седм.", 30 to "1 мес.", 90 to "3 мес.").forEach { (n, t) ->
                    val end = java.time.LocalDate.parse(from).plusDays(n - 1L).toString()
                    Chip(t, to == end) { to = end }
                }
            }
            if (to.isNotEmpty()) { Spacer(Modifier.height(10.dp)); DateStep(to) { to = if (it < from) from else it } }

            Spacer(Modifier.height(22.dp))
            Label("По колко наведнъж")
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stepper("$amount", { amount = maxOf(1, amount - 1) }, { amount = minOf(10, amount + 1) }, wide = 40.dp)
                T(m.form.unit, 15.sp, C.mute, 600)
            }
            Spacer(Modifier.height(16.dp))
            T("Ще звъня в тези часове с екран на цял екран, дори телефонът да е заключен. Като натиснеш „Изпих го“, намалявам броя в кутията.", 13.sp, C.mute, 500)
            Spacer(Modifier.height(24.dp))
            if (m.plan != null) {
                Btn("Спри напомнянето", Modifier.fillMaxWidth(), Kind.DANGER) {
                    a.saveMed(m.copy(plan = null)); a.back(); a.say("Напомнянето е спряно")
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Jelly("Запази", Modifier.fillMaxWidth(), Ic.CHECK) {
                if (times.isEmpty() || days == 0) { a.say("Избери поне един час и един ден"); return@Jelly }
                a.saveMed(m.copy(plan = Plan(times.sorted(), days, amount, from, to)))
                a.back(); a.say("Ще напомням в ${times.sorted().joinToString(", ") { Slots.hm(it) }}")
            }
        }
    }
}


/** Дата със стрелки: ден ± и месец ±. */
@Composable
private fun DateStep(iso: String, onChange: (String) -> Unit) {
    val d = runCatching { java.time.LocalDate.parse(iso) }.getOrDefault(java.time.LocalDate.now())
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stepper("%02d".format(d.dayOfMonth), { onChange(d.minusDays(1).toString()) }, { onChange(d.plusDays(1).toString()) }, wide = 36.dp)
        Stepper("%02d".format(d.monthValue), { onChange(d.minusMonths(1).toString()) }, { onChange(d.plusMonths(1).toString()) }, wide = 36.dp)
        Stepper("${d.year}", { onChange(d.minusYears(1).toString()) }, { onChange(d.plusYears(1).toString()) }, wide = 52.dp)
    }
}
