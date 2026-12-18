package de.osm.roadtripweather.car

import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.LanguageMode
import de.osm.roadtripweather.domain.TripWeatherPlan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide bridge between the phone UI ([RoadTripViewModel]) and Android Auto ([RoadTripCarAppService])
 * so a route planned on the phone is immediately available on the car screen, and vice versa.
 */
object CarTripStateHolder {
  private val _currentPlan = MutableStateFlow<TripWeatherPlan?>(null)
  val currentPlan: StateFlow<TripWeatherPlan?> = _currentPlan.asStateFlow()

  private val _language = MutableStateFlow(LanguageMode.SYSTEM.resolveLanguage())
  val language: StateFlow<AppLanguage> = _language.asStateFlow()

  private val _distanceUnit = MutableStateFlow(DistanceUnitMode.SYSTEM.resolveUnit())
  val distanceUnit: StateFlow<DistanceUnit> = _distanceUnit.asStateFlow()

  fun updatePlan(plan: TripWeatherPlan?) {
    _currentPlan.value = plan
  }

  fun updatePreferences(language: AppLanguage, distanceUnit: DistanceUnit) {
    _language.value = language
    _distanceUnit.value = distanceUnit
  }
}
