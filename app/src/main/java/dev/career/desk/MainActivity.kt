package dev.career.desk

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.*
import kotlin.math.*

class MainActivity : ComponentActivity(){
    private val state:Workspace by viewModels()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while(true){
                    kotlinx.coroutines.delay(45000L)
                    state.tick()
                }
            }
        }
        if(savedInstanceState==null)readShare(intent)
        enableEdgeToEdge()
        setContent {
            val isDark=isSystemInDarkTheme()
            LaunchedEffect(isDark) {
                val style=if(isDark)SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT,android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle=style,navigationBarStyle=style)
            }
            LaunchedEffect(state.desk!=null,state.paired,state.autoLoad,state.cloud,state.login,state.incoming,state.phoneTap) {
                if(state.desk!=null&&state.login.isEmpty()) {
                    state.presentShared()
                    state.presentReport()
                    if(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))state.openFeed()
                }
            }
            DeskApp(state,isDark)
        }
    }
    private fun readShare(intent:Intent?){
        if(intent?.action==PhoneNotices.ACTION){
            runCatching { state.readReport(intent.getStringExtra("scope").orEmpty(),intent.getBooleanExtra("settings",false)) }
            return
        }
        if(intent?.action!=Intent.ACTION_SEND||intent.type!="text/plain")return
        val text=runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.take(8000)?.toString().orEmpty() }.getOrDefault("")
        if(text.isNotBlank()){ state.incoming=text;state.presentShared() }
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);readShare(intent)
    }
    override fun onResume(){
        super.onResume()
        PhoneJobs.repair(applicationContext)
        state.tick()
        state.openFeed()
    }
}

@Composable internal fun DeskApp(w:Workspace,dark:Boolean) {
    val context=LocalContext.current
    val settings=remember {context.getSharedPreferences("settings",Context.MODE_PRIVATE)}
    val reduced=remember {mutableStateOf(settings.getBoolean("reduce",false))}
    val palette=if(dark)Dark else Light
    val colors=if(dark)darkColorScheme(primary=palette.blue,background=palette.paper,surface=palette.card)
        else lightColorScheme(primary=palette.blue,background=palette.paper,surface=palette.card)
    MaterialTheme(colorScheme=colors) {
        CompositionLocalProvider(LocalWorkspace provides w,LocalPalette provides palette,
            LocalLightMotion provides reduced.value,LocalMotionSetting provides reduced) {
            Box(Modifier.fillMaxSize().background(C.paper).imePadding()) {
                if(w.desk==null) {
                    Box(Modifier.fillMaxSize().padding(26.dp),contentAlignment=Alignment.Center) {
                        if(w.readyError.isBlank()) CircularProgressIndicator(Modifier.size(22.dp),color=C.blue,strokeWidth=2.dp)
                        else Empty("读取失败",w.readyError,"重试"){w.retry()}
                    }
                }else key(w.pageSeed){
                    Hierarchy()
                }
                if(w.desk!=null && (w.login.isNotEmpty() || w.site.isNotEmpty())) CloudLayer()
                AnimatedVisibility(w.alert.isNotBlank(),modifier=Modifier.align(Alignment.BottomCenter)
                    .padding(bottom=BottomSafe+99.dp,start=22.dp,end=22.dp),
                    enter=fadeIn(tween(170))+slideInVertically(tween(250,easing=Ease)){it/3},
                    exit=fadeOut(tween(130))) {
                    Box(Modifier.background(if(C.dark)Color(0xF5FCFDFE) else Color(0xEC1A1B20),RoundedCornerShape(26.dp))
                        .press { w.alert="" }.padding(horizontal=18.dp,vertical=13.dp).semantics {liveRegion=LiveRegionMode.Polite}){
                        T(w.alert,14,if(C.dark)Color.Black else Color.White,Med,lines=4)
                    }
                }
                // Keep system buttons distinct from content on phones with three-key navigation.
                if(BottomSafe>=34.dp && WindowInsets.ime.getBottom(LocalDensity.current)==0 && w.login.isEmpty()){
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(BottomSafe+14.dp)
                        .background(Brush.verticalGradient(0f to Color.Transparent,.3f to C.paper.copy(.97f),1f to C.paper)))
                }
                if(w.busy) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).padding(top=TopSafe).fillMaxWidth().height(2.dp),color=C.blue,trackColor=Color.Transparent)
            }
            if(w.pendingLogout)Prompt("退出私人空间","清除这台手机中已登录账号的缓存。云端资料和本机独立档案都会保留。","退出",danger=true,
                dismiss={w.pendingLogout=false}){w.pendingLogout=false;w.logout()}
            w.archive?.let { doc ->
                Prompt("导入手机档案","包含 "+doc.arr("jobs").length()+" 个岗位，"+doc.o("records").length()+" 条记录。仅替换本机独立档案，旧版可在设置里恢复。","导入",
                    dismiss={w.archive=null}) {w.acceptImport()}
            }
        }
    }
}
internal val LocalMotionSetting=staticCompositionLocalOf { mutableStateOf(false) }

