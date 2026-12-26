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

import kotlin.math.*
import kotlin.random.Random

val pine=Color(0xff101917)
val panel=Color(0xff1c2925)
val leaf=Color(0xffc4e2b3)
val milk=Color(0xfff4f3e9)
val mute=Color(0xffadbbb2)
val apricot=Color(0xfff3b388)
val line=Color(0xff35463e)
val round=RoundedCornerShape(24.dp)
val scheme=darkColorScheme(primary=leaf,onPrimary=pine,background=pine,onBackground=milk,surface=panel,onSurface=milk,
    surfaceVariant=line,onSurfaceVariant=mute,outline=line,secondary=apricot)
@Composable fun H(t:String,n:Int=34,c:Color=milk)=Text(t,color=c,fontSize=n.sp,lineHeight=(n+5).sp,fontFamily=FontFamily.Serif)
@Composable fun P(t:String,c:Color=mute,n:Int=14)=Text(t,color=c,fontSize=n.sp,lineHeight=(n+6).sp)
@Composable fun K(t:String,c:Color=leaf)=Text(t.uppercase(Locale.US),color=c,fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)
@Composable fun Act(t:String,alt:Boolean=false,enabled:Boolean=true,mod:Modifier=Modifier.fillMaxWidth(),action:()->Unit){
    Button(action,modifier=mod.heightIn(min=50.dp),enabled=enabled,colors=ButtonDefaults.buttonColors(
        containerColor=if(alt)line else leaf,contentColor=if(alt)milk else pine),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp)){
        Text(t,textAlign=TextAlign.Center,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
    }
}
@Composable fun Tag(t:String,on:Boolean,mod:Modifier=Modifier,action:()->Unit){
    Box(mod.heightIn(min=43.dp).clip(CircleShape).background(if(on)leaf else panel).clickable(onClick=action)
        .padding(horizontal=10.dp,vertical=10.dp),contentAlignment=Alignment.Center){
        Text(t,color=if(on)pine else milk,fontSize=14.sp,textAlign=TextAlign.Center)
    }
}
@Composable fun Tile(mod:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    Column(mod.fillMaxWidth().clip(round).background(panel).padding(19.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
}
@Composable fun Stack(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=21.dp,vertical=14.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp),content=content)
}
@Composable fun PairRow(content:@Composable RowScope.()->Unit)=Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically,content=content)
@Composable fun Head(title:String,back:()->Unit){
    PairRow{Tag("‹  Back",false){back()};Spacer(Modifier.weight(1f));K("Stillday")}
    H(title)
}
@Composable fun Step(t:String,v:Int,min:Int,max:Int,by:Int=1,suffix:String=" min",set:(Int)->Unit){
    PairRow{
        Column(Modifier.weight(1f)){P(t);H("$v$suffix",22)}
        Tag("  −  ",false){set((v-by).coerceAtLeast(min))}
        Tag("  +  ",true){set((v+by).coerceAtMost(max))}
    }
}
@Composable fun Art(mod:Modifier=Modifier){
    Canvas(mod){
        val w=size.width;val h=size.height
        val rand=Random(29)
        drawRect(Brush.verticalGradient(listOf(Color(0xff233d40),Color(0xff967575),Color(0xfff1aa79),Color(0xffffd69c)),endY=h*.81f))
        repeat(72){
            drawCircle(milk.copy(alpha=rand.nextFloat()*.65f),rand.nextFloat()*1.3f+.4f,Offset(rand.nextFloat()*w,rand.nextFloat()*h*.49f))
        }
        val sun=Offset(w*.755f,h*.485f)
        val r=min(w*.118f,h*.185f)
        drawCircle(Brush.radialGradient(listOf(Color(0x99ffdb96),Color.Transparent),sun,r*2.7f),r*2.7f,sun)
        repeat(3){drawCircle(Color(0x44ffe8bd),r*(1.24f+it*.29f),sun,style=Stroke(1.35f))}
        drawCircle(Color(0xffffe2a4),r,sun)
        repeat(3){
            val x=w*(.495f+it*.05f);val y=h*listOf(.49f,.426f,.46f)[it]
            val b=w*.015f
            drawPath(Path().apply{moveTo(x-b,y-b*.3f);quadraticTo(x-b*.3f,y-b*.4f,x,y+b*.25f);quadraticTo(x+b*.25f,y-b*.5f,x+b,y-b*.55f)},pine,style=Stroke(1.8f))
        }
        fun ridge(color:Long,ys:List<Float>,trees:Boolean=false){
            val path=Path().apply{moveTo(0f,h)}
            for(i in 0..240){
                val x=w*i/240
                val f=i/240f*(ys.size-1)
                val j=f.toInt().coerceAtMost(ys.lastIndex-1)
                val y=h*(ys[j]+(ys[j+1]-ys[j])*(f-j)+sin(i*.24f)*.009f+rand.nextFloat()*.013f)
                path.lineTo(x,y)
                if(trees && rand.nextFloat()>.49f){
                    val a=h*(.025f+rand.nextFloat()*.12f)*(.25f+abs(i-120)/90f)
                    repeat(4){k->
                        val top=y-a+k*a*.184f;val span=a*(.064f+k*.025f)
                        drawPath(Path().apply{moveTo(x,top);lineTo(x-span,top+a*.32f);lineTo(x+span,top+a*.32f);close()},Color(color))
                    }
                    drawLine(Color(color),Offset(x,y-a),Offset(x,y+4),2f)
                }
            }
            path.lineTo(w,h);path.close();drawPath(path,Color(color))
        }
        ridge(0xffaa7770,listOf(.52f,.56f,.48f,.57f,.6f,.53f,.63f,.69f,.64f,.554f,.53f))
        ridge(0xff755d62,listOf(.46f,.55f,.59f,.66f,.6f,.69f,.73f,.68f,.57f))
        ridge(0xff40565a,listOf(.72f,.68f,.76f,.788f,.71f,.68f,.58f))
        ridge(0xff284344,listOf(.59f,.7f,.79f,.83f,.93f,.83f,.75f),true)
        ridge(0xff162e2c,listOf(.76f,.84f,.95f,.87f,.82f,.8f,.65f),true)
        drawRect(Brush.horizontalGradient(listOf(Color(0x77101f20),Color.Transparent),endX=w*.75f))
    }
}
@Composable fun Glyph(i:Int,col:Color){
    Canvas(Modifier.size(24.dp)){
        val u=size.width/24
        val s=Stroke(u*1.75f,cap=StrokeCap.Round)
        fun p(x:Int,y:Int)=Offset(x*u,y*u)
        fun l(a:Int,b:Int,c:Int,d:Int)=drawLine(col,p(a,b),p(c,d),u*1.8f,StrokeCap.Round)
        when(i){
            0->{drawCircle(col,5*u,center,style=s)
                for(j in 0..7){val a=j*PI/4;val v=Offset(cos(a).toFloat(),sin(a).toFloat());drawLine(col,center+v*(8*u),center+v*(10*u),s.width,StrokeCap.Round)}}
            1->{l(5,3,19,3);l(5,21,19,21);l(6,4,6,7);l(18,4,18,7);l(6,7,18,17);l(18,7,6,17);l(6,17,6,20);l(18,17,18,20)}
            2->{listOf(12,6,9,3).forEachIndexed{a,b->l(4+5*a,20,4+5*a,b)}}
            3->{drawRoundRect(col,p(2,3),Size(20*u,15*u),CornerRadius(6*u),style=s);l(9,18,6,21);l(8,10,8,11);l(12,10,12,11);l(16,10,16,11)}
            else->{drawCircle(col,8*u,p(12,14),style=s);l(10,2,14,2);l(12,6,12,2);l(12,14,15,11)}
        }
    }
}
