package dev.career.desk

import android.content.ClipData
import android.graphics.BitmapFactory
import kotlinx.coroutines.*
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

internal fun Workspace.link(context:Context,url:String) {
    if(!hostSafe(url)){tip("缺少有效的 HTTPS 来源链接");return}
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    }.onFailure {tip("暂时无法打开链接，请检查浏览器是否可用")}
}
internal fun Workspace.copy(context:Context,value:String,label:String="已复制") {
    if(value.isBlank())return
    val clip=ClipData.newPlainText("求职内容",value)
    if(Build.VERSION.SDK_INT>=33)clip.description.extras=PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE",true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    tip(label)
}

@Composable internal fun Page(
    title:String, compact:Boolean=false, side:Dp=Side, subtitle:String="",
    tools:@Composable RowScope.()->Unit={},foot:(@Composable RowScope.()->Unit)?=null,
    content:@Composable ColumnScope.()->Unit
) {
    val exit=LocalExit.current
    val state=rememberScrollState()
    val glass=rememberLayerBackdrop()
    val top=TopSafe
    val palette=C
    val limit=with(LocalDensity.current){64.dp.toPx()}
    val lift by remember { derivedStateOf { (state.value/limit).coerceIn(0f,1f) } }
    val parent=LocalOnRoot.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().layerBackdrop(glass).background(C.paper)
            .verticalScroll(state).padding(top=top+if(parent) 16.dp else 63.dp,bottom=if(foot!=null)BottomSafe+111.dp else if(parent) Tail else BottomSafe+39.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max=735.dp).fillMaxWidth().padding(horizontal=side)) {
                if(!compact || parent){
                    Row(Modifier.fillMaxWidth().padding(start=3.dp,end=1.dp,top=if(parent) 3.dp else 8.dp,bottom=if(subtitle.isEmpty())22.dp else 5.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        T(title,if(parent)33 else 29,C.ink,Bold,Modifier.weight(1f),lines=2)
                        if(parent)tools()
                    }
                }
                if(subtitle.isNotBlank()){Info(subtitle,Modifier.padding(start=4.dp,bottom=17.dp))}
                content()
            }
        }
        CompositionLocalProvider(LocalGlass provides glass) {
            if(!parent || lift>.05f) {
                Box(Modifier.fillMaxWidth().align(Alignment.TopCenter)){
                    if(lift>.01f)Box(Modifier.fillMaxWidth().height(top+64.dp).graphicsLayer{alpha=lift}
                        .background(Brush.verticalGradient(listOf(palette.paper,palette.paper.copy(.96f),palette.paper.copy(.89f),Color.Transparent))))
                    Row(Modifier.widthIn(max=735.dp).fillMaxWidth().align(Alignment.TopCenter).padding(top=top+7.dp,start=Side,end=Side).heightIn(min=44.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                        if(!parent)CircleAction(R.drawable.ic_chevronleft,"返回"){ exit() } else Spacer(Modifier.width(43.dp))
                        Spacer(Modifier.weight(1f))
                        if(!parent || lift>.86f)tools()
                    }
                    val opacity=if(compact)1f else ((lift-.54f)/.46f).coerceIn(0f,1f)
                    if(opacity>.01f)T(title,17,C.ink,Semi,Modifier.align(Alignment.TopCenter)
                        .padding(top=top+17.dp,start=95.dp,end=95.dp).graphicsLayer{alpha=opacity;translationY=(1f-opacity)*9.dp.toPx()},1,TextAlign.Center)
                }
            }
            if(foot!=null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(BottomSafe+98.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent,palette.paper.copy(.4f),palette.paper.copy(.71f),palette.paper.copy(.98f)))))
            if(foot!=null)Row(Modifier.align(Alignment.BottomCenter).padding(start=15.dp,end=15.dp,bottom=BottomSafe+12.dp)
                .widthIn(max=680.dp).fillMaxWidth().glass(RoundedCornerShape(34.dp),13,4f).padding(7.dp),
                horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically,content=foot)
        }
    }
}
internal val LocalOnRoot=staticCompositionLocalOf {false}
@Composable internal fun JobLine(a:Match,last:Boolean=false,stage:Boolean=false,check:Boolean?=null,open:()->Unit) {
    val j=a.j
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min=78.dp).press(amount=.985f,click=open)
            .padding(vertical=16.dp,horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
            if(check!=null){Glyph(if(check)R.drawable.ic_circlecheck else R.drawable.ic_circle,if(check)C.blue else C.gray.copy(.55f),21);H(11)}
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment=Alignment.CenterVertically){
                    if(a.isStarred){Glyph(R.drawable.ic_bookmark,C.blue,14);H(4)}
                    T(j.role,16,C.ink,Semi,Modifier.weight(1f),lines=2,leading=1.32f,balanced=true)
                }
                V(7)
                T(listOf(j.company,j.city,if(j.days>0&&!stage)"${j.days} 天/周" else "").filter(String::isNotBlank).joinToString(" · "),
                    13,C.gray,lines=2,leading=1.4f)
            }
            H(9)
            Column(horizontalAlignment=Alignment.End) {
                if(stage){
                    T(if(a.batch.isNotBlank())"批次待确认" else a.stage,14,if(a.stage in listOf("面试","录用"))C.good else C.blue,Med,lines=1)
                    V(7)
                    T(if(a.pending.isNotEmpty())"有新回复" else a.r.s("date").replace("T"," ").drop(5).ifBlank { a.r.s("channel").ifBlank { j.raw.s("type") } },12,C.gray,lines=1)
                } else {
                    T(j.quote,14,if(j.pay.last==0)C.gray else C.ink,Med,lines=1)
                    V(8)
                    Tag(a)
                }
            }
        }
        if(!last)DividerLine()
    }
}
@Composable internal fun Jobs(rows:List<Match>,stage:Boolean=false,onTap:((Match)->Unit)?=null){
    val w=W
    Column(Modifier.fillMaxWidth().panel){
        rows.forEachIndexed { i,a ->key(a.j.id){
            JobLine(a,last=i==rows.lastIndex,stage=stage){if(onTap!=null)onTap(a) else w.goto("detail",a.j.id)}
        }}
    }
}

