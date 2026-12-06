package de.osm.roadtripweather.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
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
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.TripWeatherPlan
import de.osm.roadtripweather.domain.WeatherClassifier

// Prototype exact colors
private val ColorGoodGreen = Color(0xFF2E7D32)
private val ColorCautionYellow = Color(0xFFF9A825)
private val ColorBadRed = Color(0xFFC62828)
private val RowBgBad = Color(0xFFFFEBEE)
private val RowBgCaution = Color(0xFFFFFDE7)
private val RowBgGood = Color(0xFFFFFFFF)
private val TableInkDark = Color(0xFF1C1B1F)
private val TableInkSecondary = Color(0xFF455A64)

// Fixed column widths for scrollable timeline table
private val ColArrivalWidth = 158.dp
private val ColDistWidth = 86.dp
private val ColCoordsWidth = 136.dp
private val ColConditionWidth = 192.dp
private val ColTempWidth = 78.dp
private val ColWindWidth = 92.dp
private val ColPrecipWidth = 98.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
  plan: TripWeatherPlan,
  language: AppLanguage,
  selectedStopIndex: Int?,
  onLanguageChanged: (AppLanguage) -> Unit,
  onSelectStop: (Int?) -> Unit,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)

  val strings = AppStrings.forLanguage(language)
  var recenterTrigger by remember { mutableIntStateOf(0) }
  val tableListState = rememberLazyListState()

  LaunchedEffect(selectedStopIndex) {
    if (selectedStopIndex != null && selectedStopIndex in plan.stops.indices) {
      tableListState.animateScrollToItem(selectedStopIndex)
    }
  }

  val goodCount = plan.stops.count { it.weather.severity == Severity.GOOD }
  val cautionCount = plan.stops.count { it.weather.severity == Severity.CAUTION }
  val badCount = plan.stops.count { it.weather.severity == Severity.BAD }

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
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${FormattingUtils.formatKm(plan.route.totalDistanceKm, language)} • ${strings.approxPrefix} ${FormattingUtils.formatDuration(plan.route.totalDurationSeconds, language)} • ${plan.route.providerLabel}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          LanguageTogglePill(
            currentLanguage = language,
            onSelectLanguage = onLanguageChanged,
            modifier = Modifier.padding(end = 8.dp),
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
          color = Color(0xFFFFF3E0),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = strings.outOfRangeBanner(
              outOfRangeCount = plan.outOfRangeCount,
              totalStops = plan.stops.size,
              missingLabel = WeatherClassifier.missingDataLabel(language),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFFE65100),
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
          selectedStopIndex = selectedStopIndex,
          recenterTrigger = recenterTrigger,
          onSelectStop = onSelectStop,
          modifier = Modifier.fillMaxSize(),
        )

        // Severity legend & count overlay (top-left)
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color.White.copy(alpha = 0.93f),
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
            )
            LegendItem(
              color = ColorCautionYellow,
              label = "${Severity.CAUTION.label(language)} ($cautionCount)",
            )
            LegendItem(
              color = ColorBadRed,
              label = "${Severity.BAD.label(language)} ($badCount)",
            )
          }
        }

        // Recenter whole route button (top-right)
        FilledTonalButton(
          onClick = {
            onSelectStop(null)
            recenterTrigger++
          },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(8.dp)
            .height(34.dp),
        ) {
          Text(
            text = strings.wholeRouteButton,
            style = MaterialTheme.typography.labelSmall,
          )
        }

        // OSM Attribution badge (bottom-right)
        Surface(
          shape = RoundedCornerShape(topStart = 6.dp),
          color = Color.White.copy(alpha = 0.85f),
          modifier = Modifier.align(Alignment.BottomEnd),
        ) {
          Text(
            text = "© OpenStreetMap",
            style = MaterialTheme.typography.labelSmall,
            color = TableInkSecondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      HorizontalDivider(thickness = 1.5.dp)

      // TIMELINE TABLE SECTION: 40% of screen height
      val horizontalScroll = rememberScrollState()
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(0.4f)
          .background(Color(0xFFF7F8FA))
          .horizontalScroll(horizontalScroll),
      ) {
        TimelineHeaderRow(strings = strings)
        HorizontalDivider(color = Color(0xFFCFD8DC))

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
              isSelected = stop.point.index == selectedStopIndex,
              onClick = {
                val nextSelection =
                  if (selectedStopIndex == stop.point.index) null else stop.point.index
                onSelectStop(nextSelection)
              },
            )
            HorizontalDivider(color = Color(0xFFE0E0E0), thickness = 0.6.dp)
          }
        }
      }
    }
  }
}

