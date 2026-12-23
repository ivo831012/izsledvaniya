package bg.anastasov.izsledvaniya.ui

import androidx.compose.ui.graphics.asImageBitmap

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.Labs
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Parser
import bg.anastasov.izsledvaniya.data.Reader
import bg.anastasov.izsledvaniya.data.Slip
import bg.anastasov.izsledvaniya.data.SlipLogin
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.status
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.time.LocalDate

/** The five ways to add a test; shared by the "Добави" sheet and the empty home screen. */
class AddActions(val slip: () -> Unit, val result: () -> Unit, val pdf: () -> Unit, val gallery: () -> Unit, val manual: () -> Unit)

val LocalAdd = staticCompositionLocalOf<AddActions> { error("AddActions not provided") }

@Composable
fun rememberAddActions(): AddActions {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var forSlip by remember { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = photoUri
        if (ok && u != null) Ui.readFile(ctx, scope, u, "image/jpeg", slip = forSlip) else Ui.appendPage = false
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { list ->
        if (list.isEmpty()) Ui.appendPage = false
        else if (forSlip) Ui.readFile(ctx, scope, list[0], "image/*", slip = true)
        else Ui.readFiles(ctx, scope, list)
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) Ui.readFile(ctx, scope, u, "application/pdf")
    }

    fun shoot(slip: Boolean) {
        forSlip = slip
        Ui.sheet = false
        val dir = File(ctx.cacheDir, "photo").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "p${System.currentTimeMillis()}.jpg")
        val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        photoUri = u
        runCatching { camera.launch(u) }.onFailure { Ui.toast = "Няма приложение за камера" }
    }

    return remember {
        AddActions(
            slip = { shoot(true) },
            result = { shoot(false) },
            pdf = { Ui.sheet = false; runCatching { pdf.launch(arrayOf("application/pdf")) } },
            gallery = { forSlip = false; Ui.sheet = false; runCatching { gallery.launch("image/*") } },
            manual = { Ui.sheet = false; Ui.go(Screen.Slip(SlipLogin(null, "", ""))) }
        )
    }
}

/** The sheet behind the red "Добави" button. */
@Composable
fun AddSheet(visible: Boolean, onClose: () -> Unit) {
    val a = LocalAdd.current
    SheetFrame(visible, onClose) {
        T("Добави изследване", 22.sp, 900, C.ink, Modifier.padding(bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AddOption(Ico.SLIP, "Снимай картончето", "Влизам в сайта на лабораторията и взимам резултатите", 0) { a.slip() }
            AddOption(Ico.CAMERA, "Снимай резултата", "Хартиеният лист — още страници добавяш после", 1) { a.result() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallOption(Ico.FILE, "PDF файл", Modifier.weight(1f)) { a.pdf() }
                SmallOption(Ico.IMAGE, "Снимки от галерията", Modifier.weight(1f)) { a.gallery() }
            }
            SmallOption(Ico.GLOBE, "Влез ръчно в сайта на лабораторията", Modifier.fillMaxWidth()) { a.manual() }
        }
    }
}

@Composable
private fun SmallOption(d: String, title: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.height(56.dp).soft(shape).clip(shape).background(C.card).tap(scaleTo = 0.97f, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(d, C.blueText, 20.dp)
        T(title, 14.sp, 700, C.ink, maxLines = 2, line = 17.sp)
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, secret: Boolean = false, keyboard: KeyboardType = KeyboardType.Text) {
    var show by remember { mutableStateOf(false) }
    Column {
        T(label, 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(C.card).border(2.dp, C.line, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value, onChange, Modifier.weight(1f), singleLine = true,
                textStyle = TextStyle(fontFamily = Golos, fontWeight = FontWeight(700), fontSize = 17.sp, color = C.ink),
                cursorBrush = SolidColor(C.sky),
                visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard)
            )
            if (secret) T(if (show) "Скрий" else "Покажи", 13.sp, 700, C.blueText, Modifier.tap { show = !show })
        }
    }
}

@Composable
fun LabChips(selected: String?, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Store.labs.forEach { l -> Pill(l, l == selected, { onPick(l) }) }
    }
}

