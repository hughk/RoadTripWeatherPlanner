package de.osm.roadtripweather.data

import de.osm.roadtripweather.domain.AddressSuggestion
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.GoogleMapsLinkDecoder
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.PlanningStage
import de.osm.roadtripweather.domain.ResolvedPlaceLabel
import de.osm.roadtripweather.domain.RouteGeometry
import de.osm.roadtripweather.domain.RouteWeatherStop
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
 *
 * Caches the computed route + resolved checkpoint places so unchanged routes are not recalculated,
 * and caches the weather forecast for 30 minutes before refreshing only the weather data.
 */
class RoadTripPlannerRepository(
  private val apiClient: RoadTripApiClient = RoadTripApiClient(),
  private val clockMs: () -> Long = System::currentTimeMillis,
) {

  private data class RouteCacheKey(
    val originKey: String,
    val destinationKey: String,
    val sampleCount: Int,
    val routingMode: RoutingMode,
    val language: AppLanguage,
  )

  private data class CachedRouteArtifacts(
    val routeKey: RouteCacheKey,
    val originPlace: GeocodedPlace,
    val destinationPlace: GeocodedPlace,
    val route: RouteGeometry,
    val placeLabels: List<ResolvedPlaceLabel>,
  )

  private data class CachedTripPlan(
    val routeKey: RouteCacheKey,
    val departureEpochMinute: Long,
    val plan: TripWeatherPlan,
    val weatherFetchedAtEpochMs: Long,
  )

  private val cacheLock = Any()
  private var cachedRoute: CachedRouteArtifacts? = null
  private var cachedPlan: CachedTripPlan? = null

  companion object {
    const val WEATHER_CACHE_TTL_MS: Long = 30L * 60L * 1000L
    val sharedInstance: RoadTripPlannerRepository by lazy { RoadTripPlannerRepository() }
  }

  data class SharedDestinationResolution(
    val inputText: String,
    val resolvedPlace: GeocodedPlace?,
  )

  suspend fun resolveSharedDestination(
    rawText: String,
    subject: String? = null,
    language: AppLanguage = AppLanguage.DE,
  ): SharedDestinationResolution? {
    val initial = GoogleMapsLinkDecoder.parse(rawText, subject)
    val decoded = if (initial.shortUrlToExpand != null) {
      val expandedUrl = runCatching { apiClient.resolveRedirectUrl(initial.shortUrlToExpand) }.getOrNull()
      if (!expandedUrl.isNullOrBlank()) {
        GoogleMapsLinkDecoder.parse(expandedUrl, initial.placeNameOrQuery)
      } else {
        initial
      }
    } else {
      initial
    }

    val coords = decoded.coordinates
    if (coords != null) {
      val label = decoded.placeNameOrQuery?.takeIf { it.isNotBlank() }
        ?: runCatching { apiClient.reverseGeocodeAddress(coords, language) }
          .getOrElse { "${"%.5f".format(java.util.Locale.US, coords.lat)}, ${"%.5f".format(java.util.Locale.US, coords.lon)}" }
      return SharedDestinationResolution(
        inputText = label,
        resolvedPlace = GeocodedPlace(
          query = label,
          displayName = label,
          location = coords,
          source = "Google Maps",
        ),
      )
    }

    val query = decoded.placeNameOrQuery?.takeIf { it.isNotBlank() } ?: return null
    val geocoded = runCatching { apiClient.geocode(query, language) }.getOrNull()
    return SharedDestinationResolution(
      inputText = geocoded?.displayName ?: query,
      resolvedPlace = geocoded,
    )
  }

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

  private fun placeCacheKey(input: String, preResolved: GeocodedPlace?): String =
    if (preResolved != null) {
      "resolved:${preResolved.location.lat},${preResolved.location.lon}:${preResolved.displayName}"
    } else {
      "input:${input.trim().lowercase()}"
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
    onStageChanged: (PlanningStage) -> Unit = {},
  ): TripWeatherPlan {
    val normalizedSampleCount = sampleCount.coerceIn(2, 50)
    val routeKey = RouteCacheKey(
      originKey = placeCacheKey(originInput, preResolvedOrigin),
      destinationKey = placeCacheKey(destinationInput, preResolvedDestination),
      sampleCount = normalizedSampleCount,
      routingMode = routingMode,
      language = language,
    )
    val departureEpochMinute = departureTime.toEpochSecond() / 60L
    val nowMs = clockMs()

    val (planHit, routeHit) = synchronized(cacheLock) {
      val currentPlan = cachedPlan
      val fullHit = if (
        currentPlan != null &&
        currentPlan.routeKey == routeKey &&
        currentPlan.departureEpochMinute == departureEpochMinute &&
        (nowMs - currentPlan.weatherFetchedAtEpochMs) < WEATHER_CACHE_TTL_MS
      ) {
        currentPlan.plan
      } else {
        null
      }
      val rHit = cachedRoute?.takeIf { it.routeKey == routeKey }
      fullHit to rHit
    }

    if (planHit != null) {
      return planHit
    }

    if (routeHit != null) {
      onStageChanged(PlanningStage.SAMPLING)
      val sampledPoints = GeometryUtils.sampleRouteEvenly(
        route = routeHit.route,
        sampleCount = normalizedSampleCount,
        departureTime = departureTime,
      )

      onStageChanged(PlanningStage.WEATHER)
      val forecasts = apiClient.fetchBatchedWeather(sampledPoints, language)
      val plan = assemblePlan(
        originPlace = routeHit.originPlace,
        destinationPlace = routeHit.destinationPlace,
        departureTime = departureTime,
        route = routeHit.route,
        sampledPoints = sampledPoints,
        placeLabels = routeHit.placeLabels,
        forecasts = forecasts,
      )
      synchronized(cacheLock) {
        cachedPlan = CachedTripPlan(
          routeKey = routeKey,
          departureEpochMinute = departureEpochMinute,
          plan = plan,
          weatherFetchedAtEpochMs = clockMs(),
        )
      }
      return plan
    }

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
      sampleCount = normalizedSampleCount,
      departureTime = departureTime,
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

    val plan = assemblePlan(
      originPlace = originPlace,
      destinationPlace = destinationPlace,
      departureTime = departureTime,
      route = route,
      sampledPoints = sampledPoints,
      placeLabels = placeLabels,
      forecasts = forecasts,
    )

    synchronized(cacheLock) {
      cachedRoute = CachedRouteArtifacts(
        routeKey = routeKey,
        originPlace = originPlace,
        destinationPlace = destinationPlace,
        route = route,
        placeLabels = placeLabels,
      )
      cachedPlan = CachedTripPlan(
        routeKey = routeKey,
        departureEpochMinute = departureEpochMinute,
        plan = plan,
        weatherFetchedAtEpochMs = clockMs(),
      )
    }
    return plan
  }

  private fun assemblePlan(
    originPlace: GeocodedPlace,
    destinationPlace: GeocodedPlace,
    departureTime: ZonedDateTime,
    route: RouteGeometry,
    sampledPoints: List<de.osm.roadtripweather.domain.SampledRoutePoint>,
    placeLabels: List<ResolvedPlaceLabel>,
    forecasts: List<de.osm.roadtripweather.domain.PointWeatherForecast>,
  ): TripWeatherPlan {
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
