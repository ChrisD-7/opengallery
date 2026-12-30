package com.chris.metwallpaper.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBackground = Color(0xFF0D0C0B)
val GallerySurface = Color(0xFF141210)
val GalleryCard = Color(0xFF1A1714)
val AntiqueGold = Color(0xFFD4A853)
val DarkInk = Color(0xFF16120C)
val WarmAlabaster = Color(0xFFEFE9DF)
val MutedStone = Color(0xFFB8AFA2)
val SubtleBorder = Color(0x28D4A853)

private val MetDarkColorScheme = darkColorScheme(
    primary = AntiqueGold,
    onPrimary = DarkInk,
    secondary = Color(0xFFE6C88A),
    onSecondary = DarkInk,
    background = ObsidianBackground,
    onBackground = WarmAlabaster,
    surface = GallerySurface,
    onSurface = WarmAlabaster,
    surfaceVariant = GalleryCard,
    onSurfaceVariant = MutedStone,
    outline = SubtleBorder,
)

@Composable
fun MetRenaissanceTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MetDarkColorScheme,
        content = content,
    )
}
