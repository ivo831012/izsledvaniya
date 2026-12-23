package bg.anastasov.izsledvaniya.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Parser
import bg.anastasov.izsledvaniya.data.Reader
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.SlipLogin
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Sys
import bg.anastasov.izsledvaniya.data.UpdateInfo
import bg.anastasov.izsledvaniya.data.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed class Screen {
    object Home : Screen()
    object Results : Screen()
    object Family : Screen()
    object Settings : Screen()
    data class System(val sys: Sys) : Screen()
    data class Test(val id: String) : Screen()
    data class Slip(val login: SlipLogin, val slipId: String? = null) : Screen()
    data class Browser(val lab: String, val user: String, val pass: String, val slipId: String?, val url: String? = null) : Screen()
    data class Review(val draft: Draft) : Screen()
    object Summary : Screen()
    object Search : Screen()
    data class Marker(val id: String) : Screen()
    data class Compare(val a: String, val b: String? = null) : Screen()
    data class Profile(val id: String) : Screen()
    object Vitals : Screen()
    object Donations : Screen()
    object Visits : Screen()
    object Screening : Screen()
    object Docs : Screen()
    object Growth : Screen()
    object Doctor : Screen()
    object NextTests : Screen()
    object Habits : Screen()
    object Triage : Screen()
    object MedCal : Screen()
    object Timeline : Screen()
    data class LabHistory(val slipId: String) : Screen()
    data class Visit(val id: String?) : Screen()
    object Apteka : Screen()
    object Tools : Screen()
    object Calc : Screen()
    object Panels : Screen()
    data class Panel(val id: String) : Screen()
}

/** What was read from a sheet, waiting for the user to check it. */
data class Draft(val readings: List<Reading>, val date: String?, val lab: String?, val source: String, val slipId: String? = null, val editId: String? = null)

object Ui {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    var sheet by mutableStateOf(false)
    var busy by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    var update by mutableStateOf<UpdateInfo?>(null)
    var updProgress by mutableStateOf<Float?>(null)
    var updChecking by mutableStateOf(false)
    var pendingUri by mutableStateOf<Pair<Uri, String>?>(null)
    /** True while the user is adding one more page to the results being checked. */
    var appendPage by mutableStateOf(false)
    var pageAdd by mutableStateOf<bg.anastasov.izsledvaniya.data.ParsedSheet?>(null)
    /** "Какво е това?": the name being asked about and what to do with the chosen marker. */
    var pick by mutableStateOf<Pair<String, (String) -> Unit>?>(null)

    /** „Изтрито · Върни“: [restore] го връща, [finish] довършва изтриването (файлове), когато времето изтече. */
    class Undo(val text: String, val restore: () -> Unit, val finish: () -> Unit = {})
    var undo by mutableStateOf<Undo?>(null)
    fun deleted(text: String, restore: () -> Unit, finish: () -> Unit = {}) { undo?.finish?.invoke(); undo = Undo(text, restore, finish) }
    /** Снимката на изследването и думите в нея – за реда от снимката до всяка стойност при проверката. */
    var shot: Pair<android.graphics.Bitmap, List<bg.anastasov.izsledvaniya.data.Word>>? = null

