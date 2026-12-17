@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package dev.snag.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.snag.app.R
import dev.snag.app.SnagApplication

// Figtree (SIL Open Font License) — the "Optimistic Glass" typeface.
private val Figtree = FontFamily(
    Font(
        R.font.figtree,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        R.font.figtree,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        R.font.figtree,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        R.font.figtree,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        R.font.figtree,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFFF5A1F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE6DC),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFFFF5A1F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE6DC),
    onSecondaryContainer = Color(0xFF111111),
    background = Color(0xFFFDFDFB),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFDFDFB),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFF7F6F0),
    onSurfaceVariant = Color(0xFF5E5E5E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFAF6),
    surfaceContainer = Color(0xFFF7F6F0),
    surfaceContainerHigh = Color(0xFFF1EFE7),
    surfaceContainerHighest = Color(0xFFEAE7DC),
    outline = Color(0xFFE8E3D8),
    outlineVariant = Color(0xFFE8E3D8),
    error = Color(0xFFC5391E),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4DC),
    onErrorContainer = Color(0xFF3B0B00),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF7A45),
    onPrimary = Color(0xFF1A0D08),
    primaryContainer = Color(0xFF3A221A),
    onPrimaryContainer = Color(0xFFFFD9C9),
    secondary = Color(0xFFFF7A45),
    onSecondary = Color(0xFF1A0D08),
    secondaryContainer = Color(0xFF3A221A),
    onSecondaryContainer = Color(0xFFFFD9C9),
    background = Color(0xFF111111),
    onBackground = Color(0xFFF4F4EF),
    surface = Color(0xFF111111),
    onSurface = Color(0xFFF4F4EF),
    surfaceVariant = Color(0xFF161616),
    onSurfaceVariant = Color(0xFFA9A9A9),
    surfaceContainerLowest = Color(0xFF0C0C0C),
    surfaceContainerLow = Color(0xFF141414),
    surfaceContainer = Color(0xFF1A1A1A),
    surfaceContainerHigh = Color(0xFF222222),
    surfaceContainerHighest = Color(0xFF2C2C2C),
    outline = Color(0xFF2E2E2E),
    outlineVariant = Color(0xFF2E2E2E),
    error = Color(0xFFFFB4A0),
    onError = Color(0xFF3B0B00),
    errorContainer = Color(0xFF4A1C10),
    onErrorContainer = Color(0xFFFFDAD0),
)

private val SnagShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

// Display 40/44 800, Headline 32/36 700, Title 24/28 700, Subtitle 20/26 600, Body 16/24 400, Label 14/20 600.
private val SnagTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = (-1.0).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = Figtree,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
    ),
)

@Composable
fun SnagTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SnagTypography,
        shapes = SnagShapes,
        content = content,
    )
}

@Composable
fun defaultDarkTheme(): Boolean = isSystemInDarkTheme()

/** App theme that follows the user's Appearance setting. */
@Composable
fun SnagAppTheme(content: @Composable () -> Unit) {
    val app = LocalContext.current.applicationContext as SnagApplication
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val dark = when (settings.themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    SnagTheme(darkTheme = dark, dynamicColor = settings.dynamicColor, content = content)
}
