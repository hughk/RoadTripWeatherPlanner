package de.osm.roadtripweather.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.AppStrings
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.LanguageMode
import de.osm.roadtripweather.domain.RoadType
import de.osm.roadtripweather.domain.ThemeMode

private val SettingsGearIcon: ImageVector by lazy {
  ImageVector.Builder(
    name = "SettingsGear",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
  ).apply {
    path(
      fill = SolidColor(Color.Black),
      pathFillType = PathFillType.NonZero,
    ) {
      moveTo(19.14f, 12.94f)
      curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
      curveTo(19.2f, 11.68f, 19.18f, 11.36f, 19.13f, 11.06f)
      lineTo(21.16f, 9.48f)
      curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f)
      lineTo(19.36f, 5.55f)
      curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f)
      lineTo(16.38f, 6.29f)
      curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f)
      lineTo(14.4f, 2.81f)
      curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f)
      horizontalLineTo(10.08f)
      curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f)
      lineTo(9.25f, 5.35f)
      curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
      lineTo(5.24f, 5.33f)
      curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f)
      lineTo(2.74f, 8.87f)
      curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
      lineTo(4.89f, 11.06f)
      curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
      curveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f)
      lineTo(2.84f, 14.52f)
      curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
      lineTo(4.64f, 18.45f)
      curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
      lineTo(7.62f, 17.71f)
      curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
      lineTo(9.6f, 21.19f)
      curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
      horizontalLineTo(13.92f)
      curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f)
      lineTo(14.75f, 18.65f)
      curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f)
      lineTo(18.76f, 18.67f)
      curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f)
      lineTo(21.27f, 15.13f)
      curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f)
      lineTo(19.14f, 12.94f)
      close()
      moveTo(12f, 15.6f)
      curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
      curveTo(8.4f, 10.02f, 10.02f, 8.4f, 12f, 8.4f)
      curveTo(13.98f, 8.4f, 15.6f, 10.02f, 15.6f, 12f)
      curveTo(15.6f, 13.98f, 13.98f, 15.6f, 12f, 15.6f)
      close()
    }
  }.build()
}