    /** Several photos of one result sheet (page 1, 2, 3…) read together. */
    fun readFiles(ctx: Context, scope: CoroutineScope, uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) { readFile(ctx, scope, uris[0], "image/*"); return }
        scope.launch {
            val sb = StringBuilder(); val mlb = StringBuilder()
            uris.forEachIndexed { i, u ->
                busy = "Разпознавам страница ${i + 1} от ${uris.size}…"
                sb.append(Reader.ocr(ctx, u)).append('\n')
                mlb.append(runCatching { Reader.mlRows(ctx, u) }.getOrDefault("")).append('\n')
            }
            busy = null
            if (!appendPage) shot = null
            deliverPhoto(sb.toString(), mlb.toString(), "Снимки")
        }
    }

    private fun deliver(text: String, source: String) {
        if (appendPage) {
            appendPage = false
            val p = Parser.parse(text)
            if (p.readings.isEmpty()) toast = "На тази страница не намерих показатели" else pageAdd = p
        } else openText(text, source)
    }

    val top: Screen get() = stack.last()
    fun go(s: Screen) { stack += s }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); if (stack.first() != Screen.Home) { stack.clear(); stack += Screen.Home } }
    fun tab(s: Screen) { stack.clear(); stack += s }

    /** Reads a photo or PDF and opens the review screen with what was found. */
    fun readFile(ctx: Context, scope: CoroutineScope, uri: Uri, mime: String, slip: Boolean = false) {
        scope.launch {
            val isPdf = mime.contains("pdf")
            busy = if (isPdf) "Чета PDF-а…" else if (slip) "Чета картончето…" else "Разпознавам текста…"
            val text = if (isPdf) Reader.pdfText(ctx) { ctx.contentResolver.openInputStream(uri) } else Reader.ocr(ctx, uri)
            busy = null
            if (slip) {
                busy = "Търся QR кода…"
                val qr = Reader.qr(ctx, uri)
                busy = null
                val ml = runCatching { Reader.mlText(ctx, uri) }.getOrDefault("")
                var login = bg.anastasov.izsledvaniya.data.SlipReader.fix(bg.anastasov.izsledvaniya.data.SlipReader.read(text), ml)
                // When the labels did not read well (one field empty, or both the same), the places of the codes decide.
                if (login.user.isEmpty() || login.pass.isEmpty() || login.user == login.pass)
                    runCatching { bg.anastasov.izsledvaniya.data.SlipReader.fromLayout(Reader.mlWords(ctx, uri)) }.getOrNull()?.let { (u, p) ->
                        login = login.copy(user = u, pass = p)
                    }
                if (qr != null) {
                    val fromQr = bg.anastasov.izsledvaniya.data.SlipReader.read(qr)
                    login = login.copy(
                        lab = login.lab ?: Parser.detectLab(qr),
                        user = login.user.ifEmpty { fromQr.user },
                        pass = login.pass.ifEmpty { fromQr.pass },
                        // Only a link that goes somewhere specific; a bare homepage (like Рамус's) is worse than the known portal.
                        url = qr.takeIf { it.startsWith("http") && runCatching { val u = java.net.URI(it); (u.path ?: "").length > 1 || u.query != null }.getOrDefault(false) }
                    )
                }
                go(Screen.Slip(login))
                return@launch
            }
            if (isPdf) { deliver(text, "PDF"); return@launch }
            busy = "Проверявам цифрите…"
            val ml = runCatching { Reader.mlRows(ctx, uri) }.getOrDefault("")
            shot = if (appendPage) shot else runCatching {
                val words = Reader.mlWords(ctx, uri)
                val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Reader.loadBitmap(ctx, uri, 2000) }
                if (bmp != null && words.isNotEmpty()) bmp to words else null
            }.getOrNull()
            busy = null
            deliverPhoto(text, ml, "Снимка")
        }
    }

    /** A photo: Tesseract's reading checked against ML Kit's digits. */
    private fun deliverPhoto(text: String, ml: String, source: String) {
        val tess = Parser.parse(text)
        val merged = bg.anastasov.izsledvaniya.data.PhotoMerge.merge(tess, ml)
        if (appendPage) {
            appendPage = false
            if (merged.isEmpty()) toast = "На тази страница не намерих показатели" else pageAdd = bg.anastasov.izsledvaniya.data.ParsedSheet(merged, tess.date, tess.lab)
            return
        }
        if (merged.isEmpty()) { toast = "Не успях да прочета нищо — опитай пак с по-ясна снимка"; return }
        go(Screen.Review(Draft(merged, tess.date ?: Parser.parse(ml).date, tess.lab ?: Parser.parse(ml).lab, source)))
    }

    fun openText(text: String, source: String, slipId: String? = null, labHint: String? = null) {
        shot = null
        val p = Parser.parse(text)
        if (p.readings.isEmpty()) {
            toast = if (text.isBlank()) "Не успях да прочета нищо — опитай пак с по-ясна снимка" else "Не намерих показатели в този текст"
            return
        }
        go(Screen.Review(Draft(p.readings, p.date, p.lab ?: labHint, source, slipId)))
    }

    fun checkUpdate(ctx: Context, scope: CoroutineScope, silent: Boolean) {
        if (updChecking) return
        scope.launch {
            updChecking = true
            update = Updater.check(ctx)
            updChecking = false
            if (!silent && update == null) toast = "Имаш последната версия"
        }
    }

    fun installUpdate(ctx: Context, scope: CoroutineScope) {
        val u = update ?: return
        if (updProgress != null) return
        if (!Updater.canInstall(ctx)) {
            toast = "Разреши на Изследвания да инсталира обновления и натисни пак"
            Updater.openInstallPermission(ctx); return
        }
        scope.launch {
            updProgress = 0f
            val f = Updater.download(ctx, u) { updProgress = it }
            updProgress = null
            if (f != null) Updater.install(ctx, f) else toast = "Свалянето не успя — провери интернета"
        }
    }
}

