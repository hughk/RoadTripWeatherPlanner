package de.osm.roadtripweather.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.TripWeatherPlan
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.infowindow.InfoWindow

/**
 * Hue-preserving luminance-inverting color filter for OpenStreetMap Mapnik tiles in Dark Mode:
 * turns bright backgrounds into sleek dark slate while keeping water dark blue, parks dark green,
 * and highways warm amber.
 */
private val DARK_OSM_TILE_FILTER = ColorMatrixColorFilter(
  ColorMatrix(
    floatArrayOf(
       0.3311f, -1.0728f, -0.1083f, 0f, 242f,
      -0.3189f, -0.4228f, -0.1083f, 0f, 242f,
      -0.3189f, -1.0728f,  0.5417f, 0f, 242f,
       0.0000f,  0.0000f,  0.0000f, 1f,   0f,
    )
  )
)

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OsmRouteMapView(
  plan: TripWeatherPlan,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  selectedStopIndex: Int?,
  recenterTrigger: Int,
  onSelectStop: (Int?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  var mapViewRef by remember { mutableStateOf<MapView?>(null) }
  var markersRef by remember { mutableStateOf<List<Marker>>(emptyList()) }
  var lastRenderedPlan by remember { mutableStateOf<TripWeatherPlan?>(null) }
  var lastRenderedLang by remember { mutableStateOf<AppLanguage?>(null) }
  var lastRenderedUnit by remember { mutableStateOf<DistanceUnit?>(null) }
  var lastRenderedDark by remember { mutableStateOf<Boolean?>(null) }
  var lastHandledRecenter by remember { mutableIntStateOf(0) }

  DisposableEffect(lifecycleOwner, mapViewRef) {
    val map = mapViewRef
    if (map != null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
      map.onResume()
    }
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> map?.onResume()
        Lifecycle.Event.ON_PAUSE -> map?.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  LaunchedEffect(selectedStopIndex, markersRef, mapViewRef, language, distanceUnit, isDarkTheme) {
    val map = mapViewRef ?: return@LaunchedEffect
    if (selectedStopIndex == null) {
      InfoWindow.closeAllInfoWindowsOn(map)
      map.invalidate()
      return@LaunchedEffect
    }
    val marker = markersRef.getOrNull(selectedStopIndex) ?: return@LaunchedEffect
    InfoWindow.closeAllInfoWindowsOn(map)
    marker.showInfoWindow()
    map.controller.animateTo(marker.position)
    map.invalidate()
  }

  LaunchedEffect(recenterTrigger, mapViewRef, plan) {
    if (recenterTrigger > lastHandledRecenter) {
      lastHandledRecenter = recenterTrigger
      mapViewRef?.let { fitRouteBounds(it, plan) }
    }
  }

  AndroidView(
    modifier = modifier,
    factory = { context ->
      MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        minZoomLevel = 4.0
        maxZoomLevel = 19.0
        isTilesScaledToDpi = true
        setDestroyMode(false)

        setOnTouchListener { v, event ->
          when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_MOVE,
            MotionEvent.ACTION_POINTER_DOWN -> v.parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
          }
          false
        }
        mapViewRef = this
      }
    },
    update = { mapView ->
      val isNewPlan = lastRenderedPlan !== plan
      val isLangSwitch = lastRenderedLang != language
      val isUnitSwitch = lastRenderedUnit != distanceUnit
      val isThemeSwitch = lastRenderedDark != isDarkTheme

      if (isThemeSwitch || isNewPlan) {
        applyMapTileTheme(mapView, isDarkTheme)
      }

      if (isNewPlan || isLangSwitch || isUnitSwitch || isThemeSwitch) {
        lastRenderedPlan = plan
        lastRenderedLang = language
        lastRenderedUnit = distanceUnit
        lastRenderedDark = isDarkTheme

        markersRef = populateMapOverlays(
          mapView = mapView,
          plan = plan,
          language = language,
          distanceUnit = distanceUnit,
          isDarkTheme = isDarkTheme,
          onSelectStop = onSelectStop,
        )
        if (isNewPlan) {
          fitRouteBounds(mapView, plan)
        } else if (selectedStopIndex != null) {
          markersRef.getOrNull(selectedStopIndex)?.showInfoWindow()
        }
      }
    },
    onRelease = { mapView ->
      InfoWindow.closeAllInfoWindowsOn(mapView)
      mapView.onPause()
      mapView.onDetach()
    },
  )
}

