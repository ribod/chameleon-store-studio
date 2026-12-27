package org.jetbrains.kotlinconf.app

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.jetbrains.kotlinconf.theme.KotlinBlue
import org.jetbrains.kotlinconf.theme.KotlinCardBorder
import org.jetbrains.kotlinconf.theme.KotlinChipBackground
import org.jetbrains.kotlinconf.theme.KotlinDarkBackground
import org.jetbrains.kotlinconf.theme.KotlinDarkSurface
import org.jetbrains.kotlinconf.theme.KotlinLightBackground
import org.jetbrains.kotlinconf.theme.KotlinLightSurface
import org.jetbrains.kotlinconf.theme.KotlinOrange
import org.jetbrains.kotlinconf.theme.KotlinPurple
import org.jetbrains.kotlinconf.theme.KotlinTextPrimary
import org.jetbrains.kotlinconf.theme.KotlinTextSecondary

/** High-contrast (AA) light/dark tokens derived from the existing theme colors. */
@Immutable
internal data class ConferencePalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val navContainer: Color,
    val divider: Color,
) {
    fun trackColor(trackKey: String): Color = when (trackKey) {
        "keynote" -> if (isDark) Color(0xFFB394FF) else Color(0xFF5D34D6)
        "ui" -> if (isDark) Color(0xFFFF7A8D) else Color(0xFFB8263C)
        "language" -> if (isDark) Color(0xFF64B5F6) else Color(0xFF0D62A8)
        else -> textSecondary
    }
}

internal fun conferencePalette(dark: Boolean): ConferencePalette = if (dark) {
    ConferencePalette(
        isDark = true,
        background = KotlinDarkBackground,
        surface = KotlinDarkSurface,
        surfaceVariant = KotlinChipBackground,
        border = KotlinCardBorder,
        textPrimary = KotlinTextPrimary,
        textSecondary = KotlinTextSecondary,
        textMuted = Color(0xFF9696A0),
        accent = KotlinPurple,
        accentSoft = KotlinPurple.copy(alpha = 0.22f),
        onAccent = KotlinTextPrimary,
        navContainer = Color(0xFF1F1F24),
        divider = Color(0xFF2D2D34),
    )
} else {
    ConferencePalette(
        isDark = false,
        background = KotlinLightBackground,
        surface = KotlinLightSurface,
        surfaceVariant = Color(0xFFECECEF),
        border = Color(0xFFD9D9E0),
        textPrimary = KotlinDarkBackground,
        textSecondary = Color(0xFF4A4A54),
        textMuted = Color(0xFF5E5E68),
        accent = Color(0xFF6236E0),
        accentSoft = Color(0xFF6236E0).copy(alpha = 0.12f),
        onAccent = Color.White,
        navContainer = KotlinLightSurface,
        divider = Color(0xFFE0E0E6),
    )
}
