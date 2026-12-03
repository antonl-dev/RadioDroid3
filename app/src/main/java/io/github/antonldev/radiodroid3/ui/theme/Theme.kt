package io.github.antonldev.radiodroid3.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.antonldev.radiodroid3.Utils

private val RadioBluePrimary = Color(0xFF125688)
private val RadioBlueOnPrimary = Color(0xFFFFFFFF)
private val RadioBluePrimaryContainer = Color(0xFFD0E4FF)
private val RadioBlueOnPrimaryContainer = Color(0xFF001D36)

private val RadioSecondary = Color(0xFF535F70)
private val RadioOnSecondary = Color(0xFFFFFFFF)
private val RadioSecondaryContainer = Color(0xFFD7E3F7)
private val RadioOnSecondaryContainer = Color(0xFF101C2B)

private val RadioTertiary = Color(0xFFE0347F)
private val RadioOnTertiary = Color(0xFFFFFFFF)
private val RadioTertiaryContainer = Color(0xFFFFD8E4)
private val RadioOnTertiaryContainer = Color(0xFF3E001D)

private val LightColorScheme = lightColorScheme(
    primary = RadioBluePrimary,
    onPrimary = RadioBlueOnPrimary,
    primaryContainer = RadioBluePrimaryContainer,
    onPrimaryContainer = RadioBlueOnPrimaryContainer,
    secondary = RadioSecondary,
    onSecondary = RadioOnSecondary,
    secondaryContainer = RadioSecondaryContainer,
    onSecondaryContainer = RadioOnSecondaryContainer,
    tertiary = RadioTertiary,
    onTertiary = RadioOnTertiary,
    tertiaryContainer = RadioTertiaryContainer,
    onTertiaryContainer = RadioOnTertiaryContainer,
    background = Color(0xFFFDFBFF),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFDFBFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFDFE2EB),
    onSurfaceVariant = Color(0xFF43474E)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9ECAFF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF00497D),
    onPrimaryContainer = Color(0xFFD0E4FF),
    secondary = Color(0xFFBBC7DB),
    onSecondary = Color(0xFF253140),
    secondaryContainer = Color(0xFF3B4858),
    onSecondaryContainer = Color(0xFFD7E3F7),
    tertiary = Color(0xFFFFB0C8),
    onTertiary = Color(0xFF650033),
    tertiaryContainer = Color(0xFF8E004A),
    onTertiaryContainer = Color(0xFFFFD8E4),
    background = Color(0xFF1A1C1E),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF1A1C1E),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C7CF)
)

@Composable
private fun shouldUseDarkTheme(): Boolean {
    val context = LocalContext.current
    val selected = Utils.getTheme(context)
    return when (selected) {
        androidx.compose.ui.res.stringResource(io.github.antonldev.radiodroid3.R.string.theme_dark) -> true
        androidx.compose.ui.res.stringResource(io.github.antonldev.radiodroid3.R.string.theme_light) -> false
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
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
