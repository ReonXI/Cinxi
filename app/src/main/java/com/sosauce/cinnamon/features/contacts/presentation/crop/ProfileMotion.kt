@file:Suppress("DEPRECATION")
package com.sosauce.cinnamon.features.contacts.presentation.crop

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.*
import java.util.zip.CRC32
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val SIDE=192
private const val LIMIT=6000
private fun checkSize(w:Int,h:Int) {
    require(w in 1..4096 && h in 1..4096 && w.toLong()*h<=2073600)
}
private fun ByteArray.u(i:Int)=get(i).toInt() and 255
private fun ByteArray.le(i:Int,n:Int=3):Int=(0 until n).fold(0){v,k->v or (u(i+k) shl (8*k))}
private fun ByteArray.be(i:Int,n:Int=4):Int=(0 until n).fold(0){v,k->(v shl 8) or u(i+k)}
private fun ByteArray.tag(i:Int)=String(this,i,4,Charsets.US_ASCII)
private fun ByteArrayOutputStream.put(v:Int,n:Int=3) { repeat(n){write(v ushr (8*it))} }
private fun ByteArrayOutputStream.chunk(tag:String,bytes:ByteArray) {
    write(tag.toByteArray())
    put(bytes.size,4)
    write(bytes)
    if(bytes.size%2!=0) write(0)
}
private fun riff(body:ByteArray)=ByteArrayOutputStream().apply {
    write("RIFF".toByteArray()); put(body.size+4,4); write("WEBP".toByteArray()); write(body)
}.toByteArray()
private fun extended(flags:Int,w:Int,h:Int)=ByteArrayOutputStream().apply {
    put(flags,4);put(w-1);put(h-1)
}.toByteArray()

// Frame rectangles are full cropped squares. Keep the photo well below a CursorWindow.
private class Loop {
    private val body=ByteArrayOutputStream().apply {
        chunk("VP8X",extended(0x12,SIDE,SIDE))
        chunk("ANIM",ByteArray(6))
    }
    fun add(frame:Bitmap,ms:Int) {
        val stream=ByteArrayOutputStream()
        check(frame.compress(Bitmap.CompressFormat.WEBP,70,stream))
        val b=stream.toByteArray()
        val packet=ByteArrayOutputStream()
        packet.write(ByteArray(6))
        packet.put(SIDE-1);packet.put(SIDE-1);packet.put(ms);packet.write(2)
        var i=12
        while(i+8<=b.size) {
            val size=b.le(i+4,4)
            if(b.tag(i) in listOf("ALPH","VP8 ","VP8L")) packet.chunk(b.tag(i),b.copyOfRange(i+8,i+8+size))
            i+=8+size+size%2
        }
        require(packet.size()>16)
        body.chunk("ANMF",packet.toByteArray())
        check(body.size()<=700000)
    }
    fun bytes()=riff(body.toByteArray())
}

private fun DataOutputStream.png(name:String,data:ByteArray) {
    val tag=name.toByteArray()
    writeInt(data.size);write(tag);write(data)
    writeInt(CRC32().apply {update(tag);update(data)}.value.toInt())
}

// Restore a standalone PNG or WebP for each subframe and let Android decode its pixels.
private class Sheet(val w:Int,val h:Int,val emit:(Bitmap,Int)->Boolean) {
    private val sheet=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    private val canvas=Canvas(sheet)
    private val clear=Paint().apply {xfermode=PorterDuffXfermode(PorterDuff.Mode.CLEAR)}
    private var count=0
    fun draw(data:ByteArray,x:Int,y:Int,width:Int,height:Int,delay:Int,replace:Boolean,dispose:Int):Boolean {
        require(++count<=180 && width in 1..w && height in 1..h && x in 0..w-width && y in 0..h-height)
        val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(data,0,data.size,opts)
        require(opts.outWidth==width && opts.outHeight==height)
        val bmp=requireNotNull(BitmapFactory.decodeByteArray(data,0,data.size))
        val prior=if(dispose==2) sheet.copy(Bitmap.Config.ARGB_8888,false) else null
        val rect=Rect(x,y,x+width,y+height)
        if(replace) canvas.drawRect(rect,clear)
        canvas.drawBitmap(bmp,null,rect,null)
        bmp.recycle()
        val more=emit(sheet,delay.coerceAtLeast(16))
        if(dispose!=0) canvas.drawRect(rect,clear)
        if(prior!=null) { canvas.drawBitmap(prior,0f,0f,null);prior.recycle() }
        return more
    }
}

