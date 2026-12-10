package com.pokerlanka.mixtube.ui.startup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import com.pokerlanka.mixtube.data.local.AppFontPreferences
import com.pokerlanka.mixtube.data.local.LocalDataManager
import com.pokerlanka.mixtube.ui.components.shared.LocalClassicLoadingIndicator
import com.pokerlanka.mixtube.ui.components.shared.LocalMarqueeEnabled
import com.pokerlanka.mixtube.ui.components.shared.LocalSkeletonGradientEnabled
import com.pokerlanka.mixtube.ui.theme.CustomTheme
import com.pokerlanka.mixtube.ui.theme.MixTubeFontFamily
import com.pokerlanka.mixtube.ui.theme.MixTubeTheme
import com.pokerlanka.mixtube.ui.theme.ThemeMode
import com.pokerlanka.mixtube.ui.theme.ThemeVariant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Every stored theme choice the root theme needs, read as one value so the first frame has all of them. */
@Immutable
data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeVariant: ThemeVariant = ThemeVariant.DARK,
    val customTheme: CustomTheme? = null,
    val systemLightThemeMode: ThemeMode = ThemeMode.DARK,
    val systemDarkThemeMode: ThemeMode = ThemeMode.DARK,
    val systemDarkThemeVariant: ThemeVariant = ThemeVariant.DARK,
    val fontFamily: FontFamily = MixTubeFontFamily,
    val skeletonGradient: Boolean = false,
    val marqueeEnabled: Boolean = true,
    val classicLoadingIndicator: Boolean = false,
)

fun LocalDataManager.themeSettings(fonts: AppFontPreferences): Flow<ThemeSettings> =
    combine(themeMode, themeVariant, activeCustomTheme, systemLightThemeMode, systemDarkThemeMode) { mode, variant, custom, light, dark ->
        ThemeSettings(mode, variant, custom, light, dark)
    }.combine(systemDarkThemeVariant) { settings, darkVariant -> settings.copy(systemDarkThemeVariant = darkVariant) }
        .combine(fonts.fontFamily) { settings, family -> settings.copy(fontFamily = family) }
        .combine(skeletonGradient) { settings, gradient -> settings.copy(skeletonGradient = gradient) }
        .combine(marqueeEnabled) { settings, marquee -> settings.copy(marqueeEnabled = marquee) }
        .combine(classicLoadingIndicator) { settings, classic -> settings.copy(classicLoadingIndicator = classic) }

@Composable
fun MixTubeTheme(
    settings: ThemeSettings,
    content: @Composable () -> Unit,
) = MixTubeTheme(
    themeMode = settings.themeMode,
    themeVariant = settings.themeVariant,
    customTheme = settings.customTheme,
    systemLightThemeMode = settings.systemLightThemeMode,
    systemDarkThemeMode = settings.systemDarkThemeMode,
    systemDarkThemeVariant = settings.systemDarkThemeVariant,
    fontFamily = settings.fontFamily,
    content = {
        CompositionLocalProvider(
            LocalSkeletonGradientEnabled provides settings.skeletonGradient,
            LocalMarqueeEnabled provides settings.marqueeEnabled,
            LocalClassicLoadingIndicator provides settings.classicLoadingIndicator,
            content = content,
        )
    },
)
