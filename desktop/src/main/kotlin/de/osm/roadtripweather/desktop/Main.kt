package de.osm.roadtripweather.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import de.osm.roadtripweather.domain.ThemeMode
import java.awt.Dimension

private val DesktopLightColors = lightColorScheme(
  primary = Color(0xFF00506E),
  onPrimary = Color.White,
  primaryContainer = Color(0xFF23759B),
  onPrimaryContainer = Color.White,
  secondary = Color(0xFF486271),
  onSecondary = Color.White,
  background = Color(0xFFF3F6F9),
  surface = Color.White,
  surfaceVariant = Color(0xFFF0F4F8),
)

private val DesktopDarkColors = darkColorScheme(
  primary = Color(0xFF87CFF9),
  onPrimary = Color(0xFF00344A),
  primaryContainer = Color(0xFF005C7D),
  onPrimaryContainer = Color(0xFFC8E9FC),
  secondary = Color(0xFFB0CADC),
  onSecondary = Color(0xFF1A3341),
  background = Color(0xFF0E1318),
  surface = Color(0xFF161D24),
  surfaceVariant = Color(0xFF1C252E),
)

fun main() = application {
  val windowState = rememberWindowState(width = 1320.dp, height = 840.dp)
  var settings by remember { mutableStateOf<DesktopSettings>(DesktopSettingsStore.load()) }

  var onCalc: () -> Unit = {}
  var onStep: (Int) -> Boolean = { false }
  var onEsc: () -> Unit = {}
  var onOpenSettings: () -> Unit = {}

  Window(
    onCloseRequest = ::exitApplication,
    title = "Road Trip Weather Planner — Europe (${DesktopAppInfo.APP_VERSION})",
    state = windowState,
    onPreviewKeyEvent = { event ->
      if (event.type == KeyEventType.KeyDown) {
        when {
          event.isCtrlPressed && event.key == Key.Enter -> { onCalc(); true }
          event.isCtrlPressed && event.key == Key.Comma -> { onOpenSettings(); true }
          event.key == Key.Escape -> { onEsc(); true }
          event.isCtrlPressed && event.key == Key.DirectionDown -> onStep(1)
          event.isCtrlPressed && event.key == Key.DirectionUp -> onStep(-1)
          else -> false
        }
      } else {
        false
      }
    },
  ) {
    window.minimumSize = Dimension(1060, 700)
    val isDark = when (settings.themeMode) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }
    val language = settings.languageMode.resolveLanguage()
    val distanceUnit = settings.distanceUnitMode.resolveUnit()

    MaterialTheme(colorScheme = if (isDark) DesktopDarkColors else DesktopLightColors) {
      DesktopWorkspace(
        settings = settings,
        isDarkTheme = isDark,
        language = language,
        distanceUnit = distanceUnit,
        onUpdateSettings = { updated ->
          settings = updated
          DesktopSettingsStore.save(updated)
        },
        registerShortcutHandlers = { calc, step, esc, openSettings ->
          onCalc = calc
          onStep = step
          onEsc = esc
          onOpenSettings = openSettings
        },
      )
    }
  }
}
