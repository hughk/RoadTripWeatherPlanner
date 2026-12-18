package de.osm.roadtripweather.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.osm.roadtripweather.RoadTripWeatherApp
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.TripWeatherPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color as ComposeColor

private const val OPENFREEMAP_POSITRON_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val SRC_RADAR = "radar-src"
private const val LAYER_RADAR = "radar-layer"
private const val SRC_ROUTE_CASING = "route-casing-src"
private const val LAYER_ROUTE_CASING = "route-casing-layer"
private const val SRC_ROUTE_SEGMENTS = "route-segments-src"
private const val LAYER_ROUTE_SEGMENTS = "route-segments-layer"
private const val SRC_STOPS = "stops-src"
private const val LAYER_STOPS = "stops-layer"
private const val PROP_STOP_INDEX = "stopIndex"
private const val PROP_ICON_ID = "iconId"
private const val PROP_COLOR = "color"

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OsmRouteMapView(
  plan: TripWeatherPlan,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  radarEnabled: Boolean,
  selectedStopIndex: Int?,
  recenterTrigger: Int,
  onSelectStop: (Int?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  var mapViewRef by remember { mutableStateOf<MapView?>(null) }
  var mapLibreRef by remember { mutableStateOf<MapLibreMap?>(null) }
  var styleReady by remember { mutableStateOf(false) }
  var radarFrame by remember { mutableStateOf<Pair<String, String>?>(null) }
  var lastRenderedPlan by remember { mutableStateOf<TripWeatherPlan?>(null) }
  var lastRenderedDark by remember { mutableStateOf<Boolean?>(null) }
  var lastHandledRecenter by remember { mutableIntStateOf(0) }

  DisposableEffect(lifecycleOwner, mapViewRef) {
    val mapView = mapViewRef
    if (mapView != null) {
      if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
        mapView.onStart()
      }
      if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        mapView.onResume()
      }
    }
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> mapView?.onStart()
        Lifecycle.Event.ON_RESUME -> mapView?.onResume()
        Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
        Lifecycle.Event.ON_STOP -> mapView?.onStop()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  LaunchedEffect(radarEnabled, styleReady, mapLibreRef) {
    val map = mapLibreRef ?: return@LaunchedEffect
    if (!styleReady) return@LaunchedEffect
    val style = map.style ?: return@LaunchedEffect
    if (radarEnabled && radarFrame == null) {
      radarFrame = fetchLatestRainViewerFrame()
    }
    syncRadarLayer(style, radarEnabled, radarFrame)
  }

  LaunchedEffect(selectedStopIndex, styleReady, mapLibreRef, plan, isDarkTheme) {
    val map = mapLibreRef ?: return@LaunchedEffect
    if (!styleReady) return@LaunchedEffect
    val style = map.style ?: return@LaunchedEffect
    updateStopMarkers(map, style, plan, selectedStopIndex, isDarkTheme)
    if (selectedStopIndex != null) {
      plan.stops.getOrNull(selectedStopIndex)?.let { stop ->
        val target = LatLng(stop.point.location.lat, stop.point.location.lon)
        if (map.cameraPosition.zoom < 4.5) {
          map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, 7.0))
        } else {
          map.animateCamera(CameraUpdateFactory.newLatLng(target), 450)
        }
      }
    }
  }

  LaunchedEffect(recenterTrigger, styleReady, mapLibreRef, plan) {
    if (recenterTrigger > lastHandledRecenter && styleReady) {
      lastHandledRecenter = recenterTrigger
      mapLibreRef?.let { fitRouteBounds(it, plan) }
    }
  }

  Box(modifier = modifier) {
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { context ->
        MapView(context).apply {
          onCreate(null)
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
          getMapAsync { map ->
            mapLibreRef = map
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            map.uiSettings.isAttributionEnabled = false
            map.uiSettings.isLogoEnabled = false

            map.addOnMapClickListener { latLng ->
              val screenPt = map.projection.toScreenLocation(latLng)
              val stopHits = map.queryRenderedFeatures(screenPt, LAYER_STOPS)
              val hitIdx = stopHits.firstOrNull()?.getNumberProperty(PROP_STOP_INDEX)?.toInt()
              if (hitIdx != null) {
                onSelectStop(hitIdx)
                return@addOnMapClickListener true
              }

              val routeHits = map.queryRenderedFeatures(screenPt, LAYER_ROUTE_SEGMENTS, LAYER_ROUTE_CASING)
              if (routeHits.isNotEmpty()) {
                val nearest = findNearestStopIndex(plan.stops, latLng)
                if (nearest != null) {
                  onSelectStop(nearest)
                  return@addOnMapClickListener true
                }
              }

              onSelectStop(null)
              true
            }

            map.addOnCameraIdleListener {
              val st = map.style ?: return@addOnCameraIdleListener
              if (styleReady) {
                updateStopMarkers(map, st, plan, selectedStopIndex, isDarkTheme)
              }
            }

            loadPositronStyle(
              map = map,
              isDarkTheme = isDarkTheme,
              onStyleLoaded = { style ->
                styleReady = true
                ensureRouteAndStopLayers(style, isDarkTheme)
                populateRouteOverlays(style, plan, isDarkTheme)
                updateStopMarkers(map, style, plan, selectedStopIndex, isDarkTheme)
                if (radarEnabled) {
                  syncRadarLayer(style, true, radarFrame)
                }
                fitRouteBounds(map, plan, animate = false)
              },
            )
          }
          mapViewRef = this
        }
      },
      update = { mapView ->
        val map = mapLibreRef ?: return@AndroidView
        val isThemeSwitch = lastRenderedDark != null && lastRenderedDark != isDarkTheme
        val isNewPlan = lastRenderedPlan !== plan

        if (isThemeSwitch) {
          lastRenderedDark = isDarkTheme
          styleReady = false
          loadPositronStyle(
            map = map,
            isDarkTheme = isDarkTheme,
            onStyleLoaded = { style ->
              styleReady = true
              ensureRouteAndStopLayers(style, isDarkTheme)
              populateRouteOverlays(style, plan, isDarkTheme)
              updateStopMarkers(map, style, plan, selectedStopIndex, isDarkTheme)
              if (radarEnabled) {
                syncRadarLayer(style, true, radarFrame)
              }
            },
          )
        } else if (isNewPlan) {
          lastRenderedPlan = plan
          lastRenderedDark = isDarkTheme
          val style = map.style
          if (styleReady && style != null) {
            populateRouteOverlays(style, plan, isDarkTheme)
            updateStopMarkers(map, style, plan, selectedStopIndex, isDarkTheme)
            fitRouteBounds(map, plan)
          }
        }
        mapView.invalidate()
      },
      onRelease = { mapView ->
        mapView.onPause()
        mapView.onStop()
        mapView.onDestroy()
      },
    )

    val selectedStop = selectedStopIndex?.let { plan.stops.getOrNull(it) }
    if (selectedStop != null) {
      StopPopupCard(
        stop = selectedStop,
        totalStops = plan.stops.size,
        language = language,
        distanceUnit = distanceUnit,
        isDarkTheme = isDarkTheme,
        onClose = { onSelectStop(null) },
        onNavigateStop = onSelectStop,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(horizontal = 12.dp, vertical = 22.dp),
      )
    }
  }
}

