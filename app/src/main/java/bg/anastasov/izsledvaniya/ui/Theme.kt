package bg.anastasov.izsledvaniya.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.R

/** Тема: "" = като телефона, "light", "dark". Пази се в настройките. */
object Theme {
    var mode by mutableStateOf("")
    /** Дали телефонът е в тъмен режим (обновява се от MainActivity). */
    var system by mutableStateOf(false)
    val dark: Boolean get() = when (mode) { "dark" -> true; "light" -> false; else -> system }

    /** Едър режим: по-голям текст и по-големи бутони – за по-възрастни или по-слабо виждащи. */
    var big by mutableStateOf(false)

    fun load(ctx: android.content.Context) {
        val p = ctx.getSharedPreferences("ui", 0)
        mode = p.getString("theme", "") ?: ""; big = p.getBoolean("big", false)
    }
    fun set(ctx: android.content.Context, m: String) { mode = m; ctx.getSharedPreferences("ui", 0).edit().putString("theme", m).apply() }
    fun setBig(ctx: android.content.Context, on: Boolean) { big = on; ctx.getSharedPreferences("ui", 0).edit().putBoolean("big", on).apply() }
}

/** Colours of design variant Г ("Бланка" + body-system cards), светли и тъмни. */
object C {
    private fun c(light: Long, dark: Long) = if (Theme.dark) Color(dark) else Color(light)
    val sky get() = c(0xFF2C99D6, 0xFF1E78AE)
    val ink get() = c(0xFF0B2236, 0xFFEAF2F8)
    val paper get() = c(0xFFF8FAFC, 0xFF0A1826)
    val card get() = c(0xFFFFFFFF, 0xFF12263A)
    val muted get() = c(0xFF52657A, 0xFF9FB3C6)
    val line get() = c(0xFFE3EDF5, 0xFF1F3A52)
    val zone get() = c(0xFFBFE0F2, 0xFF1C4461)
    val red get() = c(0xFFEB2F33, 0xFFE0383C)
    val redText get() = c(0xFFC81E24, 0xFFFF8A8D)
    val redSoft get() = c(0xFFFDE5E6, 0xFF3A1E27)
    val redBar get() = c(0xFFF7B9BB, 0xFF7A2E35)
    val blueText get() = c(0xFF1A6FA0, 0xFF7CC4EE)
    val blueSoft get() = c(0xFFE3F1FA, 0xFF16354F)
    val inkSoft get() = c(0xFFC9D6E2, 0xFF3A5570)
}

