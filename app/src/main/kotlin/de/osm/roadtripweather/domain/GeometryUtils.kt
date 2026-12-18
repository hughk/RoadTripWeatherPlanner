package de.osm.roadtripweather.domain

import java.time.ZonedDateTime
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Geometry helpers for coordinate parsing, Haversine distance, cumulative polyline sampling,
 * arrival-time projection, and Google Encoded Polyline decoding.
 */
object GeometryUtils {

  private const val EARTH_RADIUS_METERS = 6_371_000.0
  private val COORD_REGEX =
    Regex("""^\s*([+-]?\d+(?:\.\d+)?)\s*,\s*([+-]?\d+(?:\.\d+)?)\s*$""")

  /**
   * Attempts to parse literal `"lat,lon"` strings (e.g. `"52.52,13.405"`).
   * Returns `null` if the string is a place name rather than valid coordinates.
   */
  fun parseLiteralCoordinates(raw: String): LatLon? {
    val match = COORD_REGEX.matchEntire(raw) ?: return null
    val lat = match.groupValues[1].toDoubleOrNull() ?: return null
    val lon = match.groupValues[2].toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return LatLon(lat = lat, lon = lon)
  }

  /** Great-circle Haversine distance in meters between two WGS84 points. */
  fun haversineMeters(a: LatLon, b: LatLon): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)

    val sinHalfLat = sin(dLat / 2.0)
    val sinHalfLon = sin(dLon / 2.0)
    val h = sinHalfLat.pow(2) + cos(lat1) * cos(lat2) * sinHalfLon.pow(2)
    val c = 2.0 * atan2(sqrt(h.coerceIn(0.0, 1.0)), sqrt((1.0 - h).coerceIn(0.0, 1.0)))
    return EARTH_RADIUS_METERS * c
  }

  /** Cumulative Haversine distances (in meters) along a polyline; index 0 is always `0.0`. */
  fun cumulativeDistancesMeters(points: List<LatLon>): DoubleArray {
    if (points.isEmpty()) return DoubleArray(0)
    val cum = DoubleArray(points.size)
    for (i in 1 until points.size) {
      cum[i] = cum[i - 1] + haversineMeters(points[i - 1], points[i])
    }
    return cum
  }

  /**
   * Samples [sampleCount] points evenly by cumulative Haversine distance (`step = total / (N - 1)`)
   * and projects arrival time at each sample as `departureTime + fraction * totalDurationSeconds`.
   */
  fun sampleRouteEvenly(
    route: RouteGeometry,
    sampleCount: Int,
    departureTime: ZonedDateTime,
  ): List<SampledRoutePoint> {
    require(sampleCount >= 2) { "Es müssen mindestens 2 Messpunkte ausgewählt werden." }
    require(route.points.isNotEmpty()) { "Routengeometrie enthält keine Koordinaten." }

    val poly = route.points
    if (poly.size == 1) {
      val single = poly.first()
      return List(sampleCount) { idx ->
        val fraction = idx.toDouble() / (sampleCount - 1).toDouble()
        val elapsedSec = (fraction * route.totalDurationSeconds).roundToLong()
        SampledRoutePoint(
          index = idx,
          location = single,
          distanceKm = 0.0,
          fraction = fraction,
          arrivalTime = departureTime.plusSeconds(elapsedSec),
        )
      }
    }

    val cumDist = cumulativeDistancesMeters(poly)
    val totalHaversineMeters = cumDist.last()

    if (totalHaversineMeters <= 0.0) {
      val origin = poly.first()
      return List(sampleCount) { idx ->
        val fraction = idx.toDouble() / (sampleCount - 1).toDouble()
        val elapsedSec = (fraction * route.totalDurationSeconds).roundToLong()
        SampledRoutePoint(
          index = idx,
          location = origin,
          distanceKm = 0.0,
          fraction = fraction,
          arrivalTime = departureTime.plusSeconds(elapsedSec),
        )
      }
    }

    val stepMeters = totalHaversineMeters / (sampleCount - 1).toDouble()
    val result = ArrayList<SampledRoutePoint>(sampleCount)
    var segIdx = 0

    for (i in 0 until sampleCount) {
      val fraction = i.toDouble() / (sampleCount - 1).toDouble()
      val targetMeters = (i.toDouble() * stepMeters).coerceIn(0.0, totalHaversineMeters)

      val interpolated: LatLon = when (i) {
        0 -> poly.first()
        sampleCount - 1 -> poly.last()
        else -> {
          while (segIdx < cumDist.size - 2 && cumDist[segIdx + 1] < targetMeters) {
            segIdx++
          }
          val segStartDist = cumDist[segIdx]
          val segEndDist = cumDist[segIdx + 1]
          val segLen = segEndDist - segStartDist
          val p0 = poly[segIdx]
          val p1 = poly[segIdx + 1]
          if (segLen <= 1e-9) {
            p0
          } else {
            val t = ((targetMeters - segStartDist) / segLen).coerceIn(0.0, 1.0)
            LatLon(
              lat = p0.lat + t * (p1.lat - p0.lat),
              lon = p0.lon + t * (p1.lon - p0.lon),
            )
          }
        }
      }

      val arrivalSeconds = (fraction * route.totalDurationSeconds).roundToLong()
      result.add(
        SampledRoutePoint(
          index = i,
          location = interpolated,
          distanceKm = targetMeters / 1000.0,
          fraction = fraction,
          arrivalTime = departureTime.plusSeconds(arrivalSeconds),
        )
      )
    }

    return result
  }

  /**
   * Decodes a Google Maps Encoded Polyline string (1e5 precision) into [LatLon] points.
   */
  fun decodeGooglePolyline(encoded: String): List<LatLon> {
    val poly = ArrayList<LatLon>()
    var index = 0
    val len = encoded.length
    var lat = 0
    var lng = 0

    while (index < len) {
      var b: Int
      var shift = 0
      var result = 0
      do {
        if (index >= len) break
        b = encoded[index++].code - 63
        result = result or ((b and 0x1f) shl shift)
        shift += 5
      } while (b >= 0x20)
      val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
      lat += dLat

      shift = 0
      result = 0
      do {
        if (index >= len) break
        b = encoded[index++].code - 63
        result = result or ((b and 0x1f) shl shift)
        shift += 5
      } while (b >= 0x20)
      val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
      lng += dLng

      poly.add(LatLon(lat = lat / 1E5, lon = lng / 1E5))
    }

    return poly
  }

  /**
   * Splits [routePoints] into consecutive sub-polylines between adjacent [stops] so each
   * segment can be rendered in the worse weather [Severity] of its two endpoints.
   */
  fun buildColoredRouteSegments(
    routePoints: List<LatLon>,
    stops: List<RouteWeatherStop>,
  ): List<ColoredRouteSegment> {
    if (routePoints.size < 2 || stops.isEmpty()) return emptyList()
    if (stops.size == 1) {
      return listOf(ColoredRouteSegment(routePoints, stops.first().weather.severity))
    }

    val cumDist = cumulativeDistancesMeters(routePoints)
    val totalDist = cumDist.last()
    if (totalDist <= 0.0) {
      val worst = stops.maxByOrNull { it.weather.severity.ordinal }?.weather?.severity ?: Severity.GOOD
      return listOf(ColoredRouteSegment(routePoints, worst))
    }

    val segments = ArrayList<ColoredRouteSegment>(stops.size - 1)
    for (i in 0 until stops.size - 1) {
      val startStop = stops[i]
      val endStop = stops[i + 1]
      val startDist = startStop.point.fraction.coerceIn(0.0, 1.0) * totalDist
      val endDist = endStop.point.fraction.coerceIn(0.0, 1.0) * totalDist

      val segPoints = ArrayList<LatLon>()
      segPoints.add(startStop.point.location)
      for (k in routePoints.indices) {
        val d = cumDist[k]
        if (d > startDist && d < endDist) {
          segPoints.add(routePoints[k])
        }
      }
      segPoints.add(endStop.point.location)

      val segmentSeverity = if (startStop.weather.severity.ordinal >= endStop.weather.severity.ordinal) {
        startStop.weather.severity
      } else {
        endStop.weather.severity
      }
      segments.add(ColoredRouteSegment(points = segPoints, severity = segmentSeverity))
    }
    return segments
  }
}

/** A contiguous slice of the route polyline colored by the worst weather severity of its endpoints. */
data class ColoredRouteSegment(
  val points: List<LatLon>,
  val severity: Severity,
)
