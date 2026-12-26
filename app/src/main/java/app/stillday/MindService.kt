package app.stillday

import android.app.Service
import android.content.*
import android.os.*
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.*

val voices=listOf("Gentle","Blunt","Playful","Witty","Encouraging","Reflective","Sceptical","Concise")
private val directions=listOf("Be warm and patient.","Speak plainly and directly.","Use a playful metaphor.",
    "Add dry humor.","Celebrate small wins.","Ask one thoughtful question.","Question the plan respectfully.","Use fewer than fifteen words.")

class MindService:Service(){
    private external fun generate(location:String,b:ByteArray,classify:Boolean):ByteArray?
    private val worker=Executors.newSingleThreadExecutor()
    private fun model():File{
        val file=File(noBackupFilesDir,"lfm-350m-v1.gguf")
        if(file.isFile && file.length()==219312832L)return file
        val tmp=File(noBackupFilesDir,"loading.tmp")
        val digest=MessageDigest.getInstance("SHA-256")
        try{
            assets.open("model.gguf").use{input->tmp.outputStream().use{out->
                val bytes=ByteArray(262144)
                while(true){
                    val n=input.read(bytes)
                    if(n<0)break
                    out.write(bytes,0,n);digest.update(bytes,0,n)
                }
            }}
            check(digest.digest().joinToString(""){"%02x".format(it)}=="3d10b6ab8fc91a919534b9558e266255aca0bbc7f6d015963599aa9e74e05b1d")
            check(tmp.renameTo(file))
            return file
        }finally{tmp.delete()}
    }
    private val inbox=Messenger(Handler(Looper.getMainLooper()){msg->
        val peer=msg.replyTo
        val prompt=msg.data.getString("prompt").orEmpty()
        worker.execute{
            val result=runCatching{
                System.loadLibrary("still")
                generate(model().path,prompt.toByteArray(),false)?.decodeToString()?.trim().orEmpty()
            }.getOrDefault("")
            runCatching{peer.send(Message.obtain().apply{data=Bundle().apply{putString("result",result)}})}
        }
        true
    })
    override fun onBind(intent:Intent)=inbox.binder
    override fun onDestroy(){
        worker.shutdownNow()
        super.onDestroy()
        // This service runs exclusively in the private :mind process.
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

suspend fun Store.ask(input:String,previous:String=""):String?=withContext(Dispatchers.Main.immediate){
    fun clean(s:String)=s.replace("<","").replace(">","").trim().take(420)
    val system="You are Rowan, a screen time coach. Give one practical suggestion in English in two short sentences. "+
        directions[style]+" Never claim to change settings or grant access."+
        if(goal.isBlank())"" else " My goal is "+clean(goal)
    val prompt="<|im_start|>system\n$system<|im_end|>\n<|im_start|>user\n"+
        (if(previous.isBlank())"" else "Earlier: "+clean(previous)+"\n")+clean(input)+"<|im_end|>\n<|im_start|>assistant\n"
    withTimeoutOrNull(45000L){
        suspendCancellableCoroutine<String?>{ c->
            var bound=false
            lateinit var conn:ServiceConnection
            fun close(){if(bound){bound=false;runCatching{app.unbindService(conn)}}}
            fun finish(s:String?){
                if(c.isActive)c.resume(s?.takeIf{it.isNotBlank()})
                close()
            }
            val reply=Messenger(Handler(Looper.getMainLooper()){finish(it.data.getString("result"));true})
            conn=object:ServiceConnection{
                override fun onServiceConnected(n:ComponentName,b:IBinder){
                    runCatching{Messenger(b).send(Message.obtain().apply{
                        replyTo=reply;data=Bundle().apply{putString("prompt",prompt)}
                    })}.onFailure{finish(null)}
                }
                override fun onServiceDisconnected(n:ComponentName)=finish(null)
                override fun onBindingDied(n:ComponentName)=finish(null)
                override fun onNullBinding(n:ComponentName)=finish(null)
            }
            bound=runCatching{app.bindService(Intent(app,MindService::class.java),conn,Context.BIND_AUTO_CREATE)}.getOrDefault(false)
            if(!bound)finish(null)
            c.invokeOnCancellation{Handler(Looper.getMainLooper()).post{close()}}
        }
    }
}
