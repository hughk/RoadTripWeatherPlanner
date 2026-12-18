import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
  }

  sourceSets {
    main {
      kotlin {
        srcDir("src/main/kotlin")
        srcDir("../app/src/main/kotlin")
        exclude("de/osm/roadtripweather/MainActivity.kt")
        exclude("de/osm/roadtripweather/RoadTripWeatherApp.kt")
        exclude("de/osm/roadtripweather/car/**")
        exclude("de/osm/roadtripweather/data/DeviceLocationProvider.kt")
        exclude("de/osm/roadtripweather/ui/InputScreen.kt")
        exclude("de/osm/roadtripweather/ui/OsmRouteMapView.kt")
        exclude("de/osm/roadtripweather/ui/ResultsScreen.kt")
        exclude("de/osm/roadtripweather/ui/RoadTripViewModel.kt")
        exclude("de/osm/roadtripweather/ui/SettingsScreen.kt")
        exclude("de/osm/roadtripweather/ui/theme/**")
      }
    }
  }
}

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
  implementation(compose.desktop.currentOs)
  implementation(compose.material3)
  implementation(libs.kotlinx.coroutines.swing)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.okhttp)
}

compose.desktop {
  application {
    mainClass = "de.osm.roadtripweather.desktop.MainKt"

    nativeDistributions {
      targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg, TargetFormat.Deb)
      packageName = "RoadTripWeatherPlanner"
      packageVersion = "1.0.7"
      description = "Road Trip Weather Planner (Europe OSM Routing & Weather)"
      vendor = "RoadTripWeatherPlanner"
    }
  }
}
