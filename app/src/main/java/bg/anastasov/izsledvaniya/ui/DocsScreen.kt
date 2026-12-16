package bg.anastasov.izsledvaniya.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Attachment
import bg.anastasov.izsledvaniya.data.Reader
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Visit
import kotlinx.coroutines.launch
import java.io.File

/** Всички файлове от прегледите на едно място, с търсене и по текста вътре в тях. */
@Composable
fun DocsScreen() {
    val ctx = LocalContext.current
    val pid = Store.current.value
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val all: List<Pair<Visit, Attachment>> = Store.visitsOf(pid).flatMap { v -> v.files.map { v to it } }
    val kinds = all.map { (v, _) -> v.specialty.ifBlank { v.kind } }.filter { it.isNotBlank() }.distinct()
    val needle = q.trim().lowercase()
    val shown = all.filter { (v, a) ->
        (kind.isEmpty() || v.specialty.ifBlank { v.kind } == kind) &&
            (needle.isEmpty() || listOf(a.name, a.text, v.specialty, v.kind, v.doctor, v.place, v.reason, v.notes).any { it.lowercase().contains(needle) })
    }
    val unread = all.filter { (_, a) -> a.text.isBlank() && (a.mime.startsWith("image") || a.mime.contains("pdf")) }

    fun readAll() {
        val list = unread.toList()
        if (list.isEmpty()) return
        scope.launch {
            list.forEachIndexed { i, (v, a) ->
                reading = (i + 1) to list.size
                val f = File(a.path)
                val text = runCatching {
                    if (a.mime.contains("pdf")) Reader.pdfText(ctx) { f.inputStream() } else Reader.ocr(ctx, Uri.fromFile(f))
                }.getOrDefault("")
                Store.setFileText(v.id, a.path, text.ifBlank { " " })
            }
            reading = null
            Ui.toast = "Прочетох ${list.size} документа — вече се търси и в текста им"
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop("Документи", if (all.isEmpty()) "Епикризи, направления, рецепти" else "${all.size} файла от ${Store.visitsOf(pid).count { it.files.isNotEmpty() }} прегледа", Ico.FILE)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (all.isEmpty()) {
                    T("Тук се събират всички снимки и PDF файлове, които прикачиш към прегледите. Търсенето намира и думи вътре в тях — диагноза, лекарство, лекар.", 15.sp, 500, C.muted, line = 22.sp)
                    BigButton("Към прегледите", Ico.STETH, { Ui.go(Screen.Visits) }, Modifier.fillMaxWidth().padding(top = 6.dp))
                } else {
                    Row(
                        Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(C.card).border(2.dp, C.sky, CircleShape).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Ico.SEARCH, C.muted, 18.dp)
                        Box(Modifier.weight(1f).padding(start = 10.dp)) {
                            if (q.isEmpty()) T("Търси: диагноза, лекарство, лекар…", 16.sp, 500, C.muted, maxLines = 1)
                            BasicTextField(
                                q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
                                textStyle = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 16.sp, color = C.ink),
                                cursorBrush = SolidColor(C.sky)
                            )
                        }
                        if (q.isNotEmpty()) Box(Modifier.size(32.dp).clip(CircleShape).tap { q = "" }, contentAlignment = Alignment.Center) { Icon(Ico.CLOSE, C.muted, 14.dp) }
                    }
                    if (kinds.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Всички", kind.isEmpty(), { kind = "" })
                        kinds.forEach { k -> Pill(k, kind == k, { kind = k }) }
                    }
                    reading?.let { (i, n) ->
                        T("Чета документ $i от $n…", 14.sp, 700, C.blueText)
                    } ?: if (unread.isNotEmpty()) Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.blueSoft).tap(scaleTo = 0.98f) { readAll() }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Ico.SEARCH, C.blueText, 22.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            T("Прочети текста на ${unread.size} документа", 15.sp, 700, C.ink)
                            T("За да ги намира търсенето по думи отвътре", 12.sp, 500, C.muted)
                        }
                    } else Unit
                    if (shown.isEmpty()) T("Нищо не намерих за „$q“.", 15.sp, 500, C.muted, Modifier.padding(top = 8.dp))
                    shown.forEachIndexed { i, (v, a) -> DocRow(v, a, needle, Modifier.appear(i.coerceAtMost(8))) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun DocRow(v: Visit, a: Attachment, needle: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(20.dp)
    val thumb = remember(a.path) {
        if (!a.mime.startsWith("image")) null else runCatching {
            BitmapFactory.decodeFile(a.path, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap()
        }.getOrNull()
    }
    // Откъс около намерената дума.
    val snippet = remember(a.text, needle) {
        if (needle.isEmpty()) "" else {
            val i = a.text.lowercase().indexOf(needle)
            if (i < 0) "" else "…" + a.text.substring((i - 40).coerceAtLeast(0), (i + needle.length + 60).coerceAtMost(a.text.length)).replace('\n', ' ').trim() + "…"
        }
    }
    Row(
        modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.98f) { openFile(ctx, a) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)).background(C.blueSoft), contentAlignment = Alignment.Center) {
            if (thumb != null) Image(thumb, a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(if (a.mime.contains("pdf")) Ico.NOTE else Ico.FILE, C.blueText, 26.dp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            T(listOf(v.specialty, v.kind.takeIf { it != "Преглед" }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "Преглед" }, 15.sp, 700, C.ink, maxLines = 1)
            T(listOf(dateBg(v.date), v.doctor).filter { it.isNotBlank() }.joinToString(" · "), 12.sp, 500, C.muted, maxLines = 1)
            if (snippet.isNotEmpty()) T(snippet, 12.sp, 500, C.blueText, maxLines = 2, line = 16.sp)
        }
        Box(Modifier.size(36.dp).clip(CircleShape).tap { Ui.go(Screen.Visit(v.id)) }, contentAlignment = Alignment.Center) {
            Icon(Ico.STETH, C.muted, 18.dp)
        }
    }
}
