#!/usr/bin/env python3
"""
Road Trip Weather Planner (Germany)
===================================
Plans a drive, samples points along the route, computes your projected
time of arrival at each point, fetches the weather forecast for exactly
that hour, and produces an interactive HTML report.

Data sources (all free, no API key required by default):
  - Routing:  OSRM public server (OpenStreetMap road network)
              Optional: Google Maps Directions API (set GOOGLE_MAPS_API_KEY)
  - Weather:  Open-Meteo Forecast API (hourly, Europe/Berlin timezone)
  - Geocoding: Open-Meteo Geocoding API (city names -> coordinates)

Only Python 3 standard library is used - no pip installs needed.

Usage:
  python route_weather.py "Berlin" "Muenchen" --depart "2025-06-01 08:00"
  python route_weather.py "Hamburg" "Fuessen" --depart "2025-06-01 08:00" --samples 15
  python route_weather.py 52.52,13.405 48.135,11.582 --depart "2025-06-01 08:00" --google
"""

import argparse
import json
import os
import time
import urllib.parse
import urllib.request
from datetime import datetime, timedelta

USER_AGENT = "roadtrip-weather-planner/1.0 (personal use)"


# ---------------------------------------------------------------------------
# HTTP helper
# ---------------------------------------------------------------------------
def http_get_json(url, headers=None):
    """GET a URL and parse the JSON response."""
    hdrs = {"User-Agent": USER_AGENT}
    if headers:
        hdrs.update(headers)
    req = urllib.request.Request(url, headers=hdrs)
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


# ---------------------------------------------------------------------------
# Geocoding: city name -> coordinates
# ---------------------------------------------------------------------------
def geocode(query, country="de"):
    """Resolve a place name to (lat, lon, display name).

    Accepts either a plain name ("Berlin") or a literal coordinate ("52.52,13.40").
    Uses Nominatim (OpenStreetMap) with a country filter first, then falls back
    to the Open-Meteo geocoder. The country filter prevents e.g. "Muenchen"
    matching a Austrian village instead of the Bavarian city.
    """
    # Already coordinates?
    parts = query.replace("(", "").replace(")", "").split(",")
    if len(parts) == 2:
        try:
            lat = float(parts[0])
            lon = float(parts[1])
            return lat, lon, f"{lat:.4f}, {lon:.4f}"
        except ValueError:
            pass

    # 1) Nominatim with country filter (User-Agent header is required by policy)
    try:
        url = (
            "https://nominatim.openstreetmap.org/search?"
            + urllib.parse.urlencode(
                {"q": query, "format": "json", "limit": 1, "countrycodes": country}
            )
        )
        data = http_get_json(url)
        if data:
            r = data[0]
            name = r.get("display_name", query).split(",")[0]
            return float(r["lat"]), float(r["lon"]), name
        time.sleep(1)  # be polite to Nominatim between queries
    except Exception:
        pass

    # 2) Fallback: Open-Meteo geocoding
    url = (
        "https://geocoding-api.open-meteo.com/v1/search?"
        + urllib.parse.urlencode({"name": query, "count": 1, "language": "de"})
    )
    data = http_get_json(url)
    results = data.get("results") or []
    if not results:
        raise SystemExit(f"Geocoding failed: no results for '{query}'")
    r = results[0]
    name = r["name"]
    if r.get("admin1"):
        name += f", {r['admin1']}"
    return r["latitude"], r["longitude"], name


# ---------------------------------------------------------------------------
# Google polyline decoding (only needed for the Google Maps mode)
# ---------------------------------------------------------------------------
def decode_google_polyline(encoded):
    """Decode Google's encoded polyline into a list of (lat, lon)."""
    points = []
    i = 0
    lat = 0
    lon = 0
    while i < len(encoded):
        for _ in range(2):  # latitude, then longitude
            shift = 0
            result = 0
            while True:
                b = ord(encoded[i]) - 63
                i += 1
                result |= (b & 0x1F) << shift
                shift += 5
                if b < 0x20:
                    break
            delta = ~(result >> 1) if result & 1 else result >> 1
            if _ == 0:
                lat += delta
            else:
                lon += delta
        points.append((lat / 1e5, lon / 1e5))
    return points