private fun applyMapTileTheme(mapView: MapView, isDarkTheme: Boolean) {
  val tilesOverlay = mapView.overlayManager.tilesOverlay
  if (isDarkTheme) {
    tilesOverlay.setColorFilter(DARK_OSM_TILE_FILTER)
    // TilesOverlay's color filter also applies to its loading grid colors, so keep
    // them transparent to let the dark MapView background show through cleanly.
    tilesOverlay.loadingBackgroundColor = Color.TRANSPARENT
    tilesOverlay.loadingLineColor = Color.argb(36, 0, 0, 0)
    mapView.setBackgroundColor(Color.parseColor("#14191E"))
  } else {
    tilesOverlay.setColorFilter(null)
    tilesOverlay.loadingBackgroundColor = Color.parseColor("#E8ECEF")
    tilesOverlay.loadingLineColor = Color.parseColor("#D0D7DE")
    mapView.setBackgroundColor(Color.parseColor("#E8ECEF"))
  }
}

private fun populateMapOverlays(
  mapView: MapView,
  plan: TripWeatherPlan,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  onSelectStop: (Int?) -> Unit,
): List<Marker> {
  val context = mapView.context
  val strings = AppStrings.forLanguage(language)
  InfoWindow.closeAllInfoWindowsOn(mapView)
  mapView.overlays.clear()

  val tapEventsOverlay = MapEventsOverlay(
    object : MapEventsReceiver {
      override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
        InfoWindow.closeAllInfoWindowsOn(mapView)
        onSelectStop(null)
        mapView.invalidate()
        return true
      }

      override fun longPressHelper(p: GeoPoint?): Boolean = false
    }
  )
  mapView.overlays.add(tapEventsOverlay)

  val routeGeoPoints = plan.route.points.map { GeoPoint(it.lat, it.lon) }
  if (routeGeoPoints.size >= 2) {
    val casingColor = if (isDarkTheme) Color.parseColor("#082E66") else Color.parseColor("#0D47A1")
    val mainRouteColor = if (isDarkTheme) Color.parseColor("#4FC3F7") else Color.parseColor("#1E88E5")

    val casingLine = Polyline(mapView).apply {
      setPoints(routeGeoPoints)
      outlinePaint.color = casingColor
      outlinePaint.strokeWidth = dpToPxF(context, 7.5f)
      outlinePaint.strokeCap = Paint.Cap.ROUND
      outlinePaint.strokeJoin = Paint.Join.ROUND
      outlinePaint.isAntiAlias = true
      infoWindow = null
    }
    val mainLine = Polyline(mapView).apply {
      setPoints(routeGeoPoints)
      outlinePaint.color = mainRouteColor
      outlinePaint.strokeWidth = dpToPxF(context, 4.5f)
      outlinePaint.strokeCap = Paint.Cap.ROUND
      outlinePaint.strokeJoin = Paint.Join.ROUND
      outlinePaint.isAntiAlias = true
      infoWindow = null
    }
    mapView.overlays.add(casingLine)
    mapView.overlays.add(mainLine)
  }

  val totalStops = plan.stops.size
  val createdMarkers = plan.stops.map { stop ->
    val idx = stop.point.index
    val placeLabel = stop.localizedPlaceName(language)
    val roleLabel = strings.markerRoleLabel(
      index = idx,
      totalStops = totalStops,
      placeLabel = placeLabel,
    )

    Marker(mapView).apply {
      position = GeoPoint(stop.point.location.lat, stop.point.location.lon)
      setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
      icon = createSeverityMarkerDrawable(
        context = context,
        severity = stop.weather.severity,
        numberLabel = (idx + 1).toString(),
        isEndpoint = idx == 0 || idx == totalStops - 1,
        isDarkTheme = isDarkTheme,
      )
      title = roleLabel
      infoWindow = StopPopupInfoWindow(
        mapView = mapView,
        stop = stop,
        roleLabel = roleLabel,
        language = language,
        distanceUnit = distanceUnit,
        isDarkTheme = isDarkTheme,
      )
      setOnMarkerClickListener { clickedMarker, map ->
        InfoWindow.closeAllInfoWindowsOn(map)
        clickedMarker.showInfoWindow()
        map.controller.animateTo(clickedMarker.position)
        onSelectStop(idx)
        true
      }
    }
  }

  mapView.overlays.addAll(createdMarkers)
  mapView.invalidate()
  return createdMarkers
}