@Composable
private fun LegendItem(color: Color, label: String) {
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
      color = TableInkDark,
      fontWeight = FontWeight.Medium,
    )
  }
}

@Composable
private fun TimelineHeaderRow(strings: AppStrings) {
  Row(
    modifier = Modifier
      .background(Color(0xFFECEFF1))
      .padding(vertical = 8.dp, horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    HeaderCell(strings.colArrival, ColArrivalWidth)
    HeaderCell(strings.colDistance, ColDistWidth)
    HeaderCell(strings.colCoordinates, ColCoordsWidth)
    HeaderCell(strings.colCondition, ColConditionWidth)
    HeaderCell(strings.colTemp, ColTempWidth)
    HeaderCell(strings.colWind, ColWindWidth)
    HeaderCell(strings.colPrecip, ColPrecipWidth)
  }
}

@Composable
private fun HeaderCell(text: String, width: Dp) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    fontWeight = FontWeight.Bold,
    color = TableInkDark,
    modifier = Modifier
      .width(width)
      .padding(end = 8.dp),
  )
}

@Composable
private fun TimelineStopRow(
  stop: RouteWeatherStop,
  language: AppLanguage,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val bgColor = when (stop.weather.severity) {
    Severity.BAD -> RowBgBad
    Severity.CAUTION -> RowBgCaution
    Severity.GOOD -> RowBgGood
  }

  val severityDotColor = when (stop.weather.severity) {
    Severity.BAD -> ColorBadRed
    Severity.CAUTION -> ColorCautionYellow
    Severity.GOOD -> ColorGoodGreen
  }

  val rowModifier = Modifier
    .background(bgColor)
    .then(
      if (isSelected) {
        Modifier.border(2.dp, Color(0xFF1565C0))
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
        color = TableInkSecondary,
      )
      Text(
        text = FormattingUtils.formatTableArrival(stop.point.arrivalTime, language),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = TableInkDark,
      )
    }

    // 2. Distance km
    DataCell(
      text = FormattingUtils.formatKm(stop.point.distanceKm, language),
      width = ColDistWidth,
      bold = true,
    )

    // 3. Coordinates
    DataCell(
      text = stop.point.location.formatLatLon(4),
      width = ColCoordsWidth,
      secondary = true,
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
          color = TableInkDark,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stop.weather.severity.label(language),
          style = MaterialTheme.typography.labelSmall,
          color = TableInkSecondary,
        )
      }
    }

    // 5. Temp
    DataCell(
      text = FormattingUtils.formatTemperature(stop.weather.temperatureC, language),
      width = ColTempWidth,
    )

    // 6. Wind
    DataCell(
      text = FormattingUtils.formatWind(stop.weather.windSpeedKmh, language),
      width = ColWindWidth,
    )

    // 7. Precipitation
    DataCell(
      text = FormattingUtils.formatPrecipitation(stop.weather.precipitationMm, language),
      width = ColPrecipWidth,
    )
  }
}

@Composable
private fun DataCell(
  text: String,
  width: Dp,
  bold: Boolean = false,
  secondary: Boolean = false,
) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
    color = if (secondary) TableInkSecondary else TableInkDark,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier
      .width(width)
      .padding(end = 8.dp),
  )
}
