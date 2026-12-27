package app.stillday

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.*

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import android.os.Bundle
import androidx.compose.ui.semantics.*

class MainActivity:ComponentActivity(){
    private var request by mutableStateOf<String?>(null)
    private val store get()=(application as StillApp).store
    private fun handle(i:Intent){
        request=i.getStringExtra("check")?.takeIf{store.rule(it)!=null}
        i.removeExtra("check")
    }
    override fun onStop(){CoachEngine.release();super.onStop()}
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);handle(intent)}
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(0xff101917.toInt()))
        store.prune()
        if(state==null)handle(intent)
        setContent{
            MaterialTheme(colorScheme=scheme){
                CompositionLocalProvider(db provides store){
                    Surface(color=pine){
                        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()){
                            var now by remember{mutableLongStateOf(System.currentTimeMillis())}
                            var page by rememberSaveable{mutableStateOf("Today")}
                            LaunchedEffect(page,store.revision){
                                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
                                    while(true){store.finish();now=System.currentTimeMillis();store.time=now
                                        val live=page=="Check" || page=="Limits" || (store.running && !store.paused)
                                        delay(if(live)1000L else MIN-now%MIN)}
                                }
                            }
                            var tab by rememberSaveable{mutableStateOf("Today")}
                            var editing by rememberSaveable{mutableStateOf("")}
                            var pkg by rememberSaveable{mutableStateOf("")}
                            val tabs=listOf("Today","Limits","Insights","Coach")
                            fun go(name:String){
                                if(name in tabs)tab=name
                                if(name=="Practice"){pkg="";page="Check"}else page=name
                            }
                            fun back(){go(if(page in tabs)"Today" else tab)}
                            LaunchedEffect(request){
                                request?.let{pkg=it;page="Check";request=null}
                            }
                            BackHandler(page!="Today"){back()}
                            Column{
                                Box(Modifier.weight(1f)){
                                    key(page,pkg){
                                        Dashboard(page,editing,pkg,now,store.revision,::go,::back,{editing=it;page="Edit"}){
                                            val launch=packageManager.getLaunchIntentForPackage(pkg)
                                            back()
                                            if(launch!=null)runCatching{startActivity(launch)}
                                        }
                                    }
                                }
                                if(page in tabs){
                                    Row(Modifier.fillMaxWidth().padding(13.dp,7.dp,13.dp,12.dp),
                                        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                                        Row(Modifier.weight(1f).clip(CircleShape).background(panel).padding(5.dp)){
                                            tabs.forEachIndexed{i,name->
                                                val active=page==name
                                                val color=if(active)leaf else mute
                                                Column(Modifier.weight(1f).clip(CircleShape).background(if(active)line else Color.Transparent)
                                                    .clickable{go(name)}.padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally){
                                                    Glyph(i,color);Text(name,fontSize=11.sp,color=color)
                                                }
                                            }
                                        }
                                        Box(Modifier.size(57.dp).clip(CircleShape).background(leaf).clickable{go("Focus")}.semantics{contentDescription="Focus timer"},contentAlignment=Alignment.Center){
                                            Glyph(4,pine)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable fun Dashboard(page:String,id:String,pkg:String,now:Long,rev:Int,go:(String)->Unit,back:()->Unit,edit:(String)->Unit,launch:()->Unit){
    val s=db.current
    when(page){
        "Today" -> Today(now,rev,go)
        "Limits" -> Limits(now,rev,go,edit)
        "Edit" -> Editor(s.rules.find{it.id==id},back)
        "Monitor" -> Monitor(back,rev)
        "Insights" -> Insights(now,rev)
        "Coach" -> Coach(rev,go)
        "Focus" -> Focus(now,rev,back)
        "Check" -> CheckIn(pkg,now,rev,back,launch)
        "Chat" -> Chat(back)
        "Engine" -> EngineScreen(back)
        "About" -> About(back)
    }
}
@Composable fun Today(now:Long,rev:Int,go:(String)->Unit){
    val s=db.current
    val active=s.connected && s.enabled
    val focus=s.session()
    val streak=(if(s.total(key="sessions")>0)0L else 1L).let{n->(n..30L).takeWhile{s.total(s.today.minusDays(it),"sessions")>0}.size}
    Stack{
        PairRow{
            K("Stillday",apricot);Spacer(Modifier.weight(1f))
            Text(s.today.format(DateTimeFormatter.ofPattern("EEE, d MMM",Locale.US)),color=mute,fontSize=14.sp,modifier=Modifier.clickable{go("About")})
        }
        H("Your day")
        Box(Modifier.fillMaxWidth().height(192.dp).clip(round).clickable{go("Insights")}){
            Art(Modifier.matchParentSize())
            Column(Modifier.padding(20.dp)){
                K("Selected apps",milk)
                H(brief(s.total()),44)
            }
            Box(Modifier.align(Alignment.BottomStart).padding(18.dp)){P("${s.rules.sumOf{it.apps.size}} apps   ·   ${s.total(key="stops")} pauses",milk)}
        }
        PairRow{
            Tile(Modifier.weight(1f).clickable{go("Focus")}){K("Focus");H(brief(s.total(key="focus")),26);P("Completed",mute,12)}
            Tile(Modifier.weight(1f).clickable{go("Insights")}){K("Streak",apricot);H("$streak "+if(streak==1)"day" else "days",26);P("Daily focus",mute,12)}
        }
        if(focus!=null){
            Act((if(s.paused)"Paused" else if(focus.rest)"Break" else "Focusing")+"   ·   "+clock(focus.left)){go("Focus")}
        }
        when{
            s.rules.isEmpty()->Tile{
                H("Make a little space",23)
                P("Pick the apps you want to limit.")
                Act("Choose apps"){go("Limits")}
            }
            !active->Tile{
                H("Limits are off",22);P("Turn on monitoring to start tracking selected apps.")
                Act("Set up monitoring"){go("Monitor")}
            }
            else->{
                H("Limits today",23)
                s.rules.forEach{UsageCard(it,now,rev){go("Limits")}}
            }
        }
        if(focus==null)Act("Start a focus session",true){go("Focus")}
        P(listOf("One small pause can change the next hour.","Make room for the things you meant to do.","Your attention is yours to spend.","Give one thing your full attention today.")[s.today.dayOfYear%4],apricot,16)
        TextButton({go("About")}){Text("About Stillday  ·  Privacy")}
    }
}
@Composable fun Focus(now:Long,rev:Int,back:()->Unit){
    val s=db.current
    var work by rememberSaveable{mutableIntStateOf(25)}
    var cycle by rememberSaveable{mutableStateOf(false)}
    var rest by rememberSaveable{mutableIntStateOf(5)}
    var times by rememberSaveable{mutableIntStateOf(4)}
    val f=s.session()
    Stack{
        Head("Focus",back)
        Box(Modifier.fillMaxWidth().height(282.dp).clip(round)){
            Art(Modifier.matchParentSize())
            Column(Modifier.padding(21.dp)){
                K(when{f==null->"Ready";s.paused->"Paused";f.rest->"Rest";else->"Focusing"},milk)
                H(clock(f?.left?:work*MIN),50)
            }
            Box(Modifier.align(Alignment.BottomStart).padding(20.dp)){
                P(if(f!=null)"Round ${f.round} of ${s.rounds}" else "A quiet stretch of time",milk)
            }
        }
        if(f==null){
            PairRow{Tag("Single",!cycle,Modifier.weight(1f)){cycle=false};Tag("Pomodoro",cycle,Modifier.weight(1f)){cycle=true}}
            Step("Focus length",work,1,120,5){work=it}
            PairRow{listOf(1,15,25,45).forEach{n->Tag("$n min",work==n,Modifier.weight(1f)){work=n}}}
            if(cycle){
                Step("Break",rest,1,30){rest=it}
                Step("Rounds",times,2,8,1,""){times=it}
            }
            Act("Begin focus"){s.start(work,if(cycle)rest else 0,if(cycle)times else 1)}
        }else{
            Act(if(s.paused)"Resume" else "Pause"){s.pause()}
            Act("End session",true){s.stop()}
        }
        P(if(s.enabled && s.connected && s.rules.isNotEmpty())"All selected apps pause during focus. Daily limits and quiet hours still apply on breaks."
            else "Timer only. Add a limit and enable monitoring to pause apps during focus.")
        P("Only finished sessions count toward your streak. The timer runs silently.")
    }
}
@Composable fun Insights(now:Long,rev:Int){
    val s=db.current
    val days=(6 downTo 0).map{s.today.minusDays(it.toLong())}
    val peak=days.maxOf{s.total(it)}.coerceAtLeast(1)
    var selected by rememberSaveable{mutableIntStateOf(6)}
    val d=days[selected]
    Stack{
        K("Last seven days",apricot);H("Insights")
        Tile{
            K(d.format(DateTimeFormatter.ofPattern("EEEE, d MMM",Locale.US)))
            H(brief(s.total(d)),35)
            P("Time in selected apps")
            PairRow{
                days.forEachIndexed{i,day->
                    Column(Modifier.weight(1f).clickable{selected=i},horizontalAlignment=Alignment.CenterHorizontally){
                        Box(Modifier.height(112.dp),contentAlignment=Alignment.BottomCenter){
                            Box(Modifier.width(19.dp).height((4+106f*s.total(day)/peak).dp).clip(CircleShape).background(if(i==selected)leaf else line))
                        }
                        P(day.dayOfWeek.name.take(1),if(i==selected)leaf else mute)
                    }
                }
            }
        }
        Tile{
            listOf("Completed focus" to brief(s.total(d,"focus")),"Limit screens shown" to s.total(d,"stops"),
                "Passes used" to s.total(d,"passes"),"Emergency openings" to s.total(d,"rescues")).forEach{(k,v)->
                PairRow{P(k);Spacer(Modifier.weight(1f));P(v.toString(),milk,16)}
            }
        }
        H("By app",23)
        val apps=s.rules.flatMap{it.apps.entries}.sortedByDescending{s.total(d,"use.${it.key}")}
        if(apps.isEmpty())P("Add apps in Limits to start measuring usage.")
        apps.forEach{(pkg,name)->PairRow{P(name,milk);Spacer(Modifier.weight(1f));P(brief(s.total(d,"use.$pkg")),leaf)}}
        P("Tracking begins when monitoring is enabled. Totals include apps removed later.")
    }
}