private fun loadPositronStyle(
  map: MapLibreMap,
  isDarkTheme: Boolean,
  onStyleLoaded: (Style) -> Unit,
) {
  map.setStyle(Style.Builder().fromUri(OPENFREEMAP_POSITRON_STYLE)) { style ->
    if (isDarkTheme) {
      applyDarkRecolorToPositron(style)
    }
    onStyleLoaded(style)
  }
}

private fun applyDarkRecolorToPositron(style: Style) {
  style.layers.forEach { layer ->
    val id = layer.id.lowercase()
    runCatching {
      when (layer) {
        is BackgroundLayer -> layer.setProperties(PropertyFactory.backgroundColor("#14191E"))
        is FillLayer -> when {
          "water" in id -> layer.setProperties(PropertyFactory.fillColor("#0E2030"))
          "park" in id || "green" in id || "wood" in id || "landcover" in id ->
            layer.setProperties(PropertyFactory.fillColor("#18251E"))
          "building" in id -> layer.setProperties(PropertyFactory.fillColor("#1E262E"))
          else -> layer.setProperties(PropertyFactory.fillColor("#192028"))
        }
        is LineLayer -> when {
          "boundary" in id || "border" in id ->
            layer.setProperties(PropertyFactory.lineColor("#394856"))
          "motorway" in id || "trunk" in id || "highway" in id ->
            layer.setProperties(PropertyFactory.lineColor("#3A4754"))
          "water" in id -> layer.setProperties(PropertyFactory.lineColor("#12293D"))
          else -> layer.setProperties(PropertyFactory.lineColor("#242E38"))
        }
        is SymbolLayer -> layer.setProperties(
          PropertyFactory.textColor("#C8D4DF"),
          PropertyFactory.textHaloColor("#14191E"),
        )
      }
    }
  }
}

