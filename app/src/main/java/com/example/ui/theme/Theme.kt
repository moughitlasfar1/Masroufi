package com.example.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class AccentPaletteSpec(
    val key: String,
    val labelFr: String,
    val primaryDark: Color,
    val onPrimaryDark: Color,
    val primaryContainerDark: Color,
    val onPrimaryContainerDark: Color,
    val primaryLight: Color,
    val primaryContainerLight: Color,
    val onPrimaryContainerLight: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val swatchColor: Color
) {
    fun localizedLabel(lang: String): String = when (key) {
        "emerald" -> when (lang) {
            "ar" -> "زمردي"
            "darija" -> "زمردي"
            "en" -> "Emerald"
            else -> "Émeraude"
        }
        "majorelle" -> when (lang) {
            "ar" -> "نيلي (Indigo)"
            "darija" -> "نيلي (Indigo)"
            "en" -> "Indigo"
            else -> "Indigo"
        }
        "amber" -> when (lang) {
            "ar" -> "ذهبي"
            "darija" -> "ذهبي"
            "en" -> "Gold"
            else -> "Or"
        }
        "dynamic" -> when (lang) {
            "ar" -> "ديناميكي (Material You)"
            "darija" -> "ديناميكي (Material You)"
            "en" -> "Material You"
            else -> "Material You"
        }
        else -> labelFr
    }
}

val MasroufiPalettes = listOf(
    AccentPaletteSpec(
        key = "emerald",
        labelFr = "Émeraude",
        primaryDark = Color(0xFF22C58B),
        onPrimaryDark = Color(0xFF04261A),
        primaryContainerDark = Color(0xFF133329),
        onPrimaryContainerDark = Color(0xFFD5F9EA),
        primaryLight = Color(0xFF0A734E),
        primaryContainerLight = Color(0xFFD9F7EB),
        onPrimaryContainerLight = Color(0xFF063C29),
        heroStart = Color(0xFF0E3A2D),
        heroMid = Color(0xFF102A24),
        heroEnd = Color(0xFF0E181C),
        swatchColor = Color(0xFF22C58B)
    ),
    AccentPaletteSpec(
        key = "majorelle",
        labelFr = "Émeraude",
        primaryDark = Color(0xFF22C58B),
        onPrimaryDark = Color(0xFF04261A),
        primaryContainerDark = Color(0xFF133329),
        onPrimaryContainerDark = Color(0xFFD5F9EA),
        primaryLight = Color(0xFF0A734E),
        primaryContainerLight = Color(0xFFD9F7EB),
        onPrimaryContainerLight = Color(0xFF063C29),
        heroStart = Color(0xFF0E3A2D),
        heroMid = Color(0xFF102A24),
        heroEnd = Color(0xFF0E181C),
        swatchColor = Color(0xFF22C58B)
    ),
    AccentPaletteSpec(
        key = "amber",
        labelFr = "Or",
        primaryDark = Color(0xFFF59E0B),
        onPrimaryDark = Color(0xFF331B02),
        primaryContainerDark = Color(0xFF3A280E),
        onPrimaryContainerDark = Color(0xFFFEF3C7),
        primaryLight = Color(0xFFB45309),
        primaryContainerLight = Color(0xFFFEF3C7),
        onPrimaryContainerLight = Color(0xFF451A03),
        heroStart = Color(0xFF4A2E0D),
        heroMid = Color(0xFF2F2112),
        heroEnd = Color(0xFF16161B),
        swatchColor = Color(0xFFF59E0B)
    )
)

fun paletteForKey(key: String): AccentPaletteSpec {
    val normalized = when (key.trim().lowercase()) {
        "indigo", "majorelle" -> "majorelle"
        "amber", "or", "gold" -> "amber"
        "emerald", "emeraude" -> "emerald"
        else -> key
    }
    return MasroufiPalettes.find { it.key == normalized } ?: MasroufiPalettes.first()
}

fun heroGradientColors(accentPalette: String, isOverBudget: Boolean): List<Color> {
    if (isOverBudget) {
        return listOf(Color(0xFF4A1822), Color(0xFF2B141C), Color(0xFF16151C))
    }
    val spec = paletteForKey(accentPalette)
    return listOf(spec.heroStart, spec.heroMid, spec.heroEnd)
}

/**
 * Computes WCAG 2.1 relative luminance and contrast ratio (1.0 .. 21.0) between [foreground] and [background].
 */
