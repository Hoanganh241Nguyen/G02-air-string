package com.mitora.airstrings
object Layouts {
    data class Template(val vi:String,val en:String,val descVi:String,val descEn:String,val count:Int){fun vi()=vi;fun en()=en;fun descVi()=descVi;fun descEn()=descEn;fun count()=count}
    @JvmField val TEMPLATES=arrayOf(
        Template("Đàn ánh sáng","Light harp","6 dây ngang · dễ chơi","6 horizontal strings · easy",6),
        Template("Mưa âm sắc","Rain strings","6 dây dọc · gảy ngang","6 vertical strings · horizontal swipes",6),
        Template("Cánh buồm","Sail chords","7 dây xiên · chơi sáng tạo","7 diagonal strings · creative play",7),
        Template("Gợn sóng","Wave strings","8 dây xen kẽ · nâng cao","8 staggered strings · advanced",8),
        Template("Vẽ tự do","Free canvas","Bắt đầu với khung trống","Start with an empty canvas",0),
        Template("Hai cánh","Twin wings","8 dây · chia hai vùng","8 strings · two zones",8),
        Template("Đàn quạt","Fan harp","7 dây tỏa hình quạt","7 fan-shaped strings",7),
        Template("Phím sáng","Light keys","12 dây ngắn · thử thách","12 short strings · challenge",12))
    private fun p(x:Float,y:Float)=StringEngine.Point(x,y)
    @JvmStatic fun apply(e:StringEngine,index:Int){
        e.clear();when(index){
            0->{e.preset();return}
            1->repeat(6){e.add(p(.12f+.152f*it,.18f),p(.12f+.152f*it,.83f))}
            2->repeat(7){e.add(p(.11f,.16f+it*.103f),p(.89f,.27f+it*.091f))}
            3->repeat(8){val a=it%2==0;e.add(p(if(a).08f else .22f,.15f+it*.10f),p(if(a).78f else .92f,.15f+it*.10f))}
            5->repeat(8){val left=it<4;val y=.22f+(it%4)*.18f;e.add(p(if(left).08f else .54f,y),p(if(left).45f else .92f,y+if(left).035f else -.035f))}
            6->repeat(7){e.add(p(.10f+it*.13f,.20f),p(.25f+it*.083f,.84f))}
            7->repeat(12){val x=.07f+(it%3)*.31f;val y=.19f+(it/3)*.19f;e.add(p(x,y),p(x+.23f,y))}
        };e.setMode(if(e.strings().isEmpty())StringEngine.Mode.DRAW else StringEngine.Mode.PLAY)
    }
}
