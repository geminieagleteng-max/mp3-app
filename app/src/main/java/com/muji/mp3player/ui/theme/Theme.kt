package com.muji.mp3player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object MujiColors {
    val PaperBg = Color(0xFFF7F6F2)
    val CardBg = Color(0xFFFFFFFF)
    val SubtleBg = Color(0xFFF1EFE9)
    val Hairline = Color(0xFFE5E2DA)
    val StrongBorder = Color(0xFFCFC9BC)
    val InkPrimary = Color(0xFF2C2B28)
    val InkSecondary = Color(0xFF6F6C65)
    val InkMuted = Color(0xFF9E9A90)
    val MujiRed = Color(0xFF7F0019)
    val MujiRedSoft = Color(0x0F7F0019)
}

private val MujiColorScheme = lightColorScheme(
    primary = MujiColors.MujiRed,
    onPrimary = Color.White,
    background = MujiColors.PaperBg,
    onBackground = MujiColors.InkPrimary,
    surface = MujiColors.CardBg,
    onSurface = MujiColors.InkPrimary,
    surfaceVariant = MujiColors.SubtleBg,
    onSurfaceVariant = MujiColors.InkSecondary,
    outline = MujiColors.Hairline,
    error = MujiColors.MujiRed
)

@Composable
fun MujiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MujiColorScheme,
        content = content
    )
}
