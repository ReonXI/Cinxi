package com.cinxi.app.features.contacts.data.backup

import com.cinxi.app.core.book.PrivateBook
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import androidx.core.net.toUri
import com.cinxi.app.R
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.readBackupDisplayName
import com.cinxi.app.features.contacts.data.repository.ContactsRepository
import com.cinxi.app.features.contacts.domain.ContactAddress
import com.cinxi.app.features.contacts.domain.ContactEmail
import com.cinxi.app.features.contacts.domain.ContactEvent
import com.cinxi.app.features.contacts.domain.ContactPhone
import com.cinxi.app.features.contacts.domain.RawContactEdit
import com.cinxi.app.features.messaging.data.backup.ImportResult
import com.cinxi.app.features.messaging.data.backup.ImportStrategy
import ezvcard.Ezvcard
import ezvcard.VCard
import ezvcard.parameter.TelephoneType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ImportableContact(
    val key: Int,
    val displayName: String,
    val detailLine: String,
    val vcard: VCard
)

/**
 * Restores contacts from a `.vcf` file picked through SAF, parsed with
 * ez-vcard. Inserts go through [ContactsRepository.createOrEditContact], the
 * same batch path the contact editor uses, on [Dispatchers.IO] with
 * per-contact progress.
 *
 * Duplicate detection is approximate: phone numbers are compared digit-wise
 * (formatting differs between providers) and emails case-insensitively.
 */
