package com.mitora.airstrings

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

/** Original festival-color artwork; illustrative geometry, no camera access. */
class HeroArt(context:Context,private val kind:Int):View(context){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors=intArrayOf(0xff65edf5.toInt(),0xffcbf75b.toInt(),0xffad94ff.toInt(),0xffff72b5.toInt())
    private val bg=0xff22234a.toInt()
    init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
    private fun alpha(col:Int,a:Int)=(col and 0x00ffffff) or (a shl 24)
    private fun fill(col:Int){p.shader=null;p.color=col;p.style=Paint.Style.FILL;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND}
    private fun wire(c:Canvas,x:Float,y:Float,x2:Float,y2:Float,w:Float,col:Int){
        fill(alpha(col,70));p.strokeWidth=w*4;c.drawLine(x,y,x2,y2,p)
        fill(col);p.strokeWidth=w;c.drawLine(x,y,x2,y2,p)
        c.drawCircle(x,y,w*1.2f,p);c.drawCircle(x2,y2,w*1.2f,p)
    }
    private fun ring(c:Canvas,x:Float,y:Float,r:Float,stroke:Float,col:Int){fill(col);p.style=Paint.Style.STROKE;p.strokeWidth=stroke;c.drawCircle(x,y,r,p)}
    override fun onDraw(c:Canvas){
        super.onDraw(c);val w=width.toFloat();val h=height.toFloat();if(w<=0||h<=0)return
        val hue=colors[(if(kind>=0)kind else 2)%colors.size]
        fill(bg);p.shader=LinearGradient(0f,0f,w,h,intArrayOf(bg,0xff1f2245.toInt(),0xff171833.toInt()),null,Shader.TileMode.CLAMP);c.drawRect(0f,0f,w,h,p)
        val cx=w*(if(kind==-1).77f else .5f);val cy=h*.5f;val r=min(w,h)*.44f
        fill(hue);p.shader=RadialGradient(cx,cy,r*1.7f,intArrayOf(alpha(hue,60),alpha(hue,0)),null,Shader.TileMode.CLAMP);c.drawRect(0f,0f,w,h,p)
        for(f in floatArrayOf(1f,.78f,.56f))ring(c,cx,cy,r*f,max(1f,min(w,h)*.006f),alpha(hue,95))
        if(kind==4){wire(c,cx-r*.3f,cy,cx+r*.3f,cy,2f,colors[1]);wire(c,cx,cy-r*.3f,cx,cy+r*.3f,2f,colors[1]);return}
        if(kind==-2){for(row in 0..3)for(col in 0..3){val a=min(w,h)*.16f;val x=cx+(col-2)*a;val y=cy+(row-2)*a;fill(if((row*3+col)%4==1)0xff11112b.toInt() else colors[(row+col)%4]);c.drawRoundRect(x,y,x+a*.78f,y+a*.78f,a*.13f,a*.13f,p)};return}
        val count=if(kind in 0..7)intArrayOf(6,6,7,8,0,8,7,12)[kind] else 6
        val stroke=max(1.4f,min(w,h)*.015f)
        for(i in 0 until count){
            val a=i.toFloat()/max(1,count-1);val col=colors[i%4]
            when(kind){
                1->wire(c,w*(.13f+.74f*a),h*.12f,w*(.13f+.74f*a),h*.88f,stroke,col)
                2->wire(c,w*.1f,h*(.12f+.57f*a),w*.9f,h*(.28f+.57f*a),stroke,col)
                3->wire(c,w*(if(i%2==0).08f else .24f),h*(.1f+.8f*a),w*(if(i%2==0).76f else .92f),h*(.1f+.8f*a),stroke,col)
                5->{val x=if(i<4).1f else .55f;val y=.15f+(i%4)*.23f;wire(c,w*x,h*y,w*(x+.35f),h*(y+if(i<4).03f else -.03f),stroke,col)}
                6->wire(c,w*(.10f+.80f*a),h*.15f,w*(.24f+.52f*a),h*.85f,stroke,col)
                7->{val x=.08f+(i%3)*.31f;val y=.15f+(i/3)*.23f;wire(c,w*x,h*y,w*(x+.23f),h*y,stroke,col)}
                -1->wire(c,w*.59f,h*(.16f+.68f*a),w*.95f,h*(.13f+.68f*a),stroke,col)
                else->wire(c,w*.11f,h*(.12f+.76f*a),w*.89f,h*(.12f+.76f*a),stroke,col)
            }
        }
        if(kind==-1){
            val pts=arrayOf(.84f to .95f,.79f to .77f,.74f to .64f,.69f to .56f,.76f to .50f,.75f to .31f,.75f to .22f,.84f to .49f,.88f to .29f,.89f to .20f,.91f to .55f,.94f to .41f,.95f to .33f,.94f to .68f,.97f to .57f,.985f to .47f)
            val links=arrayOf(0 to 1,1 to 2,2 to 3,1 to 4,4 to 5,5 to 6,4 to 7,7 to 8,8 to 9,7 to 10,10 to 11,11 to 12,10 to 13,13 to 14,14 to 15,13 to 0)
            for((a,b)in links){wire(c,w*pts[a].first,h*pts[a].second,w*pts[b].first,h*pts[b].second,stroke*.6f,0xfff8faff.toInt())}
            ring(c,w*pts[6].first,h*pts[6].second,r*.13f,stroke,colors[1])
        }
    }
}
