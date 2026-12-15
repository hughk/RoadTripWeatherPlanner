package de.osm.roadtripweather.data

import de.osm.roadtripweather.RoadTripWeatherApp
import de.osm.roadtripweather.domain.AddressSuggestion
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.EuropeanPlacesCatalog
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.GeocodingException
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.PointWeatherForecast
import de.osm.roadtripweather.domain.ResolvedPlaceLabel
import de.osm.roadtripweather.domain.RouteGeometry
import de.osm.roadtripweather.domain.RoutingException
import de.osm.roadtripweather.domain.SampledRoutePoint
import de.osm.roadtripweather.domain.WeatherApiException
import de.osm.roadtripweather.domain.WeatherClassifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * HTTP client for v.002:
 * - Full street-address & place geocoding: Nominatim (`addressdetails=1`) -> Photon OSM -> Open-Meteo
 * - Live address autocomplete suggestions via Komoot Photon OSM (`bbox` Germany)
 * - Reverse geocoding for current GPS location & route checkpoint nearest-place names
 * - OSRM GeoJSON routing + optional Google Maps Directions routing
 * - Single batched Open-Meteo 16-day hourly forecast query (`Europe/Berlin`)
 */
class RoadTripApiClient(
  private val httpClient: OkHttpClient = defaultOkHttpClient(),
  private val nominatimBaseUrl: String = "https://nominatim.openstreetmap.org",
  private val photonBaseUrl: String = "https://photon.komoot.io",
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
   * Resolves a street address, postcode, POI, city name, or literal `"lat,lon"`.
   * Even when literal coordinates are entered, resolves a human-readable place name!
   */
  suspend fun geocode(
    rawInput: String,
    language: AppLanguage = AppLanguage.DE,
  ): GeocodedPlace = withContext(ioDispatcher) {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      throw GeocodingException(
        if (language == AppLanguage.DE) {
          "Bitte Start- und Zieladresse eingeben."
        } else {
          "Please enter both a start and a destination address."
        }
      )
    }

    // If user typed literal "lat,lon", reverse-geocode into a readable place/nearest-place name
    GeometryUtils.parseLiteralCoordinates(trimmed)?.let { coords ->
      val resolvedLabel = reverseGeocodeAddress(coords, language)
      return@withContext GeocodedPlace(
        query = trimmed,
        displayName = resolvedLabel,
        location = coords,
        source = "OSM Reverse",
      )
    }

    // 1. Primary: Nominatim (OpenStreetMap) with countrycodes=de, addressdetails=1 & ~1 s throttle
    val nominatimResult = runCatching { queryNominatim(trimmed, language) }.getOrNull()
    if (nominatimResult != null) {
      return@withContext nominatimResult
    }

    // 2. Secondary OSM street-address fallback: Komoot Photon
    val photonResult = runCatching { queryPhotonForward(trimmed, language) }.getOrNull()
    if (photonResult != null) {
      return@withContext photonResult
    }

    // 3. City/town fallback: Open-Meteo Geocoding API
    val fallbackResult = runCatching { queryOpenMeteoGeocoding(trimmed, language) }.getOrElse { err ->
      val msg = if (language == AppLanguage.DE) {
        "Adresssuche fehlgeschlagen für „$trimmed“: Netzwerkfehler (${err.localizedMessage ?: "Unbekannt"})."
      } else {
        "Address lookup failed for \"$trimmed\": network error (${err.localizedMessage ?: "Unknown"})."
      }
      throw GeocodingException(msg, err)
    }
    if (fallbackResult != null) {
      return@withContext fallbackResult
    }

    val notFoundMsg = if (language == AppLanguage.DE) {
      "Adresse oder Ort „$trimmed“ wurde nicht gefunden. Bitte Straße + Ort in Europa eingeben."
    } else {
      "Address or place \"$trimmed\" could not be found. Please enter a valid address or town in Europe."
    }
    throw GeocodingException(notFoundMsg)
  }

  /**
   * Returns live street-address, POI, and city suggestions in Germany using Photon (OSM).
   */
  suspend fun searchAddressSuggestions(
    query: String,
    language: AppLanguage = AppLanguage.DE,
    limit: Int = 5,
  ): List<AddressSuggestion> = withContext(ioDispatcher) {
    val clean = query.trim()
    if (clean.length < 3 || GeometryUtils.parseLiteralCoordinates(clean) != null) {
      return@withContext emptyList()
    }

    runCatching {
      val url = "$photonBaseUrl/api/".toHttpUrl().newBuilder()
        .addQueryParameter("q", clean)
        .addQueryParameter("limit", (limit + 3).toString())
        .addQueryParameter("lang", language.code)
        // Bounding box covering Europe (SW lon,lat to NE lon,lat)
        .addQueryParameter("bbox", EUROPE_PHOTON_BBOX)
        .build()

      val body = executeGet(url.toString())
      val fc = json.decodeFromString<PhotonFeatureCollectionDto>(body)
      fc.features.orEmpty()
        .mapNotNull { feature -> featureToSuggestion(feature) }
        .distinctBy { it.fullAddress.lowercase(Locale.ROOT) }
        .take(limit)
    }.getOrDefault(emptyList())
  }

  /**
   * Reverse-geocodes GPS or literal coordinates into a street address or nearest place name.
   * Never returns raw coordinates.
   */
  suspend fun reverseGeocodeAddress(
    location: LatLon,
    language: AppLanguage = AppLanguage.DE,
  ): String = withContext(ioDispatcher) {
    // 1. Try Nominatim Reverse for full street + house number precision
    val nominatimAddress = runCatching { queryNominatimReverse(location, language) }.getOrNull()
    if (!nominatimAddress.isNullOrBlank()) {
      return@withContext nominatimAddress
    }

    // 2. Try Photon Reverse
    val photonPlace = runCatching { queryPhotonReverse(location, language, includeStreet = true) }.getOrNull()
    if (photonPlace != null) {
      return@withContext photonPlace.formatted(language)
    }

    // 3. Offline nearest European reference city fallback
    val offline = EuropeanPlacesCatalog.findNearest(location, language)
    EuropeanPlacesCatalog.formatPlaceWithProximity(offline.placeName, offline.isApproximate, language)
  }

  /**
   * Resolves human-readable place or nearest-place names for all N sampled points along the route.
   * Endpoints use the resolved origin/destination labels; intermediate points run concurrently
   * via Photon Reverse (`radius=25` km) with offline `GermanPlacesCatalog` fallback.
   */
  suspend fun resolveRoutePlaceNames(
    sampledPoints: List<SampledRoutePoint>,
    originPlace: GeocodedPlace,
    destinationPlace: GeocodedPlace,
    language: AppLanguage = AppLanguage.DE,
  ): List<ResolvedPlaceLabel> = withContext(ioDispatcher) {
    if (sampledPoints.isEmpty()) return@withContext emptyList()
    val lastIdx = sampledPoints.lastIndex
    val semaphore = Semaphore(permits = 5)

    coroutineScope {
      sampledPoints.mapIndexed { idx, pt ->
        async {
          when (idx) {
            0 -> ResolvedPlaceLabel(baseName = originPlace.displayName, isApproximate = false)
            lastIdx -> ResolvedPlaceLabel(baseName = destinationPlace.displayName, isApproximate = false)
            else -> semaphore.withPermit {
              resolveSingleCheckpointPlace(pt.location, language)
            }
          }
        }
      }.awaitAll()
    }
  }

  private fun resolveSingleCheckpointPlace(
    location: LatLon,
    language: AppLanguage,
  ): ResolvedPlaceLabel {
    val photonMatch = runCatching {
      queryPhotonReverse(location, language, includeStreet = false)
    }.getOrNull()
    if (photonMatch != null) {
      return photonMatch
    }

    val offline = EuropeanPlacesCatalog.findNearest(location, language)
    return ResolvedPlaceLabel(
      baseName = offline.placeName,
      isApproximate = offline.isApproximate,
    )
  }

  private suspend fun throttleNominatim() {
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
  }

  private suspend fun queryNominatim(query: String, language: AppLanguage): GeocodedPlace? {
    throttleNominatim()

    val url = "$nominatimBaseUrl/search".toHttpUrl().newBuilder()
      .addQueryParameter("q", query)
      .addQueryParameter("format", "jsonv2")
      .addQueryParameter("limit", "1")
      .addQueryParameter("countrycodes", EUROPE_COUNTRY_CODES_CSV)
      .addQueryParameter("addressdetails", "1")
      .addQueryParameter("accept-language", language.code)
      .build()

    val body = executeGet(url.toString())
    val items = json.decodeFromString<List<NominatimItemDto>>(body)
    val first = items.firstOrNull() ?: return null
    val lat = first.lat?.toDoubleOrNull() ?: return null
    val lon = first.lon?.toDoubleOrNull() ?: return null
    val formatted = formatNominatimLabel(first) ?: query

    return GeocodedPlace(
      query = query,
      displayName = formatted,
      location = LatLon(lat = lat, lon = lon),
      source = "Nominatim (OSM)",
    )
  }

  private suspend fun queryNominatimReverse(location: LatLon, language: AppLanguage): String? {
    throttleNominatim()

    val url = "$nominatimBaseUrl/reverse".toHttpUrl().newBuilder()
      .addQueryParameter("lat", String.format(Locale.US, "%.6f", location.lat))
      .addQueryParameter("lon", String.format(Locale.US, "%.6f", location.lon))
      .addQueryParameter("format", "jsonv2")
      .addQueryParameter("addressdetails", "1")
      .addQueryParameter("accept-language", language.code)
      .build()

    val body = executeGet(url.toString())
    val dto = json.decodeFromString<NominatimItemDto>(body)
    return formatNominatimLabel(dto)
  }

  private fun formatNominatimLabel(item: NominatimItemDto): String? {
    val addr = item.address
    if (addr != null) {
      val street = addr.road ?: addr.pedestrian ?: addr.footway ?: addr.residential
      val house = addr.houseNumber
      val locality = addr.city ?: addr.town ?: addr.village ?: addr.municipality ?: addr.suburb ?: addr.county
      val streetLine = when {
        !street.isNullOrBlank() && !house.isNullOrBlank() -> "$street $house"
        !street.isNullOrBlank() -> street
        else -> null
      }
      val poiName = item.name?.takeIf {
        it.isNotBlank() &&
          it != house &&
          !it.equals(street, ignoreCase = true) &&
          !it.equals(locality, ignoreCase = true)
      }

      val built = when {
        poiName != null && locality != null -> "$poiName, $locality"
        streetLine != null && locality != null -> "$streetLine, $locality"
        streetLine != null -> streetLine
        locality != null -> locality
        poiName != null -> poiName
        else -> null
      }
      if (!built.isNullOrBlank()) return built
    }

    return item.name?.takeIf { it.isNotBlank() && it.any(Char::isLetter) }
      ?: item.displayName?.split(",")?.map { it.trim() }?.firstOrNull { it.any(Char::isLetter) }
  }

  private fun queryPhotonForward(query: String, language: AppLanguage): GeocodedPlace? {
    val url = "$photonBaseUrl/api/".toHttpUrl().newBuilder()
      .addQueryParameter("q", query)
      .addQueryParameter("limit", "5")
      .addQueryParameter("lang", language.code)
      .addQueryParameter("bbox", EUROPE_PHOTON_BBOX)
      .build()

    val body = executeGet(url.toString())
    val fc = json.decodeFromString<PhotonFeatureCollectionDto>(body)
    val features = fc.features.orEmpty()
    val chosen = features.firstOrNull {
      it.properties?.countrycode?.uppercase(Locale.ROOT) in EUROPEAN_COUNTRY_CODE_SET
    } ?: features.firstOrNull() ?: return null

    val suggestion = featureToSuggestion(chosen) ?: return null
    return GeocodedPlace(
      query = query,
      displayName = suggestion.fullAddress,
      location = suggestion.location,
      source = "Photon (OSM)",
    )
  }

  private fun queryPhotonReverse(
    location: LatLon,
    language: AppLanguage,
    includeStreet: Boolean,
  ): ResolvedPlaceLabel? {
    val url = "$photonBaseUrl/reverse".toHttpUrl().newBuilder()
      .addQueryParameter("lat", String.format(Locale.US, "%.5f", location.lat))
      .addQueryParameter("lon", String.format(Locale.US, "%.5f", location.lon))
      .addQueryParameter("radius", "25")
      .addQueryParameter("limit", "1")
      .addQueryParameter("lang", language.code)
      .build()

    val body = executeGet(url.toString())
    val fc = json.decodeFromString<PhotonFeatureCollectionDto>(body)
    val first = fc.features?.firstOrNull() ?: return null
    val props = first.properties ?: return null
    val coords = first.geometry?.coordinates
    val featureLoc = if (coords != null && coords.size >= 2) {
      LatLon(lat = coords[1], lon = coords[0])
    } else {
      location
    }

    val locality = props.city
      ?: props.town
      ?: props.village
      ?: props.municipality
      ?: props.district
      ?: props.county
      ?: props.name?.takeIf { it.any(Char::isLetter) }

    if (includeStreet) {
      val street = props.street
      val house = props.housenumber
      val streetPart = when {
        !street.isNullOrBlank() && !house.isNullOrBlank() -> "$street $house"
        !street.isNullOrBlank() -> street
        else -> null
      }
      if (streetPart != null && locality != null) {
        return ResolvedPlaceLabel(baseName = "$streetPart, $locality", isApproximate = false)
      }
    }

    if (locality.isNullOrBlank()) return null
    val distKm = GeometryUtils.haversineMeters(location, featureLoc) / 1000.0
    return ResolvedPlaceLabel(
      baseName = locality,
      isApproximate = distKm > 4.5,
    )
  }

  private fun featureToSuggestion(feature: PhotonFeatureDto): AddressSuggestion? {
    val coords = feature.geometry?.coordinates ?: return null
    if (coords.size < 2) return null
    val latLon = LatLon(lat = coords[1], lon = coords[0])
    val props = feature.properties ?: return null

    val street = props.street
    val house = props.housenumber
    val locality = props.city ?: props.town ?: props.village ?: props.municipality ?: props.county
    val postcode = props.postcode
    val state = props.state

    val streetLine = when {
      !street.isNullOrBlank() && !house.isNullOrBlank() -> "$street $house"
      !street.isNullOrBlank() -> street
      else -> null
    }
    val primary = when {
      !props.name.isNullOrBlank() && streetLine != null && !props.name.equals(street, ignoreCase = true) ->
        "${props.name} ($streetLine)"
      streetLine != null -> streetLine
      !props.name.isNullOrBlank() -> props.name
      !locality.isNullOrBlank() -> locality
      else -> return null
    }

    val cityWithPostal = listOfNotNull(postcode, locality)
      .joinToString(" ")
      .trim()
      .ifEmpty { null }

    val secondary = listOfNotNull(
      cityWithPostal?.takeIf { !it.equals(primary, ignoreCase = true) },
      state?.takeIf { !it.equals(locality, ignoreCase = true) },
    ).joinToString(", ")

    val fullDisplay = when {
      locality != null && !primary.contains(locality, ignoreCase = true) -> "$primary, $locality"
      else -> primary
    }

    return AddressSuggestion(
      primaryText = primary,
      secondaryText = secondary,
      fullAddress = fullDisplay,
      location = latLon,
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
      .addQueryParameter("annotations", "distance,duration")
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
      throw RoutingException(
        if (language == AppLanguage.DE) {
          "Ungültige Antwort vom OSRM-Routing-Server."
        } else {
          "Invalid response from OSRM routing server."
        },
        e,
      )
    }

    if (!parsed.code.equals("Ok", ignoreCase = true) || parsed.routes.isNullOrEmpty()) {
      val reason = parsed.message ?: parsed.code ?: "NoRoute"
      throw RoutingException(
        if (language == AppLanguage.DE) {
          "Keine Fahrstrecke gefunden (OSRM: $reason)."
        } else {
          "No driving route found (OSRM: $reason)."
        }
      )
    }

    val bestRoute = parsed.routes.first()
    val geoCoords = bestRoute.geometry?.coordinates.orEmpty()
    val latLonPoints = geoCoords.mapNotNull { pair ->
      if (pair.size >= 2) LatLon(lat = pair[1], lon = pair[0]) else null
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

    /**
     * Router speed (km/h) per polyline segment, computed from OSRM's per-segment
     * distance/duration annotations. Legs' annotations are flattened in geometry
     * order; `null` when annotations are missing or misaligned with the geometry
     * (the caller then falls back to the router's total duration).
     */
    val segmentSpeedsKmh: List<Double>? = run {
      val legs = bestRoute.legs.orEmpty()
      val legDistances = legs.map { it.annotation?.distance.orEmpty() }
      val legDurations = legs.map { it.annotation?.duration.orEmpty() }
      val totalSegments = legDistances.sumOf { it.size }
      if (totalSegments != latLonPoints.size - 1) return@run null
      val speeds = ArrayList<Double>(totalSegments)
      for (legIdx in legs.indices) {
        val distances = legDistances[legIdx]
        val durations = legDurations[legIdx]
        for (i in distances.indices) {
          val durationSec = durations.getOrNull(i) ?: return@run null
          if (durationSec <= 0.0) return@run null
          speeds.add(distances[i] / durationSec * 3.6)
        }
      }
      speeds
    }

    RouteGeometry(
      points = latLonPoints,
      totalDistanceMeters = bestRoute.distance,
      totalDurationSeconds = bestRoute.duration,
      providerLabel = "OSRM (OpenStreetMap)",
      segmentSpeedsKmh = segmentSpeedsKmh,
    )
  }

  /**
   * Optional Google Maps Directions API mode (user supplies their own API key).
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
      .addQueryParameter("timezone", "GMT")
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
        LocalDateTime.parse(raw, OPEN_METEO_HOUR_FORMATTER).atZone(ZoneOffset.UTC)
      }.getOrNull()
    }
    if (slotTimes.isEmpty()) {
      return missingForecast(isOutOfRange = true, language = language)
    }

    val arrivalUtc = arrivalTime.withZoneSameInstant(ZoneOffset.UTC)
    val firstSlot = slotTimes.first()
    val lastSlot = slotTimes.last()

    if (
      arrivalUtc.isBefore(firstSlot.minusHours(1)) ||
      arrivalUtc.isAfter(lastSlot.plusHours(1))
    ) {
      return missingForecast(isOutOfRange = true, language = language)
    }

    var bestIdx = 0
    var bestDiffSeconds = Long.MAX_VALUE
    for (i in slotTimes.indices) {
      val diff = abs(Duration.between(arrivalUtc, slotTimes[i]).seconds)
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
    const val EUROPE_PHOTON_BBOX = "-25.0,34.5,45.0,71.5"

    private val EUROPEAN_COUNTRY_CODE_SET = setOf(
      "AD", "AL", "AT", "BA", "BE", "BG", "BY", "CH", "CY", "CZ",
      "DE", "DK", "EE", "ES", "FI", "FO", "FR", "GB", "GG", "GI",
      "GR", "HR", "HU", "IE", "IM", "IS", "IT", "JE", "LI", "LT",
      "LU", "LV", "MC", "MD", "ME", "MK", "MT", "NL", "NO", "PL",
      "PT", "RO", "RS", "SE", "SI", "SK", "SM", "TR", "UA", "VA",
    )

    private val EUROPE_COUNTRY_CODES_CSV =
      EUROPEAN_COUNTRY_CODE_SET.joinToString(",") { it.lowercase(Locale.ROOT) }

    private val OPEN_METEO_HOUR_FORMATTER: DateTimeFormatter =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.US)

    fun defaultOkHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(18, TimeUnit.SECONDS)
        .readTimeout(22, TimeUnit.SECONDS)
        .callTimeout(32, TimeUnit.SECONDS)
        .build()
  }
}

@Serializable
private data class NominatimItemDto(
  val lat: String? = null,
  val lon: String? = null,
  val name: String? = null,
  @SerialName("display_name") val displayName: String? = null,
  val address: NominatimAddressDto? = null,
)

@Serializable
private data class NominatimAddressDto(
  val road: String? = null,
  val pedestrian: String? = null,
  val footway: String? = null,
  val residential: String? = null,
  @SerialName("house_number") val houseNumber: String? = null,
  val postcode: String? = null,
  val city: String? = null,
  val town: String? = null,
  val village: String? = null,
  val municipality: String? = null,
  val suburb: String? = null,
  val county: String? = null,
  val state: String? = null,
)

@Serializable
private data class PhotonFeatureCollectionDto(
  val features: List<PhotonFeatureDto>? = null,
)

@Serializable
private data class PhotonFeatureDto(
  val geometry: PhotonGeometryDto? = null,
  val properties: PhotonPropertiesDto? = null,
)

@Serializable
private data class PhotonGeometryDto(
  val coordinates: List<Double>? = null,
)

@Serializable
private data class PhotonPropertiesDto(
  val name: String? = null,
  val street: String? = null,
  val housenumber: String? = null,
  val postcode: String? = null,
  val city: String? = null,
  val town: String? = null,
  val village: String? = null,
  val municipality: String? = null,
  val district: String? = null,
  val county: String? = null,
  val state: String? = null,
  val countrycode: String? = null,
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
  val legs: List<OsrmLegDto>? = null,
)

@Serializable
private data class OsrmLegDto(
  val annotation: OsrmAnnotationDto? = null,
)

@Serializable
private data class OsrmAnnotationDto(
  val distance: List<Double>? = null,
  val duration: List<Double>? = null,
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
