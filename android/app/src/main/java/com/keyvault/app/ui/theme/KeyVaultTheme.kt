package com.keyvault.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.R
import com.keyvault.app.model.ThemePreference

object KeyVaultRadius {
    val md = 11.dp
    val InputShape = CircleShape
    val TextareaShape = RoundedCornerShape(md)
}

/** Layout spacing scale (colors unchanged). */
object KeyVaultSpacing {
    val tight = 8.dp
    val row = 12.dp
    val stack = 16.dp
    val section = 24.dp
    val card = 24.dp
    val pageYTop = 32.dp
    val pageYBottom = 40.dp
    val gutterMobile = 16.dp
    val gutterTablet = 24.dp
    val gutterDesktop = 32.dp
    val gridGap = 24.dp
}

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
)

@Immutable
data class KeyVaultColors(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val pearl: Color,
    val borderHairline: Color,
    val dividerSoft: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentHover: Color,
    val accentBorder: Color,
    val onAccent: Color,
    val accentSoft: Color,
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
    dividerSoft = Color(0xFFE5E8EB),
    ink = Color(0xFF04111D),
    inkSecondary = Color(0xFF353840),
    inkMuted = Color(0xFF646D75),
    accent = Color(0xFF0086FF),
    accentHover = Color(0xFF0073E6),
    accentBorder = Color.Transparent,
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x1A0086FF),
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
    dividerSoft = Color(0xFF2D3139),
    ink = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFC3C8CE),
    inkMuted = Color(0xFF8A939B),
    accent = Color(0xFF0086FF),
    accentHover = Color(0xFF1A94FF),
    accentBorder = Color(0x24FFFFFF),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x290086FF),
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

private val DefaultPlatformTextStyle = PlatformTextStyle(includeFontPadding = false)

private fun keyVaultTypography(isDark: Boolean): Typography {
    val bodyTracking = if (isDark) 0.15.sp else 0.sp
    return Typography(
        displayLarge = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            platformStyle = DefaultPlatformTextStyle,
        ),
        displayMedium = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            platformStyle = DefaultPlatformTextStyle,
        ),
        displaySmall = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            platformStyle = DefaultPlatformTextStyle,
        ),
        headlineLarge = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 30.sp,
            lineHeight = 34.5.sp,
            letterSpacing = (-0.66).sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        headlineMedium = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 21.sp,
            lineHeight = 25.sp,
            letterSpacing = (-0.42).sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        headlineSmall = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 23.sp,
            letterSpacing = (-0.38).sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        titleLarge = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 23.sp,
            letterSpacing = (-0.38).sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        titleMedium = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 23.5.sp,
            letterSpacing = (-0.37).sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        titleSmall = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        bodyLarge = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.5.sp,
            letterSpacing = bodyTracking,
            platformStyle = DefaultPlatformTextStyle,
        ),
        bodyMedium = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 22.75.sp,
            letterSpacing = bodyTracking,
            platformStyle = DefaultPlatformTextStyle,
        ),
        bodySmall = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 19.5.sp,
            letterSpacing = bodyTracking,
            platformStyle = DefaultPlatformTextStyle,
        ),
        labelLarge = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        labelMedium = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 19.5.sp,
            platformStyle = DefaultPlatformTextStyle,
        ),
        labelSmall = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            platformStyle = DefaultPlatformTextStyle,
        ),
    )
}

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
    val dividerSoft by animateColorAsState(target.dividerSoft, colorSpec(), label = "dividerSoft")
    val ink by animateColorAsState(target.ink, colorSpec(), label = "ink")
    val inkSecondary by animateColorAsState(target.inkSecondary, colorSpec(), label = "inkSecondary")
    val inkMuted by animateColorAsState(target.inkMuted, colorSpec(), label = "inkMuted")
    val accent by animateColorAsState(target.accent, colorSpec(), label = "accent")
    val accentHover by animateColorAsState(target.accentHover, colorSpec(), label = "accentHover")
    val accentBorder by animateColorAsState(target.accentBorder, colorSpec(), label = "accentBorder")
    val accentSoft by animateColorAsState(target.accentSoft, colorSpec(), label = "accentSoft")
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
        dividerSoft = dividerSoft,
        ink = ink,
        inkSecondary = inkSecondary,
        inkMuted = inkMuted,
        accent = accent,
        accentHover = accentHover,
        accentBorder = accentBorder,
        accentSoft = accentSoft,
        danger = danger,
        dangerSoft = dangerSoft,
        warning = warning,
        warningSoft = warningSoft,
        backdrop = backdrop,
    )

    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = animatedColors.accent,
            onPrimary = animatedColors.onAccent,
            background = animatedColors.canvas,
            onBackground = animatedColors.ink,
            surface = animatedColors.surface,
            onSurface = animatedColors.ink,
            error = animatedColors.danger,
        )
    } else {
        lightColorScheme(
            primary = animatedColors.accent,
            onPrimary = animatedColors.onAccent,
            background = animatedColors.canvas,
            onBackground = animatedColors.ink,
            surface = animatedColors.surface,
            onSurface = animatedColors.ink,
            error = animatedColors.danger,
        )
    }

    CompositionLocalProvider(LocalKeyVaultColors provides animatedColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = keyVaultTypography(isDark),
        ) {
            content(isDark)
        }
    }
}
