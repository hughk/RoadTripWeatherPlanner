# PROMPT: Build an OSM-based Android App — "Road Trip Weather Planner"

You are an expert Android developer. Build a complete, working Android application that implements the "Road Trip Weather Planner" design below. The app plans a drive in Germany and shows the weather **along the route at the projected hour you will pass through each area**. All data sources are free and require no API key by default.

## 1. App concept (from the existing Python prototype)

The prototype workflow (must be replicated in the app):

1. **Geocoding** — place names (e.g. "Berlin") resolve to coordinates. Use **Nominatim (OpenStreetMap)** first with a country filter (`countrycodes=de`), then fall back to the **Open-Meteo Geocoding API** (`https://geocoding-api.open-meteo.com/v1/search?name=...&count=1&language=de`). Accept either a plain name or literal coordinates ("52.52,13.405"). Respect Nominatim usage policy: send a descriptive User-Agent header and throttle between queries (~1 s).
2. **Routing** — driving route from the free public **OSRM server**: `https://router.project-osrm.org/route/v1/driving/{lon1},{lat1};{lon2},{lat2}?overview=full&geometries=geojson`. GeoJSON coordinates are [lon, lat] — convert to (lat, lon). Optionally support **Google Maps Directions API** mode (user supplies their own key; decode the encoded polyline; sum legs for distance/duration).
3. **Timing** — sample N points evenly along the route **by distance** (haversine cumulative distances; step = total_distance / (N-1)). Projected arrival time at each point = departure time + fraction of total OSRM driving duration.
4. **Weather** — **ONE single batched request** to Open-Meteo: `https://api.open-meteo.com/v1/forecast?latitude=<comma-separated lats>&longitude=<comma-separated lons>&hourly=temperature_2m,precipitation,wind_speed_10m,weather_code&timezone=Europe/Berlin&forecast_days=16`. Open-Meteo returns a list when multiple coordinates are requested. For each point, pick the hourly slot matching the projected arrival hour (nearest hour; clamp to available range). Forecast horizon is ~16 days — warn and show "keine Daten" for out-of-range points.
5. **Report** — interactive map with the route drawn and color-coded markers per sampled point, plus a timeline table.

## 2. Severity logic (must be identical to prototype)

- **Bad (red)**: WMO weather_code in 51–99 (all precipitation/severe codes) OR precipitation > 0.5 mm.
- **Caution (yellow)**: weather_code in {1, 2, 3, 45, 48} OR wind > 30 km/h.
- **Good (green)**: everything else.
- Colors: green `#2e7d32`, yellow `#f9a825`, red `#c62828`. Labels: "Gut", "Vorsicht", "Schlecht".

## 3. WMO code descriptions (German labels)

0 Klar/Sonnig, 1 Überwiegend klar, 2 Teilweise bewölkt, 3 Bedeckt, 45 Nebel, 48 Reifnebel, 51 Leichter Nieselregen, 53 Nieselregen, 55 Starker Nieselregen, 56 Eisregen, 57 Starker Eisregen, 61 Leichter Regen, 63 Regen, 65 Starker Regen, 66 Eisregen, 67 Starker Eisregen, 71 Leichter Schneefall, 73 Schneefall, 75 Starker Schneefall, 77 Schneekorner, 80 Regenschauer, 81 Regenschauer stark, 82 Heftige Regenschauer, 85 Schneeschauer, 86 Starke Schneeschauer, 95 Gewitter, 96 Gewitter mit Hagel, 99 Starkes Gewitter mit Hagel. Unknown → "Unbekannt", missing data → "keine Daten".

## 4. Technical requirements

- **Language:** Kotlin. **UI:** Jetpack Compose (Material 3) preferred; if Compose map integration is awkward, use **osmdroid** for the OSM map view inside a Compose/View hybrid.
- **Networking:** OkHttp + kotlinx.serialization (or Gson). All HTTP calls off the main thread (coroutines / Dispatchers.IO). Handle errors gracefully with user-visible messages (geocoding failed, routing failed, forecast out of range).
- **Map:** OpenStreetMap tiles (osmdroid default tile source or a Compose-compatible OSM map widget). Draw the route as a polyline; markers color-coded by severity; tapping a marker shows popup details: arrival time (weekday, dd.mm.yyyy HH:mm), condition description, temperature °C, wind km/h, precipitation mm, and "km X der Strecke".
- **Input screen:** origin and destination fields (accept city names or "lat,lon" strings), departure date+time picker, number of samples slider (default ~10–20), optional toggle for Google routing mode with API key field.
- **Results screen:** map (60% of screen height) + scrollable timeline table with severity-colored rows (red rows background #ffebee, yellow #fffde7), columns: arrival time, distance km, coordinates, condition, temp, wind, precipitation. Header shows origin → destination.
- **Permissions:** INTERNET only. No location permission needed unless you add a "current location" convenience button (optional).
- **minSdk:** 26 (or 24 if osmdroid constraints allow). Target latest SDK.
- **No paid services, no registration.** Everything stays local except the API calls.

## 5. Deliverables

Produce the complete Android project:

1. Full Gradle project structure (settings.gradle, build.gradle app + project, gradle wrapper files or instructions).
2. All Kotlin source files: data models, API client (geocoding, OSRM routing, optional Google mode, batched weather), geometry helpers (haversine, cumulative distances, even sampling, arrival-time projection), severity logic, Compose UI screens (input, results), ViewModel(s).
3. AndroidManifest.xml with INTERNET permission, osmdroid configuration if used.
4. A README explaining how to build/run (Android Studio, `./gradlew assembleDebug`) and the app usage flow.
5. Verify the code compiles logically (no missing imports, consistent APIs); self-check and fix any errors before delivering.

## 6. Quality bar

- Faithful to the prototype's math and severity rules — do not invent different thresholds.
- Clean, readable Kotlin; comments where logic is non-obvious.
- The app must work end-to-end with the free public APIs alone (no keys).
- German UI labels for weather descriptions (as in prototype); app chrome language may be English or German — choose German to match the prototype's `lang="de"` report.
