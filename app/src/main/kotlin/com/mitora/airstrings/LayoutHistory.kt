package com.mitora.airstrings
class LayoutHistory(cap:Int) {
    private val cap=cap.coerceAtLeast(1);private val back=ArrayDeque<String>();private val forward=ArrayDeque<String>();private var current=""
    fun reset(value:String?){current=value.orEmpty();back.clear();forward.clear()}
    fun record(value:String?){if(value==null||value==current)return;push(back,current);current=value;forward.clear()}
    private fun push(queue:ArrayDeque<String>,value:String){queue.addLast(value);while(queue.size>cap)queue.removeFirst()}
    fun canUndo()=back.isNotEmpty();fun canRedo()=forward.isNotEmpty()
    fun undo():String?{if(!canUndo())return null;push(forward,current);current=back.removeLast();return current}
    fun redo():String?{if(!canRedo())return null;push(back,current);current=forward.removeLast();return current}
}
