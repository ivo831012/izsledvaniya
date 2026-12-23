package bg.anastasov.izsledvaniya.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import bg.anastasov.izsledvaniya.data.Attachment
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Visit
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.launch

val specialties = listOf(
    "Личен лекар", "Кардиолог", "Ендокринолог", "Гастроентеролог", "Уролог", "Гинеколог", "Дерматолог", "Очен лекар",
    "УНГ", "Невролог", "Ортопед", "Ревматолог", "Пулмолог", "Алерголог", "Психиатър", "Зъболекар", "Педиатър", "Друг"
)
val visitKinds = listOf("Преглед", "Ехография", "ЕКГ", "Рентген", "Мамография", "ЯМР / КТ", "Холтер", "Ваксина", "Процедура", "Друго")

private fun bgDate(iso: String) = iso.split("-").let { if (it.size == 3) "${it[2]}.${it[1]}.${it[0]}" else iso }

/** All visits: what is coming up, then the past ones by year. */
@Composable
fun VisitsScreen() {
    val pid = Store.current.value
    val all = Store.visitsOf(pid)
    var filter by remember { mutableStateOf("") }
    val today = LocalDate.now().toString()
    val upcoming = all.filter { (it.next ?: "") >= today }.sortedBy { it.next + it.nextTime }
    val shown = all.filter { filter.isEmpty() || it.specialty == filter || it.kind == filter }
    val used = (all.map { it.specialty } + all.map { it.kind }.filter { it != "Преглед" }).filter { it.isNotBlank() }.distinct()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop("Прегледи", if (all.isEmpty()) "При лекари и други изследвания" else if (all.size == 1) "1 посещение" else "${all.size} посещения", Ico.STETH)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (upcoming.isNotEmpty()) {
                    T("Предстоят", 18.sp, 900, C.ink)
                    upcoming.forEachIndexed { i, v ->
                        val shape = RoundedCornerShape(20.dp)
                        Row(
                            Modifier.fillMaxWidth().appear(i).clip(shape).background(C.ink).tap(scaleTo = 0.98f) { Ui.go(Screen.Visit(v.id)) }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                T(bgDate(v.next!!) + (if (v.nextTime.isNotEmpty()) " · ${v.nextTime}" else ""), 22.sp, 900, C.paper)
                                T(listOf(v.specialty, v.doctor, v.place).filter { it.isNotBlank() }.joinToString(" · "), 13.sp, 500, C.inkSoft, maxLines = 1)
                            }
                            Box(Modifier.clip(CircleShape).background(if (v.booked) C.sky else C.red).padding(horizontal = 10.dp, vertical = 5.dp)) {
                                T(if (v.booked) "Имам час" else "Запиши час", 12.sp, 900, if (v.booked) C.ink else Color.White)
                            }
                        }
                    }
                }
                if (used.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Всички", filter.isEmpty(), { filter = "" })
                    used.forEach { u -> Pill(u, filter == u, { filter = u }) }
                }
                if (all.isEmpty()) {
                    T("Записвай всеки преглед: при кого, какво каза лекарят, кога е следващият. Снимай епикризата или рецептата — стоят към посещението.", 15.sp, 500, C.muted, line = 22.sp)
                }
                var year = ""
                shown.forEachIndexed { i, v ->
                    if (v.date.take(4) != year) { year = v.date.take(4); T(year, 18.sp, 900, C.ink, Modifier.padding(top = 8.dp)) }
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { Ui.go(Screen.Visit(v.id)) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            T(v.date.drop(8), 22.sp, 900, C.ink)
                            T(monthBg(v.date), 11.sp, 700, C.muted)
                        }
                        Column(Modifier.weight(1f)) {
                            T(listOf(v.kind.takeIf { it != "Преглед" }, v.specialty.ifBlank { null }).filterNotNull().joinToString(" · ").ifEmpty { "Преглед" }, 16.sp, 700, C.ink, maxLines = 1)
                            T(listOf(v.doctor, v.notes.ifBlank { v.reason }).filter { it.isNotBlank() }.joinToString(" — "), 13.sp, 500, C.muted, maxLines = 2, line = 18.sp)
                        }
                        if (v.files.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Ico.IMAGE, C.blueText, 16.dp); T(" ${v.files.size}", 12.sp, 700, C.blueText)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
        Box(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 8.dp)) {
            BigButton("Нов преглед", Ico.PLUS, onClick = { Ui.go(Screen.Visit(null)) }, bg = C.ink, fg = C.paper)
        }
    }
}

