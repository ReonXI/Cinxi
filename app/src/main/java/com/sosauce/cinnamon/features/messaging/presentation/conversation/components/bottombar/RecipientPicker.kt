package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar

import com.sosauce.cinnamon.settings.SimNames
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
    val accounts by rememberPreference(PreferencesKeys.NUMBER_ACCOUNTS,emptySet<String>())
    val numbers by produceState<List<String>?>(null,person) {
        value = withContext(Dispatchers.IO) { try { options(c,person) } catch (_: SecurityException) { emptyList() } }
    }
    val sims by produceState<List<com.sosauce.cinnamon.features.phone.domain.CuteSimCard>?>(null) {
        value = withContext(Dispatchers.IO) { repository.fetchSims() }
    }
    var selected by remember(person) { mutableIntStateOf(0) }
    val address = numbers?.getOrNull(selected)
    val preferred by produceState<Int?>(null,address,accounts,sims) {
        value = withContext(Dispatchers.IO) {
            val prefix = dialKey(address.orEmpty()) + "|"
            val saved = accounts.firstOrNull { it.startsWith(prefix) }?.substringAfterLast('|')
            val handle = saved ?: runCatching { prefs.getDefaultPhoneHandle().first()?.id }.getOrNull()
            val sub = handle?.let { repository.accountIdToSubId()[it] }
            val sms = prefs.defaultMessagesSim.first()
            val active = sims.orEmpty().map { it.subId }
            sub?.takeIf { it in active } ?: sms.takeIf { it in active } ?: active.singleOrNull()
        }
    }
    var chosen by remember(address,preferred) { mutableStateOf(preferred) }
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
                if (sims?.isEmpty() == true) Text(stringResource(R.string.ci9_auto))
                sims.orEmpty().forEach { sim ->
                    TextButton(onClick = { chosen = sim.subId }) {
                        RadioButton(chosen == sim.subId,null)
                        Spacer(Modifier.width(8.dp))
                        Text(SimNames.label(c,sim.subId,sim.name))
                    }
                }
            }
        },
        confirmButton = { Button(enabled = address != null && sims != null &&
            (sims.isNullOrEmpty() || chosen != null), onClick = { address?.let { send(it,chosen) } }) {
            Text(stringResource(R.string.ci9_confirm))
        } }, dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(android.R.string.cancel)) } })
}
