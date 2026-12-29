package com.sosauce.cinnamon.features.phone.presentation.dialer

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.dataStore
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun specialEnabled(): Boolean? {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    return produceState<Boolean?>(null,app) {
        try {
            app.dataStore.data.collectLatest { value = it[PreferencesKeys.SPECIAL_DIAL] != false }
        } catch (_: java.io.IOException) { value = true }
    }.value
}

@Composable
internal fun DialCat(digits: String,modifier: Modifier,shush: Boolean = false,playing: Boolean = false,complete: Boolean = false) {
    var previous by remember { mutableStateOf(digits) }
    var mistake by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val tilt = remember { Animatable(0f) }
    val wink = remember { Animatable(0f) }
    val awake = digits.startsWith("*#")
    LaunchedEffect(digits) {
        val added = digits.length > previous.length && digits.startsWith(previous)
        previous = digits
        mistake = false
        tilt.snapTo(0f)
        wink.snapTo(0f)
        if (!added) return@LaunchedEffect
        if (awake && !com.sosauce.cinnamon.features.incall.isGamePrefix(digits)) {
            mistake = true
            kotlinx.coroutines.delay(540L)
            mistake = false
        } else if (digits == "24694" || digits == "*#") {
            wink.animateTo(1f,tween(70))
            kotlinx.coroutines.delay(105)
            wink.animateTo(0f,tween(85))
        } else if (awake) {
            tilt.animateTo(if (digits.length % 2 == 0) -8f else 8f,tween(80))
            tilt.animateTo(0f,tween(125))
        }
    }
    val hop = remember { Animatable(0f) }
    LaunchedEffect(complete) {
        hop.snapTo(0f)
        if (complete) {
            hop.animateTo(1f,tween(125))
            hop.animateTo(0f,tween(195))
        }
    }
    val quiet = !complete && (mistake || shush)
    LaunchedEffect(quiet) {
        shake.snapTo(0f)
        if (quiet) {
            shake.animateTo(-2.5f,tween(65))
            shake.animateTo(2.5f,tween(85))
            shake.animateTo(0f,tween(70))
        }
    }
    val color = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.surface
    Box(modifier.graphicsLayer {
        translationX = shake.value.dp.toPx()
        translationY = -5.dp.toPx() * hop.value
        scaleX = 1f + hop.value * .08f
        scaleY = scaleX
        rotationZ = tilt.value
        alpha = if (playing || quiet || complete) 1f else if (awake || digits == "24694") .90f else .46f
    }) {
        Icon(painterResource(if (quiet) R.drawable.ci_bubble_on else R.drawable.ci_bubble_off),null,Modifier.fillMaxSize(),tint = color)
        Canvas(Modifier.fillMaxSize()) {
            if (complete) {
                val u = size.width / 100f
                drawCircle(bg,20*u,Offset(79*u,78*u))
                drawCircle(color,16*u,Offset(79*u,78*u))
                drawLine(bg,Offset(71*u,78*u),Offset(77*u,84*u),4*u,StrokeCap.Round)
                drawLine(bg,Offset(77*u,84*u),Offset(87*u,72*u),4*u,StrokeCap.Round)
            } else if (!quiet && wink.value > .5f) {
                val u = size.width/100
                drawCircle(color,9*u,Offset(66.7f*u,46*u))
                drawLine(bg,Offset(61*u,46*u),Offset(72*u,46*u),4*u,StrokeCap.Round)
            }
        }
    }
}

// Advisory only. Never delay or disable an ordinary call, including short and emergency numbers.
internal enum class NumberHint { NONE, COMPLETE, INVALID }

@Composable
internal fun numberHint(digits: String): NumberHint {
    val region = com.sosauce.cinnamon.core.utils.HomeCountry.iso
    var hint by remember(digits) { mutableStateOf(NumberHint.NONE) }
    var last by remember { mutableStateOf(digits) }
    LaunchedEffect(digits,region) {
        val added = digits.length > last.length && digits.startsWith(last)
        last = digits
        hint = NumberHint.NONE
        if (!added) return@LaunchedEffect
        val raw = digits.filterNot { it.isWhitespace() || it in "().-" }
        if (raw.count(Char::isDigit) < 7 || raw.removePrefix("+").any { !it.isDigit() }) return@LaunchedEffect
        val local = when {
            raw.startsWith("+216") -> raw.drop(4)
            raw.startsWith("00216") -> raw.drop(5)
            region.equals("TN",true) && !raw.startsWith("+") && !raw.startsWith("00") -> raw
            else -> null
        }
        val result = if (local != null) {
            when {
                local.length == 8 -> NumberHint.COMPLETE
                local.length > 8 -> NumberHint.INVALID
                else -> NumberHint.NONE
            }
        } else {
            kotlinx.coroutines.delay(210L)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching {
                    when (com.sosauce.cinnamon.features.contacts.presentation.editor.checkLine(raw,region).label) {
                        R.string.ten_valid -> NumberHint.COMPLETE
                        R.string.ten_long -> NumberHint.INVALID
                        else -> NumberHint.NONE
                    }
                }.getOrDefault(NumberHint.NONE)
            }
        }
        if (result != NumberHint.NONE) {
            hint = result
            kotlinx.coroutines.delay(720L)
            hint = NumberHint.NONE
        }
    }
    return hint
}
