package com.mitora.airstrings

import java.nio.ByteBuffer

/** Single worker owns reusable direct storage. Packed or padded RGBA input; invalid layouts use Bitmap fallback. */
class RgbaPlanePacker {
    private var storage:ByteBuffer?=null
    fun pack(source:ByteBuffer,width:Int,height:Int,rowStride:Int,pixelStride:Int):ByteBuffer? {
        if(width !in 1..4096||height !in 1..4096||pixelStride!=4)return null
        val row=width*4
        if(rowStride<row||(height-1L)*rowStride+row>source.remaining())return null
        val length=row*height
        val out=storage?.takeIf{it.capacity()>=length}?:ByteBuffer.allocateDirect(length).also{storage=it}
        out.clear();out.limit(length)
        val input=source.duplicate();val start=input.position()
        if(rowStride==row){input.limit(start+length);out.put(input)}
        else for(y in 0 until height){val p=start+y*rowStride;input.limit(p+row);input.position(p);out.put(input)}
        out.flip()
        return out
    }
}
