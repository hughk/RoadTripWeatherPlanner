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
}

class RoadTripWeatherApp : Application() {

  override fun onCreate() {
    super.onCreate()
    TripPrefsStore.init(this)
    MapLibre.getInstance(this)
  }

  companion object {
    const val APP_VERSION = "v.005"
    const val USER_AGENT =
      "RoadTripWeatherPlanner/$APP_VERSION (de.osm.roadtripweather; Android OSM Weather Route Planner)"
  }
}
