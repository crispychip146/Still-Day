package app.stillday

import android.os.PowerManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.util.Locale

private fun secs(value:Long)=String.format(Locale.US,"%.2f s",value/1000.0)
@Composable fun ReadingTile(index:Int,r:Reading){
    Tile{
        K("Run $index  ·  "+if(r.reused)"Model reused" else "New connection",if(r.reused)leaf else apricot)
        PairRow{
            Column(Modifier.weight(1f)){P("First text");H(secs(r.first),24)}
            Column(Modifier.weight(1f)){P("Full reply");H(secs(r.total),24)}
        }
        HorizontalDivider(color=line)
        P("Model load  "+secs(r.load.toLong())+"   ·   "+(if(r.mapped)"Mapped" else "Buffered"))
        P("Input  ${r.input} tokens   ·   Output  ${r.tokens} tokens")
        P("AI process memory  ${r.pss/1024} MiB   ·   ${r.threads} threads")
    }
}
@Composable fun EngineScreen(back:()->Unit){
    val s=db.current
    val mode=s.p.getInt("speed",0)
    val auto=s.p.getBoolean("auto",true)
    val power=s.app.getSystemService(PowerManager::class.java)
    val scope=rememberCoroutineScope()
    var job by remember{mutableStateOf<Job?>(null)}
    var busy by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("")}
    var preview by remember{mutableStateOf("")}
    val reports=remember{mutableStateListOf<Reading>()}
    Stack{
        Head("Local AI",back)
        Box(Modifier.fillMaxWidth().height(136.dp).clip(round)){
            Art(Modifier.matchParentSize())
            Column(Modifier.padding(18.dp)){
                K("On this device",milk)
                H("LFM2.5",30)
                P("350M  ·  4-bit  ·  English",milk)
            }
        }
        H("Speed test",23)
        P("Try the same short prompt twice. The second run reuses the loaded model. Your goal and chat history stay out of the test.")
        if(!busy)Act(if(status.isBlank())"Run speed test" else "Run again"){
            reports.clear();busy=true;preview="";status="Starting…"
            job=scope.launch{
                try{
                    for(i in 1..2){
                        preview=""
                        val reply=s.ask("How can I stop scrolling before bed?",brief=true,test=true){
                            status="Run $i of 2   ·   ${it.stage}";preview=it.text
                        }
                        preview=reply.text
                        if(reply.reading==null){
                            status="Run $i   ·   ${reply.problem}. Try again when your phone is cool."
                            return@launch
                        }
                        reports.add(reply.reading)
                        if(i==1)delay(450)
                    }
                    status="Both runs finished"
                }finally{busy=false}
            }
        } else Act("Stop test",true){job?.cancel();status="Stopped";busy=false}
        if(status.isNotBlank())Tile{
            P(status,leaf)
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(preview.isNotBlank())P(preview,milk,16)
        }
        reports.forEachIndexed{i,r->ReadingTile(i+1,r)}
        if(reports.isNotEmpty())P("Memory is a sample after generation. First text includes opening the model. Results stay on this screen.")
        H("Processor use",23)
        PairRow{
            listOf("Auto","Light","Fast").forEachIndexed{i,v->
                Tag(v,mode==i,Modifier.weight(1f)){if(!busy)s.save{putInt("speed",i)}}
            }
        }
        P(when(mode){
            1->"Use up to two CPU threads to keep other apps responsive."
            2->"Use up to four CPU threads. This may warm the phone."
            else->"Start with up to three CPU threads."
        })
        P("Battery Saver and elevated temperature limit all modes to two threads. New requests pause if the phone gets too hot.")
        if(power.isPowerSaveMode)K("Battery Saver on",apricot)
        Tile{
            PairRow{
                Box(Modifier.weight(1f)){P("Automatic check-in tips",milk,16)}
                Switch(auto,{v->s.save{putBoolean("auto",v)}})
            }
            P("Turn off automatic tips to use less CPU. You can still request a tip on any ticket.")
        }
        P("The model is bundled with Stillday. Its process closes after 25 seconds of inactivity or when you leave the app.")
    }
}
