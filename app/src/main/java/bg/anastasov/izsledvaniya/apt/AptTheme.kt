package bg.anastasov.izsledvaniya.apt

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/** Темата „Мента“ от „Стилът на Иво“ – светла и тъмна. */
data class Pal(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val soft: Color,
    val ink: Color,
    val mute: Color,
    val line: Color,
    val primary: Color,
    val primaryText: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    val onPrimarySoft: Color,
    val header: Color,
    val onHeader: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val shadow: Color,
    val bar: Color,
)

/** Цветовете на „Изследвания“ (вариант Г): небесно синьо, тъмно мастило и червен акцент. */
val LightPal = Pal(
    dark = false,
    bg = Color(0xFFF8FAFC), surface = Color(0xFFFFFFFF), soft = Color(0xFFEEF4F9),
    ink = Color(0xFF0B2236), mute = Color(0xFF52657A), line = Color(0xFFE3EDF5),
    primary = Color(0xFF1A6FA0), primaryText = Color(0xFF1A6FA0), onPrimary = Color(0xFFFFFFFF),
    primarySoft = Color(0xFFE3F1FA), onPrimarySoft = Color(0xFF155A82),
    header = Color(0xFFE3F1FA), onHeader = Color(0xFF0B2236),
    accent = Color(0xFFEB2F33), onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF17784B), successSoft = Color(0xFFDFF3E8),
    danger = Color(0xFFC81E24), dangerSoft = Color(0xFFFDE5E6),
    warn = Color(0xFFA3501F), warnSoft = Color(0xFFFDE9DF),
    shadow = Color(0x1F0B2236), bar = Color(0xFFFFFFFF),
)

/** Тъмната версия – за екрана „Време за лекарство“ при заключен телефон. */
val DarkPal = Pal(
    dark = true,
    bg = Color(0xFF0B2236), surface = Color(0xFF12304A), soft = Color(0xFF183B58),
    ink = Color(0xFFF2F7FB), mute = Color(0xFF9FB6CA), line = Color(0xFF214766),
    primary = Color(0xFF2C99D6), primaryText = Color(0xFF6DBDEA), onPrimary = Color(0xFF06192A),
    primarySoft = Color(0xFF173F5E), onPrimarySoft = Color(0xFFB9E0F5),
    header = Color(0xFF12304A), onHeader = Color(0xFFF2F7FB),
    accent = Color(0xFFFF5A5E), onAccent = Color(0xFF2A0405),
    success = Color(0xFF4FD08F), successSoft = Color(0xFF143A2B),
    danger = Color(0xFFFF7A80), dangerSoft = Color(0xFF45222A),
    warn = Color(0xFFF5A87A), warnSoft = Color(0xFF45301F),
    shadow = Color(0x59000000), bar = Color(0xFF12304A),
)

object Th { var c by mutableStateOf(LightPal) }

/** Текущата палитра (чете се в композицията, затова смяната на темата прерисува всичко). */
val C: Pal get() = Th.c

/** Цветове за хората в семейството. */
val People = listOf(
    Color(0xFF1A6FA0) to Color(0xFFE3F1FA),
    Color(0xFFB3303F) to Color(0xFFFDE3E6),
    Color(0xFF3E37A8) to Color(0xFFE6E5FB),
    Color(0xFF8A5A00) to Color(0xFFFFF0D2),
    Color(0xFF6B3FA0) to Color(0xFFF0E6FB),
)

/** Същият шрифт като в останалата част на приложението. */
val Body = bg.anastasov.izsledvaniya.ui.Golos
