package app.stillday

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.*

class Watch:AccessibilityService(){
    private val store get()=(application as StillApp).store
    private val wm by lazy {getSystemService(WindowManager::class.java)}
    private val handler=Handler(Looper.getMainLooper())
    private var current=""
    private var last=0L
    private var cover:View?=null
    private var label:TextView?=null
    private var shown=""
    private var sleeping=false
    private val screen=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){
            sleeping=intent.action==Intent.ACTION_SCREEN_OFF
            last=SystemClock.elapsedRealtime()
            handler.removeCallbacks(pulse)
            if(sleeping){store.flush();hide()} else pulse.run()
        }
    }
    private val pulse=object:Runnable{
        override fun run(){
            handler.removeCallbacks(this)
            if(current.isEmpty() || sleeping)return
            tick()
            val r=store.rule(current)?:return
            val reason=store.state(current)
            val limit=r.minutes*MIN-r.spent(current,store::used)
            val session=store.session()
            val delay=monitorDelay(store.enabled && !sleeping,
                reason==Block.HOLD || reason==Block.FOCUS, MIN-System.currentTimeMillis()%MIN,
                listOf(limit,store.left("hold",current),store.left("pass",current),
                    store.left("rescue",current),if(!store.paused)session?.left?:0L else 0L))
            if(delay>0)handler.postDelayed(this,delay)
        }
    }
    override fun onServiceConnected(){
        store.connected=true
        val filter=IntentFilter(Intent.ACTION_SCREEN_OFF).apply{addAction(Intent.ACTION_USER_PRESENT)}
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,filter,RECEIVER_NOT_EXPORTED) else registerReceiver(screen,filter)
        handler.removeCallbacks(pulse);pulse.run()
    }
    override fun onInterrupt(){handler.removeCallbacks(pulse);store.flush();hide();current=""}
    override fun onDestroy(){
        handler.removeCallbacks(pulse);store.flush();hide();store.connected=false
        runCatching{unregisterReceiver(screen)}
        super.onDestroy()
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent){
        if(event.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return
        val pkg=event.packageName?.toString()?:return
        if(pkg==packageName && cover!=null && event.className?.toString()!=MainActivity::class.java.name)return
        if(pkg==current)return
        if(current.isEmpty() && (!store.enabled || store.rule(pkg)==null))return
        handler.removeCallbacks(pulse)
        tick(false);store.flush()
        hide()
        current=if(store.enabled && store.rule(pkg)!=null)pkg else ""
        last=SystemClock.elapsedRealtime()
        pulse.run()
    }
    private fun hide(){
        cover?.let{runCatching{wm.removeViewImmediate(it)}}
        cover=null;label=null;shown=""
    }
    private fun tick(render:Boolean=true){
        val now=SystemClock.elapsedRealtime()
        val delta=(now-last).coerceIn(0,12000)
        last=now
        store.finish()
        if(!store.enabled || store.rule(current)==null){store.flush();current="";hide();return}
        if(sleeping || !getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked){hide();return}
        if(cover==null && delta>0)store.charge(current,delta)
        if(!render)return
        val block=store.state(current)
        if(block==Block.OPEN){hide();return}
        val key="$current/$block"
        if(key!=shown){
            store.flush()
            hide()
            if(runCatching{show(current)}.isSuccess){shown=key;store.add("stops")} else hide()
        }
        label?.text=when(block){
            Block.HOLD -> "Take a breath  ·  "+clock(store.left("hold",current))
            Block.HOURS -> "Your quiet hours are active."
            Block.FOCUS -> "Focus session  ·  "+clock(store.session()?.left?:0)
            else -> "You’ve reached your daily limit."
        }
    }
    private fun leave(intent:Intent){
        handler.removeCallbacks(pulse);hide();current=""
        runCatching{startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
    }
    private fun show(pkg:String){
        val d=resources.displayMetrics.density
        val layout=LinearLayout(this).apply{
            setBackgroundColor(0xff101917.toInt());orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER
            setPadding((32*d).toInt(),0,(32*d).toInt(),0)
            isClickable=true
        }
        fun line(value:String,size:Float,color:Long=0xffeef3e7,serif:Boolean=false,button:Boolean=false,click:(()->Unit)?=null):TextView{
            val v=TextView(this).apply{
                text=value;textSize=size;gravity=Gravity.CENTER;setTextColor(color.toInt())
                if(serif)typeface=Typeface.SERIF
                if(button)background=GradientDrawable().apply{cornerRadius=d*40;setColor(0xffc4dfb5.toInt())}
                setPadding(0,(12*d).toInt(),0,(12*d).toInt())
                if(click!=null){isFocusable=true;setOnClickListener{click()}}
            }
            layout.addView(v,LinearLayout.LayoutParams(-1,-2).apply{if(button)topMargin=(20*d).toInt()})
            return v
        }
        line("☀   S T I L L D A Y",13f,0xffefbd91)
        line("A moment before\n"+store.rule(pkg)?.apps?.get(pkg).orEmpty(),32f,serif=true)
        label=line("",16f,0xffc4d1c7)
        line("Check in",17f,0xff12221c,button=true){
            leave(Intent(this,MainActivity::class.java).putExtra("check",pkg).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        line("Return home",16f){leave(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))}
        line("Emergency access  ·  5 min",14f,0xffefbd91){
            store.deadline("rescue",pkg,5);store.add("rescues");hide();last=SystemClock.elapsedRealtime();pulse.run()
        }
        val container=ScrollView(this).apply{isFillViewport=true;addView(layout)}
        wm.addView(container,WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.OPAQUE).apply{title="Stillday limit"})
        cover=container
    }
}
