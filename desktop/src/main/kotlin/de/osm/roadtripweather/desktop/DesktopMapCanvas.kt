package de.osm.roadtripweather.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.TripWeatherPlan
import de.osm.roadtripweather.ui.FormattingUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image
import java.io.File
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private val DARK_TILE_MATRIX = ColorMatrix(
  floatArrayOf(
    0.3311f, -1.0728f, -0.1083f, 0f, 242f,
    -0.3189f, -0.4228f, -0.1083f, 0f, 242f,
    -0.3189f, -1.0728f, 0.5417f, 0f, 242f,
    0f, 0f, 0f, 1f, 0f,
  ),
)

private val LIGHT_WEATHER_MATRIX = ColorMatrix().apply {
  setToSaturation(0.28f)
}

private const val TILE_PX = 256.0

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopMapCanvas(
  plan: TripWeatherPlan?,
  httpClient: OkHttpClient,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  selectedStopIndex: Int?,
  onSelectStop: (Int?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = AppStrings.forLanguage(language)
  val density = LocalDensity.current
  val textMeasurer = rememberTextMeasurer()
  val scope = rememberCoroutineScope()

  var centerLat by remember { mutableDoubleStateOf(50.1) }
  var centerLon by remember { mutableDoubleStateOf(8.6) }
  var zoom by remember { mutableDoubleStateOf(5.3) }
  var radarEnabled by remember { mutableStateOf(false) }
  var radarFrame by remember { mutableStateOf<Pair<String, String>?>(null) }

  val baseTiles = remember { mutableStateMapOf<String, ImageBitmap>() }
  val radarTiles = remember { mutableStateMapOf<String, ImageBitmap>() }
  val pendingKeys = remember { mutableSetOf<String>() }

  var canvasWidthPx by remember { mutableIntStateOf(900) }
  var canvasHeightPx by remember { mutableIntStateOf(680) }

  fun fitBounds() {
    val pts = plan?.route?.points.orEmpty()
    if (pts.isEmpty()) {
      centerLat = 50.1
      centerLon = 8.6
      zoom = 5.2
      return
    }
    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLon = Double.POSITIVE_INFINITY
    var maxLon = Double.NEGATIVE_INFINITY
    pts.forEach {
      minLat = min(minLat, it.lat)
      maxLat = max(maxLat, it.lat)
      minLon = min(minLon, it.lon)
      maxLon = max(maxLon, it.lon)
    }
    centerLat = (minLat + maxLat) / 2.0
    centerLon = (minLon + maxLon) / 2.0
    val latSpan = (maxLat - minLat).coerceAtLeast(0.05)
    val lonSpan = (maxLon - minLon).coerceAtLeast(0.05)
    val w = (canvasWidthPx - 120).coerceAtLeast(300)
    val h = (canvasHeightPx - 140).coerceAtLeast(240)
    val zoomX = ln(w / (TILE_PX * (lonSpan / 360.0))) / ln(2.0)
    val zoomY = ln(h / (TILE_PX * ((latToMercY(minLat) - latToMercY(maxLat)).let { kotlin.math.abs(it) }))) / ln(2.0)
    zoom = min(zoomX, zoomY).coerceIn(4.0, 14.0)
  }

  LaunchedEffect(plan) {
    fitBounds()
  }

  LaunchedEffect(selectedStopIndex, plan) {
    val idx = selectedStopIndex ?: return@LaunchedEffect
    val stop = plan?.stops?.getOrNull(idx) ?: return@LaunchedEffect
    centerLat = stop.point.location.lat
    centerLon = stop.point.location.lon
  }

  LaunchedEffect(radarEnabled) {
    if (radarEnabled && radarFrame == null) {
      radarFrame = fetchRainViewerFrame(httpClient)
    }
  }

  val bgColor = if (isDarkTheme) Color(0xFF14191E) else Color(0xFFE8ECEF)
  val overlayBg = if (isDarkTheme) Color(0xFF161D24).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.94f)
  val overlayInk = if (isDarkTheme) Color(0xFFE7EEF4) else Color(0xFF141C22)

  BoxWithConstraints(modifier = modifier.clipToBounds().background(bgColor)) {
    canvasWidthPx = with(density) { maxWidth.toPx().roundToInt().coerceAtLeast(1) }
    canvasHeightPx = with(density) { maxHeight.toPx().roundToInt().coerceAtLeast(1) }

    val tileZoom = floor(zoom).toInt().coerceIn(3, 16)
    val scaleFactor = 2.0.pow(zoom - tileZoom)
    val tileRenderPx = TILE_PX * scaleFactor

    val centerWorldX = lonToWorldX(centerLon, zoom)
    val centerWorldY = latToWorldY(centerLat, zoom)
    val halfW = canvasWidthPx / 2.0
    val halfH = canvasHeightPx / 2.0

    val minTileX = floor((centerWorldX - halfW) / tileRenderPx).toInt()
    val maxTileX = floor((centerWorldX + halfW) / tileRenderPx).toInt()
    val minTileY = floor((centerWorldY - halfH) / tileRenderPx).toInt()
    val maxTileY = floor((centerWorldY + halfH) / tileRenderPx).toInt()
    val maxIndex = (1 shl tileZoom) - 1

    LaunchedEffect(tileZoom, minTileX, maxTileX, minTileY, maxTileY, radarEnabled, radarFrame) {
      for (ty in minTileY..maxTileY) {
        if (ty !in 0..maxIndex) continue
        for (tx in minTileX..maxTileX) {
          val wrappedX = ((tx % (maxIndex + 1)) + (maxIndex + 1)) % (maxIndex + 1)
          val baseKey = "$tileZoom/$wrappedX/$ty"
          if (baseTiles[baseKey] == null && pendingKeys.add("base:$baseKey")) {
            scope.launch {
              val bmp = loadTileBitmap(
                httpClient = httpClient,
                cacheSubdir = "osm",
                key = baseKey,
                url = "https://tile.openstreetmap.org/$tileZoom/$wrappedX/$ty.png",
              )
              if (bmp != null) baseTiles[baseKey] = bmp
              pendingKeys.remove("base:$baseKey")
            }
          }
          val rFrame = radarFrame
          if (radarEnabled && rFrame != null && tileZoom <= 12) {
            val radarKey = "${rFrame.second}:$baseKey"
            if (radarTiles[radarKey] == null && pendingKeys.add("radar:$radarKey")) {
              scope.launch {
                val bmp = loadTileBitmap(
                  httpClient = httpClient,
                  cacheSubdir = "radar",
                  key = radarKey.replace("/", "_").replace(":", "_"),
                  url = "${rFrame.first}${rFrame.second}/256/$tileZoom/$wrappedX/$ty/2/1_1.png",
                )
                if (bmp != null) radarTiles[radarKey] = bmp
                pendingKeys.remove("radar:$radarKey")
              }
            }
          }
        }
      }
    }

    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .onPointerEvent(PointerEventType.Scroll) { event ->
          val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
          if (scrollY != 0f) {
            val pos = event.changes.first().position
            val cursorLon = worldXToLon(centerWorldX - halfW + pos.x, zoom)
            val cursorLat = worldYToLat(centerWorldY - halfH + pos.y, zoom)
            val newZoom = (zoom - scrollY * 0.45).coerceIn(4.0, 15.0)
            val newWorldX = lonToWorldX(cursorLon, newZoom) - (pos.x - halfW)
            val newWorldY = latToWorldY(cursorLat, newZoom) - (pos.y - halfH)
            zoom = newZoom
            centerLon = worldXToLon(newWorldX, newZoom).coerceIn(-180.0, 180.0)
            centerLat = worldYToLat(newWorldY, newZoom).coerceIn(-80.0, 80.0)
          }
        }
        .pointerInput(zoom) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            val curX = lonToWorldX(centerLon, zoom) - dragAmount.x
            val curY = latToWorldY(centerLat, zoom) - dragAmount.y
            centerLon = worldXToLon(curX, zoom).coerceIn(-180.0, 180.0)
            centerLat = worldYToLat(curY, zoom).coerceIn(-80.0, 80.0)
          }
        }
        .pointerInput(plan, zoom, centerLat, centerLon, selectedStopIndex) {
          detectTapGestures { tapOffset ->
            val currentPlan = plan ?: return@detectTapGestures
            val hitStop = currentPlan.stops.indices.reversed().firstOrNull { idx ->
              val loc = currentPlan.stops[idx].point.location
              val sx = (lonToWorldX(loc.lon, zoom) - lonToWorldX(centerLon, zoom) + canvasWidthPx / 2.0).toFloat()
              val sy = (latToWorldY(loc.lat, zoom) - latToWorldY(centerLat, zoom) + canvasHeightPx / 2.0).toFloat()
              hypot(tapOffset.x - sx, tapOffset.y - sy) <= 22f
            }
            if (hitStop != null) {
              onSelectStop(hitStop)
              return@detectTapGestures
            }
            val tapLon = worldXToLon(lonToWorldX(centerLon, zoom) - canvasWidthPx / 2.0 + tapOffset.x, zoom)
            val tapLat = worldYToLat(latToWorldY(centerLat, zoom) - canvasHeightPx / 2.0 + tapOffset.y, zoom)
            val tapLatLon = LatLon(tapLat, tapLon)
            val nearRoute = currentPlan.route.points.any { pt ->
              val sx = (lonToWorldX(pt.lon, zoom) - lonToWorldX(centerLon, zoom) + canvasWidthPx / 2.0).toFloat()
              val sy = (latToWorldY(pt.lat, zoom) - latToWorldY(centerLat, zoom) + canvasHeightPx / 2.0).toFloat()
              hypot(tapOffset.x - sx, tapOffset.y - sy) <= 18f
            }
            if (nearRoute) {
              val nearest = currentPlan.stops.indices.minByOrNull { idx ->
                GeometryUtils.haversineMeters(tapLatLon, currentPlan.stops[idx].point.location)
              }
              onSelectStop(nearest)
            } else {
              onSelectStop(null)
            }
          }
        },
    ) {
      val tileFilter = ColorFilter.colorMatrix(if (isDarkTheme) DARK_TILE_MATRIX else LIGHT_WEATHER_MATRIX)

      // 1. Base OSM tiles
      for (ty in minTileY..maxTileY) {
        if (ty !in 0..maxIndex) continue
        for (tx in minTileX..maxTileX) {
          val wrappedX = ((tx % (maxIndex + 1)) + (maxIndex + 1)) % (maxIndex + 1)
          val key = "$tileZoom/$wrappedX/$ty"
          val dstX = (tx * tileRenderPx - centerWorldX + halfW).roundToInt()
          val dstY = (ty * tileRenderPx - centerWorldY + halfH).roundToInt()
          val dstSize = (tileRenderPx.roundToInt() + 1)
          baseTiles[key]?.let { bmp ->
            drawImage(
              image = bmp,
              dstOffset = IntOffset(dstX, dstY),
              dstSize = IntSize(dstSize, dstSize),
              colorFilter = tileFilter,
            )
          }
          val rFrame = radarFrame
          if (radarEnabled && rFrame != null) {
            radarTiles["${rFrame.second}:$key"]?.let { rBmp ->
              drawImage(
                image = rBmp,
                dstOffset = IntOffset(dstX, dstY),
                dstSize = IntSize(dstSize, dstSize),
                alpha = 0.48f,
              )
            }
          }
        }
      }

      val activePlan = plan ?: return@Canvas

      fun toScreen(pt: LatLon): Offset = Offset(
        x = (lonToWorldX(pt.lon, zoom) - centerWorldX + halfW).toFloat(),
        y = (latToWorldY(pt.lat, zoom) - centerWorldY + halfH).toFloat(),
      )

      // 2. Route casing + color-coded severity segments
      if (activePlan.route.points.size >= 2) {
        val fullPath = Path().apply {
          activePlan.route.points.forEachIndexed { i, pt ->
            val p = toScreen(pt)
            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
          }
        }
        drawPath(
          path = fullPath,
          color = if (isDarkTheme) Color(0xFF0B1118) else Color(0xFF1B2631),
          style = Stroke(width = 8.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        val segments = GeometryUtils.buildColoredRouteSegments(activePlan.route.points, activePlan.stops)
        segments.forEach { seg ->
          if (seg.points.size >= 2) {
            val segPath = Path().apply {
              seg.points.forEachIndexed { i, pt ->
                val p = toScreen(pt)
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
              }
            }
            drawPath(
              path = segPath,
              color = segmentComposeColor(seg.severity, isDarkTheme),
              style = Stroke(width = 5.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
          }
        }
      }

      // 3. Numbered severity markers with icy rings & temperature pills
      val total = activePlan.stops.size
      val declutter = zoom < 6.5 && total > 14
      val showTemp = zoom >= 6.8

      activePlan.stops.forEachIndexed { idx, stop ->
        val isEndpoint = idx == 0 || idx == total - 1
        val isSelected = idx == selectedStopIndex
        val isPriority = isEndpoint || isSelected || stop.weather.severity != Severity.GOOD
        if (declutter && !isPriority && idx % 2 != 0) return@forEachIndexed

        val pos = toScreen(stop.point.location)
        val radius = if (isSelected) 16f else if (isEndpoint) 15f else 13f
        val isIcy = isIcyStop(stop)
        val sevColor = Color(stop.weather.severity.colorArgb)

        if (isSelected) {
          drawCircle(
            color = (if (isDarkTheme) Color(0xFF87CFF9) else Color(0xFF00506E)).copy(alpha = 0.35f),
            radius = radius + 6f,
            center = pos,
          )
        }
        drawCircle(
          color = when {
            isIcy -> Color(0xFF00E5FF)
            isDarkTheme -> Color(0xFFE6ECF2)
            else -> Color.White
          },
          radius = radius + 2.5f,
          center = pos,
        )
        drawCircle(
          color = sevColor,
          radius = radius,
          center = pos,
        )

        val numLayout = textMeasurer.measure(
          text = "${idx + 1}",
          style = TextStyle(
            color = if (stop.weather.severity == Severity.CAUTION) Color(0xFF1B1B1B) else Color.White,
            fontSize = if (idx >= 9) 10.sp else 11.sp,
            fontWeight = FontWeight.Bold,
          ),
        )
        drawText(
          textLayoutResult = numLayout,
          topLeft = Offset(pos.x - numLayout.size.width / 2f, pos.y - numLayout.size.height / 2f),
        )

        val tempVal = stop.weather.temperatureC
        if ((showTemp || isSelected) && tempVal != null) {
          val tLayout = textMeasurer.measure(
            text = "${tempVal.roundToInt()}°",
            style = TextStyle(
              color = if (isDarkTheme) Color(0xFFE7EEF4) else Color(0xFF141C22),
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
            ),
          )
          val pillW = tLayout.size.width + 10f
          val pillH = tLayout.size.height + 3f
          val pillTop = pos.y + radius + 3f
          drawRoundRect(
            color = if (isDarkTheme) Color(0xFF161D24) else Color.White,
            topLeft = Offset(pos.x - pillW / 2f, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(6f, 6f),
          )
          drawRoundRect(
            color = sevColor,
            topLeft = Offset(pos.x - pillW / 2f, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = 1.4f),
          )
          drawText(
            textLayoutResult = tLayout,
            topLeft = Offset(pos.x - tLayout.size.width / 2f, pillTop + 1.5f),
          )
        }
      }
    }

    // Top overlay: Legend (left) & Controls (right)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .align(Alignment.TopCenter)
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val stops = plan?.stops.orEmpty()
      val goodCount = stops.count { it.weather.severity == Severity.GOOD }
      val cautionCount = stops.count { it.weather.severity == Severity.CAUTION }
      val badCount = stops.count { it.weather.severity == Severity.BAD }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = overlayBg,
        shadowElevation = 4.dp,
        modifier = Modifier.weight(1f, fill = false),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DesktopLegendDot(Color(0xFF2E7D32), "${Severity.GOOD.label(language)} ($goodCount)", overlayInk)
          DesktopLegendDot(Color(0xFFF9A825), "${Severity.CAUTION.label(language)} ($cautionCount)", overlayInk)
          DesktopLegendDot(Color(0xFFC62828), "${Severity.BAD.label(language)} ($badCount)", overlayInk)
        }
      }

      Spacer(Modifier.width(8.dp))

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = overlayBg,
        shadowElevation = 4.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilledTonalButton(
            onClick = { radarEnabled = !radarEnabled },
            colors = if (radarEnabled) {
              ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              )
            } else {
              ButtonDefaults.filledTonalButtonColors()
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp),
          ) {
            Text("🌧 Radar", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = {
              onSelectStop(null)
              fitBounds()
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp),
          ) {
            Text("${strings.wholeRouteButton} (Ctrl+0)", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = { zoom = (zoom + 0.8).coerceAtMost(15.0) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp),
          ) { Text("+", fontWeight = FontWeight.Bold) }
          TextButton(
            onClick = { zoom = (zoom - 0.8).coerceAtLeast(4.0) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp),
          ) { Text("−", fontWeight = FontWeight.Bold) }
        }
      }
    }

    // Bottom-left: Selected checkpoint inspector + Scale bar
    Column(
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val selectedStop = selectedStopIndex?.let { plan?.stops?.getOrNull(it) }
      if (selectedStop != null) {
        DesktopStopInspectorCard(
          stop = selectedStop,
          totalStops = plan?.stops?.size ?: 0,
          language = language,
          distanceUnit = distanceUnit,
          isDarkTheme = isDarkTheme,
          onClose = { onSelectStop(null) },
          onNavigateStop = onSelectStop,
        )
      }
      DesktopScaleBar(
        centerLat = centerLat,
        zoom = zoom,
        distanceUnit = distanceUnit,
        overlayBg = overlayBg,
        overlayInk = overlayInk,
      )
    }

    // Bottom-right attribution
    Surface(
      shape = RoundedCornerShape(topStart = 8.dp),
      color = overlayBg,
      modifier = Modifier.align(Alignment.BottomEnd),
    ) {
      Text(
        text = "© OpenStreetMap contributors",
        style = MaterialTheme.typography.labelSmall,
        color = overlayInk.copy(alpha = 0.78f),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }
  }
}