@OptIn(ExperimentalTextApi::class)
private fun golos(w: Int) = Font(R.font.golos, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Golos = FontFamily(golos(500), golos(700), golos(900))

@Composable
fun T(
    text: String, size: TextUnit = 15.sp, weight: Int = 500, color: Color = C.ink, modifier: Modifier = Modifier,
    line: TextUnit = TextUnit.Unspecified, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, spacing: TextUnit = TextUnit.Unspecified
) = Text(
    text, modifier,
    style = TextStyle(fontFamily = Golos, fontWeight = FontWeight(weight), fontSize = size, color = color, lineHeight = line, letterSpacing = spacing),
    textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis
)

/** Clickable with a springy press. */
@Composable
fun Modifier.tap(enabled: Boolean = true, scaleTo: Float = 0.96f, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) scaleTo else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "press")
    return this.graphicsLayer { scaleX = s; scaleY = s }
        .clickable(src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

/** The soft floating shadow of the white cards in the design. */
fun Modifier.soft(shape: Shape): Modifier = this.shadow(10.dp, shape, ambientColor = C.ink.copy(alpha = 0.10f), spotColor = C.ink.copy(alpha = 0.10f))

/** Line icons, drawn from the same path data as the design (24×24 grid, 2px stroke). */
object Ico {
    const val HEART = "M12 20s-8-4.5-8-10.5A4.5 4.5 0 0 1 12 7a4.5 4.5 0 0 1 8 2.5C20 15.5 12 20 12 20z"
    const val DROP = "M12 3s6 7 6 11a6 6 0 0 1 -12 0c0-4 6-11 6-11z"
    const val SUN = "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0 -8z"
    const val LIVER = "M4 9c0-3 3-5 8-5s8 2 8 6-4 9-9 9c-4 0-7-4-7-10z"
    const val KIDNEY = "M9 4c-3 0-5 3-5 7s2 9 5 9 3-4 3-8 0-8-3-8zM15 4c3 0 5 3 5 7s-2 9-5 9"
    const val THYROID = "M5 8c0 5 3 9 7 9s7-4 7-9M9 8c0 3 1 5 3 5s3-2 3-5M12 13v6"
    const val GEM = "M7 4h10l3 6-8 10L4 10z"
    const val CUBE = "M12 3l8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9"
    const val FLAME = "M12 21c-4 0-7-3-7-7 0-4 4-6 4-10 3 2 4 4 4 6 1-1 2-2 2-4 2 2 4 5 4 8 0 4-3 7-7 7z"
    const val CHART = "M4 20V10M10 20V4M16 20v-7M22 20H2"
    const val PEOPLE = "M9 4.5a3.5 3.5 0 1 1 0 7 3.5 3.5 0 0 1 0 -7zM2.5 20c0-3.5 2.9-6 6.5-6s6.5 2.5 6.5 6M16 5a3 3 0 0 1 0 6M18 14c2 .6 3.5 2.8 3.5 6"
    const val PLUS = "M12 5v14M5 12h14"
    const val BACK = "M15 5l-7 7 7 7"
    const val CLOSE = "M6 6l12 12M18 6L6 18"
    const val CAMERA = "M4 8h3l2-3h6l2 3h3v11H4zM12 9.5a3.5 3.5 0 1 1 0 7 3.5 3.5 0 0 1 0 -7z"
    const val SLIP = "M3 6h18v12H3zM7 10h6M7 14h4"
    const val FILE = "M14 3H7a2 2 0 0 0 -2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2V8zM14 3v5h5M9 14h6M9 17h4"
    const val GLOBE = "M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0 -18zM3 12h18M12 3c3 3 3.5 6 3.5 9s-0.5 6-3.5 9M12 3c-3 3-3.5 6-3.5 9s0.5 6 3.5 9"
    const val GEAR = "M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4"
    const val TRASH = "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"
    const val EDIT = "M4 20h4L19 9l-4-4L4 16zM14 6l4 4"
    const val CHECK = "M5 12.5l4.5 4.5L19 7.5"
    const val DOWN = "M12 4v12M7 11l5 5 5-5M5 20h14"
    const val KEY = "M8 11a4 4 0 1 1 0 8 4 4 0 0 1 0 -8zM11 13l9-9M17 7l3 3M15 9l2 2"
    const val REFRESH = "M20 11a8 8 0 1 0 -2.3 5.7M20 5v6h-6"
    const val IMAGE = "M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15 8.5h0.01"

    const val WAVE = "M3 12c2-5 4-5 6 0s4 5 6 0 4-5 6 0"
    const val DIAMOND = "M12 3l7 7-7 11-7-11zM5 10h14"
    const val DOTS = "M6 12h.01M12 12h.01M18 12h.01"
    const val STAR = "M12 3.5l2.6 5.3 5.9 0.9-4.3 4.1 1 5.8-5.2-2.8-5.2 2.8 1-5.8-4.3-4.1 5.9-0.9z"
    const val SEARCH = "M10.5 4a6.5 6.5 0 1 1 0 13 6.5 6.5 0 0 1 0 -13zM15.5 15.5L20 20"
    const val BELL = "M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0"
    const val NOTE = "M5 4h14v11l-5 5H5zM14 20v-5h5M8 9h8M8 12.5h5"
    const val COMPARE = "M8 4v16M16 4v16M4 8l4-4 4 4M12 16l4 4 4-4"
    const val USER = "M12 4a4 4 0 1 1 0 8 4 4 0 0 1 0 -8zM4.5 20.5c0-4 3.4-6.5 7.5-6.5s7.5 2.5 7.5 6.5"
    const val SHARE = "M12 15V3.5M7.5 8L12 3.5 16.5 8M5 12.5V20h14v-7.5"
    const val UPLOAD = "M12 4v11M7.5 8.5L12 4l4.5 4.5M5 20h14"
    const val SUMMARY = "M4 5h16M4 10h10M4 15h16M4 20h7"
    const val TARGET = "M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0 -18zM12 7.5a4.5 4.5 0 1 1 0 9 4.5 4.5 0 0 1 0 -9zM12 11.5a0.5 0.5 0 1 1 0 1 0.5 0.5 0 0 1 0 -1z"
    const val STETH = "M6 3v6a5 5 0 0 0 10 0V3M6 3H4.5M16 3h1.5M11 14v2a4.5 4.5 0 0 0 9 0v-2M20 14a1.6 1.6 0 1 1 0 -3.2 1.6 1.6 0 0 1 0 3.2z"
    const val MIC = "M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1 -6 0V6a3 3 0 0 1 3 -3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3"
    const val SHIELD = "M12 3l8 3v6c0 4.5-3.4 8-8 9-4.6-1-8-4.5-8-9V6zM8.5 12l2.5 2.5 4.5-5"
    const val SMILE = "M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0 -18zM8.5 14.5c1.8 2 5.2 2 7 0M9 9.5h.01M15 9.5h.01"
    const val HOME = "M3 11l9-7 9 7M5 9.5V20h14V9.5M10 20v-5h4v5"
    const val CAL = "M4 6h16v15H4zM4 10h16M8 3v4M16 3v4M8 14h2M12 14h2M8 17h2M12 17h2"
    const val DOCTOR = "M12 3a4 4 0 1 0 0 8a4 4 0 1 0 0 -8zM4 21c0 -4 3.6 -7 8 -7s8 3 8 7M17 15v4M15 17h4"
    const val ALERT = "M12 3L2 20h20zM12 9v5M12 17v0.5"
    const val FLASK = "M9 3h6M10 3v6L4.5 18.5A1.6 1.6 0 0 0 6 21h12a1.6 1.6 0 0 0 1.5 -2.5L14 9V3M7 15h10"
    const val KIT = "M9 6V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V6M5 6h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V8a2 2 0 0 1 2 -2zM12 10v6M9 13h6"
    const val TOOLS = "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z"
    const val PILL = "M10.5 4.5a5 5 0 0 1 7 7l-6 6a5 5 0 0 1 -7 -7zM7.5 10.5l6 6"
    const val CALC = "M6 3h12v18H6zM9 7h6M9 11h.01M12 11h.01M15 11h.01M9 14.5h.01M12 14.5h.01M15 14.5h.01M9 18h.01M12 18h.01M15 18h.01"
    const val LIST = "M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01"
    const val UP = "M12 19V5M6 11l6-6 6 6"
    const val DOWNARROW = "M12 5v14M6 13l6 6 6-6"

    fun forSys(icon: String) = when (icon) {
        "heart" -> HEART; "drop" -> DROP; "sun" -> SUN; "liver" -> LIVER; "kidney" -> KIDNEY
        "thyroid" -> THYROID; "gem" -> GEM; "cube" -> CUBE; "wave" -> WAVE; "diamond" -> DIAMOND; "dots" -> DOTS; else -> FLAME
    }
}

private val pathCache = HashMap<String, androidx.compose.ui.graphics.Path>()

@Composable
fun Icon(d: String, color: Color, size: Dp = 22.dp, stroke: Float = 2f, modifier: Modifier = Modifier, fill: Boolean = false) {
    val path = remember(d) { pathCache.getOrPut(d) { PathParser().parsePathString(d).toPath() } }
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (fill) drawPath(path, color)
            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** A number as people write it: 4,78 · 154 · 0,0026 — small values keep the digits that matter. */
fun fmt(v: Double): String = bg.anastasov.izsledvaniya.data.Num.show(v)

fun dateBg(iso: String): String {
    val p = iso.split("-"); if (p.size != 3) return iso
    return "${p[2]}.${p[1]}.${p[0]}"
}

private val months = listOf("Яну", "Фев", "Март", "Апр", "Май", "Юни", "Юли", "Авг", "Септ", "Окт", "Ноем", "Дек")
fun monthBg(iso: String): String {
    val p = iso.split("-"); val m = p.getOrNull(1)?.toIntOrNull() ?: return iso
    return months.getOrElse(m - 1) { iso }
}
