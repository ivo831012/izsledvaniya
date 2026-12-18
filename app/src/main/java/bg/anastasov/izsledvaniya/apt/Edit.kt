package bg.anastasov.izsledvaniya.apt

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.YearMonth
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun EditScreen(start: Med, isNew: Boolean, guesses: List<String> = emptyList()) {
    val a = LocalApp.current
    var m by remember(start.id) { mutableStateOf(start) }
    val now = YearMonth.now()
    val db = a.db
    val allergic = Logic.allergic(db, m.name)
    val dup = if (isNew) Logic.duplicate(db, m.name, m.id) else null

    Column(Modifier.fillMaxSize().background(C.bg)) {
        Row(Modifier.statusBarsPadding().padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(Ic.CLOSE) { a.back() }
            Spacer(Modifier.width(12.dp))
            T(if (isNew) "Ново в аптечката" else "Промени", 20.sp, C.ink, 800, Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp)) {
            if (isNew && start.name.isNotEmpty() || isNew && start.hasExp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico(Ic.CHECK, C.success, 18.dp, 2.6f)
                    Spacer(Modifier.width(6.dp))
                    T("Разпознато – провери и поправи, ако трябва", 13.sp, C.success, 700)
                }
                Spacer(Modifier.height(12.dp))
            }
            // Снимка: добави или смени (камера или галерия).
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val scope = rememberCoroutineScope()
            val shot = remember { java.io.File(java.io.File(ctx.cacheDir, "photo").apply { mkdirs() }, "edit.jpg") }
            val shotUri = remember { androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", shot) }
            fun usePhoto(uri: android.net.Uri) {
                scope.launch {
                    val path = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Scan.savePhoto(ctx, uri, System.currentTimeMillis()) }
                    if (path.isNotEmpty()) { m = m.copy(photo = path); a.say("Снимката е добавена") } else a.say("Не успях да запазя снимката")
                }
            }
            val camera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok -> if (ok) usePhoto(shotUri) }
            val gallery = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u -> u?.let { usePhoto(it) } }
            if (m.photo.isNotEmpty()) {
                Photo(m.photo, Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(22.dp)))
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(if (m.photo.isEmpty()) "Снимай" else "Смени снимката", Modifier.weight(1f), Kind.SOFT, Ic.CAMERA, height = 42.dp) {
                    runCatching { camera.launch(shotUri) }.onFailure { a.say("Няма камера") }
                }
                Btn("От галерията", Modifier.weight(1f), Kind.SOFT, height = 42.dp) { runCatching { gallery.launch("image/*") } }
            }
            Spacer(Modifier.height(14.dp))
            // Лекарство, добавка или хомеопатия.
            Segmented(MedKind.entries.map { it.title }, m.kind.ordinal, Modifier.fillMaxWidth()) { i -> m = m.copy(kind = MedKind.entries[i]) }
            Spacer(Modifier.height(14.dp))
            // Приемам ли го сега – отделно от срока в аптечката.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Само го пазя", m.plan == null) { m = m.copy(plan = null) }
                Chip("Приемам го", m.plan != null) {
                    if (m.plan == null) m = m.copy(plan = Plan(emptyList(), 127, 1, java.time.LocalDate.now().toString(), ""))
                }
            }
            if (m.plan != null) {
                Spacer(Modifier.height(10.dp))
                val p = m.plan!!
                RangeCalendar(p.from.ifEmpty { java.time.LocalDate.now().toString() }, p.to) { f, t -> m = m.copy(plan = p.copy(from = f, to = t)) }
            }
            Spacer(Modifier.height(14.dp))
            Field(m.name, { m = m.copy(name = it) }, "Име", hint = when (m.kind) {
                MedKind.MED -> "напр. Парацетамол"
                MedKind.SUPP -> "напр. Витамин D3, Магнезий"
                MedKind.HOMEO -> "напр. Арника, Оцилококцинум"
            })
            // „Може би:“ – имената от кутията и от аптеките, избор с едно докосване.
            val maybe = guesses.filter { !it.equals(m.name.trim(), true) }
            if (isNew && maybe.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                T("Може би:", 13.sp, C.mute, 700)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    maybe.forEach { g -> Chip(g, false) { m = m.copy(name = g, strength = m.strength.ifEmpty { Scan.strength(g) }) } }
                }
            }
            if (m.gtin.isNotEmpty() && m.name.isBlank()) {
                Spacer(Modifier.height(8.dp))
                Btn("Търси баркода ${m.gtin} в Google", Modifier.fillMaxWidth(), Kind.SOFT, Ic.SEARCH, height = 40.dp) {
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=${m.gtin}"))) }
                }
                T("Виж името и го напиши – после ще го познавам по баркода.", 12.sp, C.mute, 600)
            }
            Spacer(Modifier.height(10.dp))
            Field(m.strength, { m = m.copy(strength = it) }, "Сила на една " + (if (m.form == Form.CAP) "капсула" else if (m.form == Form.TAB) "таблетка" else "доза"),
                hint = when (m.kind) { MedKind.MED -> "напр. 500 мг"; MedKind.SUPP -> "напр. 2000 IU, 400 мг"; MedKind.HOMEO -> "напр. 9 CH" })

            if (allergic.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Warn("${allergic.joinToString(", ") { it.name }} ${if (allergic.size == 1) "е алергичен" else "са алергични"} към ${m.name.split(" ").first()}.")
            }
            if (dup != null) {
                Spacer(Modifier.height(12.dp))
                Hint("Вече имаш ${dup.name}${if (dup.hasExp) " (до ${dup.expText})" else ""}. Първо ползвай него.")
            }

            Spacer(Modifier.height(20.dp))
            T("Годно до", 13.sp, C.mute, 600)
            Spacer(Modifier.height(8.dp))
            if (m.hasExp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Stepper("%02d".format(m.expM), {
                        val ym = YearMonth.of(m.expY, m.expM).minusMonths(1); m = m.copy(expY = ym.year, expM = ym.monthValue)
                    }, {
                        val ym = YearMonth.of(m.expY, m.expM).plusMonths(1); m = m.copy(expY = ym.year, expM = ym.monthValue)
                    }, wide = 44.dp)
                    Stepper("${m.expY}", { m = m.copy(expY = maxOf(now.year - 5, m.expY - 1)) }, { m = m.copy(expY = minOf(now.year + 15, m.expY + 1)) }, wide = 60.dp)
                }
                Spacer(Modifier.height(8.dp))
                Btn("Няма срок на кутията", kind = Kind.GHOST, height = 40.dp) { m = m.copy(expY = 0, expM = 0) }
            } else {
                Btn("Въведи срок", kind = Kind.SOFT, icon = Ic.CAL) { val ym = now.plusMonths(12); m = m.copy(expY = ym.year, expM = ym.monthValue) }
            }

            Spacer(Modifier.height(20.dp))
            T("Вид", 13.sp, C.mute, 600)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Form.entries.forEach { f -> Chip(f.title, m.form == f) { m = m.copy(form = f) } }
            }

            Spacer(Modifier.height(20.dp))
            T("Колко има", 13.sp, C.mute, 600)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stepper(if (m.qty < 0) "—" else "${m.qty}", { m = m.copy(qty = if (m.qty <= 0) -1 else m.qty - 1) }, { m = m.copy(qty = if (m.qty < 0) 1 else m.qty + 1) }, wide = 56.dp)
                T(if (m.qty < 0) "не броя" else m.form.unit, 14.sp, C.mute, 600)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 30).forEach { n -> Chip("$n", m.qty == n) { m = m.copy(qty = n) } }
            }

            Spacer(Modifier.height(20.dp))
            T("Чие е", 13.sp, C.mute, 600)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Общо", m.owner.isEmpty()) { m = m.copy(owner = "") }
                db.members.forEach { p -> Chip(p.name, m.owner == p.id) { m = m.copy(owner = p.id) } }
            }

            Spacer(Modifier.height(20.dp))
            T("За какво е", 13.sp, C.mute, 600)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Categories.forEach { c -> Chip(c, m.cat == c) { m = m.copy(cat = if (m.cat == c) "" else c) } }
            }

            Spacer(Modifier.height(20.dp))
            Field(m.note, { m = m.copy(note = it) }, "Бележка", hint = "напр. след ядене, в хладилника", multi = true)
            Spacer(Modifier.height(24.dp))
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Jelly(if (isNew) "Добави в аптечката" else "Запази", Modifier.fillMaxWidth(), Ic.CHECK) {
                if (m.name.isBlank()) { a.say("Напиши името на лекарството"); return@Jelly }
                a.saveMed(m.copy(name = m.name.trim()))
                if (isNew) { a.back(); a.say("${m.name.trim()} е в аптечката") } else a.back()
            }
        }
    }
}
