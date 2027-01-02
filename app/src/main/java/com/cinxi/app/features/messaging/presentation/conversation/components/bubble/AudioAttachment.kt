@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.messaging.presentation.conversation.components.bubble

import android.annotation.SuppressLint
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cinxi.app.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.cinxi.app.core.ui.components.buttons.WavySlider
import com.cinxi.app.core.utils.toMediaTime
import com.sosauce.nekobites.animations.AnimatedDrawable
import com.sosauce.nekobites.animations.AnimatedDrawableFile
import com.sosauce.nekobites.animations.bouncySpec
import com.sosauce.nekobites.helpers.rememberInteractionSource
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

@SuppressLint("UnsafeOptInUsageError")
@Composable
fun AudioAttachment(
    audio: Uri,
    bubbleColor: Color
) {
    val context = LocalContext.current
    var tempSliderValue by remember { mutableStateOf<Float?>(null) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableStateOf<Float?>(null) }
    var isPlayerPlaying by remember { mutableStateOf(false) }
    var player by remember(audio) { mutableStateOf<ExoPlayer?>(null) }
    var requested by remember(audio) { mutableStateOf(false) }
    var failed by remember(audio) { mutableStateOf(false) }
    // The list can compose many off-screen rows. Only allocate a decoder on demand.
    DisposableEffect(audio) {
        onDispose { player?.release() }
    }

    fun togglePlayback() {
        try {
            val current = player ?: ExoPlayer.Builder(context.applicationContext).build().also { created ->
                player = created
                created.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        isPlayerPlaying = isPlaying
                        position = created.currentPosition.coerceAtLeast(0).toFloat()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            duration = created.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.toFloat()
                        }
                        if (playbackState == Player.STATE_ENDED) {
                            requested = false
                            position = duration ?: 0f
                        }
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        requested = playWhenReady && created.playbackState != Player.STATE_ENDED
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        requested = false
                        failed = true
                    }
                })
                created.setMediaItem(MediaItem.fromUri(audio))
            }
            if (requested) {
                current.pause()
                requested = false
            } else {
                failed = false
                if (current.playbackState == Player.STATE_ENDED) current.seekTo(0)
                if (current.playbackState == Player.STATE_IDLE) current.prepare()
                current.play()
                requested = true
            }
        } catch (_: RuntimeException) {
            player?.release()
            player = null
            requested = false
            isPlayerPlaying = false
            failed = true
        }
    }

    val contentColor = contentColorFor(bubbleColor)
    val playInteractionSource = rememberInteractionSource()
    val isPressed by playInteractionSource.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = bouncySpec()
    )
    val actionLabel = stringResource(when {
        failed -> R.string.retry
        requested -> R.string.ten_pause
        else -> R.string.ten_play
    })

    LaunchedEffect(player, isPlayerPlaying) {
        val current = player ?: return@LaunchedEffect
        while (isPlayerPlaying) {
            position = current.currentPosition.coerceAtLeast(0).toFloat()
            delay(1.seconds)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .widthIn(min = 270.dp)
            .background(bubbleColor, RoundedCornerShape(24.dp))
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                }
                .semantics { contentDescription = actionLabel }
                .clickable(
                    interactionSource = playInteractionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = { togglePlayback() }
                )
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(contentColor, CircleShape)
            )
            CompositionLocalProvider(LocalContentColor provides bubbleColor) {
                AnimatedDrawable(
                    drawable = AnimatedDrawableFile.PLAY,
                    atEnd = requested,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {
            if (failed) Text(stringResource(R.string.tap_to_retry),
                modifier = Modifier.clickable { togglePlayback() }, color = contentColor,
                style = MaterialTheme.typography.labelSmall)
            // recomposes the slider once the duration is set so it can have the proper value range
            key(duration) {
                WavySlider(
                    value = (tempSliderValue ?: position).coerceIn(0f, duration ?: 0f),
                    valueRange = 0f..(duration ?: 0f),
                    onValueChange = { if (duration != null) tempSliderValue = it },
                    onValueChangeFinished = {
                        tempSliderValue?.let {
                            player?.seekTo(it.toLong())
                            position = it
                        }
                        tempSliderValue = null
                    },
                    colors = SliderDefaults.colors(thumbColor = contentColor),
                    indicatorColor = contentColor,
                    trackColor = contentColor.copy(alpha = 0.24f),
                    isPlaying = isPlayerPlaying
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                AnimatedTime(
                    text = (tempSliderValue ?: position).toLong().toMediaTime(),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = contentColor
                )
                Spacer(Modifier.weight(1f))
                duration?.let { total ->
                    Text(
                        text = total.toLong().toMediaTime(),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = contentColor,
                        maxLines = 1,
                        modifier = Modifier
                            .background(contentColor.copy(alpha = 0.14f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

}

@Composable
private fun AnimatedTime(
    text: String,
    style: TextStyle,
    color: Color
) {
    Row {
        text.forEachIndexed { index, char ->
            key(index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        (slideInVertically(bouncySpec()) { it }) togetherWith
                                (slideOutVertically(bouncySpec()) { -it })
                    }
                ) { c ->
                    Text(
                        text = c.toString(),
                        style = style,
                        color = color
                    )
                }
            }
        }
    }
}