/** One visit: what, when, who, what was said, the next one and the files that go with it. */
@Composable
fun VisitScreen(id: String?) {
    val ctx = LocalContext.current
    val pid = Store.current.value
    val v0 = id?.let { i -> Store.visits.firstOrNull { it.id == i } }
    val vid = remember { v0?.id ?: Store.id() }
    var date by remember { mutableStateOf(bgDate(v0?.date ?: LocalDate.now().toString())) }
    var spec by remember { mutableStateOf(v0?.specialty ?: "") }
    var kind by remember { mutableStateOf(v0?.kind ?: "Преглед") }
    var doctor by remember { mutableStateOf(v0?.doctor ?: "") }
    var place by remember { mutableStateOf(v0?.place ?: "") }
    var reason by remember { mutableStateOf(v0?.reason ?: "") }
    var notes by remember { mutableStateOf(v0?.notes ?: "") }
    var next by remember { mutableStateOf(v0?.next?.let { bgDate(it) } ?: "") }
    var booked by remember { mutableStateOf(v0?.booked ?: true) }
    var time by remember { mutableStateOf(v0?.nextTime ?: "") }
    val files = remember { mutableStateListOf<Attachment>().apply { addAll(v0?.files.orEmpty()) } }
    var confirmDelete by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val dir = remember { File(ctx.filesDir, "visits/$vid").apply { mkdirs() } }
    val ask = rememberNotifyAsk()

    // Earlier doctors of the same specialty, to fill in quickly.
    val knownDoctors = Store.visitsOf(pid).filter { it.specialty == spec && it.doctor.isNotBlank() }.map { it.doctor }.distinct().take(4)

    fun copyIn(uri: Uri, mimeHint: String?) {
        runCatching {
            val cr = ctx.contentResolver
            val mime = mimeHint ?: cr.getType(uri) ?: "application/octet-stream"
            var name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                ?: ("file" + System.currentTimeMillis())
            name = name.replace(Regex("[^\\p{L}\\d._ -]"), "_")
            var f = File(dir, name)
            if (f.exists()) f = File(dir, System.currentTimeMillis().toString() + "_" + name)
            cr.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
            files += Attachment(name, f.absolutePath, mime)
        }.onFailure { Ui.toast = "Не успях да добавя файла" }
    }
    var shot by remember { mutableStateOf<File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = shot
        if (ok && f != null && f.exists()) files += Attachment(f.name, f.absolutePath, "image/jpeg") else f?.delete()
        shot = null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list -> list.forEach { copyIn(it, null) } }

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    /** Reads the document, fills what is still empty and keeps the document with the visit. */
    fun fillFrom(file: File, mime: String) {
        scope.launch {
            Ui.busy = "Чета документа…"
            val u = Uri.fromFile(file)
            val text = if (mime.contains("pdf")) bg.anastasov.izsledvaniya.data.Reader.pdfText(ctx) { file.inputStream() }
                else bg.anastasov.izsledvaniya.data.Reader.ocr(ctx, u)
            Ui.busy = null
            val f = bg.anastasov.izsledvaniya.data.DocReader.read(text)
            var n = 0
            f.date?.let { date = bgDate(it); n++ }
            f.doctor?.takeIf { doctor.isBlank() }?.let { doctor = it; n++ }
            f.specialty?.takeIf { spec.isBlank() }?.let { spec = it; n++ }
            f.kind?.takeIf { kind == "Преглед" }?.let { kind = it; n++ }
            f.notes?.let { notes = (notes + (if (notes.isBlank()) "" else "\n") + it).trim(); n++ }
            val i = files.indexOfFirst { it.path == file.absolutePath }
            if (i < 0) files += Attachment(file.name, file.absolutePath, mime, text.take(20000)) else files[i] = files[i].copy(text = text.take(20000))
            Ui.toast = if (n == 0) "Не намерих данни — документът е прикачен" else "Попълних $n полета — провери ги"
        }
    }
    var scanShot by remember { mutableStateOf<File?>(null) }
    val scanCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = scanShot
        if (ok && f != null && f.exists()) fillFrom(f, "image/jpeg") else f?.delete()
        scanShot = null
    }
    fun scanFromCamera() {
        val f = File(dir, "dokument-${System.currentTimeMillis()}.jpg")
        scanShot = f
        runCatching { scanCamera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)) }.onFailure { Ui.toast = "Няма приложение за камера" }
    }
    val scanPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            copyIn(uri, null)
            files.lastOrNull()?.let { a -> files.remove(a); fillFrom(File(a.path), a.mime) }
        }
    }

    fun save() {
        val d = parseDate(date) ?: run { Ui.toast = "Напиши датата като 15.12.2026"; return }
        val n = if (next.isBlank()) null else parseDate(next) ?: run { Ui.toast = "Напиши следващата дата като 15.06.2027"; return }
        val tm = if (n == null || !booked || time.isBlank()) "" else parseTime(time) ?: run { Ui.toast = "Напиши часа като 14:30"; return }
        val v = Visit(vid, pid, d, spec, kind, doctor.trim(), place.trim(), reason.trim(), notes.trim(), n, booked, v0?.reminderId, files.toList(), tm)
        val go = {
            saved = true
            Store.saveVisit(v)
            Ui.toast = if (n != null) "Запазено. Ще ти напомня " + (if (booked) (if (tm.isEmpty()) "ден преди часа" else "ден преди и 2 часа преди") else "2 седмици преди, за да си запишеш час") else "Запазено"
            Ui.back()
        }
        if (n != null) ask(go) else go()
    }

    // A new visit left without saving takes its files with it.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (v0 == null && !saved) dir.deleteRecursively() } }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop(if (v0 == null) "Нов преглед" else listOf(kind.takeIf { it != "Преглед" }, spec.ifBlank { null }).filterNotNull().joinToString(" · ").ifEmpty { "Преглед" },
                if (v0 == null) "При лекар или друго изследване" else date, Ico.STETH)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // A photo of the epicrisis or referral fills the form.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.ink).tap(scaleTo = 0.98f) { scanFromCamera() }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Ico.CAMERA, C.sky, 24.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        T("Попълни от документ", 16.sp, 900, C.paper)
                        T("Снимай епикризата, направлението или резултата — попълвам датата, лекаря и диагнозата", 12.sp, 500, C.inkSoft, line = 16.sp)
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).background(C.sky).tap { scanPicker.launch(arrayOf("image/*", "application/pdf")) }, contentAlignment = Alignment.Center) {
                        Icon(Ico.UPLOAD, C.ink, 18.dp)
                    }
                }
                Column {
                    T("Какво", 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        visitKinds.forEach { k -> Pill(k, kind == k, { kind = k }) }
                    }
                }
                Column {
                    T("При кого", 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        specialties.forEach { s -> Pill(s, spec == s, { spec = if (spec == s) "" else s }) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { Field("Дата", date, { date = it }, keyboard = KeyboardType.Number) }
                    Box(Modifier.weight(1.4f)) { Field("Лекар", doctor, { doctor = it }) }
                }
                if (knownDoctors.isNotEmpty() && doctor.isBlank()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    knownDoctors.forEach { d -> Pill(d, false, { doctor = d }) }
                }
                Field("Къде (болница, кабинет)", place, { place = it })
                NoteField(if (kind == "Ваксина") "Коя ваксина" else "Повод", reason, { reason = it }, when (kind) {
                    "Ваксина" -> "напр. тетанус, грип – така профилактиката знае кое е направено"
                    "Ехография" -> "на какво: корем, щитовидна, гърди…"
                    else -> "защо отиде: болка, контрол, профилактика…"
                })
                VisitQuestions(vid, pid, spec)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { NoteField("Какво каза лекарят", notes, { notes = it }, "диагноза, заключение, назначено лечение, изследвания за правене") }
                    VoiceButton { t -> notes = (notes + (if (notes.isBlank()) "" else "\n") + t).trim() }
                }
                DiagnosesCard(notes)

                // Files and photos
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T("Документи и снимки", 13.sp, 700, C.muted)
                    if (files.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        files.forEach { a -> FileTile(a, onOpen = { openFile(ctx, a) }, onDelete = { files.remove(a); File(a.path).delete() }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigButton("Снимай", Ico.CAMERA, onClick = {
                            val f = File(dir, "snimka-${System.currentTimeMillis()}.jpg")
                            shot = f
                            val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                            runCatching { camera.launch(u) }.onFailure { Ui.toast = "Няма приложение за камера" }
                        }, modifier = Modifier.weight(1f), bg = C.blueSoft, fg = C.blueText)
                        BigButton("Файл", Ico.UPLOAD, onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f), bg = C.blueSoft, fg = C.blueText)
                    }
                    T("Епикриза, направление, рецепта, снимка от ехографа — PDF, снимки или друг файл.", 12.sp, 500, C.muted, line = 16.sp)
                }

                // Next visit
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Ico.BELL, false)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            T("Следващо посещение", 16.sp, 700, C.ink)
                            T(if (next.isBlank()) "Няма" else if (booked) (if (time.isBlank()) "Напомням ден преди часа" else "Напомням ден преди и 2 часа преди") else "Напомням 2 седмици преди, за да си запишеш час", 13.sp, 500, C.muted)
                        }
                    }
                    val base = parseDate(date)?.let { LocalDate.parse(it) } ?: LocalDate.now()
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "1 месец", 3 to "3 месеца", 6 to "6 месеца", 12 to "1 година").forEach { (m, l) ->
                            val d = bgDate(base.plusMonths(m.toLong()).toString())
                            Pill(l, next == d, { next = d; booked = false })
                        }
                        if (next.isNotBlank()) Pill("Няма", false, { next = "" })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1.4f)) { Field("Дата", next, { next = it }, keyboard = KeyboardType.Number) }
                        if (booked) Box(Modifier.weight(1f)) { Field("Час", time, { time = it.filter { c -> c.isDigit() || c == ':' || c == '.' }.take(5) }, keyboard = KeyboardType.Number) }
                    }
                    if (next.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Имам записан час", booked, { booked = true })
                        Pill("Трябва да си запиша", !booked, { booked = false })
                    }
                    val nd = parseDate(next)
                    if (nd != null && booked) BigButton("Добави в календара", Ico.CAL, onClick = {
                        val what = listOf(kind.takeIf { it != "Преглед" } ?: "Преглед", spec, doctor).filter { it.isNotBlank() }.joinToString(" · ")
                        toCalendar(ctx, what, place, reason, nd, parseTime(time))
                    }, bg = C.blueSoft, fg = C.blueText)
                }

                if (v0 != null) {
                    if (confirmDelete) Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.redSoft).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        T("Да изтрия ли прегледа и файловете му?", 14.sp, 700, C.redText, Modifier.weight(1f))
                        Pill("Не", false, { confirmDelete = false })
                        Box(Modifier.height(40.dp).clip(CircleShape).background(C.red).tap {
                            val back = Store.removeVisit(v0.id); Ui.back()
                            val vid = v0.id
                            back?.let { Ui.deleted("Прегледът е изтрит", it) { java.io.File(ctx.filesDir, "visits/$vid").deleteRecursively() } }
                        }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            T("Изтрий", 14.sp, 700, Color.White)
                        }
                    } else T("Изтрий прегледа", 14.sp, 700, C.redText, Modifier.tap { confirmDelete = true }.padding(vertical = 6.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        Box(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 8.dp)) {
            BigButton("Запази", Ico.CHECK, onClick = { save() }, bg = C.ink, fg = C.paper)
        }
    }
}

