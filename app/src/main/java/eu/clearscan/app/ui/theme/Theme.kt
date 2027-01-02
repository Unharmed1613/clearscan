package eu.clearscan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF0F304A)

/** The live frame and the corner handles: visible on white paper and on a dark table. */
val FrameBlue = Color(0xFF4DB5FF)

@Composable
fun ClearscanTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) ClearDark else ClearLight, content = content)
