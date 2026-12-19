package de.osm.roadtripweather.desktop

import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.LanguageMode
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.prefs.Preferences

data class DesktopSettings(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val languageMode: LanguageMode = LanguageMode.SYSTEM,
  val distanceUnitMode: DistanceUnitMode = DistanceUnitMode.SYSTEM,
)

object DesktopSettingsStore {
  private val prefs: Preferences = Preferences.userNodeForPackage(DesktopSettingsStore::class.java)

  fun load(): DesktopSettings {
    val theme = runCatching {
      ThemeMode.valueOf(prefs.get("theme_mode", ThemeMode.SYSTEM.name))
    }.getOrDefault(ThemeMode.SYSTEM)

    val lang = runCatching {
      LanguageMode.valueOf(prefs.get("language_mode", LanguageMode.SYSTEM.name))
    }.getOrDefault(LanguageMode.SYSTEM)

    val unit = runCatching {
      DistanceUnitMode.valueOf(prefs.get("distance_unit_mode", DistanceUnitMode.SYSTEM.name))
    }.getOrDefault(DistanceUnitMode.SYSTEM)

    return DesktopSettings(
      themeMode = theme,
      languageMode = lang,
      distanceUnitMode = unit,
    )
  }

  fun save(settings: DesktopSettings) {
    prefs.put("theme_mode", settings.themeMode.name)
    prefs.put("language_mode", settings.languageMode.name)
    prefs.put("distance_unit_mode", settings.distanceUnitMode.name)
    runCatching { prefs.flush() }
  }

  fun loadLastDestination(): String? =
    prefs.get("last_destination", null)?.takeIf { it.isNotBlank() }

  fun saveLastDestination(destination: String) {
    val trimmed = destination.trim()
    if (trimmed.isNotEmpty()) {
      prefs.put("last_destination", trimmed)
      runCatching { prefs.flush() }
    }
  }

  fun loadGoogleApiKey(): String = prefs.get("google_api_key", "")
  fun saveGoogleApiKey(key: String) {
    prefs.put("google_api_key", key)
    runCatching { prefs.flush() }
  }
}

object DesktopLocationProvider {
  /**
   * Approximate IP-based geolocation for PC desktops without GPS hardware.
   * Returns null if offline or outside Europe.
   */
  suspend fun fetchApproximateLocation(client: OkHttpClient): LatLon? = withContext(Dispatchers.IO) {
    runCatching {
      val req = Request.Builder()
        .url("https://ipapi.co/json/")
        .header("User-Agent", DesktopAppInfo.USER_AGENT)
        .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@withContext null
        val body = resp.body?.string() ?: return@withContext null
        val obj = Json.parseToJsonElement(body).jsonObject
        val lat = obj["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@withContext null
        val lon = obj["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@withContext null
        LatLon(lat = lat, lon = lon)
      }
    }.getOrNull()
  }
}

object DesktopAppInfo {
  const val APP_VERSION = "v.008"
  const val USER_AGENT =
    "RoadTripWeatherPlanner/$APP_VERSION (de.osm.roadtripweather.desktop; Desktop OSM Weather Route Planner)"

  fun tileCacheDir(): File {
    val localAppData = System.getenv("LOCALAPPDATA")
    val base = if (!localAppData.isNullOrBlank()) {
      File(localAppData, "RoadTripWeatherPlanner/tiles")
    } else {
      File(System.getProperty("user.home"), ".cache/roadtripweatherplanner/tiles")
    }
    return base.apply { mkdirs() }
  }
}