private fun webp(b:ByteArray,emit:(Bitmap,Int)->Boolean) {
    val w=b.le(24)+1
    val h=b.le(27)+1
    checkSize(w,h)
    val sheet=Sheet(w,h,emit)
    var i=12
    while(i+8<=b.size) {
        val n=b.le(i+4,4)
        val a=i+8
        require(n in 0..b.size-a)
        if(b.tag(i)=="ANMF") {
            require(n>=24)
            val fw=b.le(a+6)+1
            val fh=b.le(a+9)+1
            val data=ByteArrayOutputStream().apply {
                if(b.tag(a+16)=="ALPH") chunk("VP8X",extended(16,fw,fh))
                write(b,a+16,n-16)
            }
            val flags=b.u(a+15)
            if(!sheet.draw(riff(data.toByteArray()),b.le(a)*2,b.le(a+3)*2,fw,fh,b.le(a+12),flags and 2!=0,flags and 1)) return
        }
        i=a+n+n%2
    }
}

private fun apng(b:ByteArray,emit:(Bitmap,Int)->Boolean) {
    val w=b.be(16)
    val h=b.be(20)
    checkSize(w,h)
    val sheet=Sheet(w,h,emit)
    val common=ByteArrayOutputStream()
    val pixels=ByteArrayOutputStream()
    var control=-1
    fun flush():Boolean {
        val a=control
        if(a<0) return true
        val out=ByteArrayOutputStream()
        DataOutputStream(out).use {
            it.write(b,0,8)
            it.png("IHDR",b.copyOfRange(a+4,a+12)+b.copyOfRange(24,29))
            common.writeTo(it)
            it.png("IDAT",pixels.toByteArray())
            it.png("IEND",byteArrayOf())
        }
        pixels.reset()
        val delay=b.be(a+20,2)*1000/(b.be(a+22,2).takeIf { it!=0 } ?: 100)
        return sheet.draw(out.toByteArray(),b.be(a+12),b.be(a+16),b.be(a+4),b.be(a+8),delay,b.u(a+25)==0,b.u(a+24))
    }
    var i=8
    while(i+12<=b.size) {
        val n=b.be(i)
        require(n in 0..b.size-i-12)
        when(b.tag(i+4)) {
            "PLTE","tRNS" -> {require(common.size()+n<4096);common.write(b,i,n+12)}
            "fcTL" -> {require(n==26);if(!flush()) return;control=i+8}
            "IDAT" -> if(control>=0) pixels.write(b,i+8,n)
            "fdAT" -> {require(n>=4);pixels.write(b,i+12,n-4)}
            "IEND" -> {flush();return}
        }
        i+=n+12
    }
    error("Truncated image")
}

