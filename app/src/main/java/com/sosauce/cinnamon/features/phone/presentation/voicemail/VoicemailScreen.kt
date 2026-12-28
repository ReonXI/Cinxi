@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.features.phone.presentation.voicemail

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.RetainedEffect
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.ui.barsContentTransform
import com.sosauce.cinnamon.core.ui.components.SelectedBarSurface
import com.sosauce.cinnamon.core.ui.components.buttons.CuteNavigationButton
import com.sosauce.cinnamon.core.utils.selfAlignHorizontally
import com.sosauce.cinnamon.features.phone.domain.CuteVoicemail
import com.sosauce.nekobites.components.LoadingBox
import com.sosauce.nekobites.components.NoXFound
import com.sosauce.sweetselect.rememberSweetSelectState

@Composable
fun VoicemailScreen(
    state: VoicemailState,
    textFieldState: TextFieldState,
    onNavigateUp: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onDeleteVoicemails: (List<Long>) -> Unit
) {

    val context = LocalContext.current
    val listState = rememberLazyListState()
    val exoPlayer = retain {
        ExoPlayer
            .Builder(context.applicationContext)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
            }
    }
    var isVoicemailPlaying by remember { mutableStateOf(false) }
    var activeVoicemail by remember { mutableStateOf<CuteVoicemail?>(null) }
    val sweetSelectState = rememberSweetSelectState<CuteVoicemail>()



    RetainedEffect(exoPlayer) {

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                super.onIsPlayingChanged(isPlaying)
                isVoicemailPlaying = isPlaying
            }

        }
        exoPlayer.addListener(listener)

        onRetire {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AnimatedContent(
                targetState = sweetSelectState.isInSelectionMode,
                transitionSpec = { barsContentTransform }
            ) {
                if (it) {
                    SelectedBarSurface(
                        modifier = Modifier.selfAlignHorizontally(),
                        items = state.voicemails,
                        multiSelectState = sweetSelectState
                    ) {
                        Button(
                            onClick = {
                                val ids = sweetSelectState.selectedItems.map { it.id }
                                onDeleteVoicemails(ids)
                                sweetSelectState.clearSelected()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.delete),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp,vertical = 8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        androidx.compose.material3.IconButton(onClick = onNavigateUp) {
                            Icon(painterResource(R.drawable.back),androidx.compose.ui.res.stringResource(R.string.back))
                        }
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.material3.TextField(state = textFieldState,modifier = Modifier.weight(1f),
                            placeholder = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.ten_search)) },
                            shape = androidx.compose.foundation.shape.CircleShape,
                            lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                            colors = androidx.compose.material3.TextFieldDefaults.colors(
                                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
                    }
                }
            }
        }
    ) { paddingValues ->

        LoadingBox(
            isLoading = state.isLoading
        ) {
            LazyColumn(
                contentPadding = paddingValues,
                state = listState
            ) {
                if (state.voicemails.isNotEmpty()) {
                    items(
                        items = state.voicemails,
                        key = { it.id },
                        contentType = { "voicemail" }
                    ) { voicemail ->

                        val isSelected by sweetSelectState.isSelectedAsState(voicemail)

                        VoicemailItem(
                            modifier = Modifier.animateItem(),
                            onClick = {
                                if (sweetSelectState.isInSelectionMode) {
                                    sweetSelectState.toggle(voicemail)
                                }
                            },
                            onLongClick = { sweetSelectState.toggle(voicemail) },
                            voicemail = voicemail,
                            isSelected = isSelected,
                            isInSelectionMode = sweetSelectState.isInSelectionMode,
                            isPlaying = activeVoicemail == voicemail && isVoicemailPlaying,
                            onPlayPause = {
                                if (activeVoicemail != voicemail) {
                                    activeVoicemail = voicemail

                                    exoPlayer.setMediaItem(MediaItem.fromUri(voicemail.voicemail))
                                    exoPlayer.prepare()
                                    exoPlayer.play()
                                } else {
                                    if (isVoicemailPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        exoPlayer.play()
                                    }
                                }
                            },
                            onNavigate = onNavigate,
                            onDelete = { onDeleteVoicemails(listOf(voicemail.id)) }
                        )
                    }
                } else {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=32.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(R.drawable.voicemail),null,Modifier.size(46.dp),tint=MaterialTheme.colorScheme.primary)
                            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.no_voicemail_found),
                                style=MaterialTheme.typography.titleLarge)
                            if (textFieldState.text.isBlank()) {
                                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.ten_vminfo))
                                androidx.compose.material3.TextButton(onClick = {
                                    try { context.startActivity(android.content.Intent("android.telephony.action.CONFIGURE_VOICEMAIL")) }
                                    catch (_: RuntimeException) {
                                        runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)) }
                                    }
                                }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.ten_vmsetup)) }
                            }
                        }
                    }
                }
            }
        }
    }

}