private fun ensureRouteAndStopLayers(style: Style, isDarkTheme: Boolean) {
  if (style.getSource(SRC_ROUTE_CASING) == null) {
    style.addSource(GeoJsonSource(SRC_ROUTE_CASING))
  }
  if (style.getLayer(LAYER_ROUTE_CASING) == null) {
    style.addLayer(
      LineLayer(LAYER_ROUTE_CASING, SRC_ROUTE_CASING).withProperties(
        PropertyFactory.lineColor(if (isDarkTheme) "#0B1118" else "#1B2631"),
        PropertyFactory.lineWidth(8.0f),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
      ),
    )
  }

  if (style.getSource(SRC_ROUTE_SEGMENTS) == null) {
    style.addSource(GeoJsonSource(SRC_ROUTE_SEGMENTS))
  }
  if (style.getLayer(LAYER_ROUTE_SEGMENTS) == null) {
    style.addLayer(
      LineLayer(LAYER_ROUTE_SEGMENTS, SRC_ROUTE_SEGMENTS).withProperties(
        PropertyFactory.lineColor(Expression.get(PROP_COLOR)),
        PropertyFactory.lineWidth(4.8f),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
      ),
    )
  }

  if (style.getSource(SRC_STOPS) == null) {
    style.addSource(GeoJsonSource(SRC_STOPS))
  }
  if (style.getLayer(LAYER_STOPS) == null) {
    style.addLayer(
      SymbolLayer(LAYER_STOPS, SRC_STOPS).withProperties(
        PropertyFactory.iconImage(Expression.get(PROP_ICON_ID)),
        PropertyFactory.iconAllowOverlap(true),
        PropertyFactory.iconIgnorePlacement(true),
      ),
    )
  }
}