// Share the same lateral spring between the picture and its content, even on reversals.
internal fun <T> AnimatedContentTransitionScope<T>.flowMotion(next:Int,previous:Int,reduced:Boolean,art:Boolean=false):ContentTransform {
    if(reduced)return (fadeIn(tween(92)) togetherWith fadeOut(tween(76))).using(SizeTransform(clip=false){_,_->snap()})
    val sign=if(next>=previous)1 else -1
    val arrival=slideInHorizontally(spring(.89f,345f)){it*sign/(if(art)4 else 6)}+
        scaleIn(spring(.9f,330f),initialScale=if(art).939f else .984f)+fadeIn(tween(219,34,easing=Ease))
    val departure=slideOutHorizontally(tween(293,easing=LeaveEase)){-it*sign/(if(art)5 else 8)}+
        scaleOut(tween(265,easing=LeaveEase),targetScale=if(art).91f else .97f)+fadeOut(tween(172,easing=LeaveEase))
    return (arrival togetherWith departure).using(SizeTransform(clip=false){_,_->spring(.96f,365f)})
}
@Composable private fun BoxScope.Postcards(ix:Int,reduced:Boolean){
    val resources=LocalContext.current.resources
    val scenes=remember {listOf(R.drawable.skyline,R.drawable.city_sh,R.drawable.city_gz,R.drawable.city_can,R.drawable.city_sz)}
    val art=remember {mutableStateMapOf<Int,ImageBitmap>()}
    LaunchedEffect(resources) {
        // Decoding on the UI thread at the exact moment of a drag causes a visible hitch.
        for(i in (listOf(ix)+scenes.indices).distinct()){
            art[i]=withContext(Dispatchers.IO){
                val bitmap=BitmapFactory.decodeResource(resources,scenes[i])
                bitmap.prepareToDraw();bitmap.asImageBitmap()
            }
        }
    }
    val current=if(ix in art.keys)ix else if(0 in art.keys)0 else -1
    AnimatedContent(current,transitionSpec={flowMotion(targetState,initialState,reduced,true)},
        modifier=Modifier.matchParentSize(),contentAlignment=Alignment.Center,label="postcards"){pos->
        val img=art[pos]
        if(img!=null)Image(img,if(pos==0)"四城合景" else cities[pos-1]+"城市景观",Modifier.fillMaxSize(),
            contentScale=ContentScale.Fit,filterQuality=FilterQuality.Medium)
        else Spacer(Modifier.fillMaxSize())
    }
}
@Composable internal fun Today(){
    val w=W
    val d=D
    val now=d.now
    val cityLabels=remember { listOf("全部")+cities }
    var ix by rememberSaveable {mutableIntStateOf(0)}
    val state=rememberScrollState()
    val palette=C
    val hour=now.hour
    val greeting=when(hour){in 5..10->"早上好";in 11..13->"中午好";in 14..17->"下午好";else->"晚上好"}
    val first=d.plan.name.ifBlank{""}
    val title=if(first.isBlank())greeting else "$greeting，$first"
    val headingDate=now.format(DateTimeFormatter.ofPattern("M月d日  EEEE",Locale.CHINA))
    val chosen=cityLabels[ix].takeIf {ix>0}.orEmpty()
    val active=d.live.filter{chosen.isEmpty()||it.j.city==chosen}
    val sent=d.sent.filter{chosen.isEmpty()||it.j.city==chosen}
    val stats=listOf(active.count{it.fresh}, active.count{it.eligible&&it.advice==Advice.APPLY},
        sent.count{it.stage=="已投递"},sent.count{it.stage=="面试"})
    val needsProfile=d.plan.facts.isEmpty() && d.live.any {it.awaitingProfile}
    val canSignIn=!w.cloud && w.defaultSite.isNotEmpty()
    val names=listOf("今日新增",if(needsProfile) (if(canSignIn)"登录匹配" else "完善经历") else "建议投递","等待回复","面试邀请")
    val top=TopSafe
    val density=LocalDensity.current
    val hdr=with(density){136.dp.toPx()}
    val still=LocalLightMotion.current

    val refresh=rememberLayerBackdrop()
    val alert=d.inbox.isNotEmpty()||active.any {it.urgent&&it.eligible}
    val compact by remember { derivedStateOf {state.value>hdr*1.63f} }
    Box(Modifier.fillMaxSize()){
        Column(Modifier.fillMaxSize().layerBackdrop(refresh)
            .background(Brush.verticalGradient(listOf(C.sky,C.paper),endY=hdr*2.9f))
            .verticalScroll(state).padding(top=top+19.dp,bottom=Tail),horizontalAlignment=Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max=660.dp).fillMaxWidth().padding(horizontal=Side)) {
                Row(Modifier.fillMaxWidth().padding(horizontal=3.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(headingDate,14,C.gray,Med)
                        V(6)
                        T(title,if(title.length>10)28 else 33,C.ink,Bold,lines=2,space=-1.12f)
                    }
                    H(10)
                    Box {
                        CircleAction(R.drawable.ic_newspaper,"今日简报",size=44){w.goto("brief")}
                        if(alert)Box(Modifier.align(Alignment.TopEnd).offset((-1).dp,2.dp).size(9.dp).background(C.red,CircleShape).border(1.dp,C.card,CircleShape))
                    }
                }
                if(w.networkNotice.isNotBlank() && w.cloud){
                    V(7)
                    Row(Modifier.fillMaxWidth().press{w.refresh()}.padding(horizontal=3.dp),verticalAlignment=Alignment.CenterVertically){
                        Glyph(R.drawable.ic_cloudoff,C.caution,15);H(6)
                        T("显示上次同步的内容，点此重连",13,C.caution)
                    }
                }
                Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max=485.dp).fillMaxWidth().padding(top=1.dp,bottom=4.dp)
                    .aspectRatio(2.33f).graphicsLayer {
                        val scroll=if(still)0f else (state.value/hdr).coerceIn(0f,1f)
                        translationY=scroll*12.dp.toPx()
                        translationX=0f
                        scaleX=1.035f-.046f*scroll;scaleY=scaleX
                        alpha=(if(palette.dark).91f else 1f)-.3f*scroll
                    }) {
                    Canvas(Modifier.matchParentSize()) {
                        val h=size.height
                        with(drawContext.canvas){
                            save()
                            translate(size.width*.5f,h*.83f)
                            scale(1f,.103f)
                            drawCircle(Offset.Zero,size.width*.49f,Paint().apply {
                                shader=RadialGradientShader(Offset.Zero,size.width*.49f,
                                    listOf(palette.shade.copy(.19f),palette.shade.copy(.10f),Color.Transparent))
                            })
                            restore()
                        }
                    }
                    Postcards(ix,still)
                    if(ix==0)Row(Modifier.fillMaxSize()) {
                        listOf(.32f,.17f,.19f,.32f).forEachIndexed { index,f ->
                            Box(Modifier.weight(f).fillMaxHeight().press(amount=1f,desc="查看"+cities[index]+"推荐"){ix=index+1})
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    names.forEachIndexed { i,name->
                        if(i>0)Box(Modifier.width(.7.dp).height(28.dp).background(C.border))
                        Column(Modifier.weight(1f).press(amount=.93f){
                            if(i==1 && needsProfile) {
                                if(canSignIn)w.startLogin(w.defaultSite) else w.goto("profile","经历")
                            } else if(i<2)w.goto("library",id=chosen,filter=name) else w.goto("applications",id=chosen,filter=name)
                        }.padding(vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            val missing=needsProfile&&i==1
                            AnimatedContent(if(missing)"—" else stats[i].toString(),transitionSpec={
                                (fadeIn(tween(175))+slideInVertically(spring(.94f,480f)){if(still)0 else it/3}) togetherWith
                                    (fadeOut(tween(120))+slideOutVertically(tween(189,easing=Ease)){if(still)0 else -it/3})
                            },label="count"){num->T(num,28,if(missing)C.gray else C.ink,Semi,space=-.9f)}
                            V(4);T(name,13,if(missing)C.blue else C.gray,lines=1)
                        }
                    }
                }
                V(19)
                Header("优先推荐"){Link("全部岗位",true){w.goto("library",id=chosen)}}
                V(8)
                Segments(cityLabels,ix){ix=it}
                V(15)
                AnimatedContent(ix,transitionSpec={flowMotion(targetState,initialState,still)},label="city list"){ index ->
                    val list=d.picks(cityLabels[index])
                    when {
                        list.isNotEmpty() -> Jobs(list)
                        d.jobs.isEmpty()->Empty("从第一份岗位开始","连接自己的私人空间，或录入正在关注的岗位。","添加岗位"){w.goto("add")}
                        else -> Empty("这里的推荐已处理完","可以切换城市，或者回顾已经收藏的岗位。","查看收藏"){w.goto("library",id=chosen,filter="已收藏")}
                    }
                }
                if(d.jobs.isEmpty())Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){Link("连接私人空间"){w.goto("settings")}}
                V(10)
                Row(Modifier.fillMaxWidth().padding(horizontal=4.dp),horizontalArrangement=Arrangement.Center) {
                    val latest=d.raw.objects("runs").firstOrNull()
                    Link(when {
                        w.searching->"正在核对新岗位…"
                        w.searchNote.isNotEmpty()->w.searchNote
                        latest!=null->runLine(latest)
                        else->"查找新岗位"
                    },true,if(w.searching)C.blue else C.gray){
                        w.goto(if(latest==null||w.searchNote.isNotEmpty())"assistant" else "source")
                    }
                }
            }
        }
        AnimatedVisibility(compact,enter=fadeIn(tween(155)),exit=fadeOut(tween(100))) {
            Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(C.paper,C.paper.copy(.965f),C.paper.copy(.85f),Color.Transparent)))
                .padding(top=top+10.dp,bottom=21.dp,start=Side,end=Side),verticalAlignment=Alignment.CenterVertically){
                T("今日",20,C.ink,Bold,Modifier.weight(1f));Link("今日简报",true){w.goto("brief")}
            }
        }
    }
}