fun wcagContrastRatio(foreground: Color, background: Color): Double {
    fun channelLum(c: Float): Double {
        val v = c.toDouble().coerceIn(0.0, 1.0)
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    val lum1 = 0.2126 * channelLum(foreground.red) + 0.7152 * channelLum(foreground.green) + 0.0722 * channelLum(foreground.blue)
    val lum2 = 0.2126 * channelLum(background.red) + 0.7152 * channelLum(background.green) + 0.0722 * channelLum(background.blue)
    val lighter = max(lum1, lum2)
    val darker = min(lum1, lum2)
    return (lighter + 0.05) / (darker + 0.05)
}

val ExpressiveShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(36.dp)
)

@Composable
fun MasroufiTheme(
    darkTheme: Boolean = false,
    accentPalette: String = "emerald",
    language: String = "fr",
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val useDynamicColor = accentPalette.trim().equals("dynamic", ignoreCase = true) &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val spec = paletteForKey(accentPalette)
    val colorScheme = when {
        useDynamicColor && darkTheme -> dynamicDarkColorScheme(context)
        useDynamicColor && !darkTheme -> dynamicLightColorScheme(context)
        darkTheme -> darkColorScheme(
            primary = spec.primaryDark,
            onPrimary = spec.onPrimaryDark,
            primaryContainer = spec.primaryContainerDark,
            onPrimaryContainer = spec.onPrimaryContainerDark,
            secondary = AccentEmerald,
            onSecondary = Color(0xFF04261A),
            secondaryContainer = MasroufiSurfaceContainerHighDark,
            onSecondaryContainer = MasroufiOnSurfaceDark,
            tertiary = AccentAmber,
            onTertiary = Color(0xFF331B02),
            tertiaryContainer = Color(0xFF2A2113),
            onTertiaryContainer = Color(0xFFFEF3C7),
            background = MasroufiSurfaceDark,
            onBackground = MasroufiOnSurfaceDark,
            surface = MasroufiSurfaceDark,
            onSurface = MasroufiOnSurfaceDark,
            surfaceVariant = MasroufiSurfaceContainerHighDark,
            onSurfaceVariant = MasroufiOnSurfaceVariantDark,
            surfaceTint = Color.Transparent,
            inverseSurface = Color(0xFFE8EEF7),
            inverseOnSurface = Color(0xFF0B0F14),
            inversePrimary = spec.primaryLight,
            scrim = Color(0xCC000000),
            surfaceContainerLowest = Color(0xFF080B0F),
            surfaceContainerLow = Color(0xFF0F141C),
            surfaceContainer = MasroufiSurfaceContainerDark,
            surfaceContainerHigh = MasroufiSurfaceContainerHighDark,
            surfaceContainerHighest = MasroufiSurfaceContainerHighestDark,
            outline = Color.White.copy(alpha = 0.10f),
            outlineVariant = MasroufiBorderSubtleDark,
            error = MasroufiErrorDark,
            errorContainer = MasroufiErrorContainerDark,
            onError = Color(0xFF3E0A14),
            onErrorContainer = Color(0xFFFFE4E7)
        )
        else -> lightColorScheme(
            primary = spec.primaryLight,
            onPrimary = Color.White,
            primaryContainer = spec.primaryContainerLight,
            onPrimaryContainer = spec.onPrimaryContainerLight,
            secondary = Color(0xFF118A60),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFD9F7EB),
            onSecondaryContainer = Color(0xFF063C29),
            tertiary = Color(0xFFB45309),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFEF3C7),
            onTertiaryContainer = Color(0xFF78350F),
            background = MasroufiSurfaceLight,
            onBackground = MasroufiOnSurfaceLight,
            surface = MasroufiSurfaceLight,
            onSurface = MasroufiOnSurfaceLight,
            surfaceVariant = MasroufiSurfaceContainerHighLight,
            onSurfaceVariant = MasroufiOnSurfaceVariantLight,
            surfaceTint = Color.Transparent,
            inverseSurface = Color(0xFF131922),
            inverseOnSurface = Color(0xFFF6F8FB),
            inversePrimary = spec.primaryDark,
            scrim = Color(0x99000000),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF6F8FB),
            surfaceContainer = MasroufiSurfaceContainerLight,
            surfaceContainerHigh = MasroufiSurfaceContainerHighLight,
            surfaceContainerHighest = MasroufiSurfaceContainerHighestLight,
            outline = Color.Black.copy(alpha = 0.12f),
            outlineVariant = MasroufiBorderSubtleLight,
            error = MasroufiErrorLight,
            errorContainer = MasroufiErrorContainerLight,
            onError = Color.White,
            onErrorContainer = Color(0xFF7A1522)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typographyForLanguage(language),
        shapes = ExpressiveShapes,
        content = content
    )
}
