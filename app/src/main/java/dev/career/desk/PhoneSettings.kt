package dev.career.desk

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class PhoneState(
    val enabled:Boolean,val allowed:Boolean,val constrained:Boolean,val pending:Boolean,
    val target:Long,val rejected:Boolean,val last:Long,val line:String,val report:Long
)

@Composable internal fun phoneState():PhoneState {
    val c=LocalContext.current
    val p=remember { PhoneJobs.prefs(c) }
    val lifecycle=LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle,p) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,_->revision++ }
        val observer=LifecycleEventObserver {_,event->if(event==Lifecycle.Event.ON_RESUME)revision++ }
        p.registerOnSharedPreferenceChangeListener(listener)
        lifecycle?.addObserver(observer)
        onDispose{
            p.unregisterOnSharedPreferenceChangeListener(listener)
            lifecycle?.removeObserver(observer)
        }
    }
    val state=remember(revision) {
        val enabled=PhoneJobs.active(c)
        PhoneState(enabled,enabled&&PhoneNotices.allowed(c),
            enabled && Build.VERSION.SDK_INT>=28 && c.getSystemService(ActivityManager::class.java).isBackgroundRestricted,
            enabled&&PhoneJobs.probing(c),p.getLong("target",0L),p.getBoolean("rejected",false),
            p.getLong("last",0L),p.getString("result","").orEmpty(),p.getLong("report",0L))
    }
    LaunchedEffect(state.pending,lifecycle) {
        if(state.pending)lifecycle?.repeatOnLifecycle(Lifecycle.State.RESUMED){
            while(PhoneJobs.probing(c))delay(2500)
            revision++
        }
    }
    return state
}

@Composable internal fun BackgroundSettings(){
    val w=W
    val c=LocalContext.current
    val status=phoneState()
    val motion=if(LocalLightMotion.current)70 else 280
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        PhoneJobs.prefs(c).edit().putBoolean("permissionAsked",true).apply()
        if(!ok)w.tip("仍会后台找岗，可在系统设置中允许通知")
    }
    fun system(intent:Intent) {
        runCatching{c.startActivity(intent)}.onFailure { w.tip("请在系统设置中打开求职的应用信息") }
    }
    fun appSettings()=system(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+c.packageName)))
    fun notifications() {
        if(PhoneNotices.manager(c).areNotificationsEnabled())system(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName).putExtra(Settings.EXTRA_CHANNEL_ID,PhoneNotices.CHANNEL))
        else system(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))
    }
    Header("岗位更新","北京时间")
    Panel {
        Option("早晚后台找岗",status.enabled,"每天 08:00 和 20:00，手机联网后查找。退出应用也能更新。"){enable->
            if(!PhoneJobs.change(c,enable))w.tip("系统暂未接受后台任务，请检查应用限制")
            else if(enable && Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        AnimatedVisibility(status.enabled,enter=expandVertically(tween(motion))+fadeIn(tween(motion)),
            exit=shrinkVertically(tween(motion))+fadeOut(tween(motion/2))){
            Column(Modifier.fillMaxWidth()){
                V(6)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Glyph(R.drawable.ic_bell,if(status.allowed)C.good else C.gray,17)
                    H(7)
                    T(if(status.allowed)"有合适的新岗位时提醒" else "系统通知已关闭",14,C.ink,Med,Modifier.weight(1f))
                    if(!status.allowed)Link("允许通知",true){notifications()}
                }
                V(10)
                val now=System.currentTimeMillis()
                T(when{
                    status.rejected->"系统暂未接受任务"
                    status.target<=now->"等待联网或系统调度"
                    else->"下次计划  "+stamp(status.target)
                },15,C.ink,Semi)
                V(5)
                Info(if(status.last>0)stamp(status.last)+"  "+status.line else "首次检索后，这里会显示结果。")
                if(status.constrained || status.rejected){
                    V(6)
                    Info("系统限制了后台运行。请在应用信息中允许后台活动。")
                    Link("打开应用信息",true){appSettings()}
                }
                V(13)
                Action(if(status.pending)"等待系统执行…" else "后台试跑",Modifier.fillMaxWidth(),primary=false,
                    icon=R.drawable.ic_refreshcw,height=44,enabled=!status.pending){
                    if(PhoneJobs.probe(c)){
                        PhoneJobs.prefs(c).edit().putLong("probe",System.currentTimeMillis()).apply()
                        w.tip("已提交试跑，可以返回桌面等待结果")
                    }else w.tip("暂时无法试跑，请检查后台限制")
                }
                if(status.report>0)Link("查看最近提醒",true){w.goto("phoneReport")}
                V(7)
                Info(if(status.allowed)"试跑结束会发送一条通知，即使没有新岗位。日常只提醒合适的新机会。"
                    else "未授权通知时，试跑结果只在此显示。")
                V(11)
            }
        }
        DividerLine(0)
        Option("打开时补查",w.autoLoad,"进入应用时补上本时段漏掉的检索。"){w.changeFeed(it)}
    }
    if(status.enabled){
        V(9)
        Info("省电策略可能延迟更新。强行停止后需重新打开应用。登录失效时，手机仅检索公开页面，结果留在最近提醒中。",Modifier.padding(horizontal=4.dp))
    }
}

@Composable internal fun PhoneReport(){
    val c=LocalContext.current
    val w=W
    val d=D
    val state=phoneState()
    val token=PhoneJobs.scope(c)
    var report by remember(token,state.report) { mutableStateOf<Obj?>(null) }
    LaunchedEffect(token,state.report){
        report=withContext(Dispatchers.IO){runCatching {
            FeedLocks.disk.withLock {Locker(c).load(PhoneFeed.INBOX)?.takeIf {it.s("scope")==token&&PhoneJobs.valid(c,token)}}
        }.getOrNull()?:Obj()}
    }
    Page("最近提醒",compact=true) {
        val entry=report
        if(entry==null)Info("正在读取…")
        else {
            val hits=entry.objects("items").map { raw->
                val job=Job(raw)
                raw to d.rows.find { Integration.sameListing(it.j,job) }
            }.filter { (raw,a)-> if(a!=null)a.eligible&&!a.submitted else !Job(raw).expired(d.now.toLocalDate()) }
            val local=hits.mapNotNull {it.second}
            val offline=hits.filter {it.second==null}.map {it.first}
            if(hits.isEmpty())Info("这次提醒中已没有待处理的岗位。")
            else {
                Info(stamp(entry.optLong("time"))+"  ·  "+hits.size+" 个待看，已隐藏过期或处理过的岗位。")
                if(local.isNotEmpty()){
                    V(14)
                    Jobs(local)
                }
                if(offline.isNotEmpty()){
                    V(18)
                    Header("仅在这台手机")
                    Info("尚未同步到私人空间。先核对原文，登录后可分享链接到求职。")
                    V(10)
                    Column(Modifier.panel) {
                        offline.forEachIndexed { ix,j->
                            NavRow(j.s("city")+" · "+j.s("role"),j.s("company")+"  ·  "+j.s("quote")+"  ·  "+j.s("advice"),
                                last=ix==offline.lastIndex){w.link(c,j.s("url"))}
                        }
                    }
                }
            }
        }
    }
}
