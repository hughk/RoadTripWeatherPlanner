package de.osm.roadtripweather

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import org.maplibre.android.MapLibre

object TripPrefsStore {
  private var prefs: SharedPreferences? = null

  fun init(context: Context) {
    prefs = context.applicationContext.getSharedPreferences("trip_prefs", Context.MODE_PRIVATE)
  }

  fun getLastDestination(): String? = prefs?.getString("last_destination", null)?.takeIf { it.isNotBlank() }

  fun saveLastDestination(destination: String) {
    val trimmed = destination.trim()
    if (trimmed.isNotEmpty()) {
      prefs?.edit()?.putString("last_destination", trimmed)?.apply()
    }
  }

  fun getFontSizeModeName(): String? = prefs?.getString("font_size_mode", null)

  fun saveFontSizeModeName(modeName: String) {
    prefs?.edit()?.putString("font_size_mode", modeName)?.apply()
  }

  fun getLanguageModeName(): String? = prefs?.getString("language_mode", null)

  fun saveLanguageModeName(modeName: String) {
    prefs?.edit()?.putString("language_mode", modeName)?.apply()
  }

  fun getThemeModeName(): String? = prefs?.getString("theme_mode", null)

  fun saveThemeModeName(modeName: String) {
    prefs?.edit()?.putString("theme_mode", modeName)?.apply()
  }

  fun getDistanceUnitModeName(): String? = prefs?.getString("distance_unit_mode", null)

  fun saveDistanceUnitModeName(modeName: String) {
    prefs?.edit()?.putString("distance_unit_mode", modeName)?.apply()
  }
}

class RoadTripWeatherApp : Application() {

  override fun onCreate() {
    super.onCreate()
    TripPrefsStore.init(this)
    MapLibre.getInstance(this)
  }

  companion object {
    const val APP_VERSION = "v.008"
    const val USER_AGENT =
      "RoadTripWeatherPlanner/$APP_VERSION (de.osm.roadtripweather; Android OSM Weather Route Planner)"
  }
}
