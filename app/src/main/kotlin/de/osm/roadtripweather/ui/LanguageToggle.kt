package de.osm.roadtripweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.osm.roadtripweather.domain.AppLanguage

@Composable
fun LanguageTogglePill(
  currentLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  modifier: Modifier = Modifier,
) {
  val outerShape = RoundedCornerShape(20.dp)
  Row(
    modifier = modifier
      .clip(outerShape)
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, outerShape)
      .background(MaterialTheme.colorScheme.surfaceContainerHighest)
      .padding(2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AppLanguage.entries.forEach { lang ->
      val selected = lang == currentLanguage
      val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
      val fg = if (selected) {
        MaterialTheme.colorScheme.onPrimary
      } else {
        MaterialTheme.colorScheme.onSurfaceVariant
      }

      Text(
        text = lang.toggleLabel,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = fg,
        modifier = Modifier
          .clip(RoundedCornerShape(18.dp))
          .background(bg)
          .clickable { onSelectLanguage(lang) }
          .padding(horizontal = 9.dp, vertical = 4.dp),
      )
    }
  }
}
