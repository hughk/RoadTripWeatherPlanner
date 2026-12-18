# Road Trip Weather Planner 🚗🌦️

Plan a drive in Germany and see the weather **along the route at the exact
hour you will pass through each area** — solving the problem that Google Maps
shows the route but knows nothing about weather.

## How it works

1. **Geocoding** – city names (e.g. "Berlin") are resolved to coordinates via
   the free [Open-Meteo Geocoding API](https://open-meteo.com/).
2. **Routing** – the driving route is fetched from the free
   [OSRM server](http://project-osrm.org/) (OpenStreetMap road network,
   same roads Google Maps would basically use). Optionally the
   **Google Maps Directions API** can be used instead (see below).
3. **Timing** – points are sampled evenly along the route (~every few dozen
   km) and your projected arrival time at each point is computed from your
   departure time and the total driving duration.
4. **Weather** – the free [Open-Meteo Forecast API](https://open-meteo.com/)
   provides an hourly forecast (temperature, precipitation, wind, weather
   condition in German) for each point at your projected arrival hour.
   All points are fetched in **one single request** (batched coordinates).
5. **Report** – a self-contained HTML file with an interactive Leaflet map:
   the route is drawn, and color-coded markers (🟢 good / 🟡 caution /
   🔴 bad weather) show the conditions at each point, plus a timeline table.

## Requirements

- Python 3.8+ — **no pip packages needed** (standard library only)

## Usage

```bash
# Basic: Berlin -> Munich, departing Saturday 8:00
python route_weather.py "Berlin" "Muenchen" --depart "2025-06-01 08:00"

# More detail (20 points along the route)
python route_weather.py "Hamburg" "Fuessen" --depart "2025-06-01 08:00" --samples 20

# Using raw coordinates instead of city names
python route_weather.py 52.5200,13.4050 48.1351,11.5820 --depart "2025-06-01 08:00"

# Custom output file
python route_weather.py "Koeln" "Berlin" --depart "2025-06-01 08:00" --output my_trip.html
```

Then open the generated `weather_report.html` in any browser.

### Using Google Maps routing instead (optional)

If you specifically want Google's routes (e.g. to match what you see in the
Google Maps app), get a Directions API key from the
[Google Cloud Console](https://console.cloud.google.com/google/maps-apis),
enable the **Directions API** for it, then:

```bash
# Windows (cmd)
set GOOGLE_MAPS_API_KEY=your_key_here
# Windows (PowerShell)
$env:GOOGLE_MAPS_API_KEY="your_key_here"

python route_weather.py "Berlin" "Muenchen" --depart "2025-06-01 08:00" --google
```

Note: the free OSRM routing is perfectly adequate for German roads and needs
no key or account — the Google mode is there if you want it.

## Notes & limits

- **Forecast horizon:** Open-Meteo forecasts ~16 days ahead. For trips beyond
  that, the tool warns you and shows "keine Daten" for out-of-range points.
- **Timing assumption:** arrival times assume a constant average speed over
  the whole trip (OSRM's duration estimate). Traffic jams, breaks and slower
  sections shift real arrival times — treat the weather as a planning guide,
  not gospel.
- **Umlauts:** the geocoder handles "Muenchen" style input; you can also try
  "München" directly (your terminal encoding must support it).
- All data sources are free and require no registration. Everything stays
  local except the API calls themselves.

## Files

| File | Purpose |
|------|---------|
| `route_weather.py` | The whole tool (single file, stdlib only) |
| `weather_report.html` | Generated output — open in a browser |