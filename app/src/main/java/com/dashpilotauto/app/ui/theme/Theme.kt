package com.dashpilotauto.app.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val iOSDarkScheme = darkColorScheme(
    primary = AccentBlue,
    background = BgDark,
    surface = SurfaceDark,
    onPrimary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun DashPilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = iOSDarkScheme, content = content)
}
