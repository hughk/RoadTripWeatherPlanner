package de.osm.roadtripweather.desktop

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.osm.roadtripweather.data.RoadTripApiClient
import de.osm.roadtripweather.data.RoadTripPlannerRepository
import de.osm.roadtripweather.domain.AddressSuggestion
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.LanguageMode
import de.osm.roadtripweather.domain.PlanningStage
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.RoutingMode
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.ThemeMode
import de.osm.roadtripweather.domain.TripWeatherPlan
import de.osm.roadtripweather.ui.FormattingUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private data class DesktopPreset(
  val label: String,
  val start: String,
  val end: String,
)

private val EUROPEAN_PRESETS = listOf(
  DesktopPreset("Paris → Amsterdam", "Rue du Champ de Mars 5, Paris", "Dam Square, Amsterdam"),
  DesktopPreset("Berlin → Prague", "Alexanderplatz 1, Berlin", "Old Town Square, Prague"),
  DesktopPreset("Munich → Milan", "Marienplatz 1, 80331 München", "Piazza del Duomo, Milano"),
  DesktopPreset("London → Edinburgh", "Trafalgar Square, London", "Princes Street, Edinburgh"),
)

@Composable
fun DesktopWorkspace(
  settings: DesktopSettings,
  isDarkTheme: Boolean,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  onUpdateSettings: (DesktopSettings) -> Unit,
  registerShortcutHandlers: (onCalc: () -> Unit, onStep: (Int) -> Boolean, onEsc: () -> Unit, onOpenSettings: () -> Unit) -> Unit,
) {
  val strings = AppStrings.forLanguage(language)
  val scope = rememberCoroutineScope()

  val httpClient = remember {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .build()
  }
  val repository = remember {
    RoadTripPlannerRepository(
      apiClient = RoadTripApiClient(httpClient),
    )
  }

  val defaultOrigin = "Rue du Champ de Mars 5, Paris"
  var originText by remember { mutableStateOf(defaultOrigin) }
  var originEditedByUser by remember { mutableStateOf(false) }
  var destinationText by remember {
    mutableStateOf(DesktopSettingsStore.loadLastDestination() ?: "Dam Square, Amsterdam")
  }
  var preOrigin by remember { mutableStateOf<GeocodedPlace?>(null) }
  var preDestination by remember { mutableStateOf<GeocodedPlace?>(null) }
  var originSuggestions by remember { mutableStateOf<List<AddressSuggestion>>(emptyList()) }
  var destSuggestions by remember { mutableStateOf<List<AddressSuggestion>>(emptyList()) }
  var originJob by remember { mutableStateOf<Job?>(null) }
  var destJob by remember { mutableStateOf<Job?>(null) }

  var departureDate by remember { mutableStateOf(LocalDate.now()) }
  var departureTimeText by remember {
    mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
  }
  var departureDateText by remember {
    mutableStateOf(LocalDate.now().toString())
  }
  var sampleCount by remember { mutableIntStateOf(12) }
  var routingMode by remember { mutableStateOf(RoutingMode.OSRM) }
  var googleApiKey by remember { mutableStateOf(DesktopSettingsStore.loadGoogleApiKey()) }

  var isLoading by remember { mutableStateOf(false) }
  var stage by remember { mutableStateOf<PlanningStage?>(null) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var plan by remember { mutableStateOf<TripWeatherPlan?>(null) }
  var selectedStopIndex by remember { mutableStateOf<Int?>(null) }
  var showSettings by remember { mutableStateOf(false) }

  val listState = rememberLazyListState()

  fun calculate() {
    if (isLoading) return
    val parsedDate = runCatching { LocalDate.parse(departureDateText.trim()) }.getOrNull()
    if (parsedDate == null) {
      errorMsg = if (language == AppLanguage.DE) {
        "Ungültiges Datum (Format: JJJJ-MM-TT)."
      } else {
        "Invalid date format (expected YYYY-MM-DD)."
      }
      return
    }
    val parsedTime = runCatching { LocalTime.parse(departureTimeText.trim()) }.getOrNull()
    if (parsedTime == null) {
      errorMsg = if (language == AppLanguage.DE) {
        "Ungültige Uhrzeit (Format: SS:MM)."
      } else {
        "Invalid time format (expected HH:MM)."
      }
      return
    }
    departureDate = parsedDate
    val zdt = ZonedDateTime.of(parsedDate, parsedTime, ZoneId.systemDefault())

    scope.launch {
      isLoading = true
      errorMsg = null
      runCatching {
        var effectiveDestText = destinationText
        var effectivePreDest = preDestination
        if (effectivePreDest == null && (effectiveDestText.contains("http://", ignoreCase = true) ||
            effectiveDestText.contains("https://", ignoreCase = true) ||
            effectiveDestText.trimStart().startsWith("geo:", ignoreCase = true))
        ) {
          val decoded = repository.resolveSharedDestination(effectiveDestText, language = language)
          if (decoded != null) {
            effectiveDestText = decoded.inputText
            effectivePreDest = decoded.resolvedPlace
            destinationText = decoded.inputText
            preDestination = decoded.resolvedPlace
          }
        }
        DesktopSettingsStore.saveLastDestination(effectiveDestText)
        repository.buildTripWeatherPlan(
          originInput = originText,
          destinationInput = effectiveDestText,
          preResolvedOrigin = preOrigin,
          preResolvedDestination = effectivePreDest,
          departureTime = zdt,
          sampleCount = sampleCount,
          routingMode = routingMode,
          googleApiKey = googleApiKey,
          language = language,
          onStageChanged = { stage = it },
        )
      }.onSuccess { result ->
        plan = result
        selectedStopIndex = null
      }.onFailure { err ->
        errorMsg = err.message ?: err::class.simpleName ?: "Unknown error"
      }
      isLoading = false
      stage = null
    }
  }

  LaunchedEffect(Unit) {
    val approxLoc = DesktopLocationProvider.fetchApproximateLocation(httpClient)
    if (approxLoc != null && !originEditedByUser && originText == defaultOrigin) {
      runCatching {
        val place = repository.reverseGeocodeCurrentLocation(approxLoc, language)
        if (!originEditedByUser && originText == defaultOrigin) {
          originText = place.displayName
          preOrigin = place
        }
      }
    }
  }

  LaunchedEffect(selectedStopIndex) {
    val idx = selectedStopIndex
    val stops = plan?.stops.orEmpty()
    if (idx != null && idx in stops.indices) {
      listState.animateScrollToItem(idx)
    }
  }

  registerShortcutHandlers(
    { calculate() },
    { delta ->
      val stops = plan?.stops.orEmpty()
      if (stops.isNotEmpty()) {
        val current = selectedStopIndex
        val next = when (current) {
          null -> if (delta > 0) 0 else stops.lastIndex
          else -> (current + delta).coerceIn(0, stops.lastIndex)
        }
        selectedStopIndex = next
        true
      } else {
        false
      }
    },
    {
      if (showSettings) showSettings = false else selectedStopIndex = null
    },
    { showSettings = true },
  )

  val surfaceColor = MaterialTheme.colorScheme.surface
  val borderColor = if (isDarkTheme) Color(0xFF2B3744) else Color(0xFFD8E1E8)

  Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    // Top Toolbar
    Surface(
      color = surfaceColor,
      tonalElevation = 2.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "R",
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
              )
            }
            Column {
              Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Desktop • Europe OSM & Weather (${DesktopAppInfo.APP_VERSION})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Row(
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 12.dp)
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            EUROPEAN_PRESETS.forEach { preset ->
              OutlinedButton(
                onClick = {
                  originEditedByUser = true
                  originText = preset.start
                  destinationText = preset.end
                  preOrigin = null
                  preDestination = null
                  calculate()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
              ) {
                Text(preset.label, style = MaterialTheme.typography.labelSmall)
              }
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val activePlan = plan
            if (activePlan != null) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
              ) {
                val dist = FormattingUtils.formatKm(activePlan.route.totalDistanceKm, language, distanceUnit)
                val dur = FormattingUtils.formatDuration(activePlan.route.totalDurationSeconds, language)
                Text(
                  text = "$dist • $dur • ${activePlan.route.providerLabel}",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
            OutlinedButton(
              onClick = { showSettings = true },
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
              modifier = Modifier.height(34.dp),
            ) {
              Text("⚙️ ${strings.settingsTitle}", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
        HorizontalDivider(color = borderColor)
      }
    }

    // Split Workspace
    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
      // Left Rail (410.dp)
      Surface(
        color = surfaceColor,
        modifier = Modifier.width(410.dp).fillMaxHeight(),
      ) {
        Row(modifier = Modifier.fillMaxSize()) {
          Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // Planner Form
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = strings.sectionRoute,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  TextButton(
                    onClick = {
                      scope.launch {
                        val loc = DesktopLocationProvider.fetchApproximateLocation(httpClient) ?: return@launch
                        runCatching {
                          val resolved = repository.reverseGeocodeCurrentLocation(loc, language)
                          originEditedByUser = true
                          originText = resolved.displayName
                          preOrigin = resolved
                        }
                      }
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp),
                  ) {
                    Text(strings.useCurrentLocationButton, style = MaterialTheme.typography.labelSmall)
                  }
                  TextButton(
                    onClick = {
                      val tmp = originText
                      originEditedByUser = true
                      originText = destinationText
                      destinationText = tmp
                      val tmpPre = preOrigin
                      preOrigin = preDestination
                      preDestination = tmpPre
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp),
                  ) {
                    Text(strings.swapButton, style = MaterialTheme.typography.labelSmall)
                  }
                }
              }

              Box {
                OutlinedTextField(
                  value = originText,
                  onValueChange = { q ->
                    originEditedByUser = true
                    originText = q
                    preOrigin = null
                    originJob?.cancel()
                    if (q.trim().length >= 3) {
                      originJob = scope.launch {
                        delay(350)
                        originSuggestions = runCatching {
                          repository.searchSuggestions(q, language)
                        }.getOrDefault(emptyList())
                      }
                    } else {
                      originSuggestions = emptyList()
                    }
                  },
                  label = { Text(strings.originLabel) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                  expanded = originSuggestions.isNotEmpty(),
                  onDismissRequest = { originSuggestions = emptyList() },
                ) {
                  originSuggestions.forEach { sug ->
                    DropdownMenuItem(
                      text = {
                        Column {
                          Text(sug.primaryText, fontWeight = FontWeight.SemiBold)
                          if (sug.secondaryText.isNotBlank()) {
                            Text(sug.secondaryText, style = MaterialTheme.typography.labelSmall)
                          }
                        }
                      },
                      onClick = {
                        originEditedByUser = true
                        originText = sug.fullAddress
                        preOrigin = GeocodedPlace(
                          query = sug.fullAddress,
                          displayName = sug.primaryText,
                          location = sug.location,
                          source = "OSM Photon",
                        )
                        originSuggestions = emptyList()
                      },
                    )
                  }
                }
              }

              Box {
                OutlinedTextField(
                  value = destinationText,
                  onValueChange = { q ->
                    destinationText = q
                    preDestination = null
                    destJob?.cancel()
                    if (q.trim().length >= 3) {
                      destJob = scope.launch {
                        delay(350)
                        destSuggestions = runCatching {
                          repository.searchSuggestions(q, language)
                        }.getOrDefault(emptyList())
                      }
                    } else {
                      destSuggestions = emptyList()
                    }
                  },
                  label = { Text(strings.destinationLabel) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                  expanded = destSuggestions.isNotEmpty(),
                  onDismissRequest = { destSuggestions = emptyList() },
                ) {
                  destSuggestions.forEach { sug ->
                    DropdownMenuItem(
                      text = {
                        Column {
                          Text(sug.primaryText, fontWeight = FontWeight.SemiBold)
                          if (sug.secondaryText.isNotBlank()) {
                            Text(sug.secondaryText, style = MaterialTheme.typography.labelSmall)
                          }
                        }
                      },
                      onClick = {
                        destinationText = sug.fullAddress
                        preDestination = GeocodedPlace(
                          query = sug.fullAddress,
                          displayName = sug.primaryText,
                          location = sug.location,
                          source = "OSM Photon",
                        )
                        destSuggestions = emptyList()
                      },
                    )
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                OutlinedTextField(
                  value = departureDateText,
                  onValueChange = { departureDateText = it },
                  label = { Text("YYYY-MM-DD") },
                  singleLine = true,
                  modifier = Modifier.weight(1.3f),
                )
                OutlinedTextField(
                  value = departureTimeText,
                  onValueChange = { departureTimeText = it },
                  label = { Text("HH:mm") },
                  singleLine = true,
                  modifier = Modifier.weight(0.9f),
                )
                OutlinedButton(
                  onClick = {
                    departureDate = LocalDate.now()
                    departureDateText = departureDate.toString()
                    departureTimeText = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                  },
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                  modifier = Modifier.height(48.dp),
                ) {
                  Text(strings.nowButton, style = MaterialTheme.typography.labelMedium)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${strings.sampleCountLabel} $sampleCount",
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.weight(0.9f),
                )
                Slider(
                  value = sampleCount.toFloat(),
                  onValueChange = { sampleCount = it.roundToInt().coerceIn(5, 40) },
                  valueRange = 5f..40f,
                  modifier = Modifier.weight(1f),
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = strings.googleRoutingTitle,
                  style = MaterialTheme.typography.labelMedium,
                )
                Switch(
                  checked = routingMode == RoutingMode.GOOGLE,
                  onCheckedChange = {
                    routingMode = if (it) RoutingMode.GOOGLE else RoutingMode.OSRM
                  },
                )
              }

              if (routingMode == RoutingMode.GOOGLE) {
                OutlinedTextField(
                  value = googleApiKey,
                  onValueChange = {
                    googleApiKey = it
                    DesktopSettingsStore.saveGoogleApiKey(it)
                  },
                  label = { Text(strings.googleApiKeyLabel) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }

              if (errorMsg != null) {
                Text(
                  text = errorMsg!!,
                  color = MaterialTheme.colorScheme.error,
                  style = MaterialTheme.typography.labelSmall,
                )
              }

              Button(
                onClick = { calculate() },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().height(40.dp),
              ) {
                if (isLoading) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                  Spacer(Modifier.width(8.dp))
                  Text(stage?.message(language) ?: strings.calculatingFallback)
                } else {
                  Text("${strings.calculateButton} (Ctrl+Enter)")
                }
              }
            }

            HorizontalDivider(color = borderColor)

            // Checkpoints Table
            val stops = plan?.stops.orEmpty()
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 7.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = strings.colPlace,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "${stops.size} checkpoints",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            LazyColumn(
              state = listState,
              modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
              items(stops, key = { it.point.index }) { stop ->
                DesktopCheckpointRow(
                  stop = stop,
                  language = language,
                  distanceUnit = distanceUnit,
                  isDarkTheme = isDarkTheme,
                  isSelected = selectedStopIndex == stop.point.index,
                  onClick = { selectedStopIndex = stop.point.index },
                )
                HorizontalDivider(color = borderColor.copy(alpha = 0.6f))
              }
            }
          }
          Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(borderColor))
        }
      }

      // Right Map Pane
      DesktopMapCanvas(
        plan = plan,
        httpClient = httpClient,
        language = language,
        distanceUnit = distanceUnit,
        isDarkTheme = isDarkTheme,
        selectedStopIndex = selectedStopIndex,
        onSelectStop = { selectedStopIndex = it },
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }
  }

  if (showSettings) {
    DesktopSettingsDialog(
      settings = settings,
      language = language,
      onUpdateSettings = onUpdateSettings,
      onDismiss = { showSettings = false },
    )
  }
}

@Composable
private fun DesktopCheckpointRow(
  stop: RouteWeatherStop,
  language: AppLanguage,
  distanceUnit: DistanceUnit,
  isDarkTheme: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val bgColor = when (stop.weather.severity) {
    Severity.BAD -> if (isDarkTheme) Color(0xFF561B22) else Color(0xFFFFEBEE)
    Severity.CAUTION -> if (isDarkTheme) Color(0xFF4D3B0F) else Color(0xFFFFFDE7)
    Severity.GOOD -> if (isDarkTheme) Color(0xFF143320) else Color.White
  }
  val borderMod = if (isSelected) {
    Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary))
  } else {
    Modifier
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(bgColor)
      .then(borderMod)
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      modifier = Modifier
        .size(22.dp)
        .clip(CircleShape)
        .background(Color(stop.weather.severity.colorArgb)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "${stop.point.index + 1}",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (stop.weather.severity == Severity.CAUTION) Color(0xFF1B1B1B) else Color.White,
      )
    }

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stop.localizedPlaceName(language),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "${FormattingUtils.formatTableArrival(stop.point.arrivalTime, language)} • " +
          FormattingUtils.formatKm(stop.point.distanceKm, language, distanceUnit),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Column(horizontalAlignment = Alignment.End) {
      Text(
        text = FormattingUtils.formatTemperature(stop.weather.temperatureC, language),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = FormattingUtils.formatWind(stop.weather.windSpeedKmh, language),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun DesktopSettingsDialog(
  settings: DesktopSettings,
  language: AppLanguage,
  onUpdateSettings: (DesktopSettings) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = AppStrings.forLanguage(language)
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      modifier = Modifier.width(420.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "⚙️ ${strings.settingsTitle}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          TextButton(onClick = onDismiss) { Text("✕") }
        }

        Column {
          Text(strings.settingsAppearanceSection, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
          Spacer(Modifier.height(4.dp))
          listOf(
            ThemeMode.SYSTEM to strings.themeSystemLabel,
            ThemeMode.LIGHT to strings.themeLightLabel,
            ThemeMode.DARK to strings.themeDarkLabel,
          ).forEach { (mode, label) ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .clickable { onUpdateSettings(settings.copy(themeMode = mode)) },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = settings.themeMode == mode,
                onClick = { onUpdateSettings(settings.copy(themeMode = mode)) },
              )
              Text(label, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }

        Column {
          Text(strings.settingsLanguageSection, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
          Spacer(Modifier.height(4.dp))
          listOf(
            LanguageMode.SYSTEM to strings.langSystemLabel,
            LanguageMode.EN to strings.langEnglishLabel,
            LanguageMode.DE to strings.langGermanLabel,
          ).forEach { (mode, label) ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .clickable { onUpdateSettings(settings.copy(languageMode = mode)) },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = settings.languageMode == mode,
                onClick = { onUpdateSettings(settings.copy(languageMode = mode)) },
              )
              Text(label, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }

        Column {
          Text(strings.settingsDistanceSection, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
          Spacer(Modifier.height(4.dp))
          listOf(
            DistanceUnitMode.SYSTEM to strings.distSystemLabel,
            DistanceUnitMode.KM to strings.distKmLabel,
            DistanceUnitMode.MILES to strings.distMilesLabel,
          ).forEach { (mode, label) ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .clickable { onUpdateSettings(settings.copy(distanceUnitMode = mode)) },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = settings.distanceUnitMode == mode,
                onClick = { onUpdateSettings(settings.copy(distanceUnitMode = mode)) },
              )
              Text(label, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }

        HorizontalDivider()

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(strings.settingsAboutSection, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
          Text(
            text = strings.settingsAboutText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
