package bg.anastasov.izsledvaniya.apt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Натискане: свива се до 97% с пружина и лека вибрация. */
fun Modifier.press(enabled: Boolean = true, haptic: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.97f else 1f, spring(0.6f, Spring.StiffnessMedium), label = "press")
    val h = LocalHapticFeedback.current
    this.scale(s).clickable(src, null, enabled) {
        if (haptic) h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

@Composable
fun T(
    text: String,
    size: TextUnit = 15.sp,
    color: Color = C.ink,
    weight: Int = 500,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    spacing: TextUnit = TextUnit.Unspecified,
) {
    BasicText(
        text, modifier,
        style = TextStyle(
            color = color, fontSize = size, fontWeight = FontWeight(weight), fontFamily = Body, textAlign = align,
            lineHeight = if (lineHeight == TextUnit.Unspecified) size * 1.42f else lineHeight, letterSpacing = spacing
        ),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis
    )
}

/** Етикет над група: малки главни букви. */
@Composable
fun Label(text: String, color: Color = C.mute, modifier: Modifier = Modifier) =
    T(text.uppercase(), 12.sp, color, 700, modifier, spacing = 0.5.sp)

@Composable
fun Card(
    modifier: Modifier = Modifier,
    color: Color = C.surface,
    radius: Dp = 22.dp,
    pad: PaddingValues = PaddingValues(16.dp),
    float: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var m = modifier
    if (onClick != null) m = Modifier.press(onClick = onClick).then(m)
    m = m.shadow(if (float) 14.dp else 3.dp, RoundedCornerShape(radius), ambientColor = C.shadow, spotColor = C.shadow)
        .clip(RoundedCornerShape(radius)).background(color)
    Column(m.padding(pad), content = content)
}

enum class Kind { PRIMARY, SOFT, GHOST, DANGER, ACCENT }

@Composable
fun Btn(
    text: String,
    modifier: Modifier = Modifier,
    kind: Kind = Kind.PRIMARY,
    icon: String? = null,
    height: Dp = 52.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val (bg, fg) = when (kind) {
        Kind.PRIMARY -> C.primary to C.onPrimary
        Kind.SOFT -> C.primarySoft to C.onPrimarySoft
        Kind.GHOST -> Color.Transparent to C.primaryText
        Kind.DANGER -> C.dangerSoft to C.danger
        Kind.ACCENT -> C.accent to C.onAccent
    }
    Row(
        Modifier.press(enabled, onClick = onClick).then(modifier).height(height).clip(CircleShape).background(bg)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }.padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) { Ico(icon, fg, 20.dp, 2.2f); Spacer(Modifier.width(8.dp)) }
        T(text, 15.sp, fg, 700, maxLines = 1)
    }
}

/** Желе бутон: при натискане се сплесква и потреперва. */
@Composable
fun Jelly(text: String, modifier: Modifier = Modifier, icon: String? = null, height: Dp = 56.dp, onClick: () -> Unit) {
    val sx = remember { Animatable(1f) }
    val sy = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val h = LocalHapticFeedback.current
    val dark = C.primary.copy(red = C.primary.red * 0.7f, green = C.primary.green * 0.7f, blue = C.primary.blue * 0.7f)
    Box(
        modifier.height(height + 6.dp)
            .graphicsLayer { scaleX = sx.value; scaleY = sy.value }
            .clickable(remember { MutableInteractionSource() }, null) {
                h.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    launch { sx.animateTo(1f, keyframes { durationMillis = 550; 1.18f at 130; 0.88f at 250; 1.06f at 360; 0.98f at 450 }) }
                    sy.animateTo(1f, keyframes { durationMillis = 550; 0.82f at 130; 1.12f at 250; 0.94f at 360; 1.02f at 450 })
                }
                onClick()
            }
    ) {
        Box(Modifier.fillMaxWidth().height(height).offset(y = 6.dp).clip(RoundedCornerShape(22.dp)).background(dark))
        Row(
            Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(22.dp)).background(C.primary),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) { Ico(icon, C.onPrimary, 22.dp, 2.4f); Spacer(Modifier.width(10.dp)) }
            T(text, 16.sp, C.onPrimary, 800)
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) C.primary else C.surface, tween(180), label = "chip")
    val fg by animateColorAsState(if (on) C.onPrimary else C.mute, tween(180), label = "chipf")
    Box(
        Modifier.press(onClick = onClick).then(modifier).clip(CircleShape).background(bg)
            .border(1.dp, if (on) Color.Transparent else C.line, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp)
    ) { T(text, 13.sp, fg, 600, maxLines = 1) }
}

@Composable
fun Badge(text: String, fg: Color, bg: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)) { T(text, 12.sp, fg, 700, maxLines = 1) }
}

