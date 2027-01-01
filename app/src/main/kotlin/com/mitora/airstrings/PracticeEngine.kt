package com.mitora.airstrings
class PracticeEngine(target:IntArray) {
 data class Drill(val vi:String,val en:String,val descriptionVi:String,val descriptionEn:String,val targets:IntArray){fun vi()=vi;fun en()=en;fun descriptionVi()=descriptionVi;fun descriptionEn()=descriptionEn;fun targets()=targets}
 companion object { @JvmField val DRILLS=arrayOf(
Drill("Chạm âm đầu tiên","First note","Gảy đúng dây đang sáng.","Pluck the highlighted string.",intArrayOf(0,2,4)),
Drill("Ba dây liền kề","Three neighbors","Gảy lần lượt 3 dây liền nhau.","Practice three neighboring strings.",intArrayOf(0,1,2,1,0)),
Drill("Chuyển hướng","Switch direction","Đổi hướng tay và quay lại nốt trước.","Reverse direction and return to a previous note.",intArrayOf(1,4,1,3,0)),
Drill("Kiểm soát khoảng cách","Hand control","Di chuyển đến các dây xa nhau mà không chạm nhầm.","Move across wider gaps without unwanted notes.",intArrayOf(0,5,2,4,1,3)),
Drill("Sáu nốt","Six-note drill","Chơi đủ sáu dây theo thứ tự chỉ dẫn.","Play all six strings in the indicated order.",intArrayOf(0,1,2,3,4,5)),
Drill("Thử thách tập trung","Focus drill","Theo dõi dây đang sáng, không cần chơi theo tốc độ cố định.","Follow the target string at your own pace.",intArrayOf(2,0,4,1,5,3,2,4)),
Drill("Luân phiên","Alternate","Luân phiên hai vùng dây.","Alternate between two areas.",intArrayOf(0,3,1,4,2,5,2,4,1,3)),
Drill("Lặp chính xác","Repeat accurately","Gảy hai lần vào cùng dây.","Strike the same target twice.",intArrayOf(1,1,4,4,2,2,5,5)),
Drill("Sải tay","Wide reach","Luyện khoảng cách giữa hai đầu đàn.","Practice the outer strings.",intArrayOf(0,5,0,4,1,5,1,4)),
Drill("Đổi chiều","Direction shifts","Đổi chiều liên tục, chậm và đều.","Change direction slowly and evenly.",intArrayOf(5,3,4,2,3,1,2,0,5)),
Drill("Nhảy dây","Skip strings","Bỏ qua dây không phải mục tiêu.","Skip unhighlighted strings.",intArrayOf(0,2,5,1,3,0,4,2,5)),
Drill("Kiểm tra tổng hợp","Final control","Kết hợp các thao tác đã học.","Combine your control skills.",intArrayOf(1,5,2,0,3,3,4,1,5,0,2,4))) }
 private val target=target.clone();private var hitCount=0;private var wrong=0
 init{require(target.isNotEmpty())}
 fun accept(note:Int):Boolean{if(done())return false;if(note==target[hitCount]){hitCount++;return true};wrong++;return false}
 fun current()=if(done())-1 else target[hitCount]
 fun done()=hitCount==target.size
 fun hits()=hitCount;fun misses()=wrong;fun total()=target.size
 fun accuracy()=if(hitCount+wrong==0)100 else kotlin.math.round(100f*hitCount/(hitCount+wrong)).toInt()
}
