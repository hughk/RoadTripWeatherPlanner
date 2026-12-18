package de.osm.roadtripweather.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
  primary = Color(0xFF87CFF9),
  onPrimary = Color(0xFF00344A),
  primaryContainer = Color(0xFF004C69),
  onPrimaryContainer = Color(0xFFC5E7FF),
  secondary = Color(0xFFB3CADB),
  onSecondary = Color(0xFF1D3340),
  secondaryContainer = Color(0xFF344A58),
  onSecondaryContainer = Color(0xFFCFE6F8),
  tertiary = Color(0xFFD3BFE6),
  onTertiary = Color(0xFF382A49),
  error = Color(0xFFFFB4AB),
  onError = Color(0xFF690005),
  errorContainer = Color(0xFF93000A),
  onErrorContainer = Color(0xFFFFDAD6),
  background = Color(0xFF0F1417),
  onBackground = Color(0xFFDFE3E7),
  surface = Color(0xFF0F1417),
  onSurface = Color(0xFFDFE3E7),
  surfaceVariant = Color(0xFF40484D),
  onSurfaceVariant = Color(0xFFC0C7CD),
  outline = Color(0xFF8A9297),
  outlineVariant = Color(0xFF40484D),
  surfaceContainerLowest = Color(0xFF0A0F12),
  surfaceContainerLow = Color(0xFF171C1F),
  surfaceContainer = Color(0xFF1B2024),
  surfaceContainerHigh = Color(0xFF262B2E),
  surfaceContainerHighest = Color(0xFF313539),
)

private val LightColorScheme = lightColorScheme(
  primary = Color(0xFF006488),
  onPrimary = Color(0xFFFFFFFF),
  primaryContainer = Color(0xFFC5E7FF),
  onPrimaryContainer = Color(0xFF001E2C),
  secondary = Color(0xFF4D616F),
  onSecondary = Color(0xFFFFFFFF),
  secondaryContainer = Color(0xFFD0E6F6),
  onSecondaryContainer = Color(0xFF091E2A),
  tertiary = Color(0xFF615978),
  onTertiary = Color(0xFFFFFFFF),
  error = Color(0xFFBA1A1A),
  onError = Color(0xFFFFFFFF),
  errorContainer = Color(0xFFFFDAD6),
  onErrorContainer = Color(0xFF410002),
  background = Color(0xFFF6FAFE),
  onBackground = Color(0xFF181C1F),
  surface = Color(0xFFF6FAFE),
  onSurface = Color(0xFF181C1F),
  surfaceVariant = Color(0xFFDCE3E9),
  onSurfaceVariant = Color(0xFF40484D),
  outline = Color(0xFF70787D),
  outlineVariant = Color(0xFFC0C7CD),
  surfaceContainerLowest = Color(0xFFFFFFFF),
  surfaceContainerLow = Color(0xFFF0F4F8),
  surfaceContainer = Color(0xFFEAEEF2),
  surfaceContainerHigh = Color(0xFFE5E9ED),
  surfaceContainerHighest = Color(0xFFDFE3E7),
)

@Composable
fun RoadTripWeatherPlannerTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  fontScale: Float = 1.12f,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    darkTheme -> DarkColorScheme
    else -> LightColorScheme
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !darkTheme
      controller.isAppearanceLightNavigationBars = !darkTheme
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = appTypography(fontScale),
    content = content,
  )
}
