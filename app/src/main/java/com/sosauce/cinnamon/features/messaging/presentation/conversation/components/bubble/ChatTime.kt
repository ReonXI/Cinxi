package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bubble

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import com.sosauce.cinnamon.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields

internal val LocalStamp=compositionLocalOf { "" }
internal val LocalMinute=staticCompositionLocalOf<State<Long>?> { null }

@Composable
internal fun clockText(ms:Long):String {
    val context=LocalContext.current
    val config=LocalConfiguration.current
    return remember(ms,config) { android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(ms)) }
}

@Composable
internal fun friendlyDate(ms:Long, compact:Boolean=false):String {
    val now=maxOf(LocalMinute.current?.value ?: 0L,System.currentTimeMillis())
    val locale=LocalConfiguration.current.locales[0]
    val zone=ZoneId.systemDefault()
    val date=Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days=today.toEpochDay()-date.toEpochDay()
    val minutes=(now-ms)/60000L
    if(days==0L && ms<=now && compact) return when {
        minutes<1 -> stringResource(R.string.time_now)
        minutes<60 -> stringResource(R.string.time_minutes,minutes.toInt())
        minutes<120 -> stringResource(R.string.time_hour)
        else -> stringResource(R.string.time_hours,(minutes/60).toInt())
    }
    val start=today.minusDays(today.get(WeekFields.of(locale).dayOfWeek()).toLong()-1)
    val weekday=date.format(DateTimeFormatter.ofPattern("EEEE",locale))
    return when {
        days==0L -> stringResource(R.string.b5_today)
        days==1L -> stringResource(R.string.b5_yesterday)
        days>1 && !date.isBefore(start) -> weekday
        days>1 && !date.isBefore(start.minusWeeks(1)) -> if(compact) stringResource(R.string.time_week)
            else stringResource(R.string.time_last,weekday)
        else -> date.format(DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(
            locale,if(compact && today.year==date.year) "MMMd" else "yMMMMd"),locale))
    }
}

// Reserve space for the clock only when both pieces fit. Never cover links or RTL glyphs.
@Composable
internal fun StampedText(color:Color,content:@Composable ()->Unit) {
    val stamp=LocalStamp.current
    Layout(content={
        Box { content() }
        if(stamp.isNotEmpty()) Text(stamp,style=MaterialTheme.typography.labelSmall,
            color=color.copy(alpha=.76f),maxLines=1)
    },modifier=Modifier.padding(horizontal=15.dp,vertical=8.dp)) { children,limits ->
        val loose=limits.copy(minWidth=0,minHeight=0)
        val text=children.first().measure(loose)
        val time=children.getOrNull(1)?.measure(loose)
        val together=text.width+7.dp.roundToPx()+(time?.width ?: 0)
        val inline=time!=null && together<=limits.maxWidth
        val w=if(inline) together else maxOf(text.width,time?.width ?: 0)
        val h=if(inline) maxOf(text.height,time?.height ?: 0) else text.height+(time?.height ?: 0)
        layout(w,h) {
            text.placeRelative(0,0)
            if(time!=null) time.placeRelative(w-time.width,h-time.height)
        }
    }
}

internal class ChatTail(private val outgoing:Boolean,private val first:Boolean):Shape {
    override fun createOutline(size:androidx.compose.ui.geometry.Size,layoutDirection:LayoutDirection,density:Density):Outline {
        val w=size.width
        val r=minOf(w/2,size.height/2,19f*density.density)
        val h=size.height-.28f*r
        val top=if(first) r else minOf(r,5f*density.density)
        val flip=outgoing != (layoutDirection==LayoutDirection.Rtl)
        fun x(v:Float)=if(flip) w-v else v
        val p=Path().apply {
            moveTo(x(top),0f)
            lineTo(x(w-r),0f)
            quadraticBezierTo(x(w),0f,x(w),r)
            lineTo(x(w),h-r)
            quadraticBezierTo(x(w),h,x(w-r),h)
            // Keep a shallow, swept tip below the rounded body, like the Ci mark.
            lineTo(x(1.18f*r),h)
            quadraticBezierTo(x(.99f*r),h,x(.86f*r),h-.06f*r)
            lineTo(x(.04f*r),h+.28f*r)
            lineTo(x(.36f*r),h-.22f*r)
            quadraticBezierTo(x(0f),h-.49f*r,x(0f),h-r)
            lineTo(x(0f),top)
            quadraticBezierTo(x(0f),0f,x(top),0f)
            close()
        }
        return Outline.Generic(p)
    }
}
