package de.osm.roadtripweather.data

import de.osm.roadtripweather.RoadTripWeatherApp
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.BERLIN_ZONE
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.GeocodingException
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.PointWeatherForecast
import de.osm.roadtripweather.domain.RouteGeometry
import de.osm.roadtripweather.domain.RoutingException
import de.osm.roadtripweather.domain.SampledRoutePoint
import de.osm.roadtripweather.domain.WeatherApiException
import de.osm.roadtripweather.domain.WeatherClassifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * HTTP client implementing all four data steps of the prototype:
 * 1. Nominatim (OSM) geocoding (`countrycodes=de`) with ~1 s throttling + Open-Meteo fallback
 * 2. OSRM GeoJSON routing + optional Google Maps Directions routing
 * 3. Single batched Open-Meteo 16-day hourly forecast query (`Europe/Berlin`)
 */
class RoadTripApiClient(
  private val httpClient: OkHttpClient = defaultOkHttpClient(),
  private val nominatimBaseUrl: String = "https://nominatim.openstreetmap.org",
  private val openMeteoGeocodingBaseUrl: String = "https://geocoding-api.open-meteo.com",
  private val osrmBaseUrl: String = "https://router.project-osrm.org",
  private val googleDirectionsBaseUrl: String = "https://maps.googleapis.com",
  private val openMeteoForecastBaseUrl: String = "https://api.open-meteo.com",
  private val nominatimMinIntervalMs: Long = 1_050L,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
  }

  private val nominatimMutex = Mutex()
  private var lastNominatimCallNano: Long = 0L

  /**
   * Resolves either literal `"lat,lon"` coordinates or a place name.
   * Queries Nominatim (`countrycodes=de`) first, then falls back to Open-Meteo Geocoding.
   */
  suspend fun geocode(
    rawInput: String,
    language: AppLanguage = AppLanguage.DE,
  ): GeocodedPlace = withContext(ioDispatcher) {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      throw GeocodingException(
        if (language == AppLanguage.DE) {
          "Bitte Start- und Zielort eingeben."
        } else {
          "Please enter both an origin and a destination."
        }
      )
    }

    GeometryUtils.parseLiteralCoordinates(trimmed)?.let { coords ->
      return@withContext GeocodedPlace(
        query = trimmed,
        displayName = coords.formatLatLon(4),
        location = coords,
        source = if (language == AppLanguage.DE) "Koordinaten" else "Coordinates",
      )
    }

    // 1. Primary: Nominatim (OpenStreetMap) with countrycodes=de & 1 req/s rate limit
    val nominatimResult = runCatching { queryNominatim(trimmed, language) }.getOrNull()
    if (nominatimResult != null) {
      return@withContext nominatimResult
    }

    // 2. Fallback: Open-Meteo Geocoding API
    val fallbackResult = runCatching { queryOpenMeteoGeocoding(trimmed, language) }.getOrElse { err ->
      val msg = if (language == AppLanguage.DE) {
        "Geocoding fehlgeschlagen für „$trimmed“: Netzwerkfehler (${err.localizedMessage ?: "Unbekannt"})."
      } else {
        "Geocoding failed for \"$trimmed\": network error (${err.localizedMessage ?: "Unknown"})."
      }
      throw GeocodingException(msg, err)
    }
    if (fallbackResult != null) {
      return@withContext fallbackResult
    }

    val notFoundMsg = if (language == AppLanguage.DE) {
      "Ort „$trimmed“ konnte nicht gefunden werden. Bitte einen deutschen Ortsnamen oder Koordinaten wie „52.52,13.405“ eingeben."
    } else {
      "Location \"$trimmed\" could not be found. Please enter a place in Germany or literal coordinates such as \"52.52,13.405\"."
    }
    throw GeocodingException(notFoundMsg)
  }

  private suspend fun queryNominatim(placeName: String, language: AppLanguage): GeocodedPlace? {
    nominatimMutex.withLock {
      if (lastNominatimCallNano != 0L && nominatimMinIntervalMs > 0L) {
        val elapsedMs = (System.nanoTime() - lastNominatimCallNano) / 1_000_000L
        val remainingMs = nominatimMinIntervalMs - elapsedMs
        if (remainingMs > 0L) {
          delay(remainingMs)
        }
      }
      lastNominatimCallNano = System.nanoTime()
    }

    val url = "$nominatimBaseUrl/search".toHttpUrl().newBuilder()
      .addQueryParameter("q", placeName)
      .addQueryParameter("format", "jsonv2")
      .addQueryParameter("limit", "1")
      .addQueryParameter("countrycodes", "de")
      .addQueryParameter("accept-language", language.code)
      .build()

    val body = executeGet(url.toString())
    val items = json.decodeFromString<List<NominatimItemDto>>(body)
    val first = items.firstOrNull() ?: return null
    val lat = first.lat.toDoubleOrNull() ?: return null
    val lon = first.lon.toDoubleOrNull() ?: return null
    val shortLabel = first.name?.takeIf { it.isNotBlank() }
      ?: first.displayName?.substringBefore(",")?.trim()
      ?: placeName

    return GeocodedPlace(
      query = placeName,
      displayName = shortLabel,
      location = LatLon(lat = lat, lon = lon),
      source = "Nominatim (OSM)",
    )
  }

  private fun queryOpenMeteoGeocoding(placeName: String, language: AppLanguage): GeocodedPlace? {
    val url = "$openMeteoGeocodingBaseUrl/v1/search".toHttpUrl().newBuilder()
      .addQueryParameter("name", placeName)
      .addQueryParameter("count", "1")
      .addQueryParameter("language", language.code)
      .addQueryParameter("format", "json")
      .build()

    val body = executeGet(url.toString())
    val dto = json.decodeFromString<OpenMeteoGeoResponseDto>(body)
    val first = dto.results?.firstOrNull() ?: return null
    val label = buildString {
      append(first.name)
      if (!first.admin1.isNullOrBlank() && !first.admin1.equals(first.name, ignoreCase = true)) {
        append(" (").append(first.admin1).append(")")
      }
    }
    return GeocodedPlace(
      query = placeName,
      displayName = label,
      location = LatLon(lat = first.latitude, lon = first.longitude),
      source = "Open-Meteo Geocoding",
    )
  }

  /**
   * Queries the public OSRM driving router (`overview=full&geometries=geojson`).
   * Converts GeoJSON `[lon, lat]` coordinates to `[LatLon(lat, lon)]`.
   */
  suspend fun fetchRouteOsrm(
    origin: LatLon,
    destination: LatLon,
    language: AppLanguage = AppLanguage.DE,
  ): RouteGeometry = withContext(ioDispatcher) {
    val coordsSegment = String.format(
      Locale.US,
      "%.6f,%.6f;%.6f,%.6f",
      origin.lon,
      origin.lat,
      destination.lon,
      destination.lat,
    )
    val url = "$osrmBaseUrl/route/v1/driving/$coordsSegment".toHttpUrl().newBuilder()
      .addQueryParameter("overview", "full")
      .addQueryParameter("geometries", "geojson")
      .build()

    val body = try {
      executeGet(url.toString())
    } catch (e: Exception) {
      val msg = if (language == AppLanguage.DE) {
        "OSRM-Routenberechnung fehlgeschlagen: ${e.localizedMessage ?: "Netzwerkfehler"}."
      } else {
        "OSRM routing failed: ${e.localizedMessage ?: "network error"}."
      }
      throw RoutingException(msg, e)
    }

    val parsed = try {
      json.decodeFromString<OsrmRouteResponseDto>(body)
    } catch (e: Exception) {
      val msg = if (language == AppLanguage.DE) {
        "Ungültige Antwort vom OSRM-Routing-Server."
      } else {
        "Invalid response from OSRM routing server."
      }
      throw RoutingException(msg, e)
    }

    if (!parsed.code.equals("Ok", ignoreCase = true) || parsed.routes.isNullOrEmpty()) {
      val reason = parsed.message ?: parsed.code ?: "NoRoute"
      val msg = if (language == AppLanguage.DE) {
        "Keine Fahrstrecke gefunden (OSRM: $reason)."
      } else {
        "No driving route found (OSRM: $reason)."
      }
      throw RoutingException(msg)
    }

    val bestRoute = parsed.routes.first()
    val geoCoords = bestRoute.geometry?.coordinates.orEmpty()
    val latLonPoints = geoCoords.mapNotNull { pair ->
      if (pair.size >= 2) {
        // GeoJSON order is [lon, lat] -> convert to (lat, lon)
        LatLon(lat = pair[1], lon = pair[0])
      } else {
        null
      }
    }

    if (latLonPoints.isEmpty()) {
      throw RoutingException(
        if (language == AppLanguage.DE) {
          "OSRM lieferte eine leere Routengeometrie."
        } else {
          "OSRM returned an empty route geometry."
        }
      )
    }

    RouteGeometry(
      points = latLonPoints,
      totalDistanceMeters = bestRoute.distance,
      totalDurationSeconds = bestRoute.duration,
      providerLabel = "OSRM (OpenStreetMap)",
    )
  }

  /**
   * Optional Google Maps Directions API mode (user supplies their own API key).
   * Decodes `overview_polyline.points` and sums `legs` for total distance and duration.
   */
  suspend fun fetchRouteGoogle(
    origin: LatLon,
    destination: LatLon,
    apiKey: String,
    language: AppLanguage = AppLanguage.DE,
  ): RouteGeometry = withContext(ioDispatcher) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isEmpty()) {
      throw RoutingException(
        if (language == AppLanguage.DE) {
          "Bitte einen gültigen Google Maps API-Schlüssel eingeben oder OSRM nutzen."
        } else {
          "Please provide a valid Google Maps API key or switch back to OSRM."
        }
      )
    }

    val originParam = String.format(Locale.US, "%.6f,%.6f", origin.lat, origin.lon)
    val destParam = String.format(Locale.US, "%.6f,%.6f", destination.lat, destination.lon)

    val url = "$googleDirectionsBaseUrl/maps/api/directions/json".toHttpUrl().newBuilder()
      .addQueryParameter("origin", originParam)
      .addQueryParameter("destination", destParam)
      .addQueryParameter("mode", "driving")
      .addQueryParameter("language", language.code)
      .addQueryParameter("key", cleanKey)
      .build()

    val body = try {
      executeGet(url.toString())
    } catch (e: Exception) {
      val msg = if (language == AppLanguage.DE) {
        "Google Directions Anfrage fehlgeschlagen: ${e.localizedMessage ?: "Netzwerkfehler"}."
      } else {
        "Google Directions request failed: ${e.localizedMessage ?: "network error"}."
      }
      throw RoutingException(msg, e)
    }

    val parsed = try {
      json.decodeFromString<GoogleDirectionsResponseDto>(body)
    } catch (e: Exception) {
      throw RoutingException(
        if (language == AppLanguage.DE) {
          "Ungültige Antwort von der Google Directions API."
        } else {
          "Invalid response from Google Directions API."
        },
        e,
      )
    }

    if (parsed.status != "OK" || parsed.routes.isNullOrEmpty()) {
      val detail = parsed.errorMessage ?: parsed.status ?: "Unknown"
      throw RoutingException(
        if (language == AppLanguage.DE) {
          "Google Routing fehlgeschlagen: $detail"
        } else {
          "Google routing failed: $detail"
        }
      )
    }

    val route = parsed.routes.first()
    val encodedPolyline = route.overviewPolyline?.points
      ?: throw RoutingException(
        if (language == AppLanguage.DE) {
          "Google Directions Antwort enthält keine Polyline."
        } else {
          "Google Directions response did not include an overview polyline."
        }
      )
    val points = GeometryUtils.decodeGooglePolyline(encodedPolyline)
    if (points.isEmpty()) {
      throw RoutingException(
        if (language == AppLanguage.DE) {
          "Google Polyline konnte nicht dekodiert werden."
        } else {
          "Could not decode Google encoded polyline."
        }
      )
    }

    val legs = route.legs.orEmpty()
    val totalDistMeters = legs.sumOf { it.distance?.value ?: 0.0 }
    val totalDurSeconds = legs.sumOf { it.duration?.value ?: 0.0 }

    RouteGeometry(
      points = points,
      totalDistanceMeters = totalDistMeters,
      totalDurationSeconds = totalDurSeconds,
      providerLabel = "Google Maps Directions",
    )
  }

  /**
   * Executes ONE single batched request to Open-Meteo for all sampled points along the route.
   * Matches each point's projected arrival time to the nearest hourly forecast slot in `Europe/Berlin`
   * (clamping within the available 16-day range and flagging out-of-range timestamps).
   */
  suspend fun fetchBatchedWeather(
    sampledPoints: List<SampledRoutePoint>,
    language: AppLanguage = AppLanguage.DE,
  ): List<PointWeatherForecast> = withContext(ioDispatcher) {
    if (sampledPoints.isEmpty()) return@withContext emptyList()

    val latsCsv = sampledPoints.joinToString(",") {
      String.format(Locale.US, "%.5f", it.location.lat)
    }
    val lonsCsv = sampledPoints.joinToString(",") {
      String.format(Locale.US, "%.5f", it.location.lon)
    }

    val url = "$openMeteoForecastBaseUrl/v1/forecast".toHttpUrl().newBuilder()
      .addQueryParameter("latitude", latsCsv)
      .addQueryParameter("longitude", lonsCsv)
      .addQueryParameter("hourly", "temperature_2m,precipitation,wind_speed_10m,weather_code")
      .addQueryParameter("timezone", "Europe/Berlin")
      .addQueryParameter("forecast_days", "16")
      .build()

    val body = try {
      executeGet(url.toString())
    } catch (e: Exception) {
      val msg = if (language == AppLanguage.DE) {
        "Wetterabfrage bei Open-Meteo fehlgeschlagen: ${e.localizedMessage ?: "Netzwerkfehler"}."
      } else {
        "Open-Meteo weather request failed: ${e.localizedMessage ?: "network error"}."
      }
      throw WeatherApiException(msg, e)
    }

    val rootElement: JsonElement = try {
      json.parseToJsonElement(body)
    } catch (e: Exception) {
      throw WeatherApiException(
        if (language == AppLanguage.DE) {
          "Ungültige JSON-Antwort von Open-Meteo."
        } else {
          "Invalid JSON response from Open-Meteo."
        },
        e,
      )
    }

    val locationDtos: List<OpenMeteoForecastItemDto> = try {
      when (rootElement) {
        is JsonArray -> json.decodeFromJsonElement<List<OpenMeteoForecastItemDto>>(rootElement)
        is JsonObject -> {
          if (rootElement["error"]?.toString() == "true") {
            val reason = rootElement["reason"]?.toString()?.trim('"') ?: "API error"
            throw WeatherApiException("Open-Meteo: $reason")
          }
          listOf(json.decodeFromJsonElement<OpenMeteoForecastItemDto>(rootElement))
        }
        else -> throw WeatherApiException("Unexpected Open-Meteo payload format.")
      }
    } catch (e: WeatherApiException) {
      throw e
    } catch (e: Exception) {
      throw WeatherApiException(
        if (language == AppLanguage.DE) {
          "Wetterdaten konnten nicht verarbeitet werden."
        } else {
          "Could not parse Open-Meteo forecast payload."
        },
        e,
      )
    }

    if (locationDtos.size != sampledPoints.size) {
      throw WeatherApiException(
        if (language == AppLanguage.DE) {
          "Open-Meteo lieferte ${locationDtos.size} Datensätze für ${sampledPoints.size} Routenpunkte."
        } else {
          "Open-Meteo returned ${locationDtos.size} records for ${sampledPoints.size} route points."
        }
      )
    }

    sampledPoints.mapIndexed { idx, sample ->
      extractForecastForArrival(sample.arrivalTime, locationDtos[idx], language)
    }
  }

  private fun extractForecastForArrival(
    arrivalTime: ZonedDateTime,
    dto: OpenMeteoForecastItemDto,
    language: AppLanguage,
  ): PointWeatherForecast {
    val hourly = dto.hourly
    val rawTimes = hourly?.time.orEmpty()
    if (rawTimes.isEmpty()) {
      return missingForecast(isOutOfRange = true, language = language)
    }

    val slotTimes = rawTimes.mapNotNull { raw ->
      runCatching {
        LocalDateTime.parse(raw, OPEN_METEO_HOUR_FORMATTER).atZone(BERLIN_ZONE)
      }.getOrNull()
    }
    if (slotTimes.isEmpty()) {
      return missingForecast(isOutOfRange = true, language = language)
    }

    val arrivalBerlin = arrivalTime.withZoneSameInstant(BERLIN_ZONE)
    val firstSlot = slotTimes.first()
    val lastSlot = slotTimes.last()

    if (
      arrivalBerlin.isBefore(firstSlot.minusHours(1)) ||
      arrivalBerlin.isAfter(lastSlot.plusHours(1))
    ) {
      return missingForecast(isOutOfRange = true, language = language)
    }

    var bestIdx = 0
    var bestDiffSeconds = Long.MAX_VALUE
    for (i in slotTimes.indices) {
      val diff = abs(Duration.between(arrivalBerlin, slotTimes[i]).seconds)
      if (diff < bestDiffSeconds) {
        bestDiffSeconds = diff
        bestIdx = i
      }
    }
    val clampedIdx = bestIdx.coerceIn(0, slotTimes.lastIndex)

    val code = hourly?.weatherCode?.getOrNull(clampedIdx)
    val temp = hourly?.temperature2m?.getOrNull(clampedIdx)
    val precip = hourly?.precipitation?.getOrNull(clampedIdx)
    val wind = hourly?.windSpeed10m?.getOrNull(clampedIdx)

    if (code == null && temp == null && precip == null && wind == null) {
      return missingForecast(isOutOfRange = true, language = language)
    }

    val condition = WeatherClassifier.describeWmoCode(code, language)
    val severity = WeatherClassifier.evaluateSeverity(
      weatherCode = code,
      precipitationMm = precip,
      windSpeedKmh = wind,
    )

    return PointWeatherForecast(
      weatherCode = code,
      conditionDescription = condition,
      temperatureC = temp,
      precipitationMm = precip,
      windSpeedKmh = wind,
      matchedSlotTime = slotTimes[clampedIdx],
      isOutOfRange = false,
      severity = severity,
    )
  }

  private fun missingForecast(
    isOutOfRange: Boolean,
    language: AppLanguage,
  ): PointWeatherForecast =
    PointWeatherForecast(
      weatherCode = null,
      conditionDescription = WeatherClassifier.missingDataLabel(language),
      temperatureC = null,
      precipitationMm = null,
      windSpeedKmh = null,
      matchedSlotTime = null,
      isOutOfRange = isOutOfRange,
      severity = WeatherClassifier.evaluateSeverity(null, null, null),
    )

  private fun executeGet(url: String): String {
    val request = Request.Builder()
      .url(url)
      .header("User-Agent", RoadTripWeatherApp.USER_AGENT)
      .header("Accept", "application/json")
      .get()
      .build()

    httpClient.newCall(request).execute().use { response ->
      val responseBody = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        throw IOException("HTTP ${response.code}: ${responseBody.take(180)}")
      }
      return responseBody
    }
  }

  companion object {
    private val OPEN_METEO_HOUR_FORMATTER: DateTimeFormatter =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.US)

    fun defaultOkHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()
  }
}