private fun populateRouteOverlays(
  style: Style,
  plan: TripWeatherPlan,
  isDarkTheme: Boolean,
) {
  val routePoints = plan.route.points
  if (routePoints.size < 2) return

  val fullCoords = routePoints.map { Point.fromLngLat(it.lon, it.lat) }
  style.getSourceAs<GeoJsonSource>(SRC_ROUTE_CASING)
    ?.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(fullCoords)))

  val coloredSegments = GeometryUtils.buildColoredRouteSegments(routePoints, plan.stops)
  val features = if (coloredSegments.isNotEmpty()) {
    coloredSegments.map { seg ->
      val pts = seg.points.map { Point.fromLngLat(it.lon, it.lat) }
      Feature.fromGeometry(LineString.fromLngLats(pts)).apply {
        addStringProperty(PROP_COLOR, segmentColorHex(seg.severity, isDarkTheme))
      }
    }
  } else {
    listOf(
      Feature.fromGeometry(LineString.fromLngLats(fullCoords)).apply {
        addStringProperty(PROP_COLOR, if (isDarkTheme) "#4FC3F7" else "#1E88E5")
      },
    )
  }
  style.getSourceAs<GeoJsonSource>(SRC_ROUTE_SEGMENTS)
    ?.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun updateStopMarkers(
  map: MapLibreMap,
  style: Style,
  plan: TripWeatherPlan,
  selectedStopIndex: Int?,
  isDarkTheme: Boolean,
) {
  val context = map.projection.let { _ -> null } // Context comes from RoadTripWeatherApp / Bitmap only needs density
  val zoom = map.cameraPosition.zoom
  val total = plan.stops.size
  val declutterGood = zoom < 6.8 && total > 12
  val showTempBadge = zoom >= 7.5
  val density = android.content.res.Resources.getSystem().displayMetrics.density

  val features = ArrayList<Feature>(total)
  plan.stops.forEachIndexed { idx, stop ->
    val isEndpoint = idx == 0 || idx == total - 1
    val isSelected = idx == selectedStopIndex
    val isPriority = isEndpoint || isSelected || stop.weather.severity != Severity.GOOD
    if (declutterGood && !isPriority && idx % 2 != 0) return@forEachIndexed

    val tempText = if (showTempBadge || isSelected) {
      stop.weather.temperatureC?.let { "${it.roundToInt()}°" }
    } else {
      null
    }
    val iconId = "stop-$idx-${stop.weather.severity.name}-$isSelected-$isDarkTheme-${tempText ?: "none"}"
    if (style.getImage(iconId) == null) {
      val bmp = createSeverityMarkerBitmap(
        density = density,
        severity = stop.weather.severity,
        numberLabel = (idx + 1).toString(),
        isEndpoint = isEndpoint,
        isIcy = isIcyCondition(stop),
        tempLabel = tempText,
        isDarkTheme = isDarkTheme,
      )
      style.addImage(iconId, bmp)
    }

    val feat = Feature.fromGeometry(Point.fromLngLat(stop.point.location.lon, stop.point.location.lat))
    feat.addNumberProperty(PROP_STOP_INDEX, idx)
    feat.addStringProperty(PROP_ICON_ID, iconId)
    features.add(feat)
  }

  style.getSourceAs<GeoJsonSource>(SRC_STOPS)
    ?.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun fitRouteBounds(map: MapLibreMap, plan: TripWeatherPlan, animate: Boolean = true) {
  val pts = plan.route.points
  if (pts.isEmpty()) return
  if (pts.size == 1) {
    val update = CameraUpdateFactory.newLatLngZoom(LatLng(pts.first().lat, pts.first().lon), 12.0)
    if (animate) map.animateCamera(update, 400) else map.moveCamera(update)
    return
  }
  val boundsBuilder = LatLngBounds.Builder()
  pts.forEach { boundsBuilder.include(LatLng(it.lat, it.lon)) }
  val bounds = boundsBuilder.build()
  val update = if (bounds.latitudeSpan < 1e-4 && bounds.longitudeSpan < 1e-4) {
    CameraUpdateFactory.newLatLngZoom(bounds.center, 12.0)
  } else {
    val pad = (46f * android.content.res.Resources.getSystem().displayMetrics.density).roundToInt()
    CameraUpdateFactory.newLatLngBounds(bounds, pad)
  }
  if (animate) map.animateCamera(update, 450) else map.moveCamera(update)
}

private fun syncRadarLayer(
  style: Style,
  radarEnabled: Boolean,
  radarFrame: Pair<String, String>?,
) {
  if (!radarEnabled || radarFrame == null) {
    style.getLayer(LAYER_RADAR)?.setProperties(PropertyFactory.visibility(Property.NONE))
    return
  }
  val (host, path) = radarFrame
  if (style.getSource(SRC_RADAR) == null) {
    val tileUrl = "$host$path/256/{z}/{x}/{y}/2/1_1.png"
    val tileSet = TileSet("2.1.0", tileUrl).apply {
      minZoom = 0f
      maxZoom = 12f
    }
    style.addSource(RasterSource(SRC_RADAR, tileSet, 256))
  }
  if (style.getLayer(LAYER_RADAR) == null) {
    val layer = RasterLayer(LAYER_RADAR, SRC_RADAR).withProperties(
      PropertyFactory.rasterOpacity(0.48f),
      PropertyFactory.visibility(Property.VISIBLE),
    )
    if (style.getLayer(LAYER_ROUTE_CASING) != null) {
      style.addLayerBelow(layer, LAYER_ROUTE_CASING)
    } else {
      style.addLayer(layer)
    }
  } else {
    style.getLayer(LAYER_RADAR)?.setProperties(PropertyFactory.visibility(Property.VISIBLE))
  }
}

@Composable
private fun StopPopupCard(
  stop: RouteWeatherStop,
  totalStops: Int,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  onClose: () -> Unit,
  onNavigateStop: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = AppStrings.forLanguage(language)
  val idx = stop.point.index
  val roleLabel = strings.markerRoleLabel(idx, totalStops, stop.localizedPlaceName(language))
  val sevColor = ComposeColor(stop.weather.severity.colorArgb)
  val cardBg = if (isDarkTheme) ComposeColor(0xFF1C2229) else ComposeColor.White
  val inkPrimary = if (isDarkTheme) ComposeColor(0xFFECEFF4) else ComposeColor(0xFF1C1B1F)
  val inkSecondary = if (isDarkTheme) ComposeColor(0xFFB0BEC5) else ComposeColor(0xFF455A64)

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = cardBg,
    border = BorderStroke(2.dp, sevColor),
    shadowElevation = 8.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = roleLabel,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = sevColor,
          ) {
            Text(
              text = stop.weather.severity.label(language),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (stop.weather.severity == Severity.CAUTION) {
                ComposeColor(0xFF1C1B1F)
              } else {
                ComposeColor.White
              },
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
        TextButton(onClick = onClose) {
          Text("✕", color = inkSecondary, fontWeight = FontWeight.Bold)
        }
      }

      Text(
        text = FormattingUtils.formatPopupArrival(stop.point.arrivalTime, language),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        color = inkPrimary,
      )
      Text(
        text = "${strings.popupWeatherPrefix}: ${stop.weather.localizedCondition(language)}",
        style = MaterialTheme.typography.bodySmall,
        color = inkPrimary,
      )
      Text(
        text = "${strings.popupTempPrefix}: ${FormattingUtils.formatTemperature(stop.weather.temperatureC, language)}  •  " +
          "${strings.popupWindPrefix}: ${FormattingUtils.formatWind(stop.weather.windSpeedKmh, language)}  •  " +
          "${strings.popupPrecipPrefix}: ${FormattingUtils.formatPrecipitation(stop.weather.precipitationMm, language)}",
        style = MaterialTheme.typography.bodySmall,
        color = inkSecondary,
      )

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = FormattingUtils.formatPopupRouteKm(stop.point.distanceKm, language, distanceUnit),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          FilledTonalButton(
            onClick = { if (idx > 0) onNavigateStop(idx - 1) },
            enabled = idx > 0,
          ) {
            Text("◀")
          }
          Spacer(modifier = Modifier.width(6.dp))
          FilledTonalButton(
            onClick = { if (idx < totalStops - 1) onNavigateStop(idx + 1) },
            enabled = idx < totalStops - 1,
          ) {
            Text("▶")
          }
        }
      }
    }
  }
}

