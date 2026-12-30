package com.cinxi.app.settings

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
    Topic(R.drawable.ic_screened,R.string.x17_calls,R.string.x17_calls_body,listOf(
        R.string.ten_symbols to R.string.ten_legend, R.string.x17_tile to R.string.x17_tile_body, R.string.x17_flip to R.string.x17_flip_body)),
    Topic(R.drawable.messages_filled,R.string.x17_sms,R.string.x17_sms_body,listOf(
        R.string.x17_search to R.string.x17_search_body, R.string.x17_priority to R.string.x17_priority_body)),
    Topic(R.drawable.ci_tile_off,R.string.tour65_style,R.string.tour65_style_body,listOf(
        R.string.tour65_music to R.string.tour65_music_body, R.string.tour65_lock to R.string.tour65_lock_body)),
    Topic(R.drawable.archive,R.string.x17_spam,R.string.x17_spam_body,listOf(
        R.string.x17_blocked to R.string.x17_blocked_body, R.string.x17_held to R.string.x17_held_body)),
    Topic(R.drawable.favorite_filled,R.string.x17_memory,R.string.x17_memory_body,listOf(
        R.string.x17_listen to R.string.x17_listen_body, R.string.x17_export to R.string.x17_export_body)),
    Topic(R.drawable.draw,R.string.x18_notes,R.string.ten_notestour,listOf(
        R.string.ten_brushes to R.string.ten_selectink,R.string.ten_voice to R.string.ten_speakhelp)),
    Topic(R.drawable.phone,R.string.x17_phone,R.string.x17_phone_body,listOf(
        R.string.x17_former to R.string.x17_former_body, R.string.x17_backup to R.string.x17_backup_body)),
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
                    val hero = (maxHeight * 0.32f).coerceIn(146.dp,250.dp)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = when (index) {
                            1, 4 -> colors.secondaryContainer
                            3 -> colors.tertiaryContainer
                            else -> colors.primaryContainer
                        }) {
                            Column(Modifier.fillMaxWidth().heightIn(min = hero).padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp,Alignment.CenterVertically)) {
                                Icon(painterResource(topic.icon),null,Modifier.size((hero * .18f).coerceIn(36.dp,60.dp)))
                                Text(stringResource(topic.title),style = MaterialTheme.typography.headlineMedium)
                                Text(stringResource(topic.body),style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        if (index == 0) com.sosauce.nekobites.components.settings.SettingsGroup(title = stringResource(R.string.privacy_tile)) {
                            AddTile()
                        }
                        if (index == topics.lastIndex) {
                            BatteryReview()
                            val fullScreen by rememberIncomingCallFullscreen()
                            CallAlertChecks(fullScreen)
                        }
                        topic.tips.forEach { (title,body) ->
                            var expanded by remember(title) { mutableStateOf(false) }
                            Surface(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.large,color = colors.surfaceContainer) {
                                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(title),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium,color = colors.primary)
                                        Text(if (expanded) "−" else "+",style = MaterialTheme.typography.titleLarge)
                                    }
                                    if (expanded) Text(stringResource(body),style = MaterialTheme.typography.bodyMedium)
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
            Text(stringResource(if (exempt) R.string.tour65_exempt else R.string.tour65_review))
            if (!exempt) OutlinedButton(onClick = {
                c.openSystemPage(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }) { Text(stringResource(R.string.tour65_button)) }
        }
    }
}
