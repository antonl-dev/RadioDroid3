package io.github.antonldev.radiodroid3.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.Utils

private data class AccentPalette(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSecondaryContainer: Color,
    val lightOnSecondaryContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkSecondaryContainer: Color,
    val darkOnSecondaryContainer: Color
)

private val accentPalettes: Map<AccentColor, AccentPalette> = mapOf(
    AccentColor.BLUE to AccentPalette(
        lightPrimary = Color(0xFF125688),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFD0E4FF),
        lightOnPrimaryContainer = Color(0xFF001D36),
        lightSecondaryContainer = Color(0xFFD7E3F7),
        lightOnSecondaryContainer = Color(0xFF101C2B),
        darkPrimary = Color(0xFF9ECAFF),
        darkOnPrimary = Color(0xFF003258),
        darkPrimaryContainer = Color(0xFF00497D),
        darkOnPrimaryContainer = Color(0xFFD0E4FF),
        darkSecondaryContainer = Color(0xFF3B4858),
        darkOnSecondaryContainer = Color(0xFFD7E3F7)
    ),
    AccentColor.GREEN to AccentPalette(
        lightPrimary = Color(0xFF2E7D32),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFC8E6C9),
        lightOnPrimaryContainer = Color(0xFF002106),
        lightSecondaryContainer = Color(0xFFD5E8D0),
        lightOnSecondaryContainer = Color(0xFF102010),
        darkPrimary = Color(0xFF81C784),
        darkOnPrimary = Color(0xFF00390A),
        darkPrimaryContainer = Color(0xFF1B5E20),
        darkOnPrimaryContainer = Color(0xFFC8E6C9),
        darkSecondaryContainer = Color(0xFF384B36),
        darkOnSecondaryContainer = Color(0xFFD5E8D0)
    ),
    AccentColor.YELLOW to AccentPalette(
        lightPrimary = Color(0xFF8D6E00),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFFFE082),
        lightOnPrimaryContainer = Color(0xFF261A00),
        lightSecondaryContainer = Color(0xFFF2E1B5),
        lightOnSecondaryContainer = Color(0xFF221B04),
        darkPrimary = Color(0xFFFBC02D),
        darkOnPrimary = Color(0xFF3F2E00),
        darkPrimaryContainer = Color(0xFF5B4300),
        darkOnPrimaryContainer = Color(0xFFFFE082),
        darkSecondaryContainer = Color(0xFF4F462A),
        darkOnSecondaryContainer = Color(0xFFF2E1B5)
    ),
    AccentColor.PURPLE to AccentPalette(
        lightPrimary = Color(0xFF6750A4),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFEADDFF),
        lightOnPrimaryContainer = Color(0xFF21005D),
        lightSecondaryContainer = Color(0xFFE8DEF8),
        lightOnSecondaryContainer = Color(0xFF1D192B),
        darkPrimary = Color(0xFFD0BCFF),
        darkOnPrimary = Color(0xFF381E72),
        darkPrimaryContainer = Color(0xFF4F378B),
        darkOnPrimaryContainer = Color(0xFFEADDFF),
        darkSecondaryContainer = Color(0xFF4A4458),
        darkOnSecondaryContainer = Color(0xFFE8DEF8)
    ),
    AccentColor.TEAL to AccentPalette(
        lightPrimary = Color(0xFF006A6A),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFF9CF1F1),
        lightOnPrimaryContainer = Color(0xFF002020),
        lightSecondaryContainer = Color(0xFFCCE8E7),
        lightOnSecondaryContainer = Color(0xFF051F1F),
        darkPrimary = Color(0xFF4FD8EB),
        darkOnPrimary = Color(0xFF003737),
        darkPrimaryContainer = Color(0xFF004F4F),
        darkOnPrimaryContainer = Color(0xFF9CF1F1),
        darkSecondaryContainer = Color(0xFF324B4B),
        darkOnSecondaryContainer = Color(0xFFCCE8E7)
    ),
    AccentColor.RED to AccentPalette(
        lightPrimary = Color(0xFFB3261E),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFF9DEDC),
        lightOnPrimaryContainer = Color(0xFF410E0B),
        lightSecondaryContainer = Color(0xFFF4DCD8),
        lightOnSecondaryContainer = Color(0xFF2C1513),
        darkPrimary = Color(0xFFF2B8B5),
        darkOnPrimary = Color(0xFF601410),
        darkPrimaryContainer = Color(0xFF8C1D18),
        darkOnPrimaryContainer = Color(0xFFF9DEDC),
        darkSecondaryContainer = Color(0xFF533F3D),
        darkOnSecondaryContainer = Color(0xFFF4DCD8)
    )
)

