package org.btcmap.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import org.btcmap.i18n.Strings
import org.btcmap.ui.map.BusinessType
import org.btcmap.ui.map.toggleChoice

@Composable
internal fun NearbySetup(session: NearbySession, starter: NearbyStarter) {
    val strings = Strings.current()
    LaunchedEffect(session) { session.resume(starter) }
    if (session.needsDisclosure && session.enabled) {
        AlertDialog(
            onDismissRequest = session::disable,
            icon = { MaterialSymbol("notifications_active", null, size = 32.sp) },
            title = { Text(strings["nearby_title"]) },
            text = { Text(strings["nearby_disclosure"], Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                Button(onClick = { session.start(starter) }) { Text(strings["nearby_continue"]) }
            },
            dismissButton = {
                TextButton(onClick = session::disable) { Text(strings["nearby_decline"]) }
            },
        )
    }
}

internal fun NearbySession.summary(strings: Strings) = when {
    failed -> strings["nearby_paused"]
    !enabled -> strings["nearby_off"]
    running -> strings.format("nearby_active", options.radius)
    else -> strings["nearby_wait"]
}

@Composable
internal fun NearbySettings(session: NearbySession, starter: NearbyStarter, signedIn: Boolean, close: () -> Unit) {
    val strings = Strings.current()
    val options = session.options
    var chooseTypes by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(16.dp).widthIn(max = 500.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(strings["nearby_title"], Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = close) { MaterialSymbol("close", strings["close"]) }
                }
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            AlertSwitch(strings["nearby_enable"], session.enabled) {
                                if (it) session.start(starter) else session.disable()
                            }
                            Text(strings["nearby_privacy"], style = MaterialTheme.typography.bodySmall)
                            if (session.failed) {
                                TextButton(onClick = starter::openSettings) { Text(strings["nearby_open_settings"]) }
                                TextButton(onClick = { session.start(starter) }) { Text(strings["nearby_retry"]) }
                            }
                        }
                    }
                    Text(strings["nearby_radius"], style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (radius in alertRadii) {
                            FilterChip(
                                selected = options.radius == radius,
                                onClick = { session.configure(options.copy(radius = radius)) },
                                label = { Text(if (radius == 1000) "1 km" else "$radius m") },
                            )
                        }
                    }
                    OutlinedButton(onClick = { chooseTypes = true }, modifier = Modifier.fillMaxWidth()) {
                        MaterialSymbol("category", null, size = 20.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(if (options.types.isEmpty()) strings["nearby_all"] else options.types.joinToString { it.label(strings) })
                    }
                    AlertSwitch(strings["filter_recent"], options.recent) { session.configure(options.copy(recent = it)) }
                    AlertSwitch(strings["filter_saved"], options.saved, signedIn || options.saved) {
                        session.configure(options.copy(saved = it, discovery = false))
                    }
                    if (!signedIn) Text(strings["nearby_signin"], style = MaterialTheme.typography.bodySmall)
                    AlertSwitch(strings["nearby_discover"], options.discovery) {
                        session.configure(options.copy(discovery = it, saved = false))
                    }
                    HorizontalDivider()
                    AlertSwitch(strings["nearby_walk"], options.walking) { session.configure(options.copy(walking = it)) }
                    AlertSwitch(strings["nearby_quiet"], options.quiet) { session.configure(options.copy(quiet = it)) }
                    AlertSwitch(strings["nearby_holiday"], options.until != null, session.enabled) {
                        session.configure(options.copy(until = if (it) (Clock.System.now() + 1.days).epochSeconds else null))
                    }
                    Text(strings["nearby_repeats"], color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (chooseTypes) {
        AlertDialog(
            onDismissRequest = { chooseTypes = false },
            title = { Text(strings["filter_types"]) },
            text = {
                FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(options.types.isEmpty(), { session.configure(options.copy(types = emptySet())) },
                        label = { Text(strings["nearby_all"]) })
                    for (type in BusinessType.entries) {
                        FilterChip(type in options.types, { session.configure(options.copy(types = options.types.toggleChoice(type))) },
                            label = { Text(type.label(strings)) })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseTypes = false }) { Text(strings["close"]) } },
        )
    }
}

@Composable
private fun AlertSwitch(label: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
