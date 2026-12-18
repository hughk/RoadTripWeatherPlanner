package de.osm.roadtripweather

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.osm.roadtripweather.domain.ThemeMode
import de.osm.roadtripweather.ui.AppScreen
import de.osm.roadtripweather.ui.InputScreen
import de.osm.roadtripweather.ui.ResultsScreen
import de.osm.roadtripweather.ui.RoadTripViewModel
import de.osm.roadtripweather.ui.SettingsScreen
import de.osm.roadtripweather.ui.theme.RoadTripWeatherPlannerTheme

data class SharedDestinationPayload(
  val rawText: String,
  val subject: String? = null,
)

class MainActivity : ComponentActivity() {
  private var pendingSharedDestination by mutableStateOf<SharedDestinationPayload?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) {
      pendingSharedDestination = extractSharedDestination(intent)
    }
    enableEdgeToEdge()
    setContent {
      RoadTripWeatherAppRoot(
        pendingSharedDestination = pendingSharedDestination,
        onSharedDestinationConsumed = { pendingSharedDestination = null },
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractSharedDestination(intent)?.let { pendingSharedDestination = it }
  }

  private fun extractSharedDestination(intent: Intent?): SharedDestinationPayload? {
    if (intent == null) return null
    return when (intent.action) {
      Intent.ACTION_SEND -> {
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
        if (text.isNotEmpty()) SharedDestinationPayload(rawText = text, subject = subject) else null
      }
      Intent.ACTION_VIEW -> {
        val uriText = intent.dataString?.trim().orEmpty()
        if (uriText.isNotEmpty()) SharedDestinationPayload(rawText = uriText) else null
      }
      else -> null
    }
  }
}

@Composable
fun RoadTripWeatherAppRoot(
  viewModel: RoadTripViewModel = viewModel(),
  pendingSharedDestination: SharedDestinationPayload? = null,
  onSharedDestinationConsumed: () -> Unit = {},
) {
  LaunchedEffect(pendingSharedDestination) {
    if (pendingSharedDestination != null) {
      viewModel.applySharedDestination(
        rawText = pendingSharedDestination.rawText,
        subject = pendingSharedDestination.subject,
      )
      onSharedDestinationConsumed()
    }
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val systemDark = isSystemInDarkTheme()
  val isDarkTheme = when (uiState.themeMode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
  }

  RoadTripWeatherPlannerTheme(
    darkTheme = isDarkTheme,
    fontScale = uiState.fontSizeMode.scale,
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
    ) {
      val activePlan = uiState.currentPlan
      when {
        uiState.activeScreen == AppScreen.SETTINGS -> {
          SettingsScreen(
            languageMode = uiState.languageMode,
            themeMode = uiState.themeMode,
            distanceUnitMode = uiState.distanceUnitMode,
            fontSizeMode = uiState.fontSizeMode,
            strings = uiState.strings,
            onSelectLanguageMode = viewModel::setLanguageMode,
            onSelectThemeMode = viewModel::setThemeMode,
            onSelectDistanceUnitMode = viewModel::setDistanceUnitMode,
            onSelectFontSizeMode = viewModel::setFontSizeMode,
            onNavigateBack = viewModel::closeSettings,
          )
        }
        uiState.activeScreen == AppScreen.RESULTS && activePlan != null -> {
          ResultsScreen(
            plan = activePlan,
            language = uiState.language,
            distanceUnit = uiState.distanceUnit,
            isDarkTheme = isDarkTheme,
            selectedStopIndex = uiState.selectedStopIndex,
            onOpenSettings = viewModel::openSettings,
            onSelectStop = viewModel::selectStop,
            onNavigateBack = viewModel::navigateBackToInput,
          )
        }
        else -> {
          InputScreen(
            uiState = uiState,
            isDarkTheme = isDarkTheme,
            onOpenSettings = viewModel::openSettings,
            onOriginChanged = viewModel::updateOrigin,
            onSelectOriginSuggestion = viewModel::selectOriginSuggestion,
            onClearOriginSuggestions = viewModel::clearOriginSuggestions,
            onDestinationChanged = viewModel::updateDestination,
            onSelectDestinationSuggestion = viewModel::selectDestinationSuggestion,
            onClearDestinationSuggestions = viewModel::clearDestinationSuggestions,
            onStartLocatingOrigin = { viewModel.setOriginLocating(true) },
            onMarkInitialLocationAttempted = viewModel::markInitialLocationAttempted,
            onCurrentLocationResolved = viewModel::onCurrentLocationResolved,
            onSwapLocations = viewModel::swapOriginAndDestination,
            onApplyPreset = viewModel::applyPreset,
            onDateSelected = viewModel::updateDepartureDate,
            onTimeSelected = viewModel::updateDepartureTime,
            onResetDepartureNow = viewModel::resetDepartureToNow,
            onSampleCountChanged = viewModel::updateSampleCount,
            onToggleGoogleRouting = viewModel::setUseGoogleRouting,
            onGoogleApiKeyChanged = viewModel::updateGoogleApiKey,
            onDismissError = viewModel::dismissError,
            onPlanTrip = viewModel::planTrip,
          )
        }
      }
    }
  }
}