class ContactsImportRepository(
    private val context: Context,
    private val contactsRepository: ContactsRepository
) {

    suspend fun parseVcf(uri: Uri): List<ImportableContact> = withContext(Dispatchers.IO) {
        if (!PermissionUtils.hasContactsPermission(context)) {
            throw SecurityException(context.getString(R.string.backup_needs_contacts_permission))
        }
        val vcards = context.contentResolver.openInputStream(uri)?.use { stream ->
            Ezvcard.parse(stream).all()
        } ?: error(context.getString(R.string.import_empty_file))

        vcards.mapIndexed { index, vcard ->
            val phones = vcard.telephoneNumbers.mapNotNull { it.text }
            val emails = vcard.emails.mapNotNull { it.value }
            val name = vcard.formattedName?.value?.takeIf { it.isNotBlank() }
                ?: listOfNotNull(
                    vcard.structuredName?.given,
                    vcard.structuredName?.family
                ).joinToString(" ").takeIf { it.isNotBlank() }
                ?: phones.firstOrNull()
                ?: emails.firstOrNull()
                ?: context.getString(R.string.unnamed_contact_index, index + 1)
            ImportableContact(
                key = index,
                displayName = name,
                detailLine = phones.firstOrNull()
                    ?: emails.firstOrNull()
                    ?: vcard.organization?.values?.firstOrNull().orEmpty(),
                vcard = vcard
            )
        }
    }

    suspend fun importContacts(
        items: List<ImportableContact>,
        strategy: ImportStrategy,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ImportResult = withContext(Dispatchers.IO) {
        val knownPhones =
            if (strategy == ImportStrategy.SKIP_EXISTING) existingNormalizedPhones().toMutableSet() else mutableSetOf<String>()
        val knownEmails =
            if (strategy == ImportStrategy.SKIP_EXISTING) existingEmails().toMutableSet() else mutableSetOf<String>()

        var imported = 0
        var skipped = 0

        items.forEachIndexed { index, item ->
            val edit = item.vcard.toRawContactEdit()
            val duplicate = strategy == ImportStrategy.SKIP_EXISTING && isDuplicate(
                edit,
                knownPhones,
                knownEmails
            )
            if (duplicate) {
                skipped++
            } else {
                val ok = contactsRepository.createOrEditContact(edit)
                if (!ok) error(context.getString(R.string.backup_failed))
                edit.phoneNumbers.mapTo(knownPhones) { normalizePhone(it.number) }
                edit.emails.map { it.email.trim().lowercase(Locale.US) }
                    .filter { it.isNotEmpty() }.forEach { knownEmails.add(it) }
                imported++
            }
            if (items.isNotEmpty()) onProgress(index + 1, items.size)
        }

        ImportResult(imported = imported, skipped = skipped)
    }

    fun readDisplayName(uri: Uri): String = context.readBackupDisplayName(uri)

    private fun isDuplicate(
        edit: RawContactEdit,
        knownPhones: Set<String>,
        knownEmails: Set<String>
    ): Boolean {
        if (edit.phoneNumbers.any { normalizePhone(it.number) in knownPhones }) return true
        if (edit.emails.any { it.email.trim().lowercase(Locale.US) in knownEmails }) return true
        return false
    }

    private fun existingNormalizedPhones(): Set<String> {
        val out = mutableSetOf<String>()
        context.contentResolver.query(
            PrivateBook.phones,
            arrayOf(Phone.NUMBER),
            null, null, null
        )?.use { cursor ->
            val col = cursor.getColumnIndexOrThrow(Phone.NUMBER)
            while (cursor.moveToNext()) {
                out.add(normalizePhone(cursor.getString(col).orEmpty()))
            }
        } ?: error(context.getString(R.string.move_check_failed))
        return out
    }

    private fun existingEmails(): Set<String> {
        val out = mutableSetOf<String>()
        context.contentResolver.query(
            PrivateBook.emails,
            arrayOf(Email.ADDRESS),
            null, null, null
        )?.use { cursor ->
            val col = cursor.getColumnIndexOrThrow(Email.ADDRESS)
            while (cursor.moveToNext()) {
                out.add(cursor.getString(col).orEmpty().trim().lowercase(Locale.US))
            }
        } ?: error(context.getString(R.string.move_check_failed))
        return out
    }

    private fun normalizePhone(number: String): String {
        return com.cinxi.app.core.book.PrivateBook.numberKey(com.cinxi.app.core.utils.savedNumber(number))
    }

    private fun VCard.toRawContactEdit(): RawContactEdit {
        val structuredName = structuredName
        val phones = telephoneNumbers.mapIndexedNotNull { index, tel ->
            val number = (tel.text ?: tel.uri?.number)?.removePrefix("tel:")?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapIndexedNotNull null
            val custom = extendedProperties.firstOrNull { it.propertyName.equals("X-CINXI-LABEL-$index", true) }?.value
                ?: tel.group?.let { group ->
                    extendedProperties.firstOrNull { it.propertyName.equals("X-ABLabel",true) && it.group == group }?.value
                }?.takeUnless { it.startsWith("_\$!<") || it == PrivateBook.LOCAL || it == PrivateBook.HISTORY }
            ContactPhone(
                number = number,
                customLabel = custom,
                type = if (!custom.isNullOrBlank()) Phone.TYPE_CUSTOM else tel.types.firstOrNull { it != TelephoneType.PREF }?.let {
                    when (it) {
                        TelephoneType.CELL -> Phone.TYPE_MOBILE
                        TelephoneType.HOME -> Phone.TYPE_HOME
                        TelephoneType.WORK -> Phone.TYPE_WORK
                        TelephoneType.FAX -> Phone.TYPE_FAX_HOME
                        TelephoneType.PAGER -> Phone.TYPE_PAGER
                        else -> Phone.TYPE_OTHER
                    }
                } ?: Phone.TYPE_OTHER,
                isDefault = tel.types.contains(TelephoneType.PREF)
            )
        }
        val emails = this.emails.mapNotNull { email ->
            val address = email.value ?: return@mapNotNull null
            val label = email.group?.let { group ->
                extendedProperties.firstOrNull { it.propertyName.equals("X-ABLabel",true) && it.group == group }?.value
            }?.takeUnless { it.startsWith("_\$!<") }
            ContactEmail(
                email = address, customLabel = label,
                type = if (!label.isNullOrBlank()) Email.TYPE_CUSTOM else email.types.firstOrNull { it != ezvcard.parameter.EmailType.PREF }?.let {
                    when (it) {
                        ezvcard.parameter.EmailType.HOME -> Email.TYPE_HOME
                        ezvcard.parameter.EmailType.WORK -> Email.TYPE_WORK
                        else -> Email.TYPE_OTHER
                    }
                } ?: Email.TYPE_OTHER,
                isDefault = email.types.any { it == ezvcard.parameter.EmailType.PREF }
            )
        }
        val addresses = addresses.map { address ->
            ContactAddress(
                address = listOf(
                    address.streetAddresses.joinToString(" "),
                    address.locality,
                    address.region,
                    address.postalCode,
                    address.country
                ).filter { !it.isNullOrBlank() }.joinToString(", "),
                type = address.types.firstOrNull()?.let {
                    when (it) {
                        ezvcard.parameter.AddressType.HOME -> StructuredPostal.TYPE_HOME
                        ezvcard.parameter.AddressType.WORK -> StructuredPostal.TYPE_WORK
                        else -> StructuredPostal.TYPE_OTHER
                    }
                } ?: StructuredPostal.TYPE_OTHER,
                isDefault = address.types.any { it == ezvcard.parameter.AddressType.PREF }
            )
        }
        val dateFormat = DateTimeFormatter.ISO_LOCAL_DATE
        val events = buildList {
            birthday?.let { birthday ->
                val date = birthday.date?.let { dateFormat.format(it) }
                    ?: birthday.partialDate?.toString()
                date?.let { add(ContactEvent(it, Event.TYPE_BIRTHDAY)) }
            }
            anniversary?.let { anniversary ->
                val date = anniversary.date?.let { dateFormat.format(it) }
                    ?: anniversary.partialDate?.toString()
                date?.let { add(ContactEvent(it, Event.TYPE_ANNIVERSARY)) }
            }
            extendedProperties
                .filter { it.propertyName.equals("X-ABDATE", ignoreCase = true) }
                .forEach { add(ContactEvent(it.value ?: "", Event.TYPE_OTHER)) }
        }

        return RawContactEdit(
            rawContactId = null,
            displayName = formattedName?.value.orEmpty(),
            phoneticFirstName = extendedProperties.firstOrNull { it.propertyName.equals("X-PHONETIC-FIRST-NAME", true) }?.value,
            phoneticMiddleName = extendedProperties.firstOrNull { it.propertyName.equals("X-PHONETIC-MIDDLE-NAME", true) }?.value,
            phoneticLastName = extendedProperties.firstOrNull { it.propertyName.equals("X-PHONETIC-LAST-NAME", true) }?.value,
            firstName = structuredName?.given,
            middleName = structuredName?.additionalNames?.firstOrNull(),
            lastName = structuredName?.family,
            company = organization?.values?.firstOrNull(),
            note = notes.firstOrNull()?.value,
            photoString = writePhotoCache(),
            phoneNumbers = phones,
            emails = emails,
            addresses = addresses,
            events = events,
            websites = urls.mapNotNull { it.value }
        )
    }

    private fun VCard.writePhotoCache(): String? {
        val bytes = photos.firstOrNull()?.data ?: return null
        return runCatching {
            val file = File(context.cacheDir, "import_photo_${System.currentTimeMillis()}.jpg")
            file.writeBytes(bytes)
            file.toUri().toString()
        }.getOrNull()
    }
}