private fun Screen.depth(): Int = when (this) {
    Screen.Home, Screen.Results, Screen.Family, Screen.Apteka, Screen.Tools -> 0
    Screen.Settings, is Screen.System, is Screen.Test, is Screen.Slip -> 1
    is Screen.Browser -> 2
    is Screen.Review -> 3
    Screen.Summary, Screen.Search, is Screen.Profile, Screen.Vitals, Screen.Donations, Screen.Visits, Screen.Screening, Screen.Docs, Screen.Growth, Screen.Doctor, Screen.NextTests, Screen.Habits, Screen.Triage, Screen.MedCal, Screen.Timeline, Screen.Calc, Screen.Panels -> 1
    is Screen.Panel, is Screen.Visit, is Screen.LabHistory -> 2
    is Screen.Marker, is Screen.Compare -> 2
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { delay(1500); Ui.checkUpdate(ctx, scope, silent = true) }
    LaunchedEffect(Unit) { delay(2500); bg.anastasov.izsledvaniya.data.MarkerDb.refresh(); bg.anastasov.izsledvaniya.data.Icd.refresh(); bg.anastasov.izsledvaniya.apt.MedInfo.refresh(ctx)
        // Results that came in while the app was closed.
        runCatching { bg.anastasov.izsledvaniya.data.GLab.checkWaiting(ctx) } }
    LaunchedEffect(Ui.pendingUri) {
        Ui.pendingUri?.let { (u, m) -> Ui.pendingUri = null; Ui.readFile(ctx, scope, u, m) }
    }

    // From Резултати or Семейство, back goes to the home screen instead of closing the app.
    val onTab = Ui.stack.size == 1 && (Ui.top == Screen.Results || Ui.top == Screen.Family || Ui.top == Screen.Tools || Ui.top == Screen.Apteka)
    BackHandler(enabled = Intro.show || Ui.pick != null || Ui.sheet || Ui.stack.size > 1 || onTab) {
        when {
            Intro.show -> Intro.show = false
            Ui.pick != null -> Ui.pick = null
            Ui.sheet -> Ui.sheet = false
            Ui.stack.size > 1 -> Ui.back()
            else -> Ui.tab(Screen.Home)
        }
    }

    val add = rememberAddActions()
    androidx.compose.runtime.CompositionLocalProvider(LocalAdd provides add) {
    Box(Modifier.fillMaxSize().background(C.paper)) {
        // The lab's website is a real WebView: keep it out of the animated transition so it draws reliably.
        val top = Ui.top
        if (top is Screen.Browser) BrowserScreen(top.lab, top.user, top.pass, top.slipId, top.url)
        else AnimatedContent(
            targetState = top,
            transitionSpec = {
                val fwd = targetState.depth() >= initialState.depth()
                if (targetState.depth() == initialState.depth() && targetState.depth() == 0) fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                else (slideInHorizontally(tween(300)) { if (fwd) it / 3 else -it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300)) { if (fwd) -it / 4 else it / 4 } + fadeOut(tween(200)))
            },
            label = "screens"
        ) { s ->
            when (s) {
                Screen.Home -> HomeScreen()
                Screen.Results -> ResultsScreen()
                Screen.Family -> FamilyScreen()
                Screen.Settings -> SettingsScreen()
                is Screen.System -> SystemScreen(s.sys)
                is Screen.Test -> TestScreen(s.id)
                is Screen.Slip -> SlipScreen(s.login, s.slipId)
                is Screen.Browser -> Box(Modifier.fillMaxSize())
                is Screen.Review -> ReviewScreen(s.draft)
                Screen.Summary -> NowScreen(1)
                Screen.Search -> SearchScreen()
                is Screen.Marker -> MarkerScreen(s.id)
                is Screen.Compare -> CompareScreen(s.a, s.b)
                is Screen.Profile -> ProfileScreen(s.id)
                Screen.Vitals -> VitalsScreen()
                Screen.Donations -> DonationsScreen()
                Screen.Visits -> VisitsScreen()
                Screen.Screening -> ScreeningScreen()
                Screen.Docs -> DocsScreen()
                Screen.Growth -> GrowthScreen()
                Screen.Doctor -> NowScreen(0)
                Screen.NextTests -> NowScreen(2)
                Screen.Habits -> HabitsScreen()
                Screen.Triage -> TriageScreen()
                Screen.MedCal -> MedCalendarScreen()
                Screen.Timeline -> TimelineScreen()
                is Screen.LabHistory -> LabHistoryScreen(s.slipId)
                is Screen.Visit -> VisitScreen(s.id)
                Screen.Apteka -> bg.anastasov.izsledvaniya.apt.AptechkaScreen { BottomBar(active = "apteka") }
                Screen.Tools -> ToolsScreen()
                Screen.Calc -> CalcScreen()
                Screen.Panels -> NowScreen(2)
                is Screen.Panel -> PanelScreen(s.id)
            }
        }

        AddSheet(visible = Ui.sheet, onClose = { Ui.sheet = false })
        CrashCard()
        DataNotice()

        AnimatedVisibility(Intro.show, enter = fadeIn(), exit = fadeOut() + slideOutVertically { -it / 4 }) { IntroOverlay() }

        Ui.pick?.let { (hint, done) -> MarkerPicker(hint, { Ui.pick = null }) { id -> Ui.pick = null; done(id) } }

        Ui.busy?.let { BusyOverlay(it) }

        AnimatedVisibility(
            visible = Ui.toast != null,
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp, start = 20.dp, end = 20.dp)
        ) {
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(C.ink).padding(horizontal = 18.dp, vertical = 14.dp)) {
                T(Ui.toast ?: "", 14.sp, 700, C.paper)
            }
        }
        LaunchedEffect(Ui.toast) { if (Ui.toast != null) { delay(2600); Ui.toast = null } }

        // „Върни“ след изтриване – 6 секунди.
        AnimatedVisibility(
            visible = Ui.undo != null,
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp, start = 20.dp, end = 20.dp)
        ) {
            val u = Ui.undo
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.ink).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                T(u?.text ?: "", 14.sp, 700, C.paper, Modifier.weight(1f), maxLines = 1)
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(C.sky).tap { u?.restore?.invoke(); Ui.undo = null; Ui.toast = "Върнато" }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    T("Върни", 14.sp, 900, C.ink)
                }
            }
        }
        LaunchedEffect(Ui.undo) { val u = Ui.undo ?: return@LaunchedEffect; delay(6000); if (Ui.undo === u) { u.finish(); Ui.undo = null } }
    }
    }
}