private fun createSeverityMarkerBitmap(
  density: Float,
  severity: Severity,
  numberLabel: String,
  isEndpoint: Boolean,
  isIcy: Boolean,
  tempLabel: String?,
  isDarkTheme: Boolean,
): Bitmap {
  val diameterDp = if (isEndpoint) 32f else 27f
  val circlePx = (diameterDp * density).roundToInt().coerceAtLeast(24)
  val badgeHeightPx = if (tempLabel != null) (16f * density).roundToInt() else 0
  val widthPx = if (tempLabel != null) maxOf(circlePx, (42f * density).roundToInt()) else circlePx
  val heightPx = circlePx + badgeHeightPx

  val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)

  val cx = widthPx / 2f
  val cy = circlePx / 2f
  val outerRadius = circlePx / 2f - 1.5f * density

  val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.argb(if (isDarkTheme) 130 else 65, 0, 0, 0)
    style = Paint.Style.FILL
  }
  canvas.drawCircle(cx, cy + 1.0f * density, outerRadius, shadowPaint)

  val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = when {
      isIcy -> Color.parseColor("#00E5FF")
      isDarkTheme -> Color.parseColor("#E6ECF2")
      else -> Color.WHITE
    }
    style = Paint.Style.FILL
  }
  canvas.drawCircle(cx, cy, outerRadius, borderPaint)

  val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = severity.colorArgb
    style = Paint.Style.FILL
  }
  val innerRadius = outerRadius - (if (isEndpoint || isIcy) 3.0f else 2.2f) * density
  canvas.drawCircle(cx, cy, innerRadius, fillPaint)

  val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = if (severity == Severity.CAUTION) Color.parseColor("#1B1B1B") else Color.WHITE
    textSize = (if (numberLabel.length >= 2) 10.5f else 11.5f) * density
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    textAlign = Paint.Align.CENTER
  }
  val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
  canvas.drawText(numberLabel, cx, textY, textPaint)

  if (tempLabel != null) {
    val pillW = widthPx - 4f * density
    val pillTop = circlePx.toFloat() - 1f * density
    val pillBottom = heightPx.toFloat() - 1f * density
    val pillRect = RectF((widthPx - pillW) / 2f, pillTop, (widthPx + pillW) / 2f, pillBottom)
    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isDarkTheme) Color.parseColor("#1C2229") else Color.WHITE
      style = Paint.Style.FILL
    }
    val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = severity.colorArgb
      style = Paint.Style.STROKE
      strokeWidth = 1.2f * density
    }
    val corner = 6f * density
    canvas.drawRoundRect(pillRect, corner, corner, pillBgPaint)
    canvas.drawRoundRect(pillRect, corner, corner, pillStrokePaint)

    val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isDarkTheme) Color.parseColor("#E6ECF2") else Color.parseColor("#1C1B1F")
      textSize = 9.5f * density
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    val tempY = pillRect.centerY() - (tempPaint.descent() + tempPaint.ascent()) / 2f
    canvas.drawText(tempLabel, cx, tempY, tempPaint)
  }

  return bitmap
}