@Composable private fun CloudLayer(){
    val w=W
    val context=LocalContext.current
    val full=w.login.isNotEmpty()
    val origin=w.login.ifBlank { w.site }
    val channel=remember(origin,w.loginGeneration) {
        MobilePort(context,origin,{w.onConnected(it)},{w.onServiceError(it)})
    }
    DisposableEffect(channel) {
        channel.start(full)
        onDispose {
            if(w.bridge===channel){w.bridge=null;w.paired=false}
            (channel.web.parent as? ViewGroup)?.removeView(channel.web)
            channel.close()
        }
    }
    BackHandler(full){w.cancelLogin()}
    val frame=if(full)Modifier.fillMaxSize().background(C.paper).statusBarsPadding().navigationBarsPadding()
        else Modifier.size(1.dp).alpha(0f).clearAndSetSemantics {}
    Column(frame) {
        if(full) {
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                T("登录私人空间",18,C.ink,Semi,Modifier.weight(1f))
                Link("关闭"){w.cancelLogin()}
            }
            T(origin,12,C.gray,modifier=Modifier.padding(start=18.dp,end=18.dp,bottom=8.dp),lines=1)
            if(w.signInError.isNotBlank())Row(Modifier.padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                T(w.signInError,13,C.red,modifier=Modifier.weight(1f));Link("重试"){w.startLogin(origin)}
            }
        }
        key(channel){
            AndroidView(factory={channel.web},modifier=Modifier.fillMaxSize())
        }
    }
}

