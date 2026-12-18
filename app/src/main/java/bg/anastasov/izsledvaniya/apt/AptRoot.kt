package bg.anastasov.izsledvaniya.apt

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** Аптечката живее заедно с приложението; състоянието ѝ се пази, докато се сменят разделите. */
object Apt {
    private var s: AppState? = null
    fun state(ctx: Context): AppState = s ?: AppState(ctx.applicationContext).also { s = it }

    var lastTab = 0

    /** Раздел, поискан от известие („today“ / „cabinet“). */
    var want by mutableStateOf<String?>(null)
}

/** Разделът „Аптечка“ в долното меню. */
@Composable
fun AptechkaScreen(bottomBar: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val a = remember { Apt.state(ctx) }
    Th.c = if (bg.anastasov.izsledvaniya.ui.Theme.dark) DarkPal else LightPal
    LaunchedEffect(Unit) { a.reload(); Notify.channels(ctx); Notify.schedule(ctx) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); a.tick() } }
    LaunchedEffect(Apt.want) {
        when (Apt.want) {
            "taking" -> { a.tab = Tab.TAKING; a.stack = emptyList() }
            "cabinet" -> { a.tab = Tab.CABINET; a.stack = emptyList() }
            "move" -> { a.tab = if (a.db.meds.isEmpty()) Tab.CABINET else Tab.MORE; a.stack = emptyList() }
        }
        Apt.want = null
    }
    CompositionLocalProvider(LocalApp provides a) { Root(bottomBar) }
}

