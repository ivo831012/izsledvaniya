package bg.anastasov.izsledvaniya.apt

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Avatar(m: Member, size: androidx.compose.ui.unit.Dp = 48.dp) {
    val (fg, bg) = People[m.color % People.size]
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        T(m.name.take(1).uppercase(), (size.value * 0.4f).sp, fg, 800)
    }
}

@Composable
fun FamilyScreen() {
    val a = LocalApp.current
    val db = a.db
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 130.dp)) {
        Header {
            AptTabs()
            T("Семейството", 13.sp, C.mute, 600)
            T("Спешни карти", 22.sp, C.onHeader, 800)
            Spacer(Modifier.height(4.dp))
            T("Алергии, кръвна група и какво пие всеки – под ръка, ако се наложи.", 13.sp, C.mute, 600)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (db.members.isEmpty()) {
                Centered("Още няма никого. Добави себе си, децата или родителите.")
            }
            db.members.forEach { p ->
                Card(Modifier.fillMaxWidth(), onClick = { a.open(Screen.Card(p.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            T(p.name, 16.sp, C.ink, 800)
                            val meds = db.meds.count { it.owner == p.id }
                            T(listOf(p.relation, p.age, if (meds > 0) "$meds лек." else "").filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "без данни" }, 12.sp, C.mute, 600)
                        }
                        if (p.allergies.isNotBlank()) Badge("алергия", C.danger, C.dangerSoft)
                        if (p.blood.isNotBlank()) { Spacer(Modifier.width(6.dp)); Badge(p.blood, C.onPrimarySoft, C.primarySoft) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Btn("Добави човек", Modifier.fillMaxWidth(), Kind.SOFT, Ic.PLUS) {
                a.open(Screen.MemberEdit(Member("", "", color = db.members.size), true))
            }
        }
    }
}

fun cardText(db: Db, p: Member): String = buildString {
    appendLine("СПЕШНА КАРТА – ${p.name}${if (p.age.isNotBlank()) ", ${p.age}" else ""}")
    if (p.blood.isNotBlank()) appendLine("Кръвна група: ${p.blood}")
    appendLine("Алергии: ${p.allergies.ifBlank { "няма известни" }}")
    if (p.conditions.isNotBlank()) appendLine("Заболявания: ${p.conditions}")
    val c = Logic.constant(db, p.id)
    if (c.isNotEmpty()) appendLine("Пие постоянно: ${c.joinToString("; ")}")
    if (p.doctor.isNotBlank()) appendLine("Личен лекар: ${p.doctor}${if (p.doctorPhone.isNotBlank()) ", ${p.doctorPhone}" else ""}")
    if (p.contact.isNotBlank()) appendLine("При спешност: ${p.contact}${if (p.contactPhone.isNotBlank()) ", ${p.contactPhone}" else ""}")
}.trim()

@Composable
fun MemberCardScreen(id: String) {
    val a = LocalApp.current
    val ctx = LocalContext.current
    val p = a.member(id) ?: run { LaunchedEffect(Unit) { a.back() }; return }
    val db = a.db
    var qr by remember { mutableStateOf(false) }
    val constant = Logic.constant(db, p.id)

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 110.dp)) {
            Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Ic.BACK) { a.back() }
                Spacer(Modifier.width(12.dp))
                T("Спешна карта", 20.sp, C.ink, 800, Modifier.weight(1f))
                RoundBtn(Ic.EDIT) { a.open(Screen.MemberEdit(p, false)) }
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFFCC3640)).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            T("ПРИ СПЕШНОСТ", 12.sp, Color.White.copy(alpha = 0.9f), 700, spacing = 0.6.sp)
                            T(p.name + if (p.age.isNotBlank()) ", ${p.age}" else "", 24.sp, Color.White, 800, lineHeight = 30.sp)
                        }
                        if (p.blood.isNotBlank()) Column(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            T("Кръв", 11.sp, Color(0xFFCC3640), 700)
                            T(p.blood, 20.sp, Color(0xFFCC3640), 800, lineHeight = 24.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                        T("АЛЕРГИЯ", 12.sp, Color.White.copy(alpha = 0.9f), 700)
                        T(p.allergies.ifBlank { "няма известни" }, 17.sp, Color.White, 800)
                    }
                }
                Card(Modifier.fillMaxWidth(), pad = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    InfoRow("Заболявания", p.conditions.ifBlank { "—" })
                    InfoRow("Пие постоянно", if (constant.isEmpty()) "—" else constant.joinToString("\n"))
                    InfoRow("Личен лекар", listOf(p.doctor, p.doctorPhone).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "—" }, last = true) {
                        if (p.doctorPhone.isNotBlank()) RoundBtn(Ic.PHONE, bg = C.primarySoft, fg = C.onPrimarySoft, size = 40.dp) { dial(ctx, p.doctorPhone) }
                    }
                }
                if (p.contact.isNotBlank() || p.contactPhone.isNotBlank()) {
                    Card(Modifier.fillMaxWidth(), onClick = { if (p.contactPhone.isNotBlank()) dial(ctx, p.contactPhone) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Tile(C.onPrimarySoft, C.primarySoft, icon = Ic.PHONE)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                T("Да се обадят на", 12.sp, C.mute, 600)
                                T(p.contact.ifBlank { p.contactPhone }, 15.sp, C.ink, 700)
                            }
                            if (p.contactPhone.isNotBlank()) T("Обади се", 13.sp, C.primaryText, 700)
                        }
                    }
                }
                val meds = db.meds.filter { it.owner == p.id }
                if (meds.isNotEmpty()) {
                    Label("Лекарствата на ${p.name}", modifier = Modifier.padding(start = 4.dp, top = 8.dp))
                    meds.forEach { m -> MedRow(m) { a.open(Screen.Detail(m.id)) } }
                }
                T("Покажи QR кода на лекаря или го изпрати на близките.", 13.sp, C.mute, 500, Modifier.padding(4.dp))
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(C.bg).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Btn("Покажи QR", Modifier.weight(1f), Kind.SOFT, Ic.QR) { qr = true }
            Btn("Изпрати", Modifier.weight(1f), Kind.PRIMARY, Ic.SHARE) {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, cardText(db, p)), "Изпрати спешната карта"))
            }
        }
        Sheet(qr, { qr = false }) {
            T("Спешна карта · ${p.name}", 18.sp, C.ink, 800, Modifier.fillMaxWidth(), TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            val bmp = remember(p, db.meds) { Qr.bitmap(cardText(db, p))?.asImageBitmap() }
            if (bmp != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(14.dp)) {
                    Image(bmp, "QR код", Modifier.size(260.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            T("Сканира се с камерата на всеки телефон – показва текста на картата, без интернет.", 13.sp, C.mute, 500, Modifier.fillMaxWidth(), TextAlign.Center)
        }
    }
}

fun dial(ctx: android.content.Context, phone: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.filter { it.isDigit() || it == '+' }))) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberEditScreen(start: Member, isNew: Boolean) {
    val a = LocalApp.current
    var p by remember(start.id) { mutableStateOf(start) }
    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.statusBarsPadding().padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Ic.CLOSE) { a.back() }
                Spacer(Modifier.width(12.dp))
                T(if (isNew) "Нов човек" else p.name, 20.sp, C.ink, 800, Modifier.weight(1f))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Field(p.name, { p = p.copy(name = it) }, "Име", hint = "напр. Мама")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(p.relation, { p = p.copy(relation = it) }, "Кой е", Modifier.weight(1f), "майка, син…")
                    Field(p.age, { p = p.copy(age = it) }, "Възраст", Modifier.weight(1f), "74 г.")
                }
                Column {
                    T("Кръвна група", 13.sp, C.mute, 600)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("0+", "0−", "A+", "A−", "B+", "B−", "AB+", "AB−").forEach { b -> Chip(b, p.blood == b) { p = p.copy(blood = if (p.blood == b) "" else b) } }
                    }
                }
                Field(p.allergies, { p = p.copy(allergies = it) }, "Алергии", hint = "напр. Пеницилин, Аналгин")
                Field(p.conditions, { p = p.copy(conditions = it) }, "Заболявания", hint = "напр. високо кръвно", multi = true)
                Field(p.doctor, { p = p.copy(doctor = it) }, "Личен лекар")
                Field(p.doctorPhone, { p = p.copy(doctorPhone = it) }, "Телефон на лекаря", phone = true)
                Field(p.contact, { p = p.copy(contact = it) }, "При спешност да се обадят на", hint = "напр. Иво (син)")
                Field(p.contactPhone, { p = p.copy(contactPhone = it) }, "Неговият телефон", phone = true)
                Column {
                    T("Цвят", 13.sp, C.mute, 600)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        People.forEachIndexed { i, (fg, bg) ->
                            Box(Modifier.press { p = p.copy(color = i) }.size(40.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                                if (p.color % People.size == i) Ico(Ic.CHECK, fg, 20.dp, 2.6f)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Jelly("Запази", Modifier.fillMaxWidth(), Ic.CHECK) {
                    if (p.name.isBlank()) { a.say("Напиши име"); return@Jelly }
                    a.saveMember(p.copy(name = p.name.trim())); a.back()
                }
            }
        }
    }
}
