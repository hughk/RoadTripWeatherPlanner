package de.osm.roadtripweather.ui

import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.DistanceUnit
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object FormattingUtils {

  private fun popupArrivalFormatter(lang: AppLanguage): DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy HH:mm", lang.locale)

  private fun tableArrivalFormatter(lang: AppLanguage): DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, dd.MM.yyyy HH:mm", lang.locale)

  private fun dateOnlyFormatter(lang: AppLanguage): DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, dd.MM.yyyy", lang.locale)

  private val TIME_ONLY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.US)

  /** Formats projected arrival time for marker popup: `weekday, dd.mm.yyyy HH:mm`. */
  fun formatPopupArrival(time: ZonedDateTime, lang: AppLanguage = AppLanguage.DE): String =
    time.withZoneSameInstant(ZoneId.systemDefault()).format(popupArrivalFormatter(lang))

  /** Formats projected arrival time for timeline table (compact HH:mm). */
  fun formatTableArrival(time: ZonedDateTime, lang: AppLanguage = AppLanguage.DE): String =
    time.withZoneSameInstant(ZoneId.systemDefault()).format(TIME_ONLY_FORMATTER)

  fun formatDate(date: LocalDate, lang: AppLanguage = AppLanguage.DE): String =
    date.format(dateOnlyFormatter(lang))

  fun formatTime(time: LocalTime): String =
    time.format(TIME_ONLY_FORMATTER)

  private const val KM_TO_MILES = 0.621371192

  fun convertKmToUnit(km: Double, unit: DistanceUnit): Double = when (unit) {
    DistanceUnit.KM -> km
    DistanceUnit.MILES -> km * KM_TO_MILES
  }

  fun formatKm(
    km: Double,
    lang: AppLanguage = AppLanguage.DE,
    unit: DistanceUnit = DistanceUnit.KM,
  ): String {
    val value = convertKmToUnit(km, unit)
    val suffix = if (unit == DistanceUnit.MILES) "mi" else "km"
    return String.format(lang.locale, "%.1f %s", value, suffix)
  }

  fun formatPopupRouteKm(
    km: Double,
    lang: AppLanguage = AppLanguage.DE,
    unit: DistanceUnit = DistanceUnit.KM,
  ): String {
    val value = convertKmToUnit(km, unit)
    return when (unit) {
      DistanceUnit.KM -> when (lang) {
        AppLanguage.DE -> String.format(Locale.GERMAN, "km %.1f der Strecke", value)
        AppLanguage.EN -> String.format(Locale.US, "km %.1f of route", value)
      }
      DistanceUnit.MILES -> when (lang) {
        AppLanguage.DE -> String.format(Locale.GERMAN, "Meile %.1f der Strecke", value)
        AppLanguage.EN -> String.format(Locale.US, "mi %.1f of route", value)
      }
    }
  }

  fun formatTemperature(tempC: Double?, lang: AppLanguage = AppLanguage.DE): String =
    if (tempC == null) "–" else String.format(lang.locale, "%.1f °C", tempC)

  fun formatWind(windKmh: Double?, lang: AppLanguage = AppLanguage.DE): String =
    if (windKmh == null) "–" else String.format(lang.locale, "%.1f km/h", windKmh)

  fun formatPrecipitation(precipMm: Double?, lang: AppLanguage = AppLanguage.DE): String =
    if (precipMm == null) "–" else String.format(lang.locale, "%.1f mm", precipMm)

  fun formatDuration(seconds: Double, lang: AppLanguage = AppLanguage.DE): String {
    val totalMinutes = (seconds / 60.0).roundToInt().coerceAtLeast(0)
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return when (lang) {
      AppLanguage.DE -> if (hours > 0) "$hours Std. $mins Min." else "$mins Min."
      AppLanguage.EN -> if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
    }
  }
}
