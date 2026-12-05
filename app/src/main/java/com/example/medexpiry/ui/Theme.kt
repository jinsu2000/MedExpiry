package com.example.medexpiry.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 是否"减少动画"。默认 false；在无障碍设置里打开后，
 * 界面应避免循环/脉冲动效（光敏性癫痫与认知负荷考虑）。
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * 应用主题。
 *
 * 三件与长者相关的事：
 * 1. **字号整体放大**：M3 默认正文 14sp，长者普遍不够用；这里正文 18sp、标题 22–28sp。
 * 2. **高对比配色可选**：不是"更鲜艳"，而是把前景/背景推到接近极值，低视力者能分辨。
 * 3. **减少动画开关**：通过 CompositionLocal 下发，界面自行决定是否播放动效。
 */
@Composable
fun MedExpiryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        highContrast && darkTheme -> HighContrastDarkColors
        highContrast -> HighContrastLightColors
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ElderlyTypography,
            content = content,
        )
    }
}

/** 放大后的字号体系：正文最小 16sp，主要操作文字 18sp */
private val ElderlyTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontSize = 38.sp, lineHeight = 46.sp),
        headlineLarge = headlineLarge.copy(fontSize = 34.sp, lineHeight = 42.sp),
        headlineMedium = headlineMedium.copy(fontSize = 30.sp, lineHeight = 38.sp),
        headlineSmall = headlineSmall.copy(fontSize = 26.sp, lineHeight = 34.sp),
        titleLarge = style(titleLarge, 26),
        titleMedium = style(titleMedium, 22),
        titleSmall = style(titleSmall, 19),
        bodyLarge = style(bodyLarge, 20),
        bodyMedium = style(bodyMedium, 18),
        bodySmall = style(bodySmall, 16),
        labelLarge = style(labelLarge, 18),
        labelMedium = style(labelMedium, 16),
        labelSmall = style(labelSmall, 14),
    )
}

private fun style(base: TextStyle, size: Int): TextStyle =
    base.copy(fontSize = size.sp, lineHeight = (size * 1.35f).sp)

/** 高对比浅色：黑字白底 + 深蓝主色，正文对比度远超 4.5:1 */
private val HighContrastLightColors = lightColorScheme(
    primary = Color(0xFF00336B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF1F3A00),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4F0D0),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFF5B2E00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE0B8),
    onTertiaryContainer = Color(0xFF000000),
    error = Color(0xFF8B0000),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF000000),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFF1A1A1A),
    outline = Color(0xFF000000),
    outlineVariant = Color(0xFF4A4A4A),
)

/** 高对比深色：白字黑底 */
private val HighContrastDarkColors = darkColorScheme(
    primary = Color(0xFF9EC8FF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF00336B),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFBFE090),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF1F3A00),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFFFC07A),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF5B2E00),
    onTertiaryContainer = Color(0xFFFFFFFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF8B0000),
    onErrorContainer = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFFEDEDED),
    outline = Color(0xFFFFFFFF),
    outlineVariant = Color(0xFFB0B0B0),
)

/** 给需要粗体的标题统一用 */
internal val StrongTitleWeight = FontWeight.SemiBold
