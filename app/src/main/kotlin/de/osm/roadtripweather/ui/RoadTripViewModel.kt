package de.osm.roadtripweather.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.osm.roadtripweather.data.RoadTripPlannerRepository
import de.osm.roadtripweather.domain.AddressSuggestion
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.LanguageMode
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.PlannerException
import de.osm.roadtripweather.domain.PlanningStage
import de.osm.roadtripweather.domain.RoadType
import de.osm.roadtripweather.domain.RoutingMode
import de.osm.roadtripweather.domain.ThemeMode
import de.osm.roadtripweather.domain.TripWeatherPlan
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class AppScreen {
  INPUT,
  RESULTS,
  SETTINGS,
}

data class RoadTripUiState(
  val languageMode: LanguageMode = LanguageMode.SYSTEM,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val distanceUnitMode: DistanceUnitMode = DistanceUnitMode.SYSTEM,
  val originInput: String = "",
  val destinationInput: String = "Marienplatz 1, 80331 München",
  val preResolvedOrigin: GeocodedPlace? = null,
  val preResolvedDestination: GeocodedPlace? = null,
  val originSuggestions: List<AddressSuggestion> = emptyList(),
  val destinationSuggestions: List<AddressSuggestion> = emptyList(),
  val isLocatingOrigin: Boolean = false,
  val initialLocationAttempted: Boolean = false,
  val locationHintMessage: String? = null,
  val departureDate: LocalDate = LocalDate.now(ZoneId.systemDefault()),
  val departureTime: LocalTime = LocalTime.now(ZoneId.systemDefault()).withSecond(0).withNano(0),
  val sampleCount: Int = 12,
  val useGoogleRouting: Boolean = false,
  val googleApiKey: String = "",
  val roadTypes: List<RoadType> = RoadType.defaultProfile(),
  val isLoading: Boolean = false,
  val planningStage: PlanningStage? = null,
  val errorMessage: String? = null,
  val currentPlan: TripWeatherPlan? = null,
  val selectedStopIndex: Int? = null,
  val activeScreen: AppScreen = AppScreen.INPUT,
  val returnScreenFromSettings: AppScreen = AppScreen.INPUT,
) {
  val language: AppLanguage
    get() = languageMode.resolveLanguage()

  val distanceUnit: DistanceUnit
    get() = distanceUnitMode.resolveUnit()

  val strings: AppStrings
    get() = AppStrings.forLanguage(language)
}

