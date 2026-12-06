package de.osm.roadtripweather.domain

import java.util.Locale

/** Supported app languages (defaults to device language: German if `de`, otherwise English). */
enum class AppLanguage(
  val code: String,
  val locale: Locale,
  val toggleLabel: String,
) {
  DE(code = "de", locale = Locale.GERMAN, toggleLabel = "DE"),
  EN(code = "en", locale = Locale.ENGLISH, toggleLabel = "EN");

  companion object {
    fun fromSystemDefault(): AppLanguage {
      val sysLang = Locale.getDefault().language.lowercase(Locale.ROOT)
      return if (sysLang == "de") DE else EN
    }
  }
}

/** Centralized bilingual UI strings (`DE` and `EN`). */
data class AppStrings(
  val appTitle: String,
  val appSubtitle: String,
  val errorTitle: String,
  val close: String,
  val sectionRoute: String,
  val swapButton: String,
  val originLabel: String,
  val originPlaceholder: String,
  val destinationLabel: String,
  val destinationPlaceholder: String,
  val quickSelectLabel: String,
  val sectionDeparture: String,
  val nowButton: String,
  val dateButtonPrefix: String,
  val timeButtonPrefix: String,
  val timeSuffix: String,
  val forecastHorizonHint: String,
  val sectionSamplingAndRouting: String,
  val sampleCountLabel: String,
  val googleRoutingTitle: String,
  val googleRoutingSubtitle: String,
  val googleApiKeyLabel: String,
  val showKey: String,
  val hideKey: String,
  val googleKeyLocalHint: String,
  val calculateButton: String,
  val calculatingFallback: String,
  val dataSourcesFooter: String,
  val confirm: String,
  val cancel: String,
  val pickDepartureTimeTitle: String,
  val backToInput: String,
  val approxPrefix: String,
  val wholeRouteButton: String,
  val colArrival: String,
  val colDistance: String,
  val colCoordinates: String,
  val colCondition: String,
  val colTemp: String,
  val colWind: String,
  val colPrecip: String,
  val popupWeatherPrefix: String,
  val popupTempPrefix: String,
  val popupWindPrefix: String,
  val popupPrecipPrefix: String,
  val emptyLocationsError: String,
  val missingGoogleKeyError: String,
  val unexpectedErrorPrefix: String,
  val checkInternetFallback: String,
) {
  fun outOfRangeBanner(outOfRangeCount: Int, totalStops: Int, missingLabel: String): String =
    when (this) {
      DE -> "Warnung: $outOfRangeCount von $totalStops Routenpunkten liegen außerhalb des 16-Tage-Vorhersagehorizonts von Open-Meteo und zeigen „$missingLabel“."
      else -> "Warning: $outOfRangeCount of $totalStops route points are beyond Open-Meteo's 16-day forecast horizon and show \"$missingLabel\"."
    }

  fun markerRoleLabel(index: Int, totalStops: Int, originName: String, destName: String): String =
    when {
      index == 0 -> if (this === DE) "Start ($originName)" else "Start ($originName)"
      index == totalStops - 1 -> if (this === DE) "Ziel ($destName)" else "End ($destName)"
      else -> if (this === DE) "Punkt ${index + 1} von $totalStops" else "Point ${index + 1} of $totalStops"
    }

  companion object {
    fun forLanguage(language: AppLanguage): AppStrings = when (language) {
      AppLanguage.DE -> DE
      AppLanguage.EN -> EN
    }

    val DE = AppStrings(
      appTitle = "Road Trip Wetterplaner",
      appSubtitle = "Wettervorhersage entlang deiner Route in Deutschland (OSM)",
      errorTitle = "Hinweis / Fehler",
      close = "Schließen",
      sectionRoute = "1. Strecke festlegen",
      swapButton = "⇅ Tauschen",
      originLabel = "Startort oder Koordinaten",
      originPlaceholder = "z. B. Berlin oder 52.52,13.405",
      destinationLabel = "Zielort oder Koordinaten",
      destinationPlaceholder = "z. B. München oder 48.137,11.576",
      quickSelectLabel = "Schnellauswahl:",
      sectionDeparture = "2. Abfahrtszeit (Europe/Berlin)",
      nowButton = "Jetzt",
      dateButtonPrefix = "Datum: ",
      timeButtonPrefix = "Uhrzeit: ",
      timeSuffix = " Uhr",
      forecastHorizonHint = "Open-Meteo liefert stündliche Vorhersagen bis ca. 16 Tage im Voraus.",
      sectionSamplingAndRouting = "3. Messpunkte & Routing-Dienst",
      sampleCountLabel = "Anzahl der Messpunkte entlang der Route:",
      googleRoutingTitle = "Google Maps Directions verwenden",
      googleRoutingSubtitle = "Standard ist OSRM (kostenlos, ohne API-Key)",
      googleApiKeyLabel = "Google Maps Directions API-Key",
      showKey = "Anzeigen",
      hideKey = "Verbergen",
      googleKeyLocalHint = "Der Schlüssel bleibt lokal auf dem Gerät und wird nur für die Google Directions Anfrage genutzt.",
      calculateButton = "Route & Wetter berechnen",
      calculatingFallback = "Berechne…",
      dataSourcesFooter = "Version v.001 • Datenquellen: Geocoding via Nominatim (OSM) & Open-Meteo • Routing via OSRM • Wetter via Open-Meteo • Kartenkacheln © OpenStreetMap-Mitwirkende",
      confirm = "Übernehmen",
      cancel = "Abbrechen",
      pickDepartureTimeTitle = "Abfahrtsuhrzeit wählen",
      backToInput = "← Eingabe",
      approxPrefix = "ca.",
      wholeRouteButton = "Ganze Route",
      colArrival = "Ankunft",
      colDistance = "Strecke",
      colCoordinates = "Koordinaten",
      colCondition = "Wetterlage",
      colTemp = "Temp.",
      colWind = "Wind",
      colPrecip = "Niederschl.",
      popupWeatherPrefix = "Wetter",
      popupTempPrefix = "Temp",
      popupWindPrefix = "Wind",
      popupPrecipPrefix = "Niederschlag",
      emptyLocationsError = "Bitte sowohl Startort als auch Zielort eingeben.",
      missingGoogleKeyError = "Für Google Maps Routing wird ein eigener API-Schlüssel benötigt.",
      unexpectedErrorPrefix = "Unerwarteter Fehler",
      checkInternetFallback = "Bitte Internetverbindung prüfen.",
    )

    val EN = AppStrings(
      appTitle = "Road Trip Weather Planner",
      appSubtitle = "Projected hourly weather along your drive in Germany (OSM)",
      errorTitle = "Notice / Error",
      close = "Dismiss",
      sectionRoute = "1. Route Locations",
      swapButton = "⇅ Swap",
      originLabel = "Origin city or coordinates",
      originPlaceholder = "e.g. Berlin or 52.52,13.405",
      destinationLabel = "Destination city or coordinates",
      destinationPlaceholder = "e.g. Munich or 48.137,11.576",
      quickSelectLabel = "Quick presets:",
      sectionDeparture = "2. Departure Time (Europe/Berlin)",
      nowButton = "Now",
      dateButtonPrefix = "Date: ",
      timeButtonPrefix = "Time: ",
      timeSuffix = "",
      forecastHorizonHint = "Open-Meteo provides hourly forecasts up to ~16 days ahead.",
      sectionSamplingAndRouting = "3. Route Samples & Routing Engine",
      sampleCountLabel = "Sampled checkpoints along route:",
      googleRoutingTitle = "Use Google Maps Directions",
      googleRoutingSubtitle = "Default is OSRM (free, no API key required)",
      googleApiKeyLabel = "Google Maps Directions API Key",
      showKey = "Show",
      hideKey = "Hide",
      googleKeyLocalHint = "Your key stays on-device and is only sent to the Google Directions endpoint.",
      calculateButton = "Plan Route & Weather",
      calculatingFallback = "Calculating…",
      dataSourcesFooter = "Version v.001 • Data sources: Geocoding via Nominatim (OSM) & Open-Meteo • Routing via OSRM • Weather via Open-Meteo • Map tiles © OpenStreetMap contributors",
      confirm = "Apply",
      cancel = "Cancel",
      pickDepartureTimeTitle = "Select Departure Time",
      backToInput = "← Edit",
      approxPrefix = "est.",
      wholeRouteButton = "Fit Route",
      colArrival = "Arrival",
      colDistance = "Dist.",
      colCoordinates = "Coordinates",
      colCondition = "Condition",
      colTemp = "Temp.",
      colWind = "Wind",
      colPrecip = "Precip.",
      popupWeatherPrefix = "Weather",
      popupTempPrefix = "Temp",
      popupWindPrefix = "Wind",
      popupPrecipPrefix = "Precipitation",
      emptyLocationsError = "Please enter both an origin and a destination.",
      missingGoogleKeyError = "A Google Maps API key is required when Google routing is enabled.",
      unexpectedErrorPrefix = "Unexpected error",
      checkInternetFallback = "Please check your internet connection.",
    )
  }
}
