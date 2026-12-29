package com.sosauce.cinnamon.features.messaging.presentation

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.sosauce.cinnamon.R
import java.io.File
import java.nio.ByteOrder
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs
import kotlin.math.sqrt

private const val BARS = 36
private data class Envelope(val ms:Long, val bars:FloatArray)
private val previews = LruCache<String,Envelope>(96)
private val decodeLock = Mutex()

// Decode one visible note at a time. Keep only its peaks, never a second audio file.
private suspend fun envelope(file:File,key:String):Envelope = withContext(Dispatchers.IO) {
    decodeLock.withLock {
        previews.get(key)?.let { return@withLock it }
        val extractor=MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val track=(0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true
            }
            extractor.selectTrack(track)
            val format=extractor.getTrackFormat(track)
            val length=format.getLong(MediaFormat.KEY_DURATION)
            require(length>0)
            val codec=MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            try {
                codec.configure(format,null,null,0)
                codec.start()
                val peaks=IntArray(BARS)
                val info=MediaCodec.BufferInfo()
                var inputDone=false
                var idle=0
                var rate=0
                var channels=0
                var sampleWindow=0
                while(true) {
                    currentCoroutineContext().ensureActive()
                    check(++idle<300)
                    if(!inputDone) {
                        val slot=codec.dequeueInputBuffer(5000L)
                        if(slot>=0) {
                            val buf=requireNotNull(codec.getInputBuffer(slot))
                            buf.clear()
                            val n=extractor.readSampleData(buf,0)
                            if(n<0) {
                                codec.queueInputBuffer(slot,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone=true
                            } else {
                                codec.queueInputBuffer(slot,0,n,extractor.sampleTime,0)
                                extractor.advance()
                            }
                        }
                    }
                    val out=codec.dequeueOutputBuffer(info,5000L)
                    if(out<0) continue
                    val timestamp=info.presentationTimeUs
                    try {
                        if(info.size>0) {
                            idle=0
                            if(rate==0) {
                                val pcm=codec.outputFormat
                                rate=pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                channels=pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                require(rate>0 && channels>0)
                                require(!pcm.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                                    pcm.getInteger(MediaFormat.KEY_PCM_ENCODING)==AudioFormat.ENCODING_PCM_16BIT)
                            }
                            val data=requireNotNull(codec.getOutputBuffer(out)).order(ByteOrder.LITTLE_ENDIAN)
                            data.position(info.offset)
                            for(i in 0 until info.size/(2*channels)) {
                                var peak=0
                                repeat(channels) { peak=maxOf(peak,abs(data.short.toInt())) }
                                val us=timestamp+i*1000000L/rate
                                val cell=((us.toDouble()/length)*BARS).toInt().coerceIn(0,BARS-1)
                                peaks[cell]=maxOf(peaks[cell],peak)
                            }
                        }
                    } finally { codec.releaseOutputBuffer(out,false) }
                    if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    // For long recordings sample a short section from each interval.
                    if(length>90000000L && timestamp>=length/BARS*sampleWindow+250000L) {
                        if(++sampleWindow>=BARS) break
                        extractor.seekTo(length/BARS*sampleWindow,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        codec.flush()
                        inputDone=false
                    }
                }
                val max=peaks.maxOrNull()?.coerceAtLeast(1) ?: 1
                Envelope((length/1000).coerceAtLeast(1),FloatArray(BARS) { sqrt(peaks[it].toFloat()/max) })
                    .also { previews.put(key,it) }
            } finally { codec.release() }
        } finally { extractor.release() }
    }
}

private fun clock(ms:Long):String {
    val seconds=ms.coerceAtLeast(0)/1000
    return "%d:%02d".format(seconds/60,seconds%60)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun VoiceCard(dir:File,active:Boolean,revision:Int,clip:Clip,onPlay:(Boolean)->Unit) {
    val context=LocalContext.current
    val file=remember(dir,clip.id) { File(dir,clip.id) }
    val key=remember(dir,revision) { "${file.path}:${file.length()}:${file.lastModified()}" }
    val play by rememberUpdatedState(onPlay)
    val wave by produceState<Envelope?>(null,key) {
        value=try { envelope(file,key) } catch(e:CancellationException) { throw e } catch(_:Exception) { null }
    }
    var position by remember(key) { mutableLongStateOf(0L) }
    var duration by remember(key) { mutableLongStateOf(0L) }
    var speed by remember(key) { mutableFloatStateOf(clip.rate) }
    var engine by remember(key) { mutableStateOf<ExoPlayer?>(null) }
    val total=duration.takeIf { it>0 } ?: wave?.ms ?: 0L
    val ratio=if(total>0) (position.toFloat()/total).coerceIn(0f,1f) else 0f
    if(active) {
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { play(false) }
        DisposableEffect(key) {
            val player=ExoPlayer.Builder(context.applicationContext).build()
            engine=player
            val listener=object:Player.Listener {
                override fun onPlaybackStateChanged(state:Int) {
                    if(player.duration>0) duration=player.duration
                    if(state==Player.STATE_ENDED) { position=0; play(false) }
                }
                override fun onPlayerError(error:PlaybackException) {
                    play(false)
                    Toast.makeText(context,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
                }
                override fun onPlayWhenReadyChanged(ready:Boolean,reason:Int) {
                    if(!ready) play(false)
                }
            }
            player.addListener(listener)
            player.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true)
            player.setHandleAudioBecomingNoisy(true)
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)),position)
            player.setPlaybackSpeed(speed)
            player.prepare()
            player.play()
            onDispose {
                player.removeListener(listener)
                player.release()
                engine=null
                play(false)
            }
        }
        LaunchedEffect(key) {
            while(true) {
                engine?.let { if(it.playbackState==Player.STATE_READY) position=it.currentPosition }
                delay(80)
            }
        }
    }
    fun seek(fraction:Float) {
        if(total<=0) return
        position=(fraction.coerceIn(0f,1f)*total).toLong().coerceAtMost(total-1)
        engine?.seekTo(position)
    }
    val colors=MaterialTheme.colorScheme
    val seekLabel=stringResource(R.string.voice_scrub20) + if(total>0) " " + clock(total) else ""
    var rates by remember(key) { mutableStateOf(false) }
    // The first 48 dp belong to the transport. Map the entire track onto the exposed bars.
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
    Box(Modifier.fillMaxWidth()) {
        val bars=wave?.bars
        Canvas(Modifier.fillMaxWidth().height(48.dp)) {
            val start=48.dp.toPx().coerceAtMost(size.width)
            val span=size.width-start
            val count=(span/3.dp.toPx()).toInt().coerceIn(1,BARS)
            val step=span/count
            val pending=colors.onPrimaryContainer.copy(alpha=if(position>0) .34f else .73f)
            // A muted continuation behind the floating button connects it to the waveform.
            drawLine(pending.copy(alpha=.28f),Offset(0f,center.y),Offset(start,center.y),2.dp.toPx())
            repeat(count) { i ->
                val x=start+(i+.5f)*step
                var peak=0f
                if(bars!=null) {
                    for(j in (i*BARS/count) until ((i+1)*BARS/count)) {
                        peak=maxOf(peak,bars[j])
                    }
                }
                val h=1.dp.toPx()+peak*size.height*.40f
                val tint=if(x<=start+span*ratio) colors.onPrimaryContainer else pending
                drawLine(tint,Offset(x,center.y-h),Offset(x,center.y+h),step*.60f,StrokeCap.Round)
            }
        }
        Row(Modifier.fillMaxWidth().height(48.dp)) {
            Box(Modifier.size(48.dp),contentAlignment=Alignment.Center) {
                Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                    role=Role.Button,onClick={ play(!active) },
                    onLongClickLabel=stringResource(R.string.voice_rate21),
                    onLongClick={ rates=true }
                ),contentAlignment=Alignment.Center) {
                    Box(Modifier.size(40.dp).background(colors.primary,CircleShape),contentAlignment=Alignment.Center) {
                        Icon(painterResource(if(active) R.drawable.pause else R.drawable.play),
                            stringResource(if(active) R.string.voice_pause20 else R.string.voice_resume20),
                            tint=colors.onPrimary)
                    }
                }
                DropdownMenu(expanded=rates,onDismissRequest={ rates=false }) {
                    listOf(1f,1.5f,2f).forEach { rate ->
                        DropdownMenuItem(text={ Text(stringResource(R.string.voice_speed20,rate.toString())) },
                            trailingIcon={ if(rate==speed) Icon(painterResource(R.drawable.check),null) },
                            onClick={
                                rates=false
                                speed=rate
                                engine?.setPlaybackSpeed(rate)
                            })
                    }
                }
            }
            Spacer(Modifier.weight(1f).height(48.dp).semantics {
                contentDescription=seekLabel
                progressBarRangeInfo=ProgressBarRangeInfo(ratio,0f..1f)
                setProgress { seek(it); total>0 }
            }.pointerInput(total) {
                detectTapGestures { if(size.width>0) seek(it.x/size.width) }
            })
        }
    }
    }
}
