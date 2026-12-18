package de.osm.roadtripweather.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.osm.roadtripweather.data.DeviceLocationProvider
import de.osm.roadtripweather.domain.AddressSuggestion
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.EuropeanPlacesCatalog
import de.osm.roadtripweather.domain.LatLon
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

private data class RoutePreset(
  val labelDe: String,
  val labelEn: String,
  val originAddress: String,
  val destinationAddress: String,
) {
  fun label(language: AppLanguage): String =
    if (language == AppLanguage.DE) labelDe else labelEn
}

private val ADDRESS_PRESETS = listOf(
  RoutePreset(
    labelDe = "Paris → Amsterdam",
    labelEn = "Paris → Amsterdam",
    originAddress = "Champ de Mars 5, 75007 Paris",
    destinationAddress = "Dam, 1012 JS Amsterdam",
  ),
  RoutePreset(
    labelDe = "Berlin → Prag",
    labelEn = "Berlin → Prague",
    originAddress = "Pariser Platz 1, 10117 Berlin",
    destinationAddress = "Staroměstské náměstí, 110 00 Praha",
  ),
  RoutePreset(
    labelDe = "München → Mailand",
    labelEn = "Munich → Milan",
    originAddress = "Marienplatz 1, 80331 München",
    destinationAddress = "Piazza del Duomo, 20122 Milano",
  ),
  RoutePreset(
    labelDe = "London → Edinburgh",
    labelEn = "London → Edinburgh",
    originAddress = "10 Downing Street, London",
    destinationAddress = "Edinburgh Castle, Edinburgh",
  ),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InputScreen(
  uiState: RoadTripUiState,
  isDarkTheme: Boolean,
  onOpenSettings: () -> Unit,
  onOriginChanged: (String) -> Unit,
  onSelectOriginSuggestion: (AddressSuggestion) -> Unit,
  onClearOriginSuggestions: () -> Unit,
  onDestinationChanged: (String) -> Unit,
  onSelectDestinationSuggestion: (AddressSuggestion) -> Unit,
  onClearDestinationSuggestions: () -> Unit,
  onStartLocatingOrigin: () -> Unit,
  onMarkInitialLocationAttempted: () -> Unit,
  onCurrentLocationResolved: (LatLon?) -> Unit,
  onSwapLocations: () -> Unit,
  onApplyPreset: (EuropeanPlacesCatalog.DynamicCityPreset) -> Unit,
  onDateSelected: (LocalDate) -> Unit,
  onTimeSelected: (LocalTime) -> Unit,
  onResetDepartureNow: () -> Unit,
  onSampleCountChanged: (Int) -> Unit,
  onToggleGoogleRouting: (Boolean) -> Unit,
  onGoogleApiKeyChanged: (String) -> Unit,
  onDismissError: () -> Unit,
  onPlanTrip: () -> Unit,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val strings = uiState.strings
  val lang = uiState.language

  var showDateDialog by rememberSaveable { mutableStateOf(false) }
  var showTimeDialog by rememberSaveable { mutableStateOf(false) }
  var showApiKeyPlain by rememberSaveable { mutableStateOf(false) }
  var activeSection by rememberSaveable { mutableIntStateOf(1) }

  val routeAccent = if (isDarkTheme) Color(0xFF87CFF9) else Color(0xFF00506E)
  val routeBg = if (isDarkTheme) Color(0xFF12222D) else Color(0xFFEDF6FA)
  val timeAccent = if (isDarkTheme) Color(0xFFC3B5FF) else Color(0xFF4A3F7A)
  val timeBg = if (isDarkTheme) Color(0xFF1D1A2E) else Color(0xFFF3F0FA)
  val samplesAccent = if (isDarkTheme) Color(0xFF7AD9B6) else Color(0xFF1E6B52)
  val samplesBg = if (isDarkTheme) Color(0xFF122620) else Color(0xFFECF7F3)
  val neutralBorder = if (isDarkTheme) Color(0xFF2B3642) else Color(0xFFDCE4EC)

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { grants ->
    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (granted) {
      onStartLocatingOrigin()
      coroutineScope.launch {
        val fix = DeviceLocationProvider.getCurrentLatLon(context)
        onCurrentLocationResolved(fix)
      }
    } else {
      onCurrentLocationResolved(null)
    }
  }

  fun requestCurrentLocation() {
    if (DeviceLocationProvider.hasLocationPermission(context)) {
      onStartLocatingOrigin()
      coroutineScope.launch {
        val fix = DeviceLocationProvider.getCurrentLatLon(context)
        onCurrentLocationResolved(fix)
      }
    } else {
      permissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    }
  }

  // Default Start to Current Location automatically on initial app launch
  LaunchedEffect(uiState.initialLocationAttempted) {
    if (!uiState.initialLocationAttempted) {
      onMarkInitialLocationAttempted()
      requestCurrentLocation()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = strings.appTitle,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = strings.appSubtitle,
              style = MaterialTheme.typography.labelMedium,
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
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
          Button(
            onClick = onPlanTrip,
            enabled = !uiState.isLoading,
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp),
          ) {
            if (uiState.isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = uiState.planningStage?.message(lang) ?: strings.calculatingFallback,
                style = MaterialTheme.typography.titleSmall,
              )
            } else {
              Text(
                text = strings.calculateButton,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Error Banner
      AnimatedVisibility(visible = uiState.errorMessage != null) {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Text(
              text = strings.errorTitle,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = uiState.errorMessage.orEmpty(),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End,
            ) {
              TextButton(onClick = onDismissError) {
                Text(strings.close)
              }
            }
          }
        }
      }

      // 1. Start & End Addresses Tonal Card (Ocean Teal)
      TonalSectionCard(
        sectionNumber = 1,
        accentColor = routeAccent,
        containerColor = routeBg,
        neutralBorder = neutralBorder,
        isActive = activeSection == 1,
        onClick = { activeSection = 1 },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionNumberTitle(
            number = "1",
            title = if (lang == AppLanguage.DE) "Route" else "Route",
            accentColor = routeAccent,
            isDarkTheme = isDarkTheme,
          )
          FilledTonalButton(
            onClick = {
              activeSection = 1
              requestCurrentLocation()
            },
            enabled = !uiState.isLoading && !uiState.isLocatingOrigin,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp),
          ) {
            Text(strings.useCurrentLocationButton, style = MaterialTheme.typography.labelSmall)
          }
        }

          if (uiState.isLocatingOrigin) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
              )
              Text(
                text = strings.locatingCurrentAddress,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          } else if (uiState.locationHintMessage != null && uiState.originInput.isBlank()) {
            Text(
              text = uiState.locationHintMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Origin & Destination Fields with Swap Button on the right side
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              // Start Address Field + Live OSM Suggestions
              Column {
                OutlinedTextField(
                  value = uiState.originInput,
                  onValueChange = {
                    activeSection = 1
                    onOriginChanged(it)
                  },
                  label = { Text(strings.originLabel) },
                  placeholder = { Text(strings.originPlaceholder) },
                  singleLine = true,
                  enabled = !uiState.isLoading,
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                  modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) activeSection = 1 },
                )
                AddressSuggestionList(
                  suggestions = uiState.originSuggestions,
                  onSelect = onSelectOriginSuggestion,
                  onDismiss = onClearOriginSuggestions,
                )
              }

              // Destination Address Field + Live OSM Suggestions
              Column {
                OutlinedTextField(
                  value = uiState.destinationInput,
                  onValueChange = {
                    activeSection = 1
                    onDestinationChanged(it)
                  },
                  label = { Text(strings.destinationLabel) },
                  placeholder = { Text(strings.destinationPlaceholder) },
                  singleLine = true,
                  enabled = !uiState.isLoading,
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                  modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) activeSection = 1 },
                )
                AddressSuggestionList(
                  suggestions = uiState.destinationSuggestions,
                  onSelect = onSelectDestinationSuggestion,
                  onDismiss = onClearDestinationSuggestions,
                )
              }
            }

            FilledTonalButton(
              onClick = onSwapLocations,
              enabled = !uiState.isLoading,
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier
                .width(48.dp)
                .height(96.dp),
            ) {
              Text(
                text = "⇅",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            uiState.dynamicPresets.forEach { preset ->
              AssistChip(
                onClick = {
                  activeSection = 1
                  onApplyPreset(preset)
                },
                enabled = !uiState.isLoading,
                label = { Text(preset.label()) },
              )
            }
          }
      }

      // 2. Departure Date & Time Tonal Card (Indigo)
      TonalSectionCard(
        sectionNumber = 2,
        accentColor = timeAccent,
        containerColor = timeBg,
        neutralBorder = neutralBorder,
        isActive = activeSection == 2,
        onClick = { activeSection = 2 },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionNumberTitle(
            number = "2",
            title = if (lang == AppLanguage.DE) "Abfahrt" else "Departure",
            accentColor = timeAccent,
            isDarkTheme = isDarkTheme,
          )
          FilledTonalButton(
            onClick = {
              activeSection = 2
              onResetDepartureNow()
            },
            enabled = !uiState.isLoading,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp),
          ) {
            Text(strings.nowButton, style = MaterialTheme.typography.labelSmall)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              activeSection = 2
              showDateDialog = true
            },
            enabled = !uiState.isLoading,
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = FormattingUtils.formatDate(uiState.departureDate, lang),
              maxLines = 1,
            )
          }

          OutlinedButton(
            onClick = {
              activeSection = 2
              showTimeDialog = true
            },
            enabled = !uiState.isLoading,
            modifier = Modifier.weight(0.75f),
          ) {
            Text(
              text = "${FormattingUtils.formatTime(uiState.departureTime)}${strings.timeSuffix}",
              maxLines = 1,
            )
          }
        }
      }

      // 3. Sampling & Routing Tonal Card (Forest)
      TonalSectionCard(
        sectionNumber = 3,
        accentColor = samplesAccent,
        containerColor = samplesBg,
        neutralBorder = neutralBorder,
        isActive = activeSection == 3,
        onClick = { activeSection = 3 },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionNumberTitle(
            number = "3",
            title = if (lang == AppLanguage.DE) "Messpunkte" else "Checkpoints",
            accentColor = samplesAccent,
            isDarkTheme = isDarkTheme,
          )
          Text(
            text = "${uiState.sampleCount}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = samplesAccent,
          )
        }

        Slider(
          value = uiState.sampleCount.toFloat(),
          onValueChange = {
            activeSection = 3
            onSampleCountChanged(it.roundToInt())
          },
          valueRange = 5f..40f,
          steps = 34,
          enabled = !uiState.isLoading,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (lang == AppLanguage.DE) "Routing" else "Routing",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(
              onClick = {
                activeSection = 3
                onToggleGoogleRouting(false)
              },
              enabled = !uiState.isLoading,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
              modifier = Modifier.height(32.dp),
              colors = if (!uiState.useGoogleRouting) {
                androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                  containerColor = samplesAccent,
                  contentColor = if (isDarkTheme) Color(0xFF0A2018) else Color.White,
                )
              } else {
                androidx.compose.material3.ButtonDefaults.filledTonalButtonColors()
              },
            ) {
              Text("OSRM", style = MaterialTheme.typography.labelSmall)
            }
            FilledTonalButton(
              onClick = {
                activeSection = 3
                onToggleGoogleRouting(true)
              },
              enabled = !uiState.isLoading,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
              modifier = Modifier.height(32.dp),
              colors = if (uiState.useGoogleRouting) {
                androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                  containerColor = samplesAccent,
                  contentColor = if (isDarkTheme) Color(0xFF0A2018) else Color.White,
                )
              } else {
                androidx.compose.material3.ButtonDefaults.filledTonalButtonColors()
              },
            ) {
              Text("Google", style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        AnimatedVisibility(visible = uiState.useGoogleRouting) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = uiState.googleApiKey,
              onValueChange = {
                activeSection = 3
                onGoogleApiKeyChanged(it)
              },
              label = { Text(strings.googleApiKeyLabel) },
              placeholder = { Text("AIza...") },
              singleLine = true,
              enabled = !uiState.isLoading,
              visualTransformation = if (showApiKeyPlain) {
                VisualTransformation.None
              } else {
                PasswordVisualTransformation()
              },
              trailingIcon = {
                TextButton(onClick = { showApiKeyPlain = !showApiKeyPlain }) {
                  Text(if (showApiKeyPlain) strings.hideKey else strings.showKey)
                }
              },
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              text = strings.googleKeyLocalHint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Text(
        text = strings.dataSourcesFooter,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
      )
    }
  }

  // Date Picker Modal
  if (showDateDialog) {
    val initialMillis = uiState.departureDate
      .atStartOfDay(ZoneOffset.UTC)
      .toInstant()
      .toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
      onDismissRequest = { showDateDialog = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
              onDateSelected(picked)
            }
            showDateDialog = false
          }
        ) {
          Text(strings.confirm)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDateDialog = false }) {
          Text(strings.cancel)
        }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  // Time Picker Modal
  if (showTimeDialog) {
    val timePickerState = rememberTimePickerState(
      initialHour = uiState.departureTime.hour,
      initialMinute = uiState.departureTime.minute,
      is24Hour = true,
    )

    AlertDialog(
      onDismissRequest = { showTimeDialog = false },
      title = { Text(strings.pickDepartureTimeTitle) },
      text = {
        TimePicker(state = timePickerState)
      },
      confirmButton = {
        FilledTonalButton(
          onClick = {
            onTimeSelected(LocalTime.of(timePickerState.hour, timePickerState.minute))
            showTimeDialog = false
          }
        ) {
          Text(strings.confirm)
        }
      },
      dismissButton = {
        TextButton(onClick = { showTimeDialog = false }) {
          Text(strings.cancel)
        }
      },
    )
  }
}