private fun isIcyCondition(stop: RouteWeatherStop): Boolean {
  val code = stop.weather.weatherCode
  val temp = stop.weather.temperatureC
  val precip = stop.weather.precipitationMm ?: 0.0
  val isFreezingCode = code in setOf(56, 57, 66, 67, 71, 73, 75, 77, 85, 86)
  return isFreezingCode || (temp != null && temp <= 2.0 && precip > 0.0)
}

private fun findNearestStopIndex(stops: List<RouteWeatherStop>, tapPoint: LatLng?): Int? {
  if (stops.isEmpty() || tapPoint == null) return null
  val tapLatLon = LatLon(tapPoint.latitude, tapPoint.longitude)
  return stops.indices.minByOrNull { idx ->
    GeometryUtils.haversineMeters(tapLatLon, stops[idx].point.location)
  }
}

private fun segmentColorHex(severity: Severity, isDarkTheme: Boolean): String = when (severity) {
  Severity.GOOD -> if (isDarkTheme) "#43A047" else "#2E7D32"
  Severity.CAUTION -> if (isDarkTheme) "#FBC02D" else "#F9A825"
  Severity.BAD -> if (isDarkTheme) "#EF5350" else "#C62828"
}

private suspend fun fetchLatestRainViewerFrame(): Pair<String, String>? = withContext(Dispatchers.IO) {
  runCatching {
    val client = OkHttpClient()
    val req = Request.Builder()
      .url("https://api.rainviewer.com/public/weather-maps.json")
      .header("User-Agent", RoadTripWeatherApp.USER_AGENT)
      .build()
    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return@withContext null
      val body = resp.body?.string() ?: return@withContext null
      val root = Json.parseToJsonElement(body).jsonObject
      val host = root["host"]?.jsonPrimitive?.content ?: "https://tilecache.rainviewer.com"
      val past = root["radar"]?.jsonObject?.get("past")?.jsonArray ?: return@withContext null
      val latestPath = past.lastOrNull()?.jsonObject?.get("path")?.jsonPrimitive?.content ?: return@withContext null
      host to latestPath
    }
  }.getOrNull()
}
