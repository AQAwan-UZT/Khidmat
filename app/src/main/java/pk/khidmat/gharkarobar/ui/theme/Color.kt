package pk.khidmat.gharkarobar.ui.theme

import androidx.compose.ui.graphics.Color

data class ModeColors(
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color,
)

val GharColors = ModeColors(
    primary = Color(0xFF00695C),
    onPrimary = Color(0xFFFFFFFF),
    container = Color(0xFFD7EFEB),
    onContainer = Color(0xFF00201C),
)

val KarobarColors = ModeColors(
    primary = Color(0xFF283593),
    onPrimary = Color(0xFFFFFFFF),
    container = Color(0xFFE1E4F6),
    onContainer = Color(0xFF0D1338),
)

val KhidmatAccent = Color(0xFFF9A825)
val KhidmatSurface = Color(0xFFFFFBF5)
val KhidmatOnSurface = Color(0xFF1F1B16)
val KhidmatSurfaceVariant = Color(0xFFF0EAE0)
val KhidmatOutline = Color(0xFF7A746A)
val KhidmatError = Color(0xFFBA1A1A)
val KhidmatOnError = Color(0xFFFFFFFF)
