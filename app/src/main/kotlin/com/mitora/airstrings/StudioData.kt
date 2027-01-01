package com.mitora.airstrings

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/** Persistent on-device product state. Keys and JSON fields remain compatible with prior APKs. */
class StudioData(c: Context) {
    data class Preset(val id:String,val title:String,val geometry:String,val tone:Int,val date:Long,val key:Int,val scale:Int,val octave:Int){fun id()=id;fun title()=title;fun geometry()=geometry;fun tone()=tone;fun date()=date;fun key()=key;fun scale()=scale;fun octave()=octave}
    data class NoteEvent @JvmOverloads constructor(val time:Long,val note:Int,val strength:Float,val instrument:Int,val midi:Int = StringEngine.MIDI[note.coerceIn(0,11)]){fun time()=time;fun note()=note;fun strength()=strength;fun instrument()=instrument;fun midi()=midi}
    data class Recording(val id:String,val title:String,val date:Long,val duration:Long,val notes:List<NoteEvent>){fun id()=id;fun title()=title;fun date()=date;fun duration()=duration;fun notes()=notes}
    companion object { const val JAM_DRAFT="jam_draft_v1" }
    private val preferences=c.getSharedPreferences("airstrings-product",Context.MODE_PRIVATE)
    fun prefs():SharedPreferences=preferences
    fun english()=preferences.getString("language",if(Locale.getDefault().language=="vi") "vi" else "en")=="en"
    fun t(vi:String,en:String)=if(english()) en else vi
    fun onboarded()=preferences.getBoolean("onboarded",false)
    fun markOnboarded(){preferences.edit().putBoolean("onboarded",true).apply()}
    fun setEnglish(en:Boolean){preferences.edit().putString("language",if(en)"en" else "vi").apply()}
    private fun array(key:String):JSONArray=try{JSONArray(preferences.getString(key,"[]")?:"[]")}catch(_:Exception){JSONArray()}
    fun presets():List<Preset>{
        val a=array("presets");val out=ArrayList<Preset>()
        for(i in 0 until a.length()){
            val p=a.optJSONObject(i)?:continue
            out.add(Preset(p.optString("id"),p.optString("title"),p.optString("geometry"),p.optInt("tone").coerceIn(0,2),p.optLong("date"),p.optInt("key",0),p.optInt("scale",0),p.optInt("octave",0)))
        };return out
    }
    fun addPreset(title:String,geometry:String?,tone:Int)=addPreset(title,geometry,tone,Tuning())
    fun addPreset(title:String,geometry:String?,tone:Int,tuning:Tuning):Boolean{
        if(geometry.isNullOrEmpty())return false
        val old=array("presets");if(old.length()>=30)return false
        return try{
            val p=JSONObject().put("id",UUID.randomUUID().toString()).put("title",title.trim()).put("geometry",geometry)
                .put("tone",tone).put("key",tuning.key).put("scale",tuning.scale).put("octave",tuning.octave).put("date",System.currentTimeMillis())
            val next=JSONArray().put(p);for(i in 0 until old.length())next.put(old.get(i))
            preferences.edit().putString("presets",next.toString()).apply();true
        }catch(_:Exception){false}
    }
    fun deletePreset(id:String){delete("presets",id)}
    fun recordings():List<Recording>{
        val a=array("recordings");val out=ArrayList<Recording>()
        for(i in 0 until a.length()){
            val p=a.optJSONObject(i)?:continue
            val notes=p.optJSONArray("notes")?:continue;val events=ArrayList<NoteEvent>()
            for(k in 0 until notes.length()){
                val v=notes.optJSONArray(k)?:continue
                if(v.length()<4)continue
                val n=v.optInt(1,-1);val inst=v.optInt(3,-1)
                if(n in 0 until Tuning.MAX_PITCH_SLOTS&&inst in 0..2&&v.optLong(0)>=0&&(n in StringEngine.MIDI.indices||v.length()>=5)){
                    val raw=v.optDouble(2,.6);val strength=(if(raw.isFinite())raw else .6).coerceIn(.1,1.0).toFloat()
                    events.add(NoteEvent(v.optLong(0),n,strength,inst,v.optInt(4,StringEngine.MIDI.getOrElse(n){Tuning.studioDefault().midi(n)}).coerceIn(0,127)))
                }
            }
            if(events.isNotEmpty())out.add(Recording(p.optString("id"),p.optString("title"),p.optLong("date"),p.optLong("duration"),events))
        };return out
    }
    fun addRecording(name:String,duration:Long,events:List<NoteEvent>)=addRecording(name,duration,events,false)
    fun addRecording(name:String,duration:Long,events:List<NoteEvent>,clearJamDraft:Boolean):Boolean{
        if(events.isEmpty())return false
        val old=array("recordings");if(old.length()>=30)return false
        return try{
            val rows=JSONArray()
            for(e in events)rows.put(JSONArray().put(e.time).put(e.note).put(e.strength.toDouble()).put(e.instrument).put(e.midi))
            val r=JSONObject().put("id",UUID.randomUUID().toString()).put("title",name)
                .put("date",System.currentTimeMillis()).put("duration",duration.coerceIn(1L,90000L)).put("notes",rows)
            val next=JSONArray().put(r);for(i in 0 until old.length())next.put(old.get(i))
            val edit=preferences.edit().putString("recordings",next.toString());if(clearJamDraft)edit.remove(JAM_DRAFT);edit.apply();true
        }catch(_:Exception){false}
    }
    fun deleteRecording(id:String){delete("recordings",id)}
    fun renameRecording(id:String,title:String?):Boolean{
        val clean=title?.trim().orEmpty();if(clean.isEmpty()||clean.length>60)return false
        val a=array("recordings")
        return try{
            for(i in 0 until a.length()){
                val o=a.optJSONObject(i)?:continue
                if(id==o.optString("id")){o.put("title",clean);preferences.edit().putString("recordings",a.toString()).apply();return true}
            };false
        }catch(_:Exception){false}
    }
    private fun delete(key:String,id:String){
        val old=array(key);val next=JSONArray()
        for(i in 0 until old.length()){val p=old.optJSONObject(i)?:continue;if(id!=p.optString("id"))next.put(p)}
        preferences.edit().putString(key,next.toString()).apply()
    }
    fun addPlucks(count:Int){
        if(count<=0)return
        val now=LocalDate.now();val today=now.toString();val last=preferences.getString("lastDay","")
        val total=preferences.getInt("totalNotes",0);val daily=if(today==last)preferences.getInt("todayNotes",0) else 0
        var streak=preferences.getInt("streak",0)
        if(today!=last)streak=if(last==now.minusDays(1).toString())streak+1 else 1
        preferences.edit().putInt("totalNotes",total+count).putInt("todayNotes",daily+count).putInt("streak",streak).putString("lastDay",today).apply()
    }
    fun todayRecording():Boolean{
        val day=LocalDate.now().toEpochDay();val a=array("recordings")
        for(i in 0 until a.length()){val o=a.optJSONObject(i)?:continue
            if(Instant.ofEpochMilli(o.optLong("date")).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()==day)return true}
        return false
    }
    fun todayNotes()=if(LocalDate.now().toString()==preferences.getString("lastDay",""))preferences.getInt("todayNotes",0)else 0
    fun totalNotes()=preferences.getInt("totalNotes",0)
    fun streak():Int{val last=preferences.getString("lastDay","");return if(last==LocalDate.now().toString()||last==LocalDate.now().minusDays(1).toString())preferences.getInt("streak",0)else 0}
    fun best(drill:Int)=preferences.getInt("drill_$drill",-1)
    fun complete(drill:Int,accuracy:Int){preferences.edit().putInt("drill_$drill",maxOf(best(drill),accuracy)).putString("dailyDone",LocalDate.now().toString()).apply()}
    fun completed()=PracticeEngine.DRILLS.indices.count{best(it)>=0}
    fun todayComplete()=LocalDate.now().toString()==preferences.getString("dailyDone","")
    fun dailyDrill()=Math.floorMod(LocalDate.now().toEpochDay(),PracticeEngine.DRILLS.size.toLong()).toInt()
    fun clearAll(){val lang=preferences.getString("language",null);preferences.edit().clear().putString("language",lang).putBoolean("onboarded",true).apply()}
}
