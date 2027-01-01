package com.cinxi.app.core.book

import android.content.*
import com.cinxi.app.core.datastore.PreferencesKeys
import com.cinxi.app.core.datastore.dataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.ContactsContract as AndroidBook
import android.provider.ContactsContract.CommonDataKinds.*
import com.cinxi.app.BuildConfig
import com.cinxi.app.core.utils.HomeCountry
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.dialKey
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

object PrivateBook {
    val revision = java.util.concurrent.atomic.AtomicLong()
    val authority = BuildConfig.APPLICATION_ID + ".addressbook"
    private fun path(name: String) = Uri.parse("content://$authority/$name")
    val contacts = path("people")
    val raw = path("raw")
    val data = path("items")
    val groups = path("labels")
    val phones = path("phones")
    val emails = path("emails")
    val lookup = path("lookup")
    val emailLookup = path("mail")
    val merge = path("merge")
    const val HISTORY = "Cinxi:former"
    val status = path("status")
    val memory = path("memory")
    val me = path("me")
    val restricted = path("restricted")
    val waOnly = path("waOnly")
    const val LOCAL = "Cinxi:local"
    const val LIST_ONLY = "_id NOT IN (SELECT CAST(v AS INTEGER) FROM meta WHERE k='me')"
    fun isFormer(context: Context, number: String): Boolean {
        val key = numberKey(number)
        if (key.isBlank()) return false
        return try {
            context.contentResolver.query(data, arrayOf("_id"), "historic=1 AND match_key=?",
                arrayOf(key), null)?.use { it.moveToFirst() } == true
        } catch (_: android.database.SQLException) { false }
    }

    fun ownNumbers(context: Context): Set<String> {
        val id = context.contentResolver.query(me,null,null,null,null)?.use {
            if (it.moveToFirst()) it.getLong(0) else null
        } ?: return emptySet()
        return buildSet {
            context.contentResolver.query(phones,arrayOf("match_key"),"contact_id=?",arrayOf(id.toString()),null)?.use {
                while (it.moveToNext()) it.getString(0)?.takeIf(String::isNotBlank)?.let { key -> add(key) }
            }
        }
    }

    fun isRestricted(context: Context, number: String, external: Boolean = false): Boolean {
        if (number.isBlank()) return false
        val base = android.telephony.PhoneNumberUtils.extractNetworkPortion(number)
        val unmasked = base.orEmpty().removePrefix("#31#").removePrefix("*31#")
        val keys = listOf(numberKey(number),numberKey(base.orEmpty()),numberKey(unmasked)).filter { it.isNotBlank() }.distinct()
        if (keys.isEmpty()) return false
        val matches = "match_key IN (" + keys.joinToString { "?" } + ")"
        if (!external && context.contentResolver.query(waOnly,arrayOf("match_key"),matches,
                keys.toTypedArray(),null)?.use { it.moveToFirst() } == true) return true
        val query = matches + if (external) "" else " AND inactive=1"
        return requireNotNull(context.contentResolver.query(restricted,arrayOf("_id"),query,keys.toTypedArray(),null))
            .use { it.moveToFirst() }
    }
    fun ready(context: Context) = context.getSharedPreferences("private_book", Context.MODE_PRIVATE)
        .getBoolean("copied", false)

    fun numberKey(value: String): String {
        val key = dialKey(value)
        if (key.startsWith("+") || key.any { !it.isDigit() } || key.length < 7) return key
        val home = HomeCountry.iso
        return if (home.isBlank()) key else android.telephony.PhoneNumberUtils.formatNumberToE164(key, home) ?: key
    }
}

private const val PHONE = "vnd.android.cursor.item/phone_v2"
private const val EMAIL = "vnd.android.cursor.item/email_v2"
private const val NAME = "vnd.android.cursor.item/name"
private const val PHOTO = "vnd.android.cursor.item/photo"
private const val NOTE = "vnd.android.cursor.item/note"
private const val ORG = "vnd.android.cursor.item/organization"
private const val GROUP = "vnd.android.cursor.item/group_membership"
private const val MEMORIES = "SELECT CAST(substr(k,8) AS INTEGER) FROM meta WHERE k LIKE 'memory:%'"
private const val ACTIVE = "historic=0 AND contact_id NOT IN ($MEMORIES)"
private const val START = 1000000000000L
private val fields = (1..14).map { "data$it" }
private val supported = setOf(PHONE, EMAIL, NAME, PHOTO, NOTE, ORG, GROUP,
    StructuredPostal.CONTENT_ITEM_TYPE, Website.CONTENT_ITEM_TYPE, Event.CONTENT_ITEM_TYPE, Nickname.CONTENT_ITEM_TYPE)

