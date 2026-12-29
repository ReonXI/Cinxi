package com.sosauce.cinnamon.features.messaging.presentation.conversation

import android.text.Html
import android.util.LruCache
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.*
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

// Only metadata and same-origin thumbnails. Only explicit previews can follow checked HTTPS redirects. No cookies or scripts.
internal data class SiteInfo(val title: String?,val description: String?,val image: android.graphics.Bitmap? = null,val destination: String? = null) {
    companion object {
        private val cache = object : LruCache<String,SiteInfo>(6144) {
            override fun sizeOf(key: String,value: SiteInfo) = 4 + (value.image?.allocationByteCount ?: 0) / 1024
        }
        private val slots = Semaphore(3)
        private val sensitive = Regex("""(?i)(unsubscribe|verify|login|reset|activate|password|magic[-_]?link|logout|confirm|cancel|optout|token|purchase|redeem)""")
        private fun publicAddress(address: InetAddress): Boolean {
            if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
                address.isSiteLocalAddress || address.isMulticastAddress) return false
            val bytes = address.address.map { it.toInt() and 255 }
            val a = bytes[0]
            val b = bytes[1]
            if (address is Inet6Address) return a in 32..63 && !(a == 32 && b in listOf(1,2))
            return a in 1..223 && !(a == 100 && b in 64..127) && !(a == 192 && b in listOf(0,88)) &&
                !(a == 198 && b in listOf(18,19,51)) && !(a == 203 && b == 0)
        }
        private class Redirect(val target: String): Exception()

        suspend fun fetch(url: URI, follow: Boolean = false): SiteInfo? = slots.withPermit {
            withContext(Dispatchers.IO) {
                var current = url
                val visited = mutableSetOf<String>()
                try {
                    for (hop in 0..4) {
                        ensureActive()
                        val host = current.host ?: break
                        if (!current.scheme.equals("https",true) || current.port !in listOf(-1,443) ||
                            current.rawUserInfo != null || !host.matches(Regex("""(?i)[a-z0-9.-]+\.[a-z]{2,63}""")) ||
                            host.endsWith(".local",true) || current.toASCIIString().length > 2048 ||
                            sensitive.containsMatchIn(current.path.orEmpty()) ||
                            sensitive.containsMatchIn(current.query.orEmpty()) ||
                            (current.rawQuery != null && !follow)) break
                        val ascii = URI(current.toASCIIString())
                        val path = ascii.rawPath.orEmpty().ifBlank { "/" } + (ascii.rawQuery?.let { "?$it" } ?: "")
                        if (!path.startsWith("/") || path.startsWith("//") || !visited.add(host+path)) break
                        val key = host+path
                        cache.get(key)?.let { return@withContext it }
                        val addresses = InetAddress.getAllByName(host)
                        if (addresses.isEmpty() || addresses.any { !publicAddress(it) }) break
                        val address = addresses.firstOrNull { it is Inet4Address } ?: addresses.first()
                        try {
                            val info = read(host,path,address).copy(destination=host)
                            if (info.title == null && info.description == null && info.image == null) break
                            if (ascii.rawQuery == null) cache.put(key,info)
                            return@withContext info
                        } catch (r: Redirect) {
                            if (!follow || hop == 4) break
                            current = current.resolve(r.target).normalize()
                        }
                    }
                    null
                } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            }
        }

