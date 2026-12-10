# Road Trip Weather Planner (Android • OSM • Europe) — `v.003`

A complete native Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **osmdroid** that plans a door-to-door drive **anywhere in Europe** and displays the **projected hourly weather along the route at the estimated hour you pass through each area**. All default data sources are free and require **no API key**.

---

## What's New in `v.003`

1. **Europe-Wide Geocoding & Address Autocomplete**
   - Expanded Nominatim (`countrycodes`) and Komoot Photon (`bbox=-25.0,34.5,45.0,71.5`) from Germany-only to **all of Europe**.
   - Supports full street addresses, postcodes, landmarks, and towns across European borders (e.g. `Champ de Mars 5, Paris` → `Dam, Amsterdam`, `Berlin` → `Prague`, `Munich` → `Milan`, `London` → `Edinburgh`).
2. **Timezone-Accurate European Weather (`GMT` / `UTC` + Local Clock)**
   - Open-Meteo batched weather requests now use `timezone=GMT` so cross-timezone European routes (e.g. UK `UTC+0` → France/Germany `UTC+1` → Greece/Finland `UTC+2`) match hourly forecasts accurately without timezone drift.
   - Departure and arrival times use the device's local `ZoneId.systemDefault()`.
3. **European Nearest-Place Fallback (`EuropeanPlacesCatalog`)**
   - Replaced the Germany-only fallback catalog with **130+ European cities and regional hubs** so rural highway checkpoints anywhere in Europe resolve to meaningful names (`near Lyon` / `bei Lyon`) instead of raw coordinates.
4. **Expanded Route Sampling (`5–40` Checkpoints)**
   - Increased the checkpoint slider to **40** to support longer multi-country European road trips.

---

## Core Features (`v.001` – `v.003`)

- **Start Defaults to Current Location**: Automatically detects your GPS/network location on startup (`DeviceLocationProvider`) and reverse-geocodes it into your current street address, with a 1-tap `📍 Current Location` button.
- **Routing**: Free public **OSRM** (`overview=full&geometries=geojson`) by default, plus optional **Google Maps Directions** mode (user-supplied API key).
- **Even Distance Sampling**: Haversine cumulative distances along the route polyline (`step = total_distance / (N - 1)`) and proportional arrival-time projection.
- **Severity Rules & Colors**:
  - **Bad / Schlecht (`#c62828`, row `#ffebee`)**: WMO `weather_code` in `51–99` **OR** `precipitation > 0.5 mm`.
  - **Caution / Vorsicht (`#f9a825`, row `#fffde7`)**: WMO `weather_code` in `{1, 2, 3, 45, 48}` **OR** `wind > 30 km/h`.
  - **Good / Gut (`#2e7d32`)**: everything else.
- **Settings Page (`⚙️`)**:
  - **Appearance**: `System default` / `Light` / `Dark` (with hue-preserving Dark Mode OSM map tiles).
  - **Language**: `System default` / `English` / `Deutsch`.
  - **Distance units**: `System default` / `Kilometers (km)` / `Miles (mi)`.
- **Interactive UI Preview**: Open [`docs/ui-mockup.html`](docs/ui-mockup.html) in any browser to explore the `v.003` Europe screens interactively.

---

## Build & Run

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
