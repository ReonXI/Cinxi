package com.sosauce.cinnamon.core.utils

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.sosauce.cinnamon.R
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private data class Listing(val label: Int, val host: String? = null)
private val entries = buildMap<String, Listing> {
    fun add(label: Int, host: String?, vararg addresses: String) {
        val listing = Listing(label, host)
        addresses.forEach { put(if (it.length == 8 && it.all(Char::isDigit)) "+216$it" else it.lowercase(), listing) }
    }
    add(R.string.ci5_med, null, "190")
    add(R.string.ci5_guard, null, "193")
    add(R.string.ci5_sea, null, "194")
    add(R.string.ci5_police, null, "197")
    add(R.string.ci5_fire, null, "198")
    add(R.string.ci5_help, null, "1899")
    add(R.string.cinxi_ooredoo, "www.ooredoo.tn", "1111", "22111111", "22111144", "Ooredoo", "My Ooredoo", "OoredooTN")
    add(R.string.cinxi_orange, "www.orange.tn", "1150", "31111150", "Orange", "OrangeTN", "Orange Tunisie")
    add(R.string.ci5_tt, "www.tunisietelecom.tn", "1298", "1288", "71001288", "Tunisie Telecom", "MyTT")
    add(R.string.ci5_power, "www.steg.com.tn", "80100444","71239222","STEG")
    add(R.string.ci5_water, "www.sonede.com.tn", "80100319","71887000","SONEDE")
    add(R.string.ci5_post, "www.poste.tn", "1828","La Poste","PosteTN")
    add(R.string.ci5_air, "www.tunisair.com", "81107777","Tunisair")
    add(R.string.ci5_steam, "store.steampowered.com", "Steam","Steam Guard")
    add(R.string.ci5_garena, "ff.garena.com", "Garena","Free Fire")
}

private fun listing(address: String?, body: String = ""): Listing? {
    if (address.isNullOrBlank()) return null
    if (HomeCountry.iso == "TN" && address.trim() == "21621" && (body.contains("free fire", true) || body.contains("garena", true)))
        return Listing(R.string.ci5_possible, "ff.garena.com")
    val key = dialKey(address).lowercase()
    if (key.all(Char::isDigit) && HomeCountry.iso != "TN") return null
    return entries[key]
}

fun directoryMatch(address: String?) = listing(address) != null

@Composable
fun senderTitle(address: String?, original: String, body: String = ""): String {
    val fallback = remember(address, original, HomeCountry.iso) { displayNameOrPhone(original, address.orEmpty()) }
    val item = remember(address, body, HomeCountry.iso) { listing(address, body) } ?: return fallback
    if (original.isNotBlank() && dialKey(original) != dialKey(address.orEmpty())) return original
    val title = androidx.compose.ui.res.stringResource(item.label)
    return if (address.orEmpty().any(Char::isDigit)) title + " · " + displayPhone(address.orEmpty()) else original
}

private val locks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
private val memory = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Uri?>>()

// Hosts are fixed constants. Never interpolate sender data, enable redirects or forward cookies.
private suspend fun lookup(context: Context, host: String): Uri? = locks.getOrPut(host) { Mutex() }.withLock {
    val now = System.currentTimeMillis()
    memory[host]?.takeIf { it.first > now }?.let { return@withLock it.second }
    val root = File(context.noBackupFilesDir, "sender-icons").apply { mkdirs() }
    val file = File(root, host + ".png")
    val failed = File(root, host + ".failed")
    val day = 86400000L
    if (now - file.lastModified() >= 90L * day && now - failed.lastModified() >= 30L * day) {
        try {
            val url = URL("https://" + host + "/favicon.ico")
            val connection = url.openConnection() as HttpsURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.setRequestProperty("Cookie", "")
            val bytes = try {
                check(connection.responseCode == 200)
                val buf = ByteArray(262145)
                var length = 0
                connection.inputStream.use { input ->
                    while (length < buf.size) {
                        val n = input.read(buf, length, buf.size - length)
                        if (n < 0) break
                        length += n
                    }
                }
                require(length in 1..262144)
                buf.copyOf(length)
            } finally { connection.disconnect() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outWidth in 1..512 && bounds.outHeight in 1..512)
            val bitmap = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
            val temp = File(root, host + ".tmp")
            temp.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            check(temp.renameTo(file))
            failed.delete()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { failed.writeText("") }
    }
    val uri = if (file.isFile) Uri.fromFile(file) else null
    memory[host] = (now + day) to uri
    uri
}

val LocalIcons = compositionLocalOf { false }
val LocalTags = compositionLocalOf<Map<Long, String>?> { null }

@Composable
fun senderIcon(address: String?, body: String = ""): Uri? {
    if (!LocalIcons.current) return null
    val host = remember(address, body, HomeCountry.iso) { listing(address, body)?.host } ?: return null
    val context = LocalContext.current.applicationContext
    return key(host) {
        produceState<Uri?>(null, host) {
            value = withContext(Dispatchers.IO) {
                try { lookup(context, host) } catch (_: java.io.IOException) { null }
            }
        }.value
    }
}
