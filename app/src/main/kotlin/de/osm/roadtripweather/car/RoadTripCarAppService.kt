package de.osm.roadtripweather.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import de.osm.roadtripweather.data.DeviceLocationProvider
import de.osm.roadtripweather.data.RoadTripPlannerRepository
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.RoutingMode
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.TripWeatherPlan
import de.osm.roadtripweather.ui.FormattingUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime

data class CarPresetRoute(
  val title: String,
  val subtitle: String,
  val origin: String?,
  val destination: String,
)

private val CAR_PRESETS = listOf(
  CarPresetRoute(
    title = "Current Location → München",
    subtitle = "Start from vehicle / phone GPS",
    origin = null,
    destination = "Marienplatz 1, 80331 München",
  ),
  CarPresetRoute(
    title = "Paris → Amsterdam",
    subtitle = "France • Belgium • Netherlands (~508 km)",
    origin = "Rue du Champ de Mars 5, Paris",
    destination = "Dam Square, Amsterdam",
  ),
  CarPresetRoute(
    title = "Berlin → Prague",
    subtitle = "Germany • Czechia (~349 km)",
    origin = "Alexanderplatz 1, Berlin",
    destination = "Old Town Square, Prague",
  ),
  CarPresetRoute(
    title = "Munich → Milan",
    subtitle = "Alps • Brenner Pass (~496 km)",
    origin = "Marienplatz 1, 80331 München",
    destination = "Piazza del Duomo, Milano",
  ),
  CarPresetRoute(
    title = "London → Edinburgh",
    subtitle = "United Kingdom (~648 km)",
    origin = "Trafalgar Square, London",
    destination = "Princes Street, Edinburgh",
  ),
)

class RoadTripCarAppService : CarAppService() {
  override fun createHostValidator(): HostValidator {
    return if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
      HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    } else {
      HostValidator.Builder(applicationContext).build()
    }
  }

  override fun onCreateSession(): Session = RoadTripCarSession()
}

class RoadTripCarSession : Session() {
  override fun onCreateScreen(intent: Intent): Screen {
    return CarHomeScreen(carContext)
  }
}

class CarHomeScreen(carContext: CarContext) : Screen(carContext) {

  private val repository = RoadTripPlannerRepository.sharedInstance
  private var planObserverJob: Job? = null
  private var isLoading = false
  private var errorMessage: String? = null

