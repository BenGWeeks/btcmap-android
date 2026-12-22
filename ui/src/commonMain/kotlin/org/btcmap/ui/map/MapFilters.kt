package org.btcmap.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.ui.LocalTestTagModifier
import org.btcmap.ui.MapMenuColors
import org.btcmap.ui.MapMenuLabels
import org.btcmap.ui.MaterialSymbol

/** The same independent layer choices as the standalone map's side buttons. */
@Composable
internal fun MapFilters(labels: MapMenuLabels, visible: Set<MarkerKind>, onToggle: (MarkerKind) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.padding(end = 7.dp)) {
        Row(
            modifier = Modifier.clip(CircleShape)
                .clickable(role = Role.Button) { expanded = true }
                .height(48.dp).padding(vertical = 3.dp)
                .background(MapMenuColors.highlight, CircleShape).padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            MaterialSymbol("tune", null, tint = MapMenuColors.accent, size = 20.sp)
            Text(
                labels.filters,
                modifier = Modifier.widthIn(max = 90.dp),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MapMenuColors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(
            modifier = LocalTestTagModifier.current,
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MapMenuColors.surface,
        ) {
            MarkerKind.entries.forEach { kind ->
                val (label, glyph, tag) = when (kind) {
                    MarkerKind.Merchants -> Triple(labels.places, "storefront", MARKER_FILTER_MERCHANTS_TAG)
                    MarkerKind.Events -> Triple(labels.events, "event", MARKER_FILTER_EVENTS_TAG)
                    MarkerKind.Exchanges -> Triple(labels.exchanges, "currency_exchange", MARKER_FILTER_EXCHANGES_TAG)
                    MarkerKind.Notes -> Triple(labels.notes, "sticky_note_2", MARKER_FILTER_NOTES_TAG)
                }
                val checked = kind in visible
                Row(
                    modifier = Modifier.widthIn(max = 294.dp).fillMaxWidth().testTag(tag)
                        .toggleable(checked, role = Role.Checkbox) { onToggle(kind) }
                        .padding(horizontal = 18.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MaterialSymbol(glyph, null, tint = if (checked) MapMenuColors.accent else MapMenuColors.muted)
                    Text(label, Modifier.weight(1f), color = MapMenuColors.text, fontSize = 15.sp)
                    Checkbox(checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = MapMenuColors.accent))
                }
            }
        }
    }
}
