package bg.anastasov.izsledvaniya.apt

import androidx.compose.foundation.clickable

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun stateColors(e: Exp): Pair<Color, Color> = when (e) {
    Exp.EXPIRED -> C.danger to C.dangerSoft
    Exp.SOON -> C.warn to C.warnSoft
    Exp.OK -> C.onPrimarySoft to C.primarySoft
    Exp.UNKNOWN -> C.mute to C.soft
}

@Composable
fun CabinetScreen() {
    val a = LocalApp.current
    val db = a.db
    var filter by remember { mutableStateOf("Всички") }
    var showUsed by remember { mutableStateOf(false) }
    val owners = db.members.map { it.name }
    val cats = Categories.filter { c -> db.meds.any { it.cat == c } }
    val kinds = listOf(MedKind.SUPP to "Добавки", MedKind.HOMEO to "Хомеопатия").filter { (k, _) -> db.meds.any { it.kind == k } }
    val takingN = db.meds.count { it.taking() }
    val shown = db.meds.filter { !it.taking() }.filter { m ->
        when (filter) {
            "Всички" -> true
            "Лекарства" -> m.kind == MedKind.MED
            "Добавки" -> m.kind == MedKind.SUPP
            "Хомеопатия" -> m.kind == MedKind.HOMEO
            in owners -> Logic.ownerName(db, m.owner) == filter
            else -> m.cat == filter
        }
    }
    val groups = Exp.entries.map { e -> e to shown.filter { it.state(a.today) == e }.sortedBy { it.expEnd() } }.filter { it.second.isNotEmpty() }
    val expired = db.meds.count { it.state(a.today) == Exp.EXPIRED }
    val soon = db.meds.count { it.state(a.today) == Exp.SOON }

    if (db.meds.isEmpty() && db.used.isEmpty()) { EmptyCabinet(); return }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 170.dp)) {
        item {
            Header {
                AptTabs()
                T("Домашна аптечка", 13.sp, C.mute, 600)
                T(medsWord(db.meds.size), 22.sp, C.onHeader, 800)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("$expired", "изтекли", if (expired > 0) C.danger else C.mute, Modifier.weight(1f))
                    Stat("$soon", "до 2 месеца", if (soon > 0) C.warn else C.mute, Modifier.weight(1f))
                    Stat("${db.meds.size - expired - soon}", "наред", C.success, Modifier.weight(1f))
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (listOf("Всички") + (if (kinds.isNotEmpty()) listOf("Лекарства") + kinds.map { it.second } else emptyList()) + owners + cats).forEach { f -> Chip(f, filter == f) { filter = f } }
            }
        }
        if (groups.isEmpty()) item {
            T("Нищо в тази група.", 15.sp, C.mute, 600, Modifier.fillMaxWidth().padding(32.dp), TextAlign.Center)
        }
        if (takingN > 0) item(key = "taking") {
            Card(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(), radius = 18.dp, color = C.primarySoft,
                pad = PaddingValues(horizontal = 14.dp, vertical = 12.dp), onClick = { a.tab = Tab.TAKING }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("${takingN} ${if (takingN == 1) "лекарство приемаш" else "приемаш"} – в „Приемам“", 14.sp, C.onPrimarySoft, 700, Modifier.weight(1f))
                    Ico(Ic.CHEV, C.onPrimarySoft, 16.dp)
                }
            }
        }
        groups.forEach { (e, list) ->
            item(key = "h-$e") {
                Label(e.title, stateColors(e).first, Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp))
            }
            items(list, key = { it.id }) { m ->
                MedRow(m, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).animateItem()) { a.open(Screen.Detail(m.id)) }
            }
        }
        // Използвани: свършили и изхвърлени – с история, могат да се върнат или купят пак.
        if (db.used.isNotEmpty()) {
            item(key = "used-h") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 6.dp).clickable { showUsed = !showUsed },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Label("Използвани · ${db.used.size}", C.mute, Modifier.weight(1f))
                    T(if (showUsed) "Скрий" else "Покажи", 13.sp, C.primaryText, 700)
                }
            }
            if (showUsed) items(db.used, key = { "u" + it.id }) { m ->
                val d = java.time.Instant.ofEpochMilli(m.gone).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                Card(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().animateItem(), radius = 18.dp,
                    pad = PaddingValues(horizontal = 14.dp, vertical = 12.dp), onClick = { a.open(Screen.Detail(m.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tile(C.mute, C.soft, tag = m.form.tag)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            T(m.name, 15.sp, C.mute, 700, maxLines = 1)
                            T("${m.goneWhy.ifEmpty { "Използвано" }} · %d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year), 12.sp, C.mute, 600)
                        }
                    }
                }
            }
        }
    }
}

