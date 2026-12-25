package com.turbotv.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.turbotv.player.data.model.AppThemeId

/** Signature semantic colors mandated by user design spec */
object TurboColors {
    /** Active / selected setting pill & checkmark */
    val ActiveBlue = Color(0xFF2563EB)
    val ActiveBlueLight = Color(0xFF60A5FA)
    /** Any download button across the entire app */
    val DownloadOrange = Color(0xFFF97316)
    val DownloadOrangeDark = Color(0xFFEA580C)
    val SuccessGreen = Color(0xFF10B981)
    val WarningAmber = Color(0xFFF59E0B)
    val DangerRed = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val BorderSubtle = Color(0xFF243044)
}

data class TurboPalette(
    val themeId: AppThemeId,
    val primary: Color,
    val accent: Color,
    val background: Color,
    val surface: Color,
    val card: Color
)

val LocalTurboPalette = staticCompositionLocalOf {
    TurboPalette(
        themeId = AppThemeId.ELECTRIC_BLUE,
        primary = Color(AppThemeId.ELECTRIC_BLUE.primaryHex),
        accent = Color(AppThemeId.ELECTRIC_BLUE.accentHex),
        background = Color(AppThemeId.ELECTRIC_BLUE.bgHex),
        surface = Color(AppThemeId.ELECTRIC_BLUE.surfaceHex),
        card = Color(AppThemeId.ELECTRIC_BLUE.cardHex)
    )
}

@Composable
fun TurboTvTheme(
    themeId: AppThemeId,
    content: @Composable () -> Unit
) {
    val palette = TurboPalette(
        themeId = themeId,
        primary = Color(themeId.primaryHex),
        accent = Color(themeId.accentHex),
        background = Color(themeId.bgHex),
        surface = Color(themeId.surfaceHex),
        card = Color(themeId.cardHex)
    )

    val scheme = darkColorScheme(
        primary = palette.primary,
        secondary = palette.accent,
        background = palette.background,
        surface = palette.surface,
        surfaceVariant = palette.card,
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = TurboColors.TextPrimary,
        onSurface = TurboColors.TextPrimary,
        onSurfaceVariant = TurboColors.TextSecondary,
        error = TurboColors.DangerRed
    )

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTurboPalette provides palette
    ) {
        MaterialTheme(
            colorScheme = scheme,
            content = content
        )
    }
}
