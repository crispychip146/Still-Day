package app.stillday

import java.time.*

const val MIN = 60000L
enum class Block { OPEN, BUDGET, HOURS, FOCUS, HOLD }
data class Rule(
    val id:String, val title:String, val apps:Map<String,String>,
    val minutes:Int, val pooled:Boolean, val from:Int=-1, val until:Int=-1,
    val days:Set<Int> =(1..7).toSet()
) {
    fun scheduled(t:LocalDateTime):Boolean {
        if(from<0 || until<0 || from==until) return false
        val n = t.hour*60+t.minute
        val day = if(from>until && n<until) t.minusDays(1) else t
        return day.dayOfWeek.value in days &&
            if(from<until) n in from until until else n>=from || n<until
    }
    fun spent(pkg:String,usage:(String)->Long) =
        if(pooled) apps.keys.sumOf(usage) else usage(pkg)
    fun reached(pkg:String,t:LocalDateTime,usage:(String)->Long) =
        minutes>0 && t.dayOfWeek.value in days && spent(pkg,usage)>=minutes*MIN
}
data class Window(val mode:Block, val left:Long)
fun evaluate(rule:Rule?,pkg:String,now:LocalDateTime,focus:Boolean,pass:Long,hold:Long,rescue:Long,usage:(String)->Long):Block {
    if(rule==null || pkg !in rule.apps || rescue>0)return Block.OPEN
    if(focus)return Block.FOCUS
    if(rule.scheduled(now))return Block.HOURS
    if(!rule.reached(pkg,now,usage))return Block.OPEN
    if(hold>0)return Block.HOLD
    return if(pass>0)Block.OPEN else Block.BUDGET
}
fun capacity(level:Int,spentMinutes:Int):Int {
    val cap=listOf(30,20,15,5,1)[level.coerceIn(1,5)-1]
    return minOf(cap,(cap*2-spentMinutes).coerceAtLeast(0))
}
data class Phase(val rest:Boolean,val left:Long,val round:Int)
fun phase(work:Int,rest:Int,rounds:Int,elapsed:Long):Phase? {
    val cycle=(work+rest)*MIN
    val e=elapsed.coerceAtLeast(0)
    if(e>=cycle*rounds-rest*MIN)return null
    val x=e%cycle
    val pause=x>=work*MIN
    return Phase(pause,(if(pause)cycle else work*MIN)-x,(e/cycle).toInt()+1)
}
fun remaining(deadline:Long,uptimeDeadline:Long,boot:Int,currentBoot:Int,now:Long,elapsed:Long)=
    if(boot==currentBoot) (uptimeDeadline-elapsed).coerceAtLeast(0)
    else (deadline-now).coerceAtLeast(0)
fun clock(ms:Long):String {
    val n=(ms.coerceAtLeast(0)+999)/1000
    return java.lang.String.format(java.util.Locale.US,"%02d:%02d",n/60,n%60)
}
fun brief(ms:Long):String {
    val m=ms/MIN
    return when {m>=60 -> "${m/60}h ${m%60}m"; m>0 -> "${m}m"; else -> "${ms/1000}s"}
}

// 0 means there is no timer to schedule. The next window or unlock event restarts it.
fun monitorDelay(active:Boolean,visibleCountdown:Boolean,nextMinute:Long,deadlines:List<Long>):Long {
    if(!active)return 0L
    val maxDelay=if(visibleCountdown)1000L else 10000L
    return minOf(maxDelay,nextMinute,deadlines.filter{it>0}.minOrNull()?:Long.MAX_VALUE).coerceAtLeast(32L)
}
fun threadCount(mode:Int,saver:Boolean,heat:Int,cpus:Int):Int{
    val wanted=when{
        saver || heat>=2 || mode==1 -> 2
        mode==2 -> 4
        else -> 3
    }
    return minOf(wanted,cpus.coerceAtLeast(1))
}
