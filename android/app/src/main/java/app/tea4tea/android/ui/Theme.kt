package app.tea4tea.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import app.tea4tea.android.R

// Material 3 scheme from the web's chai palette (app/globals.css): seed #8B4A1F.
private val Light = lightColorScheme(
    primary = Color(0xFF8B4A1F), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBC9), onPrimaryContainer = Color(0xFF331200),
    secondary = Color(0xFF765848), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBC9), onSecondaryContainer = Color(0xFF2C160B),
    tertiary = Color(0xFF636032), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEAE5AA), onTertiaryContainer = Color(0xFF1E1C00),
    background = Color(0xFFFFF8F5), onBackground = Color(0xFF221A15),
    surface = Color(0xFFFFF8F5), onSurface = Color(0xFF221A15),
    surfaceVariant = Color(0xFFF4DED4), onSurfaceVariant = Color(0xFF52443C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF1EB), surfaceContainer = Color(0xFFFCEAE0),
    surfaceContainerHigh = Color(0xFFF6E5DB), surfaceContainerHighest = Color(0xFFF0DFD7),
    outline = Color(0xFF85736A), outlineVariant = Color(0xFFD7C2B8),
    error = Color(0xFFBA1A1A), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF382E29), inverseOnSurface = Color(0xFFFFEDE5), inversePrimary = Color(0xFFFFB68C),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB68C), onPrimary = Color(0xFF522300),
    primaryContainer = Color(0xFF6E3507), onPrimaryContainer = Color(0xFFFFDBC9),
    secondary = Color(0xFFE6BEAB), onSecondary = Color(0xFF432B1E),
    secondaryContainer = Color(0xFF5C4032), onSecondaryContainer = Color(0xFFFFDBC9),
    tertiary = Color(0xFFCDC990), onTertiary = Color(0xFF343107),
    tertiaryContainer = Color(0xFF4B481C), onTertiaryContainer = Color(0xFFEAE5AA),
    background = Color(0xFF1A120D), onBackground = Color(0xFFF0DFD7),
    surface = Color(0xFF1A120D), onSurface = Color(0xFFF0DFD7),
    surfaceVariant = Color(0xFF52443C), onSurfaceVariant = Color(0xFFD7C2B8),
    surfaceContainerLowest = Color(0xFF140C08), surfaceContainerLow = Color(0xFF221A15), surfaceContainer = Color(0xFF271E19),
    surfaceContainerHigh = Color(0xFF322823), surfaceContainerHighest = Color(0xFF3D332D),
    outline = Color(0xFFA08D84), outlineVariant = Color(0xFF52443C),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFF0DFD7), inverseOnSurface = Color(0xFF382E29), inversePrimary = Color(0xFF8B4A1F),
)

/** Fraunces, the web's display face (static instances, SOFT 100 like the web; SIL OFL, see android/FONTS-OFL.txt). */
val Display = FontFamily(
    Font(R.font.fraunces_medium, FontWeight.Medium),
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
    Font(R.font.fraunces_medium_italic, FontWeight.Medium, FontStyle.Italic),
)

// A tighter scale than M3's defaults (which read oversized on phones), close to the web's sizes.
// Fraunces for display/headlines (as on the web), default sans for everything else.
private val Type = Typography().let { t ->
    fun TextStyle.sized(size: Float, line: Float) = copy(fontSize = size.sp, lineHeight = line.sp)
    fun TextStyle.serif() = copy(fontFamily = Display, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
    t.copy(
        displaySmall = t.displaySmall.sized(30f, 36f).serif(),
        headlineLarge = t.headlineLarge.sized(26f, 32f).serif(),
        headlineMedium = t.headlineMedium.sized(22f, 28f).serif(),
        headlineSmall = t.headlineSmall.sized(19f, 25f).serif(),
        titleLarge = t.titleLarge.sized(18f, 24f),
        titleMedium = t.titleMedium.sized(15f, 21f),
        titleSmall = t.titleSmall.sized(13.5f, 19f),
        bodyLarge = t.bodyLarge.sized(15f, 22f),
        bodyMedium = t.bodyMedium.sized(13.5f, 19f),
        bodySmall = t.bodySmall.sized(12f, 16f),
        labelLarge = t.labelLarge.sized(13.5f, 18f),
        labelMedium = t.labelMedium.sized(12f, 16f),
        labelSmall = t.labelSmall.sized(10.5f, 14f),
    )
}

/** mode: "system" | "light" | "dark" (Settings → Appearance). */
@Composable
fun Tea4teaTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
}
