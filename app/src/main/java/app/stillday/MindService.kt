package app.stillday

import android.app.Service
import android.content.*
import android.os.*
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.*

val voices=listOf("Gentle","Blunt","Playful","Witty","Encouraging","Reflective","Sceptical","Concise")
private val directions=listOf("Be kind.","Be direct.","Use a playful metaphor.",
    "Add dry humor.","Celebrate small wins.","Ask a thoughtful question.","Question the plan respectfully.","Use fewer than fifteen words.")

private const val PARTIAL=1
private const val COMPLETE=2
private const val READY=3
class MindService:Service(){
    private external fun generate(fd:Int,offset:Long,bytes:ByteArray,brief:Boolean,threads:Int,stats:IntArray):ByteArray?
    private val worker=Executors.newSingleThreadExecutor()
    private var peer:Messenger?=null
    private fun send(kind:Int,body:Bundle){
        runCatching{peer?.send(Message.obtain().apply{what=kind;data=body})}
    }
    // JNI calls this on the single inference worker, never from a UI thread.
    @Suppress("unused")
    private fun partial(bytes:ByteArray){
        val text=bytes.decodeToString().trimEnd('\uFFFD').trimStart()
        if(text.isNotEmpty())send(PARTIAL,Bundle().apply{putString("text",text)})
    }
    private val inbox=Messenger(Handler(Looper.getMainLooper()){msg->
        val to=msg.replyTo
        val prompt=msg.data.getString("prompt").orEmpty()
        val brief=msg.data.getBoolean("short")
        val threads=msg.data.getInt("threads",3)
        worker.execute{
            peer=to
            val stats=IntArray(6)
            val result=runCatching{
                System.loadLibrary("still")
                assets.openFd("model.gguf").use{asset->
                    check(asset.length==219312832L)
                    send(READY,Bundle())
                    generate(asset.parcelFileDescriptor.fd,asset.startOffset,prompt.toByteArray(),
                        brief,threads,stats)?.decodeToString()?.trim().orEmpty()
                }
            }.getOrDefault("")
            send(COMPLETE,Bundle().apply{
                putString("text",result);putIntArray("stats",stats)
                putInt("pss",Debug.getPss().toInt())
            })
            peer=null
        }
        true
    })
    override fun onBind(intent:Intent)=inbox.binder
    override fun onDestroy(){
        worker.shutdownNow()
        super.onDestroy()
        // Only this isolated :mind process is terminated. This cancels pending native work too.
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

data class Reading(val first:Long,val total:Long,val tokens:Int,val input:Int,val load:Int,
    val pss:Int,val threads:Int,val mapped:Boolean,val reused:Boolean)
data class Reply(val text:String,val reading:Reading?=null,val problem:String?=null)
data class Progress(val stage:String,val text:String="")

// Single client on the main thread. Never queue stale check-ins behind newer requests.
object CoachEngine {
    private val main=Handler(Looper.getMainLooper())
    private var bound:ServiceConnection?=null
    private var remote:Messenger?=null
    private var app:Context?=null
    private var pending:((Messenger?)->Unit)?=null
    private var failure:(()->Unit)?=null
    private val idle=Runnable{if(failure==null)release()}
    fun release(){
        main.removeCallbacks(idle)
        val connection=bound
        val context=app
        val onFailure=failure
        bound=null;remote=null;pending=null;failure=null;app=null
        if(connection!=null && context!=null)runCatching{context.unbindService(connection)}
        onFailure?.invoke()
    }
    private fun connect(ctx:Context,send:(Messenger?)->Unit){
        remote?.let{send(it);return}
        pending=send
        val link=object:ServiceConnection{
            override fun onServiceConnected(n:ComponentName,b:IBinder){
                if(bound!==this)return
                remote=Messenger(b)
                val start=pending;pending=null
                start?.invoke(remote)
            }
            override fun onServiceDisconnected(n:ComponentName){if(bound===this)release()}
            override fun onNullBinding(n:ComponentName){if(bound===this)release()}
            override fun onBindingDied(n:ComponentName){if(bound===this)release()}
        }
        app=ctx;bound=link
        if(!runCatching{ctx.bindService(Intent(ctx,MindService::class.java),link,Context.BIND_AUTO_CREATE)}.getOrDefault(false))release()
    }
    suspend fun run(ctx:Context,prompt:String,brief:Boolean,threads:Int,progress:(Progress)->Unit):Reply=
        withContext(Dispatchers.Main.immediate){
            if(failure!=null)release()
            main.removeCallbacks(idle)
            val warm=remote!=null
            val start=SystemClock.elapsedRealtime()
            fun elapsed()=SystemClock.elapsedRealtime()-start
            var first=-1L
            var fragment=""
            progress(Progress(if(warm)"Preparing reply…" else "Opening the local model…"))
            suspendCancellableCoroutine{ c->
                var done=false
                lateinit var timeout:Runnable
                fun finish(reply:Reply){
                    if(done)return
                    done=true;main.removeCallbacks(timeout)
                    failure=null
                    if(reply.problem==null)main.postDelayed(idle,25000) else release()
                    if(c.isActive)c.resume(reply)
                }
                timeout=Runnable{finish(Reply(fragment,problem="Time limit reached"))}
                main.postDelayed(timeout,45000)
                failure={finish(Reply(fragment,problem="Model service stopped"))}
                val receiver=Messenger(Handler(Looper.getMainLooper()){m->
                    if(done || !c.isActive)return@Handler true
                    when(m.what){
                        READY->progress(Progress("Reading your prompt…"))
                        PARTIAL->{
                            if(first<0){
                                first=elapsed()
                                main.removeCallbacks(timeout)
                                main.postDelayed(timeout,30000)
                            }
                            fragment=m.data.getString("text").orEmpty()
                            progress(Progress("Writing…",fragment))
                        }
                        COMPLETE->{
                            val v=m.data.getIntArray("stats")
                            val text=m.data.getString("text").orEmpty()
                            if(text.isBlank() || v==null || v.size!=6)finish(Reply("",problem="No reply from the local model"))
                            else finish(Reply(text,Reading(if(first<0)elapsed() else first,elapsed(),v[1],v[0],v[2],
                                m.data.getInt("pss"),threads,v[5]==1,warm)))
                        }
                    }
                    true
                })
                connect(ctx){link->
                    runCatching{requireNotNull(link).send(Message.obtain().apply{
                        replyTo=receiver;data=Bundle().apply{
                            putString("prompt",prompt);putBoolean("short",brief);putInt("threads",threads)
                        }
                    })}.onFailure{finish(Reply("",problem="Connection interrupted"))}
                }
                c.invokeOnCancellation{
                    val cancel=Runnable{if(!done)finish(Reply("",problem="Cancelled"))}
                    if(Looper.myLooper()==Looper.getMainLooper())cancel.run() else main.post(cancel)
                }
            }
        }
}

suspend fun Store.ask(input:String,previous:String="",brief:Boolean=false,test:Boolean=false,
                      progress:(Progress)->Unit={}):Reply {
    fun clean(s:String)=s.replace("<","").replace(">","").trim().take(380)
    val system=when{
        test->"Give one short tip in English."
        brief->"Give one short tip to avoid distractions. English only. "+directions[style]
        else->"You are Rowan, a screen time coach. Give one practical idea in two short English sentences. "+
            directions[style]+" Never claim to grant access."
    }+if(test || goal.isBlank())"" else " Goal: "+clean(goal)
    val prompt="<|im_start|>system\n$system<|im_end|>\n<|im_start|>user\n"+
        (if(previous.isBlank())"" else "Earlier: "+clean(previous)+"\n")+clean(input)+"<|im_end|>\n<|im_start|>assistant\n"
    val mode=p.getInt("speed",0)
    val pm=app.getSystemService(PowerManager::class.java)
    val threads=threadCount(mode,pm.isPowerSaveMode,pm.currentThermalStatus,Runtime.getRuntime().availableProcessors())
    if(pm.currentThermalStatus>=PowerManager.THERMAL_STATUS_SEVERE)
        return Reply("",problem="Phone too warm. Try again later")
    return CoachEngine.run(app,prompt,brief,threads,progress)
}
