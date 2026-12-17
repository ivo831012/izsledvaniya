package bg.anastasov.izsledvaniya.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.GLab
import bg.anastasov.izsledvaniya.data.Labs
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.status
import kotlinx.coroutines.launch

/** Every result the lab has for this slip's person, to bring the older ones in. */
@Composable
fun LabHistoryScreen(slipId: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val slip = Store.slips.firstOrNull { it.id == slipId } ?: run { LaunchedEffect(Unit) { Ui.back() }; return }
    var session by remember { mutableStateOf<GLab.Session?>(null) }
    val refs = remember { mutableStateListOf<GLab.Referral>() }
    val chosen = remember { mutableStateListOf<Long>() }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }

    LaunchedEffect(slipId) {
        runCatching {
            val s = GLab.login(Labs.portal(slip.lab), slip.user, slip.pass)
            session = s
            refs.addAll(GLab.list(s))
            refs.filter { "${slip.lab}:${it.id}" !in Store.glabDone }.forEach { chosen += it.id }
        }.onFailure {
            error = it.message ?: "Не стана"
            if (it is GLab.Fail && it.badLogin) Store.markSlip(slip.id, true)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop("Всички от ${slip.lab}", Store.profiles.firstOrNull { it.id == slip.profileId }?.name ?: "", Ico.LIST)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    error != null -> T(error!! + ".", 15.sp, 700, C.redText, line = 21.sp)
                    session == null -> T("Влизам…", 15.sp, 500, C.muted)
                    refs.isEmpty() -> T("Лабораторията няма резултати за това картонче.", 15.sp, 500, C.muted)
                    else -> T(
                        (if (refs.size == 1) "С това картонче лабораторията показва 1 изследване — Рамус дава ново картонче за всяко посещение. "
                        else "Лабораторията има ${refs.size} изследвания. ") + "Избери кои да внеса — вече внесените са отбелязани.", 14.sp, 500, C.muted, line = 20.sp)
                }
                refs.forEachIndexed { i, r ->
                    val done = "${slip.lab}:${r.id}" in Store.glabDone
                    val on = r.id in chosen
                    Row(
                        Modifier.fillMaxWidth().appear(i).clip(RoundedCornerShape(16.dp)).background(if (on) C.blueSoft else C.card)
                            .tap { if (on) chosen.remove(r.id) else chosen += r.id }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(if (on) C.blueText else C.line), contentAlignment = Alignment.Center) { if (on) T("✓", 13.sp, 900, Color.White) }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            T(dateBg(r.date), 16.sp, 900, C.ink)
                            T(r.packet.ifBlank { "Изследване" }, 12.sp, 500, C.muted, maxLines = 1)
                        }
                        if (done) T("внесено", 12.sp, 700, C.blueText)
                    }
                }
                if (progress.isNotEmpty()) T(progress, 14.sp, 700, C.ink)
                Spacer(Modifier.height(16.dp))
            }
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) {
            BigButton(if (working) "Внасям…" else "Внеси ${chosen.size}", Ico.DOWN, enabled = !working && chosen.isNotEmpty() && session != null, onClick = {
                val s = session ?: return@BigButton
                working = true
                scope.launch {
                    var ok = 0; var n = 0
                    for (r in refs.filter { it.id in chosen }) {
                        n++; progress = "Взимам $n от ${chosen.size} · ${dateBg(r.date)}…"
                        val p = runCatching { GLab.pdfs(s, r) }.getOrDefault(emptyList())
                        if (p.isEmpty()) continue
                        val t = GLab.save(slip.profileId, slip.lab, r, GLab.text(ctx, p), null)
                        if (t != null) ok++
                    }
                    working = false; progress = ""; chosen.clear()
                    Ui.toast = if (ok == 0) "Не успях да внеса нищо" else "Внесох $ok изследвания"
                    if (ok > 0) { Ui.home(); Ui.tab(Screen.Results) }
                }
            })
        }
    }
}

/** One line on the timeline. */
private class Event(val date: String, val icon: String, val title: String, val sub: String, val bad: Boolean, val open: () -> Unit)

/** Everything in one line of time: tests, visits, medicines, donations — for a doctor who sees you for the first time. */
@Composable
fun TimelineScreen() {
    val pid = Store.current.value
    val ev = ArrayList<Event>()
    Store.testsOf(pid).forEach { t ->
        val bad = t.readings.filter { it.status() == Status.LOW || it.status() == Status.HIGH }
        ev += Event(t.date, Ico.DROP, "Изследване · ${t.lab}", if (bad.isEmpty()) "${t.readings.size} показателя, всички в норма"
            else "извън нормата: " + bad.take(4).joinToString(", ") { bg.anastasov.izsledvaniya.data.Markers.nameOf(it.markerId) } + if (bad.size > 4) " и още ${bad.size - 4}" else "",
            bad.isNotEmpty()) { Ui.go(Screen.Test(t.id)) }
    }
    Store.visitsOf(pid).forEach { v ->
        ev += Event(v.date, Ico.STETH, listOf(v.kind.takeIf { it != "Преглед" }, v.specialty.ifBlank { null }).filterNotNull().joinToString(" · ").ifEmpty { "Преглед" },
            listOf(v.doctor, v.notes.lineSequence().firstOrNull() ?: "").filter { it.isNotBlank() }.joinToString(" — "), false) { Ui.go(Screen.Visit(v.id)) }
    }
    Store.medsOf(pid).forEach { m ->
        ev += Event(m.start, Ico.PILL, "Започна: ${m.name}", m.dose, false) { openTaking() }
        m.end?.let { e -> ev += Event(e, Ico.PILL, "Спря: ${m.name}", "", false) { openTaking() } }
    }
    Store.donationsOf(pid).forEach { d -> ev += Event(d.date, Ico.DROP, "Кръводаряване", d.place, false) { Ui.go(Screen.Donations) } }
    val sorted = ev.sortedByDescending { it.date }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Хронология", "${sorted.size} събития", Ico.LIST)
        Column(Modifier.padding(horizontal = 20.dp)) {
            if (sorted.isEmpty()) EmptyNote(Ico.LIST, "Тук ще се подредят изследванията, прегледите и лекарствата ти.", "Добави изследване") { Ui.sheet = true }
            var year = ""
            sorted.forEachIndexed { i, e ->
                if (e.date.take(4) != year) { year = e.date.take(4); T(year, 20.sp, 900, C.ink, Modifier.padding(top = if (i == 0) 0.dp else 14.dp, bottom = 6.dp)) }
                Row(Modifier.fillMaxWidth().appear(i).tap(scaleTo = 0.98f, onClick = e.open)) {
                    // The line and the dot.
                    Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(if (e.bad) C.redSoft else C.blueSoft), contentAlignment = Alignment.Center) {
                            Icon(e.icon, if (e.bad) C.redText else C.blueText, 16.dp)
                        }
                        Box(Modifier.width(2.dp).height(34.dp).background(C.line))
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp, top = 4.dp)) {
                        T("${dateBg(e.date)} · ${e.title}", 15.sp, 700, C.ink, maxLines = 1)
                        if (e.sub.isNotBlank()) T(e.sub, 13.sp, 500, if (e.bad) C.redText else C.muted, maxLines = 2, line = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
