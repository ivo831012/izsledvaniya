package bg.anastasov.izsledvaniya.apt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** „Приемам“: само това, което взимаш сега (и по-долу – какво си приемал). */
@Composable
fun TakingScreen() {
    val a = LocalApp.current
    val db = a.db
    val today = a.today.toString()
    val now = db.meds.filter { it.taking(today) }.sortedBy { it.plan?.times?.minOrNull() ?: 9999 }
    val before = (db.meds + db.used).filter { it.plan != null && !it.taking(today) }
        .sortedByDescending { it.plan?.to?.ifEmpty { null } ?: "" }
    var showBefore by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 170.dp)) {
        item {
            Header {
                AptTabs()
                T("Приемам сега", 13.sp, C.mute, 600)
                T(if (now.isEmpty()) "Нищо" else medsWord(now.size), 22.sp, C.onHeader, 800)
                Spacer(Modifier.height(6.dp))
                T("Тези влизат в изследванията – с дозата и периода.", 13.sp, C.mute, 600)
            }
        }
        if (now.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T("Отвори лекарство от „Аптечка“ и натисни „Приемам го“ – или добави напомняне.", 15.sp, C.mute, 500, align = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Btn("Към аптечката", kind = Kind.SOFT) { a.tab = Tab.CABINET }
            }
        }
        items(now, key = { it.id }) { m ->
            MedRow(m, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).animateItem()) { a.open(Screen.Detail(m.id)) }
        }
        if (before.isNotEmpty()) {
            item(key = "before-h") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                        .clickable { showBefore = !showBefore },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Label("Приемал съм · ${before.size}", C.mute, Modifier.weight(1f))
                    T(if (showBefore) "Скрий" else "Покажи", 13.sp, C.primaryText, 700)
                }
            }
            if (showBefore) items(before, key = { "b" + it.id }) { m ->
                val p = m.plan!!
                Card(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().animateItem(), radius = 18.dp,
                    pad = PaddingValues(horizontal = 14.dp, vertical = 12.dp), onClick = { a.open(Screen.Detail(m.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val (kf, kb) = kindColors(m.kind)
                        Tile(kf, kb, tag = m.form.tag)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            T(m.name, 15.sp, C.ink, 700, maxLines = 1)
                            T("от ${dmy(p.from)} до ${dmy(p.to)}", 12.sp, C.mute, 600)
                        }
                    }
                }
            }
        }
    }
}
