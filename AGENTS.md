# AGENTS.md — Road Trip Weather Planner

Native Android app (Kotlin, Jetpack Compose Material 3, osmdroid) that plans a
door-to-door drive anywhere in Europe and shows projected hourly weather along
the route at the estimated passing time. All default data sources are free and
keyless: OSRM (routing), Open-Meteo (weather), Nominatim + Komoot Photon
(geocoding).

## Build & Test

Windows (Git Bash / PowerShell):

```bash
./gradlew.bat testDebugUnitTest   # run unit tests — run these before committing
./gradlew.bat assembleDebug       # build; APK lands in app/build/outputs/apk/debug/
```

- JDK 17, Android SDK compileSdk 37, minSdk 26.
- Versions are managed in `gradle/libs.versions.toml` (version catalog) — add
  dependencies there, not inline in `app/build.gradle.kts`.
- Unit tests live in `app/src/test/kotlin/de/osm/roadtripweather/RoadTripPlannerTest.kt`.
  There is no instrumented-test setup; `testDebugUnitTest` is the only test gate.

## Architecture

Single-module app (`:app`), package `de.osm.roadtripweather`, layering:

- `data/` — network & device access: `RoadTripApiClient` (OSRM / Open-Meteo /
  Nominatim / Photon), `RoadTripPlannerRepository` (orchestration),
  `DeviceLocationProvider` (GPS start location).
- `domain/` — pure Kotlin, unit-testable: `Models`, `GeometryUtils` (Haversine,
  even-distance route sampling), `WeatherClassifier` (severity rules),
  `EuropeanPlacesCatalog` (nearest-place fallback), `Localization` (EN/DE).
  Keep this layer free of Android framework imports where possible.
- `ui/` — Compose screens (`InputScreen`, `ResultsScreen`, `SettingsScreen`,
  `OsmRouteMapView` for osmdroid-in-Compose) and `RoadTripViewModel`.

## Domain Rules (do not change silently)

- **Weather severity** (`WeatherClassifier`):
  - Bad (red): moderate/heavy/freezing rain or drizzle, snow, thunderstorms
    (WMO 51–99 excluding light non-freezing 51/61) OR precipitation > 0.5 mm.
  - Caution (yellow): WMO {1, 2, 3, 45, 48, 51, 61} OR wind > 30 km/h.
  - Good (green): everything else.
- **Weather times are UTC** (`timezone=GMT` in Open-Meteo batch requests) so
  cross-timezone European routes stay accurate; display times use
  `ZoneId.systemDefault()`.
- **Geocoding is Europe-wide**: Nominatim with `countrycodes` filter, Photon
  with `bbox=-25.0,34.5,45.0,71.5`.
- **All API keys are optional** (only Google Maps Directions uses one, user
  supplied in Settings). Never add a required-key dependency to the default
  data path.
- **Bilingual UI**: every user-facing string must exist in both
  `res/values/strings.xml` (EN) and `res/values-de/strings.xml` (DE).

## Conventions

- Current version lives in `app/build.gradle.kts` (`versionCode` /
  `versionName`); bump both when releasing and update `README.md`'s
  "What's New" section.
- Interactive UI preview: `docs/ui-mockup.html` — keep it in sync with screen
  changes when practical.
- Commit messages: Conventional Commits style (`fix(domain): ...`,
  `feat(ui): ...`), matching existing history.