private class Store(context: Context) : SQLiteOpenHelper(context,
    File(context.noBackupFilesDir, "cinxi-addresses.db").absolutePath, null, 1) {
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        // Ordinary names, including "Me", are non-unique. Only meta.me identifies the owner.
        if (!db.isReadOnly) db.execSQL("CREATE INDEX IF NOT EXISTS people_names ON people(display_name COLLATE NOCASE, _id)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Missing book migration")
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE people(_id INTEGER PRIMARY KEY AUTOINCREMENT, lookup TEXT UNIQUE,
            display_name TEXT NOT NULL DEFAULT '', starred INTEGER DEFAULT 0, custom_ringtone TEXT,
            send_to_voicemail INTEGER DEFAULT 0, photo_uri TEXT, has_phone_number INTEGER DEFAULT 0,
            profile INTEGER DEFAULT 0, whatsapp INTEGER DEFAULT 0)""")
        db.execSQL("""CREATE TABLE items(_id INTEGER PRIMARY KEY AUTOINCREMENT,
            raw_contact_id INTEGER NOT NULL REFERENCES people(_id) ON DELETE CASCADE,
            mimetype TEXT NOT NULL, is_primary INTEGER DEFAULT 0, is_super_primary INTEGER DEFAULT 0,
            ${fields.joinToString { "$it TEXT" }}, data15 BLOB, match_key TEXT, historic INTEGER DEFAULT 0)""")
        db.execSQL("CREATE INDEX owners ON items(raw_contact_id,mimetype)")
        db.execSQL("CREATE INDEX numbers ON items(match_key)")
        db.execSQL("""CREATE TABLE labels(_id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT,
            account_name TEXT,account_type TEXT, group_visible INTEGER DEFAULT 1,
            group_is_read_only INTEGER DEFAULT 0,system_id TEXT,deleted INTEGER DEFAULT 0,
            auto_add INTEGER DEFAULT 0,favorites INTEGER DEFAULT 0)""")
        db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)")
        db.execSQL("CREATE TABLE dirty(id INTEGER PRIMARY KEY)")
        for ((verb, ref) in listOf("INSERT" to "NEW", "DELETE" to "OLD", "UPDATE" to "NEW")) {
            db.execSQL("CREATE TRIGGER changed_$verb AFTER $verb ON items BEGIN INSERT OR IGNORE INTO dirty VALUES($ref.raw_contact_id); END")
        }
        db.execSQL("""CREATE VIEW cards AS SELECT *, display_name COLLATE NOCASE AS sort_key,
            photo_uri AS photo_thumb_uri, _id AS contact_id, NULL AS account_name, NULL AS account_type,
            CAST(0 AS INTEGER) AS raw_contact_is_read_only, CAST(0 AS INTEGER) AS deleted FROM people WHERE profile=0""")
        db.execSQL("""CREATE VIEW entries AS SELECT i.*, p._id AS contact_id, p.display_name,
            p.starred,p.custom_ringtone,p.send_to_voicemail,p.photo_uri,p.photo_thumb_uri,p.lookup,
            NULL AS account_type,NULL AS account_name FROM items i JOIN cards p ON p._id=i.raw_contact_id""")
        // Device IDs are preserved for existing Cinxi settings. New rows use a separate range.
        db.execSQL("INSERT INTO sqlite_sequence(name,seq) VALUES('people',$START),('labels',$START)")
    }
}

private fun SQLiteDatabase.rows(sql: String, vararg args: String, read: (Cursor) -> Unit) {
    rawQuery(sql, args).use { c -> while (c.moveToNext()) read(c) }
}

private fun SQLiteDatabase.scalar(sql: String, vararg args: String): String? =
    rawQuery(sql, args).use { if (it.moveToFirst()) it.getString(0) else null }

private fun SQLiteDatabase.addPerson(values: ContentValues = ContentValues()): Long {
    val row = ContentValues(values)
    row.remove("account_name")
    row.remove("account_type")
    row.put("lookup", UUID.randomUUID().toString())
    return insertOrThrow("people", null, row)
}

private fun ContentValues.normalize() {
    val value = getAsString("data1").orEmpty()
    when (getAsString("mimetype")) {
        PHONE -> {
            if (getAsString("data3") == PrivateBook.HISTORY && getAsInteger("data2") == 0) {
                put("historic",1)
                put("is_primary",0)
                put("is_super_primary",0)
            }
            val canonical = com.cinxi.app.core.utils.savedNumber(value).let {
                if (it.startsWith("+") && it.drop(1).all(Char::isDigit)) it else PrivateBook.numberKey(value)
            }
            put("match_key", canonical)
            put("data4", canonical)
            if (canonical.startsWith("+") && canonical.drop(1).all(Char::isDigit)) put("data1", canonical)
        }
        EMAIL -> put("match_key", value.trim().lowercase())
    }
}

// One editable row per aggregate, even when Android supplied multiple raw accounts.
private fun SQLiteDatabase.addField(row: ContentValues, combine: Boolean = false): Long {
    val id = requireNotNull(row.getAsString("raw_contact_id"))
    val kind = requireNotNull(row.getAsString("mimetype"))
    row.normalize()
    val where = "raw_contact_id=? AND mimetype=?"
    if (combine) {
        val existing = when (kind) {
            PHOTO, NAME, NOTE, ORG, Nickname.CONTENT_ITEM_TYPE -> scalar("SELECT _id FROM items WHERE $where", id, kind)
            PHONE, EMAIL -> scalar("SELECT _id FROM items WHERE $where AND match_key=?", id, kind, row.getAsString("match_key").orEmpty())
            else -> scalar("SELECT _id FROM items WHERE $where AND IFNULL(data1,'')=? AND IFNULL(data2,'')=?",
                id, kind, row.getAsString("data1").orEmpty(), row.getAsString("data2").orEmpty())
        }
        if (existing != null) {
            if (kind == NOTE || kind == ORG || kind == Nickname.CONTENT_ITEM_TYPE) {
                val value = row.getAsString("data1").orEmpty()
                val prior = scalar("SELECT data1 FROM items WHERE _id=?", existing).orEmpty()
                if (value.isNotBlank() && value != prior && value !in prior.lines()) {
                    if (kind == NOTE) execSQL("UPDATE items SET data1=? WHERE _id=?", arrayOf((prior + "\n" + value).trim(),existing))
                    else addField(ContentValues().apply {
                        put("raw_contact_id",id); put("mimetype", NOTE); put("data1",value)
                    }, true)
                }
            }
            return existing.toLong()
        }
    }
    if (row.getAsInteger("is_primary") == 1 &&
        scalar("SELECT 1 FROM items WHERE $where AND is_primary=1", id, kind) != null) {
        row.put("is_primary",0)
        row.put("is_super_primary",0)
    }
    return insertOrThrow("items", null, row)
}

private fun SQLiteDatabase.rebuild() {
    val ids = mutableListOf<String>()
    rows("SELECT id FROM dirty") { ids.add(it.getString(0)) }
    if (ids.isEmpty()) return
    execSQL("DELETE FROM meta WHERE k LIKE 'waOnly:%' AND NOT EXISTS (SELECT 1 FROM items WHERE mimetype='$PHONE' AND historic=0 AND match_key=meta.v)")
    execSQL("UPDATE items SET is_primary=0,is_super_primary=0 WHERE raw_contact_id=(SELECT v FROM meta WHERE k='me') AND (is_primary=1 OR is_super_primary=1)")
    execSQL("DELETE FROM meta WHERE k LIKE 'autoLine:%' AND NOT EXISTS (SELECT 1 FROM items WHERE _id=CAST(substr(meta.k,10) AS INTEGER) AND match_key=meta.v)")
    val format = scalar("SELECT v FROM meta WHERE k='nameFormat2'") ?: "caps"
    val caps = "caps" in format
    val familyFirst = "first" in format
    for (id in ids) {
        var name = ""
        var fallback = ""
        var photo: String? = null
        var hasPhone = false
        rows("""SELECT mimetype,data1,data2,data3,data4,data5,data6,_id,historic,data7,data8,data9 FROM items WHERE raw_contact_id=?
            ORDER BY CASE mimetype WHEN '$NAME' THEN 0 WHEN '$ORG' THEN 1 WHEN '$PHONE' THEN 2
            WHEN '$EMAIL' THEN 3 ELSE 4 END,is_primary DESC,_id""",id) { c ->
            if (c.getInt(8) == 1) return@rows
            val value = c.getString(1).orEmpty()
            when(c.getString(0)) {
                NAME -> {
                    fun parts(vararg indices: Int) = indices.asList().mapNotNull {
                        c.getString(it)?.trim()?.takeIf(String::isNotEmpty)
                    }.joinToString(" ")
                    val phonetic = parts(9,10,11)
                    val family = parts(3)
                    val ordinary = if (family.isBlank()) value.ifBlank { parts(4,2,5,6) } else {
                        val label = if (caps) family.uppercase() else family
                        val given = parts(2,5)
                        val core = if (familyFirst) listOf(label, given) else listOf(given, label)
                        (listOf(parts(4)) + core + parts(6)).filter(String::isNotBlank).joinToString(" ")
                    }
                    name = if (phonetic.isNotBlank() && ordinary.none(Char::isLetter)) phonetic else ordinary
                }
                PHOTO -> photo = "content://${PrivateBook.authority}/photo/${c.getLong(7)}"
                PHONE -> hasPhone = true
            }
            if (fallback.isBlank() && c.getString(0) in listOf(ORG, PHONE, EMAIL, Nickname.CONTENT_ITEM_TYPE)) fallback = value
        }
        execSQL("UPDATE people SET display_name=?,photo_uri=?,has_phone_number=? WHERE _id=?",
            arrayOf<Any?>(name.ifBlank { fallback },photo,if (hasPhone) 1 else 0,id))
    }
    execSQL("DELETE FROM dirty")
}

// Android is only read by this importer. A failed cursor rolls back the whole snapshot.
private fun SQLiteDatabase.snapshot(context: Context) {
    val resolver = context.contentResolver
    val ignored = hashSetOf<Long>()
    val tagged = hashSetOf<Long>()
    val accepted = hashSetOf<Long>()
    requireNotNull(resolver.query(AndroidBook.RawContacts.CONTENT_URI,
        arrayOf("_id","contact_id","account_type"), "deleted=0",null,null)).use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(1)
            if (c.getString(2).orEmpty().contains("whatsapp",true)) {
                ignored.add(c.getLong(0))
                tagged.add(id)
            } else accepted.add(id)
        }
    }
    requireNotNull(resolver.query(AndroidBook.Contacts.CONTENT_URI,
        arrayOf("_id","starred","custom_ringtone","send_to_voicemail"),null,null,null)).use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            if (id !in accepted) continue
            addPerson(ContentValues().apply {
                put("_id",id)
                put("starred",c.getInt(1))
                put("custom_ringtone",c.getString(2))
                put("send_to_voicemail",c.getInt(3))
                put("whatsapp",if (id in tagged) 1 else 0)
            })
        }
    }
    val present = hashSetOf<Long>()
    rows("SELECT _id FROM people") { present.add(it.getLong(0)) }
    val groups = hashSetOf<Long>()
    requireNotNull(resolver.query(AndroidBook.Groups.CONTENT_URI,arrayOf("_id","title","account_type"),
        "deleted=0 AND auto_add=0 AND favorites=0",null,null)).use { c ->
        while (c.moveToNext()) {
            if (c.getString(2).orEmpty().contains("whatsapp",true) || c.getString(1).isNullOrBlank()) continue
            groups.add(c.getLong(0))
            insertOrThrow("labels",null,ContentValues().apply {
                put("_id",c.getLong(0)); put("title",c.getString(1))
            })
        }
    }
    val columns = listOf("contact_id","raw_contact_id","mimetype","is_primary","is_super_primary") + fields + "data15"
    requireNotNull(resolver.query(AndroidBook.Data.CONTENT_URI, columns.toTypedArray(),
        "mimetype IN (${supported.joinToString { "?" }})",supported.toTypedArray(),
        "is_super_primary DESC,is_primary DESC,_id ASC")).use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            if (id !in present || c.getLong(1) in ignored) continue
            val kind = c.getString(2)
            if (kind == GROUP && c.getLong(5) !in groups) continue
            if (kind == PHOTO && c.isNull(columns.lastIndex)) continue
            if (kind in listOf(PHONE,EMAIL) && c.getString(5).isNullOrBlank()) continue
            val values = ContentValues().apply {
                put("raw_contact_id",id)
                put("mimetype",kind)
                put("is_primary",if (c.getInt(3) != 0 || c.getInt(4) != 0) 1 else 0)
                fields.forEachIndexed { index, field ->
                    if (!c.isNull(index+5) && c.getType(index+5) != Cursor.FIELD_TYPE_BLOB) put(field,c.getString(index+5))
                }
                if (kind == PHOTO) put("data15",c.getBlob(columns.lastIndex))
            }
            addField(values,true)
        }
    }
    execSQL("DELETE FROM people WHERE _id < $START AND _id NOT IN (SELECT raw_contact_id FROM items)")
    rebuild()
    execSQL("INSERT INTO meta VALUES('imported','1')")
}

private fun SQLiteDatabase.importMe(payload: ByteArray, legacyName: String): Int {
    require(payload.size <= ME_LIMIT)
    val profile = org.json.JSONObject(payload.toString(Charsets.UTF_8))
    require(profile.getString("format") == "cinxi.me.1")
    val items = profile.getJSONArray("items")
    require(items.length() in 1..4096)
    val existing = scalar("SELECT v FROM meta WHERE k='me'")
    if (existing != null) {
        // Only ignore unchanged, auto-added SIM rows when checking for an empty profile.
        // Preserve them across restore unless the backup contains the same line.
        if (scalar("SELECT count(*) FROM items WHERE raw_contact_id=? AND NOT (mimetype=? AND data2='2' AND data3 IS NULL AND historic=0 AND EXISTS (SELECT 1 FROM meta WHERE k='autoLine:'||items._id AND v=items.match_key))",existing,PHONE) != "1" ||
            scalar("SELECT 1 FROM items WHERE raw_contact_id=? AND mimetype=? AND data1 IN ('Me',?) AND data2=data1 AND " +
                fields.drop(2).joinToString(" AND ") { "$it IS NULL" }, existing, NAME, legacyName) == null ||
            scalar("SELECT 1 FROM people WHERE _id=? AND (starred=1 OR send_to_voicemail=1 OR custom_ringtone IS NOT NULL)",existing) != null) return 0
    }
    val id = existing?.toLong() ?: addPerson()
    if (existing != null) delete("items","raw_contact_id=? AND mimetype=?",arrayOf(existing,NAME))
    execSQL("UPDATE people SET starred=?, send_to_voicemail=? WHERE _id=?",arrayOf<Any>(
        profile.optInt("starred").coerceIn(0,1),profile.optInt("voicemail").coerceIn(0,1),id))
    var count = 0
    for (i in 0 until items.length()) {
        val item = items.getJSONObject(i)
        val kind = item.getString("mimetype")
        if (kind == GROUP) continue // Group IDs only have meaning in the original address book.
        require(kind in supported)
        val row = ContentValues().apply {
            put("raw_contact_id",id)
            put("mimetype",kind)
            for (key in fields) if (!item.isNull(key)) put(key,item.getString(key))
            for (key in listOf("is_primary","is_super_primary","historic")) put(key,item.optInt(key).coerceIn(0,1))
            if (kind == PHOTO) {
                val bytes = android.util.Base64.decode(item.getString("photo"),android.util.Base64.DEFAULT)
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outWidth.toLong()*bounds.outHeight <= 50000000)
                put("data15",bytes)
            }
        }
        if (kind == PHONE && existing != null) {
            row.normalize()
            delete("items","raw_contact_id=? AND mimetype=? AND match_key=? AND EXISTS (SELECT 1 FROM meta WHERE k='autoLine:'||items._id AND v=items.match_key)",
                arrayOf(existing,PHONE,row.getAsString("match_key").orEmpty()))
        }
        addField(row)
        count++
    }
    require(count > 0)
    execSQL("INSERT OR REPLACE INTO meta VALUES('me',?)",arrayOf(id.toString()))
    return 1
}

private fun SQLiteDatabase.merge(target: Long, source: Long) {
    require(target != source && target > 0 && source > 0)
    check(scalar("SELECT 1 FROM meta WHERE k IN (?,?)","memory:$target","memory:$source") == null)
    execSQL("UPDATE meta SET v=? WHERE k='me' AND v=?",arrayOf(target.toString(),source.toString()))
    check(scalar("SELECT count(*) FROM cards WHERE _id IN (?,?)",target.toString(),source.toString()) == "2")
    delete("items","raw_contact_id IN (?,?) AND mimetype IN (?,?) AND trim(coalesce(data1,''))=''",arrayOf(target.toString(),source.toString(),PHONE,EMAIL))
    if (scalar("SELECT v FROM meta WHERE k='me'")==target.toString() &&
        scalar("SELECT 1 FROM items WHERE raw_contact_id=? AND mimetype=? AND trim(coalesce(data1,'')||coalesce(data2,''))<>''",source.toString(),NAME)!=null &&
        delete("items","raw_contact_id=? AND mimetype=? AND data1 IN ('Me','My profile') AND data2=data1 AND coalesce(data3,'')=''",arrayOf(target.toString(),NAME))>0)
        execSQL("UPDATE people SET display_name='' WHERE _id=?",arrayOf(target))
    val values = mutableListOf<ContentValues>()
    rows("SELECT * FROM items WHERE raw_contact_id=? ORDER BY _id",source.toString()) { c ->
        val item = ContentValues()
        for (index in 0 until c.columnCount) {
            val key = c.getColumnName(index)
            if (c.getType(index) == Cursor.FIELD_TYPE_BLOB) item.put(key,c.getBlob(index))
            else if (!c.isNull(index)) item.put(key,c.getString(index))
        }
        item.remove("_id")
        item.put("raw_contact_id",target)
        item.put("is_primary",0)
        item.put("is_super_primary",0)
        values.add(item)
    }
    for (item in values) {
        if (item.getAsString("mimetype") == NAME &&
            scalar("SELECT display_name FROM people WHERE _id=?",target.toString()).orEmpty().isNotBlank()) continue
        addField(item,true)
    }
    execSQL("UPDATE people SET whatsapp=max(whatsapp,(SELECT whatsapp FROM people WHERE _id=?)) WHERE _id=?",arrayOf(source,target))
    check(delete("people","_id=?",arrayOf(source.toString())) == 1)
}

class BookProvider : ContentProvider() {
    private lateinit var store: Store
    private val app get() = requireNotNull(context)
    @Volatile private var imported = false
    @Volatile private var retryAt = 0L
    override fun onCreate(): Boolean {
        store = Store(app)
        // Keep only the derived display/sort fields in sync. Never edit structured names.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            app.dataStore.data.map { prefs ->
                (if (prefs[PreferencesKeys.B2_CAPS] != false) "caps" else "natural") +
                    (if (prefs[PreferencesKeys.B2_ORDER] == true) "-first" else "-last")
            }.distinctUntilChanged().catch { android.util.Log.w("Cinxi","Name settings unavailable") }
                .collect { format ->
                    try { updateFormat(format) }
                    catch (_: android.database.SQLException) {
                        android.util.Log.w("Cinxi","Could not refresh name display")
                    }
                }
        }
        return true
    }

    @Synchronized private fun updateFormat(format: String) {
        val db = store.writableDatabase
        if (db.scalar("SELECT v FROM meta WHERE k='nameFormat2'") == format) return
        db.beginTransaction()
        try {
            db.execSQL("INSERT OR REPLACE INTO meta VALUES('nameFormat2',?)", arrayOf(format))
            db.execSQL("INSERT OR IGNORE INTO dirty SELECT raw_contact_id FROM items WHERE mimetype=? AND trim(coalesce(data3,''))<>''", arrayOf(NAME))
            db.rebuild()
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }

    @Synchronized private fun initialize(db: SQLiteDatabase) {
        if (imported) return
        if (db.scalar("SELECT v FROM meta WHERE k='imported'") != "1") {
            if (!PermissionUtils.hasContactsReadPermission(app)) return
            db.beginTransaction()
            try {
                db.snapshot(app)
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
        if (db.scalar("SELECT v FROM meta WHERE k='names9'") != "1") {
            db.beginTransaction()
            try {
                db.execSQL("INSERT OR IGNORE INTO dirty SELECT raw_contact_id FROM items WHERE mimetype=? AND coalesce(data7,data8,data9) IS NOT NULL", arrayOf(NAME))
                db.rebuild()
                db.execSQL("INSERT OR REPLACE INTO meta VALUES('names9','1')")
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
        imported = true
        app.getSharedPreferences("private_book",Context.MODE_PRIVATE).edit().putBoolean("copied",true).apply()
        changed()
    }

    private fun database(): SQLiteDatabase {
        val db = store.writableDatabase
        if (!imported && !db.inTransaction() && android.os.SystemClock.elapsedRealtime() >= retryAt) {
            try { initialize(db) } catch (_: Exception) {
                retryAt = android.os.SystemClock.elapsedRealtime() + 30000
                android.util.Log.w("Cinxi","Contact snapshot failed. Original contacts were left unchanged.")
            }
        }
        return db
    }

    private fun changed() {
        PrivateBook.revision.incrementAndGet()
        for (uri in listOf(PrivateBook.contacts,PrivateBook.raw,PrivateBook.data,PrivateBook.groups,PrivateBook.phones)) {
            app.contentResolver.notifyChange(uri,null)
        }
    }

    private fun <T> write(block: (SQLiteDatabase) -> T): T {
        val db = database()
        if (db.inTransaction()) return block(db)
        db.beginTransaction()
        try {
            val value = block(db)
            db.rebuild()
            db.setTransactionSuccessful()
            return value
        } finally {
            db.endTransaction()
            changed()
        }
    }

    override fun applyBatch(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult> =
        write { super.applyBatch(operations) }

    override fun getType(uri: Uri): String? = if (uri.pathSegments.firstOrNull() == "photo") {
        database().rawQuery("SELECT hex(substr(data15,9,4)) FROM items WHERE _id=? AND mimetype=?",
            arrayOf(ContentUris.parseId(uri).toString(),PHOTO)).use {
            if (it.moveToFirst() && it.getString(0)=="57454250") "image/webp" else "image/jpeg"
        }
    } else null

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r" || uri.pathSegments.firstOrNull() != "photo") throw FileNotFoundException()
        val bytes = database().rawQuery("SELECT data15 FROM items WHERE _id=? AND mimetype=?",
            arrayOf(ContentUris.parseId(uri).toString(),PHOTO)).use {
            if (!it.moveToFirst()) throw FileNotFoundException()
            it.getBlob(0)
        }
        return openPipeHelper(uri,if(bytes.size>=12 && String(bytes,8,4,Charsets.US_ASCII)=="WEBP") "image/webp" else "image/jpeg",null,bytes) { output, _, _, _, _ ->
            try { ParcelFileDescriptor.AutoCloseOutputStream(output).use { it.write(bytes) } }
            catch (_: java.io.IOException) { /* Image request cancelled. */ }
        }
    }

    private fun Uri.clause(selection: String?): String? {
        val id = pathSegments.getOrNull(1)?.toLongOrNull()
        return listOfNotNull(id?.let { "_id=$it" },selection?.let { "($it)" }).joinToString(" AND ").ifEmpty { null }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        if (uri.getQueryParameter("retry") == "1") retryAt = 0L
        val db = database()
        val kind = uri.pathSegments.first()
        if (kind == "me") return db.rawQuery("SELECT _id,display_name,photo_uri FROM cards WHERE _id=(SELECT CAST(v AS INTEGER) FROM meta WHERE k='me')",null)
        if (kind == "memory") return db.query("cards",projection,listOfNotNull("_id IN ($MEMORIES)",selection).joinToString(" AND "),selectionArgs,null,null,null)
        if (kind == "waOnly") return db.query("(SELECT v AS match_key FROM meta WHERE k LIKE 'waOnly:%')",
            projection,selection,selectionArgs,null,null,null)
        if (kind == "restricted") return db.query(
            "(SELECT _id,contact_id,data1,match_key,CASE WHEN historic=1 OR contact_id IN ($MEMORIES) THEN 1 ELSE 0 END AS inactive FROM entries WHERE mimetype='$PHONE' AND (historic=1 OR contact_id IN ($MEMORIES) OR (data2='0' AND data3='${PrivateBook.LOCAL}')))",
            projection,selection,selectionArgs,null,null,null)
        if (kind == "status") return db.rawQuery("SELECT count(*) AS total, ${if (imported) 1 else 0} AS copied FROM cards",null)
        if (kind == "lookup" || kind == "mail") {
            if (!imported) return android.database.MatrixCursor(projection?.toList()?.toTypedArray() ?: arrayOf("_id"))
            val value = uri.lastPathSegment.orEmpty()
            val mail = kind == "mail"
            val key = if (mail) value.trim().lowercase() else PrivateBook.numberKey(value)
            val cols = projection?.map { if (it == "_id") "contact_id AS _id" else it }?.toTypedArray()
            return db.query("entries",cols,"mimetype=? AND $ACTIVE AND (match_key=? OR data1=?)",
                arrayOf(if (mail) EMAIL else PHONE,key,value),null,null,"is_primary DESC,contact_id ASC")
        }
        val table = when (kind) {
            "people","raw" -> "cards"
            "items" -> "entries"
            "phones" -> "(SELECT * FROM entries WHERE $ACTIVE AND mimetype='$PHONE')"
            "emails" -> "(SELECT * FROM entries WHERE mimetype='$EMAIL')"
            "labels" -> "labels"
            else -> error("Invalid address book path")
        }
        return db.query(table,projection,uri.clause(selection),selectionArgs,null,null,sortOrder)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = write { db ->
        val row = ContentValues(values ?: ContentValues())
        val id = when (uri.pathSegments.first()) {
            "me" -> {
                val existing = db.scalar("SELECT _id FROM cards WHERE _id=(SELECT CAST(v AS INTEGER) FROM meta WHERE k='me')")?.toLong()
                existing ?: run {
                    val id = db.addPerson()
                    fun field(kind: String,value: String) = db.addField(ContentValues().apply {
                        put("raw_contact_id",id)
                        put("mimetype",kind)
                        put("data1",value)
                        if (kind == NAME) put("data2",value)
                        if (kind == PHONE) put("data2",2)
                    },true)
                    val lines = row.getAsString("identity").orEmpty().lines()
                    field(NAME,lines.first().ifBlank { "Me" })
                    lines.drop(1).filter(String::isNotBlank).forEach { field(PHONE,it) }
                    row.getAsByteArray("picture")?.let { bytes ->
                        db.addField(ContentValues().apply {
                            put("raw_contact_id",id)
                            put("mimetype",PHOTO)
                            put("data15",bytes)
                        })
                    }
                    db.execSQL("INSERT OR REPLACE INTO meta VALUES('me',?)",arrayOf(id.toString()))
                    id
                }
            }
            "raw","people" -> db.addPerson(row)
            "items" -> db.addField(row)
            "labels" -> db.insertOrThrow("labels",null,row)
            else -> error("Invalid insert")
        }
        ContentUris.withAppendedId(uri,id)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = write { db ->
        val row = requireNotNull(values)
        val table = uri.pathSegments.first()
        when (table) {
            "me" -> if (row.containsKey("sim")) {
                val id = requireNotNull(row.getAsLong("owner"))
                check(db.scalar("SELECT v FROM meta WHERE k='me'")==id.toString())
                val number = requireNotNull(row.getAsString("sim"))
                val token = "line:$id:" + java.util.UUID.nameUUIDFromBytes(PrivateBook.numberKey(number).toByteArray())
                if (db.scalar("SELECT v FROM meta WHERE k=?",token)==null) {
                    val values = ContentValues().apply {
                        put("raw_contact_id",id)
                        put("mimetype",PHONE)
                        put("data1",number)
                        put("data2",2)
                    }
                    values.normalize()
                    val key = values.getAsString("match_key").orEmpty()
                    if (key.isNotBlank() && db.scalar("SELECT 1 FROM items WHERE raw_contact_id=? AND mimetype=? AND match_key=?",id.toString(),PHONE,key)==null) {
                        val line = db.addField(values,true)
                        db.execSQL("INSERT INTO meta VALUES(?,?)",arrayOf("autoLine:$line",key))
                    }
                    db.execSQL("INSERT INTO meta VALUES(?,'1')",arrayOf(token))
                    1
                } else 0
            } else db.importMe(requireNotNull(row.getAsByteArray("snapshot")),app.getString(com.cinxi.app.R.string.my_profile))
            "waOnly" -> {
                val id = ContentUris.parseId(uri)
                val key = PrivateBook.numberKey(requireNotNull(row.getAsString("number")))
                require(key.matches(Regex("[+][0-9]{7,15}")))
                check(db.scalar("SELECT 1 FROM entries WHERE contact_id=? AND mimetype=? AND match_key=? AND $ACTIVE",
                    id.toString(),PHONE,key) != null)
                val tag = "waOnly:$key"
                if (row.getAsInteger("enabled") == 1)
                    db.execSQL("INSERT OR REPLACE INTO meta VALUES(?,?)", arrayOf(tag,key))
                else db.delete("meta","k=?",arrayOf(tag))
                1
            }
            "memory" -> {
                val id = ContentUris.parseId(uri)
                check(id > 0 && db.scalar("SELECT 1 FROM cards WHERE _id=? AND ${PrivateBook.LIST_ONLY}",id.toString()) != null)
                if (row.getAsInteger("enabled") == 1)
                    db.execSQL("INSERT OR REPLACE INTO meta VALUES(?,'1')",arrayOf("memory:$id"))
                else db.delete("meta","k=?",arrayOf("memory:$id"))
                1
            }
            "merge" -> {
                val target = requireNotNull(row.getAsLong("target"))
                val sources = row.getAsString("sources")
                if (sources == null) {
                    db.merge(target,requireNotNull(row.getAsLong("source")))
                    1
                } else {
                    // write() wraps the complete selection and rebuild in one transaction.
                    val ids = sources.split(',').map { it.toLong() }
                    val owner = db.scalar("SELECT v FROM meta WHERE k='me'")?.toLongOrNull()
                    require(target != owner && target !in ids && ids.none { it == owner })
                    require(ids.distinct().size == ids.size)
                    ids.forEach { source -> db.merge(target,source) }
                    ids.size
                }
            }
            "items","people","labels" -> {
                if (table == "items" && row.containsKey("data4")) row.put("match_key",row.getAsString("data4"))
                db.update(table,row,uri.clause(selection),selectionArgs)
            }
            else -> error("Invalid update")
        }
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = write { db ->
        val table = uri.pathSegments.first()
        require(table in listOf("items","people","labels"))
        if (table == "labels") db.delete("items","mimetype=? AND data1=?",arrayOf(GROUP,ContentUris.parseId(uri).toString()))
        val count = db.delete(table,uri.clause(selection),selectionArgs)
        if (table == "people") db.execSQL("DELETE FROM meta WHERE (k LIKE 'memory:%' AND substr(k,8) NOT IN (SELECT CAST(_id AS TEXT) FROM people)) OR (k='me' AND v NOT IN (SELECT CAST(_id AS TEXT) FROM people))")
        count
    }
}
