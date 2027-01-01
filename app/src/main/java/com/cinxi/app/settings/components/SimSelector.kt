package com.cinxi.app.settings.components

import android.telecom.PhoneAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.cinxi.app.R
import com.cinxi.app.features.phone.domain.CuteSimCard
import com.sosauce.nekobites.components.settings.SelectableTile

@Composable
fun SimSelector(
    simCard: CuteSimCard,
    onClick: () -> Unit,
    isDefaultSim: Boolean
) {
    SimTile(
        label = simCard.name,
        slot = simCard.slot,
        selected = isDefaultSim,
        onClick = onClick
    )
}

@Composable
fun PhoneAccountHandleSelector(
    account: PhoneAccount,
    onClick: () -> Unit,
    isDefaultHandle: Boolean
) {
    val repo = org.koin.compose.koinInject<com.cinxi.app.core.repository.SimsRepository>()
    val label = androidx.compose.runtime.produceState<String?>(null,account.accountHandle) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.displayLabel(account.accountHandle) }
    }
    SimTile(
        label = label.value ?: account.label?.toString() ?: stringResource(R.string.unknown),
        slot = androidx.compose.runtime.produceState<Int?>(null, account.accountHandle) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try { repo.subIdFor(account.accountHandle)?.let { repo.simLookup()[it]?.slot } }
                catch (_: SecurityException) { null }
            }
        }.value,
        selected = isDefaultHandle,
        onClick = onClick
    )
}

@Composable
fun AskEveryTimeSelector(
    onClick: () -> Unit,
    isSelected: Boolean
) {
    SelectableTile(
        selected = isSelected,
        onClick = onClick,
        label = stringResource(R.string.ask_every_time)
    ) {
        Icon(
            painter = painterResource(R.drawable.question_mark),
            contentDescription = null
        )
    }
}

@Composable
private fun SimTile(
    label: String,
    slot: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    SelectableTile(
        selected = selected,
        onClick = onClick,
        label = label
    ) {
        Icon(
            painter = painterResource(simIcon(slot)),
            contentDescription = null,
            tint = LocalContentColor.current
        )
    }
}

internal fun simIcon(slot: Int?) = when (slot) {
    1 -> R.drawable.ci_sim_one
    2 -> R.drawable.ci_sim_two
    else -> R.drawable.sim_card
}
