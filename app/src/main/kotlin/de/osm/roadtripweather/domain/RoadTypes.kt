package de.osm.roadtripweather.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * A user-editable road type with its assumed average driving speed.
 *
 * `minSpeedKmh` is the classification lower bound: an OSRM route segment whose
 * router speed is at least this value belongs to this road type. Types are
 * matched from the highest `minSpeedKmh` down, and the type with the lowest
 * bound acts as the catch-all for any slower segment.
 */
@Serializable
data class RoadType(
  val id: String = UUID.randomUUID().toString(),
  val nameDe: String,
  val nameEn: String,
  val averageSpeedKmh: Double,
  val minSpeedKmh: Double,
) {
  fun displayName(language: AppLanguage): String = when (language) {
    AppLanguage.DE -> nameDe
    AppLanguage.EN -> nameEn
  }

  companion object {
    fun defaultProfile(): List<RoadType> = listOf(
      RoadType(
        id = "autobahn",
        nameDe = "Autobahn",
        nameEn = "Highway",
        averageSpeedKmh = 110.0,
        minSpeedKmh = 100.0,
      ),
      RoadType(
        id = "landstrasse",
        nameDe = "Landstraße",
        nameEn = "Rural road",
        averageSpeedKmh = 75.0,
        minSpeedKmh = 50.0,
      ),
      RoadType(
        id = "innerorts",
        nameDe = "Innerorts",
        nameEn = "City traffic",
        averageSpeedKmh = 35.0,
        minSpeedKmh = 0.0,
      ),
    )
  }
}

/**
 * JSON (de)serialization for the persisted road-type list. Kept in the domain
 * layer so both [de.osm.roadtripweather.data.SettingsStore] and unit tests can
 * use it without Android framework dependencies.
 */
object RoadTypeCodec {
  val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  fun encode(roadTypes: List<RoadType>): String = json.encodeToString(roadTypes)

  /** Returns the decoded list, or `null` when [raw] is invalid JSON. */
  fun decode(raw: String): List<RoadType>? =
    runCatching { json.decodeFromString<List<RoadType>>(raw) }.getOrNull()
}

/**
 * Maps OSRM per-segment router speeds onto the user's road types and turns the
 * user's editable average speeds into per-segment durations used by
 * [GeometryUtils.sampleRouteEvenly].
 */
object RoadTypeProfile {

  /**
   * Picks the road type for a route segment with the given OSRM router speed:
   * the first type (ordered by descending `minSpeedKmh`) whose lower bound the
   * speed reaches, falling back to the type with the lowest bound so a
   * non-empty profile always classifies every segment. Returns `null` only for
   * an empty profile (router-duration fallback).
   */
  fun classifySpeed(speedKmh: Double, roadTypes: List<RoadType>): RoadType? {
    if (roadTypes.isEmpty()) return null
    val ordered = roadTypes.sortedByDescending { it.minSpeedKmh }
    return ordered.firstOrNull { speedKmh >= it.minSpeedKmh }
      ?: ordered.last()
  }

  /**
   * Per-polyline-segment travel durations (seconds) built from [route]'s
   * OSRM segment speeds and the user's road-type average speeds.
   *
   * Returns `null` when the route carries no segment speeds (e.g. Google
   * routing), when the profile is empty, or when sizes do not line up — the
   * caller then falls back to the router's total duration.
   */
  fun segmentDurationsSeconds(route: RouteGeometry, roadTypes: List<RoadType>): DoubleArray? {
    val speeds = route.segmentSpeedsKmh ?: return null
    if (roadTypes.isEmpty()) return null
    if (route.points.size < 2) return null
    if (speeds.size != route.points.size - 1) return null

    val durations = DoubleArray(speeds.size)
    for (i in speeds.indices) {
      val type = classifySpeed(speeds[i], roadTypes) ?: return null
      val speedKmh = type.averageSpeedKmh.coerceAtLeast(1.0)
      val distanceMeters = GeometryUtils.haversineMeters(route.points[i], route.points[i + 1])
      durations[i] = distanceMeters / (speedKmh / 3.6)
    }
    return durations
  }
}
