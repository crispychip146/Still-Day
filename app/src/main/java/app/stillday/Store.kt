package app.stillday

import android.app.Application
import android.content.*
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.*
import org.json.*
import java.time.*

class StillApp: Application() { val store by lazy { Store(this) } }
val db = staticCompositionLocalOf<Store> { error("Missing store") }

fun Context.choices(): Map<String,String> {
    val pm=packageManager
    fun query(cat:String)=pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat),0)
    val excluded=mutableSetOf(packageName,"app.stillday","app.stillday.alpha","com.android.settings","com.android.systemui","com.android.phone",
        "com.android.emergency","com.android.server.telecom","com.android.permissioncontroller",
        "com.google.android.permissioncontroller","com.android.dialer","com.google.android.dialer")
    excluded.addAll(query(Intent.CATEGORY_HOME).map{it.activityInfo.packageName})
    getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let{excluded.add(it)}
    getSystemService(InputMethodManager::class.java)?.inputMethodList?.forEach{excluded.add(it.packageName)}
    return query(Intent.CATEGORY_LAUNCHER).filter{it.activityInfo.packageName !in excluded}
        .sortedBy{it.loadLabel(pm).toString().lowercase()}.associate{it.activityInfo.packageName to it.loadLabel(pm).toString()}
}

class Store(val app:Application){
    val prefs=app.getSharedPreferences("still",0)
    // Reading the revision also invalidates settings in nested Compose lambdas.
    val p get()=prefs.also{revision}
    var time by mutableLongStateOf(0L)
    fun reset(){
        buffer=0L
        rules=emptyList()
        save{clear()}
    }
    val boot=Settings.Global.getInt(app.contentResolver,Settings.Global.BOOT_COUNT,-1)
    var revision by mutableIntStateOf(0)
    var connected by mutableStateOf(false)
    val enabled get()=p.getBoolean("enabled",false)
    val level get()=p.getInt("level",3)
    val goal get()=p.getString("goal","")!!
    val style get()=p.getInt("style",0)
    fun save(f:SharedPreferences.Editor.()->Unit){p.edit().apply(f).apply();revision++}
    val today get()=LocalDate.now().also{time}
    var rules by mutableStateOf(runCatching {
        val a=JSONArray(p.getString("rules","[]"))
        (0 until a.length()).map{
            val j=a.getJSONObject(it)
            val m=j.getJSONObject("apps")
            Rule(j.getString("id"),j.getString("title"),m.keys().asSequence().associateWith{m.getString(it)},
                j.getInt("minutes"),j.getBoolean("pooled"),j.getInt("from"),j.getInt("until"),
                j.getString("days").split(",").map{it.toInt()}.toSet())
        }
    }.getOrDefault(emptyList()))
        private set
    fun change(id:String,r:Rule?){
        val old=rules.find{it.id==id}
        rules=rules.filter{it.id!=id}+listOfNotNull(r)
        val a=JSONArray()
        rules.forEach{a.put(JSONObject().put("id",it.id).put("title",it.title).put("minutes",it.minutes)
            .put("apps",JSONObject(it.apps)).put("pooled",it.pooled).put("from",it.from).put("until",it.until)
            .put("days",it.days.joinToString(",")))}
        save{
            old?.apps?.keys?.forEach{pkg->listOf("pass","hold","rescue").forEach{remove("clock.$it.$pkg")}}
            putString("rules",a.toString())
        }
    }
    fun rule(pkg:String)=rules.find{pkg in it.apps}
    private var buffer=0L
    private var tracked=""
    private var trackedDay=LocalDate.now()
    fun flush(){
        if(buffer==0L)return
        val d=trackedDay
        val k="d.$d.use.$tracked"
        p.edit().putLong(k,p.getLong(k,0)+buffer)
            .putLong("d.$d.all",p.getLong("d.$d.all",0)+buffer).apply()
        buffer=0L
    }
    fun total(day:LocalDate=today,key:String="all")=p.getLong("d.$day.$key",0)+
        if(day==trackedDay && (key=="all" || key=="use.$tracked"))buffer else 0L
    fun used(pkg:String)=total(today,"use.$pkg")
    fun add(key:String,n:Long=1){save{putLong("d.$today.$key",total(today,key)+n)}}
    fun charge(pkg:String,n:Long){
        val d=today
        if(tracked!=pkg || trackedDay!=d)flush()
        tracked=pkg;trackedDay=d;buffer+=n
        if(buffer>=10000L)flush()
    }
    fun prune(){
        val boundary=today.minusDays(30).toString()
        val stale=p.all.keys.filter{it.startsWith("d.") && it.substring(2,12)<boundary}
        if(stale.isNotEmpty())p.edit().apply{stale.forEach{remove(it)}}.apply()
    }
    fun deadline(kind:String,pkg:String,minutes:Int){
        val ms=minutes*MIN
        save{putString("clock.$kind.$pkg","${System.currentTimeMillis()+ms},${SystemClock.elapsedRealtime()+ms},$boot")}
    }
    fun left(kind:String,pkg:String):Long{
        time
        val v=p.getString("clock.$kind.$pkg",null)?.split(",")?:return 0L
        return remaining(v[0].toLong(),v[1].toLong(),v[2].toInt(),boot,System.currentTimeMillis(),SystemClock.elapsedRealtime())
    }
    fun state(pkg:String)=evaluate(rule(pkg),pkg,LocalDateTime.now(),session()?.rest==false && !paused,
        left("pass",pkg),left("hold",pkg),left("rescue",pkg),::used)
    fun allowance(pkg:String)=capacity(level,total(today,"extra.$pkg").toInt())
    fun grant(pkg:String,n:Int):Boolean{
        if(!enabled || !connected || state(pkg)!=Block.BUDGET || n !in 1..allowance(pkg))return false
        add("extra.$pkg",n.toLong());add("passes");deadline("pass",pkg,n)
        return true
    }
    val paused get()=p.getBoolean("paused",false)
    val running get()=p.contains("start")
    val rounds get()=p.getInt("rounds",1)
    private fun elapsed()=p.getLong("elapsed",0L)+when{
        paused -> 0L
        p.getInt("boot",-2)==boot -> SystemClock.elapsedRealtime()-p.getLong("start",0L)
        else -> (System.currentTimeMillis()-p.getLong("wall",0L)).coerceAtLeast(0)
    }
    fun session()=if(running.also{time}) phase(p.getInt("work",25),p.getInt("rest",0),rounds,elapsed()) else null
    fun start(work:Int,rest:Int,times:Int)=save{
        putInt("work",work);putInt("rest",rest);putInt("rounds",times);putLong("elapsed",0L)
        putBoolean("paused",false);putInt("boot",boot)
        putLong("start",SystemClock.elapsedRealtime());putLong("wall",System.currentTimeMillis())
    }
    fun pause()=save{
        putLong("elapsed",elapsed());putBoolean("paused",!paused);putInt("boot",boot)
        putLong("start",SystemClock.elapsedRealtime());putLong("wall",System.currentTimeMillis())
    }
    fun stop()=save{remove("start");remove("paused")}
    fun finish(){if(running && session()==null){add("sessions");add("focus",rounds*p.getInt("work",25)*MIN);stop()}}
}