@Composable
private fun DesktopLegendDot(color: Color, label: String, ink: Color) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(
      modifier = Modifier
        .width(10.dp)
        .height(10.dp)
        .background(color, RoundedCornerShape(5.dp)),
    )
    Text(text = label, style = MaterialTheme.typography.labelMedium, color = ink, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun DesktopScaleBar(
  centerLat: Double,
  zoom: Double,
  distanceUnit: DistanceUnit,
  overlayBg: Color,
  overlayInk: Color,
) {
  val metersPerPx = (156543.03392 * cos(Math.toRadians(centerLat))) / 2.0.pow(zoom)
  val targetMeters = metersPerPx * 95.0
  val (label, barWidthPx) = if (distanceUnit == DistanceUnit.MILES) {
    val miles = targetMeters / 1609.344
    val niceMiles = listOf(1.0, 2.0, 5.0, 10.0, 25.0, 50.0, 100.0, 200.0, 500.0).lastOrNull { it <= miles } ?: 1.0
    val px = ((niceMiles * 1609.344) / metersPerPx).toFloat().coerceIn(45f, 140f)
    "${niceMiles.toInt()} mi" to px
  } else {
    val km = targetMeters / 1000.0
    val niceKm = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0).lastOrNull { it <= km } ?: 1.0
    val px = ((niceKm * 1000.0) / metersPerPx).toFloat().coerceIn(45f, 140f)
    "${niceKm.toInt()} km" to px
  }
  val dpWidth = with(LocalDensity.current) { barWidthPx.toDp() }

  Surface(shape = RoundedCornerShape(6.dp), color = overlayBg, shadowElevation = 2.dp) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier
          .width(dpWidth)
          .height(6.dp)
          .background(Color.Transparent),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawLine(overlayInk, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
          drawLine(overlayInk, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 2f)
          drawLine(overlayInk, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = 2f)
        }
      }
      Text(label, style = MaterialTheme.typography.labelSmall, color = overlayInk, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun DesktopStopInspectorCard(
  stop: RouteWeatherStop,
  totalStops: Int,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  onClose: () -> Unit,
  onNavigateStop: (Int) -> Unit,
) {
  val strings = AppStrings.forLanguage(language)
  val idx = stop.point.index
  val sevColor = Color(stop.weather.severity.colorArgb)
  val cardBg = if (isDarkTheme) Color(0xFF161D24) else Color.White
  val inkPrimary = if (isDarkTheme) Color(0xFFE7EEF4) else Color(0xFF141C22)
  val inkSecondary = if (isDarkTheme) Color(0xFF98A7B5) else Color(0xFF586672)

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = cardBg,
    border = BorderStroke(1.8.dp, sevColor),
    shadowElevation = 8.dp,
    modifier = Modifier.widthIn(min = 290.dp, max = 350.dp),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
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
            text = strings.markerRoleLabel(idx, totalStops, stop.localizedPlaceName(language)),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(shape = RoundedCornerShape(6.dp), color = sevColor) {
            Text(
              text = stop.weather.severity.label(language),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (stop.weather.severity == Severity.CAUTION) Color(0xFF1C1B1F) else Color.White,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
        TextButton(onClick = onClose, contentPadding = PaddingValues(4.dp)) {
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
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(28.dp),
          ) { Text("◀") }
          Spacer(Modifier.width(6.dp))
          FilledTonalButton(
            onClick = { if (idx < totalStops - 1) onNavigateStop(idx + 1) },
            enabled = idx < totalStops - 1,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(28.dp),
          ) { Text("▶") }
        }
      }
    }
  }
}