@Serializable
private data class NominatimItemDto(
  val lat: String,
  val lon: String,
  val name: String? = null,
  @SerialName("display_name") val displayName: String? = null,
)

@Serializable
private data class OpenMeteoGeoResponseDto(
  val results: List<OpenMeteoGeoItemDto>? = null,
)

@Serializable
private data class OpenMeteoGeoItemDto(
  val name: String,
  val latitude: Double,
  val longitude: Double,
  val admin1: String? = null,
  @SerialName("country_code") val countryCode: String? = null,
)

@Serializable
private data class OsrmRouteResponseDto(
  val code: String? = null,
  val message: String? = null,
  val routes: List<OsrmRouteDto>? = null,
)

@Serializable
private data class OsrmRouteDto(
  val distance: Double,
  val duration: Double,
  val geometry: OsrmGeometryDto? = null,
)

@Serializable
private data class OsrmGeometryDto(
  val coordinates: List<List<Double>>? = null,
)

@Serializable
private data class GoogleDirectionsResponseDto(
  val status: String? = null,
  @SerialName("error_message") val errorMessage: String? = null,
  val routes: List<GoogleRouteDto>? = null,
)

@Serializable
private data class GoogleRouteDto(
  @SerialName("overview_polyline") val overviewPolyline: GooglePolylineDto? = null,
  val legs: List<GoogleLegDto>? = null,
)

@Serializable
private data class GooglePolylineDto(
  val points: String? = null,
)

@Serializable
private data class GoogleLegDto(
  val distance: GoogleValueDto? = null,
  val duration: GoogleValueDto? = null,
)

@Serializable
private data class GoogleValueDto(
  val value: Double? = null,
)

@Serializable
private data class OpenMeteoForecastItemDto(
  val latitude: Double? = null,
  val longitude: Double? = null,
  val hourly: OpenMeteoHourlyDto? = null,
)

@Serializable
private data class OpenMeteoHourlyDto(
  val time: List<String>? = null,
  @SerialName("temperature_2m") val temperature2m: List<Double?>? = null,
  val precipitation: List<Double?>? = null,
  @SerialName("wind_speed_10m") val windSpeed10m: List<Double?>? = null,
  @SerialName("weather_code") val weatherCode: List<Int?>? = null,
)
