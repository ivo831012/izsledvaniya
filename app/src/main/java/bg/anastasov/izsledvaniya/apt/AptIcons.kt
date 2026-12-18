package bg.anastasov.izsledvaniya.apt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun c(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

/** Линейни иконки 24×24, дебелина 2, заоблени краища. */
object Ic {
    val BOX = "M9 6V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V6M5 6h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM12 10v6M9 13h6"
    val CLOCK = c(12f, 12f, 8.5f) + "M12 7.5V12l3 2"
    val USERS = c(9f, 8f, 3.5f) + "M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6M16 4.6a3.5 3.5 0 0 1 0 6.8M18 14.3c2 .8 3.5 2.8 3.5 5.7"
    val MORE = c(5f, 12f, 1f) + c(12f, 12f, 1f) + c(19f, 12f, 1f)
    val CAMERA = "M4 8h3l2-3h6l2 3h3v11H4z" + c(12f, 13f, 3.5f)
    val SCAN = "M4 8V6a2 2 0 0 1 2-2h2M16 4h2a2 2 0 0 1 2 2v2M20 16v2a2 2 0 0 1-2 2h-2M8 20H6a2 2 0 0 1-2-2v-2M8 9h2v2H8zM14 9h2v2h-2zM8 13h2v2H8zM13 13h3v3"
    val EDIT = "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4"
    val PLUS = "M12 5v14M5 12h14"
    val MINUS = "M5 12h14"
    val CHECK = "M5 12.5l4.5 4.5L19 7.5"
    val CLOSE = "M6 6l12 12M18 6L6 18"
    val BACK = "M15 5l-7 7 7 7"
    val CHEV = "M9 5l7 7-7 7"
    val TRASH = "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6"
    val PHONE = "M21 16.5v3a2 2 0 0 1-2.2 2A19.8 19.8 0 0 1 2.5 5.2 2 2 0 0 1 4.5 3h3a2 2 0 0 1 2 1.7c.1.9.4 1.8.7 2.7a2 2 0 0 1-.5 2.1L8.4 10.8a16 16 0 0 0 4.8 4.8l1.3-1.3a2 2 0 0 1 2.1-.5c.9.3 1.8.6 2.7.7a2 2 0 0 1 1.7 2z"
    val QR = "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 14h2M14 18h2v2M18 18h2v2h-2"
    val SHARE = c(18f, 5f, 2.5f) + c(6f, 12f, 2.5f) + c(18f, 19f, 2.5f) + "M8.2 10.8l7.6-4.4M8.2 13.2l7.6 4.4"
    val BELL = "M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 20a2 2 0 0 0 4 0"
    val PILL = "M10.5 20.5a5 5 0 0 1-7-7l6-6a5 5 0 0 1 7 7zM7.5 10.5l6 6"
    val ALERT = "M12 3l10 18H2zM12 10v5M12 18v.5"
    val SEARCH = c(11f, 11f, 6.5f) + "M16 16l4.5 4.5"
    val DOWNLOAD = "M12 4v11M7 10l5 5 5-5M5 20h14"
    val SUN = c(12f, 12f, 4.5f) + "M12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M4.9 19.1l1.8-1.8M17.3 6.7l1.8-1.8"
    val MOON = "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5Z"
    val INFO = c(12f, 12f, 9f) + "M12 11v5M12 7.5v.5"
    val CAL = "M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4 10h16M8 3v4M16 3v4"
    val HEART = "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10Z"
    val SHIELD = "M12 3l7 3v5c0 5-3 8.5-7 10-4-1.5-7-5-7-10V6z"
    val TYPE = "M5 6V4h14v2M12 4v16M9 20h6"
    val DROP = "M12 3s6 7 6 11a6 6 0 0 1-12 0c0-4 6-11 6-11z"
    val FLASH = "M13 3L5 13.5h6L10 21l8-10.5h-6z"
    val OPEN = "M5 12V7a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-1M2 15h9M8 12l3 3-3 3"
}

private val cache = HashMap<String, Path>()
private fun path(d: String): Path = cache.getOrPut(d) { PathParser().parsePathString(d).toPath() }

@Composable
fun Ico(d: String, color: Color, size: Dp = 22.dp, stroke: Float = 2f, modifier: Modifier = Modifier) {
    val p = remember(d) { path(d) }
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale(k, k, pivot = Offset.Zero) {
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
