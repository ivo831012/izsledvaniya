package bg.anastasov.izsledvaniya.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Markers
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.status
import androidx.compose.runtime.rememberCoroutineScope

/** Fades and lifts content in, one after another by [index]. */
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(320, delayMillis = 40 * index.coerceAtMost(12), easing = FastOutSlowInEasing)) }
    return this.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 24f }
}

@Composable
fun Pill(text: String, filled: Boolean, onClick: () -> Unit, dark: Boolean = true) {
    val fg = if (filled) C.paper else C.ink
    Box(
        Modifier.height(40.dp).clip(CircleShape)
            .then(if (filled) Modifier.background(C.ink) else Modifier.border(2.dp, C.ink, CircleShape))
            .tap(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) { T(text, 14.sp, 700, fg) }
}

@Composable
fun RoundButton(d: String, label: String, onClick: () -> Unit, bg: Color = C.card, fg: Color = C.ink) {
    Box(
        Modifier.size(44.dp).soft(CircleShape).clip(CircleShape).background(bg).tap(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(d, fg, 20.dp, 2.4f) }
}

/** Title row for inner screens: back button, optional icon tile, big title and a subtitle. */
@Composable
fun ScreenTop(title: String, sub: String, iconD: String? = null, bad: Boolean = false, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundButton(Ico.BACK, "Назад", { Ui.back() })
            if (iconD != null) IconTile(iconD, bad, 44.dp)
            Spacer(Modifier.weight(1f))
            action?.invoke()
        }
        T(title, 40.sp, 900, C.ink, Modifier.padding(top = 16.dp), line = 44.sp, spacing = (-1).sp)
        T(sub, 15.sp, 500, C.muted, Modifier.padding(top = 2.dp, bottom = 16.dp))
    }
}

@Composable
fun IconTile(d: String, bad: Boolean, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(if (bad) C.redSoft else C.blueSoft),
        contentAlignment = Alignment.Center
    ) { Icon(d, if (bad) C.redText else C.blueText, 22.dp) }
}

/** The white card with a marker, its value and where it sits on the lab's range. */
@Composable
fun RangeCard(r: Reading, modifier: Modifier = Modifier, caption: String? = null, onClick: (() -> Unit)? = null) {
    val st = r.status()
    val col = if (st == Status.LOW || st == Status.HIGH) C.redText else C.blueText
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card)
            .then(if (onClick != null) Modifier.tap(scaleTo = 0.98f, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            T(Markers.nameOf(r.markerId), 16.sp, 700, C.ink, Modifier.weight(1f), maxLines = 1)
            T(r.text ?: fmt(r.value), 20.sp, 900, col)
            if (r.unit.isNotEmpty()) T(" " + r.unit, 12.sp, 500, C.muted, Modifier.padding(bottom = 2.dp))
        }
        if (caption != null) T(caption, 12.sp, 600, C.muted, Modifier.padding(top = 2.dp), maxLines = 1)
        if (r.lo != null || r.hi != null) RangeBar(r, col, Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            T(r.lo?.let { fmt(it) } ?: "", 12.sp, 500, C.muted)
            T(statusWord(st), 12.sp, 500, C.muted, Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center)
            T(r.hi?.let { fmt(it) } ?: "", 12.sp, 500, C.muted)
        }
    }
}

fun statusWord(s: Status) = when (s) { Status.LOW -> "Ниско"; Status.HIGH -> "Високо"; Status.OK -> "В норма"; Status.UNKNOWN -> "Без норма" }

/** Where the value falls: the lab's normal zone is the light band in the middle. */
fun barGeometry(r: Reading): Triple<Float, Float, Float> {
    val lo = r.lo; val hi = r.hi
    val zl: Float; val zw: Float; val pos: Float
    when {
        lo != null && hi != null && hi > lo -> {
            zl = 0.2f; zw = 0.6f
            pos = (0.2f + ((r.value - lo) / (hi - lo)).toFloat() * 0.6f)
        }
        hi != null -> { zl = 0f; zw = 0.62f; pos = ((r.value / hi).toFloat() * 0.62f) }
        lo != null -> { zl = 0.38f; zw = 0.62f; pos = (0.38f + ((r.value - lo) / (lo.coerceAtLeast(1e-6))).toFloat() * 0.62f) }
        else -> { zl = 0f; zw = 0f; pos = 0.5f }
    }
    return Triple(zl, zw, pos.coerceIn(0.03f, 0.97f))
}

