package com.cinxi.app.core.utils

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.cinxi.app.R
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private data class Listing(val label: Int, val host: String? = null)
private val tunisian = buildMap<String, Listing> {
    fun add(label: Int, host: String?, vararg addresses: String) {
        val listing = Listing(label, host)
        addresses.forEach { put(if (it.length == 8 && it.all(Char::isDigit)) "+216$it" else dialKey(it).lowercase(), listing) }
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
    add(R.string.ci11_bac,null,"85005")
    add(R.string.ci11_defence,null,"min.Defense")
    add(R.string.ci11_consult,null,"e-istichara")
    add(R.string.ci11_bh,"www.bhbank.tn","1800","71126000","71001800","BH Bank")
    add(R.string.beta_attijari, "www.attijaribank.com.tn", "71111300")
    add(R.string.beta_amen, "www.amenbank.com.tn", "71148888", "71148000")
    add(R.string.beta_uib, "www.uib.com.tn", "81102525")
    add(R.string.ci11_biat,"www.biat.com.tn","31311818","BIAT")
    add(R.string.ci11_topnet,"www.topnet.tn","71111000","Topnet")
    add(R.string.ci11_cnss,null,"CNSS")
    add(R.string.ci11_cnam,null,"CNAM")
    add(R.string.ci11_cnrps,null,"CNRPS")
    add(R.string.ci11_d17,"www.poste.tn","D17")
    add(R.string.cinxi_orange,"www.orange.tn","1151","31111151")
}

private val global = buildMap<String, Listing> {
    fun add(label: Int, host: String, vararg addresses: String) {
        addresses.forEach { put(it.lowercase(), Listing(label,host)) }
    }
    add(R.string.ci11_google,"www.google.com","Google","Google Auth","GoogleVerify")
    add(R.string.ci11_ms,"www.microsoft.com","Microsoft","MSFT")
    add(R.string.ci11_apple,"www.apple.com","Apple","Apple ID")
    add(R.string.ci11_whatsapp,"www.whatsapp.com","WhatsApp")
    add(R.string.ci11_meta,"www.facebook.com","Meta")
    add(R.string.ci11_facebook,"www.facebook.com","Facebook")
    add(R.string.ci11_insta,"www.instagram.com","Instagram")
    add(R.string.ci11_amazon,"www.amazon.com","Amazon")
    add(R.string.ci11_paypal,"www.paypal.com","PayPal")
    add(R.string.ci11_telegram,"telegram.org","Telegram")
    add(R.string.ci11_discord,"discord.com","Discord")
    add(R.string.ci11_signal,"signal.org","Signal")
    add(R.string.ci5_steam, "store.steampowered.com", "Steam","Steam Guard")
}

private fun listing(address: String?): Listing? {
    if (address.isNullOrBlank()) return null
    val raw = address.trim().lowercase()
    global[raw]?.let { return it }
    val key = dialKey(raw)
    if (key.startsWith("+216") || HomeCountry.iso == "TN") tunisian[key]?.let { return it }
    if (key in com.cinxi.app.core.repository.SimCountry.emergencyLines.value)
        return Listing(R.string.ci11_emergency)
    return null
}

/** Only full Tunisian public numbers on the call screen. Never infer trust from a match. */
internal fun publicCallLabel(address: String): Int? {
    val key = dialKey(address)
    if (key.length != 12 || !key.startsWith("+216") || !key.drop(4).all(Char::isDigit)) return null
    return tunisian[key]?.label
}

fun directoryMatch(address: String?) = listing(address) != null

@Composable
fun DirectoryProfile(address: String) {
    val item = listing(address) ?: return
    var show by remember(address) { mutableStateOf(false) }
    val title = androidx.compose.ui.res.stringResource(item.label)
    androidx.compose.material3.Surface(onClick = { show = true },
        shape = androidx.compose.material3.MaterialTheme.shapes.small,
        color = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer) {
        androidx.compose.material3.Text(
            androidx.compose.ui.res.stringResource(R.string.ci11_directory),
            modifier = androidx.compose.ui.Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
    }
    if (show) androidx.compose.material3.AlertDialog(onDismissRequest = { show = false },
        title = { androidx.compose.material3.Text(title) },
        text = { androidx.compose.material3.Text(listOfNotNull(address,item.host,
            androidx.compose.ui.res.stringResource(R.string.ci11_warning)).joinToString("\n\n")) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { show = false }) {
            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(android.R.string.ok))
        } })
}

@Composable
fun senderTitle(address: String?, original: String, body: String = ""): String {
    val fallback = remember(address, original, HomeCountry.iso) { displayNameOrPhone(original, address.orEmpty()) }
    if (address.isNullOrBlank()) return fallback
    if (original.isNotBlank() && dialKey(original) != dialKey(address)) return fallback
    if (com.cinxi.app.features.messaging.data.model.opaqueSender(address))
        return androidx.compose.ui.res.stringResource(R.string.ci11_unknown_sender) + " · …" + address.takeLast(5)
    val item = listing(address) ?: return fallback
    val title = androidx.compose.ui.res.stringResource(item.label)
    return if (address.all { it.isDigit() || it in " +().-" }) title + " · " + displayPhone(address) else title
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
    val host = remember(address, body, HomeCountry.iso) { listing(address)?.host } ?: return null
    val context = LocalContext.current.applicationContext
    return key(host) {
        produceState<Uri?>(null, host) {
            value = withContext(Dispatchers.IO) {
                try { lookup(context, host) } catch (_: java.io.IOException) { null }
            }
        }.value
    }
}

// Outgoing UI only. A matching caller ID never establishes identity.
internal fun emergencyTitle(address: String): Int? {
    val key = dialKey(address)
    if (HomeCountry.iso == "TN" && key in setOf("190","193","194","197","198"))
        return tunisian[key]?.label
    return if (key in com.cinxi.app.core.repository.SimCountry.emergencyLines.value) R.string.ci11_emergency else null
}
