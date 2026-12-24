@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.core.ui.components.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.ui.components.items.CuteListItemDefaults
import com.sosauce.cinnamon.core.utils.displayPhone
import com.sosauce.cinnamon.features.phone.domain.SimChoice
import com.sosauce.cinnamon.features.phone.domain.SimPickerState

/**
 * Asks which SIM to call with, when there are multiple SIMs and no default one.
 */
@Composable
fun SimPickerDialog(
    state: SimPickerState,
    onPickSim: (SimChoice) -> Unit,
    onDismissRequest: () -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.widthIn(max = 320.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.call_with), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 8.dp))
                Text(displayPhone(state.number), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, bottom = 9.dp))
                state.sims.fastForEachIndexed { index, sim ->
                    Surface(shape = CuteListItemDefaults.getItemShape(index, state.sims.size),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onPickSim(sim) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.sim_card_filled), null,
                                Modifier.size(20.dp), tint = if (sim.color == 0) MaterialTheme.colorScheme.primary else Color(sim.color))
                            Text(sim.label.ifBlank { stringResource(R.string.unknown) },
                                style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}
