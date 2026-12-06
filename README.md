# Road Trip Weather Planner (Android • OSM • EN / DE) — `v.001`

A complete native Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **osmdroid** that plans a road trip in Germany and displays the **projected hourly weather along the route at the estimated hour you pass through each checkpoint**. All default data sources are free and require **no API key**.

Includes **bilingual English (`EN`) & German (`DE`) support** — automatically matching the device locale on launch and switchable anytime via the in-app **`DE | EN`** toggle in the top app bar.

---

## Features & Prototype Parity

1. **Geocoding**
   - Accepts plain place names (e.g. `Berlin`, `Munich` / `München`) or literal coordinates (`52.52,13.405`).
   - Queries **Nominatim (OpenStreetMap)** first (`countrycodes=de`) with a descriptive `User-Agent` header and ~1 s request throttling.
   - Automatically falls back to the **Open-Meteo Geocoding API** (`count=1`) when Nominatim returns no results.

2. **Routing**
   - Default keyless routing via the public **OSRM server** (`overview=full&geometries=geojson`), converting GeoJSON `[lon, lat]` coordinates to `(lat, lon)`.
   - **Optional Google Maps Directions mode**: toggleable on the input screen with a user-supplied API key (decodes `overview_polyline` and sums `legs` for distance and duration).

3. **Even Distance Sampling & Arrival Time Projection**
   - Computes cumulative **Haversine** distances along the route polyline and samples `N` evenly spaced points (`step = total_distance / (N - 1)`).
   - Projects arrival time at each checkpoint as `departure_time + fraction * total_driving_duration`.

4. **Single Batched Weather Forecast**
   - Sends **one single batched request** with comma-separated latitudes and longitudes to **Open-Meteo** (`hourly=temperature_2m,precipitation,wind_speed_10m,weather_code&timezone=Europe/Berlin&forecast_days=16`).
   - Picks the nearest hourly slot in `Europe/Berlin` (clamped to available range) and warns with `no data` / `keine Daten` if points fall outside the ~16-day forecast horizon.

5. **Severity Classification & Bilingual WMO Labels**
   - **Bad / Schlecht (`#c62828`, row `#ffebee`)**: WMO `weather_code` in `51–99` **OR** `precipitation > 0.5 mm`.
   - **Caution / Vorsicht (`#f9a825`, row `#fffde7`)**: WMO `weather_code` in `{1, 2, 3, 45, 48}` **OR** `wind > 30 km/h`.
   - **Good / Gut (`#2e7d32`)**: everything else.
   - Switching `DE | EN` on the results screen immediately translates all UI labels, WMO weather descriptions, marker popups, and table columns without re-fetching network data.

---

## Project Structure

```text
RoadTripWeatherPlanner/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # INTERNET permission only + Application entry
        │   ├── res/
        │   │   ├── values/strings.xml       # English launcher name
        │   │   └── values-de/strings.xml    # German launcher name
        │   └── kotlin/de/osm/roadtripweather/
        │       ├── RoadTripWeatherApp.kt    # osmdroid cacheDir & User-Agent initialization
        │       ├── MainActivity.kt          # Compose root & navigation
        │       ├── domain/
        │       │   ├── Localization.kt      # AppLanguage (DE/EN) & centralized UI strings
        │       │   ├── Models.kt            # Domain data classes, Severity colors & exceptions
        │       │   ├── WeatherClassifier.kt # Bilingual WMO 0–99 descriptions & severity logic
        │       │   └── GeometryUtils.kt     # Haversine, even route sampling & Google polyline decoder
        │       ├── data/
        │       │   ├── RoadTripApiClient.kt # OkHttp + kotlinx.serialization client
        │       │   └── RoadTripPlannerRepository.kt
        │       └── ui/
        │           ├── RoadTripViewModel.kt # StateFlow ViewModel & language switching
        │           ├── LanguageToggle.kt    # Segmented DE | EN TopAppBar pill
        │           ├── InputScreen.kt       # Route inputs, presets, Date/Time pickers, Google toggle
        │           ├── ResultsScreen.kt     # 60% OSM Map + 40% scrollable timeline table
        │           ├── OsmRouteMapView.kt   # osmdroid MapView, polyline, numbered markers & popups
        │           └── FormattingUtils.kt   # Locale-aware date, time, distance & unit formatting
        └── test/kotlin/de/osm/roadtripweather/
            └── RoadTripPlannerTest.kt       # Unit tests (DE/EN WMO, severity, Haversine, MockWebServer)
```

---

## How to Build & Run

### Prerequisites
- **Android Studio** (Ladybug / Meerkat or newer) or **Android SDK** (`ANDROID_HOME` configured)
- **JDK 17+** (compatible with JDK 17–25)
- `minSdk = 26` (Android 8.0+), `compileSdk = 37`

### 1. Android Studio
1. Open Android Studio → **Open** → select the `RoadTripWeatherPlanner` folder.
2. Let **Gradle Sync** finish.
3. Select an emulator or physical Android device (API 26+ with internet access) and click **Run ▶**.

### 2. Command Line
Inside `RoadTripWeatherPlanner`:

```powershell
# Windows PowerShell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

```bash
# macOS / Linux
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
