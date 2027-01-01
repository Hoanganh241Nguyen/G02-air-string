package com.mitora.airstrings
import java.io.*
import kotlin.math.*
object MidiExport {
    private data class Message(val tick:Long,val order:Int,val channel:Int,val pitch:Int,val velocity:Int)
    private fun vlq(out:OutputStream,n:Long){if(n<0||n>0x0fffffffL)throw IOException("Invalid MIDI delta");var shift=21;while(shift>0&&(n shr shift)==0L)shift-=7;while(shift>0){out.write(((n shr shift).toInt() and 0x7f) or 0x80);shift-=7};out.write(n.toInt() and 0x7f)}
    @JvmStatic @Throws(IOException::class) fun render(dir:File,take:StudioData.Recording):File{
        dir.mkdirs();val output=File(dir,"airstrings-${take.id}.mid")
        val events=take.notes.filter{it.time in 0..90000&&it.midi in 0..127&&it.instrument in 0..2}.map{Message(it.time,1,it.instrument,it.midi,(it.strength*127).roundToInt().coerceIn(1,127))}.sortedBy{it.tick}
        val all=ArrayList<Message>();val active=HashMap<Int,Message>()
        for(e in events){val id=e.channel*128+e.pitch;val prior=active.put(id,e);if(prior!=null){if(prior.tick==e.tick)all.remove(prior)else all.add(Message(min(prior.tick+240,e.tick),0,prior.channel,prior.pitch,0))};all.add(e)}
        for(e in active.values)all.add(Message(e.tick+240,0,e.channel,e.pitch,0))
        all.sortWith(compareBy<Message>{it.tick}.thenBy{it.order})
        val track=ByteArrayOutputStream();track.write(byteArrayOf(0,0xff.toByte(),0x51,3,0x07,0xa1.toByte(),0x20))
        val programs=intArrayOf(24,10,33);repeat(3){track.write(0);track.write(0xc0+it);track.write(programs[it])}
        var last=0L;for(e in all){vlq(track,e.tick-last);last=e.tick;track.write((if(e.order==0)0x80 else 0x90)+e.channel);track.write(e.pitch);track.write(e.velocity)}
        val end=max(last,take.duration.coerceIn(1L,90000L));vlq(track,end-last);track.write(byteArrayOf(0xff.toByte(),0x2f,0))
        val temp=File(dir,output.name+".tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use{out->out.writeBytes("MThd");out.writeInt(6);out.writeShort(0);out.writeShort(1);out.writeShort(500);out.writeBytes("MTrk");out.writeInt(track.size());track.writeTo(out)}
        if(!temp.renameTo(output))throw IOException("Cannot save MIDI");return output
    }
}