private fun isIcyStop(stop: RouteWeatherStop): Boolean {
  val code = stop.weather.weatherCode
  val temp = stop.weather.temperatureC
  val precip = stop.weather.precipitationMm ?: 0.0
  return code in setOf(56, 57, 66, 67, 71, 73, 75, 77, 85, 86) || (temp != null && temp <= 2.0 && precip > 0.0)
}

private fun segmentComposeColor(severity: Severity, isDarkTheme: Boolean): Color = when (severity) {
  Severity.GOOD -> if (isDarkTheme) Color(0xFF43A047) else Color(0xFF2E7D32)
  Severity.CAUTION -> if (isDarkTheme) Color(0xFFFBC02D) else Color(0xFFF9A825)
  Severity.BAD -> if (isDarkTheme) Color(0xFFEF5350) else Color(0xFFC62828)
}

private fun lonToWorldX(lon: Double, zoom: Double): Double {
  val n = 2.0.pow(zoom) * TILE_PX
  return ((lon + 180.0) / 360.0) * n
}

private fun latToMercY(lat: Double): Double {
  val rad = Math.toRadians(lat.coerceIn(-85.05, 85.05))
  return (1.0 - asinh(tan(rad)) / PI) / 2.0
}

private fun latToWorldY(lat: Double, zoom: Double): Double {
  val n = 2.0.pow(zoom) * TILE_PX
  return latToMercY(lat) * n
}

