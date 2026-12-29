package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar

import com.sosauce.cinnamon.settings.SimNames
import com.sosauce.cinnamon.core.telephony.message.chooseMessageSim
import com.sosauce.cinnamon.features.phone.domain.CuteSimCard
import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import com.sosauce.cinnamon.core.datastore.*
import com.sosauce.cinnamon.core.repository.SimsRepository
import com.sosauce.cinnamon.core.utils.*
import com.sosauce.cinnamon.features.messaging.domain.Participant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

internal object LineTypes {
    @Volatile private var table: Map<String,List<String>>? = null
    fun fixed(c: Context,number: String): Boolean {
        val key = PrivateBook.numberKey(number)
        if (!key.startsWith("+") || key.length !in 7..16) return false
        val rules = table ?: c.resources.openRawResource(R.raw.line_types).bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }.associateBy { it.first() }
        }.also { table = it }
        for (len in 1..3) {
            val row = rules[key.substring(1,len+1)] ?: continue
            val national = key.drop(len+1)
            return Regex(row[1]).matches(national) && !Regex(row[2]).matches(national)
        }
        return false
    }
}

private fun options(c: Context, person: Participant): List<String> {
    val choices = mutableListOf<String>()
    fun allowed(s: String) = !PrivateBook.isRestricted(c,s) && !LineTypes.fixed(c,s) && !ContactPrivacyLookup.blocked(c,s)
    val owner = person.contactId
    if (owner == null) {
        val former = c.contentResolver.query(PrivateBook.data,arrayOf("_id"),
            "historic=1 AND match_key=?",arrayOf(PrivateBook.numberKey(person.rawNumber)),null)?.use { it.moveToFirst() } == true
        return listOf(person.rawNumber).filter { !former && allowed(it) }
    }
    c.contentResolver.query(PrivateBook.phones,arrayOf("data1","data2","data3"),
        "contact_id=?",arrayOf(owner.toString()),"is_primary DESC,_id ASC")?.use { cursor ->
        while (cursor.moveToNext()) {
            val n = cursor.getString(0) ?: continue
            if (cursor.getInt(1) in setOf(Phone.TYPE_WORK, Phone.TYPE_COMPANY_MAIN, Phone.TYPE_FAX_HOME,
                    Phone.TYPE_FAX_WORK,Phone.TYPE_OTHER_FAX,Phone.TYPE_PAGER)) continue
            if (cursor.getString(2).orEmpty().trim().lowercase() in setOf("fixe","fixed","office","bureau","landline","fax","work","ثابت","مكتب")) continue
            if (allowed(n)) choices.add(n)
        }
    }
    return choices.distinctBy { PrivateBook.numberKey(it) }
}

