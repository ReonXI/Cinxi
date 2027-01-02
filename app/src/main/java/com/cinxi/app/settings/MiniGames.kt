package com.cinxi.app.settings

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import kotlinx.coroutines.delay

private val titles = listOf(R.string.ten_says,R.string.ten_shh,R.string.ten_rush,R.string.dial_type_title)
private val hints = listOf(R.string.ten_repeat,R.string.ten_catch,R.string.ten_hit)

// Only the normal dialer's key views are shared. No numbers are written to its phone field.
internal class PadGame(val mode: Int,private val scores: SharedPreferences,val typing:TapType?,private val select: (Int) -> Unit) {
    val menu get() = mode == -1
    var score by mutableIntStateOf(0)
    var best by mutableIntStateOf(scores.getInt("best$mode",0))
    var running by mutableStateOf(false)
    var done by mutableStateOf(false)
    var showing by mutableStateOf(false)
    var target by mutableIntStateOf(0)
    var wrong by mutableIntStateOf(-1)
    var mistakes by mutableIntStateOf(0)
    var left by mutableIntStateOf(20)
    var round by mutableIntStateOf(0)
    var sequence by mutableStateOf(emptyList<Int>())
    var cursor by mutableIntStateOf(0)
    var deadline = 0L

    fun next() { target = (1..9).filter { it != target }.random() }
    fun start() {
        if (running || menu) return
        if(typing!=null) { typing.begin(); running=true; done=false; score=0; round++; return }
        mistakes = 0
        score = 0
        done = false
        wrong = -1
        cursor = 0
        left = 20
        round++
        showing = mode == 0
        if (showing) sequence = listOf((1..9).random()) else {
            deadline = SystemClock.elapsedRealtime()+20000L
            next()
        }
        running = true
    }
    fun finish() {
        done = true
        running = false
        showing = false
        target = 0
    }
    fun press(digit: Int) {
        if (showing) return
        if (menu && digit in 1..4) { select(digit-1); return }
        if (!menu && !running) return
        if (typing!=null) { typing.key(this,digit); return }
        if (!menu && mode != 0 && SystemClock.elapsedRealtime() >= deadline) { finish(); return }
        val expected = if (mode == 0) sequence.getOrNull(cursor) else target
        if (menu || digit != expected) {
            wrong = digit
            mistakes++
            if (mode == 0) finish()
            if (mode > 0) {
                score = (score-1).coerceAtLeast(0)
                deadline -= 2000L
                val remaining = (deadline-SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                left = ((remaining+999)/1000).toInt()
                if (remaining == 0L) finish()
            }
            return
        }
        wrong = -1
        if (mode == 0) {
            cursor++
            if (cursor < sequence.size) return
            cursor = 0
            showing = true
            sequence = sequence + (1..9).random()
        } else next()
        score++
        if (score > best) {
            best = score
            scores.edit().putInt("best$mode",best).apply()
        }
    }
}

@Composable
internal fun rememberPadGame(mode: Int,feedback: (Char) -> Unit,select: (Int) -> Unit): PadGame {
    val c = LocalContext.current
    val pad = remember(mode) {
        val prefs=c.getSharedPreferences("cinxi_games",0)
        val typing=if(mode==3) TapType(prefs,c.getString(R.string.dial_type_intro),c.getString(R.string.dial_type_words)) else null
        PadGame(mode,prefs,typing,select).apply { if (!menu) start() }
    }
    if(pad.typing!=null) {
        val game=pad.typing
        LaunchedEffect(pad) { game.markOpened() }
        LaunchedEffect(pad,pad.round,pad.running) {
            while(pad.running) {
                game.tick(pad)
                delay(40L)
            }
        }
        return pad
    }
    val beep by rememberUpdatedState(feedback)
    LaunchedEffect(pad,pad.mistakes) {
        if (pad.mistakes > 0) { delay(600); pad.wrong = -1 }
    }
    LaunchedEffect(pad,pad.running,pad.round,pad.sequence) {
        if (!pad.running) return@LaunchedEffect
        when (mode) {
            0 -> {
                delay(480)
                for (digit in pad.sequence) {
                    pad.target = digit
                    beep(digit.digitToChar())
                    delay(450)
                    pad.target = 0
                    delay(160)
                }
                pad.showing = false
            }
            1 -> while (pad.running) {
                delay((1500L-pad.score*45L).coerceAtLeast(440L))
                if (pad.running) pad.next()
            }
            else -> Unit
        }
    }
    LaunchedEffect(pad,pad.running,pad.round) {
        if (mode <= 0) return@LaunchedEffect
        while (pad.running) {
            val remaining = pad.deadline-SystemClock.elapsedRealtime()
            if (remaining <= 0) { pad.left = 0; pad.finish(); break }
            pad.left = ((remaining+999)/1000).toInt()
            delay(minOf(remaining,250L))
        }
    }
    return pad
}

@Composable
internal fun GameInfo(pad: PadGame,choose: (Int) -> Unit) {
    val c = LocalContext.current
    val records = remember { c.getSharedPreferences("cinxi_games",0) }
    val colors = MaterialTheme.colorScheme
    val short = listOf(R.string.ten_memoryrule,R.string.ten_hiderule,R.string.ten_speedrule,R.string.dial_type_rule)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp,vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp,Alignment.CenterVertically)) {
        if (pad.typing!=null) TapTypeCard(pad.typing,pad.done,pad.score)
        else if (pad.menu) titles.forEachIndexed { i,id ->
            Surface(onClick = { choose(i) },shape = RoundedCornerShape(19.dp),
                color = if (i == 0) colors.primaryContainer else colors.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp,vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(38.dp).background(colors.primary,RoundedCornerShape(13.dp)),contentAlignment = Alignment.Center) {
                        Text((i+1).toString(),style = MaterialTheme.typography.titleMedium,color = colors.onPrimary)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(id),style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(short[i]),style = MaterialTheme.typography.bodySmall)
                    }
                    val best = records.getInt("best"+i,0)
                    if (best > 0) Text("★ "+best,style = MaterialTheme.typography.labelMedium)
                    else Icon(painterResource(if (i == 1) R.drawable.ci_bubble_on else R.drawable.play),null,Modifier.size(25.dp))
                }
            }
        } else {
            Surface(shape = RoundedCornerShape(26.dp),color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(if (pad.wrong >= 0) R.drawable.ci_bubble_on else R.drawable.ci_bubble_off),
                            null,Modifier.size(46.dp),tint = colors.primary)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(titles[pad.mode]),style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(hints[pad.mode]),style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(pad.score.toString(),style = MaterialTheme.typography.headlineLarge,color = colors.primary)
                    }
                    if (pad.mode > 0) LinearProgressIndicator(progress = { pad.left/20f },modifier = Modifier.fillMaxWidth())
                    else Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(minOf(15,pad.sequence.size)) { i ->
                            Box(Modifier.size(10.dp).background(if (i < pad.cursor) colors.primary else colors.outlineVariant,
                                RoundedCornerShape(4.dp)))
                        }
                    }
                    if (pad.mode > 0) Text(stringResource(R.string.ten_penalty_hint),style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.ten_exit_hint),style = MaterialTheme.typography.labelMedium,color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun GameStatus(pad: PadGame) {
    val status = when {
        pad.menu -> return
        pad.typing!=null -> if(pad.typing.practice || pad.done) return else stringResource(R.string.ten_time,pad.typing.seconds)
        pad.done -> stringResource(R.string.ten_end_game,pad.score)
        !pad.running -> stringResource(titles[pad.mode])
        pad.mode > 0 && pad.wrong != -1 -> stringResource(R.string.ten_penalty)
        pad.mode != 0 -> stringResource(R.string.ten_time,pad.left)
        pad.showing -> stringResource(R.string.ten_watch)
        else -> stringResource(R.string.ten_turn)
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp),contentAlignment = Alignment.Center) {
        Text(status,style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun GameActions(pad: PadGame,close: () -> Unit,menu: () -> Unit) {
    val exitLabel = stringResource(R.string.ten_exit_game)
    val hint = if (pad.wrong != -1) stringResource(R.string.ten_wrong_key) else ""
    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = close,modifier = Modifier.size(52.dp).semantics {
            contentDescription = exitLabel
            stateDescription = hint
            role = Role.Button
        }) {
            com.cinxi.app.features.phone.presentation.dialer.DialCat("",Modifier.size(48.dp),pad.wrong != -1,true)
        }
        Box(Modifier.weight(1f),contentAlignment = Alignment.Center) {
            if (!pad.menu && !pad.running) Button(onClick = pad::start) {
                Text(stringResource(if (pad.done) R.string.ten_again else R.string.ten_start))
            } else if (!pad.menu && pad.typing?.practice!=true) {
                Text(stringResource(R.string.ten_score,pad.score,pad.best),style = MaterialTheme.typography.labelMedium)
            }
        }
        if (!pad.menu) TextButton(onClick = menu) { Text(stringResource(R.string.ten_change_game)) }
        else Spacer(Modifier.width(52.dp))
    }
}
