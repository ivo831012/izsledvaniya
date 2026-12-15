package bg.anastasov.izsledvaniya.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Store

/** Blood group and what a doctor asks first, per person. */
@Composable
fun ProfileScreen(id: String) {
    val p0 = Store.profiles.firstOrNull { it.id == id } ?: run { LaunchedEffect(Unit) { Ui.back() }; return }
    var name by remember(id) { mutableStateOf(p0.name) }
    val g0 = p0.blood.substringBefore(" ")
    var group by remember(id) { mutableStateOf(g0) }
    var rh by remember(id) { mutableStateOf(p0.blood.substringAfter(" ", "")) }
    var height by remember(id) { mutableStateOf(p0.height) }
    var weight by remember(id) { mutableStateOf(p0.weight) }
    var allergies by remember(id) { mutableStateOf(p0.allergies) }
    var conditions by remember(id) { mutableStateOf(p0.conditions) }
    var meds by remember(id) { mutableStateOf(p0.meds) }
    var months by remember(id) { mutableStateOf(p0.remindMonths) }
    var sex by remember(id) { mutableStateOf(p0.sex) }
    var born by remember(id) { mutableStateOf(p0.birthYear) }
    var diet by remember(id) { mutableStateOf(p0.diet) }
    val ask = rememberNotifyAsk()

    fun save() {
        val blood = if (group.isEmpty()) "" else (group + if (rh.isNotEmpty()) " $rh" else "")
        Store.updateProfile(
            Store.profile(id).copy(
                name = name.trim().ifEmpty { p0.name }, blood = blood, height = height.trim(), weight = weight.trim(),
                allergies = allergies.trim(), conditions = conditions.trim(), meds = meds.trim(), remindMonths = months,
                sex = sex, birthYear = born.trim(), diet = diet
            )
        )
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop(name.ifBlank { "Профил" }, "Кръвна група, ръст, алергии, лекарства", Ico.USER)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BloodCard(group, rh, { group = it }, { rh = it })
                Field("Име", name, { name = it })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.weight(1f)) { Field("Година на раждане", born, { born = it.filter { c -> c.isDigit() }.take(4) }, keyboard = KeyboardType.Number) }
                    Row(Modifier.padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Мъж", sex == "m", { sex = if (sex == "m") "" else "m" })
                        Pill("Жена", sex == "f", { sex = if (sex == "f") "" else "f" })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { Field("Ръст, см", height, { height = it.filter { c -> c.isDigit() } }, keyboard = KeyboardType.Number) }
                    Box(Modifier.weight(1f)) { Field("Тегло, кг", weight, { weight = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, keyboard = KeyboardType.Decimal) }
                }
                val h = height.toDoubleOrNull(); val w = weight.replace(',', '.').toDoubleOrNull()
                if (h != null && w != null && h > 80) {
                    val bmi = w / ((h / 100) * (h / 100))
                    val word = when { bmi < 18.5 -> "под нормата"; bmi < 25 -> "нормално"; bmi < 30 -> "наднормено"; else -> "затлъстяване" }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (bmi in 18.5..25.0) C.blueSoft else C.redSoft).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        T("Индекс на телесна маса", 14.sp, 700, C.ink, Modifier.weight(1f))
                        T("${fmt(Math.round(bmi * 10) / 10.0)} · $word", 15.sp, 900, if (bmi in 18.5..25.0) C.blueText else C.redText)
                    }
                }
                Column {
                    T("Хранителен режим", 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        bg.anastasov.izsledvaniya.data.Diet.all.forEach { (k, l) -> Pill(l, diet == k, { diet = k }) }
                    }
                    val watch = bg.anastasov.izsledvaniya.data.Diet.watch(diet)
                    if (watch.isNotEmpty()) T(
                        "Съветите ще са според режима. Следи особено: " + watch.joinToString(", ") { bg.anastasov.izsledvaniya.data.Markers.nameOf(it) } + ".",
                        12.sp, 500, C.muted, Modifier.padding(top = 6.dp), line = 17.sp
                    )
                }
                NoteField("Алергии", allergies, { allergies = it }, "например пеницилин, ядки")
                NoteField("Хронични заболявания", conditions, { conditions = it }, "ако има")
                NoteField("Лекарства и добавки", meds, { meds = it }, "например витамин D 2000 IU сутрин")

                Column {
                    T("Напомняй ми за ново изследване", 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Не", 3 to "3 месеца", 6 to "6 месеца", 12 to "1 година").forEach { (m, l) ->
                            Pill(l, months == m, { if (m == 0) months = 0 else ask { months = m } })
                        }
                    }
                    T("Броим от датата на последното изследване.", 12.sp, 500, C.muted, Modifier.padding(top = 6.dp))
                }
                T("Влиза в справката за лекаря. Остава само на телефона.", 12.sp, 500, C.muted)
                Spacer(Modifier.height(12.dp))
            }
        }
        Box(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 8.dp)) {
            BigButton("Запази", Ico.CHECK, onClick = { save(); Ui.toast = "Запазено"; Ui.back() }, bg = C.ink, fg = C.paper)
        }
    }
}