@Composable
private fun AddressSuggestionList(
  suggestions: List<AddressSuggestion>,
  onSelect: (AddressSuggestion) -> Unit,
  onDismiss: () -> Unit,
) {
  if (suggestions.isEmpty()) return

  Surface(
    tonalElevation = 3.dp,
    shadowElevation = 3.dp,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 4.dp),
  ) {
    Column {
      suggestions.forEachIndexed { idx, item ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect(item) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.primaryText,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (item.secondaryText.isNotBlank()) {
              Text(
                text = item.secondaryText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          if (idx == 0) {
            TextButton(onClick = onDismiss) {
              Text("✕")
            }
          }
        }
        if (idx < suggestions.lastIndex) {
          HorizontalDivider()
        }
      }
    }
  }
}

@Composable
private fun TonalSectionCard(
  sectionNumber: Int,
  accentColor: Color,
  containerColor: Color,
  neutralBorder: Color,
  isActive: Boolean,
  onClick: () -> Unit,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(
      width = if (isActive) 1.6.dp else 1.dp,
      color = if (isActive) accentColor else neutralBorder,
    ),
    shadowElevation = if (isActive) 3.dp else 0.dp,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
  ) {
    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
      Box(
        modifier = Modifier
          .width(if (isActive) 5.dp else 4.dp)
          .fillMaxHeight()
          .background(accentColor),
      )
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        content()
      }
    }
  }
}

@Composable
private fun SectionNumberTitle(
  number: String,
  title: String,
  accentColor: Color,
  isDarkTheme: Boolean,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      modifier = Modifier
        .size(22.dp)
        .clip(CircleShape)
        .background(accentColor),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = number,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (isDarkTheme) Color(0xFF0A1218) else Color.White,
      )
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = accentColor,
    )
  }
}
