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

import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import android.os.SystemClock
import androidx.compose.ui.platform.LocalFocusManager

@Composable fun Coach(rev:Int,go:(String)->Unit){
    val s=db.current
    var goal by rememberSaveable{mutableStateOf(s.goal)}
    Stack{
        K("Private  ·  On device",apricot);H("Gatekeeper")
        Tile{
            H("Meet Rowan",24)
            P("A local AI coach to help you pause before opening an app. Your rules decide access.")
            Act("Chat with Rowan"){go("Chat")}
            Act("Practice a check-in",true){go("Practice")}
        }
        Tile(Modifier.clickable{go("Engine")}){
            PairRow{K("Local AI");Spacer(Modifier.weight(1f));P("Settings  ›",leaf)}
            H("Test this phone",22)
            P("Check reply speed, memory and processor settings.")
        }
        H("Personality",23)
        voices.chunked(2).forEachIndexed{r,pair->
            PairRow{pair.forEachIndexed{j,v->val n=r*2+j;Tag(v,s.style==n,Modifier.weight(1f)){s.save{putInt("style",n)}}}}
        }
        H("Strictness",23)
        PairRow{(1..5).forEach{n->Tag("$n",s.level==n,Modifier.weight(1f)){s.save{putInt("level",n)}}}}
        val cap=capacity(s.level,0)
        P("Up to $cap min per pass and ${cap*2} extra min per app per day. Breaks include a ${5*s.level} second pause. Emergency access stays available.")
        H("Remember my goal",23)
        OutlinedTextField(goal,{goal=it.take(200)},modifier=Modifier.fillMaxWidth(),shape=round,
            placeholder={Text("I want to read more before bed.")})
        P("Only this goal carries across chats. Clear it and save to forget it.")
        Act(if(goal==s.goal)"Goal saved" else "Save goal",enabled=goal!=s.goal){s.save{putString("goal",goal)}}
        TextButton({go("About")}){Text("Model, privacy and licenses")}
    }
}
@Composable fun Chat(back:()->Unit){
    val s=db.current
    val scope=rememberCoroutineScope()
    val focus=LocalFocusManager.current
    val messages=remember{mutableStateListOf<Pair<Boolean,String>>()}
    val scroll=rememberScrollState()
    var text by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var active by remember{mutableStateOf<Job?>(null)}
    var stream by remember{mutableStateOf(Progress(""))}
    var timing by remember{mutableStateOf("")}
    LaunchedEffect(messages.size,busy,scroll.maxValue){scroll.scrollTo(scroll.maxValue)}
    Column(Modifier.fillMaxSize().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        PairRow{Tag("‹  Back",false){back()};H("Rowan",26);Spacer(Modifier.weight(1f));K("Local AI")}
        Column(Modifier.weight(1f).verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(14.dp)){
            P("Chats clear when you leave. AI can make mistakes. The first response may take a little longer.")
            Tile{P("What would you like to make time for today?",milk,17)}
            messages.forEach{(user,msg)->
                if(user)Text(msg,Modifier.align(Alignment.End).clip(round).background(leaf).padding(16.dp),color=pine)
                else Tile{P(msg,milk,16)}
            }
            if(busy)Tile{P(stream.stage,apricot);if(stream.text.isNotBlank())P(stream.text,milk,16)}
            else if(timing.isNotEmpty())P(timing,leaf)
        }
        OutlinedTextField(text,{text=it.take(340)},placeholder={Text("Ask about your habits…")},maxLines=4,modifier=Modifier.fillMaxWidth(),shape=round)
        if(busy)Act("Stop reply",true){active?.cancel();busy=false;timing="Reply stopped"}
        else Act("Send",enabled=text.isNotBlank()){
            focus.clearFocus()
            val prev=messages.takeLast(2).joinToString(" "){it.second}
            val q=text.trim();text="";busy=true;messages.add(true to q)
            active=scope.launch{
                val msg=s.ask(q,prev){stream=it}
                timing=msg.reading?.let{"First text  ${it.first} ms   ·   ${it.threads} threads"}?:msg.problem.orEmpty()
                messages.add(false to msg.text.ifBlank{"I couldn’t finish that reply. You can try again."})
                busy=false
            }
        }
    }
}
@Composable fun Ticket(n:Int,practice:Boolean,accept:()->Unit){
    val density=LocalDensity.current
    var distance by remember{mutableFloatStateOf(0f)}
    val target=with(density){56.dp.toPx()}
    val latest by rememberUpdatedState(accept)
    Column(Modifier.fillMaxWidth().offset(y=with(density){distance.toDp()}).clip(round).background(leaf)
        .semantics{onClick("Activate pass"){latest();true}}
        .pointerInput(n){
            detectVerticalDragGestures(onDragCancel={distance=0f},onDragEnd={
                if(distance>=target*.85f)latest()
                distance=0f
            }){change,dy->change.consume();distance=(distance+dy).coerceIn(0f,target)}
        }.padding(19.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
        K(if(practice)"Practice ticket" else "Single app pass",pine)
        H("$n min",37,pine)
        HorizontalDivider(color=pine.copy(alpha=.28f))
        P(if(distance>=target*.85f)"Release to activate" else "↓   Pull down to activate",pine)
    }
    TextButton(accept,Modifier.fillMaxWidth()){Text(if(practice)"Activate practice ticket" else "Activate and open app")}
}
@Composable fun CheckIn(pkg:String,now:Long,rev:Int,back:()->Unit,launch:()->Unit){
    val s=db.current
    val practice=pkg.isBlank()
    val title=if(practice)"Sample app" else s.rule(pkg)?.apps?.get(pkg)?:"App"
    val state=if(practice)Block.BUDGET else s.state(pkg)
    val cap=if(practice)capacity(s.level,0) else s.allowance(pkg)
    val focus=LocalFocusManager.current
    var reason by remember{mutableStateOf("")}
    var task by rememberSaveable{mutableStateOf(true)}
    var mins by rememberSaveable{mutableIntStateOf(1)}
    var submitted by remember{mutableStateOf(false)}
    var wait by remember{mutableLongStateOf(0L)}
    var tip by remember{mutableStateOf<String?>(null)}
    var done by remember{mutableStateOf("")}
    var requestTip by remember{mutableStateOf(false)}
    var stream by remember{mutableStateOf(Progress(""))}
    var note by remember{mutableStateOf("")}
    LaunchedEffect(submitted,requestTip,done){
        if(submitted && requestTip && done.isBlank()){
            val msg=s.ask("I want to $reason on $title. How can I stay focused?",brief=true){stream=it}
            note=msg.problem.orEmpty()
            tip=msg.text.ifBlank{if(task)"Finish your task and close $title before checking anything else." else "When the timer ends, put the phone down and stretch."}
        }
    }
    Stack{
        Head(if(practice)"Practice" else "Check in",back)
        K(title,apricot)
        when{
            done.isNotBlank()->{
                H(done,25);P("This was only a rehearsal. Your real limits are unchanged.");Act("Done"){back()}
            }
            state==Block.OPEN->{P("The limit is no longer active.");Act("Continue"){launch()}}
            state==Block.FOCUS->H("Your focus session is still running.",24)
            state==Block.HOURS->H("It’s quiet time until "+time(s.rule(pkg)!!.until)+".",24)
            state==Block.HOLD->H("Try again in "+clock(s.left("hold",pkg)),25)
            cap==0->H("You’ve used your extra minutes for today.",24)
            !submitted->{
                H("What brings you here?",25)
                P(if(practice)"Try a one-minute pass without opening another app." else "The daily budget is up. You can still choose a short, intentional visit.")
                PairRow{Tag("Specific task",task,Modifier.weight(1f)){task=true};Tag("A break",!task,Modifier.weight(1f)){task=false}}
                OutlinedTextField(reason,{reason=it.take(240)},shape=round,modifier=Modifier.fillMaxWidth(),maxLines=4,
                    placeholder={Text(if(task)"Reply to a message…" else "Unwind after studying…")})
                Step("Time requested",mins,1,cap){mins=it}
                P("Up to $cap min available. Your reason stays here. AI advice is optional and won’t change access.")
                Act("Review my pass",enabled=reason.trim().length>=3 && mins<=cap){
                    focus.clearFocus();submitted=true
                    stream=Progress("");note=""
                    requestTip=s.p.getBoolean("auto",true)
                    wait=SystemClock.elapsedRealtime()+if(task)0 else s.level*5000L
                }
                Act("Hold for 5 minutes",true){
                    if(practice)done="Five-minute hold started." else {s.deadline("hold",pkg,5);back()}
                }
            }
            else->{
                val left=wait-SystemClock.elapsedRealtime().also{s.time}
                if(!requestTip)Act("Ask Rowan for a tip",true){requestTip=true}
                else Tile{
                    K(if(note.isNotEmpty())"Check-in  ·  $note" else "Rowan  ·  Local AI")
                    P(tip?:stream.text.ifBlank{stream.stage},milk,16)
                    if(tip==null)LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if(left>0)H("Take a moment  "+clock(left),24)
                else Ticket(mins,practice){
                    if(practice)done="Pass activated."
                    else if(s.grant(pkg,mins))launch() else back()
                }
                if(left<=0)P("The countdown starts when you activate your pass, even if you leave the app.")
                Act("Change request",true){submitted=false;tip=null;requestTip=false}
            }
        }
        if(!practice && state!=Block.OPEN){
            TextButton({s.deadline("rescue",pkg,5);s.add("rescues");launch()}){Text("Emergency access  ·  5 min",color=apricot)}
        }
    }
}

@Composable fun About(back:()->Unit){
    val s=db.current
    var license by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf(false)}
    Stack{
        Head("Stillday",back);K("0.2.0  ·  Early test build",apricot)
        P("English coaching runs offline with LiquidAI LFM2.5-350M QAD Q4_0 and llama.cpp. Model responses may be wrong. All timers and passes follow your settings.")
        P("Rules and your saved goal stay in private app storage. Daily statistics are kept for up to 31 calendar days, cleaned on launch. Chats and reasons are temporary. No accounts, ads or uploads.")
        P("App detection is best effort. Split screen, system windows and some phone settings can interrupt monitoring. This is a self-control tool. You can always turn it off.")
        Act("Liquid model license",true){license="LFM-LICENSE.txt"}
        Act("llama.cpp license",true){license="LLAMA-LICENSE.txt"}
        if(license.isNotBlank())P(remember(license){s.app.assets.open(license).bufferedReader().use{it.readText()}})
        Act(if(confirm)"Confirm reset" else "Erase local data",true){
            if(confirm){s.reset();back()} else confirm=true
        }
        P("Reset clears limits, timers, saved preferences and statistics. Revoke Accessibility separately in Android settings.")
    }
}
