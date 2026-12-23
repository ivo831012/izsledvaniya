package bg.anastasov.izsledvaniya.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Critical
import bg.anastasov.izsledvaniya.data.Reading

/** Опасна стойност: какво значи и бутони за обаждане. При старо изследване – спокойно напомняне да се повтори. */
@Composable
fun CriticalCard(rs: List<Reading>, date: String, pid: String) {
    val hits = remember(rs) { rs.mapNotNull { Critical.of(it) } }
    if (hits.isEmpty()) return
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    if (!Critical.fresh(date)) {
        // Вече има по-ново измерване – старото остава само в историята.
        val latest = bg.anastasov.izsledvaniya.data.Store.latest(pid)
        if (hits.all { h -> (latest[h.markerId]?.second?.date ?: "") > date }) return
        Column(Modifier.fillMaxWidth().clip(shape).background(C.redSoft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T("Опасна стойност на ${dateBg(date)}", 16.sp, 900, C.redText)
            T(hits.joinToString(", ") { "${it.name} ${it.shown}" } + ". Ако не е изследвано отново оттогава, направи го скоро и го покажи на лекар.", 14.sp, 500, C.ink, line = 20.sp)
        }
        return
    }
    val phone = remember(pid) {
        runCatching { bg.anastasov.izsledvaniya.apt.AptStore.load(ctx).members.firstOrNull { it.id == pid }?.doctorPhone }.getOrNull().orEmpty().trim()
    }
    fun call(n: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + n.replace(" ", "")))) }.onFailure { Ui.toast = "Няма приложение за обаждане" } }
    Column(Modifier.fillMaxWidth().appear(0).clip(shape).background(C.red).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.ALERT, Color.White, 26.dp, 2.4f)
            T("Обади се на лекар днес", 20.sp, 900, Color.White, Modifier.padding(start = 10.dp))
        }
        hits.forEach { h ->
            Column {
                T("${h.name}: ${h.shown}", 17.sp, 900, Color.White)
                T(h.why, 14.sp, 700, Color.White, line = 20.sp)
            }
        }
        T("При болка в гърдите, задух, объркване, припадък или силна слабост – веднага 112.", 14.sp, 700, Color.White, line = 20.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (phone.isNotEmpty()) CallPill("Личният лекар", Modifier.weight(1f)) { call(phone) }
            CallPill("112", Modifier.weight(1f)) { call("112") }
        }
    }
}

@Composable
private fun CallPill(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(48.dp).clip(CircleShape).background(Color.White).tap(onClick = onClick), contentAlignment = Alignment.Center) {
        T(text, 16.sp, 900, Color(0xFFC81E24), maxLines = 1)
    }
}
