package eu.clearscan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF0F304A)

/** The live frame and the corner handles: visible on white paper and on a dark table. */
val FrameBlue = Color(0xFF4DB5FF)

private val Light = lightColorScheme(
    primary = Navy, onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE4F7), onPrimaryContainer = Navy,
    secondary = Color(0xFF45617A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E5F0), onSecondaryContainer = Color(0xFF142B3E),
    background = Color(0xFFF3F6F9), onBackground = Color(0xFF15202A),
    surface = Color(0xFFF3F6F9), onSurface = Color(0xFF15202A),
    surfaceVariant = Color(0xFFDDE4EA), onSurfaceVariant = Color(0xFF43505C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFEFF3F6), surfaceContainer = Color(0xFFEBF0F4),
    surfaceContainerHigh = Color(0xFFE6ECF1), surfaceContainerHighest = Color(0xFFE0E7ED),
    outline = Color(0xFF6F7E8B), outlineVariant = Color(0xFFC1CBD4),
    inverseSurface = Color(0xFF1A2B3A), inverseOnSurface = Color(0xFFDFE7EE), inversePrimary = Color(0xFFA6CDEE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA6CDEE), onPrimary = Color(0xFF06243B),
    primaryContainer = Color(0xFF1E4767), onPrimaryContainer = Color(0xFFD3E8FA),
    secondary = Color(0xFFB5C9DB), onSecondary = Color(0xFF1C3347),
    secondaryContainer = Color(0xFF2B4257), onSecondaryContainer = Color(0xFFD9E5F0),
    background = Color(0xFF0C1A26), onBackground = Color(0xFFDFE7EE),
    surface = Color(0xFF0C1A26), onSurface = Color(0xFFDFE7EE),
    surfaceVariant = Color(0xFF33424F), onSurfaceVariant = Color(0xFFBAC7D2),
    surfaceContainerLowest = Color(0xFF08131C), surfaceContainerLow = Color(0xFF122230), surfaceContainer = Color(0xFF162633),
    surfaceContainerHigh = Color(0xFF1A2B3A), surfaceContainerHighest = Color(0xFF243646),
    outline = Color(0xFF84939F), outlineVariant = Color(0xFF33424F),
    inverseSurface = Color(0xFFDFE7EE), inverseOnSurface = Color(0xFF15202A), inversePrimary = Navy,
)

@Composable
fun ClearscanTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