@Composable
private fun FileTile(a: Attachment, onOpen: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val thumb = remember(a.path) {
        if (!a.mime.startsWith("image")) null else runCatching {
            val o = BitmapFactory.Options().apply { inSampleSize = 8 }
            BitmapFactory.decodeFile(a.path, o)?.asImageBitmap()
        }.getOrNull()
    }
    Box(Modifier.size(104.dp)) {
        Box(Modifier.fillMaxSize().clip(shape).background(C.card).border(2.dp, C.line, shape).tap(scaleTo = 0.96f, onClick = onOpen), contentAlignment = Alignment.Center) {
            if (thumb != null) Image(thumb, a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                Icon(if (a.mime.contains("pdf")) Ico.NOTE else Ico.UPLOAD, C.blueText, 28.dp)
                T(a.name, 11.sp, 700, C.ink, maxLines = 2, line = 13.sp)
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp).clip(CircleShape).background(C.ink.copy(alpha = 0.75f)).tap(onClick = onDelete), contentAlignment = Alignment.Center) {
            Icon(Ico.CLOSE, Color.White, 12.dp, 2.4f)
        }
    }
}

fun openFile(ctx: android.content.Context, a: Attachment) {
    runCatching {
        val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", File(a.path))
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, a.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Ui.toast = "Няма приложение, което да отвори този файл" }
}

