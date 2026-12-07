# Road Trip Weather Planner (Android • OSM • EN / DE) — `v.002`

A complete native Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **osmdroid** that plans a door-to-door drive in Germany and displays the **projected hourly weather along the route at the estimated hour you pass through each area**. All default data sources are free and require **no API key**.

---

## What's New in `v.002`

1. **Full Street-Address Entry & Live OSM Autocomplete**
   - Enter full street addresses, house numbers, postcodes, landmarks/POIs, or town names for both journey start and end (e.g. `Pariser Platz 1, 10117 Berlin` → `Marienplatz 1, 80331 München`).
   - Live debounced address suggestions powered by **Komoot Photon (OSM)** (`bbox` Germany) + structured **Nominatim (`addressdetails=1`)** forward geocoding.
2. **Start Defaults to Current Location**
   - Automatically detects the device's current GPS/network location on startup (`DeviceLocationProvider`, no Google Play Services required) and reverse-geocodes it via OSM into your current street address / place name.
   - Includes a 1-tap **`📍 Current Location` / `📍 Mein Standort`** button to re-fetch anytime.
3. **Place Names & Nearest Place Names Replace Raw Coordinates**
   - Raw `lat, lon` strings are completely replaced across the timeline table (**`Place / Near`** / **`Ort / Nähe`** column) and map marker popups (`Start • ...`, `#4 • near Bayreuth` / `bei Bayreuth`, `End • ...`).
   - Intermediate highway checkpoints are reverse-geocoded concurrently via **Photon Reverse** (`radius=25 km`) with an offline 80-city `GermanPlacesCatalog` fallback so raw coordinates never appear.
4. **Settings Page for Theme, Language & Distance Units (System Defaults)**
   - **Appearance** (`System default` / `Light` / `Dark`), **Language** (`System default` / `English` / `Deutsch`), and **Distance units** (`System default` / `Kilometers (km)` / `Miles (mi)`) all default to your Android system settings and live on a dedicated **Settings** page (`⚙️` in the top app bar) rather than cluttering the main screens.
   - Features hue-preserving Dark Mode OpenStreetMap tiles (`DARK_OSM_TILE_FILTER`), dark marker `InfoWindow` popups, and dark crimson/amber severity row tints (`#38181c` / `#332a11`).

---

## Core Workflow & Prototype Parity

- **Routing**: Free public **OSRM** (`overview=full&geometries=geojson`) by default, plus optional **Google Maps Directions** mode (with user-supplied API key).
- **Even Distance Sampling**: Haversine cumulative distances along the polyline (`step = total_distance / (N - 1)`) and proportional arrival-time projection (`departure + fraction * duration`).
- **Single Batched Weather Call**: One comma-separated **Open-Meteo** request (`hourly=temperature_2m,precipitation,wind_speed_10m,weather_code&timezone=Europe/Berlin&forecast_days=16`).
- **Severity Rules & Colors**:
  - **Bad / Schlecht (`#c62828`, row `#ffebee`)**: WMO `weather_code` in `51–99` **OR** `precipitation > 0.5 mm`.
  - **Caution / Vorsicht (`#f9a825`, row `#fffde7`)**: WMO `weather_code` in `{1, 2, 3, 45, 48}` **OR** `wind > 30 km/h`.
  - **Good / Gut (`#2e7d32`)**: everything else.
- **Bilingual (`EN` / `DE`)**: Auto-detects system language on startup with an instant **`DE | EN`** toggle in the `TopAppBar`.
- **Interactive UI Preview**: Open [`docs/ui-mockup.html`](docs/ui-mockup.html) in any browser to explore the `v.002` screens interactively.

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
