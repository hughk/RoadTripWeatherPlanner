package de.osm.roadtripweather.data

import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.PlanningStage
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.RoutingMode
import de.osm.roadtripweather.domain.TripWeatherPlan
import java.time.ZonedDateTime

/**
 * Coordinates the end-to-end "Road Trip Weather Planner" workflow:
 * Geocoding -> Routing -> Even Haversine Sampling + Arrival Projection -> Batched Open-Meteo Weather.
 */
class RoadTripPlannerRepository(
  private val apiClient: RoadTripApiClient = RoadTripApiClient(),
) {

  suspend fun buildTripWeatherPlan(
    originInput: String,
    destinationInput: String,
    departureTime: ZonedDateTime,
    sampleCount: Int,
    routingMode: RoutingMode,
    googleApiKey: String = "",
    language: AppLanguage = AppLanguage.DE,
    onStageChanged: (PlanningStage) -> Unit = {},
  ): TripWeatherPlan {
    onStageChanged(PlanningStage.GEOCODING_ORIGIN)
    val originPlace = apiClient.geocode(originInput, language)

    onStageChanged(PlanningStage.GEOCODING_DESTINATION)
    val destinationPlace = apiClient.geocode(destinationInput, language)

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
    )

    onStageChanged(PlanningStage.WEATHER)
    val forecasts = apiClient.fetchBatchedWeather(sampledPoints, language)

    val stops = sampledPoints.zip(forecasts) { point, weather ->
      RouteWeatherStop(point = point, weather = weather)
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
