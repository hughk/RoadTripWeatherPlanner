package de.osm.roadtripweather.domain

import java.time.ZonedDateTime
import java.util.Locale

/** Geographic coordinate in WGS84 degrees (latitude, longitude). */
data class LatLon(
  val lat: Double,
  val lon: Double,
) {
  fun formatLatLon(decimals: Int = 4): String =
    String.format(Locale.US, "%.${decimals}f, %.${decimals}f", lat, lon)
}

/** Result of resolving a street address, place name, or current GPS location. */
data class GeocodedPlace(
  val query: String,
  val displayName: String,
  val location: LatLon,
  val source: String,
)

/** Live address / POI / city autocomplete suggestion from OSM Photon. */
data class AddressSuggestion(
  val primaryText: String,
  val secondaryText: String,
  val fullAddress: String,
  val location: LatLon,
)

enum class RoutingMode {
  OSRM,
  GOOGLE,
}

/** User-selectable theme preference: follow Android system setting, force Light, or force Dark. */
enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

/** User-selectable language preference: follow Android system locale, force German, or force English. */
enum class LanguageMode {
  SYSTEM,
  DE,
  EN;

  fun resolveLanguage(): AppLanguage = when (this) {
    SYSTEM -> AppLanguage.fromSystemDefault()
    DE -> AppLanguage.DE
    EN -> AppLanguage.EN
  }
}

enum class DistanceUnit {
  KM,
  MILES,
}

/** User-selectable distance unit preference: follow system locale/region, force km, or force miles. */
enum class DistanceUnitMode {
  SYSTEM,
  KM,
  MILES;

  fun resolveUnit(locale: java.util.Locale = java.util.Locale.getDefault()): DistanceUnit = when (this) {
    SYSTEM -> fromLocale(locale)
    KM -> DistanceUnit.KM
    MILES -> DistanceUnit.MILES
  }

  companion object {
    private val IMPERIAL_ROAD_COUNTRIES = setOf("US", "GB", "LR", "MM", "PR", "VI", "GU", "AS", "MP")

    fun fromLocale(locale: java.util.Locale = java.util.Locale.getDefault()): DistanceUnit {
      val country = locale.country.uppercase(java.util.Locale.ROOT)
      return if (country in IMPERIAL_ROAD_COUNTRIES) DistanceUnit.MILES else DistanceUnit.KM
    }
  }
}

/** Driving route polyline and totals returned by OSRM or Google Directions. */
data class RouteGeometry(
  val points: List<LatLon>,
  val totalDistanceMeters: Double,
  val totalDurationSeconds: Double,
  val providerLabel: String,
  /**
   * OSRM router speed in km/h per polyline segment (`points.size - 1` entries),
   * or `null` when the provider does not provide segment annotations (Google).
   */
  val segmentSpeedsKmh: List<Double>? = null,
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

/** Resolved human-readable place or nearest-place name for a sampled route checkpoint. */
data class ResolvedPlaceLabel(
  val baseName: String,
  val isApproximate: Boolean,
) {
  fun formatted(language: AppLanguage): String =
    EuropeanPlacesCatalog.formatPlaceWithProximity(
      placeName = baseName,
      isApproximate = isApproximate,
      language = language,
    )
}

/** Combined route checkpoint, resolved place/nearest-place name, and projected weather. */
data class RouteWeatherStop(
  val point: SampledRoutePoint,
  val place: ResolvedPlaceLabel,
  val weather: PointWeatherForecast,
) {
  fun localizedPlaceName(language: AppLanguage): String = place.formatted(language)
}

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
    messageDe = "Startadresse wird aufgelöst…",
    messageEn = "Resolving start address…",
  ),
  GEOCODING_DESTINATION(
    messageDe = "Zieladresse wird aufgelöst…",
    messageEn = "Resolving destination address…",
  ),
  ROUTING(
    messageDe = "Fahrstrecke wird berechnet…",
    messageEn = "Calculating driving route…",
  ),
  SAMPLING(
    messageDe = "Streckenpunkte & Ankunftszeiten werden berechnet…",
    messageEn = "Sampling checkpoints & arrival times…",
  ),
  RESOLVING_PLACES(
    messageDe = "Ortsnamen entlang der Route werden ermittelt…",
    messageEn = "Resolving place names along route…",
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