  init {
    lifecycle.addObserver(
      object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
          planObserverJob?.cancel()
          planObserverJob = lifecycleScope.launch {
            CarTripStateHolder.currentPlan.collectLatest {
              invalidate()
            }
          }
        }

        override fun onStop(owner: LifecycleOwner) {
          planObserverJob?.cancel()
          planObserverJob = null
        }
      },
    )
  }

  override fun onGetTemplate(): Template {
    val plan = CarTripStateHolder.currentPlan.value
    val language = CarTripStateHolder.language.value
    val unit = CarTripStateHolder.distanceUnit.value
    val strings = AppStrings.forLanguage(language)

    if (isLoading) {
      return ListTemplate.Builder()
        .setHeader(
          Header.Builder()
            .setTitle(strings.appTitle)
            .setStartHeaderAction(Action.APP_ICON)
            .build(),
        )
        .setLoading(true)
        .build()
    }

    if (plan == null) {
      val listBuilder = ItemList.Builder()
      val currentError = errorMessage
      if (currentError != null) {
        listBuilder.addItem(
          Row.Builder()
            .setTitle(strings.errorTitle)
            .addText(currentError)
            .build(),
        )
      }
      CAR_PRESETS.forEach { preset ->
        listBuilder.addItem(
          Row.Builder()
            .setTitle(preset.title)
            .addText(preset.subtitle)
            .setBrowsable(true)
            .setOnClickListener { loadPresetRoute(preset, language) }
            .build(),
        )
      }
      return ListTemplate.Builder()
        .setHeader(
          Header.Builder()
            .setTitle(strings.appTitle)
            .setStartHeaderAction(Action.APP_ICON)
            .build(),
        )
        .setSingleList(listBuilder.build())
        .build()
    }

    val good = plan.stops.count { it.weather.severity == Severity.GOOD }
    val caution = plan.stops.count { it.weather.severity == Severity.CAUTION }
    val bad = plan.stops.count { it.weather.severity == Severity.BAD }
    val dist = FormattingUtils.formatKm(plan.route.totalDistanceKm, language, unit)
    val dur = FormattingUtils.formatDuration(plan.route.totalDurationSeconds, language)

    val listBuilder = ItemList.Builder()
    listBuilder.addItem(
      Row.Builder()
        .setTitle("${plan.origin.displayName} → ${plan.destination.displayName}")
        .addText(
          "$dist • $dur • ${Severity.GOOD.label(language)} ($good) • " +
            "${Severity.CAUTION.label(language)} ($caution) • ${Severity.BAD.label(language)} ($bad)",
        )
        .build(),
    )

    val maxListItems = runCatching {
      carContext.getCarService(ConstraintManager::class.java)
        .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
    }.getOrDefault(6).coerceAtLeast(2)
    val maxStopRows = (maxListItems - 1).coerceIn(1, 15)

    plan.stops.take(maxStopRows).forEach { stop ->
      val idx = stop.point.index
      val arr = FormattingUtils.formatTableArrival(stop.point.arrivalTime, language)
      val stopDist = FormattingUtils.formatKm(stop.point.distanceKm, language, unit)
      val temp = FormattingUtils.formatTemperature(stop.weather.temperatureC, language)
      val wind = FormattingUtils.formatWind(stop.weather.windSpeedKmh, language)
      val cond = stop.weather.localizedCondition(language)

      listBuilder.addItem(
        Row.Builder()
          .setTitle("#${idx + 1} • ${stop.localizedPlaceName(language)}")
          .addText("$arr • $stopDist")
          .addText("${stop.weather.severity.label(language)}: $cond ($temp, $wind)")
          .setImage(buildSeverityCarIcon(stop.weather.severity, idx + 1), Row.IMAGE_TYPE_ICON)
          .setBrowsable(true)
          .setOnClickListener {
            screenManager.push(CarStopDetailScreen(carContext, plan, idx))
          }
          .build(),
      )
    }

    val routesAction = Action.Builder()
      .setTitle(if (language == AppLanguage.DE) "Routen" else "Routes")
      .setOnClickListener {
        screenManager.push(
          CarRoutesScreen(carContext) { preset ->
            loadPresetRoute(preset, language)
          },
        )
      }
      .build()

    val refreshAction = Action.Builder()
      .setTitle(if (language == AppLanguage.DE) "Aktual." else "Refresh")
      .setOnClickListener {
        refreshCurrentPlan(plan, language)
      }
      .build()

    return ListTemplate.Builder()
      .setHeader(
        Header.Builder()
          .setTitle(strings.appTitle)
          .setStartHeaderAction(Action.APP_ICON)
          .addEndHeaderAction(routesAction)
          .addEndHeaderAction(refreshAction)
          .build(),
      )
      .setSingleList(listBuilder.build())
      .build()
  }

  private fun loadPresetRoute(preset: CarPresetRoute, language: AppLanguage) {
    isLoading = true
    errorMessage = null
    invalidate()
    lifecycleScope.launch {
      runCatching {
        val preOrigin = if (preset.origin == null) {
          val loc = DeviceLocationProvider.getCurrentLatLon(carContext)
            ?: error("Location unavailable. Pick a preset city or plan on phone.")
          repository.reverseGeocodeCurrentLocation(loc, language)
        } else {
          null
        }
        val originLabel = preset.origin ?: preOrigin?.displayName
          ?: error("Origin location unavailable.")
        repository.buildTripWeatherPlan(
          originInput = originLabel,
          destinationInput = preset.destination,
          preResolvedOrigin = preOrigin,
          departureTime = ZonedDateTime.now(ZoneId.systemDefault()),
          sampleCount = 10,
          routingMode = RoutingMode.OSRM,
          language = language,
        )
      }.onSuccess { result ->
        CarTripStateHolder.updatePlan(result)
      }.onFailure { err ->
        errorMessage = err.message ?: "Unable to calculate route"
      }
      isLoading = false
      invalidate()
    }
  }

  private fun refreshCurrentPlan(plan: TripWeatherPlan, language: AppLanguage) {
    isLoading = true
    errorMessage = null
    invalidate()
    lifecycleScope.launch {
      runCatching {
        repository.buildTripWeatherPlan(
          originInput = plan.origin.query,
          destinationInput = plan.destination.query,
          preResolvedOrigin = plan.origin,
          preResolvedDestination = plan.destination,
          departureTime = ZonedDateTime.now(ZoneId.systemDefault()),
          sampleCount = plan.stops.size.coerceIn(5, 15),
          routingMode = RoutingMode.OSRM,
          language = language,
        )
      }.onSuccess { result ->
        CarTripStateHolder.updatePlan(result)
      }.onFailure { err ->
        errorMessage = err.message ?: "Refresh failed"
      }
      isLoading = false
      invalidate()
    }
  }
}

