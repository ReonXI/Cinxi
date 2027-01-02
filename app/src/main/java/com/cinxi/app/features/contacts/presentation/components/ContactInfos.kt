@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.contacts.presentation.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.rememberCoroutineScope
import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.ui.components.dialogs.BlockUnblockDialog
import com.cinxi.app.core.ui.components.items.CuteListItem
import com.cinxi.app.core.ui.components.items.CuteListItemDefaults
import com.cinxi.app.core.ui.components.text.HeaderText
import com.cinxi.app.core.utils.formateEventDate
import com.cinxi.app.core.utils.safeStartActivity
import com.cinxi.app.features.contacts.presentation.ContactDetailsAction
import com.cinxi.app.features.contacts.presentation.ContactDetailsState
import com.cinxi.app.features.phone.domain.CallTrigger
import com.sosauce.nekobites.animations.bouncySpec

@Composable
fun ContactInfos(
    waOnly: Set<String>,
    personal: Boolean = false, former: List<String> = emptyList(),
    keptNumbers: List<com.cinxi.app.features.contacts.domain.ContactPhone>? = null,
    state: ContactDetailsState,
    onHandleContactDetailsAction: (ContactDetailsAction) -> Unit,
    onNavigate: (Screen) -> Unit
) {

    val resources = LocalResources.current
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val copyValue: (String, Int) -> Unit = { value, toastRes ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(value, value)))
            Toast.makeText(context, toastRes, Toast.LENGTH_SHORT).show()
        }
    }
    val uriHandler = LocalUriHandler.current
    var expanded by remember(state.contact.id) { mutableStateOf(false) }
    val active = keptNumbers ?: state.contact.phoneNumbers
    val history = former.distinct().filter { old -> active.none { it.number == old } }
    val formerLabel = stringResource(R.string.ci8_former)
    val phones = if (personal || expanded) active + history.map {
        com.cinxi.app.features.contacts.domain.ContactPhone(it,0,false,customLabel = formerLabel)
    } else active
    val hasInfo =
        phones.isNotEmpty() || history.isNotEmpty() || state.details.emails.isNotEmpty() || state.details.addresses.isNotEmpty()
    val emailOffset = phones.count()
    val addressOffset = emailOffset + state.details.emails.count()
    val infoItemCount = addressOffset + state.details.addresses.count()
    val eventOffset = state.details.websites.count()
    val noteOffset = eventOffset + state.details.events.count()
    val aboutItemCount = noteOffset + if (state.details.note?.isNotEmpty() == true) 1 else 0

    var valueToUnblock by remember { mutableStateOf<String?>(null) }

    valueToUnblock?.let { value ->
        BlockUnblockDialog(
            displayName = value,
            isBlocked = true,
            onDismissRequest = { valueToUnblock = null },
            onConfirm = {
                onHandleContactDetailsAction(ContactDetailsAction.Unblock(value))
                valueToUnblock = null
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (hasInfo) {
            Column {
                HeaderText(stringResource(R.string.contact_info))
                phones.forEachIndexed { index, number ->
                    val only = number.number in waOnly
                    val code = com.cinxi.app.features.incall.serviceDial(number.number)
                    val service = code.service
                    val available = !only && keptNumbers == null && !personal && index < active.size
                    val region = if (number.isBlocked) null else com.cinxi.app.core.utils.numberDisplay(number.number)
                        .country(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                    CuteListItem(
                        splitTrailing = region != null || (service && available),
                        onClick = if (!available || (service && number.isBlocked)) null else if (service &&
                            (code.incomplete || !number.number.trim().endsWith('#'))) ({
                            onNavigate(Screen.Dialer(number.number))
                        }) else ({
                            onHandleContactDetailsAction(
                                ContactDetailsAction.CallNumber(
                                    number.number, if(service) CallTrigger.EXPLICIT else CallTrigger.IMPLICIT
                                )
                            )
                        }),
                        onLongClick = {
                            if (service && available) onNavigate(Screen.Dialer(number.number))
                            else copyValue(com.cinxi.app.core.utils.contactClipboard(number.number), R.string.number_copied)
                        },
                        shape = CuteListItemDefaults.getItemShape(index, infoItemCount),
                        backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                        leadingContent = {
                            InfoLeadingIcon(icon = if (service) R.drawable.dialpad else R.drawable.phone, visible = service || index == 0)
                        },
                        trailingContent = {
                            if (available && !number.isBlocked) com.cinxi.app.features.contacts.presentation.NumberSim(
                                number.number, compact=true, showLabel=true, assignedOnly=!service)
                            if (region != null) Text(region,Modifier.widthIn(max = 112.dp).padding(horizontal = 10.dp),
                                style = MaterialTheme.typography.labelSmall,maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            AnimatedVisibility(
                                visible = number.isBlocked,
                                enter = scaleIn(bouncySpec()),
                                exit = scaleOut(bouncySpec())
                            ) {
                                IconButton(
                                    onClick = { valueToUnblock = number.number },
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.block),
                                        contentDescription = null
                                    )
                                }
                            }
                        }
                    ) {
                        Text(
                            text = com.cinxi.app.core.utils.displayPhone(number.number),
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                        // A custom carrier name is display metadata, never a SIM assignment.
                        val custom = number.customLabel.orEmpty().trim()
                        val carrier = com.cinxi.app.core.utils.serviceTag(custom) in setOf("orange","ooredoo") ||
                            custom.lowercase() in setOf("tt","tunisie telecom","tunisie télécom","اتصالات تونس")
                        val privateLine = custom == com.cinxi.app.core.book.PrivateBook.LOCAL
                        if (carrier && number.isDefault && !service && available && !privateLine) {
                            Text(stringResource(R.string.string_default), style = MaterialTheme.typography.bodyMediumEmphasized,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (only || !available || privateLine || (!carrier && (!service ||
                            (number.type == ContactsContract.CommonDataKinds.Phone.TYPE_CUSTOM && custom.isNotBlank()))))
                        InfoTypeLabel(
                            typeLabel = if (only) stringResource(R.string.wa_only75) else ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                                resources,
                                number.type,
                                if (number.customLabel == com.cinxi.app.core.book.PrivateBook.LOCAL) stringResource(R.string.ci10_local) else number.customLabel ?: stringResource(R.string.custom_label)
                            ),
                            isDefault = !service && !only && !personal && number.isDefault
                        )
                    }
                }
                if (!personal && history.isNotEmpty()) androidx.compose.material3.TextButton(
                    onClick = { expanded = !expanded }
                ) {
                    Text(if (expanded) stringResource(R.string.less73) else stringResource(R.string.more73,history.size))
                }
                state.details.emails.forEachIndexed { index, email ->
                    CuteListItem(
                        onLongClick = { copyValue(email.email, R.string.copied_to_clipboard) },
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
                                .apply {
                                    putExtra(Intent.EXTRA_EMAIL, email.email)
                                }
                            context.safeStartActivity(
                                intent = intent,
                                errorMessage = resources.getString(R.string.no_email_app_found)
                            )

                        },
                        shape = CuteListItemDefaults.getItemShape(
                            emailOffset + index,
                            infoItemCount
                        ),
                        backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                        leadingContent = {
                            InfoLeadingIcon(icon = R.drawable.email, visible = index == 0)
                        },
                        trailingContent = {
                            AnimatedVisibility(
                                visible = email.isBlocked,
                                enter = scaleIn(bouncySpec()),
                                exit = scaleOut(bouncySpec())
                            ) {
                                IconButton(
                                    onClick = { valueToUnblock = email.email },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.padding(end = 5.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.block),
                                        contentDescription = null
                                    )
                                }
                            }
                        }
                    ) {
                        Text(
                            text = email.email,
                            maxLines = 1,
                            modifier = Modifier
                                .basicMarquee()
                        )
                        InfoTypeLabel(
                            typeLabel = ContactsContract.CommonDataKinds.Email.getTypeLabel(
                                resources,
                                email.type,
                                email.customLabel ?: stringResource(R.string.custom_label)
                            ),
                            isDefault = !personal && email.isDefault
                        )
                    }
                }
                state.details.addresses.forEachIndexed { index, address ->
                    CuteListItem(
                        onLongClick = { copyValue(address.address, R.string.copied_to_clipboard) },
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                "geo:0,0?q=${address.address}".toUri()
                            )
                                .apply {
                                    setClassName(
                                        "com.google.android.apps.maps",
                                        "com.google.android.maps.MapsActivity"
                                    )
                                }
                            context.safeStartActivity(
                                intent = intent,
                                errorMessage = resources.getString(R.string.google_maps_not_found)
                            )
                        },
                        shape = CuteListItemDefaults.getItemShape(
                            addressOffset + index,
                            infoItemCount
                        ),
                        backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                        leadingContent = {
                            InfoLeadingIcon(icon = R.drawable.address, visible = index == 0)
                        }
                    ) {
                        Text(address.address)
                        InfoTypeLabel(
                            typeLabel = ContactsContract.CommonDataKinds.StructuredPostal.getTypeLabel(
                                resources,
                                address.type,
                                stringResource(R.string.custom_label)
                            ),
                            isDefault = !personal && address.isDefault
                        )
                    }
                }
            }
        }
        if (aboutItemCount > 0) Column {
            HeaderText(stringResource(R.string.ci10_about))
            state.details.websites.forEachIndexed { index, website ->
                CuteListItem(
                    onLongClick = { copyValue(website, R.string.copied_to_clipboard) },
                    onClick = {
                        try {
                            val formattedWebsite = if (!website.startsWith("https://")) {
                                "https://$website"
                            } else website
                            uriHandler.openUri(formattedWebsite)
                        } catch (_: IllegalArgumentException) {
                            Toast.makeText(context, R.string.couldnt_open_website, Toast.LENGTH_SHORT)
                                .show()
                        }
                    },
                    shape = CuteListItemDefaults.getItemShape(index, aboutItemCount),
                    backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                    leadingContent = {
                        InfoLeadingIcon(icon = R.drawable.website, visible = index == 0)
                    }
                ) { Text(website) }
            }
            state.details.events.forEachIndexed { index, event ->
                CuteListItem(
                    onClick = null,
                    shape = CuteListItemDefaults.getItemShape(
                        eventOffset + index,
                        aboutItemCount
                    ),
                    backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                    leadingContent = {
                        InfoLeadingIcon(icon = R.drawable.event, visible = index == 0)
                    }
                ) {
                    Text(event.date.formateEventDate())
                    Text(
                        text = ContactsContract.CommonDataKinds.Event.getTypeLabel(
                            resources,
                            event.type,
                            stringResource(R.string.custom_label)
                        ).toString(),
                        style = MaterialTheme.typography.bodyMediumEmphasized.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
            state.details.note?.let { note ->
                CuteListItem(
                    onClick = null,
                    onLongClick = { copyValue(note, R.string.copied_to_clipboard) },
                    shape = CuteListItemDefaults.getItemShape(noteOffset, aboutItemCount),
                    backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.note),
                            contentDescription = null,
                            modifier = Modifier.padding(start = 10.dp)
                        )
                    }
                ) { Text(note) }
            }

        }
    }
}