fun accentSwatchColors(accent: AccentColor, context: Context): Pair<Color, Color> =
    if (accent == AccentColor.SYSTEM) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicLightColorScheme(context).primary to dynamicDarkColorScheme(context).primary
        } else {
            val fallback = accentPalettes.getValue(AccentColor.BLUE)
            fallback.lightPrimary to fallback.darkPrimary
        }
    } else {
        val palette = accentPalettes.getValue(accent)
        palette.lightPrimary to palette.darkPrimary
    }

private val LightSecondary = Color(0xFF535F70)
private val LightOnSecondary = Color(0xFFFFFFFF)
private val LightTertiary = Color(0xFFE0347F)
private val LightOnTertiary = Color(0xFFFFFFFF)
private val LightTertiaryContainer = Color(0xFFFFD8E4)
private val LightOnTertiaryContainer = Color(0xFF3E001D)
private val LightBackground = Color(0xFFFDFBFF)
private val LightOnBackground = Color(0xFF1A1C1E)
private val LightSurfaceVariant = Color(0xFFDFE2EB)
private val LightOnSurfaceVariant = Color(0xFF43474E)

private val DarkSecondary = Color(0xFFBBC7DB)
private val DarkOnSecondary = Color(0xFF253140)
private val DarkTertiary = Color(0xFFFFB0C8)
private val DarkOnTertiary = Color(0xFF650033)
private val DarkTertiaryContainer = Color(0xFF8E004A)
private val DarkOnTertiaryContainer = Color(0xFFFFD8E4)
private val DarkBackground = Color(0xFF1A1C1E)
private val DarkOnBackground = Color(0xFFE2E2E6)
private val DarkSurfaceVariant = Color(0xFF43474E)
private val DarkOnSurfaceVariant = Color(0xFFC3C7CF)

private fun buildLightColorScheme(accent: AccentColor): ColorScheme {
    val p = accentPalettes[accent] ?: accentPalettes.getValue(AccentColor.BLUE)
    return lightColorScheme(
        primary = p.lightPrimary,
        onPrimary = p.lightOnPrimary,
        primaryContainer = p.lightPrimaryContainer,
        onPrimaryContainer = p.lightOnPrimaryContainer,
        secondary = LightSecondary,
        onSecondary = LightOnSecondary,
        secondaryContainer = p.lightSecondaryContainer,
        onSecondaryContainer = p.lightOnSecondaryContainer,
        tertiary = LightTertiary,
        onTertiary = LightOnTertiary,
        tertiaryContainer = LightTertiaryContainer,
        onTertiaryContainer = LightOnTertiaryContainer,
        background = LightBackground,
        onBackground = LightOnBackground,
        surface = LightBackground,
        onSurface = LightOnBackground,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = LightOnSurfaceVariant
    )
}

private fun buildDarkColorScheme(accent: AccentColor): ColorScheme {
    val p = accentPalettes[accent] ?: accentPalettes.getValue(AccentColor.BLUE)
    return darkColorScheme(
        primary = p.darkPrimary,
        onPrimary = p.darkOnPrimary,
        primaryContainer = p.darkPrimaryContainer,
        onPrimaryContainer = p.darkOnPrimaryContainer,
        secondary = DarkSecondary,
        onSecondary = DarkOnSecondary,
        secondaryContainer = p.darkSecondaryContainer,
        onSecondaryContainer = p.darkOnSecondaryContainer,
        tertiary = DarkTertiary,
        onTertiary = DarkOnTertiary,
        tertiaryContainer = DarkTertiaryContainer,
        onTertiaryContainer = DarkOnTertiaryContainer,
        background = DarkBackground,
        onBackground = DarkOnBackground,
        surface = DarkBackground,
        onSurface = DarkOnBackground,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = DarkOnSurfaceVariant
    )
}

@Composable
private fun shouldUseDarkTheme(): Boolean {
    val context = LocalContext.current
    val selected = Utils.getTheme(context)
    return when (selected) {
        stringResource(R.string.theme_dark) -> true
        stringResource(R.string.theme_light) -> false
        else -> isSystemInDarkTheme()
    }
}

@Composable
fun RadioDroidTheme(
    darkTheme: Boolean = shouldUseDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val selectedAccent = AccentColorConfig.getSelected(context)
    val colorScheme = when {
        selectedAccent == AccentColor.SYSTEM && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> buildDarkColorScheme(selectedAccent)
        else -> buildLightColorScheme(selectedAccent)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