private fun fitRouteBounds(mapView: MapView, plan: TripWeatherPlan) {
  val allPoints = plan.route.points.map { GeoPoint(it.lat, it.lon) }
  if (allPoints.isEmpty()) return

  val bbox = BoundingBox.fromGeoPoints(allPoints)
  val latSpan = bbox.latNorth - bbox.latSouth
  val lonSpan = bbox.lonEast - bbox.lonWest

  if (latSpan < 1e-4 && lonSpan < 1e-4) {
    mapView.controller.setZoom(13.0)
    mapView.controller.setCenter(allPoints.first())
    mapView.invalidate()
    return
  }

  // Always establish a valid center immediately so tiles/overlays are positioned
  // even before the MapView completes its first Compose layout pass.
  mapView.controller.setZoom(6.0)
  mapView.controller.setCenter(bbox.centerWithDateLine)

  val paddingPx = dpToPx(mapView.context, 42f)
  val applyZoom: () -> Unit = {
    runCatching {
      mapView.zoomToBoundingBox(bbox, false, paddingPx)
    }.onFailure {
      mapView.controller.setZoom(6.0)
      mapView.controller.setCenter(bbox.centerWithDateLine)
    }
    mapView.invalidate()
  }

  if (mapView.width > 0 && mapView.height > 0) {
    applyZoom()
  } else {
    mapView.addOnLayoutChangeListener(
      object : View.OnLayoutChangeListener {
        override fun onLayoutChange(
          v: View,
          left: Int,
          top: Int,
          right: Int,
          bottom: Int,
          oldLeft: Int,
          oldTop: Int,
          oldRight: Int,
          oldBottom: Int,
        ) {
          if (v.width > 0 && v.height > 0) {
            v.removeOnLayoutChangeListener(this)
            v.post { applyZoom() }
          }
        }
      }
    )
  }
}

private fun createSeverityMarkerDrawable(
  context: Context,
  severity: Severity,
  numberLabel: String,
  isEndpoint: Boolean,
  isDarkTheme: Boolean,
): BitmapDrawable {
  val diameterDp = if (isEndpoint) 32f else 27f
  val sizePx = dpToPx(context, diameterDp).coerceAtLeast(24)
  val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)

  val cx = sizePx / 2f
  val cy = sizePx / 2f
  val outerRadius = sizePx / 2f - dpToPxF(context, 1.5f)

  val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.argb(if (isDarkTheme) 130 else 65, 0, 0, 0)
    style = Paint.Style.FILL
  }
  canvas.drawCircle(cx, cy + dpToPxF(context, 1.0f), outerRadius, shadowPaint)

  val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = if (isDarkTheme) Color.parseColor("#E6ECF2") else Color.WHITE
    style = Paint.Style.FILL
  }
  canvas.drawCircle(cx, cy, outerRadius, borderPaint)

  val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = severity.colorArgb
    style = Paint.Style.FILL
  }
  val innerRadius = outerRadius - dpToPxF(context, if (isEndpoint) 2.8f else 2.2f)
  canvas.drawCircle(cx, cy, innerRadius, fillPaint)

  val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = if (severity == Severity.CAUTION) Color.parseColor("#1B1B1B") else Color.WHITE
    textSize = dpToPxF(context, if (numberLabel.length >= 2) 10.5f else 11.5f)
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    textAlign = Paint.Align.CENTER
  }
  val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
  canvas.drawText(numberLabel, cx, textY, textPaint)

  return BitmapDrawable(context.resources, bitmap)
}