/** What the slip says: lab, user and password. The user checks it, then we open the lab's site. */
@Composable
fun SlipScreen(login: SlipLogin, slipId: String?) {
    val slipScope = androidx.compose.runtime.rememberCoroutineScope()
    val slipCtx = LocalContext.current
    var lab by remember { mutableStateOf(login.lab) }
    var user by remember { mutableStateOf(login.user) }
    var pass by remember { mutableStateOf(login.pass) }
    val read = login.user.isNotEmpty() || login.pass.isNotEmpty()
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop("Картончето", if (read) "Провери дали съм прочел правилно" else "Попълни данните от талона", Ico.SLIP)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    T("Лаборатория", 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
                    LabChips(lab) { lab = it }
                }
                Field("Потребител / номер", user, { user = it.trim() })
                Field("Парола", pass, { pass = it.trim() }, secret = true)
                T("Данните остават само на този телефон.", 13.sp, 500, C.muted)
                if (lab != null && bg.anastasov.izsledvaniya.data.GLab.handles(login.url ?: Labs.portal(lab!!)) && user.isNotBlank() && pass.isNotBlank())
                    Pill("Всички резултати от тази лаборатория", false, {
                        val id = slipId ?: Store.id()
                        Store.addSlip(Slip(id, Store.current.value, lab!!, user, pass, System.currentTimeMillis(), null))
                        Ui.go(Screen.LabHistory(id))
                    })
            }
        }
        BigButton("Вземи резултатите", Ico.DOWN, onClick = {
            val l = lab ?: return@BigButton
            val id = slipId ?: Store.id()
            Store.addSlip(Slip(id, Store.current.value, l, user, pass, System.currentTimeMillis(), null))
            val portal = login.url ?: Labs.portal(l)
            // GLab labs (Рамус…): straight from the lab's service, no website.
            if (bg.anastasov.izsledvaniya.data.GLab.handles(portal)) slipScope.launch {
                Ui.busy = "Влизам в $l…"
                val res = runCatching { bg.anastasov.izsledvaniya.data.GLab.fetch(portal, user, pass) }
                res.onSuccess { (pdfs, ref) ->
                    Ui.busy = "Чета резултата от ${dateBg(ref.date)}…"
                    val text = bg.anastasov.izsledvaniya.data.GLab.text(slipCtx, pdfs)
                    bg.anastasov.izsledvaniya.data.Store.glabDone += "$l:${ref.id}"
                    Ui.busy = null
                    Ui.openText(text, "Сайт", id, l)
                }.onFailure { e ->
                    Ui.busy = null
                    if (e is bg.anastasov.izsledvaniya.data.GLab.Fail && e.badLogin) { Store.markSlip(id, true); Ui.toast = "${e.message} — провери потребителя и паролата" }
                    else if (e is bg.anastasov.izsledvaniya.data.GLab.Fail && e.blocked) Ui.toast = e.message ?: ""
                    else { Ui.toast = (e.message ?: "Не стана") + " — отварям сайта"; Ui.go(Screen.Browser(l, user, pass, id, login.url)) }
                }
            } else Ui.go(Screen.Browser(l, user, pass, id, login.url))
        }, modifier = Modifier.navigationBarsPadding().padding(20.dp), enabled = lab != null)
    }
}