@Composable
private fun BloodCard(group: String, rh: String, onGroup: (String) -> Unit, onRh: (String) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.red).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("КРЪВНА ГРУПА", 12.sp, 700, androidx.compose.ui.graphics.Color.White, spacing = 1.sp)
                T(if (group.isEmpty()) "Не е въведена" else group + (if (rh.isNotEmpty()) " $rh" else ""), 36.sp, 900, androidx.compose.ui.graphics.Color.White, line = 40.sp)
            }
            Icon(Ico.DROP, androidx.compose.ui.graphics.Color.White, 44.dp, 2f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("0", "A", "B", "AB").forEach { g -> BloodChip(g, group == g, Modifier.weight(1f)) { onGroup(if (group == g) "" else g) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Rh+", "Rh−").forEach { r -> BloodChip(r, rh == r, Modifier.weight(1f)) { onRh(if (rh == r) "" else r) } }
        }
    }
}

@Composable
private fun BloodChip(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) androidx.compose.ui.graphics.Color.White else C.red, label = "chip")
    Box(
        modifier.height(46.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .border(2.dp, androidx.compose.ui.graphics.Color.White, RoundedCornerShape(14.dp)).tap(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { T(text, 17.sp, 900, if (on) C.redText else androidx.compose.ui.graphics.Color.White) }
}

/** A multi-line text box in the app's style. */
@Composable
fun NoteField(label: String, value: String, onChange: (String) -> Unit, hint: String = "") {
    Column {
        if (label.isNotEmpty()) T(label, 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(16.dp)).background(C.card).border(2.dp, C.line, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (value.isEmpty() && hint.isNotEmpty()) T(hint, 16.sp, 500, C.muted)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(),
                textStyle = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 16.sp, color = C.ink, lineHeight = 22.sp),
                cursorBrush = SolidColor(C.sky)
            )
        }
    }
}

/** The note on a test ("пих D3", "бях болен") — also shown on the charts. */
@Composable
fun TestNoteCard(testId: String, note: String) {
    var edit by remember(testId) { mutableStateOf(false) }
    var text by remember(testId) { mutableStateOf(note) }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.NOTE, C.blueText, 20.dp)
            T("  Бележка", 15.sp, 700, C.ink, Modifier.weight(1f))
            if (!edit) T(if (note.isEmpty()) "Добави" else "Промени", 14.sp, 700, C.blueText, Modifier.tap { edit = true; text = note })
        }
        if (edit) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { NoteField("", text, { text = it }, "например: взимах D3 от октомври; бях настинал") }
                VoiceButton { t -> text = (text + " " + t).trim() }
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Запази", true, { Store.setNote(testId, text); edit = false })
                Pill("Отказ", false, { edit = false })
            }
        } else {
            T(note.ifEmpty { "Какво се е случило около това изследване — ще се вижда на графиките." }, 14.sp, 500, if (note.isEmpty()) C.muted else C.ink, Modifier.padding(top = 6.dp), line = 20.sp)
        }
    }
}

/** Small chip with the person's blood group. */
@Composable
fun BloodBadge(blood: String, dark: Boolean = false) {
    if (blood.isBlank()) return
    Row(
        Modifier.clip(CircleShape).background(if (dark) C.ink else C.redSoft).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Ico.DROP, if (dark) C.paper else C.redText, 13.dp, 2.4f)
        T(" $blood", 12.sp, 900, if (dark) C.paper else C.redText)
    }
}
