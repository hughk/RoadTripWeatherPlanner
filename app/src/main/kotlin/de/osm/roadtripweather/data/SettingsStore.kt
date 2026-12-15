package de.osm.roadtripweather.data

import android.content.Context
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.LanguageMode
import de.osm.roadtripweather.domain.RoadType
import de.osm.roadtripweather.domain.RoadTypeCodec
import de.osm.roadtripweather.domain.ThemeMode
import java.time.LocalDate
import java.time.LocalTime

/** All settings the app restores on startup; `null` dates mean "default to now". */
data class PersistedSettings(
  val languageMode: LanguageMode = LanguageMode.SYSTEM,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val distanceUnitMode: DistanceUnitMode = DistanceUnitMode.SYSTEM,
  val roadTypes: List<RoadType> = RoadType.defaultProfile(),
  val originInput: String = "",
  val destinationInput: String = "",
  val departureDate: LocalDate? = null,
  val departureTime: LocalTime? = null,
  val sampleCount: Int = 12,
  val useGoogleRouting: Boolean = false,
  val googleApiKey: String = "",
)

/**
 * Persists app settings and trip inputs in a private SharedPreferences file so
 * everything survives an app restart. Values are written with `apply()` (async)
 * immediately when the user changes them.
 */
class SettingsStore(context: Context) {

  private val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

  fun load(): PersistedSettings = PersistedSettings(
    languageMode = loadEnum<LanguageMode>(KEY_LANGUAGE) ?: LanguageMode.SYSTEM,
    themeMode = loadEnum<ThemeMode>(KEY_THEME) ?: ThemeMode.SYSTEM,
    distanceUnitMode = loadEnum<DistanceUnitMode>(KEY_DISTANCE_UNIT) ?: DistanceUnitMode.SYSTEM,
    roadTypes = prefs.getString(KEY_ROAD_TYPES, null)
      ?.let { RoadTypeCodec.decode(it) }
      ?: RoadType.defaultProfile(),
    originInput = prefs.getString(KEY_ORIGIN, "").orEmpty(),
    destinationInput = prefs.getString(KEY_DESTINATION, "").orEmpty(),
    departureDate = prefs.getLong(KEY_DEPARTURE_EPOCH_DAY, Long.MIN_VALUE)
      .takeIf { it != Long.MIN_VALUE }
      ?.let(LocalDate::ofEpochDay),
    departureTime = prefs.getInt(KEY_DEPARTURE_SECOND_OF_DAY, Int.MIN_VALUE)
      .takeIf { it != Int.MIN_VALUE }
      ?.let { LocalTime.ofSecondOfDay(it.toLong()) },
    sampleCount = prefs.getInt(KEY_SAMPLE_COUNT, 12).coerceIn(5, 40),
    useGoogleRouting = prefs.getBoolean(KEY_USE_GOOGLE, false),
    googleApiKey = prefs.getString(KEY_GOOGLE_API_KEY, "").orEmpty(),
  )

  fun saveLanguageMode(mode: LanguageMode) = edit { it.putString(KEY_LANGUAGE, mode.name) }

  fun saveThemeMode(mode: ThemeMode) = edit { it.putString(KEY_THEME, mode.name) }

  fun saveDistanceUnitMode(mode: DistanceUnitMode) =
    edit { it.putString(KEY_DISTANCE_UNIT, mode.name) }

  fun saveRoadTypes(roadTypes: List<RoadType>) =
    edit { it.putString(KEY_ROAD_TYPES, RoadTypeCodec.encode(roadTypes)) }

  fun saveTripInputs(
    originInput: String,
    destinationInput: String,
    departureDate: LocalDate?,
    departureTime: LocalTime?,
  ) = edit {
    it.putString(KEY_ORIGIN, originInput)
    it.putString(KEY_DESTINATION, destinationInput)
    if (departureDate != null && departureTime != null) {
      it.putLong(KEY_DEPARTURE_EPOCH_DAY, departureDate.toEpochDay())
      it.putInt(KEY_DEPARTURE_SECOND_OF_DAY, departureTime.toSecondOfDay())
    }
  }

  fun saveRoutingSettings(sampleCount: Int, useGoogleRouting: Boolean, googleApiKey: String) = edit {
    it.putInt(KEY_SAMPLE_COUNT, sampleCount.coerceIn(5, 40))
    it.putBoolean(KEY_USE_GOOGLE, useGoogleRouting)
    it.putString(KEY_GOOGLE_API_KEY, googleApiKey)
  }

  private inline fun edit(transform: (android.content.SharedPreferences.Editor) -> Unit) {
    val editor = prefs.edit()
    transform(editor)
    editor.apply()
  }

  private inline fun <reified T : Enum<T>> loadEnum(key: String): T? =
    prefs.getString(key, null)?.let { raw ->
      runCatching { enumValueOf<T>(raw) }.getOrNull()
    }

  private companion object {
    const val FILE_NAME = "app_settings"
    const val KEY_LANGUAGE = "language_mode"
    const val KEY_THEME = "theme_mode"
    const val KEY_DISTANCE_UNIT = "distance_unit_mode"
    const val KEY_ROAD_TYPES = "road_types_json"
    const val KEY_ORIGIN = "origin_input"
    const val KEY_DESTINATION = "destination_input"
    const val KEY_DEPARTURE_EPOCH_DAY = "departure_epoch_day"
    const val KEY_DEPARTURE_SECOND_OF_DAY = "departure_second_of_day"
    const val KEY_SAMPLE_COUNT = "sample_count"
    const val KEY_USE_GOOGLE = "use_google_routing"
    const val KEY_GOOGLE_API_KEY = "google_api_key"
  }
}