/** The lab's own website inside the app: we fill the login and take the results from the page or its PDF. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(lab: String, user: String, pass: String, slipId: String?, startUrl: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var title by remember { mutableStateOf(lab) }
    var progress by remember { mutableStateOf(0) }
    var noForm by remember { mutableStateOf(false) }
    val errors = remember { mutableStateListOf<String>() }
    var diag by remember { mutableStateOf<String?>(null) }
    // Everything the site does is recorded, so it can be sent for checking.
    remember { bg.anastasov.izsledvaniya.data.Diag.start(lab, user, pass); 0 }
    var events by remember { mutableStateOf(0) }
    var gotPdf by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var autoText by remember { mutableStateOf(false) }
    fun sendRecord() {
        val w = web ?: return
        w.evaluateJavascript(bg.anastasov.izsledvaniya.data.Diag.snapshot) { snap ->
            bg.anastasov.izsledvaniya.data.Diag.add("СНИМКА НА СТРАНИЦАТА", runCatching { JSONArray("[$snap]").getString(0) }.getOrDefault(snap))
            bg.anastasov.izsledvaniya.data.Diag.add("ГРЕШКИ", errors.joinToString(" | "))
            w.evaluateJavascript(bg.anastasov.izsledvaniya.data.Diag.scanCode, null)
            // Give the code scan a moment to report.
            w.postDelayed({ bg.anastasov.izsledvaniya.data.Diag.share(ctx) }, 2500)
        }
    }
    fun diagnose() {
        web?.evaluateJavascript(
            "(function(){var i=document.querySelectorAll('input').length;var t=(document.body&&document.body.innerText||'').trim().length;" +
            "var f=[].slice.call(document.querySelectorAll('iframe')).map(function(x){return (x.src||'').split('?')[0];}).join(' ');" +
            "var h=document.body?document.body.innerHTML.length:0;return 'полета '+i+' · текст '+t+' · html '+h+(f?' · рамки '+f:'');})()"
        ) { r -> diag = r.trim('"') + "\n" + (web?.url ?: "") + (if (errors.isEmpty()) "\nбез грешки" else "\n" + errors.joinToString("\n")) }
    }

    fun openOutside() {
        val url = web?.url ?: Labs.portal(lab)
        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    fun fill() { web?.evaluateJavascript(Labs.fillScript(user, pass), null) }
    fun readPdf(bytes: ByteArray) {
        scope.launch {
            Ui.busy = "Чета PDF-а…"
            val text = Reader.pdfText(ctx) { Labs.stream(bytes) }
            Ui.busy = null
            Ui.openText(text, "Сайт", slipId, lab)
        }
    }
    fun takeText() {
        web?.evaluateJavascript(Labs.textScript) { res ->
            val text = runCatching { JSONArray("[$res]").getString(0) }.getOrDefault("")
            Ui.openText(text, "Сайт", slipId, lab)
        }
    }
    // A shown PDF wins over the page text: the page often draws the results as pictures.
    fun take() {
        web?.evaluateJavascript(Labs.embeddedPdfScript) { res ->
            if (res.contains("PDF")) Ui.busy = "Свалям резултата…" else takeText()
        }
    }
    val bridge = remember {
        object {
            @android.webkit.JavascriptInterface
            fun file(b64: String) {
                val bytes = runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull()
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Ui.busy = null
                    if (bytes != null && Labs.isPdf(bytes)) readPdf(bytes)
                    else if (bytes != null && bytes.isNotEmpty()) Ui.openText(String(bytes), "Сайт", slipId, lab)
                    else takeText()
                }
            }
            @android.webkit.JavascriptInterface
            fun pdf(b64: String) {
                val bytes = runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull() ?: return
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    // The first result PDF of this visit is read on its own; more need the button.
                    if (!gotPdf && Labs.isPdf(bytes)) { gotPdf = true; Ui.busy = null; readPdf(bytes) }
                }
            }
            @android.webkit.JavascriptInterface
            fun log(json: String) {
                bg.anastasov.izsledvaniya.data.Diag.add("JS", json)
                android.os.Handler(android.os.Looper.getMainLooper()).post { events = bg.anastasov.izsledvaniya.data.Diag.count() }
            }
            @android.webkit.JavascriptInterface
            fun fail(msg: String) {
                android.os.Handler(android.os.Looper.getMainLooper()).post { Ui.busy = null; takeText() }
            }
        }
    }

    DisposableEffect(Unit) { onDispose { web?.destroy() } }

    Column(Modifier.fillMaxSize().background(C.paper)) {
        Row(
            Modifier.fillMaxWidth().background(C.sky).statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RoundButton(Ico.BACK, "Назад", { if (web?.canGoBack() == true) web?.goBack() else Ui.back() })
            Column(Modifier.weight(1f)) {
                T(lab, 18.sp, 900, C.ink)
                T(if (loading) "Зареждам…" else title, 12.sp, 500, C.ink, maxLines = 1)
            }
            RoundButton(Ico.KEY, "Попълни", { fill(); Ui.toast = "Попълних потребителя и паролата" })
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(C.sky)) {
            if (loading) Box(Modifier.fillMaxWidth(progress / 100f).height(3.dp).background(C.ink))
        }
        AndroidView(
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = false
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.databaseEnabled = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    // Some lab sites refuse the WebView's own user agent; present the normal Chrome one.
                    settings.userAgentString = settings.userAgentString.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+ "), "")
                    android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onProgressChanged(view: WebView, p: Int) { progress = p }
                        override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                            if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR || m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.WARNING)
                                bg.anastasov.izsledvaniya.data.Diag.add("КОНЗОЛА", m.messageLevel().name + " " + m.message() + " @" + m.sourceId() + ":" + m.lineNumber())
                            if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                                errors += m.message().take(160); if (errors.size > 6) errors.removeAt(0)
                            }
                            return true
                        }
                    }
                    android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, req: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                            bg.anastasov.izsledvaniya.data.Diag.add("ЗАЯВКА", req.method + " " + req.url + (if (req.isForMainFrame) " (страница)" else "") + " accept=" + (req.requestHeaders["Accept"] ?: ""))
                            return null
                        }
                        override fun onReceivedHttpError(view: WebView, req: android.webkit.WebResourceRequest, resp: android.webkit.WebResourceResponse) {
                            bg.anastasov.izsledvaniya.data.Diag.add("HTTP ГРЕШКА", "${resp.statusCode} ${req.url}")
                        }
                        override fun onReceivedError(view: WebView, req: android.webkit.WebResourceRequest, err: android.webkit.WebResourceError) {
                            bg.anastasov.izsledvaniya.data.Diag.add("ГРЕШКА", "${err.errorCode} ${err.description} ${req.url}")
                        }
                        override fun onPageFinished(view: WebView, url: String) {
                            bg.anastasov.izsledvaniya.data.Diag.add("ЗАРЕДЕНА", url)
                            view.evaluateJavascript(bg.anastasov.izsledvaniya.data.Diag.hook, null)
                            // After the login the list appears without a new page: keep looking for "Виж резултат" for a while.
                            fun tryPress(n: Int) {
                                if (n <= 0 || pressed || gotPdf) return
                                view.evaluateJavascript(bg.anastasov.izsledvaniya.data.Diag.pressView) { r ->
                                    if ((r.trim('"').toIntOrNull() ?: 0) > 0) {
                                        pressed = true; Ui.busy = "Взимам резултата…"
                                        bg.anastasov.izsledvaniya.data.Diag.add("АВТОМАТИЧНО", "натиснах „Виж резултат“")
                                        view.postDelayed({ if (!gotPdf) Ui.busy = null }, 15000)
                                    } else view.postDelayed({ tryPress(n - 1) }, 1500)
                                }
                            }
                            tryPress(20)
                            // Цибалаб (iLab): after the login there is only a menu — go on to the results.
                            if (url.contains("mdlcibalab") && url.contains("PatHome.aspx", ignoreCase = true)) {
                                bg.anastasov.izsledvaniya.data.Diag.add("АВТОМАТИЧНО", "отивам на PatResult.aspx")
                                view.loadUrl(url.substringBefore("PatHome") + "PatResult.aspx")
                                return
                            }
                            // Any page that already shows a table of results is read on its own.
                            view.postDelayed({
                                if (!gotPdf && !autoText) view.evaluateJavascript(Labs.textScript) { res ->
                                    val text = runCatching { JSONArray("[$res]").getString(0) }.getOrDefault("")
                                    val n = Parser.parse(text).readings.size
                                    bg.anastasov.izsledvaniya.data.Diag.add("ТЕКСТ", "$n показателя на ${view.url}")
                                    if (n >= 5 && !gotPdf && !autoText) { autoText = true; Ui.openText(text, "Сайт", slipId, lab) }
                                }
                            }, 4000)
                            loading = false
                            title = view.title ?: url
                            view.evaluateJavascript(Labs.fillScript(user, pass, submit = true), null)
                            // Single-page sites draw the form a moment later.
                            view.postDelayed({ view.evaluateJavascript(Labs.fillScript(user, pass, submit = true), null) }, 1200)
                            view.postDelayed({ view.evaluateJavascript(Labs.fillScript(user, pass, submit = true), null) }, 3500)
                            // No fields and no text after a while: the site does not draw inside the app.
                            view.postDelayed({
                                view.evaluateJavascript("(function(){var t=(document.body&&document.body.innerText||'').trim().length;return document.querySelectorAll('input').length+':'+t;})()") { r ->
                                    val parts = r.trim('"').split(':')
                                    noForm = (parts.getOrNull(0)?.toIntOrNull() ?: 0) == 0 && (parts.getOrNull(1)?.toIntOrNull() ?: 0) < 200
                                    if (noForm) diagnose()
                                }
                            }, 8000)
                        }
                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                            loading = true
                            bg.anastasov.izsledvaniya.data.Diag.add("ОТВАРЯ", url)
                            view.evaluateJavascript(bg.anastasov.izsledvaniya.data.Diag.hook, null)
                        }
                    }
                    addJavascriptInterface(bridge, "IzsBridge")
                    // Hook the requests before the site's own code runs, in every frame.
                    if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT))
                        runCatching { androidx.webkit.WebViewCompat.addDocumentStartJavaScript(this, bg.anastasov.izsledvaniya.data.Diag.hook, setOf("*")) }
                    setDownloadListener { url, ua, cd, mime, len ->
                        bg.anastasov.izsledvaniya.data.Diag.add("СВАЛЯНЕ", "$mime $len $cd ${url.take(300)}")
                        if (url.startsWith("blob:") || url.startsWith("data:")) {
                            Ui.busy = "Свалям резултата…"
                            evaluateJavascript(Labs.fetchScript(url), null)
                            return@setDownloadListener
                        }
                        scope.launch {
                            Ui.busy = "Свалям резултата…"
                            val bytes = Labs.download(url, ua)
                            if (bytes == null) { Ui.busy = null; Ui.toast = "Не успях да сваля файла"; return@launch }
                            Ui.busy = "Чета PDF-а…"
                            val text = if (Labs.isPdf(bytes) || mime.contains("pdf")) Reader.pdfText(ctx) { Labs.stream(bytes) } else String(bytes)
                            Ui.busy = null
                            Ui.openText(text, "Сайт", slipId, lab)
                        }
                    }
                    // Every slip starts clean: no cookies or saved login from the previous one.
                    android.webkit.WebStorage.getInstance().deleteAllData()
                    clearFormData()
                    val first = startUrl ?: Labs.portal(lab)
                    android.webkit.CookieManager.getInstance().removeAllCookies { loadUrl(first) }
                    web = this
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        Column(Modifier.fillMaxWidth().background(C.card).navigationBarsPadding().padding(16.dp)) {
            if (noForm) {
                Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(C.redSoft).padding(12.dp)) {
                    T("Сайтът не се показва тук.", 14.sp, 700, C.redText)
                    T("Отвори го в Chrome, натисни „Изтегли PDF“ и после „Сподели“ → Изследвания. Резултатът влиза сам.", 13.sp, 500, C.ink, line = 18.sp)

                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Отвори в Chrome", true, { openOutside() })
                        Pill("Опитай пак по друг начин", false, {
                            // Some sites draw nothing with the GPU inside an app; draw them in software instead.
                            web?.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null); noForm = false; diag = null; web?.reload()
                        })
                    }
                }
            } else Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                T("Влез, отвори резултата и натисни „Вземи резултата“.", 13.sp, 500, C.muted, Modifier.weight(1f), line = 18.sp)
                T("Празно е?", 13.sp, 700, C.blueText, Modifier.tap { noForm = true; diagnose() })
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(C.blueSoft).tap(scaleTo = 0.98f) { sendRecord() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(C.red))
                T("  Записвам · $events събития", 13.sp, 700, C.ink, Modifier.weight(1f))
                T("Изпрати ми, за да го поправя", 13.sp, 900, C.blueText)
            }
            diag?.let { T(it, 11.sp, 500, C.muted, Modifier.padding(bottom = 8.dp), line = 15.sp) }
            BigButton("Вземи резултата", Ico.CHECK, onClick = { take() })
        }
    }
}

private class Row4(id: String, val orig: bg.anastasov.izsledvaniya.data.Reading) {
    var markerId by mutableStateOf(id)
    val unit = orig.unit; val lo = orig.lo; val hi = orig.hi
    var value by mutableStateOf(orig.text ?: bg.anastasov.izsledvaniya.data.Num.exact(orig.value))

    /** The reading as edited: a changed number is a number; word results stay words. */
    fun toReading(): bg.anastasov.izsledvaniya.data.Reading? = raw()?.copy(markerId = markerId)

    private fun raw(): bg.anastasov.izsledvaniya.data.Reading? {
        if (orig.text != null && value == orig.text) return orig
        val v = value.replace(',', '.').trim().toDoubleOrNull()
        return when {
            v != null -> orig.copy(value = v, text = null)
            orig.text != null && value.isNotBlank() -> orig.copy(text = value.trim())
            else -> null
        }
    }
}

