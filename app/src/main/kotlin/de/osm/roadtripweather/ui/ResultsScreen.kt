package de.osm.roadtripweather.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.TripWeatherPlan
import de.osm.roadtripweather.domain.WeatherClassifier

// Severity indicator colors (prototype exact base colors + dark-mode legibility)
private val ColorGoodGreen = Color(0xFF2E7D32)
private val ColorCautionYellow = Color(0xFFF9A825)
private val ColorBadRed = Color(0xFFC62828)

// Light Mode table palette (exact prototype hexes #ffebee and #fffde7)
private val LightRowBgBad = Color(0xFFFFEBEE)
private val LightRowBgCaution = Color(0xFFFFFDE7)
private val LightRowBgGood = Color(0xFFFFFFFF)
private val LightTableHeaderBg = Color(0xFFECEFF1)
private val LightTableContainerBg = Color(0xFFF7F8FA)
private val LightTableDivider = Color(0xFFE0E0E0)
private val LightInkPrimary = Color(0xFF1C1B1F)
private val LightInkSecondary = Color(0xFF455A64)

// Dark Mode table palette (distinct severity tints with high-contrast light ink)
private val DarkRowBgBad = Color(0xFF561B22)
private val DarkRowBgCaution = Color(0xFF4D3B0F)
private val DarkRowBgGood = Color(0xFF143320)
private val DarkTableHeaderBg = Color(0xFF1D242B)
private val DarkTableContainerBg = Color(0xFF0F1417)
private val DarkTableDivider = Color(0xFF2A323B)
private val DarkInkPrimary = Color(0xFFE6ECF2)
private val DarkInkSecondary = Color(0xFFA2B0BE)

