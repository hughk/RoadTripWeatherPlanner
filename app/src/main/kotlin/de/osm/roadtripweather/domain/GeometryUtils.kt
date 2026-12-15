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
   * and projects arrival time at each sample.
   *
   * When [roadTypes] is non-empty and the route carries OSRM segment speeds, each segment's
   * duration is `distance / (user's average speed for that segment's classified road type)`,
   * and arrival times are interpolated over the cumulative time profile. Otherwise arrival
   * falls back to `departureTime + fraction * totalDurationSeconds` (router duration).
   */
  fun sampleRouteEvenly(
    route: RouteGeometry,
    sampleCount: Int,
    departureTime: ZonedDateTime,
    roadTypes: List<RoadType> = emptyList(),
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

    // Cumulative travel time (seconds) at each polyline node, from the user's road-type speeds.
    val segmentDurations = RoadTypeProfile.segmentDurationsSeconds(route, roadTypes)
    val cumTimeAtNode = segmentDurations?.let { durations ->
      DoubleArray(poly.size).also { cum ->
        for (i in durations.indices) cum[i + 1] = cum[i] + durations[i]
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

      val arrivalSeconds = when {
        i == 0 -> 0L
        i == sampleCount - 1 && cumTimeAtNode != null -> cumTimeAtNode.last().roundToLong()
        cumTimeAtNode != null -> {
          val segStartDist = cumDist[segIdx]
          val segEndDist = cumDist[segIdx + 1]
          val segLen = segEndDist - segStartDist
          val t = if (segLen <= 1e-9) 0.0 else ((targetMeters - segStartDist) / segLen).coerceIn(0.0, 1.0)
          (cumTimeAtNode[segIdx] + t * (cumTimeAtNode[segIdx + 1] - cumTimeAtNode[segIdx])).roundToLong()
        }
        else -> (fraction * route.totalDurationSeconds).roundToLong()
      }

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
}