# ---------------------------------------------------------------------------
# Routing
# ---------------------------------------------------------------------------
def get_route_osrm(origin, destination):
    """Free routing via the public OSRM server.

    Returns (coords, distance_m, duration_s) where coords is [(lat, lon), ...].
    """
    url = (
        f"https://router.project-osrm.org/route/v1/driving/"
        f"{origin[1]},{origin[0]};{destination[1]},{destination[0]}"
        f"?overview=full&geometries=geojson"
    )
    data = http_get_json(url)
    if data.get("code") != "Ok" or not data.get("routes"):
        raise SystemExit(f"OSRM routing failed: {data.get('message', 'no route')}")
    route = data["routes"][0]
    # GeoJSON coordinates are [lon, lat] -> convert to (lat, lon)
    coords = [(c[1], c[0]) for c in route["geometry"]["coordinates"]]
    return coords, route["distance"], route["duration"]


def get_route_google(origin, destination, api_key):
    """Routing via Google Maps Directions API (requires your own API key).

    Returns (coords, distance_m, duration_s) where coords is [(lat, lon), ...].
    """
    url = (
        "https://maps.googleapis.com/maps/api/directions/json?"
        + urllib.parse.urlencode(
            {
                "origin": f"{origin[0]},{origin[1]}",
                "destination": f"{destination[0]},{destination[1]}",
                "region": "de",
                "key": api_key,
            }
        )
    )
    data = http_get_json(url)
    if data.get("status") != "OK" or not data.get("routes"):
        raise SystemExit(f"Google Directions failed: {data.get('status')} {data.get('error_message', '')}")
    route = data["routes"][0]
    coords = decode_google_polyline(route["overview_polyline"]["points"])
    distance = sum(leg["distance"]["value"] for leg in route["legs"])
    duration = sum(leg["duration"]["value"] for leg in route["legs"])
    return coords, distance, duration


# ---------------------------------------------------------------------------
# Geometry helpers
# ---------------------------------------------------------------------------
def haversine(a, b):
    """Great-circle distance in metres between two (lat, lon) points."""
    from math import radians, sin, cos, asin, sqrt

    lat1, lon1 = radians(a[0]), radians(a[1])
    lat2, lon2 = radians(b[0]), radians(b[1])
    h = sin((lat2 - lat1) / 2) ** 2 + cos(lat1) * cos(lat2) * sin((lon2 - lon1) / 2) ** 2
    return 2 * 6371000 * asin(sqrt(h))


def cumulative_distances(coords):
    """Cumulative distance (m) at each route vertex."""
    cum = [0.0]
    for i in range(1, len(coords)):
        cum.append(cum[-1] + haversine(coords[i - 1], coords[i]))
    return cum


def sample_points(coords, cum, total_distance, n_samples):
    """Pick n_samples points evenly spaced along the route by distance.

    Returns list of (lat, lon, distance_m).
    """
    if n_samples <= 2:
        targets = [0.0, total_distance]
    else:
        step = total_distance / (n_samples - 1)
        targets = [i * step for i in range(n_samples)]

    samples = []
    j = 0
    for target in targets:
        # advance j until cum[j] >= target
        while j < len(cum) - 1 and cum[j] < target:
            j += 1
        samples.append((coords[j][0], coords[j][1], target))
    return samples


