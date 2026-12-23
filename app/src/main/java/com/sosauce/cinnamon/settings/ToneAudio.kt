package com.sosauce.cinnamon.settings

import android.content.ContentValues
import android.content.Context
import android.media.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object ToneAudio {
    fun duration(context: Context, source: Uri): Int {
        val info = MediaMetadataRetriever()
        try {
            info.setDataSource(context,source)
            return requireNotNull(info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))
                .toInt().also { require(it >= 1000) }
        } finally { info.release() }
    }

    // Bounded decoding. Seek close to the selection, then discard preroll by presentation time.
    suspend fun render(context: Context, source: Uri, fromMs: Int, lengthMs: Int, fadeMs: Int): File {
        require(fromMs >= 0 && lengthMs in 1000..30000)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context,source,null)
            val index = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            extractor.selectTrack(index)
            val startUs = fromMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val format = extractor.getTrackFormat(index)
            val codec = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            try {
                codec.configure(format,null,null,0)
                codec.start()
                val meta = MediaCodec.BufferInfo()
                var rate = 0
                var channels = 0
                var sentEnd = false
                var samples = ShortArray(0)
                var written = 0
                var idle = 0
                while (samples.isEmpty() || written < samples.size) {
                    currentCoroutineContext().ensureActive()
                    check(++idle < 500)
                    if (!sentEnd) {
                        val slot = codec.dequeueInputBuffer(10000L)
                        if (slot >= 0) {
                            val input = requireNotNull(codec.getInputBuffer(slot))
                            input.clear()
                            val n = extractor.readSampleData(input,0)
                            if (n < 0) {
                                codec.queueInputBuffer(slot,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sentEnd = true
                            } else {
                                codec.queueInputBuffer(slot,0,n,extractor.sampleTime,0)
                                extractor.advance()
                            }
                        }
                    }
                    val out = codec.dequeueOutputBuffer(meta,10000L)
                    if (out < 0) continue
                    try {
                        if (meta.size > 0) {
                            idle = 0
                            if (samples.isEmpty()) {
                                val pcm = codec.outputFormat
                                rate = pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                channels = pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                require(rate in 8000..96000 && channels in 1..8)
                                require(!pcm.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                                    pcm.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT)
                                samples = ShortArray((lengthMs.toLong() * rate / 1000L).toInt())
                            }
                            val data = requireNotNull(codec.getOutputBuffer(out)).order(ByteOrder.LITTLE_ENDIAN)
                            val frames = meta.size / (2 * channels)
                            val skip = (((startUs - meta.presentationTimeUs).coerceAtLeast(0L) * rate) / 1000000L)
                                .coerceAtMost(frames.toLong()).toInt()
                            data.position(meta.offset + skip * 2 * channels)
                            for (frame in skip until frames) {
                                if (written >= samples.size) break
                                var sum = 0
                                repeat(channels) { sum += data.short.toInt() }
                                samples[written++] = (sum / channels).toShort()
                            }
                        }
                    } finally { codec.releaseOutputBuffer(out,false) }
                    if (meta.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                require(rate > 0 && written >= rate / 2)
                val fade = (fadeMs * rate / 1000).coerceIn(0,written / 3)
                val size = 2 * (written - fade)
                val wav = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
                wav.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
                wav.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(2 * rate)
                    .putShort(2).putShort(16).put("data".toByteArray()).putInt(size)
                for (i in fade until written - fade) wav.putShort(samples[i])
                // Blend the end into the skipped intro. The next loop starts on the following sample.
                for (i in 0 until fade) {
                    val mix = i.toDouble() / (fade - 1).coerceAtLeast(1)
                    wav.putShort((samples[written - fade + i] * (1 - mix) + samples[i] * mix).toInt().toShort())
                }
                return File.createTempFile("tone_",".wav",context.cacheDir).also { it.writeBytes(wav.array()) }
            } finally { codec.release() }
        } finally { extractor.release() }
    }

    // The renderer always produces a 44-byte header followed by mono 16-bit PCM.
    fun seam(file: File): File {
        val raw = file.readBytes()
        val header = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val side = minOf(header.getInt(24) * 6, (raw.size - 44) / 4 * 2)
        header.putInt(4,36 + side * 2)
        header.putInt(40,side * 2)
        return File.createTempFile("join_",".wav",file.parentFile).also { result ->
            result.outputStream().use {
                it.write(raw,0,44)
                it.write(raw,raw.size - side,side)
                it.write(raw,44,side)
            }
        }
    }

    fun publish(context: Context, file: File): Uri {
        check(Build.VERSION.SDK_INT >= 29)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME,"Cinxi-${System.currentTimeMillis()}.wav")
            put(MediaStore.Audio.Media.MIME_TYPE,"audio/wav")
            put(MediaStore.Audio.Media.RELATIVE_PATH,Environment.DIRECTORY_RINGTONES + "/Cinxi/")
            put(MediaStore.Audio.Media.IS_RINGTONE,1)
            put(MediaStore.Audio.Media.IS_MUSIC,0)
            put(MediaStore.Audio.Media.IS_PENDING,1)
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,values))
        try {
            requireNotNull(resolver.openOutputStream(uri)).use { output -> file.inputStream().use { it.copyTo(output) } }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING,0)
            check(resolver.update(uri,values,null,null) == 1)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri,null,null)
            throw e
        }
    }
}