private fun video(file:File,emit:(Bitmap,Int)->Boolean) {
    val media=MediaMetadataRetriever()
    try {
        media.setDataSource(file.path)
        fun meta(key:Int)=requireNotNull(media.extractMetadata(key)).toInt()
        checkSize(meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
        val length=meta(MediaMetadataRetriever.METADATA_KEY_DURATION)
        require(length in 1..LIMIT)
        for(ms in 0 until length step 100) {
            val frame=requireNotNull(media.getFrameAtTime(ms*1000L,MediaMetadataRetriever.OPTION_CLOSEST))
            val more=emit(frame,minOf(100,length-ms))
            frame.recycle()
            if(!more) break
        }
    } finally { media.release() }
}

private fun image(b:ByteArray,emit:(Bitmap,Int)->Boolean) {
    if(b.size<32) return
    when {
        b.tag(0)=="RIFF" && b.tag(8)=="WEBP" && b.tag(12)=="VP8X" && b.u(20) and 2!=0 -> webp(b,emit)
        b.tag(0).startsWith("GIF") -> {
            checkSize(b.le(6,2),b.le(8,2))
            val movie=requireNotNull(Movie.decodeByteArray(b,0,b.size))
            val length=movie.duration().coerceAtMost(LIMIT)
            if(length<=0) return
            val frame=Bitmap.createBitmap(movie.width(),movie.height(),Bitmap.Config.ARGB_8888)
            val canvas=Canvas(frame)
            for(ms in 0 until length step 100) {
                frame.eraseColor(0)
                movie.setTime(ms)
                movie.draw(canvas,0f,0f)
                if(!emit(frame,minOf(100,length-ms))) return
            }
        }
        b.tag(1)=="PNG\r" -> {
            var i=8
            while(i+12<=b.size) {
                when(b.tag(i+4)) {
                    "acTL" -> return apng(b,emit)
                    "IDAT" -> return
                }
                val n=b.be(i)
                require(n in 0..b.size-i-12)
                i+=12+n
            }
        }
    }
}

private suspend fun frames(context:Context,uri:Uri,emit:(Bitmap,Int)->Boolean) {
    val resolver=context.contentResolver
    val file=File.createTempFile("avatar_",".tmp",context.cacheDir)
    try {
        requireNotNull(resolver.openInputStream(uri)).use { input ->
            file.outputStream().use { out ->
                val buffer=ByteArray(32768)
                var total=0
                while(true) {
                    currentCoroutineContext().ensureActive()
                    val n=input.read(buffer)
                    if(n<0) break
                    total+=n
                    require(total<=30_000_000)
                    out.write(buffer,0,n)
                }
            }
        }
        if(resolver.getType(uri)?.startsWith("video/")==true) video(file,emit)
        else {
            val header=ByteArray(32)
            file.inputStream().use { it.read(header) }
            if(header.tag(0).startsWith("GIF") || header.tag(1)=="PNG\r" ||
                (header.tag(0)=="RIFF" && header.u(20) and 2!=0)) image(file.readBytes(),emit)
        }
    } finally {file.delete()}
}

internal suspend fun motionPreview(context:Context,uri:Uri):CropSource? {
    var result:CropSource?=null
    frames(context,uri) { frame,_ ->
        result=CropSource(requireNotNull(frame.copy(Bitmap.Config.ARGB_8888,false)),emptyList(),frame.width,frame.height,true)
        false
    }
    return result
}

internal suspend fun saveMotion(context:Context,uri:Uri,region:Rect,matrix:Matrix):Uri {
    val job=currentCoroutineContext()
    val square=Bitmap.createBitmap(SIDE,SIDE,Bitmap.Config.ARGB_8888)
    val dst=Rect(0,0,SIDE,SIDE)
    val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    val canvas=Canvas(square)
    val loop=Loop()
    var time=0
    var since=0
    var pending=false
    frames(context,uri) { frame,ms ->
        job.ensureActive()
        require(region.right<=frame.width && region.bottom<=frame.height)
        if(!pending) {
            square.eraseColor(0)
            canvas.drawBitmap(frame,region,dst,paint)
            pending=true
        }
        time+=minOf(ms,LIMIT-time)
        if(time-since>=90 || time==LIMIT) {
            val rotated=Bitmap.createBitmap(square,0,0,SIDE,SIDE,matrix,true)
            loop.add(rotated,time-since)
            if(rotated!==square) rotated.recycle()
            pending=false
            since=time
        }
        time<LIMIT
    }
    require(time>0)
    if(pending) loop.add(Bitmap.createBitmap(square,0,0,SIDE,SIDE,matrix,true),time-since)
    return Uri.fromFile(File.createTempFile("crop_",".webp",context.cacheDir).apply {writeBytes(loop.bytes())})
}

// Bounded preview cache. Full resolution is used only while exporting the selected crop.
internal suspend fun previewLoop(context:Context,uri:Uri)=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val result=mutableListOf<Pair<Bitmap,Long>>()
    var time=0
    var start=0
    val job=currentCoroutineContext()
    frames(context,uri) { frame,delay ->
        job.ensureActive()
        time+=minOf(delay,LIMIT-time)
        if(time-start>=150 || time==LIMIT) {
            val scale=224f/maxOf(frame.width,frame.height)
            val small=Bitmap.createBitmap((frame.width*scale).toInt().coerceAtLeast(1),
                (frame.height*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
            Canvas(small).drawBitmap(frame,null,Rect(0,0,small.width,small.height),Paint(Paint.FILTER_BITMAP_FLAG))
            result.add(small to (time-start).toLong())
            start=time
        }
        time<LIMIT
    }
    result
}
