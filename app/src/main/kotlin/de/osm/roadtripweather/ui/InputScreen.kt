package de.osm.roadtripweather.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.osm.roadtripweather.domain.AppLanguage
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

private data class RoutePreset(
  val labelDe: String,
  val labelEn: String,
  val origin: String,
  val destination: String,
) {
  fun label(language: AppLanguage): String =
    if (language == AppLanguage.DE) labelDe else labelEn
}

private val GERMAN_PRESETS = listOf(
  RoutePreset("Berlin → München", "Berlin → Munich", "Berlin", "München"),
  RoutePreset("Hamburg → Köln", "Hamburg → Cologne", "Hamburg", "Köln"),
  RoutePreset("Frankfurt → Dresden", "Frankfurt → Dresden", "Frankfurt am Main", "Dresden"),
  RoutePreset("Stuttgart → Rostock", "Stuttgart → Rostock", "Stuttgart", "Rostock"),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InputScreen(
  uiState: RoadTripUiState,
  onLanguageChanged: (AppLanguage) -> Unit,
  onOriginChanged: (String) -> Unit,
  onDestinationChanged: (String) -> Unit,
  onSwapLocations: () -> Unit,
  onApplyPreset: (String, String) -> Unit,
  onDateSelected: (LocalDate) -> Unit,
  onTimeSelected: (LocalTime) -> Unit,
  onResetDepartureNow: () -> Unit,
  onSampleCountChanged: (Int) -> Unit,
  onToggleGoogleRouting: (Boolean) -> Unit,
  onGoogleApiKeyChanged: (String) -> Unit,
  onDismissError: () -> Unit,
  onPlanTrip: () -> Unit,
) {
  val strings = uiState.strings
  val lang = uiState.language
  var showDateDialog by rememberSaveable { mutableStateOf(false) }
  var showTimeDialog by rememberSaveable { mutableStateOf(false) }
  var showApiKeyPlain by rememberSaveable { mutableStateOf(false) }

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
          LanguageTogglePill(
            currentLanguage = lang,
            onSelectLanguage = onLanguageChanged,
            modifier = Modifier.padding(end = 10.dp),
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
        .padding(innerPadding)
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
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

      // 1. Origin & Destination Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.sectionRoute,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            TextButton(
              onClick = onSwapLocations,
              enabled = !uiState.isLoading,
            ) {
              Text(strings.swapButton)
            }
          }

          OutlinedTextField(
            value = uiState.originInput,
            onValueChange = onOriginChanged,
            label = { Text(strings.originLabel) },
            placeholder = { Text(strings.originPlaceholder) },
            singleLine = true,
            enabled = !uiState.isLoading,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = uiState.destinationInput,
            onValueChange = onDestinationChanged,
            label = { Text(strings.destinationLabel) },
            placeholder = { Text(strings.destinationPlaceholder) },
            singleLine = true,
            enabled = !uiState.isLoading,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
          )

          Text(
            text = strings.quickSelectLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GERMAN_PRESETS.forEach { preset ->
              AssistChip(
                onClick = { onApplyPreset(preset.origin, preset.destination) },
                enabled = !uiState.isLoading,
                label = { Text(preset.label(lang)) },
              )
            }
          }
        }
      }

      // 2. Departure Date & Time Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.sectionDeparture,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            TextButton(
              onClick = onResetDepartureNow,
              enabled = !uiState.isLoading,
            ) {
              Text(strings.nowButton)
            }
          }

          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { showDateDialog = true },
              enabled = !uiState.isLoading,
            ) {
              Text("${strings.dateButtonPrefix}${FormattingUtils.formatDate(uiState.departureDate, lang)}")
            }

            OutlinedButton(
              onClick = { showTimeDialog = true },
              enabled = !uiState.isLoading,
            ) {
              Text("${strings.timeButtonPrefix}${FormattingUtils.formatTime(uiState.departureTime)}${strings.timeSuffix}")
            }
          }

          Text(
            text = strings.forecastHorizonHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // 3. Sampling & Optional Google Routing Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = strings.sectionSamplingAndRouting,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = strings.sampleCountLabel,
              style = MaterialTheme.typography.bodyMedium,
            )
            Text(
              text = "${uiState.sampleCount}",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }

          Slider(
            value = uiState.sampleCount.toFloat(),
            onValueChange = { onSampleCountChanged(it.roundToInt()) },
            valueRange = 5f..25f,
            steps = 19,
            enabled = !uiState.isLoading,
          )

          HorizontalDivider()

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings.googleRoutingTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Text(
                text = strings.googleRoutingSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.useGoogleRouting,
              onCheckedChange = onToggleGoogleRouting,
              enabled = !uiState.isLoading,
            )
          }

          AnimatedVisibility(visible = uiState.useGoogleRouting) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedTextField(
                value = uiState.googleApiKey,
                onValueChange = onGoogleApiKeyChanged,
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
      }

      // Submit Button & Live Progress Stage
      Button(
        onClick = onPlanTrip,
        enabled = !uiState.isLoading,
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp),
      ) {
        if (uiState.isLoading) {
          CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(12.dp))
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