private class StopPopupInfoWindow(
  mapView: MapView,
  stop: RouteWeatherStop,
  roleLabel: String,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
) : InfoWindow(buildPopupView(mapView.context, stop, roleLabel, language, distanceUnit, isDarkTheme), mapView) {

  init {
    mView.setOnClickListener { close() }
  }

  override fun onOpen(item: Any?) = Unit
  override fun onClose() = Unit

  companion object {
    private fun buildPopupView(
      context: Context,
      stop: RouteWeatherStop,
      roleLabel: String,
      language: AppLanguage,
      distanceUnit: DistanceUnit,
      isDarkTheme: Boolean,
    ): LinearLayout {
      val strings = AppStrings.forLanguage(language)
      val padH = dpToPx(context, 12f)
      val padV = dpToPx(context, 10f)

      val cardBgColor = if (isDarkTheme) Color.parseColor("#1C2229") else Color.WHITE
      val primaryTextColor = if (isDarkTheme) Color.parseColor("#ECEFF4") else Color.parseColor("#1C1B1F")
      val dateTextColor = if (isDarkTheme) Color.parseColor("#CFD8DC") else Color.parseColor("#37474F")
      val secondaryTextColor = if (isDarkTheme) Color.parseColor("#B0BEC5") else Color.parseColor("#455A64")
      val routeKmColor = if (isDarkTheme) Color.parseColor("#64B5F6") else Color.parseColor("#0D47A1")

      val bgDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpToPxF(context, 12f)
        setColor(cardBgColor)
        setStroke(dpToPx(context, 2f), stop.weather.severity.colorArgb)
      }

      return LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = bgDrawable
        elevation = dpToPxF(context, 6f)
        setPadding(padH, padV, padH, padV)
        layoutParams = ViewGroup.LayoutParams(
          ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT,
        )

        val headerRow = LinearLayout(context).apply {
          orientation = LinearLayout.HORIZONTAL
          gravity = Gravity.CENTER_VERTICAL
        }

        val roleView = TextView(context).apply {
          text = roleLabel
          setTextColor(primaryTextColor)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
          setTypeface(typeface, Typeface.BOLD)
          setPadding(0, 0, dpToPx(context, 8f), 0)
        }

        val badgeBg = GradientDrawable().apply {
          shape = GradientDrawable.RECTANGLE
          cornerRadius = dpToPxF(context, 8f)
          setColor(stop.weather.severity.colorArgb)
        }
        val badgeView = TextView(context).apply {
          text = stop.weather.severity.label(language)
          val badgeTextColor =
            if (stop.weather.severity == Severity.CAUTION) Color.parseColor("#1C1B1F") else Color.WHITE
          setTextColor(badgeTextColor)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
          setTypeface(typeface, Typeface.BOLD)
          background = badgeBg
          setPadding(dpToPx(context, 7f), dpToPx(context, 2f), dpToPx(context, 7f), dpToPx(context, 2f))
        }

        headerRow.addView(roleView)
        headerRow.addView(badgeView)
        addView(headerRow)

        addView(
          TextView(context).apply {
            text = FormattingUtils.formatPopupArrival(stop.point.arrivalTime, language)
            setTextColor(dateTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dpToPx(context, 4f), 0, dpToPx(context, 2f))
          }
        )

        addView(
          TextView(context).apply {
            text = "${strings.popupWeatherPrefix}: ${stop.weather.localizedCondition(language)}"
            setTextColor(primaryTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
          }
        )

        val metricsLine = buildString {
          append("${strings.popupTempPrefix}: ")
          append(FormattingUtils.formatTemperature(stop.weather.temperatureC, language))
          append("  •  ${strings.popupWindPrefix}: ")
          append(FormattingUtils.formatWind(stop.weather.windSpeedKmh, language))
          append("\n${strings.popupPrecipPrefix}: ")
          append(FormattingUtils.formatPrecipitation(stop.weather.precipitationMm, language))
        }
        addView(
          TextView(context).apply {
            text = metricsLine
            setTextColor(secondaryTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dpToPx(context, 2f), 0, dpToPx(context, 4f))
          }
        )

        addView(
          TextView(context).apply {
            text = FormattingUtils.formatPopupRouteKm(stop.point.distanceKm, language, distanceUnit)
            setTextColor(routeKmColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
          }
        )
      }
    }
  }
}

private fun dpToPx(context: Context, dp: Float): Int =
  TypedValue.applyDimension(
    TypedValue.COMPLEX_UNIT_DIP,
    dp,
    context.resources.displayMetrics,
  ).toInt()

private fun dpToPxF(context: Context, dp: Float): Float =
  TypedValue.applyDimension(
    TypedValue.COMPLEX_UNIT_DIP,
    dp,
    context.resources.displayMetrics,
  )
