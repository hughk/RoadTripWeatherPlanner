package de.osm.roadtripweather

import android.app.Application
import org.maplibre.android.MapLibre

class RoadTripWeatherApp : Application() {

  override fun onCreate() {
    super.onCreate()
    MapLibre.getInstance(this)
  }

  companion object {
    const val APP_VERSION = "v.004"
    const val USER_AGENT =
      "RoadTripWeatherPlanner/$APP_VERSION (de.osm.roadtripweather; Android OSM Weather Route Planner)"
  }
}
