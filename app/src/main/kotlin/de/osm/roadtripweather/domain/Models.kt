package de.osm.roadtripweather.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

val BERLIN_ZONE: ZoneId = ZoneId.of("Europe/Berlin")

/** Geographic coordinate in WGS84 degrees (latitude, longitude). */
data class LatLon(
  val lat: Double,
  val lon: Double,
) {
  fun formatLatLon(decimals: Int = 4): String =
    String.format(Locale.US, "%.${decimals}f, %.${decimals}f", lat, lon)
}

/** Result of resolving a place name or literal "lat,lon" input. */
data class GeocodedPlace(
  val query: String,
  val displayName: String,
  val location: LatLon,
  val source: String,
)

enum class RoutingMode {
  OSRM,
  GOOGLE,
}

/** Driving route polyline and totals returned by OSRM or Google Directions. */
data class RouteGeometry(
  val points: List<LatLon>,
  val totalDistanceMeters: Double,
  val totalDurationSeconds: Double,
  val providerLabel: String,
) {
  val totalDistanceKm: Double
    get() = totalDistanceMeters / 1000.0
}

/** One of N evenly spaced points along the route with projected arrival time. */
data class SampledRoutePoint(
  val index: Int,
  val location: LatLon,
  val distanceKm: Double,
  val fraction: Double,
  val arrivalTime: ZonedDateTime,
)

/**
 * Weather severity levels matching the Python prototype's exact colors and bilingual labels.
 *
 * - GOOD: green `#2e7d32` ("Gut" / "Good")
 * - CAUTION: yellow `#f9a825` ("Vorsicht" / "Caution"), table row `#fffde7`
 * - BAD: red `#c62828` ("Schlecht" / "Bad"), table row `#ffebee`
 */
enum class Severity(
  val labelDe: String,
  val labelEn: String,
  val colorArgb: Int,
  val rowBackgroundArgb: Long?,
) {
  GOOD(
    labelDe = "Gut",
    labelEn = "Good",
    colorArgb = 0xFF2E7D32.toInt(),
    rowBackgroundArgb = null,
  ),
  CAUTION(
    labelDe = "Vorsicht",
    labelEn = "Caution",
    colorArgb = 0xFFF9A825.toInt(),
    rowBackgroundArgb = 0xFFFFFDE7L,
  ),
  BAD(
    labelDe = "Schlecht",
    labelEn = "Bad",
    colorArgb = 0xFFC62828.toInt(),
    rowBackgroundArgb = 0xFFFFEBEEL,
  );

  fun label(language: AppLanguage): String = when (language) {
    AppLanguage.DE -> labelDe
    AppLanguage.EN -> labelEn
  }
}

/** Hourly weather forecast matched to a sampled route point's projected arrival hour. */
data class PointWeatherForecast(
  val weatherCode: Int?,
  val conditionDescription: String,
  val temperatureC: Double?,
  val precipitationMm: Double?,
  val windSpeedKmh: Double?,
  val matchedSlotTime: ZonedDateTime?,
  val isOutOfRange: Boolean,
  val severity: Severity,
) {
  fun localizedCondition(language: AppLanguage): String =
    WeatherClassifier.describeWmoCode(weatherCode, language)
}

/** Combined route checkpoint and projected weather. */
data class RouteWeatherStop(
  val point: SampledRoutePoint,
  val weather: PointWeatherForecast,
)

/** Complete output of a road trip weather calculation. */
data class TripWeatherPlan(
  val origin: GeocodedPlace,
  val destination: GeocodedPlace,
  val departureTime: ZonedDateTime,
  val route: RouteGeometry,
  val stops: List<RouteWeatherStop>,
  val hasOutOfRangeForecast: Boolean,
  val outOfRangeCount: Int,
)

/** Progress stages surfaced to the UI while planning. */
enum class PlanningStage(
  val messageDe: String,
  val messageEn: String,
) {
  GEOCODING_ORIGIN(
    messageDe = "Startort wird aufgelöst…",
    messageEn = "Resolving origin…",
  ),
  GEOCODING_DESTINATION(
    messageDe = "Zielort wird aufgelöst…",
    messageEn = "Resolving destination…",
  ),
  ROUTING(
    messageDe = "Fahrstrecke wird berechnet…",
    messageEn = "Calculating driving route…",
  ),
  SAMPLING(
    messageDe = "Streckenpunkte & Ankunftszeiten werden berechnet…",
    messageEn = "Sampling checkpoints & arrival times…",
  ),
  WEATHER(
    messageDe = "Wettervorhersage entlang der Route wird geladen…",
    messageEn = "Fetching batched route weather…",
  );

  fun message(language: AppLanguage): String = when (language) {
    AppLanguage.DE -> messageDe
    AppLanguage.EN -> messageEn
  }
}

open class PlannerException(message: String, cause: Throwable? = null) : Exception(message, cause)
class GeocodingException(message: String, cause: Throwable? = null) : PlannerException(message, cause)
class RoutingException(message: String, cause: Throwable? = null) : PlannerException(message, cause)
class WeatherApiException(message: String, cause: Throwable? = null) : PlannerException(message, cause)