@Composable
private fun Root(bottomBar: @Composable () -> Unit) {
    val a = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val shotFile = remember { File(File(ctx.cacheDir, "photo").apply { mkdirs() }, "box.jpg") }
    val shotUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", shotFile) }
    var scanning by remember { mutableStateOf(false) }
    // Име от интернет: сигурното става име, а прочетеното от кутията остава в „Може би:“.
    fun named(f: Found, name: String, sure: Boolean): Found =
        if (sure) f.copy(name = name, guesses = Scan.guesses(listOf(name, f.name) + f.guesses), strength = f.strength.ifEmpty { Scan.strength(name) }, kind = f.kind ?: Scan.kindOf(name))
        else f.copy(guesses = Scan.guesses(if (f.name.isBlank()) listOf(name) + f.guesses else listOf(f.name) + f.guesses + name))
    // Непознат баркод → Open Food Facts, после търсачка и българските аптеки. Намереното се помни.
    suspend fun online(f0: Found): Found {
        val f = f0
        if (f.gtin.isEmpty()) return f
        a.db.settings.known[f.gtin]?.let { return named(f, it, true) }
        a.db.meds.firstOrNull { it.gtin == f.gtin }?.let { return named(f, it.name, true) }
        MedInfo.cached(ctx, "gtin:" + f.gtin)?.title?.takeIf { it.isNotBlank() }?.let { return named(f, it, true) }
        try {
            a.busy = "Търся баркода в интернет…"
            MedInfo.byBarcode(f.gtin)?.let { p ->
                val name = listOf(p.brand, p.name).filter { it.isNotBlank() }.distinct().joinToString(" ")
                MedInfo.keep(ctx, "gtin:" + f.gtin, Info(title = name, ingredients = p.ingredients, sources = listOf("Open Food Facts" to p.url)))
                return named(f.copy(kind = f.kind ?: MedKind.SUPP, strength = f.strength.ifEmpty { Scan.strength(p.name + " " + p.quantity) }), name, true)
            }
            a.busy = "Търся в българските аптеки…"
            MedInfo.byWeb(f.gtin)?.let { w ->
                if (w.sure) MedInfo.keep(ctx, "gtin:" + f.gtin, Info(title = w.name, sources = listOf(w.shop to w.url)))
                return named(f, w.name, w.sure)
            }
        } finally {
            a.busy = ""
        }
        return f
    }
    fun openFound(f: Found, id: Long = System.currentTimeMillis()) = a.open(Screen.Edit(draft(a, id, f, ctx), true, f.guesses))
    // Снимка на кутията: текст, срок и баркод от снимката; ако има баркод – търси и по него.
    fun readBox() {
        val id = System.currentTimeMillis()
        a.busy = "Чета кутията…"
        scope.launch {
            var f = Scan.photo(ctx, shotUri, id)
            a.busy = ""
            if (f.gtin.isNotEmpty()) f = online(f)
            a.say(when {
                f.name.isNotBlank() && f.hasExp() -> "Разпознах името и срока"
                f.name.isNotBlank() -> "Разпознах името – срокът не се чете, въведи го"
                f.guesses.isNotEmpty() -> "Избери името от „Може би“ или го напиши"
                f.hasExp() -> "Разпознах срока – напиши името"
                else -> "Не успях да прочета кутията – снимай по-отблизо, на светло"
            })
            openFound(f, id)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) readBox() }
    fun useCode(raw: String) {
        scope.launch {
            var f = Scan.gs1(raw)
            if (f.gtin.isEmpty()) { a.say("Това не е баркод на лекарство – опитай другия код или снимай кутията"); return@launch }
            f = online(f)
            if (f.name.isBlank()) a.say(if (f.guesses.isNotEmpty()) "Не съм сигурен за името – виж „Може би“" else "Не намерих този баркод – напиши името веднъж и ще го помня")
            openFound(f)
        }
    }
    // Резервен път: скенерът на Google (без разрешение за камерата).
    fun googleScan() {
        scope.launch {
            val (raw, err) = Scan.barcodeOrError(ctx)
            if (raw == null) {
                if (err) {
                    a.say("Скенерът не тръгна – снимай кутията, ще прочета баркода от снимката")
                    runCatching { camera.launch(shotUri) }
                }
                return@launch
            }
            useCode(raw)
        }
    }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) scanning = true else googleScan() }
    fun scanBarcode() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) scanning = true
        else camPerm.launch(android.Manifest.permission.CAMERA)
    }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = a.tab,
                    transitionSpec = {
                        val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (fadeIn(tween(260)) + slideInHorizontally(tween(300)) { it / 12 * dir }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(300)) { -it / 12 * dir })
                    },
                    label = "tabs"
                ) { t ->
                    when (t) {
                        Tab.CABINET -> CabinetScreen()
                        Tab.TAKING -> TakingScreen()
                        Tab.MORE -> MoreScreen()
                    }
                }
                if (a.tab == Tab.CABINET && a.db.meds.isNotEmpty()) {
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 18.dp)
                            .press { a.addSheet = true }
                            .shadow(14.dp, CircleShape, ambientColor = C.shadow, spotColor = C.shadow)
                            .height(56.dp).clip(CircleShape).background(C.primary).padding(start = 18.dp, end = 22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Ico(Ic.CAMERA, C.onPrimary, 22.dp, 2.2f)
                        Spacer(Modifier.width(8.dp))
                        T("Лекарство", 15.sp, C.onPrimary, 700)
                    }
                }
            }
            if (a.stack.isEmpty()) bottomBar()
        }

        // екрани над разделите
        AnimatedContent(
            targetState = a.top,
            transitionSpec = { (fadeIn(tween(220)) + slideInHorizontally(tween(300)) { it / 6 }) togetherWith (fadeOut(tween(180))) },
            label = "stack",
            contentKey = { it?.javaClass?.name + (it?.hashCode() ?: 0) }
        ) { s ->
            when (s) {
                is Screen.Detail -> DetailScreen(s.id)
                is Screen.Edit -> EditScreen(s.med, s.isNew, s.guesses)
                is Screen.PlanEdit -> PlanScreen(s.id)
                null -> Box(Modifier.size(0.dp))
            }
        }

        Sheet(a.addSheet, { a.addSheet = false }) {
            T("Добави лекарство", 20.sp, C.ink, 800)
            Spacer(Modifier.height(14.dp))
            AddOption(Ic.CAMERA, "Снимай кутията", "Чета името и срока от снимката") {
                a.addSheet = false
                runCatching { camera.launch(shotUri) }.onFailure { a.say("Няма приложение за камера") }
            }
            Spacer(Modifier.height(10.dp))
            AddOption(Ic.SCAN, "Сканирай баркода", "Търся името в българските аптеки; квадратният код дава и срока") {
                a.addSheet = false; scanBarcode()
            }
            Spacer(Modifier.height(10.dp))
            AddOption(Ic.TYPE, "Напиши ръчно", "Име, срок и колко има") {
                a.addSheet = false
                a.open(Screen.Edit(Med(System.currentTimeMillis(), ""), true))
            }
        }

        if (scanning) ScannerScreen(
            shot = shotFile,
            onCode = { raw -> scanning = false; useCode(raw) },
            onPhoto = { ok -> scanning = false; if (ok) readBox() else runCatching { camera.launch(shotUri) }.onFailure { a.say("Няма приложение за камера") } },
            onType = { scanning = false; a.open(Screen.Edit(Med(System.currentTimeMillis(), ""), true)) },
            onClose = { scanning = false },
            onFail = { scanning = false; googleScan() },
        )

        if (a.busy.isNotEmpty()) {
            Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                Column(Modifier.clip(RoundedCornerShape(22.dp)).background(C.surface).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spinner()
                    Spacer(Modifier.height(14.dp))
                    T(a.busy, 16.sp, C.ink, 700)
                }
            }
        }

        Toast(Modifier.align(Alignment.BottomCenter))

        BackHandler(scanning) { scanning = false }
        BackHandler(a.addSheet) { a.addSheet = false }
        BackHandler(!scanning && !a.addSheet && a.stack.isNotEmpty()) { a.back() }
        BackHandler(!scanning && !a.addSheet && a.stack.isEmpty() && a.tab != Tab.CABINET) { a.tab = Tab.CABINET }
    }
}