/** What was read, before it is saved: the user can fix a value or drop a wrong line. */
@Composable
fun ReviewScreen(d: Draft) {
    val ctxR = LocalContext.current
    val rows = remember(d) { mutableStateListOf<Row4>().apply { d.readings.forEach { add(Row4(it.markerId, it)) } } }
    // The date comes from the result itself (sample date), never from the photo or today.
    var date by remember(d) { mutableStateOf(d.date?.let { dateBg(it) } ?: "") }
    var lab by remember(d) { mutableStateOf(d.lab) }
    val editing = d.editId?.let { id -> Store.tests.firstOrNull { it.id == id } }
    var pid by remember(d) { mutableStateOf(editing?.profileId ?: Store.current.value) }
    var cond by remember(d) { mutableStateOf(editing?.cond ?: listOf<String>()) }
    var cycle by remember(d) { mutableStateOf(editing?.cycleDay?.toString() ?: "") }
    val add = LocalAdd.current
    androidx.compose.runtime.LaunchedEffect(Ui.pageAdd) {
        val p = Ui.pageAdd ?: return@LaunchedEffect
        Ui.pageAdd = null
        var n = 0
        p.readings.forEach { r -> if (rows.none { it.markerId == r.markerId }) { rows.add(Row4(r.markerId, r)); n++ } }
        if (date.isBlank()) p.date?.let { date = dateBg(it) }
        if (lab == null) lab = p.lab
        Ui.toast = if (n == 0) "Тези показатели вече ги имаше" else "Добавих още $n показателя"
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTop(if (editing != null) "Редакция" else "Провери", if (editing != null) "${rows.size} показателя · поправи каквото трябва" else "Намерих ${rows.size} показателя · ${d.source}", Ico.CHECK)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Field("Дата на изследването", date, { date = it }, keyboard = KeyboardType.Number)
                if (parseDate(date) == null) T(
                    if (date.isBlank()) "Не намерих дата в резултата — напиши я, например 17.06.2025" else "Напиши датата като 17.06.2025",
                    13.sp, 700, C.redText
                )
                Column {
                    T("Лаборатория", 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
                    LabChips(lab) { lab = it }
                }
                if (Store.profiles.size > 1) Column {
                    T("Чие е изследването", 13.sp, 700, C.muted, Modifier.padding(bottom = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Store.profiles.forEach { p -> Pill(p.name, p.id == pid, { pid = p.id }) }
                    }
                }
                val shot = remember(d) { if (editing == null) Ui.shot else null }
                if (shot != null) T("Под всяка стойност е редът от снимката – сравни ги.", 12.sp, 500, C.muted)
                rows.forEachIndexed { i, r ->
                    Column(Modifier.appear(i)) {
                        if (shot != null) PhotoStrip(shot, r.orig)
                        ReviewRow(r, Modifier) { rows.remove(r) }
                    }
                }
                // A marker the reading missed (or a value from somewhere else): pick it and type the value.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(2.dp, C.line, RoundedCornerShape(18.dp)).tap(scaleTo = 0.98f) {
                        Ui.pick = "нов показател" to { id ->
                            if (rows.any { it.markerId == id }) Ui.toast = "Този показател вече е в списъка"
                            else {
                                val m = Markers.byId[id]
                                rows += Row4(id, bg.anastasov.izsledvaniya.data.Reading(id, 0.0, m?.unit ?: "", m?.refLo, m?.refHi, "ръчно")).apply { value = "" }
                                Ui.toast = "Напиши стойността"
                            }
                        }
                    }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                ) { Icon(Ico.PLUS, C.blueText, 18.dp); T("  Добави показател", 15.sp, 700, C.blueText) }
                Column {
                    T("Денят на изследването", 15.sp, 700, C.ink, Modifier.padding(top = 6.dp))
                    T("Отбележи, ако нещо е било различно — ще ти казвам кои стойности може да са от това.", 13.sp, 500, C.muted, Modifier.padding(bottom = 8.dp), line = 18.sp)
                    ConditionChips(cond, cycle, { k -> cond = if (k in cond) cond - k else cond + k }, { cycle = it })
                }
                if (d.source != "Сайт") {
                    T("Резултатът е на няколко страници?", 15.sp, 700, C.ink, Modifier.padding(top = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmallOption(Ico.CAMERA, "Снимай още страница", Modifier.weight(1f)) { Ui.appendPage = true; add.result() }
                        SmallOption(Ico.IMAGE, "От галерията", Modifier.weight(1f)) { Ui.appendPage = true; add.gallery() }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        val parsedDate = parseDate(date)
        // Вече го има ли (напр. свалено от сайта, а сега и от снимка)?
        val dup = if (editing != null || parsedDate == null) null else Store.findDup(pid, parsedDate, rows.mapNotNull { it.toReading() })
        if (dup != null) Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.blueSoft).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            T("Това изследване вече го има", 15.sp, 700, C.ink)
            T("${dateBg(dup.date)} · ${dup.lab} · ${sourceOf(dup.source).second.lowercase()}. Слей ги – ще добавя само показателите, които липсват там.", 13.sp, 500, C.ink, line = 18.sp)
            Pill("Слей с него", true, {
                val n = Store.mergeInto(dup, rows.mapNotNull { it.toReading() })
                Store.current.value = pid
                Ui.home(); Ui.go(Screen.Test(dup.id))
                Ui.toast = if (n == 0) "Всичко вече го имаше – нищо не е дублирано" else "Добавих $n показателя към него"
            })
        }
        BigButton(if (editing != null) "Запази промените" else if (dup != null) "Запази отделно" else "Запази ${rows.size} показателя", Ico.CHECK, onClick = {
            val readings = rows.mapNotNull { it.toReading() }
            if (editing != null) {
                Store.updateTest(editing.copy(profileId = pid, date = parsedDate ?: editing.date, lab = lab ?: editing.lab, readings = readings.distinctBy { it.markerId },
                    cond = cond, cycleDay = if ("period" in cond) cycle.toIntOrNull() else null))
                Store.current.value = pid
                Ui.back(); Ui.toast = "Запазено"
                return@BigButton
            }
            val t = LabTest(Store.id(), pid, parsedDate ?: LocalDate.now().toString(), lab ?: "Друга", d.source, readings.distinctBy { it.markerId }, System.currentTimeMillis(),
                cond = cond, cycleDay = if ("period" in cond) cycle.toIntOrNull() else null)
            Store.addTest(t)
            // Something got worse: say it right away, also in the notification shade.
            (if (bg.anastasov.izsledvaniya.data.Recent.news(t.date)) bg.anastasov.izsledvaniya.data.Alerts.forTest(t) else emptyList()).takeIf { it.isNotEmpty() }?.let { al ->
                runCatching {
                    bg.anastasov.izsledvaniya.data.Reminders.notify(ctxR, t.id.hashCode(), (if (bg.anastasov.izsledvaniya.data.Critical.fresh(t.date) && bg.anastasov.izsledvaniya.data.Critical.of(t).isNotEmpty()) "Обади се на лекар днес" else "Внимание при изследването от ${dateBg(t.date)}"),
                        al.take(4).joinToString("\n") { it.second } + if (al.size > 4) "\n…и още ${al.size - 4}" else "")
                }
            }
            d.slipId?.let { sid -> Store.slips.firstOrNull { it.id == sid }?.let { Store.addSlip(it.copy(testId = t.id, profileId = pid)) } }
            Store.current.value = pid
            Ui.home()
            Ui.go(Screen.Test(t.id))
            Ui.toast = "Запазих ${readings.size} показателя"
        }, modifier = Modifier.navigationBarsPadding().padding(20.dp), enabled = rows.isNotEmpty() && parsedDate != null)
    }
}

fun parseDate(s: String): String? {
    val m = Regex("(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})").find(s.trim()) ?: return null
    val (d, mo, y) = m.destructured
    return runCatching { LocalDate.of(y.toInt(), mo.toInt(), d.toInt()).toString() }.getOrNull()
}

/** Редът от снимката, от който е прочетена стойността – за бърза проверка. */
@Composable
private fun PhotoStrip(shot: Pair<android.graphics.Bitmap, List<bg.anastasov.izsledvaniya.data.Word>>, r: bg.anastasov.izsledvaniya.data.Reading) {
    val img = remember(r) {
        val (bmp, words) = shot
        fun n(s: String) = s.lowercase().replace(',', '.').trim()
        val name = r.raw.split(Regex("[\\s(]+")).firstOrNull { it.length >= 3 }?.let { n(it) }
        val value = n(bg.anastasov.izsledvaniya.data.Num.exact(r.value))
        val w = (if (name != null) words.firstOrNull { n(it.text).startsWith(name.take(6)) } else null)
            ?: words.firstOrNull { n(it.text) == value }
        w?.let {
            val h = (it.bottom - it.top).coerceAtLeast(12)
            val top = (it.top - h * 0.6).toInt().coerceIn(0, bmp.height - 1)
            val bot = (it.bottom + h * 0.6).toInt().coerceIn(top + 1, bmp.height)
            runCatching { android.graphics.Bitmap.createBitmap(bmp, 0, top, bmp.width, bot - top).asImageBitmap() }.getOrNull()
        }
    } ?: return
    androidx.compose.foundation.Image(
        img, "Редът от снимката",
        Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, C.line, RoundedCornerShape(10.dp)),
        contentScale = androidx.compose.ui.layout.ContentScale.FillWidth
    )
}