@Composable
internal fun RecipientPicker(person: Participant, dismiss: () -> Unit, send: (String,Int?) -> Unit) {
    val c = LocalContext.current
    val repository = koinInject<SimsRepository>()
    val prefs = koinInject<UserPreferences>()

    val numbers by produceState<List<String>?>(null,person) {
        value = withContext(Dispatchers.IO) { try { options(c,person) } catch (_: SecurityException) { emptyList() } }
    }
    val sims by produceState<List<com.sosauce.cinnamon.features.phone.domain.CuteSimCard>?>(null) {
        value = withContext(Dispatchers.IO) { repository.messageCards() }
    }
    var selected by remember(person) { mutableIntStateOf(0) }
    val address = numbers?.getOrNull(selected)
    val choice by produceState<Pair<String,Int?>?>(null,address,sims) {
        val number = address ?: return@produceState
        val cards = sims ?: return@produceState
        val id = withContext(Dispatchers.IO) {
            try {
                val settings = c.dataStore.data.first()
                val prefix = dialKey(number) + "|"
                val saved = settings[PreferencesKeys.NUMBER_ACCOUNTS].orEmpty()
                    .firstOrNull { it.startsWith(prefix) }?.substringAfterLast('|')
                val phone = settings[PreferencesKeys.DEFAULT_PHONE_HANDLE_ID]
                    ?.takeUnless { it.isBlank() || it == "ask_every_time" }
                val handle = saved ?: phone ?: prefs.getDefaultPhoneHandle().first()?.id
                val sub = handle?.let { repository.accountIdToSubId()[it] }
                chooseMessageSim(cards.map { it.subId }.toSet(),saved!=null,sub,
                    settings[PreferencesKeys.DEFAULT_MESSAGES_SIM],if (phone != null && sub == null) -1 else sub,
                    prefs.defaultMessagesSim.first())
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        }
        value = number to id
    }
    val preferred = choice?.takeIf { it.first==address }?.second
    var manual by remember(address) { mutableStateOf<Int?>(null) }
    val chosen = manual ?: preferred
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.ci9_choose)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(person.displayName,style = MaterialTheme.typography.titleMedium)
                if (numbers == null || sims == null) LinearProgressIndicator()
                if (numbers?.isEmpty() == true) Text(stringResource(R.string.ci9_fixed))
                numbers.orEmpty().forEachIndexed { index,n ->
                    TextButton(onClick = { selected = index }) {
                        RadioButton(selected == index,null)
                        Spacer(Modifier.width(8.dp))
                        Text(isolatedNumber(n))
                    }
                }
                Text(stringResource(R.string.ci9_use_sim),style = MaterialTheme.typography.labelLarge)
                if (sims?.isEmpty() == true) Text(stringResource(R.string.msg_sim_none))
                else if (choice?.first==address && chosen==null && address!=null)
                    Text(stringResource(R.string.msg_sim_choose))
                sims.orEmpty().forEach { sim ->
                    TextButton(onClick = { manual = sim.subId }) {
                        RadioButton(chosen == sim.subId,null)
                        Spacer(Modifier.width(8.dp))
                        Text(SimNames.label(c,sim.subId,sim.name))
                    }
                }
            }
        },
        confirmButton = { Button(enabled = address != null && chosen != null && sims.orEmpty().any { it.subId==chosen }, onClick = { address?.let { send(it,chosen) } }) {
            Text(stringResource(R.string.ci9_confirm))
        } }, dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(android.R.string.cancel)) } })
}

private fun SimsRepository.messageCards(): List<CuteSimCard> = try {
    fetchSims().filter { it.subId in 0 until Int.MAX_VALUE }
} catch (_: RuntimeException) { emptyList() }

// Recheck after recipient, spelling and cost dialogs, before clearing the composer.
// A replacement applies to this send only. Never rewrite a contact's preference.
@Composable
internal fun MessageSimCheck(requested: Int?, dismiss: () -> Unit, confirmed: (Int) -> Unit) {
    val repository = koinInject<SimsRepository>()
    val prefs = koinInject<UserPreferences>()
    var candidate by remember(requested) { mutableStateOf(requested) }
    var alternatives by remember { mutableStateOf<List<CuteSimCard>?>(null) }
    val submit by rememberUpdatedState(confirmed)
    LaunchedEffect(candidate) {
        val (id,cards) = withContext(Dispatchers.IO) {
            val sim = candidate ?: try { prefs.defaultMessagesSim.first() }
                catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            sim to repository.messageCards()
        }
        if (id!=null && cards.any { it.subId==id }) submit(id)
        else alternatives=cards
    }
    val cards = alternatives ?: return
    AlertDialog(onDismissRequest=dismiss,title={ Text(stringResource(R.string.ci9_use_sim)) },
        text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if(cards.isEmpty()) R.string.msg_sim_none else R.string.msg_sim_choose))
                cards.forEach { sim ->
                    TextButton(onClick={ alternatives=null; candidate=sim.subId }) { Text(sim.name) }
                }
            }
        },confirmButton={ TextButton(onClick=dismiss) { Text(stringResource(android.R.string.cancel)) } })
}
