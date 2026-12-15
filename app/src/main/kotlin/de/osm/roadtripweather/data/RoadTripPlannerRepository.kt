package de.osm.roadtripweather.data

import de.osm.roadtripweather.domain.AddressSuggestion
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.PlanningStage
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.RoadType
import de.osm.roadtripweather.domain.RoutingMode
import de.osm.roadtripweather.domain.TripWeatherPlan
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.ZonedDateTime

/**
 * Coordinates the v.002 "Road Trip Weather Planner" workflow:
 * 1. Resolve Start & End addresses (reusing pre-resolved GPS or autocomplete coordinates when available)
 * 2. Compute driving route (OSRM or Google Directions)
 * 3. Sample N points evenly by Haversine distance & project arrival times
 * 4. Concurrently fetch batched Open-Meteo 16-day forecast AND resolve place/nearest-place names
 *    for every checkpoint so raw coordinates are never shown to the user.
 */
class RoadTripPlannerRepository(
  private val apiClient: RoadTripApiClient = RoadTripApiClient(),
) {

  suspend fun searchSuggestions(
    query: String,
    language: AppLanguage,
  ): List<AddressSuggestion> = apiClient.searchAddressSuggestions(query, language)

  suspend fun reverseGeocodeCurrentLocation(
    location: LatLon,
    language: AppLanguage,
  ): GeocodedPlace {
    val label = apiClient.reverseGeocodeAddress(location, language)
    return GeocodedPlace(
      query = label,
      displayName = label,
      location = location,
      source = "GPS + OSM",
    )
  }

  suspend fun buildTripWeatherPlan(
    originInput: String,
    destinationInput: String,
    preResolvedOrigin: GeocodedPlace? = null,
    preResolvedDestination: GeocodedPlace? = null,
    departureTime: ZonedDateTime,
    sampleCount: Int,
    routingMode: RoutingMode,
    googleApiKey: String = "",
    language: AppLanguage = AppLanguage.DE,
    roadTypes: List<RoadType> = emptyList(),
    onStageChanged: (PlanningStage) -> Unit = {},
  ): TripWeatherPlan {
    onStageChanged(PlanningStage.GEOCODING_ORIGIN)
    val originPlace = preResolvedOrigin ?: apiClient.geocode(originInput, language)

    onStageChanged(PlanningStage.GEOCODING_DESTINATION)
    val destinationPlace = preResolvedDestination ?: apiClient.geocode(destinationInput, language)

    onStageChanged(PlanningStage.ROUTING)
    val route = when (routingMode) {
      RoutingMode.OSRM -> apiClient.fetchRouteOsrm(
        origin = originPlace.location,
        destination = destinationPlace.location,
        language = language,
      )
      RoutingMode.GOOGLE -> apiClient.fetchRouteGoogle(
        origin = originPlace.location,
        destination = destinationPlace.location,
        apiKey = googleApiKey,
        language = language,
      )
    }

    onStageChanged(PlanningStage.SAMPLING)
    val sampledPoints = GeometryUtils.sampleRouteEvenly(
      route = route,
      sampleCount = sampleCount.coerceIn(2, 50),
      departureTime = departureTime,
      roadTypes = roadTypes,
    )

    // Run checkpoint place-name resolution and single batched Open-Meteo weather query in parallel!
    onStageChanged(PlanningStage.RESOLVING_PLACES)
    val (placeLabels, forecasts) = coroutineScope {
      val placesDeferred = async {
        apiClient.resolveRoutePlaceNames(
          sampledPoints = sampledPoints,
          originPlace = originPlace,
          destinationPlace = destinationPlace,
          language = language,
        )
      }
      onStageChanged(PlanningStage.WEATHER)
      val weatherDeferred = async {
        apiClient.fetchBatchedWeather(sampledPoints, language)
      }
      placesDeferred.await() to weatherDeferred.await()
    }

    val stops = sampledPoints.indices.map { idx ->
      RouteWeatherStop(
        point = sampledPoints[idx],
        place = placeLabels[idx],
        weather = forecasts[idx],
      )
    }
    val outOfRangeCount = stops.count { it.weather.isOutOfRange }

    return TripWeatherPlan(
      origin = originPlace,
      destination = destinationPlace,
      departureTime = departureTime,
      route = route,
      stops = stops,
      hasOutOfRangeForecast = outOfRangeCount > 0,
      outOfRangeCount = outOfRangeCount,
    )
  }
}
