package de.osm.roadtripweather.domain

/**
 * WMO weather code descriptions (German & English) and exact severity rules from the Python prototype.
 */
object WeatherClassifier {

  const val MISSING_DATA_LABEL_DE = "keine Daten"
  const val MISSING_DATA_LABEL_EN = "no data"
  const val UNKNOWN_CODE_LABEL_DE = "Unbekannt"
  const val UNKNOWN_CODE_LABEL_EN = "Unknown"

  private val LIGHT_PRECIP_CAUTION_CODES = setOf(51, 61)
  private val CAUTION_CODES = setOf(45, 48) + LIGHT_PRECIP_CAUTION_CODES

  private val WMO_DESCRIPTIONS_DE: Map<Int, String> = mapOf(
    0 to "Klar/Sonnig",
    1 to "Überwiegend klar",
    2 to "Teilweise bewölkt",
    3 to "Bedeckt",
    45 to "Nebel",
    48 to "Reifnebel",
    51 to "Leichter Nieselregen",
    53 to "Nieselregen",
    55 to "Starker Nieselregen",
    56 to "Eisregen",
    57 to "Starker Eisregen",
    61 to "Leichter Regen",
    63 to "Regen",
    65 to "Starker Regen",
    66 to "Eisregen",
    67 to "Starker Eisregen",
    71 to "Leichter Schneefall",
    73 to "Schneefall",
    75 to "Starker Schneefall",
    77 to "Schneekorner",
    80 to "Regenschauer",
    81 to "Regenschauer stark",
    82 to "Heftige Regenschauer",
    85 to "Schneeschauer",
    86 to "Starke Schneeschauer",
    95 to "Gewitter",
    96 to "Gewitter mit Hagel",
    99 to "Starkes Gewitter mit Hagel",
  )

  private val WMO_DESCRIPTIONS_EN: Map<Int, String> = mapOf(
    0 to "Clear/Sunny",
    1 to "Mainly clear",
    2 to "Partly cloudy",
    3 to "Overcast",
    45 to "Fog",
    48 to "Depositing rime fog",
    51 to "Light drizzle",
    53 to "Moderate drizzle",
    55 to "Dense drizzle",
    56 to "Light freezing drizzle",
    57 to "Dense freezing drizzle",
    61 to "Slight rain",
    63 to "Moderate rain",
    65 to "Heavy rain",
    66 to "Light freezing rain",
    67 to "Heavy freezing rain",
    71 to "Slight snowfall",
    73 to "Moderate snowfall",
    75 to "Heavy snowfall",
    77 to "Snow grains",
    80 to "Rain showers",
    81 to "Moderate rain showers",
    82 to "Violent rain showers",
    85 to "Slight snow showers",
    86 to "Heavy snow showers",
    95 to "Thunderstorm",
    96 to "Thunderstorm with hail",
    99 to "Heavy thunderstorm with hail",
  )

  fun missingDataLabel(language: AppLanguage = AppLanguage.DE): String = when (language) {
    AppLanguage.DE -> MISSING_DATA_LABEL_DE
    AppLanguage.EN -> MISSING_DATA_LABEL_EN
  }

  /**
   * Maps a nullable WMO weather_code to its localized label (`DE` by default for prototype parity, or `EN`).
   * `null` -> "keine Daten" / "no data"; unmapped integer -> "Unbekannt" / "Unknown".
   */
  fun describeWmoCode(
    weatherCode: Int?,
    language: AppLanguage = AppLanguage.DE,
  ): String {
    if (weatherCode == null) return missingDataLabel(language)
    return when (language) {
      AppLanguage.DE -> WMO_DESCRIPTIONS_DE[weatherCode] ?: UNKNOWN_CODE_LABEL_DE
      AppLanguage.EN -> WMO_DESCRIPTIONS_EN[weatherCode] ?: UNKNOWN_CODE_LABEL_EN
    }
  }

  /**
   * Driving-weather severity logic:
   * - Bad (red): Moderate/heavy/freezing rain or drizzle, snow, thunderstorms
   *   (WMO weather_code in 51..99 excluding light non-freezing 51/61) OR precipitation > 0.5 mm
   * - Caution (yellow): Fog/rime fog (45, 48), light non-freezing rain/drizzle (51, 61), OR wind > 30 km/h
   * - Good (green): Clear/cloudy (0, 1, 2, 3) with negligible precipitation (<= 0.5 mm) and wind <= 30 km/h
   */
  fun evaluateSeverity(
    weatherCode: Int?,
    precipitationMm: Double?,
    windSpeedKmh: Double?,
  ): Severity {
    val isBadCode = weatherCode != null &&
      weatherCode in 51..99 &&
      weatherCode !in LIGHT_PRECIP_CAUTION_CODES
    val isHeavyPrecip = precipitationMm != null && precipitationMm > 0.5
    if (isBadCode || isHeavyPrecip) {
      return Severity.BAD
    }

    val isCautionCode = weatherCode != null && weatherCode in CAUTION_CODES
    val isStrongWind = windSpeedKmh != null && windSpeedKmh > 30.0
    if (isCautionCode || isStrongWind) {
      return Severity.CAUTION
    }

    return Severity.GOOD
  }
}
