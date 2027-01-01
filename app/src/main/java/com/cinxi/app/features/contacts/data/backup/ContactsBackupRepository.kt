package com.cinxi.app.features.contacts.data.backup

import com.cinxi.app.core.book.PrivateBook
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.ui.util.fastFilter
import androidx.core.net.toUri
import com.cinxi.app.R
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.backupFileName
import com.cinxi.app.features.contacts.data.model.CuteContactEntity
import com.cinxi.app.features.contacts.data.repository.ContactsRepository
import com.cinxi.app.features.contacts.domain.CuteContactDetails
import ezvcard.Ezvcard
import ezvcard.VCardVersion
import ezvcard.parameter.AddressType
import ezvcard.parameter.EmailType
import ezvcard.parameter.ImageType
import ezvcard.parameter.TelephoneType
import ezvcard.property.Address
import ezvcard.property.Anniversary
import ezvcard.property.Birthday
import ezvcard.property.FormattedName
import ezvcard.property.Photo
import ezvcard.property.StructuredName
import ezvcard.property.Telephone
import ezvcard.property.Url
import ezvcard.util.PartialDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds a standard multi-vCard (`.vcf`, vCard 3.0) snapshot of the selected
 * contacts and persists it through the Storage Access Framework [Uri].
 *
 * Photo bytes are embedded best-effort (skipped
 * when unreadable). Dates that cannot be parsed fall back to an
 * `X-ABDATE` extended property.
 */
