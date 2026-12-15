package de.osm.roadtripweather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      RoadTripWeatherAppRoot()
    }
  }
}

@Composable
fun RoadTripWeatherAppRoot(
  viewModel: RoadTripViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val systemDark = isSystemInDarkTheme()
  val isDarkTheme = when (uiState.themeMode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
  }

  RoadTripWeatherPlannerTheme(darkTheme = isDarkTheme) {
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
            roadTypes = uiState.roadTypes,
            strings = uiState.strings,
            onSelectLanguageMode = viewModel::setLanguageMode,
            onSelectThemeMode = viewModel::setThemeMode,
            onSelectDistanceUnitMode = viewModel::setDistanceUnitMode,
            onRoadTypeNameChange = viewModel::updateRoadTypeName,
            onRoadTypeAverageSpeedChange = viewModel::updateRoadTypeAverageSpeed,
            onRoadTypeMinSpeedChange = viewModel::updateRoadTypeMinSpeed,
            onAddRoadType = viewModel::addRoadType,
            onRemoveRoadType = viewModel::removeRoadType,
            onResetRoadTypes = viewModel::resetRoadTypes,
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
