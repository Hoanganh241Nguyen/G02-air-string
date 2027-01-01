package com.mitora.airstrings
object HandFrame {
    fun interface Mapper {fun map(xy:FloatArray)}
    @JvmStatic fun decode(raw:FloatArray?,width:Float,height:Float,label:String?,pinch:Float,mapper:Mapper):StringEngine.Hand? {
        if(raw==null||raw.size!=42||width<=0||height<=0||!width.isFinite()||!height.isFinite())return null
        val xy=raw.clone();val valid=BooleanArray(21)
        for(i in 0..20){valid[i]=xy[i*2].isFinite()&&xy[i*2+1].isFinite();if(!valid[i]){xy[i*2]=0f;xy[i*2+1]=0f}}
        mapper.map(xy)
        val a=Array<StringEngine.Point?>(21){i->val x=xy[i*2]/width;val y=xy[i*2+1]/height;if(valid[i]&&x.isFinite()&&y.isFinite())StringEngine.Point(x,y)else null}
        return StringEngine.Hand(a[0]?:return null,a[4]?:return null,a[8]?:return null,a[9]?:return null,a,label.orEmpty(),pinch)
    }
}