@Composable private fun Hierarchy() {
    val w=W
    val list=w.stack
    val reduce=LocalLightMotion.current
    val holder=rememberSaveableStateHolder()
    val cityViews=rememberCityViews()
    val backdrop=rememberLayerBackdrop()
    var displayed by remember {mutableStateOf(list)}
    var drag by remember { mutableFloatStateOf(Float.NaN) }
    val scope=rememberCoroutineScope()
    val backEffect=remember {Animatable(if(list.isEmpty())0f else 1f)}
    var returning by remember {mutableStateOf(false)}
    var inFlight by remember {mutableStateOf(false)}
    var initial by remember {mutableStateOf(true)}
    val navigateBack:()->Unit = {
        if(!returning && w.stack.isNotEmpty()){returning=true;w.pop()}
    }
    // Read the live progress only while drawing a layer. A frame must not
    // recompose the page stack, re-run the lists or rebuild the WebView.
    fun preview():Float = if(drag.isNaN())backEffect.value else drag
    val focus=LocalFocusManager.current

    LaunchedEffect(list) {
        if(initial && list.isEmpty()){initial=false;return@LaunchedEffect}
        initial=false
        focus.clearFocus()
        inFlight=true
        val old=displayed
        if(old.isNotEmpty() && list.size<old.size && list.lastOrNull()==old.getOrNull(list.size-1)) {
            val current=if(drag.isNaN())backEffect.value else drag
            backEffect.snapTo(current)
            drag=Float.NaN
            backEffect.animateTo(0f,tween(if(reduce)95 else (264*current.coerceAtLeast(.3f)).toInt(),easing=LeaveEase))
            displayed=list
            old.drop(list.size).forEach{holder.removeState(it.key)}
            backEffect.snapTo(if(list.isEmpty())0f else 1f)
        }else {
            drag=Float.NaN
            displayed=list
            backEffect.snapTo(0f)
            if(list.isNotEmpty())backEffect.animateTo(1f,tween(if(reduce)105 else 366,easing=Ease))
        }
        returning=false;inFlight=false
    }
    BackHandler(list.isEmpty() && w.screen!=0){w.tab(0)}
    PredictiveBackHandler(enabled=list.isNotEmpty()&&!returning) { progress->
        try {
            progress.collect { event ->
                if(!inFlight)drag=(1f-event.progress.coerceIn(0f,1f))
            }
            navigateBack()
        } catch(e:CancellationException) {
            if(!drag.isNaN()) {
                val pos=drag
                scope.launch {
                    backEffect.snapTo(pos);drag=Float.NaN
                    backEffect.animateTo(1f,spring(.85f,540f))
                }
            }
        }
    }
    val activeTabs=displayed.isEmpty()
    val paint=C
    val deep=displayed.size>1
    fun dim():Float = if(deep)1f else preview()
    Box(Modifier.fillMaxSize().background(paint.paper)) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            if(!reduce){
                val dim=dim()
                val s=1f-.033f*dim
                scaleX=s;scaleY=s
                translationX=-size.width*.07f*dim
            }
        }.then(if(!activeTabs)Modifier.clearAndSetSemantics {} else Modifier)) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(C.paper)){
                AnimatedContent(targetState=w.screen,transitionSpec={
                    if(reduce) fadeIn(tween(90)) togetherWith fadeOut(tween(65))
                    else {
                        val sign=if(targetState>initialState) 1 else -1
                        (slideInHorizontally(spring(.93f,335f)){it*sign/4} +
                            scaleIn(spring(.9f,365f),initialScale=.971f) + fadeIn(tween(218,36,easing=Ease))) togetherWith
                            (slideOutHorizontally(tween(295,easing=LeaveEase)){-it*sign/6} +
                            scaleOut(tween(274,easing=LeaveEase),targetScale=.958f) + fadeOut(tween(189,easing=LeaveEase)))
                    }
                },label="tab") { index ->
                    holder.SaveableStateProvider("tab$index") {
                        CompositionLocalProvider(LocalOnRoot provides true) { when(index){0->Today(cityViews);1->Library();2->Applications();3->Skills();4->Account()} }
                    }
                }
            }
            if(WindowInsets.ime.getBottom(LocalDensity.current)==0) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(BottomSafe+96.dp)
                    .graphicsLayer { alpha=1f-dim() }
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.Transparent,paint.paper.copy(.26f),paint.paper.copy(.54f),paint.paper.copy(.9f)))))
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom=BottomSafe+13.dp)
                    .graphicsLayer {
                        val dim=dim()
                        alpha=1f-dim
                        translationY=size.height*dim*.82f
                        scaleX=1f-dim*.08f
                        scaleY=scaleX
                    }){
                    CompositionLocalProvider(LocalGlass provides backdrop) {
                        Dock(w.screen,D.inbox.size){if(activeTabs)w.tab(it)}
                    }
                }
            }
        }
        if(!activeTabs) {
            val layers=displayed.takeLast(2)
            for(r in layers)key(r.key){
                val isTop=r==displayed.last()
                if(isTop){
                    Box(Modifier.fillMaxSize().drawBehind {
                        val value=preview()
                        if(value>0f)drawRect(Color.Black,alpha=.087f*value)
                    }.pointerInput(Unit) {
                        awaitPointerEventScope { while(true) awaitPointerEvent().changes.forEach { it.consume() } }
                    })
                }
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val progress=preview()
                    val showing=if(isTop)progress else 1f
                    val backScale=if(isTop)0f else progress
                    val dist=1f-showing
                    val rear=backScale*.033f
                    scaleX=if(reduce)1f else 1f-dist*.027f-rear;scaleY=scaleX
                    translationX=if(reduce)0f else size.width*(dist*.986f-backScale*.07f)
                    alpha=if(reduce)showing else 1f
                    clip=true
                    shape=RoundedCornerShape((if(reduce)0f else min(1f,dist*5f+backScale)*29f).dp)
                    shadowElevation=if(isTop && !reduce)(19f*sin(PI*showing).toFloat()).coerceAtLeast(0f).dp.toPx() else 0f
                    ambientShadowColor=paint.shade.copy(.24f)
                    spotShadowColor=paint.shade.copy(.22f)
                }.background(paint.paper).then(if(!isTop)Modifier.clearAndSetSemantics {} else Modifier)) {
                    holder.SaveableStateProvider(r.key) {
                        CompositionLocalProvider(LocalExit provides navigateBack) { RouteContent(r) }
                    }
                }
            }
        }
    }
}
internal val LocalExit=staticCompositionLocalOf<()->Unit> { {} }
@Composable private fun RouteContent(r:ViewRoute){
    when(r.name) {
        "library"->Library(r)
        "detail"->Detail(r.id)
        "brief"->Brief()
        "phoneReport"->PhoneReport()
        "source"->Sources()
        "add"->NewJob()
        "material"->JobMaterials(r.id)
        "pdf"->ReadPdf()
        "review"->Review()
        "batch"->BatchView(r.id)
        "timeline"->Timeline(r.id)
        "hr"->MessageScreen(r.id)
        "applications"->Applications(r)
        "lesson"->Lesson(r.id)
        "profile"->EditProfile(r.id)
        "settings"->Settings()
        "licenses"->Licenses()
        "assistant"->Assistant(r.id)
        else->Page("未找到页面"){Info("请返回重试")}
    }
}
