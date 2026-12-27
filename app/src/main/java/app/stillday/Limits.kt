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

import android.app.TimePickerDialog
import java.util.UUID
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

fun time(n:Int)=String.format(Locale.US,"%02d:%02d",n/60,n%60)
@Composable fun UsageCard(r:Rule,now:Long,rev:Int,click:()->Unit){
    val s=db.current
    Tile(Modifier.clickable(onClick=click)){
        PairRow{
            Column(Modifier.weight(1f)){H(r.title,22);P(if(r.pooled)"Shared budget" else "Per app")}
            P("Edit  ›",leaf)
        }
        val groups=if(r.pooled)mapOf(r.apps.keys.first() to r.apps.values.joinToString(", ")) else r.apps
        groups.forEach{(pkg,name)->
            val used=r.spent(pkg,s::used)
            PairRow{Box(Modifier.weight(1f)){P(name,milk)};P(brief(used)+" / ${r.minutes}m")}
            LinearProgressIndicator(progress={(used/(r.minutes*MIN).toFloat()).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth(),
                color=if(used>=r.minutes*MIN)apricot else leaf,trackColor=line)
        }
        P(if(r.days.size==7)"Every day" else r.days.sorted().joinToString("  "){DayOfWeek.of(it).name.take(3)})
        if(r.from>=0)P("Quiet hours   ${time(r.from)} – ${time(r.until)}",apricot)
        r.apps.forEach{(pkg,name)->
            listOf("pass","hold","rescue").forEach{kind->
                val ms=s.left(kind,pkg)
                if(ms>0)P("$name  ·  $kind  ${clock(ms)}",apricot)
            }
        }
    }
}
@Composable fun Limits(now:Long,rev:Int,go:(String)->Unit,edit:(String)->Unit){
    val s=db.current
    val on=s.enabled && s.connected
    Stack{
        K("Your boundaries",apricot);H("Limits")
        Tile(Modifier.clickable{go("Monitor")}){
            PairRow{P(if(on)"●  Monitoring on" else "○  Monitoring off",if(on)leaf else apricot,16);Spacer(Modifier.weight(1f));P("Manage  ›",milk)}
            if(!on)P("You can set limits now. Turn on monitoring when you’re ready to use them.")
        }
        Act("+   Add app limit"){edit("")}
        if(s.rules.isEmpty()){
            H("Where to begin?",23)
            P("Pick one app, or share a daily allowance across several. Add quiet hours for time you want to protect.")
            Act("Try a practice check-in",true){go("Practice")}
        }
        s.rules.forEach{r->UsageCard(r,now,rev){edit(r.id)}}
    }
}
@Composable fun Monitor(back:()->Unit,rev:Int){
    val s=db.current
    val ctx=LocalContext.current
    fun settings(){runCatching{ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}}
    Stack{
        Head("Monitoring",back)
        K(if(s.connected && s.enabled)"On" else "Off",apricot)
        H("Before you enable access",22)
        P("Stillday uses Android’s Accessibility service to receive the package name when a window changes, including changes outside Stillday. This lets it time selected apps and cover them when your rules apply.",milk,16)
        P("It doesn’t request screen contents, typed text or screenshots. Only selected app identifiers, labels, rules and daily totals are stored on this device. Nothing is uploaded.")
        P("Android shows a broad warning. Access is optional. If you decline, you can still use focus timers, practice and the offline coach.")
        if(s.enabled && s.connected){
            Act("Pause monitoring"){s.save{putBoolean("enabled",false)}}
        }else{
            P("Pause the original Stillday service first if it’s running. After agreeing, select Stillday Alpha limits in Accessibility settings and enable the service.")
            Act("Agree and enable"){
                s.save{putBoolean("enabled",true)}
                if(!s.connected)settings() else back()
            }
            Act("Keep monitoring off",true){s.save{putBoolean("enabled",false)};back()}
        }
        P("You can revoke access completely in Android settings at any time.")
        TextButton({settings()}){Text("Open Accessibility settings")}
    }
}
@Composable fun Editor(old:Rule?,back:()->Unit){
    val s=db.current
    val ctx=LocalContext.current
    val taken=s.rules.filter{it.id!=old?.id}.flatMap{it.apps.keys}.toSet()
    var apps by remember{mutableStateOf<Map<String,String>?>(null)}
    var selection by remember{mutableStateOf(old?.apps?:emptyMap())}
    var q by rememberSaveable{mutableStateOf("")}
    var name by rememberSaveable{mutableStateOf(old?.title?:"")}
    var mins by rememberSaveable{mutableIntStateOf(old?.minutes?:20)}
    var pooled by rememberSaveable{mutableStateOf(old?.pooled?:true)}
    var days by remember{mutableStateOf(old?.days?:(1..7).toSet())}
    var hours by rememberSaveable{mutableStateOf((old?.from?:-1)>=0)}
    var from by rememberSaveable{mutableIntStateOf(old?.from?.takeIf{it>=0}?:1320)}
    var until by rememberSaveable{mutableIntStateOf(old?.until?.takeIf{it>=0}?:420)}
    var deleting by remember{mutableStateOf(false)}
    LaunchedEffect(Unit){apps=withContext(Dispatchers.IO){ctx.choices()-taken}}
    fun choose(value:Int,save:(Int)->Unit){TimePickerDialog(ctx,{_,h,m->save(h*60+m)},value/60,value%60,true).show()}
    Stack{
        Head(if(old==null)"New limit" else "Edit limit",back)
        K("Choose apps  ·  ${selection.size}")
        OutlinedTextField(q,{q=it},label={Text("Search apps")},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=round)
        val filtered=apps?.entries?.filter{it.value.contains(q,true) || it.key.contains(q,true)}
        if(filtered==null)P("Finding apps…") else if(filtered.isEmpty())P("No matching apps. Apps already in other limits are hidden.")
        else LazyColumn(Modifier.fillMaxWidth().heightIn(max=242.dp).clip(round).background(panel)){
            items(filtered,key={it.key}){(pkg,title)->
                val selected=pkg in selection
                Row(Modifier.fillMaxWidth().clickable{selection=if(selected)selection-pkg else selection+(pkg to title)}.padding(13.dp,6.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Checkbox(selected,null,Modifier.size(36.dp))
                    Column(Modifier.weight(1f)){P(title,milk,16);P(pkg,mute,11)}
                }
            }
        }
        if(selection.isNotEmpty())P(selection.values.joinToString("  ·  "),leaf)
        if(selection.size>1){
            PairRow{Tag("Shared",pooled,Modifier.weight(1f)){pooled=true};Tag("Each app",!pooled,Modifier.weight(1f)){pooled=false}}
            P(if(pooled)"All selected apps draw from one daily budget." else "Each app gets the full budget.")
        }
        OutlinedTextField(name,{name=it.take(42)},label={Text("Limit name (optional)")},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=round)
        Step("Daily allowance",mins,1,1440){mins=it}
        PairRow{listOf(2,15,30,60).forEach{v->Tag("$v min",v==mins,Modifier.weight(1f)){mins=v}}}
        K("Active days")
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            (1..7).forEach{day->Tag("MTWTFSS"[day-1].toString(),day in days,Modifier.weight(1f)){
                days=if(day in days)days-day else days+day
            }}
        }
        if(days.isEmpty())P("Select at least one day.",apricot)
        PairRow{H("Quiet hours",21);Spacer(Modifier.weight(1f));Switch(hours,{hours=it})}
        if(hours){
            PairRow{
                Tag("From  "+time(from),false,Modifier.weight(1f)){choose(from){from=it}}
                Tag("Until  "+time(until),false,Modifier.weight(1f)){choose(until){until=it}}
            }
            P(if(from==until)"Choose two different times." else "Quiet hours start on selected days. Only emergency access is available during this time.")
        }
        Act("Save limit",enabled=selection.isNotEmpty() && days.isNotEmpty() && (!hours || from!=until)){
            val id=old?.id?:UUID.randomUUID().toString()
            s.change(id,Rule(id,name.trim().ifEmpty{if(selection.size==1)selection.values.first() else "Daily group"},
                selection,mins,pooled && selection.size>1,if(hours)from else -1,if(hours)until else -1,days))
            back()
        }
        if(old!=null)Act(if(deleting)"Confirm removal" else "Remove limit",true){
            if(deleting){s.change(old.id,null);back()} else deleting=true
        }
    }
}