private fun draft(a: AppState, id: Long, f: Found, ctx: Context): Med {
    val known = if (f.gtin.isNotEmpty()) a.db.settings.known[f.gtin] else null
    val prev = if (f.gtin.isNotEmpty()) a.db.meds.firstOrNull { it.gtin == f.gtin } else null
    val m = Med(
        id, known ?: f.name, prev?.form ?: Form.TAB, -1, f.expY, f.expM,
        cat = prev?.cat ?: "", gtin = f.gtin, photo = f.photo, owner = prev?.owner ?: "",
        kind = prev?.kind ?: f.kind ?: MedKind.MED, strength = prev?.strength ?: f.strength
    )
    // Ако справочникът го познава като добавка/хомеопатия – слагаме вида сам.
    if (prev == null && f.kind == null) MedInfo.local(ctx, m)?.let { i ->
        return m.copy(kind = when (i.kind) { "supp" -> MedKind.SUPP; "homeo" -> MedKind.HOMEO; else -> MedKind.MED }, cat = if (i.kind == "supp" && m.cat.isEmpty()) "Витамини" else m.cat)
    }
    return m
}

/** Разделите на аптечката – в горната шапка. */
@Composable
fun AptTabs() {
    val a = LocalApp.current
    // Хапчето тръгва от предишния раздел, за да се вижда как се плъзга.
    val from = remember { Apt.lastTab }
    SideEffect { Apt.lastTab = a.tab.ordinal }
    Segmented(Tab.entries.map { it.title }, a.tab.ordinal, Modifier.fillMaxWidth().padding(bottom = 16.dp), from) { i -> a.tab = Tab.entries[i] }
}

@Composable
private fun AddOption(icon: String, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.press(onClick = onClick).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.soft).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Tile(C.onPrimarySoft, C.primarySoft, 48.dp, icon = icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(title, 16.sp, C.ink, 800)
            T(sub, 13.sp, C.mute, 500)
        }
        Ico(Ic.CHEV, C.mute, 18.dp)
    }
}

@Composable
private fun Toast(modifier: Modifier) {
    val a = LocalApp.current
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(a.toast) {
        if (a.toast.isNotEmpty()) { shown = a.toast; delay(2600); a.toast = "" }
    }
    AnimatedVisibility(a.toast.isNotEmpty(), modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Box(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 100.dp)) {
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(C.ink).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico(Ic.CHECK, C.bg, 18.dp, 2.6f)
                Spacer(Modifier.width(10.dp))
                T(shown, 14.sp, C.bg, 700)
            }
        }
    }
}

@Composable
fun Spinner() {
    val inf = rememberInfiniteTransition(label = "sp")
    val r by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing)), label = "spr")
    val col = C.primary; val track = C.soft
    androidx.compose.foundation.Canvas(Modifier.size(40.dp)) {
        val st = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(track, 0f, 360f, false, style = st)
        drawArc(col, r, 90f, false, style = st)
    }
}