# ---------------------------------------------------------------------------
# Weather
# ---------------------------------------------------------------------------
WMO_CODES = {
    0: "Klar/Sonnig",
    1: "Ueberwiegend klar",
    2: "Teilweise bewoelkt",
    3: "Bedeckt",
    45: "Nebel",
    48: "Reifnebel",
    51: "Leichter Nieselregen",
    53: "Nieselregen",
    55: "Starker Nieselregen",
    56: "Eisregen",
    57: "Starker Eisregen",
    61: "Leichter Regen",
    63: "Regen",
    65: "Starker Regen",
    66: "Eisregen",
    67: "Starker Eisregen",
    71: "Leichter Schneefall",
    73: "Schneefall",
    75: "Starker Schneefall",
    77: "Schneekorner",
    80: "Regenschauer",
    81: "Regenschauer, stark",
    82: "Heftige Regenschauer",
    85: "Schneeschauer",
    86: "Starke Schneeschauer",
    95: "Gewitter",
    96: "Gewitter mit Hagel",
    99: "Starkes Gewitter mit Hagel",
}

# WMO codes considered "bad weather" (red marker)
SEVERE_CODES = set(range(51, 100))


def fetch_weather(points, depart_local):
    """Fetch hourly weather for all points in ONE Open-Meteo request.

    points: list of (lat, lon, distance_m, arrival_datetime)
    Returns list of dicts with weather info per point.
    """
    lats = ",".join(f"{p[0]:.4f}" for p in points)
    lons = ",".join(f"{p[1]:.4f}" for p in points)
    url = (
        "https://api.open-meteo.com/v1/forecast?"
        + urllib.parse.urlencode(
            {
                "latitude": lats,
                "longitude": lons,
                "hourly": "temperature_2m,precipitation,wind_speed_10m,weather_code",
                "timezone": "Europe/Berlin",
                "forecast_days": 16,
            }
        )
    )
    data = http_get_json(url)
    # Open-Meteo returns a list when multiple coordinates are requested
    if isinstance(data, dict):
        data = [data]

    results = []
    for point, entry in zip(points, data):
        lat, lon, dist, arrival = point
        times = entry.get("hourly", {}).get("time", [])
        # Find the hourly slot matching the arrival time (nearest hour)
        idx = 0
        if times:
            target = arrival.strftime("%Y-%m-%dT%H:00")
            try:
                idx = times.index(target)
            except ValueError:
                # fall back to closest hour
                best = None
                for k, t in enumerate(times):
                # (kept simple: clamp to available range)
                    if t >= target:
                        best = max(0, k - 1)
                        break
                idx = best if best is not None else len(times) - 1

        def at(key):
            series = entry.get("hourly", {}).get(key, [])
            return series[idx] if idx < len(series) else None

        code = at("weather_code")
        results.append(
            {
                "lat": lat,
                "lon": lon,
                "distance_km": dist / 1000.0,
                "arrival": arrival,
                "temp": at("temperature_2m"),
                "precip": at("precipitation"),
                "wind": at("wind_speed_10m"),
                "code": code,
                "desc": WMO_CODES.get(int(code), "Unbekannt") if code is not None else "keine Daten",
            }
        )
    return results


# ---------------------------------------------------------------------------
# HTML report
# ---------------------------------------------------------------------------
def severity(r):
    """0 = good (green), 1 = caution (yellow), 2 = bad (red)."""
    code = r["code"]
    precip = r["precip"] or 0
    wind = r["wind"] or 0
    if (code is not None and int(code) in SEVERE_CODES) or precip > 0.5:
        return 2
    if (code is not None and int(code) in (1, 2, 3, 45, 48)) or wind > 30:
        return 1
    return 0


SEV_COLORS = ["#2e7d32", "#f9a825", "#c62828"]
SEV_LABELS = ["Gut", "Vorsicht", "Schlecht"]


