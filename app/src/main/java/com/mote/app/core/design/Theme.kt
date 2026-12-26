package com.mote.app.core.design

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.mote.app.core.preferences.AppearanceMode
import com.mote.app.core.preferences.ThemeStyle
import com.mote.app.core.preferences.UiSettings

/**
 * Everything the Mote components need beyond what Material's ColorScheme offers. One instance per
 * (theme style, light/dark) pair; recomposition on change is what makes theme switching instant.
 */
@Immutable
class MoteStyle(
    val style: ThemeStyle,
    val dark: Boolean,
    val background: Brush,
    val cardBrush: Brush,
    val cardShape: Shape,
    val cardBorder: BorderStroke?,
    val buttonShape: Shape,
    val chipShape: Shape,
    val accent: Color,
    val onAccent: Color,
    val onSurface: Color,
    val subtle: Color,
    val outline: Color,
    val dotHeadings: Boolean,
    val reduceMotion: Boolean
)

val LocalMoteStyle = staticCompositionLocalOf<MoteStyle> {
    error("MoteStyle not provided. Wrap content in MoteTheme.")
}

// ---- Palettes -------------------------------------------------------------------------------

private val NothingDark = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    secondary = Color(0xFFBDBDBD),
    onSecondary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF0E0E0E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFF9A9A9A),
    outline = Color(0xFF555555),
    outlineVariant = Color(0xFF2A2A2A),
    error = Color(0xFFFF453A)
)

private val NothingLight = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    secondary = Color(0xFF444444),
    onSecondary = Color.White,
    background = Color(0xFFF4F4F4),
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFEAEAEA),
    onSurfaceVariant = Color(0xFF666666),
    outline = Color(0xFFAAAAAA),
    outlineVariant = Color(0xFFDDDDDD),
    error = Color(0xFFD70015)
)

private val GlassDark = darkColorScheme(
    primary = Color(0xFF9CC9FF),
    onPrimary = Color(0xFF06101F),
    secondary = Color(0xFFC3B5FF),
    onSecondary = Color(0xFF110A2B),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFF2F5FF),
    surface = Color(0xFF141A33),
    onSurface = Color(0xFFF2F5FF),
    surfaceVariant = Color(0xFF232B4D),
    onSurfaceVariant = Color(0xFFB8C0E0),
    outline = Color(0x66FFFFFF),
    outlineVariant = Color(0x33FFFFFF),
    error = Color(0xFFFF8A80)
)

private val GlassLight = lightColorScheme(
    primary = Color(0xFF3D5AFE),
    onPrimary = Color.White,
    secondary = Color(0xFF7C4DFF),
    onSecondary = Color.White,
    background = Color(0xFFEAF1FF),
    onBackground = Color(0xFF0D1330),
    surface = Color(0xFFF6F8FF),
    onSurface = Color(0xFF0D1330),
    surfaceVariant = Color(0xFFDDE5FA),
    onSurfaceVariant = Color(0xFF47507A),
    outline = Color(0x66263066),
    outlineVariant = Color(0x33263066),
    error = Color(0xFFB3261E)
)

private fun colorSchemeFor(context: Context, style: ThemeStyle, dark: Boolean): ColorScheme {
    return when (style) {
        ThemeStyle.NOTHING -> if (dark) NothingDark else NothingLight
        ThemeStyle.GLASS -> if (dark) GlassDark else GlassLight
        ThemeStyle.MATERIAL_YOU -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            else -> if (dark) darkColorScheme() else lightColorScheme()
        }
    }
}

private fun styleFor(
    style: ThemeStyle,
    dark: Boolean,
    scheme: ColorScheme,
    reduceMotion: Boolean
): MoteStyle {
    return when (style) {
        ThemeStyle.NOTHING -> MoteStyle(
            style = style,
            dark = dark,
            background = SolidColor(scheme.background),
            cardBrush = SolidColor(scheme.surface),
            cardShape = RoundedCornerShape(20.dp),
            cardBorder = BorderStroke(1.dp, if (dark) Color(0x33FFFFFF) else Color(0x22000000)),
            buttonShape = RoundedCornerShape(50),
            chipShape = RoundedCornerShape(50),
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            onSurface = scheme.onSurface,
            subtle = scheme.onSurfaceVariant,
            outline = scheme.outline,
            dotHeadings = true,
            reduceMotion = reduceMotion
        )

        ThemeStyle.GLASS -> MoteStyle(
            style = style,
            dark = dark,
            background = if (dark) {
                Brush.verticalGradient(listOf(Color(0xFF0B1020), Color(0xFF1A1240), Color(0xFF08182B)))
            } else {
                Brush.verticalGradient(listOf(Color(0xFFE6EEFF), Color(0xFFF3E9FF), Color(0xFFE3F6F1)))
            },
            cardBrush = if (dark) {
                Brush.verticalGradient(listOf(Color(0x2EFFFFFF), Color(0x0FFFFFFF)))
            } else {
                Brush.verticalGradient(listOf(Color(0xB8FFFFFF), Color(0x73FFFFFF)))
            },
            cardShape = RoundedCornerShape(26.dp),
            cardBorder = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    if (dark) listOf(Color(0x80FFFFFF), Color(0x1AFFFFFF))
                    else listOf(Color(0xE6FFFFFF), Color(0x66FFFFFF))
                )
            ),
            buttonShape = RoundedCornerShape(18.dp),
            chipShape = RoundedCornerShape(14.dp),
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            onSurface = scheme.onSurface,
            subtle = scheme.onSurfaceVariant,
            outline = scheme.outline,
            dotHeadings = false,
            reduceMotion = reduceMotion
        )

        ThemeStyle.MATERIAL_YOU -> MoteStyle(
            style = style,
            dark = dark,
            background = SolidColor(scheme.background),
            cardBrush = SolidColor(scheme.surfaceContainerHigh),
            cardShape = RoundedCornerShape(28.dp),
            cardBorder = null,
            buttonShape = RoundedCornerShape(50),
            chipShape = RoundedCornerShape(12.dp),
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            onSurface = scheme.onSurface,
            subtle = scheme.onSurfaceVariant,
            outline = scheme.outline,
            dotHeadings = false,
            reduceMotion = reduceMotion
        )
    }
}

private fun Typography.withFamily(f: FontFamily): Typography = Typography(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f)
)

@Composable
fun MoteTheme(settings: UiSettings, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.appearance) {
        AppearanceMode.SYSTEM -> systemDark
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = remember(settings.style, dark) { colorSchemeFor(context, settings.style, dark) }
    val moteStyle = remember(settings.style, dark, scheme, settings.reduceMotion) {
        styleFor(settings.style, dark, scheme, settings.reduceMotion)
    }
    val typography = remember(settings.style) {
        when (settings.style) {
            ThemeStyle.NOTHING -> Typography().withFamily(FontFamily.Monospace)
            else -> Typography()
        }
    }

    // Keep status/navigation bar icon contrast in sync with the in-app light/dark choice.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(LocalMoteStyle provides moteStyle) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = Shapes(),
            content = content
        )
    }
}