@Composable
fun RangeBar(r: Reading, dot: Color, modifier: Modifier = Modifier) {
    val (zl, zw, pos) = barGeometry(r)
    val a = remember(r) { Animatable(0f) }
    LaunchedEffect(r) { a.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 120f)) }
    BoxWithConstraints(modifier.fillMaxWidth().height(18.dp)) {
        val w = maxWidth
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(10.dp).clip(CircleShape).background(C.line))
        if (zw > 0f) Box(Modifier.align(Alignment.CenterStart).offset(x = w * zl).width(w * zw).height(10.dp).clip(CircleShape).background(C.zone))
        val x = w * (0.5f + (pos - 0.5f) * a.value)
        Box(
            Modifier.offset(x = x - 9.dp).size(18.dp).clip(CircleShape).background(C.card).padding(3.dp).clip(CircleShape).background(dot)
        )
    }
}

/** The bottom menu: Резултати · Аптечка · ＋ · Инструменти · Семейство. */
@Composable
fun BottomBar(active: String) {
    Column(Modifier.fillMaxWidth().background(C.card)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabButton(Ico.HOME, "Начало", active == "home" || active == "results", Modifier.weight(1f)) { Ui.tab(Screen.Home) }
            TabButton(Ico.KIT, "Аптечка", active == "apteka", Modifier.weight(1f)) { Ui.tab(Screen.Apteka) }
            Box(
                Modifier.padding(horizontal = 4.dp).size(54.dp).soft(CircleShape).clip(CircleShape).background(C.red).tap { Ui.sheet = true },
                contentAlignment = Alignment.Center
            ) { Icon(Ico.PLUS, Color.White, 24.dp, 2.8f) }
            TabButton(Ico.TOOLS, "Инструменти", active == "tools", Modifier.weight(1f)) { Ui.tab(Screen.Tools) }
            TabButton(Ico.PEOPLE, "Семейство", active == "family", Modifier.weight(1f)) { Ui.tab(Screen.Family) }
        }
    }
}

@Composable
private fun TabButton(d: String, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val col by androidx.compose.animation.animateColorAsState(if (on) C.blueText else C.muted, label = "tab")
    val bg by androidx.compose.animation.animateColorAsState(if (on) C.blueSoft else Color.Transparent, label = "tabbg")
    Column(
        modifier.height(52.dp).tap(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(48.dp, 28.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(d, col, 21.dp) }
        T(label, 11.sp, 700, col, Modifier.padding(top = 2.dp), maxLines = 1)
    }
}

@Composable
fun BusyOverlay(text: String) {
    val t = rememberInfiniteTransition(label = "busy")
    val ang by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "spin")
    Box(
        Modifier.fillMaxSize().background(C.ink.copy(alpha = 0.55f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).background(C.card).padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Canvas(Modifier.size(44.dp).graphicsLayer { rotationZ = ang }) {
                drawArc(C.line, 0f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx()))
                drawArc(C.sky, 0f, 100f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            }
            T(text, 15.sp, 700, C.ink, Modifier.padding(top = 14.dp))
        }
    }
}

/** "Нова версия" card, as on the other apps. */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val u = Ui.update ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(C.ink).tap(scaleTo = 0.98f) { Ui.installUpdate(ctx, scope) }.padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(C.sky), contentAlignment = Alignment.Center) { Icon(Ico.DOWN, C.ink, 18.dp, 2.4f) }
            Column(Modifier.weight(1f)) {
                T("Нова версия ${u.version}", 15.sp, 700, C.paper)
                val p = Ui.updProgress
                T(if (p != null) "Свалям… ${(p * 100).toInt()}%" else "Докосни, за да обновиш · резултатите остават", 12.sp, 500, C.inkSoft)
            }
        }
        Ui.updProgress?.let { p ->
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(C.paper.copy(alpha = 0.15f))) {
                Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(C.sky))
            }
        }
    }
}

@Composable
fun SheetFrame(visible: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(C.ink.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose))
        }
        AnimatedVisibility(
            visible, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { it }, exit = slideOutVertically(tween(220)) { it }
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(C.paper)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(CircleShape).background(C.line))
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}

@Composable
fun BigButton(text: String, d: String?, onClick: () -> Unit, modifier: Modifier = Modifier, bg: Color = C.red, fg: Color = Color.White, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(if (enabled) bg else C.line)
            .tap(enabled = enabled, scaleTo = 0.97f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (d != null) { Icon(d, if (enabled) fg else C.muted, 20.dp, 2.4f); Spacer(Modifier.width(10.dp)) }
        T(text, 16.sp, 900, if (enabled) fg else C.muted)
    }
}


/** Празен екран, който подсказва следващата стъпка – с бутон, а не само „няма данни“. */
@Composable
fun EmptyNote(icon: String, text: String, button: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.card).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(C.blueSoft), contentAlignment = Alignment.Center) { Icon(icon, C.blueText, 26.dp) }
        T(text, 15.sp, 600, C.ink, Modifier.padding(top = 14.dp, bottom = 16.dp), line = 21.sp, align = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.height(48.dp).clip(CircleShape).background(C.ink).tap(onClick = onClick).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
            T(button, 15.sp, 800, C.paper)
        }
    }
}