def build_html(route_coords, weather_rows, origin_name, dest_name, depart, source_label):
    """Write a self-contained HTML report with Leaflet map + timeline table."""
    colors = [c for c in route_coords]
    map_points_json = json.dumps([[c[0], c[1]] for c in colors])
    markers_json = json.dumps(
        [
            {
                "pos": [r["lat"], r["lon"]],
                "color": SEV_COLORS[severity(r)],
                "label": SEV_LABELS[severity(r)],
                "popup": (
                    f"<b>{r['arrival'].strftime('%a %d.%m.%Y %H:%M')}</b><br>"
                    f"{r['desc']}<br>"
                    f"Temperatur: {r['temp']} °C<br>"
                    f"Wind: {r['wind']} km/h<br>"
                    f"Niederschlag: {r['precip']} mm<br>"
                    f"km {r['distance_km']:.0f} der Strecke"
                ),
            }
            for r in weather_rows
        ]
    )

    table_rows = "\n".join(
        f"<tr class='sev-{severity(r)}'>"
        f"<td>{r['arrival'].strftime('%a %d.%m. %H:%M')}</td>"
        f"<td>{r['distance_km']:.0f} km</td>"
        f"<td>{r['lat']:.4f}, {r['lon']:.4f}</td>"
        f"<td>{r['desc']}</td>"
        f"<td>{r['temp']} °C</td>"
        f"<td>{r['wind']} km/h</td>"
        f"<td>{r['precip']} mm</td>"
        f"</tr>"
        for r in weather_rows
    )

    total_km = weather_rows[-1]["distance_km"] if weather_rows else 0
    html = f"""<!DOCTYPE html>
<html lang="de">
<head>
<meta charset="utf-8">
<title>Roadtrip-Wetter: {origin_name} &rarr; {dest_name}</title>
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  body {{ font-family: system-ui, sans-serif; margin: 0; background: #f5f5f5; }}
  header {{ background: #1a237e; color: #fff; padding: 12px 20px; }}
  header h1 {{ margin: 0; font-size: 1.3em; }}
  header .sub {{ font-size: 0.9em; opacity: 0.85; }}
  #map {{ height: 60vh; width: 100%; }}
  .legend {{ background: #fff; padding: 8px 12px; border-radius: 6px;
             box-shadow: 0 1px 4px rgba(0,0,0,.3); line-height: 1.6; font-size: 0.85em; }}
  .dot {{ display: inline-block; width: 10px; height: 10px; border-radius: 50%; margin-right: 6px; }}
  table {{ border-collapse: collapse; width: 100%; background: #fff; font-size: 0.9em; }}
  th, td {{ border: 1px solid #ddd; padding: 6px 10px; text-align: left; }}
  th {{ background: #e8eaf6; }}
  tr.sev-2 td {{ background: #ffebee; }}
  tr.sev-1 td {{ background: #fffde7; }}
  .wrap {{ padding: 16px 20px; }}
</style>
</head>
<body>
<header>
  <h1>Roadtrip: {origin_name} &rarr; {dest_name}</h1>
  <div class="sub">Abfahrt: {depart.strftime('%A, %d.%m.%Y %H:%M')} &middot;
      Strecke: ~{total_km:.0f} km &middot; Routing: {source_label} &middot;
      Wetter: Open-Meteo (Europe/Berlin)</div>
</header>
<div id="map"></div>
<div class="wrap">
  <h2>Verlaufswetter entlang der Strecke</h2>
  <table>
    <thead><tr>
      <th>Ankunft (ca.)</th><th>Strecke</th><th>Koordinaten</th>
      <th>Wetter</th><th>Temperatur</th><th>Wind</th><th>Niederschlag</th>
    </tr></thead>
    <tbody>
{table_rows}
    </tbody>
  </table>
</div>
<script>
  var route = {map_points_json};
  var markers = {markers_json};
  var map = L.map('map');
  L.tileLayer('https://tile.openstreetmap.org/{{z}}/{{x}}/{{y}}.png',
      {{maxZoom: 19, attribution: '&copy; OpenStreetMap contributors'}}).addTo(map);
  L.polyline(route, {{color: '#1a237e', weight: 4, opacity: 0.8}}).addTo(map);
  markers.forEach(function(m) {{
    L.circleMarker(m.pos, {{radius: 9, color: m.color, fillColor: m.color,
        fillOpacity: 0.9, weight: 2}})
      .bindPopup(m.popup)
      .addTo(map);
  }});
  map.fitBounds(L.polyline(route).getBounds(), {{padding: [30, 30]}});

  var legend = L.control({{position: 'bottomright'}});
  legend.onAdd = function() {{
    var div = L.DomUtil.create('div', 'legend');
    div.innerHTML =
      '<span class="dot" style="background:#2e7d32"></span>Gut<br>' +
      '<span class="dot" style="background:#f9a825"></span>Vorsicht<br>' +
      '<span class="dot" style="background:#c62828"></span>Schlecht';
    return div;
  }};
  legend.addTo(map);
</script>
</body>
</html>
"""
    return html


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------
def main():
    parser = argparse.ArgumentParser(description="Road trip weather planner (Germany)")
    parser.add_argument("origin", help="Start: city name or 'lat,lon'")
    parser.add_argument("destination", help="Destination: city name or 'lat,lon'")
    parser.add_argument("--depart", required=True,
                        help='Departure, local time, e.g. "2025-06-01 08:00"')
    parser.add_argument("--samples", type=int, default=12,
                        help="Number of weather points along the route (default 12)")
    parser.add_argument("--google", action="store_true",
                        help="Use Google Maps Directions API (needs GOOGLE_MAPS_API_KEY)")
    parser.add_argument("--output", default="weather_report.html",
                        help="Output HTML file (default weather_report.html)")
    parser.add_argument("--country", default="de",
                        help="Country filter for geocoding (ISO code, default 'de' for Germany)")
    args = parser.parse_args()

    # Parse departure time
    try:
        depart = datetime.strptime(args.depart, "%Y-%m-%d %H:%M")
    except ValueError:
        raise SystemExit('Invalid --depart format. Use e.g. "2025-06-01 08:00"')

    print(f"Geocoding '{args.origin}' ...")
    origin = geocode(args.origin, args.country)
    print(f"Geocoding '{args.destination}' ...")
    dest = geocode(args.destination, args.country)
    print(f"  {origin[2]} -> {dest[2]}")

    # Get route
    google_key = os.environ.get("GOOGLE_MAPS_API_KEY")
    if args.google:
        if not google_key:
            raise SystemExit("Google mode requires GOOGLE_MAPS_API_KEY environment variable")
        print("Fetching route from Google Maps Directions API ...")
        coords, distance, duration = get_route_google(origin, dest, google_key)
        source = "Google Maps"
    else:
        print("Fetching route from OSRM (free, OpenStreetMap) ...")
        coords, distance, duration = get_route_osrm(origin, dest)
        source = "OSRM/OpenStreetMap"

    print(f"  Route: {distance/1000:.0f} km, ~{duration/3600:.1f} h driving time")

    # Sample points along the route + projected arrival times
    cum = cumulative_distances(coords)
    total = cum[-1]
    samples = sample_points(coords, cum, total, args.samples)
    points = []
    for lat, lon, dist in samples:
        # Assume constant average speed over the whole trip
        fraction = dist / total if total > 0 else 0.0
        arrival = depart + timedelta(seconds=duration * fraction)
        points.append((lat, lon, dist, arrival))

    # Fetch weather (single batched request)
    days_ahead = (depart - datetime.now()).days
    if days_ahead > 16:
        print(f"WARNING: departure is {days_ahead} days ahead - Open-Meteo only "
              "forecasts ~16 days. Weather for far-out points may show 'keine Daten'.")
    print(f"Fetching weather for {len(points)} points from Open-Meteo ...")
    rows = fetch_weather(points, depart)

    # Build report
    html = build_html(coords, rows, origin[2], dest[2], depart, source)
    with open(args.output, "w", encoding="utf-8") as f:
        f.write(html)
    print(f"\nDone! Report written to: {os.path.abspath(args.output)}")


if __name__ == "__main__":
    main()