package de.osm.roadtripweather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.osm.roadtripweather.ui.AppScreen
import de.osm.roadtripweather.ui.InputScreen
import de.osm.roadtripweather.ui.ResultsScreen
import de.osm.roadtripweather.ui.RoadTripViewModel
import de.osm.roadtripweather.ui.theme.RoadTripWeatherPlannerTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      RoadTripWeatherPlannerTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          RoadTripWeatherAppRoot()
        }
      }
    }
  }
}

@Composable
fun RoadTripWeatherAppRoot(
  viewModel: RoadTripViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val activePlan = uiState.currentPlan
  if (uiState.activeScreen == AppScreen.RESULTS && activePlan != null) {
    ResultsScreen(
      plan = activePlan,
      language = uiState.language,
      selectedStopIndex = uiState.selectedStopIndex,
      onLanguageChanged = viewModel::setLanguage,
      onSelectStop = viewModel::selectStop,
      onNavigateBack = viewModel::navigateBackToInput,
    )
  } else {
    InputScreen(
      uiState = uiState,
      onLanguageChanged = viewModel::setLanguage,
      onOriginChanged = viewModel::updateOrigin,
      onDestinationChanged = viewModel::updateDestination,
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