// Fixed column widths for scrollable timeline table
private val ColArrivalWidth = 88.dp
private val ColDistWidth = 82.dp
private val ColPlaceWidth = 176.dp
private val ColConditionWidth = 190.dp
private val ColTempWidth = 78.dp
private val ColWindWidth = 92.dp
private val ColPrecipWidth = 96.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
  plan: TripWeatherPlan,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  selectedStopIndex: Int?,
  onOpenSettings: () -> Unit,
  onSelectStop: (Int?) -> Unit,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)

  val strings = AppStrings.forLanguage(language)
  var recenterTrigger by remember { mutableIntStateOf(0) }
  var radarEnabled by rememberSaveable { mutableStateOf(false) }
  val tableListState = rememberLazyListState()

  LaunchedEffect(selectedStopIndex) {
    if (selectedStopIndex != null && selectedStopIndex in plan.stops.indices) {
      tableListState.animateScrollToItem(selectedStopIndex)
    }
  }

  val goodCount = plan.stops.count { it.weather.severity == Severity.GOOD }
  val cautionCount = plan.stops.count { it.weather.severity == Severity.CAUTION }
  val badCount = plan.stops.count { it.weather.severity == Severity.BAD }

  val overlayBg = if (isDarkTheme) {
    Color(0xFF1A2026).copy(alpha = 0.93f)
  } else {
    Color.White.copy(alpha = 0.93f)
  }
  val overlayInk = if (isDarkTheme) DarkInkPrimary else LightInkPrimary
  val overlaySubInk = if (isDarkTheme) DarkInkSecondary else LightInkSecondary

  Scaffold(
    topBar = {
      TopAppBar(
        navigationIcon = {
          TextButton(onClick = onNavigateBack) {
            Text(
              text = strings.backToInput,
              fontWeight = FontWeight.SemiBold,
            )
          }
        },
        title = {
          Column {
            Text(
              text = "${plan.origin.displayName} → ${plan.destination.displayName}",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${FormattingUtils.formatKm(plan.route.totalDistanceKm, language, distanceUnit)} • ${strings.approxPrefix} ${FormattingUtils.formatDuration(plan.route.totalDurationSeconds, language)} • ${plan.route.providerLabel}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          SettingsActionButton(
            contentDescription = strings.settingsContentDesc,
            onClick = onOpenSettings,
          )
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      // Optional 16-day forecast horizon warning banner
      if (plan.hasOutOfRangeForecast) {
        Surface(
          color = if (isDarkTheme) Color(0xFF3B230C) else Color(0xFFFFF3E0),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = strings.outOfRangeBanner(
              outOfRangeCount = plan.outOfRangeCount,
              totalStops = plan.stops.size,
              missingLabel = WeatherClassifier.missingDataLabel(language),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (isDarkTheme) Color(0xFFFFB74D) else Color(0xFFE65100),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }

      // MAP SECTION: 60% of screen height
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(0.6f),
      ) {
        OsmRouteMapView(
          plan = plan,
          language = language,
          distanceUnit = distanceUnit,
          isDarkTheme = isDarkTheme,
          radarEnabled = radarEnabled,
          selectedStopIndex = selectedStopIndex,
          recenterTrigger = recenterTrigger,
          onSelectStop = onSelectStop,
          modifier = Modifier.fillMaxSize(),
        )

        // Severity legend & count overlay (top-left)
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = overlayBg,
          shadowElevation = 3.dp,
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(8.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            LegendItem(
              color = ColorGoodGreen,
              label = "${Severity.GOOD.label(language)} ($goodCount)",
              textColor = overlayInk,
            )
            LegendItem(
              color = ColorCautionYellow,
              label = "${Severity.CAUTION.label(language)} ($cautionCount)",
              textColor = overlayInk,
            )
            LegendItem(
              color = ColorBadRed,
              label = "${Severity.BAD.label(language)} ($badCount)",
              textColor = overlayInk,
            )
          }
        }

        // Top-right map action buttons: Fit Route + Radar toggle (stacked to avoid overlapping legend)
        Column(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          horizontalAlignment = Alignment.End,
        ) {
          FilledTonalButton(
            onClick = {
              onSelectStop(null)
              recenterTrigger++
            },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp),
          ) {
            Text(
              text = strings.wholeRouteButton,
              style = MaterialTheme.typography.labelSmall,
            )
          }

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
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp),
          ) {
            Text(
              text = "🌧 Radar",
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }

        // OSM Attribution badge (bottom-right)
        Surface(
          shape = RoundedCornerShape(topStart = 6.dp),
          color = overlayBg,
          modifier = Modifier.align(Alignment.BottomEnd),
        ) {
          Text(
            text = "© OpenFreeMap • OpenStreetMap",
            style = MaterialTheme.typography.labelSmall,
            color = overlaySubInk,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      HorizontalDivider(thickness = 1.5.dp)

      // TIMELINE TABLE SECTION: 40% of screen height
      val horizontalScroll = rememberScrollState()
      val tableContainerBg = if (isDarkTheme) DarkTableContainerBg else LightTableContainerBg
      val dividerColor = if (isDarkTheme) DarkTableDivider else LightTableDivider

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(0.4f)
          .background(tableContainerBg)
          .horizontalScroll(horizontalScroll),
      ) {
        TimelineHeaderRow(strings = strings, isDarkTheme = isDarkTheme)
        HorizontalDivider(color = dividerColor)

        LazyColumn(
          state = tableListState,
          modifier = Modifier.fillMaxSize(),
        ) {
          items(
            items = plan.stops,
            key = { it.point.index },
          ) { stop ->
            TimelineStopRow(
              stop = stop,
              language = language,
              distanceUnit = distanceUnit,
              isDarkTheme = isDarkTheme,
              isSelected = stop.point.index == selectedStopIndex,
              onClick = {
                val nextSelection =
                  if (selectedStopIndex == stop.point.index) null else stop.point.index
                onSelectStop(nextSelection)
              },
            )
            HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
          }
        }
      }
    }
  }
}

@Composable
private fun LegendItem(
  color: Color,
  label: String,
  textColor: Color,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier = Modifier
        .size(10.dp)
        .clip(CircleShape)
        .background(color),
    )
    Spacer(modifier = Modifier.width(4.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = textColor,
      fontWeight = FontWeight.Medium,
    )
  }
}

@Composable
private fun TimelineHeaderRow(
  strings: AppStrings,
  isDarkTheme: Boolean,
) {
  val headerBg = if (isDarkTheme) DarkTableHeaderBg else LightTableHeaderBg
  val headerInk = if (isDarkTheme) DarkInkPrimary else LightInkPrimary

  Row(
    modifier = Modifier
      .background(headerBg)
      .padding(vertical = 8.dp, horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    HeaderCell(strings.colArrival, ColArrivalWidth, headerInk)
    HeaderCell(strings.colDistance, ColDistWidth, headerInk)
    HeaderCell(strings.colPlace, ColPlaceWidth, headerInk)
    HeaderCell(strings.colCondition, ColConditionWidth, headerInk)
    HeaderCell(strings.colTemp, ColTempWidth, headerInk)
    HeaderCell(strings.colWind, ColWindWidth, headerInk)
    HeaderCell(strings.colPrecip, ColPrecipWidth, headerInk)
  }
}

@Composable
private fun HeaderCell(
  text: String,
  width: Dp,
  inkColor: Color,
) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    fontWeight = FontWeight.Bold,
    color = inkColor,
    modifier = Modifier
      .width(width)
      .padding(end = 8.dp),
  )
}

@Composable
private fun TimelineStopRow(
  stop: RouteWeatherStop,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val bgColor = if (isDarkTheme) {
    when (stop.weather.severity) {
      Severity.BAD -> DarkRowBgBad
      Severity.CAUTION -> DarkRowBgCaution
      Severity.GOOD -> DarkRowBgGood
    }
  } else {
    when (stop.weather.severity) {
      Severity.BAD -> LightRowBgBad
      Severity.CAUTION -> LightRowBgCaution
      Severity.GOOD -> LightRowBgGood
    }
  }

  val primaryInk = if (isDarkTheme) DarkInkPrimary else LightInkPrimary
  val secondaryInk = if (isDarkTheme) DarkInkSecondary else LightInkSecondary
  val selectionBorderColor = if (isDarkTheme) Color(0xFF64B5F6) else Color(0xFF1565C0)

  val severityDotColor = when (stop.weather.severity) {
    Severity.BAD -> if (isDarkTheme) Color(0xFFEF5350) else ColorBadRed
    Severity.CAUTION -> ColorCautionYellow
    Severity.GOOD -> if (isDarkTheme) Color(0xFF66BB6A) else ColorGoodGreen
  }

  val rowModifier = Modifier
    .background(bgColor)
    .then(
      if (isSelected) {
        Modifier.border(2.dp, selectionBorderColor)
      } else {
        Modifier
      }
    )
    .clickable(onClick = onClick)
    .padding(vertical = 9.dp, horizontal = 10.dp)

  Row(
    modifier = rowModifier,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // 1. Arrival time
    Row(
      modifier = Modifier
        .width(ColArrivalWidth)
        .padding(end = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "#${stop.point.index + 1} ",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        color = secondaryInk,
      )
      Text(
        text = FormattingUtils.formatTableArrival(stop.point.arrivalTime, language),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = primaryInk,
      )
    }

    // 2. Distance
    DataCell(
      text = FormattingUtils.formatKm(stop.point.distanceKm, language, distanceUnit),
      width = ColDistWidth,
      inkColor = primaryInk,
      bold = true,
    )

    // 3. Place / Nearest Place Name
    DataCell(
      text = stop.localizedPlaceName(language),
      width = ColPlaceWidth,
      inkColor = if (stop.place.isApproximate) secondaryInk else primaryInk,
      bold = !stop.place.isApproximate,
    )

    // 4. Condition + Severity dot/label
    Row(
      modifier = Modifier
        .width(ColConditionWidth)
        .padding(end = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(9.dp)
          .clip(CircleShape)
          .background(severityDotColor),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Column {
        Text(
          text = stop.weather.localizedCondition(language),
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          color = primaryInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stop.weather.severity.label(language),
          style = MaterialTheme.typography.labelSmall,
          color = secondaryInk,
        )
      }
    }

    // 5. Temp
    DataCell(
      text = FormattingUtils.formatTemperature(stop.weather.temperatureC, language),
      width = ColTempWidth,
      inkColor = primaryInk,
    )

    // 6. Wind
    DataCell(
      text = FormattingUtils.formatWind(stop.weather.windSpeedKmh, language),
      width = ColWindWidth,
      inkColor = primaryInk,
    )

    // 7. Precipitation
    DataCell(
      text = FormattingUtils.formatPrecipitation(stop.weather.precipitationMm, language),
      width = ColPrecipWidth,
      inkColor = primaryInk,
    )
  }
}

@Composable
private fun DataCell(
  text: String,
  width: Dp,
  inkColor: Color,
  bold: Boolean = false,
) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
    color = inkColor,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier
      .width(width)
      .padding(end = 8.dp),
  )
}
