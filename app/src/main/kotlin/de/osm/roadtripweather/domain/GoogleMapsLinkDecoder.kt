package de.osm.roadtripweather.domain

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Result of parsing an incoming share text, Google Maps URL, or `geo:` URI.
 */
data class DecodedMapDestination(
  val coordinates: LatLon? = null,
  val placeNameOrQuery: String? = null,
  val shortUrlToExpand: String? = null,
)

/**
 * Decodes destination coordinates and/or place names from Google Maps shares,
 * full Google Maps URLs, and `geo:` URIs without requiring Android framework classes.
 */
object GoogleMapsLinkDecoder {

  private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
  private val dataPinCoordsRegex = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")
  private val atCoordsRegex = Regex("""@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
  private val latLonPrefixRegex = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*(?:\(([^)]+)\))?""")
  private val placeSegmentRegex = Regex("""/maps/place/([^/]+)""", RegexOption.IGNORE_CASE)

  fun parse(rawInput: String, fallbackLabel: String? = null): DecodedMapDestination {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return DecodedMapDestination(placeNameOrQuery = fallbackLabel?.trim()?.takeIf { it.isNotEmpty() })
    }

    if (trimmed.startsWith("geo:", ignoreCase = true)) {
      return parseGeoUri(trimmed, fallbackLabel)
    }

    val urlMatch = urlRegex.find(trimmed)
    if (urlMatch != null) {
      val url = urlMatch.value.trimEnd('.', ',', ';', ')')
      val textWithoutUrl = trimmed.replace(urlMatch.value, " ")
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(", ")
      val labelCandidate = textWithoutUrl.ifBlank { fallbackLabel?.trim().orEmpty() }
        .takeIf { it.isNotBlank() && !isGenericPinLabel(it) }

      if (isShortMapsUrl(url)) {
        return DecodedMapDestination(
          placeNameOrQuery = labelCandidate,
          shortUrlToExpand = url,
        )
      }
      return parseFullMapsUrl(url, labelCandidate)
    }

    val directCoords = parseLatLon(trimmed)
    if (directCoords != null) {
      return DecodedMapDestination(
        coordinates = directCoords.first,
        placeNameOrQuery = directCoords.second ?: fallbackLabel?.trim()?.takeIf { it.isNotEmpty() },
      )
    }

    return DecodedMapDestination(placeNameOrQuery = trimmed)
  }

  private fun parseGeoUri(geoUri: String, fallbackLabel: String?): DecodedMapDestination {
    val withoutScheme = geoUri.substringAfter(':', "")
    val coordPart = withoutScheme.substringBefore('?')
    val queryPart = withoutScheme.substringAfter('?', "")
    val queryParams = parseQueryParams(queryPart)

    var coords = parseLatLon(coordPart)?.first?.takeUnless { it.lat == 0.0 && it.lon == 0.0 }
    var label: String? = null

    val qParam = queryParams["q"]
    if (!qParam.isNullOrBlank()) {
      val qCoords = parseLatLon(qParam)
      if (qCoords != null) {
        if (coords == null) coords = qCoords.first
        label = qCoords.second
      } else {
        label = qParam.trim()
      }
    }

    if (label.isNullOrBlank()) {
      label = fallbackLabel?.trim()?.takeIf { it.isNotEmpty() && !isGenericPinLabel(it) }
    }

    return DecodedMapDestination(
      coordinates = coords,
      placeNameOrQuery = label,
    )
  }

  private fun parseFullMapsUrl(url: String, fallbackLabel: String?): DecodedMapDestination {
    val parsedUri = runCatching { URI(url) }.getOrNull()
    val queryParams = parseQueryParams(parsedUri?.rawQuery.orEmpty())

    // 1. Prefer exact pin coordinates (!3d...!4d...), then @lat,lon, then query params.
    var coords: LatLon? = dataPinCoordsRegex.find(url)?.let { match ->
      validLatLon(match.groupValues[1].toDoubleOrNull(), match.groupValues[2].toDoubleOrNull())
    }
    if (coords == null) {
      coords = atCoordsRegex.find(url)?.let { match ->
        validLatLon(match.groupValues[1].toDoubleOrNull(), match.groupValues[2].toDoubleOrNull())
      }
    }

    var queryLabel: String? = null
    for (key in listOf("destination", "daddr", "q", "query", "ll")) {
      val rawVal = queryParams[key] ?: continue
      val parsed = parseLatLon(rawVal)
      if (parsed != null) {
        if (coords == null) coords = parsed.first
        if (queryLabel == null && !parsed.second.isNullOrBlank()) {
          queryLabel = parsed.second
        }
      } else if (queryLabel == null && rawVal.isNotBlank()) {
        queryLabel = rawVal.trim()
      }
    }

    // 2. Extract /maps/place/<Place+Name>/ if present
    val pathPlace = placeSegmentRegex.find(parsedUri?.rawPath.orEmpty())?.let { match ->
      decodeComponent(match.groupValues[1])
        .replace('+', ' ')
        .trim()
        .takeIf { it.isNotEmpty() && parseLatLon(it) == null && !isGenericPinLabel(it) }
    }

    val resolvedLabel = pathPlace ?: queryLabel ?: fallbackLabel
    return DecodedMapDestination(
      coordinates = coords,
      placeNameOrQuery = resolvedLabel,
    )
  }

  private fun isShortMapsUrl(url: String): Boolean {
    val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
    val path = runCatching { URI(url).path?.lowercase() }.getOrNull().orEmpty()
    return host == "maps.app.goo.gl" ||
      (host == "goo.gl" && path.startsWith("/maps"))
  }

  private fun parseQueryParams(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    return rawQuery.split('&')
      .mapNotNull { pair ->
        val idx = pair.indexOf('=')
        if (idx <= 0) return@mapNotNull null
        val key = decodeComponent(pair.substring(0, idx)).lowercase()
        val value = decodeComponent(pair.substring(idx + 1).replace('+', ' '))
        key to value
      }
      .toMap()
  }

  private fun decodeComponent(value: String): String =
    runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)

  private fun parseLatLon(raw: String): Pair<LatLon, String?>? {
    val match = latLonPrefixRegex.find(raw) ?: return null
    val lat = match.groupValues[1].toDoubleOrNull()
    val lon = match.groupValues[2].toDoubleOrNull()
    val coords = validLatLon(lat, lon) ?: return null
    val label = match.groupValues[3].trim().takeIf { it.isNotEmpty() }
    return coords to label
  }

  private fun validLatLon(lat: Double?, lon: Double?): LatLon? {
    if (lat == null || lon == null) return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return LatLon(lat, lon)
  }

  private fun isGenericPinLabel(text: String): Boolean {
    val normalized = text.trim().lowercase()
    return normalized == "dropped pin" ||
      normalized == "gesetzte markierung" ||
      normalized == "shared location"
  }
}
