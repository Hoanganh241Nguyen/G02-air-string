package com.mitora.airstrings
import java.io.*
import kotlin.math.*
/** Renders user-performed events using local isolated original instrument samples. */
object AudioExport {
    private fun le16(o:OutputStream,n:Int){o.write(n);o.write(n ushr 8)}
    private fun le32(o:OutputStream,n:Int){le16(o,n);le16(o,n ushr 16)}
    private fun validCache(f:File,rate:Int,samples:Int):Boolean{
        if(!f.isFile||f.length()!=44L+samples*2L)return false
        return try{RandomAccessFile(f,"r").use{r->r.readInt()==0x52494646&&Integer.reverseBytes(r.readInt())==36+samples*2&&r.readInt()==0x57415645&&r.readInt()==0x666d7420&&Integer.reverseBytes(r.readInt())==16&&java.lang.Short.reverseBytes(r.readShort()).toInt()==1&&java.lang.Short.reverseBytes(r.readShort()).toInt()==1&&Integer.reverseBytes(r.readInt())==rate&&Integer.reverseBytes(r.readInt())==rate*2&&java.lang.Short.reverseBytes(r.readShort()).toInt()==2&&java.lang.Short.reverseBytes(r.readShort()).toInt()==16&&r.readInt()==0x64617461&&Integer.reverseBytes(r.readInt())==samples*2}}catch(_:IOException){false}
    }
    @JvmStatic @Throws(IOException::class) fun render(dir:File,recording:StudioData.Recording):File{
        dir.mkdirs();val output=File(dir,"airstrings-${recording.id}.wav");val rate=WaveSynth.RATE;val tail=(1.35f*rate).toInt()
        var size=(recording.duration.coerceIn(1,90000)*rate/1000L).toInt()+1
        for(n in recording.notes)if(n.time in 0..90000){val sample=Tuning.nearestSample(n.midi);val pitch=Tuning.rate(n.midi,sample);if(pitch in .5f..2f)size=max(size,(n.time*rate/1000L).toInt()+ceil(tail/pitch).toInt()+1)}
        if(validCache(output,rate,size))return output
        val samples=FloatArray(size);val sounds=HashMap<Int,ShortArray>()
        for(event in recording.notes){
            if(event.time !in 0..90000||event.note !in 0 until Tuning.MAX_PITCH_SLOTS||event.instrument !in 0..2)continue
            val sample=Tuning.nearestSample(event.midi);val pitch=Tuning.rate(event.midi,sample);if(pitch !in .5f..2f)continue
            val key=event.instrument*12+sample
            val wave=sounds.getOrPut(key){
                val tmp=File.createTempFile("note-",".wav",dir)
                try{WaveSynth.write(tmp,StringEngine.MIDI[sample],event.instrument);RandomAccessFile(tmp,"r").use{r->r.seek(44);ShortArray(((r.length()-44)/2).toInt()){(r.readUnsignedByte() or (r.readUnsignedByte() shl 8)).toShort()}}}finally{tmp.delete()}
            }
            val offset=(event.time*rate/1000L).toInt();var i=0
            while(offset+i<size){val pos=i*pitch;val j=pos.toInt();if(j>=wave.size)break
                val a=wave[j].toFloat();val b=wave.getOrNull(j+1)?.toFloat()?:0f;samples[offset+i]+=(a+(b-a)*(pos-j))*event.strength/32768f;i++
            }
        }
        var peak=1f;for(x in samples)peak=max(peak,abs(x));val gain=.95f/peak;val tmp=File(dir,output.name+".tmp")
        BufferedOutputStream(FileOutputStream(tmp)).use{o->o.write("RIFF".toByteArray(Charsets.US_ASCII));le32(o,36+size*2);o.write("WAVEfmt ".toByteArray(Charsets.US_ASCII));le32(o,16);le16(o,1);le16(o,1);le32(o,rate);le32(o,rate*2);le16(o,2);le16(o,16);o.write("data".toByteArray(Charsets.US_ASCII));le32(o,size*2);for(x in samples)le16(o,((x*gain).coerceIn(-1f,1f)*32767).toInt())}
        if(!tmp.renameTo(output))throw IOException("Cannot save WAV");return output
    }
}
