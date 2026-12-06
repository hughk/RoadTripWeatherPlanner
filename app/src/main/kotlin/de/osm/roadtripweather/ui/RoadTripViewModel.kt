package de.osm.roadtripweather.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.osm.roadtripweather.data.RoadTripPlannerRepository
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.BERLIN_ZONE
import de.osm.roadtripweather.domain.PlannerException
import de.osm.roadtripweather.domain.PlanningStage
import de.osm.roadtripweather.domain.RoutingMode
import de.osm.roadtripweather.domain.TripWeatherPlan
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

enum class AppScreen {
  INPUT,
  RESULTS,
}

data class RoadTripUiState(
  val language: AppLanguage = AppLanguage.fromSystemDefault(),
  val originInput: String = "Berlin",
  val destinationInput: String = "München",
  val departureDate: LocalDate = LocalDate.now(BERLIN_ZONE),
  val departureTime: LocalTime = LocalTime.now(BERLIN_ZONE).withSecond(0).withNano(0),
  val sampleCount: Int = 12,
  val useGoogleRouting: Boolean = false,
  val googleApiKey: String = "",
  val isLoading: Boolean = false,
  val planningStage: PlanningStage? = null,
  val errorMessage: String? = null,
  val currentPlan: TripWeatherPlan? = null,
  val selectedStopIndex: Int? = null,
  val activeScreen: AppScreen = AppScreen.INPUT,
) {
  val strings: AppStrings
    get() = AppStrings.forLanguage(language)
}

class RoadTripViewModel(
  private val repository: RoadTripPlannerRepository = RoadTripPlannerRepository(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(RoadTripUiState())
  val uiState: StateFlow<RoadTripUiState> = _uiState.asStateFlow()

  private var activePlanningJob: Job? = null

  fun setLanguage(language: AppLanguage) {
    _uiState.update { it.copy(language = language) }
  }

  fun updateOrigin(value: String) {
    _uiState.update { it.copy(originInput = value, errorMessage = null) }
  }

  fun updateDestination(value: String) {
    _uiState.update { it.copy(destinationInput = value, errorMessage = null) }
  }

  fun swapOriginAndDestination() {
    _uiState.update {
      it.copy(
        originInput = it.destinationInput,
        destinationInput = it.originInput,
        errorMessage = null,
      )
    }
  }

  fun applyPreset(origin: String, destination: String) {
    _uiState.update {
      it.copy(
        originInput = origin,
        destinationInput = destination,
        errorMessage = null,
      )
    }
  }

  fun updateDepartureDate(date: LocalDate) {
    _uiState.update { it.copy(departureDate = date, errorMessage = null) }
  }

  fun updateDepartureTime(time: LocalTime) {
    _uiState.update { it.copy(departureTime = time, errorMessage = null) }
  }

  fun resetDepartureToNow() {
    val now = ZonedDateTime.now(BERLIN_ZONE)
    _uiState.update {
      it.copy(
        departureDate = now.toLocalDate(),
        departureTime = now.toLocalTime().withSecond(0).withNano(0),
        errorMessage = null,
      )
    }
  }

  fun updateSampleCount(count: Int) {
    _uiState.update { it.copy(sampleCount = count.coerceIn(5, 25)) }
  }

  fun setUseGoogleRouting(enabled: Boolean) {
    _uiState.update { it.copy(useGoogleRouting = enabled, errorMessage = null) }
  }

  fun updateGoogleApiKey(key: String) {
    _uiState.update { it.copy(googleApiKey = key, errorMessage = null) }
  }

  fun dismissError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  fun selectStop(index: Int?) {
    _uiState.update { it.copy(selectedStopIndex = index) }
  }

  fun navigateBackToInput() {
    _uiState.update { it.copy(activeScreen = AppScreen.INPUT, selectedStopIndex = null) }
  }

  fun planTrip() {
    val snapshot = _uiState.value
    if (snapshot.isLoading) return
    val strings = snapshot.strings

    if (snapshot.originInput.isBlank() || snapshot.destinationInput.isBlank()) {
      _uiState.update {
        it.copy(errorMessage = strings.emptyLocationsError)
      }
      return
    }

    if (snapshot.useGoogleRouting && snapshot.googleApiKey.isBlank()) {
      _uiState.update {
        it.copy(errorMessage = strings.missingGoogleKeyError)
      }
      return
    }

    val departureZoned = ZonedDateTime.of(
      snapshot.departureDate,
      snapshot.departureTime,
      BERLIN_ZONE,
    )
    val mode = if (snapshot.useGoogleRouting) RoutingMode.GOOGLE else RoutingMode.OSRM

    activePlanningJob?.cancel()
    activePlanningJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          planningStage = PlanningStage.GEOCODING_ORIGIN,
          errorMessage = null,
        )
      }

      try {
        val plan = repository.buildTripWeatherPlan(
          originInput = snapshot.originInput,
          destinationInput = snapshot.destinationInput,
          departureTime = departureZoned,
          sampleCount = snapshot.sampleCount,
          routingMode = mode,
          googleApiKey = snapshot.googleApiKey,
          language = snapshot.language,
          onStageChanged = { stage ->
            _uiState.update { state -> state.copy(planningStage = stage) }
          },
        )

        _uiState.update {
          it.copy(
            isLoading = false,
            planningStage = null,
            currentPlan = plan,
            selectedStopIndex = null,
            activeScreen = AppScreen.RESULTS,
          )
        }
      } catch (e: PlannerException) {
        _uiState.update {
          it.copy(
            isLoading = false,
            planningStage = null,
            errorMessage = e.message ?: strings.unexpectedErrorPrefix,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isLoading = false,
            planningStage = null,
            errorMessage = "${strings.unexpectedErrorPrefix}: ${e.localizedMessage ?: strings.checkInternetFallback}",
          )
        }
      }
    }
  }
}