class CarRoutesScreen(
  carContext: CarContext,
  private val onSelectPreset: (CarPresetRoute) -> Unit,
) : Screen(carContext) {
  override fun onGetTemplate(): Template {
    val language = CarTripStateHolder.language.value
    val listBuilder = ItemList.Builder()
    CAR_PRESETS.forEach { preset ->
      listBuilder.addItem(
        Row.Builder()
          .setTitle(preset.title)
          .addText(preset.subtitle)
          .setOnClickListener {
            screenManager.pop()
            onSelectPreset(preset)
          }
          .build(),
      )
    }
    return ListTemplate.Builder()
      .setHeader(
        Header.Builder()
          .setTitle(if (language == AppLanguage.DE) "Europa-Routen" else "European Routes")
          .setStartHeaderAction(Action.BACK)
          .build(),
      )
      .setSingleList(listBuilder.build())
      .build()
  }
}

class CarStopDetailScreen(
  carContext: CarContext,
  private val plan: TripWeatherPlan,
  private val stopIndex: Int,
) : Screen(carContext) {

  override fun onGetTemplate(): Template {
    val language = CarTripStateHolder.language.value
    val unit = CarTripStateHolder.distanceUnit.value
    val strings = AppStrings.forLanguage(language)
    val stop = plan.stops[stopIndex.coerceIn(0, plan.stops.lastIndex)]
    val total = plan.stops.size
    val idx = stop.point.index

    val arr = FormattingUtils.formatPopupArrival(stop.point.arrivalTime, language)
    val dist = FormattingUtils.formatPopupRouteKm(stop.point.distanceKm, language, unit)
    val temp = FormattingUtils.formatTemperature(stop.weather.temperatureC, language)
    val wind = FormattingUtils.formatWind(stop.weather.windSpeedKmh, language)
    val precip = FormattingUtils.formatPrecipitation(stop.weather.precipitationMm, language)

    val paneBuilder = Pane.Builder()
      .setImage(buildSeverityCarIcon(stop.weather.severity, idx + 1))
      .addRow(
        Row.Builder()
          .setTitle("${stop.weather.severity.label(language)} — ${stop.weather.localizedCondition(language)}")
          .addText("$arr • $dist")
          .build(),
      )
      .addRow(
        Row.Builder()
          .setTitle("${strings.popupTempPrefix}: $temp • ${strings.popupWindPrefix}: $wind")
          .addText("${strings.popupPrecipPrefix}: $precip")
          .build(),
      )

    if (idx > 0) {
      paneBuilder.addAction(
        Action.Builder()
          .setTitle(if (language == AppLanguage.DE) "◀ Zurück" else "◀ Prev")
          .setOnClickListener {
            screenManager.pop()
            screenManager.push(CarStopDetailScreen(carContext, plan, idx - 1))
          }
          .build(),
      )
    }

    if (idx < total - 1) {
      paneBuilder.addAction(
        Action.Builder()
          .setTitle(if (language == AppLanguage.DE) "Weiter ▶" else "Next ▶")
          .setOnClickListener {
            screenManager.pop()
            screenManager.push(CarStopDetailScreen(carContext, plan, idx + 1))
          }
          .build(),
      )
    }

    val navAction = Action.Builder()
      .setTitle(if (language == AppLanguage.DE) "Navigation" else "Navigate")
      .setBackgroundColor(CarColor.PRIMARY)
      .setOnClickListener {
        val loc = stop.point.location
        val label = Uri.encode(stop.localizedPlaceName(language))
        val navIntent = Intent(
          CarContext.ACTION_NAVIGATE,
          Uri.parse("geo:${loc.lat},${loc.lon}?q=${loc.lat},${loc.lon}($label)"),
        )
        runCatching { carContext.startCarApp(navIntent) }
      }
      .build()

    return PaneTemplate.Builder(paneBuilder.build())
      .setHeader(
        Header.Builder()
          .setTitle(strings.markerRoleLabel(idx, total, stop.localizedPlaceName(language)))
          .setStartHeaderAction(Action.BACK)
          .addEndHeaderAction(navAction)
          .build(),
      )
      .build()
  }
}

private fun buildSeverityCarIcon(severity: Severity, number: Int): CarIcon {
  val size = 96
  val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bmp)
  val cx = size / 2f
  val cy = size / 2f
  val radius = size / 2f - 6f

  val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    style = Paint.Style.FILL
  }
  canvas.drawCircle(cx, cy, radius, borderPaint)

  val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = severity.colorArgb
    style = Paint.Style.FILL
  }
  canvas.drawCircle(cx, cy, radius - 6f, fillPaint)

  val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = if (severity == Severity.CAUTION) Color.parseColor("#1B1B1B") else Color.WHITE
    textSize = if (number >= 10) 34f else 40f
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    textAlign = Paint.Align.CENTER
  }
  val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
  canvas.drawText(number.toString(), cx, textY, textPaint)

  return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
}