class RoadTripViewModel(
  private val repository: RoadTripPlannerRepository = RoadTripPlannerRepository(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(RoadTripUiState())
  val uiState: StateFlow<RoadTripUiState> = _uiState.asStateFlow()

  private var activePlanningJob: Job? = null
  private var originSuggestJob: Job? = null
  private var destSuggestJob: Job? = null
  private var locateJob: Job? = null

  fun setLanguageMode(mode: LanguageMode) {
    _uiState.update { it.copy(languageMode = mode, locationHintMessage = null) }
  }

  fun setThemeMode(mode: ThemeMode) {
    _uiState.update { it.copy(themeMode = mode) }
  }

  fun setDistanceUnitMode(mode: DistanceUnitMode) {
    _uiState.update { it.copy(distanceUnitMode = mode) }
  }

  fun openSettings() {
    _uiState.update { state ->
      val originScreen = if (state.activeScreen == AppScreen.SETTINGS) {
        state.returnScreenFromSettings
      } else {
        state.activeScreen
      }
      state.copy(
        activeScreen = AppScreen.SETTINGS,
        returnScreenFromSettings = originScreen,
      )
    }
  }

  fun closeSettings() {
    _uiState.update { state ->
      state.copy(activeScreen = state.returnScreenFromSettings)
    }
  }

  fun markInitialLocationAttempted() {
    _uiState.update { it.copy(initialLocationAttempted = true) }
  }

  fun setOriginLocating(isLocating: Boolean) {
    _uiState.update {
      it.copy(
        isLocatingOrigin = isLocating,
        locationHintMessage = if (isLocating) null else it.locationHintMessage,
      )
    }
  }

  /**
   * Reverse-geocodes the device's GPS [LatLon] into a street address / place name
   * and sets it as the default journey start.
   */
  fun onCurrentLocationResolved(latLon: LatLon?) {
    locateJob?.cancel()
    if (latLon == null) {
      _uiState.update { state ->
        state.copy(
          isLocatingOrigin = false,
          locationHintMessage = if (state.originInput.isBlank()) {
            state.strings.locationPermissionDeniedHint
          } else {
            null
          },
        )
      }
      return
    }

    locateJob = viewModelScope.launch {
      _uiState.update { it.copy(isLocatingOrigin = true, errorMessage = null, locationHintMessage = null) }
      val lang = _uiState.value.language
      val geocoded = runCatching {
        repository.reverseGeocodeCurrentLocation(latLon, lang)
      }.getOrElse {
        val fallbackLabel = _uiState.value.strings.currentLocationFallbackName
        GeocodedPlace(
          query = fallbackLabel,
          displayName = fallbackLabel,
          location = latLon,
          source = "GPS",
        )
      }

      _uiState.update {
        it.copy(
          originInput = geocoded.displayName,
          preResolvedOrigin = geocoded,
          originSuggestions = emptyList(),
          isLocatingOrigin = false,
          locationHintMessage = null,
        )
      }
    }
  }

  fun updateOrigin(value: String) {
    _uiState.update {
      it.copy(
        originInput = value,
        preResolvedOrigin = null,
        errorMessage = null,
        locationHintMessage = null,
      )
    }
    originSuggestJob?.cancel()
    if (value.trim().length < 3) {
      _uiState.update { it.copy(originSuggestions = emptyList()) }
      return
    }
    originSuggestJob = viewModelScope.launch {
      delay(350L)
      val lang = _uiState.value.language
      val results = repository.searchSuggestions(value, lang)
      _uiState.update { it.copy(originSuggestions = results) }
    }
  }

  fun selectOriginSuggestion(suggestion: AddressSuggestion) {
    originSuggestJob?.cancel()
    _uiState.update {
      it.copy(
        originInput = suggestion.fullAddress,
        preResolvedOrigin = GeocodedPlace(
          query = suggestion.fullAddress,
          displayName = suggestion.fullAddress,
          location = suggestion.location,
          source = "Photon (OSM)",
        ),
        originSuggestions = emptyList(),
        errorMessage = null,
      )
    }
  }

  fun clearOriginSuggestions() {
    originSuggestJob?.cancel()
    _uiState.update { it.copy(originSuggestions = emptyList()) }
  }

  fun updateDestination(value: String) {
    _uiState.update {
      it.copy(
        destinationInput = value,
        preResolvedDestination = null,
        errorMessage = null,
      )
    }
    destSuggestJob?.cancel()
    if (value.trim().length < 3) {
      _uiState.update { it.copy(destinationSuggestions = emptyList()) }
      return
    }
    destSuggestJob = viewModelScope.launch {
      delay(350L)
      val lang = _uiState.value.language
      val results = repository.searchSuggestions(value, lang)
      _uiState.update { it.copy(destinationSuggestions = results) }
    }
  }

  fun selectDestinationSuggestion(suggestion: AddressSuggestion) {
    destSuggestJob?.cancel()
    _uiState.update {
      it.copy(
        destinationInput = suggestion.fullAddress,
        preResolvedDestination = GeocodedPlace(
          query = suggestion.fullAddress,
          displayName = suggestion.fullAddress,
          location = suggestion.location,
          source = "Photon (OSM)",
        ),
        destinationSuggestions = emptyList(),
        errorMessage = null,
      )
    }
  }

  fun clearDestinationSuggestions() {
    destSuggestJob?.cancel()
    _uiState.update { it.copy(destinationSuggestions = emptyList()) }
  }

  fun swapOriginAndDestination() {
    originSuggestJob?.cancel()
    destSuggestJob?.cancel()
    _uiState.update {
      it.copy(
        originInput = it.destinationInput,
        destinationInput = it.originInput,
        preResolvedOrigin = it.preResolvedDestination,
        preResolvedDestination = it.preResolvedOrigin,
        originSuggestions = emptyList(),
        destinationSuggestions = emptyList(),
        errorMessage = null,
      )
    }
  }

  fun applyPreset(origin: String, destination: String) {
    originSuggestJob?.cancel()
    destSuggestJob?.cancel()
    _uiState.update {
      it.copy(
        originInput = origin,
        destinationInput = destination,
        preResolvedOrigin = null,
        preResolvedDestination = null,
        originSuggestions = emptyList(),
        destinationSuggestions = emptyList(),
        errorMessage = null,
        locationHintMessage = null,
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
    val now = ZonedDateTime.now(ZoneId.systemDefault())
    _uiState.update {
      it.copy(
        departureDate = now.toLocalDate(),
        departureTime = now.toLocalTime().withSecond(0).withNano(0),
        errorMessage = null,
      )
    }
  }

  fun updateSampleCount(count: Int) {
    _uiState.update { it.copy(sampleCount = count.coerceIn(5, 40)) }
  }

  fun setUseGoogleRouting(enabled: Boolean) {
    _uiState.update { it.copy(useGoogleRouting = enabled, errorMessage = null) }
  }

  fun updateGoogleApiKey(key: String) {
    _uiState.update { it.copy(googleApiKey = key, errorMessage = null) }
  }

  // --- Road types & average speeds (Settings editor) ---

  fun updateRoadTypeName(id: String, name: String) {
    _uiState.update { state ->
      state.copy(
        roadTypes = state.roadTypes.map {
          if (it.id == id) it.copy(nameDe = name, nameEn = name) else it
        }
      )
    }
  }

  fun updateRoadTypeAverageSpeed(id: String, speedKmh: Double) {
    _uiState.update { state ->
      state.copy(
        roadTypes = state.roadTypes.map {
          if (it.id == id) it.copy(averageSpeedKmh = speedKmh.coerceAtLeast(1.0)) else it
        }
      )
    }
  }

  fun updateRoadTypeMinSpeed(id: String, minSpeedKmh: Double) {
    _uiState.update { state ->
      state.copy(
        roadTypes = state.roadTypes.map {
          if (it.id == id) it.copy(minSpeedKmh = minSpeedKmh.coerceIn(0.0, 400.0)) else it
        }
      )
    }
  }

  fun addRoadType() {
    _uiState.update { state ->
      state.copy(roadTypes = state.roadTypes + RoadType(nameDe = "", nameEn = "", averageSpeedKmh = 60.0, minSpeedKmh = 0.0))
    }
  }

  fun removeRoadType(id: String) {
    _uiState.update { state ->
      state.copy(roadTypes = state.roadTypes.filterNot { it.id == id })
    }
  }

  fun resetRoadTypes() {
    _uiState.update { it.copy(roadTypes = RoadType.defaultProfile()) }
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
      ZoneId.systemDefault(),
    )
    val mode = if (snapshot.useGoogleRouting) RoutingMode.GOOGLE else RoutingMode.OSRM

    originSuggestJob?.cancel()
    destSuggestJob?.cancel()
    activePlanningJob?.cancel()

    activePlanningJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          planningStage = PlanningStage.GEOCODING_ORIGIN,
          originSuggestions = emptyList(),
          destinationSuggestions = emptyList(),
          errorMessage = null,
        )
      }

      try {
        val plan = repository.buildTripWeatherPlan(
          originInput = snapshot.originInput,
          destinationInput = snapshot.destinationInput,
          preResolvedOrigin = snapshot.preResolvedOrigin,
          preResolvedDestination = snapshot.preResolvedDestination,
          departureTime = departureZoned,
          sampleCount = snapshot.sampleCount,
          routingMode = mode,
          googleApiKey = snapshot.googleApiKey,
          language = snapshot.language,
          roadTypes = snapshot.roadTypes,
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
