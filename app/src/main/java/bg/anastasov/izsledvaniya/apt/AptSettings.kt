package bg.anastasov.izsledvaniya.apt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MoreScreen() {
    val a = LocalApp.current
    val s = a.db.settings
    var wipe by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 130.dp)) {
            Header {
                AptTabs()
                T("Аптечка", 13.sp, C.mute, 600)
                T("Настройки", 22.sp, C.onHeader, 800)
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            T("Известие за срокове", 15.sp, C.ink, 700)
                            T("Месец преди да изтече и когато изтече", 13.sp, C.mute, 500)
                        }
                        Toggle(s.expiryAlerts) { v -> a.settings { it.copy(expiryAlerts = v) } }
                    }
                    if (s.expiryAlerts) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T("В колко часа", 14.sp, C.mute, 600, Modifier.weight(1f))
                            Stepper("${s.alertHour}:00", { a.settings { it.copy(alertHour = (it.alertHour + 23) % 24) } }, { a.settings { it.copy(alertHour = (it.alertHour + 1) % 24) } }, wide = 64.dp)
                        }
                    }
                }
                Card(Modifier.fillMaxWidth()) {
                    T("Ако не отбележа дозата", 15.sp, C.ink, 700)
                    T(if (s.repeat == 0) "Звъни само веднъж" else "Звъни отново на ${s.repeat} минути, до ${Notify.MAX_AGAIN} пъти", 13.sp, C.mute, 500)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Не", 10 to "10 мин", 15 to "15 мин", 30 to "30 мин").forEach { (n, l) -> Chip(l, s.repeat == n) { a.settings { it.copy(repeat = n) } } }
                    }
                }
                Card(Modifier.fillMaxWidth()) {
                    T("Данни", 15.sp, C.ink, 700)
                    T("Хората са профилите от „Семейство“. Всичко се пази само на този телефон.", 13.sp, C.mute, 500)
                    Spacer(Modifier.height(12.dp))
                    Btn("Изчисти аптечката", Modifier.fillMaxWidth(), Kind.DANGER, height = 46.dp) { wipe = true }
                }
            }
        }
        Sheet(wipe, { wipe = false }) {
            T("Да изчистя ли аптечката?", 20.sp, C.ink, 800)
            Spacer(Modifier.height(6.dp))
            T("Лекарства, напомняния и снимки. Изследванията и профилите остават. Не може да се върне.", 15.sp, C.mute, 500)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Остави", Modifier.weight(1f), Kind.SOFT) { wipe = false }
                Btn("Изчисти", Modifier.weight(1f)) { wipe = false; a.wipe(); a.say("Аптечката е празна") }
            }
        }
    }
}