@Composable
private fun InfoLeadingIcon(
    @DrawableRes icon: Int,
    visible: Boolean
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = Modifier
            .padding(start = 10.dp)
            .alpha(if (visible) 1f else 0f)
    )
}

@Composable
private fun InfoTypeLabel(
    typeLabel: CharSequence,
    isDefault: Boolean
) {
    Text(
        text = buildString {
            append(typeLabel)
            if (isDefault) {
                append(" · ")
                append(stringResource(R.string.string_default))
            }
        },
        style = MaterialTheme.typography.bodyMediumEmphasized.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

@Composable
internal fun ContactRingtone(state: ContactDetailsState, onHandleContactDetailsAction: (ContactDetailsAction) -> Unit) {
    val ringtonePicker = rememberLauncherForActivityResult(PickRingtone()) { picked ->
        picked?.let { onHandleContactDetailsAction(ContactDetailsAction.SetRingtone(it.uri)) }
    }

    com.cinxi.app.features.contacts.presentation.ContactOption(R.drawable.ringtone, R.string.ringtone,
        state.details.ringtoneName ?: stringResource(R.string.default_ringtone)) {
        try { ringtonePicker.launch(state.details.ringtone) }
        catch (_: ActivityNotFoundException) {
            onHandleContactDetailsAction(ContactDetailsAction.RingtonePickerUnavailable)
        }
    }
}
