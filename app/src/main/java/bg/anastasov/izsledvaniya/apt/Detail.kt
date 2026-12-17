@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package bg.anastasov.izsledvaniya.apt

import androidx.compose.foundation.layout.ExperimentalLayoutApi

import androidx.compose.foundation.layout.FlowRow

import androidx.compose.animation.animateContentSize

import bg.anastasov.izsledvaniya.data.Interactions
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.MedWatch
import bg.anastasov.izsledvaniya.data.RunOut
import bg.anastasov.izsledvaniya.data.Store as MainStore

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.time.LocalDate

@Composable
fun Photo(path: String, modifier: Modifier) {
    val img = remember(path) {
        if (path.isEmpty() || !File(path).exists()) null
        else runCatching { BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() }.getOrNull()
    }
    if (img != null) Image(img, null, modifier, contentScale = ContentScale.Crop)
}

@Composable
fun DetailScreen(id: Long) {
    val a = LocalApp.current
    val m = a.med(id) ?: run { LaunchedEffect(Unit) { a.back() }; return }
    val db = a.db
    val e = m.state(a.today)
    val (fg, bg) = stateColors(e)
    var confirm by remember { mutableStateOf(false) }
    val allergic = Logic.allergic(db, m.name)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val main = MainStore
    // За кого гледаме: собственика, а за общите – текущия профил.
    val pid = m.owner.ifEmpty { main.current.value }
    // Какво се взима: лекарствата с напомняне в аптечката (за човека или общи) и „Лекарства“ от Инструменти.
    val taking = remember(db, pid) {
        (db.meds.filter { it.id != m.id && it.plan != null && (it.owner.isEmpty() || it.owner == pid) }.map { it.name } +
            main.medsOf(pid).filter { it.end == null }.map { it.name }).distinctBy { it.lowercase() }
    }
    val clashes = remember(m.name, taking) { Interactions.with(m.name, taking) }
    val watch = remember(m.name) { MedWatch.of(m.name) }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Box(Modifier.fillMaxWidth().height(if (m.photo.isNotEmpty()) 260.dp else 200.dp).clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).background(bg)) {
                if (m.photo.isNotEmpty()) Photo(m.photo, Modifier.matchParentSize())
                else Box(Modifier.align(Alignment.Center).padding(top = 30.dp)) { Tile(fg, C.surface, 92.dp, tag = m.form.tag) }
                Row(Modifier.statusBarsPadding().padding(16.dp).fillMaxWidth()) {
                    RoundBtn(Ic.BACK) { a.back() }
                    Spacer(Modifier.weight(1f))
                    RoundBtn(Ic.EDIT) { a.open(Screen.Edit(m, false)) }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                if (m.gone > 0) {
                    val d = java.time.Instant.ofEpochMilli(m.gone).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    Badge("${m.goneWhy.ifEmpty { "Използвано" }} · %d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year), C.mute, C.soft)
                } else Badge(if (e == Exp.OK) "Наред · още ${Logic.leftText(m, a.today)}" else if (e == Exp.SOON) "Изтича след ${Logic.leftText(m, a.today)}" else e.title, fg, bg)
                Spacer(Modifier.height(10.dp))
                T(m.name, 26.sp, C.ink, 800, lineHeight = 32.sp)
                T(listOf(m.kind.title, m.strength, m.form.title, Logic.qtyText(m)).filter { it.isNotEmpty() }.joinToString(" · "), 15.sp, C.mute, 600)
                if (m.plan != null) {
                    Spacer(Modifier.height(8.dp))
                    val (kf, kb) = kindColors(m.kind)
                    Row(Modifier.clip(RoundedCornerShape(14.dp)).background(kb).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ico(Ic.BELL, kf, 16.dp)
                        Spacer(Modifier.width(8.dp))
                        T(planLine(m), 13.sp, kf, 700)
                    }
                }

                if (allergic.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Warn("Внимание: ${allergic.joinToString(", ") { it.name }} ${if (allergic.size == 1) "е алергичен" else "са алергични"} към това лекарство.")
                }
                if (e == Exp.EXPIRED) {
                    Spacer(Modifier.height(14.dp))
                    Warn("Срокът е изтекъл. Не го пий – занеси го в аптека за унищожаване.")
                }
                clashes.forEach { h ->
                    Spacer(Modifier.height(10.dp))
                    val other = if (h.a.equals(m.name, true)) h.b else h.a
                    val text = "С $other: ${h.text}"
                    if (h.level == Interactions.Level.HIGH) Warn(text) else Hint(text)
                }

                Spacer(Modifier.height(16.dp))
                InfoCard(m)

                Spacer(Modifier.height(18.dp))
                if (m.qty >= 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T("Остават", 15.sp, C.ink, 700, Modifier.weight(1f))
                        Stepper(Logic.qtyText(m).ifEmpty { "0" }, { a.saveMed(m.copy(qty = maxOf(0, m.qty - 1))) }, { a.saveMed(m.copy(qty = m.qty + 1)) }, wide = 96.dp)
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Card(Modifier.fillMaxWidth(), pad = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    InfoRow("Годно до", if (m.hasExp) m.expText else "не е въведено", valueColor = if (e == Exp.EXPIRED) C.danger else C.ink)
                    InfoRow("Чие е", Logic.ownerName(db, m.owner))
                    InfoRow("За какво", m.cat.ifEmpty { "—" })
                    val openedText = if (m.opened > 0) {
                        val d = LocalDate.ofEpochDay(m.opened)
                        "%d.%02d.%d · преди %d дни".format(d.dayOfMonth, d.monthValue, d.year, a.today.toEpochDay() - m.opened)
                    } else "още не"
                    InfoRow("Отворено", openedText, last = m.note.isEmpty()) {
                        if (m.opened == 0L) Btn("Отворих го", height = 38.dp, kind = Kind.SOFT) { a.saveMed(m.copy(opened = a.today.toEpochDay())) }
                    }
                    if (m.note.isNotEmpty()) InfoRow("Бележка", m.note, last = true)
                }

                // Прием: дали го взимаш и в какъв период – отделно от напомнянето.
                Spacer(Modifier.height(16.dp))
                IntakeCard(m)
                Spacer(Modifier.height(12.dp))
                Card(Modifier.fillMaxWidth(), onClick = { a.open(Screen.PlanEdit(m.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tile(C.onPrimarySoft, C.primarySoft, icon = Ic.BELL)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            val p = m.plan
                            if (p == null || p.times.isEmpty()) {
                                T("Напомняне за прием", 15.sp, C.ink, 700)
                                T("Ще звъня в часа, в който трябва да се пие", 12.sp, C.mute, 600)
                            } else {
                                T(p.times.sorted().joinToString("  ·  ") { Slots.hm(it) }, 15.sp, C.ink, 700)
                                T("${p.amount} ${m.form.unit} · ${daysText(p.days)}", 12.sp, C.mute, 600)
                                RunOut.days(m)?.let { d ->
                                    T(if (d <= 0) "Свърши – време е за нова опаковка" else "Стига за около $d ${if (d == 1) "ден" else "дни"}", 12.sp, if (d <= 5) C.danger else C.mute, 700)
                                }
                                fun dmy(iso: String) = iso.split("-").reversed().joinToString(".")
                                if (p.from.isNotEmpty() || p.to.isNotEmpty())
                                    T((if (p.from.isNotEmpty()) "от ${dmy(p.from)}" else "") + (if (p.to.isNotEmpty()) " до ${dmy(p.to)}" else " · постоянно"), 12.sp, C.primaryText, 700)
                            }
                        }
                        Ico(Ic.CHEV, C.mute, 18.dp)
                    }
                }

                watch?.let { w ->
                    Spacer(Modifier.height(16.dp))
                    Card(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Tile(C.onPrimarySoft, C.primarySoft, icon = Ic.HEART)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                T("Какво да следиш", 15.sp, C.ink, 700)
                                T("На всеки ${w.months} ${if (w.months == 1) "месец" else "месеца"} · ${w.why}", 12.sp, C.mute, 600)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val due = MedWatch.due(pid, m.name).associateBy { it.marker }
                        w.markers.forEach { id ->
                            val last = main.history(pid, id).lastOrNull()?.second?.date
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                T(Markers.nameOf(id), 14.sp, C.ink, 700, Modifier.weight(1f))
                                val late = due.containsKey(id)
                                Badge(
                                    if (last == null) "Няма изследване" else (if (late) "Време е · " else "") + last.split("-").reversed().joinToString("."),
                                    if (late) C.warn else C.success, if (late) C.warnSoft else C.successSoft
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Btn("Листовка", Modifier.fillMaxWidth(), Kind.SOFT, Ic.SEARCH) {
                    val q = java.net.URLEncoder.encode("${m.name} листовка bda.bg", "UTF-8")
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$q"))) }
                        .onFailure { a.say("Няма браузър") }
                }

                Spacer(Modifier.height(12.dp))
                // Нова опаковка от същото – със свой срок и брой.
                Btn("Нова опаковка", Modifier.fillMaxWidth(), Kind.PRIMARY, Ic.PLUS) {
                    val n = a.newPack(m)
                    a.open(Screen.Edit(n, true))
                }
                Spacer(Modifier.height(10.dp))
                if (m.gone == 0L) {
                    Btn("Свърши / изхвърлих го", Modifier.fillMaxWidth(), Kind.SOFT, Ic.CHECK) { confirm = true }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn("Върни в аптечката", Modifier.weight(1f), Kind.SOFT) { a.restore(m.id); a.say("${m.name} е пак в аптечката") }
                        Btn("Изтрий", Modifier.weight(1f), Kind.DANGER, Ic.TRASH) { a.back(); a.deleteMed(m.id) }
                    }
                }
            }
        }
        Sheet(confirm, { confirm = false }) {
            T(m.name, 20.sp, C.ink, 800)
            Spacer(Modifier.height(6.dp))
            T("Отива в „Използвани“ – не се трие. Напомнянията спират от днес, а историята на приема остава за изследванията.", 15.sp, C.mute, 500)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Свърши", Modifier.weight(1f), Kind.PRIMARY) { confirm = false; a.archive(m.id, "Свърши"); a.back(); a.say("${m.name} е в „Използвани“") }
                Btn("Изхвърлих го", Modifier.weight(1f), Kind.SOFT) { confirm = false; a.archive(m.id, "Изхвърлено"); a.back(); a.say("${m.name} е в „Използвани“") }
            }
            Spacer(Modifier.height(10.dp))
            Btn("Остави го", Modifier.fillMaxWidth(), Kind.GHOST, height = 40.dp) { confirm = false }
        }
    }
}

/** „Приемам го“ – от кога до кога (без напомняне също се брои в изследванията). */
@Composable
private fun IntakeCard(m: Med) {
    val a = LocalApp.current
    var open by remember(m.id) { mutableStateOf(false) }
    val p = m.plan
    val today = java.time.LocalDate.now().toString()
    Card(Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (kf, kb) = kindColors(m.kind)
            Tile(kf, kb, icon = Ic.CAL)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(if (p == null) "Не го приемам" else if (p.to.isNotEmpty() && p.to < today) "Приемах го" else "Приемам го", 15.sp, C.ink, 700)
                T(if (p == null) "Само го пазя в аптечката" else "от ${dmy(p.from.ifEmpty { today })}" + (if (p.to.isNotEmpty()) " до ${dmy(p.to)}" else " · постоянно"), 12.sp, C.mute, 600)
            }
            if (p == null) Btn("Приемам го", kind = Kind.PRIMARY, height = 40.dp) {
                a.saveMed(m.copy(plan = Plan(emptyList(), 127, 1, today, ""))); open = true
            } else Btn(if (open) "Готово" else "Смени", kind = Kind.SOFT, height = 40.dp) { open = !open }
        }
        if (p != null && open) {
            Spacer(Modifier.height(12.dp))
            RangeCalendar(p.from.ifEmpty { today }, p.to) { f, t -> a.saveMed(m.copy(plan = p.copy(from = f, to = t))) }
            Spacer(Modifier.height(10.dp))
            Btn("Вече не го приемам", Modifier.fillMaxWidth(), Kind.GHOST, height = 40.dp) {
                a.saveMed(m.copy(plan = p.copy(to = today)))
                open = false
            }
        }
    }
}

/** Справка: действие, начин на прием, съвети, внимание, състав – от справочника и интернет. */
@Composable
private fun InfoCard(m: Med) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val key = MedInfo.key(m)
    var info by remember(key) { mutableStateOf(MedInfo.cached(ctx, key) ?: MedInfo.local(ctx, m)) }
    val product = remember(m.gtin) { if (m.gtin.isEmpty()) null else MedInfo.cached(ctx, "gtin:" + m.gtin) }
    var loading by remember(key) { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (MedInfo.cached(ctx, key) == null) {
            loading = true
            val full = MedInfo.full(ctx, m)
            if (full.what.isNotEmpty() || full.wiki.isNotEmpty()) { MedInfo.keep(ctx, key, full); info = full }
            loading = false
        }
    }
    val i = info
    val hasAny = i != null && (i.what.isNotEmpty() || i.wiki.isNotEmpty()) || product?.ingredients?.isNotEmpty() == true
    Card(Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tile(C.onPrimarySoft, C.primarySoft, icon = Ic.INFO)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Справка", 15.sp, C.ink, 700)
                T(when {
                    loading && !hasAny -> "Търся в интернет…"
                    !hasAny -> "Няма данни – провери името или натисни „Листовка“"
                    else -> i?.title?.takeIf { it.isNotEmpty() && !it.equals(m.name, true) } ?: m.kind.title
                }, 12.sp, C.mute, 600)
            }
        }
        if (!hasAny) return@Card
        // Най-важното винаги: как се приема.
        if (i != null && (i.how.isNotEmpty() || i.whenTo.isNotEmpty() || i.food.isNotEmpty())) {
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (i.whenTo.isNotEmpty()) Badge("🕐 " + i.whenTo, C.onPrimarySoft, C.primarySoft)
                if (i.food.isNotEmpty()) Badge("🍽 " + i.food, C.onPrimarySoft, C.primarySoft)
            }
            if (i.how.isNotEmpty()) { Spacer(Modifier.height(8.dp)); T(i.how, 14.sp, C.ink, 500, lineHeight = 20.sp) }
        }
        if (i != null && i.what.isNotEmpty()) Section("Действие", i.what)
        if (open) {
            if (i != null && i.wiki.isNotEmpty()) Section("От Уикипедия", i.wiki)
            if (i != null && i.dose.isNotEmpty()) Section("Обичайна доза", i.dose + ". Следвай листовката и лекаря.")
            if (i != null && i.tips.isNotEmpty()) Section("Съвети", i.tips.joinToString("\n") { "• $it" })
            product?.ingredients?.takeIf { it.isNotEmpty() }?.let { Section("Състав", it) }
            val src = (i?.sources ?: emptyList()) + (product?.sources ?: emptyList())
            if (src.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                T("Източник: " + src.joinToString(", ") { it.first }, 11.sp, C.mute, 600)
            }
        }
        if (i != null && i.warn.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            i.warn.forEach { w -> Hint(w); Spacer(Modifier.height(6.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        Btn(if (open) "По-малко" else "Още: съвети, доза, състав", Modifier.fillMaxWidth(), Kind.GHOST, height = 40.dp) { open = !open }
    }
}

@Composable
private fun Section(title: String, text: String) {
    Spacer(Modifier.height(12.dp))
    T(title, 12.sp, C.mute, 700)
    Spacer(Modifier.height(2.dp))
    T(text, 14.sp, C.ink, 500, lineHeight = 20.sp)
}

@Composable
fun Warn(text: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.dangerSoft).padding(14.dp), verticalAlignment = Alignment.Top) {
        Ico(Ic.ALERT, C.danger, 20.dp)
        Spacer(Modifier.width(10.dp))
        T(text, 14.sp, C.danger, 700)
    }
}

@Composable
fun Hint(text: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.warnSoft).padding(14.dp), verticalAlignment = Alignment.Top) {
        Ico(Ic.INFO, C.warn, 20.dp)
        Spacer(Modifier.width(10.dp))
        T(text, 14.sp, C.warn, 700)
    }
}

val DayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")

fun daysText(days: Int) = when (days) {
    127 -> "всеки ден"
    31 -> "делнични дни"
    96 -> "събота и неделя"
    else -> DayNames.filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(", ")
}