private fun worldXToLon(x: Double, zoom: Double): Double {
  val n = 2.0.pow(zoom) * TILE_PX
  return (x / n) * 360.0 - 180.0
}

private fun worldYToLat(y: Double, zoom: Double): Double {
  val n = 2.0.pow(zoom) * TILE_PX
  val t = PI * (1.0 - 2.0 * (y / n))
  return Math.toDegrees(atan(sinh(t)))
}

private suspend fun loadTileBitmap(
  httpClient: OkHttpClient,
  cacheSubdir: String,
  key: String,
  url: String,
): ImageBitmap? = withContext(Dispatchers.IO) {
  val dir = File(DesktopAppInfo.tileCacheDir(), cacheSubdir).apply { mkdirs() }
  val cacheFile = File(dir, "${key.replace("/", "_")}.png")
  if (cacheFile.exists() && cacheFile.length() > 0L) {
    runCatching {
      return@withContext Image.makeFromEncoded(cacheFile.readBytes()).toComposeImageBitmap()
    }
  }
  runCatching {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", DesktopAppInfo.USER_AGENT)
      .build()
    httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return@withContext null
      val bytes = resp.body?.bytes() ?: return@withContext null
      if (bytes.isEmpty()) return@withContext null
      cacheFile.writeBytes(bytes)
      Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }
  }.getOrNull()
}

private suspend fun fetchRainViewerFrame(httpClient: OkHttpClient): Pair<String, String>? = withContext(Dispatchers.IO) {
  runCatching {
    val req = Request.Builder()
      .url("https://api.rainviewer.com/public/weather-maps.json")
      .header("User-Agent", DesktopAppInfo.USER_AGENT)
      .build()
    httpClient.newCall(req).execute().use { resp ->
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