/** Плъзгащ се избор: полето прескача с отскок към избрания сегмент. */
@Composable
fun Segmented(items: List<String>, selected: Int, modifier: Modifier = Modifier, from: Int = selected, onSelect: (Int) -> Unit) {
    val pos = remember { androidx.compose.animation.core.Animatable(from.toFloat()) }
    LaunchedEffect(selected) { pos.animateTo(selected.toFloat(), spring(0.75f, 420f)) }
    // Еднакви по ширина бутони: хапчето се мести с selected × ширината на един бутон.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.clip(RoundedCornerShape(18.dp)).background(C.soft).padding(4.dp)) {
        val one = maxWidth / items.size.coerceAtLeast(1)
        val x = one * pos.value
        Box(Modifier.offset(x = x).width(one).height(40.dp).shadow(2.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(C.surface))
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { i, s ->
                val c by animateColorAsState(if (i == selected) C.ink else C.mute, tween(250), label = "segc")
                Box(
                    Modifier.weight(1f).height(40.dp).clickable(remember { MutableInteractionSource() }, null) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) { T(s, 14.sp, c, 700, maxLines = 1) }
            }
        }
    }
}

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (on) 23.dp else 3.dp, spring(0.55f), label = "tg")
    val bg by animateColorAsState(if (on) C.primary else C.line, label = "tgc")
    Box(Modifier.size(50.dp, 30.dp).clip(CircleShape).background(bg).press { onChange(!on) }) {
        Box(Modifier.offset(x = x, y = 3.dp).size(24.dp).clip(CircleShape).background(Color.White))
    }
}

/** Плочка с иконка или кратък надпис (ТБЛ, СИР…). */
@Composable
fun Tile(fg: Color, bg: Color, size: Dp = 42.dp, icon: String? = null, tag: String = "") {
    Box(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) {
        if (icon != null) Ico(icon, fg, size * 0.5f) else T(tag, (size.value * 0.3f).sp, fg, 800, maxLines = 1)
    }
}

@Composable
fun RoundBtn(icon: String, modifier: Modifier = Modifier, bg: Color = C.surface, fg: Color = C.ink, size: Dp = 44.dp, onClick: () -> Unit) {
    Box(Modifier.press(onClick = onClick).then(modifier).size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Ico(icon, fg, size * 0.48f, 2.2f)
    }
}

/** Поле за писане. */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String = "",
    phone: Boolean = false,
    multi: Boolean = false,
) {
    Column(modifier) {
        T(label, 13.sp, C.mute, 600)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.soft).padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (value.isEmpty() && hint.isNotEmpty()) T(hint, 16.sp, C.mute.copy(alpha = 0.7f), 500)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = C.ink, fontSize = 16.sp, fontWeight = FontWeight(600), fontFamily = Body),
                cursorBrush = SolidColor(C.primary),
                singleLine = !multi,
                keyboardOptions = KeyboardOptions(
                    capitalization = if (phone) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                    keyboardType = if (phone) KeyboardType.Phone else KeyboardType.Text
                )
            )
        }
    }
}

@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, wide: Dp = 72.dp) {
    Row(modifier.clip(CircleShape).background(C.soft).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundBtn(Ic.MINUS, size = 40.dp, onClick = onMinus)
        T(value, 17.sp, C.ink, 800, Modifier.width(wide), TextAlign.Center, maxLines = 1)
        RoundBtn(Ic.PLUS, size = 40.dp, onClick = onPlus)
    }
}

/** Лист отдолу със затъмнен фон. */
@Composable
fun Sheet(visible: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose))
    }
    AnimatedVisibility(
        visible,
        enter = slideInVertically(spring(0.8f, 380f)) { it },
        exit = slideOutVertically(tween(220)) { it },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(C.surface)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .navigationBarsPadding().imePadding()
                    .heightIn(max = 720.dp).verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(CircleShape).background(C.line))
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}

/** Горна шапка със заоблено дъно. */
@Composable
fun Header(modifier: Modifier = Modifier, bottom: Dp = 26.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).background(C.header)
            .statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = bottom),
        content = content
    )
}

/** Ред с надпис и стойност. */
@Composable
fun InfoRow(label: String, value: String, last: Boolean = false, valueColor: Color = C.ink, trailing: (@Composable () -> Unit)? = null) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(label, 12.sp, C.mute, 600)
                T(value, 15.sp, valueColor, 700)
            }
            trailing?.invoke()
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
    }
}

/** Празно състояние с рисунка на аптечка. */
@Composable
fun EmptyBox(size: Dp = 120.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).clip(CircleShape).background(C.primarySoft))
        Ico(Ic.BOX, C.primary, size * 0.5f, 1.6f)
    }
}

/** Цветът на вида: лекарство – синьо, добавка – зелено, хомеопатия – лилаво. */
fun kindColors(k: MedKind): Pair<Color, Color> = when (k) {
    MedKind.MED -> C.primaryText to C.primarySoft
    MedKind.SUPP -> C.success to C.successSoft
    MedKind.HOMEO -> (if (C.dark) Color(0xFFC3B2F5) else Color(0xFF6A4BC4)) to (if (C.dark) Color(0xFF2E2650) else Color(0xFFEDE7FB))
}

/** „от 01.12.2026 · 1 капс. × 2 на ден · 2000 IU“ – за лекарства с разписание. */
fun planLine(m: Med): String {
    val p = m.plan ?: return ""
    val from = p.from.ifEmpty { java.time.Instant.ofEpochMilli(m.added).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() }
    val days = Integer.bitCount(p.days and 127)
    return listOfNotNull(
        "от ${dmy(from)}" + (if (p.to.isNotEmpty()) " до ${dmy(p.to)}" else ""),
        if (p.times.isEmpty()) "без напомняне" else "${p.amount} ${m.form.unit} × ${p.times.size} на ден" + (if (days in 1..6) " ($days дни седм.)" else ""),
        m.strength.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
}

/** Приема се сега: има период, който не е свършил. */
fun Med.taking(today: String = java.time.LocalDate.now().toString()) = plan?.let { it.to.isEmpty() || it.to >= today } == true