@Composable
fun SettingsActionButton(
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  IconButton(onClick = onClick, modifier = modifier) {
    Icon(
      imageVector = SettingsGearIcon,
      contentDescription = contentDescription,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  languageMode: LanguageMode,
  themeMode: ThemeMode,
  distanceUnitMode: DistanceUnitMode,
  roadTypes: List<RoadType>,
  strings: AppStrings,
  onSelectLanguageMode: (LanguageMode) -> Unit,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onSelectDistanceUnitMode: (DistanceUnitMode) -> Unit,
  onRoadTypeNameChange: (String, String) -> Unit,
  onRoadTypeAverageSpeedChange: (String, Double) -> Unit,
  onRoadTypeMinSpeedChange: (String, Double) -> Unit,
  onAddRoadType: () -> Unit,
  onRemoveRoadType: (String) -> Unit,
  onResetRoadTypes: () -> Unit,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)

  val systemResolvedLang = AppLanguage.fromSystemDefault()
  val systemLangHint = if (systemResolvedLang == AppLanguage.DE) "Deutsch" else "English"
  val systemUnitHint = when (DistanceUnitMode.fromLocale()) {
    DistanceUnit.KM -> "km"
    DistanceUnit.MILES -> "mi"
  }

  Scaffold(
    topBar = {
      TopAppBar(
        navigationIcon = {
          TextButton(onClick = onNavigateBack) {
            Text(
              text = "←",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
          }
        },
        title = {
          Text(
            text = strings.settingsTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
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
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Appearance / Theme Section
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = strings.settingsAppearanceSection,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = strings.settingsAppearanceSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
          )

          ThemeOptionRow(
            label = strings.themeSystemLabel,
            selected = themeMode == ThemeMode.SYSTEM,
            onClick = { onSelectThemeMode(ThemeMode.SYSTEM) },
          )
          HorizontalDivider()
          ThemeOptionRow(
            label = strings.themeLightLabel,
            selected = themeMode == ThemeMode.LIGHT,
            onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
          )
          HorizontalDivider()
          ThemeOptionRow(
            label = strings.themeDarkLabel,
            selected = themeMode == ThemeMode.DARK,
            onClick = { onSelectThemeMode(ThemeMode.DARK) },
          )
        }
      }

      // Language Section
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = strings.settingsLanguageSection,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = strings.settingsLanguageSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
          )

          ThemeOptionRow(
            label = "${strings.langSystemLabel} ($systemLangHint)",
            selected = languageMode == LanguageMode.SYSTEM,
            onClick = { onSelectLanguageMode(LanguageMode.SYSTEM) },
          )
          HorizontalDivider()
          ThemeOptionRow(
            label = strings.langEnglishLabel,
            selected = languageMode == LanguageMode.EN,
            onClick = { onSelectLanguageMode(LanguageMode.EN) },
          )
          HorizontalDivider()
          ThemeOptionRow(
            label = strings.langGermanLabel,
            selected = languageMode == LanguageMode.DE,
            onClick = { onSelectLanguageMode(LanguageMode.DE) },
          )
        }
      }

      // Distance Units Section
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = strings.settingsDistanceSection,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = strings.settingsDistanceSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
          )

          ThemeOptionRow(
            label = "${strings.distSystemLabel} ($systemUnitHint)",
            selected = distanceUnitMode == DistanceUnitMode.SYSTEM,
            onClick = { onSelectDistanceUnitMode(DistanceUnitMode.SYSTEM) },
          )
          HorizontalDivider()
          ThemeOptionRow(
            label = strings.distKmLabel,
            selected = distanceUnitMode == DistanceUnitMode.KM,
            onClick = { onSelectDistanceUnitMode(DistanceUnitMode.KM) },
          )
          HorizontalDivider()
          ThemeOptionRow(
            label = strings.distMilesLabel,
            selected = distanceUnitMode == DistanceUnitMode.MILES,
            onClick = { onSelectDistanceUnitMode(DistanceUnitMode.MILES) },
          )
        }
      }

      // Road Types & Speeds Section
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = strings.settingsRoadTypesSection,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = strings.settingsRoadTypesSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
          )

          roadTypes.forEachIndexed { index, roadType ->
            if (index > 0) HorizontalDivider()
            RoadTypeEditorRow(
              roadType = roadType,
              strings = strings,
              onNameChange = { onRoadTypeNameChange(roadType.id, it) },
              onAverageSpeedChange = { onRoadTypeAverageSpeedChange(roadType.id, it) },
              onMinSpeedChange = { onRoadTypeMinSpeedChange(roadType.id, it) },
              onRemove = { onRemoveRoadType(roadType.id) },
            )
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            TextButton(onClick = onAddRoadType) {
              Text(text = "+ ${strings.addRoadTypeButton}")
            }
            TextButton(onClick = onResetRoadTypes) {
              Text(text = strings.resetRoadTypesButton)
            }
          }
        }
      }

      // About Section
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = strings.settingsAboutSection,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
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

@Composable
private fun ThemeOptionRow(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(
      selected = selected,
      onClick = onClick,
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
    )
  }
}

@Composable
private fun RoadTypeEditorRow(
  roadType: RoadType,
  strings: AppStrings,
  onNameChange: (String) -> Unit,
  onAverageSpeedChange: (Double) -> Unit,
  onMinSpeedChange: (Double) -> Unit,
  onRemove: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = roadType.nameEn,
        onValueChange = onNameChange,
        label = { Text(strings.roadTypeNameLabel) },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onRemove) {
        Text(
          text = "✕",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = formatSpeed(roadType.averageSpeedKmh),
        onValueChange = { value -> value.toDoubleOrNull()?.let(onAverageSpeedChange) },
        label = { Text(strings.roadTypeAvgSpeedLabel) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f),
      )
      OutlinedTextField(
        value = formatSpeed(roadType.minSpeedKmh),
        onValueChange = { value -> value.toDoubleOrNull()?.let(onMinSpeedChange) },
        label = { Text(strings.roadTypeMinSpeedLabel) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f),
      )
    }
  }
}

/** Renders a speed without a trailing `.0` (110.0 → "110"). */
private fun formatSpeed(speedKmh: Double): String =
  if (speedKmh % 1.0 == 0.0) speedKmh.toLong().toString() else speedKmh.toString()
