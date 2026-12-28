@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.core.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import com.materialkolor.DynamicMaterialExpressiveTheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicMaterialThemeState
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.rememberAppTheme
import com.sosauce.cinnamon.core.datastore.rememberPaletteStyle
import com.sosauce.cinnamon.core.datastore.rememberUseSystemFont
import com.sosauce.cinnamon.core.utils.CuteTheme
import com.sosauce.cinnamon.core.utils.toPaletteStyle

@Composable
fun CinnamonTheme(
    content: @Composable () -> Unit
) {

    val activity = LocalActivity.current
    val window = activity?.window

    val theme by rememberAppTheme()
    val isSystemInDarkTheme = isSystemInDarkTheme()



    val isDark = when (theme) {
        CuteTheme.SYSTEM -> isSystemInDarkTheme
        CuteTheme.DARK, CuteTheme.AMOLED -> true
        else -> false
    }
    val branded by com.sosauce.cinnamon.core.datastore.rememberPreference(
        com.sosauce.cinnamon.core.datastore.PreferencesKeys.CINXI_PALETTE, true)
    val seedColor = if (branded) androidx.compose.ui.graphics.Color(0xFF9082FF)
        else rememberSeedColor(isDark = isDark)

    val state = rememberDynamicMaterialThemeState(
        seedColor = ChatColor.color ?: seedColor,
        isDark = isDark,
        isAmoled = theme == CuteTheme.AMOLED,
        specVersion = ColorSpec.SpecVersion.SPEC_2025,
        style = com.sosauce.cinnamon.core.utils.CutePaletteStyle.TONAL_SPOT.toPaletteStyle()
    )

    LaunchedEffect(isDark) {
        if (window == null) return@LaunchedEffect

        SystemUiController.setSystemBarsColors(
            window = window,
            isLight = !isDark
        )
    }


    val percent by com.sosauce.cinnamon.core.datastore.rememberPreference(
        com.sosauce.cinnamon.core.datastore.PreferencesKeys.FONT_PERCENT, 100)
    val system = androidx.compose.ui.platform.LocalDensity.current
    val scaled = androidx.compose.runtime.remember(system, percent) {
        if (percent == 100) system else androidx.compose.ui.unit.Density(
            system.density, system.fontScale * percent.coerceIn(85,130) / 100f)
    }
    DynamicMaterialExpressiveTheme(
        state = state,
        motionScheme = androidx.compose.runtime.remember { MotionScheme.standard() },
        typography = androidx.compose.runtime.remember { Typography() }
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides scaled) {
            CinxiStyle(isDark, theme == CuteTheme.AMOLED, branded, ChatColor.color == null, content)
        }
    }

}

val googleSansFlexFontFamily = FontFamily.SansSerif
fun sansFlexCustomWidth(width: Float): FontFamily = FontFamily.SansSerif

val GoogleSansFlexTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = googleSansFlexFontFamily),
        displayMedium = displayMedium.copy(fontFamily = googleSansFlexFontFamily),
        displaySmall = displaySmall.copy(fontFamily = googleSansFlexFontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = googleSansFlexFontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = googleSansFlexFontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = googleSansFlexFontFamily),
        titleLarge = titleLarge.copy(fontFamily = googleSansFlexFontFamily),
        titleMedium = titleMedium.copy(fontFamily = googleSansFlexFontFamily),
        titleSmall = titleSmall.copy(fontFamily = googleSansFlexFontFamily),
        bodyLarge = bodyLarge.copy(fontFamily = googleSansFlexFontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = googleSansFlexFontFamily),
        bodySmall = bodySmall.copy(fontFamily = googleSansFlexFontFamily),
        labelLarge = labelLarge.copy(fontFamily = googleSansFlexFontFamily),
        labelMedium = labelMedium.copy(fontFamily = googleSansFlexFontFamily),
        labelSmall = labelSmall.copy(fontFamily = googleSansFlexFontFamily),
        displayLargeEmphasized = displayLargeEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        displayMediumEmphasized = displayMediumEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        displaySmallEmphasized = displaySmallEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        headlineLargeEmphasized = headlineLargeEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        headlineMediumEmphasized = headlineMediumEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        headlineSmallEmphasized = headlineSmallEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        titleLargeEmphasized = titleLargeEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        titleMediumEmphasized = titleMediumEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        titleSmallEmphasized = titleSmallEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        bodyLargeEmphasized = bodyLargeEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        bodyMediumEmphasized = bodyMediumEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        bodySmallEmphasized = bodySmallEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        labelLargeEmphasized = labelLargeEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        labelMediumEmphasized = labelMediumEmphasized.copy(fontFamily = googleSansFlexFontFamily),
        labelSmallEmphasized = labelSmallEmphasized.copy(fontFamily = googleSansFlexFontFamily)
    )
}