@Composable
private fun ReviewRow(r: Row4, modifier: Modifier, onDelete: () -> Unit) {
    val st = r.toReading()?.status() ?: Status.UNKNOWN
    val bad = st == Status.LOW || st == Status.HIGH
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            T(Markers.nameOf(r.markerId), 15.sp, 700, C.ink, maxLines = 1)
            if (Markers.isCustom(r.markerId)) T("Не го познавам · натисни „Какво е?“", 12.sp, 700, C.blueText, maxLines = 1,
                modifier = Modifier.tap {
                    val custom = r.markerId
                    Ui.pick = Markers.nameOf(custom) to { real -> Store.learn(custom, real); r.markerId = real; Ui.toast = "Запомних. Ако е грешка – Настройки → За напреднали" }
                })
            val range = when {
                r.lo != null && r.hi != null -> "норма ${fmt(r.lo)}–${fmt(r.hi)}"
                r.hi != null -> "норма до ${fmt(r.hi)}"
                r.lo != null -> "норма над ${fmt(r.lo)}"
                else -> "без норма"
            }
            T("$range ${r.unit}", 12.sp, 500, C.muted, maxLines = 1)
        }
        Box(Modifier.width(84.dp).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (bad) C.redSoft else C.blueSoft).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterEnd) {
            BasicTextField(
                r.value, { r.value = it }, singleLine = true,
                textStyle = TextStyle(fontFamily = Golos, fontWeight = FontWeight(900), fontSize = 18.sp, color = if (bad) C.redText else C.blueText, textAlign = androidx.compose.ui.text.style.TextAlign.End),
                cursorBrush = SolidColor(C.sky), keyboardOptions = KeyboardOptions(keyboardType = if (r.orig.text != null) KeyboardType.Text else KeyboardType.Decimal)
            )
        }
        Box(Modifier.size(40.dp).clip(CircleShape).tap(onClick = onDelete), contentAlignment = Alignment.Center) { Icon(Ico.CLOSE, C.muted, 18.dp) }
    }
}