fun medsWord(n: Int) = if (n == 1) "1 лекарство" else "$n лекарства"

@Composable
private fun Stat(n: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(C.surface).padding(horizontal = 12.dp, vertical = 10.dp)) {
        T(n, 22.sp, color, 800, lineHeight = 26.sp)
        T(label, 12.sp, C.mute, 600, maxLines = 1)
    }
}

@Composable
fun MedRow(m: Med, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val a = LocalApp.current
    val e = m.state(a.today)
    val (fg, bg) = stateColors(e)
    val sub = buildList {
        add(if (e == Exp.EXPIRED) "изтече ${m.expText}" else if (m.hasExp) "до ${m.expText}" else "без срок")
        Logic.qtyText(m).takeIf { it.isNotEmpty() }?.let { add(it) }
        if (m.owner.isNotEmpty()) add(Logic.ownerName(a.db, m.owner))
    }.joinToString(" · ")
    val (kf, kb) = kindColors(m.kind)
    // Следващата неотбелязана доза днес (минала или до 2 часа напред) – за бързото „Изпих го“.
    val now = Slots.of(java.time.LocalDateTime.now())
    val next = if (m.plan == null) null else Slots.day(a.db.copy(meds = listOf(m)), a.today)
        .filter { Slots.taken(a.db, m.id, it.slot) == null && it.slot <= now + 120 }.lastOrNull()
    Card(modifier.fillMaxWidth(), radius = 18.dp, pad = PaddingValues(horizontal = 14.dp, vertical = 12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tile(kf, kb, tag = m.form.tag)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(m.name, 15.sp, C.ink, 700, maxLines = 1)
                T(sub, 12.sp, if (e == Exp.EXPIRED) C.danger else C.mute, 600, maxLines = 1)
                if (m.plan != null) T(planLine(m), 12.sp, C.primaryText, 700, maxLines = 2)
            }
            val left = Logic.leftText(m, a.today)
            if (left.isNotEmpty() && e != Exp.OK) { Spacer(Modifier.width(8.dp)); T(left, 12.sp, fg, 700) }
            if (next != null) {
                Spacer(Modifier.width(8.dp))
                val t = Slots.time(next.slot)
                Column(
                    Modifier.press { a.take(m.id, next.slot); a.say("${m.name} – изпито (%d:%02d)".format(t.hour, t.minute)) }
                        .clip(RoundedCornerShape(14.dp)).background(C.primary).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    T("Изпих", 12.sp, C.onPrimary, 800)
                    T("%d:%02d".format(t.hour, t.minute), 11.sp, C.onPrimary, 600)
                }
            } else if (m.plan != null) { Spacer(Modifier.width(8.dp)); Ico(Ic.BELL, C.primaryText, 18.dp) }
        }
    }
}

@Composable
private fun EmptyCabinet() {
    val a = LocalApp.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 130.dp)) {
        Header { AptTabs() }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(top = 28.dp).animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EmptyBox(120.dp)
            Spacer(Modifier.height(22.dp))
            T("Аптечката е празна", 22.sp, C.ink, 800, align = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            T("Снимай кутията или сканирай баркода. Ще пазя срока и ще кажа месец преди да изтече.", 15.sp, C.mute, 500, align = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Jelly("Добави първото лекарство", Modifier.fillMaxWidth(), Ic.PLUS) { a.addSheet = true }
        }
    }
}
