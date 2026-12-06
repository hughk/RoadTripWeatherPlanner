package de.osm.roadtripweather

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File

class RoadTripWeatherApp : Application() {

  override fun onCreate() {
    super.onCreate()

    // Configure osmdroid tile caching inside app-private cacheDir (no storage permissions needed)
    // and set a descriptive User-Agent header per OpenStreetMap Tile & Nominatim Usage Policies.
    val osmConfig = Configuration.getInstance()
    osmConfig.load(this, getSharedPreferences("osmdroid_prefs", MODE_PRIVATE))
    osmConfig.userAgentValue = USER_AGENT

    val basePath = File(cacheDir, "osmdroid").apply { mkdirs() }
    val tileCache = File(basePath, "tiles").apply { mkdirs() }
    osmConfig.osmdroidBasePath = basePath
    osmConfig.osmdroidTileCache = tileCache
  }

  companion object {
    const val APP_VERSION = "v.001"
    const val USER_AGENT =
      "RoadTripWeatherPlanner/$APP_VERSION (de.osm.roadtripweather; Android OSM Weather Route Planner)"
  }
}
