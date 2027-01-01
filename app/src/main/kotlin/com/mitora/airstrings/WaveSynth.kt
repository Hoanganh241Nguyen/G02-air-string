package com.mitora.airstrings

import java.io.*
import java.util.Random
import kotlin.math.*

/** Isolated instrument sample generator; no precomposed music. */
object WaveSynth {
    const val RATE=44100
    private fun le16(o:OutputStream,v:Int){o.write(v);o.write(v ushr 8)}
    private fun le32(o:OutputStream,v:Int){le16(o,v);le16(o,v ushr 16)}
    @JvmStatic @Throws(IOException::class) fun write(f:File,midi:Int,instrument:Int){
        val hz=440*2.0.pow((midi-69)/12.0)
        val n=(RATE*1.35).toInt()
        val len=max(2,Math.round(RATE/hz).toInt())
        val rng=Random(31L*midi+instrument)
        val delay=DoubleArray(len){rng.nextDouble()*2-1}
        BufferedOutputStream(FileOutputStream(f)).use { o ->
            o.write("RIFF".toByteArray(Charsets.US_ASCII));le32(o,36+n*2);o.write("WAVEfmt ".toByteArray(Charsets.US_ASCII));le32(o,16);le16(o,1);le16(o,1);le32(o,RATE);le32(o,RATE*2);le16(o,2);le16(o,16);o.write("data".toByteArray(Charsets.US_ASCII));le32(o,n*2)
            for(i in 0 until n){
                val t=i.toDouble()/RATE
                val attack=min(1.0,t/.004)
                var v=when(instrument){
                    0->{val j=i%len;val x=delay[j];delay[j]=.497*(x+delay[(j+1)%len]);.70*x+.24*sin(2*PI*hz*t)*exp(-5*t)}
                    1->(.62*sin(2*PI*hz*t)+.26*sin(2*PI*hz*2*t)*exp(-3*t)+.12*sin(2*PI*hz*3*t)*exp(-7*t))*exp(-3.4*t)
                    else->(.68*sin(2*PI*hz*.5*t)+.22*sin(2*PI*hz*t)+.1*sin(2*PI*hz*1.5*t))*exp(-4.4*t)
                }
                v*=attack*min(1.0,(n-i)/1200.0)*.62
                le16(o,(v.coerceIn(-1.0,1.0)*32767).toInt().toShort().toInt())
            }
        }
    }
}
