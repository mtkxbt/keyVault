package com.keyvault.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.keyvault.app.model.ThemePreference

@Immutable
data class KeyVaultColors(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val pearl: Color,
    val borderHairline: Color,
    val ink: Color,
    val inkMuted: Color,
    val forest: Color,
    val forestHover: Color,
    val forestBorder: Color,
    val onForest: Color,
    val forestSoft: Color,
    val accentInk: Color,
    val focusRing: Color,
    val danger: Color,
    val dangerFill: Color,
    val dangerSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val verified: Color,
    val verifiedSoft: Color,
    val backdrop: Color,
)

private val LightPalette = KeyVaultColors(
    isDark = false,
    canvas = Color(0xFFF8F9FA),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF1F3F5),
    pearl = Color(0xFFF4F5F6),
    borderHairline = Color(0xFFE5E8EB),
    ink = Color(0xFF04111D),
    inkMuted = Color(0xFF646D75),
    forest = Color(0xFF0086FF),
    forestHover = Color(0xFF0073E6),
    forestBorder = Color.Transparent,
    onForest = Color(0xFFFFFFFF),
    forestSoft = Color(0x1A0086FF),
    accentInk = Color(0xFF0086FF),
    focusRing = Color(0xFF0086FF),
    danger = Color(0xFFD70015),
    dangerFill = Color(0xFFD70015),
    dangerSoft = Color(0x14D70015),
    warning = Color(0xFFB45309),
    warningSoft = Color(0x1AD97706),
    verified = Color(0xFF0F766E),
    verifiedSoft = Color(0x1A0F766E),
    backdrop = Color(0x7A04111D),
)

private val DarkPalette = KeyVaultColors(
    isDark = true,
    canvas = Color(0xFF101011),
    surface = Color(0xFF18191C),
    surfaceSubtle = Color(0xFF202225),
    pearl = Color(0xFF202225),
    borderHairline = Color(0xFF2D3139),
    ink = Color(0xFFFFFFFF),
    inkMuted = Color(0xFF8A939B),
    forest = Color(0xFF0086FF),
    forestHover = Color(0xFF1A94FF),
    forestBorder = Color(0x24FFFFFF),
    onForest = Color(0xFFFFFFFF),
    forestSoft = Color(0x290086FF),
    accentInk = Color(0xFF0086FF),
    focusRing = Color(0xFF0086FF),
    danger = Color(0xFFFF6961),
    dangerFill = Color(0xFFD70015),
    dangerSoft = Color(0x29FF453A),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0x24FBBF24),
    verified = Color(0xFF34D399),
    verifiedSoft = Color(0x2434D399),
    backdrop = Color(0xB8000000),
)

val LocalKeyVaultColors = staticCompositionLocalOf { LightPalette }

private val ThemeEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private fun colorSpec() = tween<Color>(durationMillis = 260, easing = ThemeEasing)

@Composable
fun KeyVaultTheme(
    preference: ThemePreference,
    content: @Composable (isDark: Boolean) -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (preference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val target = if (isDark) DarkPalette else LightPalette

    val canvas by animateColorAsState(target.canvas, colorSpec(), label = "canvas")
    val surface by animateColorAsState(target.surface, colorSpec(), label = "surface")
    val surfaceSubtle by animateColorAsState(target.surfaceSubtle, colorSpec(), label = "surfaceSubtle")
    val pearl by animateColorAsState(target.pearl, colorSpec(), label = "pearl")
    val borderHairline by animateColorAsState(target.borderHairline, colorSpec(), label = "borderHairline")
    val ink by animateColorAsState(target.ink, colorSpec(), label = "ink")
    val inkMuted by animateColorAsState(target.inkMuted, colorSpec(), label = "inkMuted")
    val forest by animateColorAsState(target.forest, colorSpec(), label = "forest")
    val forestHover by animateColorAsState(target.forestHover, colorSpec(), label = "forestHover")
    val forestBorder by animateColorAsState(target.forestBorder, colorSpec(), label = "forestBorder")
    val forestSoft by animateColorAsState(target.forestSoft, colorSpec(), label = "forestSoft")
    val danger by animateColorAsState(target.danger, colorSpec(), label = "danger")
    val dangerSoft by animateColorAsState(target.dangerSoft, colorSpec(), label = "dangerSoft")
    val warning by animateColorAsState(target.warning, colorSpec(), label = "warning")
    val warningSoft by animateColorAsState(target.warningSoft, colorSpec(), label = "warningSoft")
    val backdrop by animateColorAsState(target.backdrop, colorSpec(), label = "backdrop")

    val animatedColors = target.copy(
        isDark = isDark,
        canvas = canvas,
        surface = surface,
        surfaceSubtle = surfaceSubtle,
        pearl = pearl,
        borderHairline = borderHairline,
        ink = ink,
        inkMuted = inkMuted,
        forest = forest,
        forestHover = forestHover,
        forestBorder = forestBorder,
        forestSoft = forestSoft,
        danger = danger,
        dangerSoft = dangerSoft,
        warning = warning,
        warningSoft = warningSoft,
        backdrop = backdrop,
    )

    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = animatedColors.forest,
            onPrimary = animatedColors.onForest,
            background = animatedColors.canvas,
            onBackground = animatedColors.ink,
            surface = animatedColors.surface,
            onSurface = animatedColors.ink,
            error = animatedColors.danger,
        )
    } else {
        lightColorScheme(
            primary = animatedColors.forest,
            onPrimary = animatedColors.onForest,
            background = animatedColors.canvas,
            onBackground = animatedColors.ink,
            surface = animatedColors.surface,
            onSurface = animatedColors.ink,
            error = animatedColors.danger,
        )
    }

    CompositionLocalProvider(LocalKeyVaultColors provides animatedColors) {
        MaterialTheme(colorScheme = materialScheme) {
            content(isDark)
        }
    }
}
