package pk.khidmat.gharkarobar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.ui.i18n.UiStrings

val LocalStrings = staticCompositionLocalOf<UiStrings> {
    error("UiStrings not provided")
}

private fun baseColorScheme() = lightColorScheme(
    primary = GharColors.primary,
    onPrimary = GharColors.onPrimary,
    primaryContainer = GharColors.container,
    onPrimaryContainer = GharColors.onContainer,
    secondary = KarobarColors.primary,
    onSecondary = KarobarColors.onPrimary,
    secondaryContainer = KarobarColors.container,
    onSecondaryContainer = KarobarColors.onContainer,
    tertiary = KhidmatAccent,
    background = KhidmatSurface,
    onBackground = KhidmatOnSurface,
    surface = KhidmatSurface,
    onSurface = KhidmatOnSurface,
    surfaceVariant = KhidmatSurfaceVariant,
    onSurfaceVariant = KhidmatOnSurface,
    outline = KhidmatOutline,
    error = KhidmatError,
    onError = KhidmatOnError,
)

@Composable
fun KhidmatTheme(
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit,
) {
    val direction = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalStrings provides UiStrings(language),
        LocalLayoutDirection provides direction,
    ) {
        MaterialTheme(
            colorScheme = baseColorScheme(),
            typography = khidmatTypography(urdu = language.isRtl),
            content = content,
        )
    }
}

@Composable
fun ModeTheme(book: BookType, content: @Composable () -> Unit) {
    val mode = when (book) {
        BookType.GHAR -> GharColors
        BookType.KAROBAR -> KarobarColors
    }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = mode.primary,
            onPrimary = mode.onPrimary,
            primaryContainer = mode.container,
            onPrimaryContainer = mode.onContainer,
        ),
        typography = MaterialTheme.typography,
        content = content,
    )
}
