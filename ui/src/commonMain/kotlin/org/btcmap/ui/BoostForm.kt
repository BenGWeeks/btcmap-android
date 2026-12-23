package org.btcmap.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Test tags so the instrumented tests can drive the form. */
const val BOOST_CONTINUE_TAG = "boost-continue"
const val BOOST_PLAN_TAG = "boost-plan"
const val BOOST_OPTION_TAG_PREFIX = "boost-option-"

/** One selectable boost duration and the label it shows. */
data class BoostOption(
    val key: String,
    val label: String,
)

data class BoostFormUiState(
    val description: String,
    val durationTitle: String,
    val options: List<BoostOption>,
    val continueLabel: String,
    val selectedKey: String,
    val optionsEnabled: Boolean,
    val actionsEnabled: Boolean,
)

/**
 * The boost form: the disclosure, the duration choices and the continue button.
 */
@Composable
fun BoostForm(
    state: BoostFormUiState,
    onSelect: (key: String) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = state.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
            text = state.durationTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 24.dp),
        )

        var expanded by remember(state.optionsEnabled) { mutableStateOf(false) }
        val selected = state.options.first { it.key == state.selectedKey }
        Box(modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = state.optionsEnabled,
                modifier = Modifier.fillMaxWidth().testTag(BOOST_PLAN_TAG),
            ) {
                Text(selected.label, modifier = Modifier.weight(1f))
                MaterialSymbol("arrow_drop_down", contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                state.options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = {
                            if (selected.key == option.key) MaterialSymbol("check", null)
                        },
                        onClick = {
                            expanded = false
                            onSelect(option.key)
                        },
                        modifier = Modifier.testTag(BOOST_OPTION_TAG_PREFIX + option.key),
                    )
                }
            }
        }

        Button(
            onClick = onContinue,
            enabled = state.actionsEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 16.dp)
                .testTag(BOOST_CONTINUE_TAG),
        ) {
            Text(state.continueLabel)
        }
    }
}
