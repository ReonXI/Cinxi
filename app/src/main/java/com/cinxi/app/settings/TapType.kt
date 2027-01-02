package com.cinxi.app.settings

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import kotlin.math.*

private const val INTRO = "tap_type_opened"
private val keys = listOf(" ","","abc","def","ghi","jkl","mno","pqrs","tuv","wxyz")

internal class TapType(private val prefs:SharedPreferences, phrase:String, pool:String) {
    private fun clean(value:String) = value.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    private val intro=clean(phrase).joinToString(" ")
    private val words=clean(pool).distinct().ifEmpty { listOf("pen","cup") }
    private val bag=mutableListOf<String>()
    var practice by mutableStateOf(intro.isNotEmpty() && !prefs.getBoolean(INTRO,false))
    var celebrate by mutableStateOf(false)
    var prompt by mutableStateOf("")
    var position by mutableIntStateOf(0)
    var seconds by mutableIntStateOf(30)
    var pending by mutableStateOf("")
    private var keyIndex=-1
    private var taps=0
    private var commitAt=0L
    private var deadline=0L
    private var right=0
    private var misses=0
    val rate get()=right*2
    val accuracy get()=100*right/maxOf(1,right+misses)
    val grade get()=when(rate*accuracy/100) {
        in 90..Int.MAX_VALUE -> "A"
        in 60..89 -> "B"
        in 36..59 -> "C"
        in 18..35 -> "D"
        else -> "E"
    }

    fun markOpened() {
        if(practice) prefs.edit().putBoolean(INTRO,true).apply()
    }
    private fun another() {
        if(bag.isEmpty()) {
            bag.addAll(words.shuffled())
            if(bag.size>1 && bag.last()==prompt) java.util.Collections.swap(bag,0,bag.lastIndex)
        }
        prompt=bag.removeAt(bag.lastIndex)
        position=0
    }
    private fun clear() { keyIndex=-1; pending=""; taps=0 }
    fun begin() {
        clear()
        seconds=30
        right=0
        misses=0
        position=0
        if(practice) prompt=intro else {
            another()
            deadline=SystemClock.elapsedRealtime()+30000L
        }
    }
    private fun confirm(pad:PadGame,now:Long) {
        val ch=pending.firstOrNull() ?: return
        val digit=keyIndex
        clear()
        if(prompt[position]!=ch) {
            pad.wrong=digit
            if(!practice) misses++
            return
        }
        pad.wrong=-1
        position++
        if(!practice) right++
        if(position<prompt.length) return
        if(practice) {
            celebrate=true
            deadline=now+1450L
        } else {
            pad.score++
            if(pad.score>pad.best) {
                pad.best=pad.score
                prefs.edit().putInt("best3",pad.best).apply()
            }
            another()
        }
    }
    fun tick(pad:PadGame, now:Long=SystemClock.elapsedRealtime()) {
        if(celebrate) {
            if(now>=deadline) { celebrate=false; practice=false; begin() }
            return
        }
        if(!practice && now>=deadline) {
            confirm(pad,now)
            seconds=0
            pad.wrong=-1
            pad.finish()
            return
        }
        if(!practice) seconds=((deadline-now+999)/1000).toInt()
        if(keyIndex>=0 && now>=commitAt) confirm(pad,now)
    }
    fun key(pad:PadGame,digit:Int) {
        val now=SystemClock.elapsedRealtime()
        tick(pad,now)
        if(!pad.running || celebrate) return
        if(digit==-2) { clear(); pad.wrong=-1; return }
        if(digit==-3) { confirm(pad,now); return }
        if(digit !in keys.indices || digit==1) return
        if(keyIndex!=digit) confirm(pad,now)
        if(celebrate) return
        pad.wrong=-1
        keyIndex=digit
        val letters=keys[digit]
        pending=letters[taps++ % letters.length].toString()
        commitAt=now+650L
        if(digit==0) confirm(pad,now)
    }
}

@Composable
internal fun TapTypeCard(game:TapType,done:Boolean,score:Int) {
    val colors=MaterialTheme.colorScheme
    Surface(shape=MaterialTheme.shapes.extraLarge,color=colors.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            when {
                game.celebrate -> MelonBurst()
                done -> {
                    Text(stringResource(R.string.dial_type_grade,game.grade),style=MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.dial_type_stats,score,game.rate,game.accuracy),style=MaterialTheme.typography.bodyMedium)
                }
                else -> {
                    Text(stringResource(if(game.practice) R.string.dial_type_hint else R.string.dial_type_title),
                        style=MaterialTheme.typography.labelLarge,color=colors.primary)
                    if(!game.practice) LinearProgressIndicator(progress={game.seconds/30f},modifier=Modifier.fillMaxWidth())
                    Text(buildAnnotatedString {
                        val pos=game.position
                        withStyle(SpanStyle(color=colors.primary)) { append(game.prompt.take(pos)) }
                        withStyle(SpanStyle(background=colors.primaryContainer,color=colors.onPrimaryContainer,
                            textDecoration=TextDecoration.Underline)) {
                            append(if(game.prompt[pos]==' ') "␣" else game.prompt[pos].toString())
                        }
                        append(game.prompt.drop(pos+1))
                    },style=MaterialTheme.typography.headlineMedium)
                    Text(game.pending.ifEmpty { "·" },style=MaterialTheme.typography.titleLarge,
                        color=if(game.pending.isNotEmpty() && game.pending.first()!=game.prompt[game.position]) colors.error else colors.primary)
                    Text(stringResource(R.string.dial_type_help),style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun MelonBurst() {
    val motion=remember { Animatable(0f) }
    LaunchedEffect(Unit) { motion.animateTo(1f,tween(1350,easing=LinearEasing)) }
    Canvas(Modifier.fillMaxWidth().height(142.dp)) {
        val t=motion.value
        val r=size.minDimension*.35f*min(1f,5*t)
        val pivot=center-Offset(0f,r*(.38f+.18f*sin(t*PI.toFloat())))
        val rind=Color(0xFF16834D)
        val fruit=Color(0xFFE63645)
        for(i in 0..17) {
            val a=i*PI.toFloat()/9
            val pos=center+Offset(cos(a),sin(a))*r*(1f+1.25f*t)+Offset(0f,r*t*t*.45f)
            drawCircle(if(i%2==0) rind else fruit,r*.055f,pos,alpha=1f-t)
        }
        fun slice(radius:Float,color:Color) {
            drawArc(color,0f,180f,true,pivot-Offset(radius,radius),androidx.compose.ui.geometry.Size(radius*2,radius*2))
        }
        slice(r,rind)
        slice(.88f*r,Color.White)
        slice(.80f*r,fruit)
        for(i in 1..5) {
            val a=i*PI.toFloat()/6
            drawCircle(Color.Black,.046f*r,pivot+Offset(cos(a),sin(a))*r*.55f)
        }
    }
}
