package com.cinxi.app.settings

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import kotlinx.coroutines.launch
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.platform.LocalContext
import com.cinxi.app.core.datastore.rememberIncomingCallFullscreen

private data class Topic(val icon: Int, val title: Int, val body: Int, val tips: List<Pair<Int,Int>>)
private val topics = listOf(
    Topic(R.drawable.ci_launcher_off,R.string.x17_calls,R.string.x17_calls_body,listOf(
        R.string.ten_symbols to R.string.ten_legend, R.string.x17_flip to R.string.x17_flip_body)),
    Topic(R.drawable.messages_filled,R.string.x17_sms,R.string.x17_sms_body,listOf(
        R.string.x17_search to R.string.x17_search_body, R.string.x17_priority to R.string.x17_priority_body)),
    Topic(R.drawable.ci_tile_off,R.string.tour65_style,R.string.tour65_style_body,listOf(
        R.string.tour65_music to R.string.tour65_music_body, R.string.tour65_lock to R.string.tour65_lock_body)),
    Topic(R.drawable.archive,R.string.x17_spam,R.string.x17_spam_body,listOf(
        R.string.x17_blocked to R.string.x17_blocked_body, R.string.x17_held to R.string.x17_held_body)),
    Topic(R.drawable.favorite_filled,R.string.x17_memory,R.string.x17_memory_body,listOf(
        R.string.x17_listen to R.string.x17_listen_body, R.string.x17_export to R.string.x17_export_body)),
    Topic(R.drawable.draw,R.string.x18_notes,R.string.ten_notestour,listOf(
        R.string.ten_brushes to R.string.tools79, R.string.links79 to R.string.links_body79, R.string.here_action to R.string.here_body79, R.string.zoom75 to R.string.zoom_body79,
        R.string.timeline75 to R.string.timeline_body80,R.string.alarm_title80 to R.string.alarm_tip80,R.string.ten_voice to R.string.ten_speakhelp)),
    Topic(R.drawable.phone,R.string.x17_phone,R.string.x17_phone_body,listOf(
        R.string.settings to R.string.settings_body79, R.string.ci10_local to R.string.ci10_local_hint, R.string.x17_former to R.string.x17_former_body, R.string.x17_backup to R.string.x17_backup_body)),
    Topic(R.drawable.phone_filled,R.string.tour65_alerts,R.string.tour65_alerts_body,emptyList())
)

@Composable
internal fun Discover(modifier: Modifier = Modifier, done: () -> Unit) {
    val pager = rememberPagerState(pageCount = { topics.size })
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val page = pager.currentPage
    val last = page == topics.lastIndex
    fun move(to: Int) { scope.launch { pager.animateScrollToPage(to.coerceIn(topics.indices)) } }
    Box(modifier.fillMaxSize(),contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(stringResource(R.string.x16_guide),style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.x17_step,page + 1,topics.size),style = MaterialTheme.typography.labelMedium,color = colors.primary)
                }
                if (!last) TextButton(onClick = done) { Text(stringResource(R.string.x16_guide_skip)) }
                else Spacer(Modifier.height(48.dp))
            }
            LinearProgressIndicator(progress = { (page + 1f) / topics.size }, modifier = Modifier.fillMaxWidth())
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(),pageSpacing = 16.dp) { index ->
                val topic = topics[index]
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val hero = 170.dp
                    Column(Modifier.fillMaxSize().padding(vertical = 10.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.large, color = when (index) {
                            1, 4 -> colors.secondaryContainer
                            3 -> colors.tertiaryContainer
                            else -> colors.primaryContainer
                        }) {
                            Column(Modifier.fillMaxWidth().heightIn(min = hero).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp,Alignment.CenterVertically)) {
                                Icon(painterResource(topic.icon),null,Modifier.size((hero * .18f).coerceIn(36.dp,60.dp)))
                                Text(stringResource(topic.title),style = MaterialTheme.typography.headlineSmall)
                                Text(stringResource(topic.body),style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (index == 0) AddTile(guide = true)
                        if (index == topics.lastIndex) {
                            BatteryReview()
                            val fullScreen by rememberIncomingCallFullscreen()
                            CallAlertChecks(fullScreen,guide = true)
                        }
                        topic.tips.forEach { (title,body) ->
                            Surface(modifier = Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.large,color = colors.surfaceContainer) {
                                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(stringResource(title),style = MaterialTheme.typography.titleMedium,color = colors.primary)
                                    if (title == R.string.ten_symbols) {
                                        val dark = colors.surface.luminance() < .5f
                                        listOf(
                                            Triple(R.drawable.arrow_315,R.string.incoming,if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)),
                                            Triple(R.drawable.arrow_45,R.string.outgoing,if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)),
                                            Triple(R.drawable.call_missed,R.string.missed,colors.error),
                                            Triple(R.drawable.call_missed,R.string.ci_declined,if (dark) Color(0xFF85CBFF) else Color(0xFF005FA5)),
                                            Triple(R.drawable.ci_no_time83,R.string.no_time83,if(dark) Color(0xFFFFC16B) else Color(0xFF8C5000)),
                                            Triple(R.drawable.ci_cancel_setup,R.string.ci_cancel_setup,colors.onSurfaceVariant),
                                            Triple(R.drawable.ci_tile_on,R.string.b5_silent,Color(0xFF9082FF)),
                                            Triple(R.drawable.ci_tile_on,R.string.b5_reject,if (dark) Color(0xFFFF686F) else Color(0xFFC62828)),
                                            Triple(R.drawable.block,R.string.system72,colors.onSurfaceVariant)
                                        ).forEach { (symbol,label,tint) ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(painterResource(symbol),null,Modifier.size(22.dp),tint = tint)
                                                Text(stringResource(label),Modifier.padding(start = 10.dp),style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                        Text(stringResource(R.string.call_time83),Modifier.padding(top=8.dp),style=MaterialTheme.typography.bodySmall)
                                    } else Text(stringResource(body),style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                if (page > 0) TextButton(onClick = { move(page - 1) }) { Text(stringResource(R.string.back)) }
                Spacer(Modifier.weight(1f))
                Button(onClick = { if (last) done() else move(page + 1) }) {
                    Text(stringResource(if (last) R.string.x16_guide_start else R.string.next))
                }
            }
        }
    }
}

@Composable
private fun BatteryReview() {
    val c = LocalContext.current
    var exempt by remember { mutableStateOf(false) }
    LifecycleResumeEffect(c) {
        exempt = c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) == true
        onPauseOrDispose {}
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.tour65_battery), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (exempt) R.string.tour65_exempt else R.string.tour65_review),style = MaterialTheme.typography.bodyMedium)
            if (!exempt) OutlinedButton(onClick = {
                c.openSystemPage(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }) { Text(stringResource(R.string.tour65_button)) }
        }
    }
}

@Composable
internal fun GuideAction(title: String, description: String, onClick: () -> Unit) {
    Surface(onClick = onClick,modifier = Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