/** „14:30“, „14.30“, „1430“ или „9“ → „14:30“ / „09:00“; null, ако не е час. */
fun parseTime(s: String): String? {
    val t = s.trim(); if (t.isEmpty()) return null
    val m = Regex("^(\\d{1,2})[:.](\\d{2})$").find(t) ?: Regex("^(\\d{1,2})(\\d{2})$").find(t)
    val (h, min) = if (m != null) m.groupValues[1].toInt() to m.groupValues[2].toInt() else (t.toIntOrNull() ?: return null) to 0
    return if (h in 0..23 && min in 0..59) "%02d:%02d".format(h, min) else null
}

/** Отваря календара на телефона с попълнен час – записваш го там с едно докосване. */
private fun toCalendar(ctx: android.content.Context, title: String, place: String, note: String, date: String, time: String?) {
    val i = Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI)
        .putExtra(android.provider.CalendarContract.Events.TITLE, title)
        .putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, place)
        .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, note)
    val d = LocalDate.parse(date)
    if (time == null) {
        // Целодневните събития се задават в UTC.
        val ms = d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, ms).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, ms)
    } else {
        val ms = d.atTime(java.time.LocalTime.parse(time)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, ms).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, ms + 3600_000L)
    }
    runCatching { ctx.startActivity(i) }.onFailure { Ui.toast = "Няма приложение за календар" }
}