class ContactsBackupRepository(
    private val context: Context,
    private val contactsRepository: ContactsRepository
) {

    suspend fun buildVcf(
        contactIds: Set<Long>?,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }
    ): String = withContext(Dispatchers.IO) {
        if (!PermissionUtils.hasContactsPermission(context)) {
            throw SecurityException(context.getString(R.string.backup_needs_contacts_permission))
        }

        val memorials = mutableSetOf<Long>()
        requireNotNull(context.contentResolver.query(PrivateBook.memory,arrayOf("_id"),null,null,null)).use {
            while (it.moveToNext()) memorials.add(it.getLong(0))
        }
        val protectedNumbers = mutableSetOf<String>()
        requireNotNull(context.contentResolver.query(PrivateBook.restricted,arrayOf("match_key"),null,null,null)).use {
            while (it.moveToNext()) it.getString(0)?.let(protectedNumbers::add)
        }
        val entities = contactsRepository.fetchContacts()
            .fastFilter { (contactIds == null || it.id in contactIds) && it.id !in memorials }
            .map { card ->
                val numbers = card.phoneNumbers.filterNot { PrivateBook.numberKey(it.number) in protectedNumbers }
                val name = if (PrivateBook.numberKey(card.displayName) in protectedNumbers)
                    context.getString(R.string.unknown) else card.displayName
                card.copy(displayName = name,phoneNumbers = numbers)
            }

        val vcards = ArrayList<ezvcard.VCard>(entities.size)
        entities.forEachIndexed { index, entity ->
            val details = runCatching {
                contactsRepository.getContactDetailsOnce(entity.id)
            }.getOrNull()
            vcards.add(buildVCard(entity, details))
            if (entities.isNotEmpty()) {
                onProgress(index + 1, entities.size)
            }
        }

        Ezvcard.write(vcards).version(VCardVersion.V3_0).go()
    }

    suspend fun writeVcfToUri(destination: Uri, vcf: String) =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(destination, "wt")?.use { stream ->
                stream.write(vcf.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open output stream for backup destination")
        }

    fun defaultFileName(nowMillis: Long = System.currentTimeMillis()): String =
        backupFileName("contacts", nowMillis)

    private fun buildVCard(entity: CuteContactEntity, details: CuteContactDetails?): ezvcard.VCard {
        val vcard = ezvcard.VCard()
        vcard.formattedName = FormattedName(entity.displayName)

        details?.phoneticGiven?.takeIf { it.isNotBlank() }?.let { vcard.addExtendedProperty("X-PHONETIC-FIRST-NAME", it) }
        details?.phoneticMiddle?.takeIf { it.isNotBlank() }?.let { vcard.addExtendedProperty("X-PHONETIC-MIDDLE-NAME", it) }
        details?.phoneticFamily?.takeIf { it.isNotBlank() }?.let { vcard.addExtendedProperty("X-PHONETIC-LAST-NAME", it) }
        val structuredName = StructuredName()
        var hasStructuredName = false
        details?.firstName?.takeIf { it.isNotBlank() }?.let {
            structuredName.given = it
            hasStructuredName = true
        }
        details?.lastName?.takeIf { it.isNotBlank() }?.let {
            structuredName.family = it
            hasStructuredName = true
        }
        details?.middleName?.takeIf { it.isNotBlank() }?.let {
            structuredName.additionalNames.add(it)
            hasStructuredName = true
        }
        if (hasStructuredName) {
            vcard.structuredName = structuredName
        }

        entity.phoneNumbers.forEachIndexed { index, phone ->
            if (phone.type == 0 && phone.customLabel in setOf(PrivateBook.HISTORY,PrivateBook.LOCAL)) return@forEachIndexed
            if (phone.type == 0) phone.customLabel?.takeIf { it.isNotBlank() }?.let {
                vcard.addExtendedProperty("X-CINXI-LABEL-${vcard.telephoneNumbers.size}", it)
            }
            val telephone = Telephone(com.cinxi.app.core.book.PrivateBook.numberKey(phone.number))
            mapPhoneType(phone.type)?.let { telephone.types.add(it) }
            if (phone.isDefault && TelephoneType.PREF !in telephone.types) telephone.types.add(TelephoneType.PREF)
            if (phone.type == Phone.TYPE_CUSTOM && !phone.customLabel.isNullOrBlank()) {
                val group = "item${vcard.telephoneNumbers.size + 1}"
                telephone.group = group
                vcard.addExtendedProperty("X-ABLabel",phone.customLabel.orEmpty()).group = group
            }
            vcard.addTelephoneNumber(telephone)
        }

        details?.emails?.forEach { email ->
            val property = ezvcard.property.Email(email.email)
            mapEmailType(email.type)?.let { property.types.add(it) }
            if (email.isDefault) property.types.add(EmailType.PREF)
            if (email.type == Email.TYPE_CUSTOM && !email.customLabel.isNullOrBlank()) {
                val group = "item" + (vcard.telephoneNumbers.size + vcard.emails.size + 1)
                property.group = group
                vcard.addExtendedProperty("X-ABLabel",email.customLabel.orEmpty()).group = group
            }
            vcard.addEmail(property)
        }

        details?.addresses?.forEach { contactAddress ->
            val address = Address()
            address.streetAddress = contactAddress.address
            mapAddressType(contactAddress.type)?.let { address.types.add(it) }
            vcard.addAddress(address)
        }

        details?.websites?.forEach { website ->
            try { vcard.addUrl(Url(website)) } catch (_: IllegalArgumentException) { /* Invalid legacy URL */ }
        }

        details?.note?.takeIf { it.isNotBlank() }?.let { vcard.addNote(it) }
        details?.company?.takeIf { it.isNotBlank() }?.let { vcard.setOrganization(it) }

        var birthdaySet = false
        var anniversarySet = false
        details?.events?.forEach { event ->
            when (event.type) {
                Event.TYPE_BIRTHDAY -> {
                    val parsed = runCatching { Birthday(PartialDate.parse(event.date)) }.getOrNull()
                    if (parsed != null && !birthdaySet) {
                        vcard.birthday = parsed
                        birthdaySet = true
                    } else {
                        vcard.addExtendedProperty("X-ABDATE", event.date)
                    }
                }

                Event.TYPE_ANNIVERSARY -> {
                    val parsed =
                        runCatching { Anniversary(PartialDate.parse(event.date)) }.getOrNull()
                    if (parsed != null && !anniversarySet) {
                        vcard.anniversary = parsed
                        anniversarySet = true
                    } else {
                        vcard.addExtendedProperty("X-ABDATE", event.date)
                    }
                }

                else -> vcard.addExtendedProperty("X-ABDATE", event.date)
            }
        }

        loadPhoto(details?.photoString)?.let { vcard.addPhoto(it) }

        return vcard
    }

    private fun loadPhoto(photoString: String?): Photo? {
        if (photoString.isNullOrBlank()) return null
        return runCatching {
            val uri = photoString.toUri()
            val imageType = when (context.contentResolver.getType(uri)) {
                "image/png" -> ImageType.PNG
                "image/gif" -> ImageType.GIF
                "image/jpeg", "image/jpg" -> ImageType.JPEG
                else -> return null
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                Photo(stream.readBytes(), imageType)
            }
        }.getOrNull()
    }

    private fun mapPhoneType(type: Int): TelephoneType? = when (type) {
        Phone.TYPE_MOBILE -> TelephoneType.CELL
        Phone.TYPE_HOME -> TelephoneType.HOME
        Phone.TYPE_WORK -> TelephoneType.WORK
        Phone.TYPE_FAX_HOME, Phone.TYPE_FAX_WORK -> TelephoneType.FAX
        Phone.TYPE_PAGER -> TelephoneType.PAGER
        else -> null
    }

    private fun mapEmailType(type: Int): EmailType? = when (type) {
        Email.TYPE_HOME -> EmailType.HOME
        Email.TYPE_WORK -> EmailType.WORK
        else -> null
    }

    private fun mapAddressType(type: Int): AddressType? = when (type) {
        ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME -> AddressType.HOME
        ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK -> AddressType.WORK
        else -> null
    }
}