        private fun request(host: String,path: String,address: InetAddress,image: Boolean): ByteArray? {
            val accept = if (image) "image/jpeg, image/png, image/webp" else "text/html"
            val data = ByteArray(if (image) 524288 else 65536)
            var used = 0
            // Pin the checked address while letting the platform authenticate the original DNS name.
            Socket().use { tcp ->
                tcp.connect(InetSocketAddress(address,443),2500)
                tcp.soTimeout = 2500
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket(tcp,host,443,true) as SSLSocket).use { tls ->
                    tls.soTimeout = 2500
                    tls.sslParameters = tls.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                    tls.startHandshake()
                    tls.outputStream.write(("GET $path HTTP/1.1\r\nHost: $host\r\nAccept: $accept\r\n" +
                        "Accept-Encoding: identity\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
                    val input = tls.inputStream
                    val until = android.os.SystemClock.elapsedRealtime() + 3500L
                    while (used < data.size && android.os.SystemClock.elapsedRealtime() < until) {
                        val n = input.read(data,used,data.size-used)
                        if (n <= 0) break
                        used += n
                        if (!image && String(data,0,used,Charsets.UTF_8).contains("</head>",true)) break
                    }
                }
            }
            val raw = String(data,0,used,Charsets.ISO_8859_1)
            val header = raw.substringBefore("\r\n\r\n","")
            if (!image && header.substringBefore('\n').split(' ').getOrNull(1) in setOf("301","302","303","307","308")) {
                val location = header.lineSequence().firstOrNull { it.startsWith("Location:",true) }
                    ?.substringAfter(':')?.trim()?.takeIf { it.length in 1..2048 } ?: return null
                throw Redirect(location)
            }
            if (!header.startsWith("HTTP/1.1 200 ") && !header.startsWith("HTTP/1.0 200 ")) return null
            val mime = header.lines().firstOrNull { it.startsWith("Content-Type:",true) }
                ?.substringAfter(':')?.substringBefore(';')?.trim()?.lowercase()
            if (if (image) mime !in listOf("image/jpeg","image/png","image/webp") else mime != "text/html") return null
            var offset = header.length + 4
            if (!header.contains("transfer-encoding: chunked",true)) return data.copyOfRange(offset,used)
            val out = java.io.ByteArrayOutputStream()
            while (offset < used) {
                val end = raw.indexOf("\r\n",offset)
                if (end < 0) break
                val length = raw.substring(offset,end).substringBefore(';').trim().toIntOrNull(16) ?: break
                if (length <= 0) break
                offset = end + 2
                val n = minOf(length,used-offset)
                out.write(data,offset,n)
                offset += n + 2
            }
            return out.toByteArray()
        }

        private fun thumbnail(host: String,path: String,address: InetAddress,src: String): android.graphics.Bitmap? {
            val u = URI("https://$host$path").resolve(src).normalize()
            if (!host.equals(u.host,true) || !u.scheme.equals("https",true) || u.port !in listOf(-1,443) ||
                u.rawUserInfo != null || u.rawQuery != null || sensitive.containsMatchIn(u.path.orEmpty())) return null
            val target = URI(u.toASCIIString()).rawPath ?: return null
            if (!target.startsWith("/") || target.startsWith("//") || target.length > 512 ||
                !Regex("""(?i)\.(png|jpe?g|webp)$""").containsMatchIn(target)) return null
            val bytes = request(host,target,address,true) ?: return null
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
            if (opts.outWidth !in 48..4096 || opts.outHeight !in 48..4096) return null
            opts.inJustDecodeBounds = false
            while (maxOf(opts.outWidth,opts.outHeight) / opts.inSampleSize.coerceAtLeast(1) > 512)
                opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1)*2
            return android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        }

        private fun read(host: String,path: String,address: InetAddress): SiteInfo {
            val head = request(host,path,address,false)?.toString(Charsets.UTF_8)?.substringBefore("</head>")
                ?: return SiteInfo(null,null)
            fun clean(value: String?) = value?.let {
                Html.fromHtml(it.take(550),Html.FROM_HTML_MODE_LEGACY).toString()
                    .replace(Regex("""[\p{Cc}\p{Cf}\s]+""")," ").trim().takeIf(String::isNotBlank)
            }
            val title = Regex("""(?is)<title[^>]*>([^<]{1,550})""").find(head)?.groupValues?.get(1)
            val meta = Regex("""(?i)<meta\s[^>]{1,950}>""").findAll(head).map { it.value }.toList()
            fun field(key: String) = meta.firstOrNull { it.contains("\"$key\"",true) || it.contains("'$key'",true) }
                ?.let { Regex("""(?i)content\s*=\s*["']([^"']+)""").find(it)?.groupValues?.get(1) }
            val image = (field("og:image") ?: field("twitter:image"))?.let {
                try { thumbnail(host,path,address,it) } catch (_: Exception) { null }
            }
            return SiteInfo(clean(field("og:title") ?: title),clean(field("og:description") ?: field("description")),image)
        }
    }
}
