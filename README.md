# Road Trip Weather Planner

Plans a driving route across Europe and shows the hourly weather forecast for evenly spaced checkpoints at the estimated time you will pass through each area.

There are two apps in this repository sharing the same routing, geocoding, and weather code:

- `app/` - Android app (Kotlin, Jetpack Compose, MapLibre, Android Auto)
- `desktop/` - Desktop app (Compose Multiplatform JVM)

Current version: `v.008`.

## What it does

- Takes a start address, destination, departure date/time, and number of route checkpoints (5 to 40).
- Uses your current location as the default start (GPS on Android, approximate IP lookup via `ipapi.co` on desktop).
- Calculates the driving route with OSRM by default, or Google Directions if you supply an API key.
- Samples points evenly along the route by Haversine distance and estimates arrival time at each point.
- Fetches hourly forecasts from Open-Meteo (`timezone=GMT` so cross-timezone routes match properly) and resolves nearby European place names so raw coordinates aren't shown.
- Caches computed routes and resolved checkpoint names so unchanged routes aren't recalculated. Weather data is reused for 30 minutes before refreshing only the forecast.
- Accepts destinations shared from Google Maps on Android (Share -> RoadTripWeatherPlanner, `geo:` URIs, and full or shortened `maps.app.goo.gl` URLs). You can also paste Google Maps URLs or `geo:` URIs into the desktop destination field.
- Includes Android Auto support (`CarAppService` under the `WEATHER` category) showing the active planned route from the phone or quick preset routes, with navigation handoff.

## Weather classification

Each checkpoint is rated using its WMO weather code, precipitation, and wind speed:

- **Good**: Dry clear to overcast skies (`0`, `1`, `2`, `3`) with precipitation `<= 0.5 mm` and wind `<= 30 km/h`.
- **Caution**: Fog (`45`, `48`), light drizzle (`51`), or slight rain (`61`) with precipitation `<= 0.5 mm`, or wind `> 30 km/h`.
- **Bad**: Moderate to heavy rain/drizzle, freezing precipitation, snow, thunderstorms, or precipitation `> 0.5 mm`.

## Settings

Both apps support light/dark/system theme, English/German/system language, and km/miles/system distance units. Android also includes a font size setting. Settings and the last destination are persisted locally.

## Data sources

No API key is required for the default setup:

- **Geocoding / autocomplete**: Nominatim and Komoot Photon (OpenStreetMap), with a built-in fallback list of European cities.
- **Routing**: OSRM (`router.project-osrm.org`), or optional Google Directions.
- **Weather**: Open-Meteo 16-day hourly forecast (`api.open-meteo.com`).
- **Map tiles**: OpenFreeMap (Positron) / OpenStreetMap contributors, plus RainViewer radar overlay.

Please be considerate of the public OSM/OSRM/Photon endpoints; requests send an identifying `User-Agent` and Nominatim calls are rate-limited.

## Building and running

Requirements: JDK 17+ and Android SDK (for `:app`).

Windows PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :desktop:run
```

macOS / Linux:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :desktop:run
```

The Android debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For a sideloaded debug build to show up in Android Auto, enable Developer mode and **Unknown sources** in the Android Auto app settings on your phone.

### Desktop shortcuts

- `Ctrl+Enter` - Calculate route and weather
- `Ctrl+,` - Open settings
- `Ctrl+Up` / `Ctrl+Down` - Step through checkpoints
- `Esc` - Close settings or clear selection

## Notes on Synology Drive / incremental builds

If Gradle reports `last-build.bin: not a regular file` when building inside a synced folder, run `:app:clean` before building:

```powershell
.\gradlew.bat :app:clean :app:testDebugUnitTest :app:assembleDebug
```

## License

Apache License 2.0. Copyright 2026 Hugh Kennedy. See [LICENSE](LICENSE) and [NOTICE](NOTICE) for third-party library and data attributions.