/** Ако при зареждане нещо с данните не е било наред – казва се ясно, веднъж. */
@Composable
private fun DataNotice() {
    val text = Store.notice
    if (text.isEmpty()) return
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)).tap(scaleTo = 1f) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).clip(RoundedCornerShape(24.dp)).background(C.card).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T("Проверих данните", 20.sp, 900, C.ink)
            T(text, 15.sp, 500, C.muted, line = 21.sp)
            BigButton("Разбрах", Ico.CHECK, onClick = { Store.notice = "" }, bg = C.ink, fg = C.paper)
        }
    }
}

/** After a crash: offer to send what happened (only the error, no results). */
@Composable
private fun CrashCard() {
    val ctx = LocalContext.current
    val f = remember { java.io.File(ctx.filesDir, "crash.txt") }
    var show by remember { mutableStateOf(f.exists()) }
    if (!show) return
    Box(Modifier.fillMaxSize().background(C.ink.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(C.card).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            T("Приложението спря неочаквано", 20.sp, 900, C.ink)
            T("Изпрати ми отчета — в него е само грешката, без твоите резултати. Така ще я оправя.", 15.sp, 500, C.muted, line = 21.sp)
            BigButton("Изпрати отчета", Ico.SHARE, onClick = {
                val text = runCatching { f.readText() }.getOrDefault("")
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                ctx.startActivity(android.content.Intent.createChooser(send, "Изпрати отчета").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                f.delete(); show = false
            }, bg = C.ink, fg = C.paper)
            T("Не сега", 15.sp, 700, C.blueText, Modifier.tap { f.delete(); show = false }.padding(6.dp))
        }
    }
}

/** „Какво приемам“ – разделът „Приемам“ в Аптечката (вече единственото място за лекарствата). */
fun openTaking() { bg.anastasov.izsledvaniya.apt.Apt.want = "taking"; Ui.tab(Screen.Apteka) }
