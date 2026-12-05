package dk.blitzen.overvaagnav.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp

private val DarkColors = darkColorScheme(
    primary = SafeGreen,
    onPrimary = OnSafeGreen,
    primaryContainer = SafeGreenContainer,
    onPrimaryContainer = SafeGreen,
    secondary = InfoBlue,
    background = Background,
    onBackground = OnSurface,
    surface = Surface,
    onSurface = OnSurface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = OnSurfaceVariant,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceVariant,
    surfaceContainerHighest = SurfaceBright,
    outline = Outline,
    error = ErrorRed,
)

private val BaseTypography = Typography()

/** Lidt større tekst end standard, så den kan læses på afstand i en bilholder. */
private val AppTypography = BaseTypography.copy(
    titleLarge = BaseTypography.titleLarge.copy(fontSize = 24.sp),
    titleMedium = BaseTypography.titleMedium.copy(fontSize = 18.sp),
    bodyLarge = BaseTypography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
    bodyMedium = BaseTypography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
    labelLarge = BaseTypography.labelLarge.copy(fontSize = 16.sp),
)

/** Appen er mørk-først og bruger altid det mørke tema. */
@Composable
fun OvervaagNavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = AppTypography,
        content = content,
    )
}
