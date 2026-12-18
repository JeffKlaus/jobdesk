package dev.career.desk

import android.app.Application
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import java.io.ByteArrayOutputStream

internal data class ViewRoute(val name:String,val id:String="",val filter:String="",val key:String=dev.career.desk.id())
internal data class Attachment(val filename:String,val bytes:ByteArray)
internal class Workspace @JvmOverloads constructor(app:Application,initial:Desk?=null):AndroidViewModel(app) {
    private val locker=Locker(app)
    private val prefs=app.getSharedPreferences("settings",0)
    val defaultSite=runCatching { siteOrigin(Obj(app.assetText("connection.json")).s("origin")) }.getOrDefault("")
    var site by mutableStateOf(prefs.getString("site","").orEmpty())
    var cloud by mutableStateOf(site.isNotEmpty())
    var paired by mutableStateOf(false)
    var networkNotice by mutableStateOf("")
    var lastRead by mutableLongStateOf(0L)
    var login by mutableStateOf("")
    var loginGeneration by mutableIntStateOf(0)
    var bridge:MobilePort?=null
    var screen by mutableIntStateOf(0)
    var pageSeed by mutableIntStateOf(0)
    var stack by mutableStateOf(listOf<ViewRoute>())
    var desk by mutableStateOf<Desk?>(null)
    var readyError by mutableStateOf("")
    var alert by mutableStateOf("")
    var busy by mutableStateOf(false)
    var resumePreview by mutableStateOf<Attachment?>(null)
    var selection by mutableStateOf(setOf<String>())
    var archive by mutableStateOf<Obj?>(null)
    var pendingLogout by mutableStateOf(false)
    var signInError by mutableStateOf("")
    var lastAuthAttempt by mutableLongStateOf(0)
    private var noticeJob:kotlinx.coroutines.Job?=null
    private var guides=Obj()
    private var activeWork: kotlinx.coroutines.Job?=null
    private var refreshClock:kotlinx.coroutines.Job?=null
    private val context get()=getApplication<Application>()
    private val cache get()=if(cloud) "remote" else "local"

    var phoneTap by mutableStateOf("")
        private set
    fun readReport(token:String,settings:Boolean) {
        if(!PhoneJobs.valid(context,token))return
        phoneTap=if(settings)"settings" else "phoneReport"
        presentReport()
    }
    fun presentReport() {
        if(desk==null||login.isNotEmpty()||phoneTap.isEmpty())return
        val destination=phoneTap
        phoneTap=""
        goto(destination)
    }
    private fun resetReports() {
        phoneTap=""
        PhoneJobs.resetIdentity(context)
        viewModelScope.launch(Dispatchers.IO) { FeedLocks.disk.withLock {
            if(locker.load(PhoneFeed.INBOX)?.s("scope")!=PhoneJobs.scope(context))locker.clear(PhoneFeed.INBOX)
        } }
    }
    init {
        if(initial==null){
            openCache()
            viewModelScope.launch {
                var seen=FeedLocks.version.value
                FeedLocks.version.collect { next ->
                    if(seen==next)return@collect
                    seen=next
                    activeWork?.join()
                    val previous=desk?:return@collect
                    val slot=cache
                    val refreshed=runCatching {withContext(Dispatchers.IO){
                        FeedLocks.disk.withLock {
                            locker.load(slot)?.takeIf { it.i("rev")>previous.raw.i("rev") }?.let { Desk(validateSnapshot(it),guides) }
                        }
                    }}.getOrNull()
                    if(refreshed!=null && cache==slot && desk===previous)desk=refreshed
                }
            }
        } else { guides=initial.guides;desk=initial }
    }
    private fun openCache() {
        readyError=""
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { FeedLocks.disk.withLock {
                guides=Obj(context.assetText("guides.json"))
                val slot=cache
                val data=locker.load(slot) ?: context.newDesk()
                if(slot=="local"&&!data.flag("editionTwo") && defaultSite.isNotEmpty()){
                    val bundled=runCatching{Obj(context.assetText("listings.json"))}.getOrNull()
                    if(bundled!=null){
                        val changes=bundled.items("upgradeIds").toSet()
                        val local=validateSnapshot(data).objects("jobs").map(::Job).toMutableList()
                        for(j in bundled.objects("jobs").map(::Job)){
                            if(j.id !in changes||local.size>=2500||local.any{Integration.sameListing(it,j)||Markets.cleanLink(it.url).let{u->u.isNotEmpty()&&u==j.url}})continue
                            local.add(j);data.arr("jobs").put(j.raw)
                        }
                        data.put("editionTwo",true)
                        locker.save(slot,validateSnapshot(data))
                    }
                }
                Desk(validateSnapshot(data),guides)
            } } }.onSuccess { desk=it;presentReport() }.onFailure { readyError="无法读取本机资料。原始数据仍保留，可以重试读取。" }
        }
    }
    fun retry()=openCache()
    fun tip(value:String) {
        noticeJob?.cancel();alert=value
        noticeJob=viewModelScope.launch { delay(3000);alert="" }
    }
    fun goto(page:String,id:String="",filter:String=""){
        if(stack.lastOrNull()?.let { it.name==page && it.id==id && it.filter==filter }==true || stack.size>13) return
        stack=stack+ViewRoute(page,id,filter)
    }
    fun pop(){
        if(stack.lastOrNull()?.name=="pdf") resumePreview=null
        if(stack.isNotEmpty())stack=stack.dropLast(1) else screen=0
    }
    fun tab(i:Int){screen=i;stack=emptyList();resumePreview=null}
    private fun resetNav(){ tab(0);pageSeed++;selection=emptySet();archive=null }
    private fun work(block:suspend()->Unit){
        if(busy){tip("请稍等，正在保存上一项");return}
        busy=true
        activeWork=viewModelScope.launch {
            try{ block() }
            catch(e:TimeoutCancellationException){tip("网络连接超时，请刷新后核对")}
            catch(e:CancellationException){throw e}
            catch(e:CloudError){
                if(e.code==409){
                    runCatching { fetch() }
                    tip("另一台设备已更新，草稿仍在，请核对后再保存")
                }else{
                    if(e.code==401||e.code==403){paired=false;networkNotice="登录已到期"}
                    tip(e.message.orEmpty().take(110))
                }
            }
            catch(e:Throwable){
                val msg=e.message.orEmpty()
                tip(if(msg.any { it in '\u4e00'..'\u9fff' }) msg.take(100) else "操作未完成，本机记录已保留")
            }
            finally{busy=false}
        }
    }
    private suspend fun adopt(value:Obj,slot:String=cache) {
        val d=withContext(Dispatchers.IO){
            FeedLocks.disk.withLock {
                val previous=if(slot=="remote"&&login.isEmpty())locker.load(slot) else null
                val verified=validateSnapshot(if(previous!=null && previous.i("rev")>value.i("rev"))previous else value)
                locker.save(slot,verified)
                Desk(verified,guides)
            }
        }
        desk=d
        if(slot=="remote"){lastRead=System.currentTimeMillis();networkNotice=""}
    }
    private fun remote():MobilePort = bridge?.takeIf { it.connected && it.origin==site && paired }
        ?: throw CloudError(0,"请在「我的」重新连接后保存")
    private suspend fun fetch(forced:Boolean=true) {
        val port=remote()
        if(!forced && port.exchange("revision").i("rev")==desk?.raw?.i("rev")) {
            lastRead=System.currentTimeMillis();networkNotice="";return
        }
        val result=port.exchange("data").getJSONObject("data")
        if(port===bridge && site==port.origin) adopt(result)
    }
    fun tick(){
        val d=desk ?: return
        val now=moment()
        if ((now.toLocalDate()!=d.now.toLocalDate() || now.hour!=d.now.hour) && refreshClock?.isActive!=true) {
            refreshClock=viewModelScope.launch {
                val updated=withContext(Dispatchers.Default) { Desk(d.raw,d.guides,now) }
                if (desk===d) desk=updated
            }
        }
        if(paired && !busy && System.currentTimeMillis()-lastRead>30000) work { fetch(false) }
    }
    fun refresh() {
        if(!cloud) {tip("当前为本机资料，可在「我的」登录私人空间");return}
        if(!paired){startLogin(site);return}
        work { fetch();tip("已同步") }
    }
    fun startLogin(url:String){
        if(busy)return
        runCatching { siteOrigin(url) }.onSuccess {
            if(site.isNotEmpty() && site!=it){tip("请先退出已登录的私人空间");return}
            if(defaultSite.isNotEmpty() && it!=defaultSite) { tip("此安装包仅连接配置的私人空间");return }
            signInError="";login=it;loginGeneration++
        }.onFailure {tip("请输入完整的私人网站地址")}
    }
    fun onConnected(port:MobilePort) {
        if(port.origin!=login && port.origin!=site) return
        if(busy){viewModelScope.launch { delay(250);if(port.connected)onConnected(port) };return}
        bridge=port
        val migrating=login.isNotEmpty()
        work{
            try {
                val data=port.exchange("data").getJSONObject("data")
                if(!port.connected || bridge!==port || (migrating&&login!=port.origin))return@work
                if(migrating)resetReports()
                adopt(data,"remote")
                prefs.edit().putString("site",port.origin).apply()
                site=port.origin;cloud=true;paired=true;signInError="";networkNotice=""
                if(migrating){login="";resetNav();tip("已连接私人空间，本机资料单独保留")}
            } catch(e:Throwable) {
                onServiceError("无法验证账号，请检查登录状态")
                throw e
            }
        }
    }
    fun onServiceError(s:String){
        if(login.isNotEmpty()){signInError=s;return}
        if(cloud){paired=false;networkNotice=s}
    }
    fun cancelLogin(){login="";signInError="";loginGeneration++}
    fun logout(){
        if(busy)return
        resetReports()
        bridge=null;site="";cloud=false;paired=false;login="";networkNotice="";lastRead=0;desk=null
        prefs.edit().remove("site").apply()
        CookieManager.getInstance().removeAllCookies(null)
        android.webkit.WebStorage.getInstance().deleteAllData()
        resetNav()
        viewModelScope.launch{withContext(Dispatchers.IO){FeedLocks.disk.withLock{locker.clear("remote")}};openCache()}
    }
    private suspend fun execute(a:Obj):Obj {
        val d=desk?:error("资料未加载")
        if(!cloud){
            desk=withContext(Dispatchers.IO){
                FeedLocks.disk.withLock {
                    val saved=locker.load("local")
                    val base=if(saved!=null&&saved.i("rev")>d.raw.i("rev"))Desk(saved,guides) else d
                    val next=updateLocal(base,a)
                    locker.save("local",next)
                    Desk(next,guides)
                }
            }
            return Obj()
        }
        val port=remote()
        val out=port.exchange("action",d.raw.i("rev"),a)
        out.optJSONObject("data")?.let { adopt(it) }
        return out
    }
    var searching by mutableStateOf(false)
        private set
    var autoLoad by mutableStateOf(prefs.getBoolean("openFeed",true))
        private set
    var searchNote by mutableStateOf("")
        private set
    var incoming by mutableStateOf("")
    var sharedText=""
    fun presentShared(){
        if(desk==null||login.isNotEmpty()||incoming.isEmpty())return
        sharedText=incoming;incoming=""
        goto("add",id=id())
    }
    fun changeFeed(value:Boolean){
        autoLoad=value;prefs.edit().putBoolean("openFeed",value).apply()
    }
    fun openFeed(){
        if(!autoLoad||searching||desk==null||cloud&&!paired||login.isNotEmpty())return
        viewModelScope.launch {
            activeWork?.join()
            val d=desk?:return@launch
            if(autoLoad&&!searching&&!busy&&due(d))discover(periodOf(System.currentTimeMillis(),d.plan.citiesEnabled).slot,{},true)
        }
    }
    // Keep the current screen interactive. An in-flight refresh must never replace an edit, import or account switch.
    fun discover(slot:Int,onResult:(String)->Unit,opening:Boolean=false) {
        val original=desk?:return
        if(searching||busy||cloud&&!paired||login.isNotBlank())return
        val key=cache;val port=if(cloud)bridge else null;val token=pageSeed
        val marker=if(opening)periodOf(System.currentTimeMillis(),original.plan.citiesEnabled).key else "public-$slot-"
        searching=true;searchNote=""
        viewModelScope.launch {
            FeedLocks.search.lock()
            try{
                if(cache!=key||pageSeed!=token||port!==bridge||login.isNotBlank())return@launch
                // Background refresh may have completed while the UI was waiting for the lock.
                val cached=if(opening)withContext(Dispatchers.IO) { FeedLocks.disk.withLock { locker.load(key) } } else null
                if(cached!=null && cached.objects("runs").any {it.s("rid")==marker&&it.i("ok",1)>0}){
                    if(cache==key&&pageSeed==token&&desk===original && cached.i("rev")>original.raw.i("rev"))
                        desk=withContext(Dispatchers.Default){ Desk(validateSnapshot(cached),guides) }
                    return@launch
                }
                val data=if(key=="remote")remote().exchange("action",original.raw.i("rev"),
                    obj("op" to "discover","slot" to slot,"opening" to opening)).getJSONObject("data")
                else withContext(Dispatchers.IO) { if(opening)JobSearch.onOpen(original) else JobSearch.refresh(original,slot) }
                while(busy)activeWork?.join()?:return@launch
                if(cache!=key||pageSeed!=token||port!==bridge||login.isNotBlank())return@launch
                val latest=desk?:return@launch
                if(original.plan.citiesEnabled!=latest.plan.citiesEnabled){searchNote="检索范围已变更，请重新查找";return@launch}
                work {
                    if(latest.raw!==original.raw&&key=="remote")fetch()
                    else if(data!==original.raw){
                        val next=if(latest.raw===original.raw)data else withContext(Dispatchers.Default){JobSearch.mergeChanges(original,latest,data)}
                        adopt(next)
                    }
                    val recent=desk?.raw?.objects("runs")?.firstOrNull {it.s("rid").startsWith(marker)}
                    if(recent!=null){
                        onResult(recent.s("rid"))
                        if(!opening)tip(runLine(recent))
                    }
                }
                activeWork?.join()
            }catch(e:TimeoutCancellationException){
                searchNote="更新超时 · 保留上次结果"
            }catch(e:CancellationException){throw e}
            catch(e:Throwable){
                if(pageSeed==token&&key==cache){
                    searchNote=if(e is CloudError&&e.code==409)"其他设备已更新，正在同步" else "更新未完成 · 点此重试"
                    if(e is CloudError&&e.code==409&&!busy&&port===bridge)work{fetch();searchNote=""}
                    if(e is CloudError&&e.code in listOf(401,403)){paired=false;networkNotice="登录已到期"}
                    if(!opening)tip(searchNote)
                }
            }finally{FeedLocks.search.unlock();searching=false}
        }
    }
    fun act(a:Obj,message:String="",success:()->Unit={})=work {
        execute(a)
        success()
        if(message.isNotEmpty())tip(message)
    }
    fun action(op:String,jobId:String,value:Any?,message:String="")=act(
        obj("op" to op,"id" to jobId,"value" to value),message
    )
    fun queue(ids:List<String>,done:()->Unit={})=act(obj("op" to "queue","ids" to ids),"已加入投递，尚未发送",done)
    fun toggleStar(a:Match)=action("star",a.j.id,!a.isStarred,if(a.isStarred)"已取消收藏" else "已收藏")
    fun importFile(uri:Uri) = work {
        require(!cloud){"请先切换到本机档案"}
        archive=withContext(Dispatchers.IO) {
            val file=context.contentResolver.openInputStream(uri)?:error("无法读取文件")
            val bytes=file.use { stream ->
                val out=ByteArrayOutputStream()
                val b=ByteArray(8192)
                while(true){
                    val n=stream.read(b);if(n<0) break
                    require(out.size()+n<10_000_000) { "请选择小于 10 MB 的私人 JSON 备份" }
                    out.write(b,0,n)
                }
                out.toByteArray()
            }
            val v=validateSnapshot(Obj(String(bytes,Charsets.UTF_8)))
            // A local import is inert. Clear cloud capabilities and stored mail routing data.
            v.put("batches",JSONArray()).put("requests",JSONArray()).put("rev",0)
            v.o("profile").put("photo","")
            v.o("records").keys().forEach { key ->
                v.o("records").o(key).put("batch","").put("thread","").remove("viaEmail")
            }
            v.objects("jobs").forEach { j -> j.put("contact","").put("health","需复查") }
            v
        }
    }
    fun acceptImport()=work {
        val local=desk?.raw ?: return@work
        val imported=archive?:return@work
        require(!cloud)
        resetReports()
        withContext(Dispatchers.IO){FeedLocks.disk.withLock{locker.save("before-import",local)}}
        adopt(imported,"local")
        resetNav();tip("已导入本机，可从设置恢复上一份")
    }
    fun undoImport()=work {
        require(!cloud)
        val before=withContext(Dispatchers.IO){locker.load("before-import")}?:error("没有可恢复的备份")
        resetReports()
        adopt(before,"local");resetNav();tip("已恢复导入前的资料")
    }
    fun exportFile(uri:Uri,packet:Attachment?)=work {
        val bytes=packet?.bytes?:desk?.raw?.toString()?.toByteArray()?:return@work
        withContext(Dispatchers.IO) {
            val out=context.contentResolver.openOutputStream(uri,"wt")?:error("无法保存文件")
            out.use { it.write(bytes);it.flush() }
        }
        tip("已保存到选择的位置")
    }
    private suspend fun portrait():ByteArray? {
        val p=desk?.plan?.raw?:return null
        if(!cloud || p.s("photo").isBlank()) return null
        val bytes=Base64.decode(remote().exchange("photo").s("content"),Base64.DEFAULT)
        require(bytes.size<=300000 && hash(bytes)==p.s("photo")) { "证件照校验失败，请刷新后重试" }
        return bytes
    }
    fun preview(jobId:String)=work {
        val d=desk?:return@work
        val m=d.row(jobId)?:return@work
        val photo=portrait()
        resumePreview=withContext(Dispatchers.Default) { Resume(m).render(photo,"") }
        goto("pdf",jobId)
    }
    fun makeBatch(drafts:List<Draft>,revision:Int)=work {
        require(cloud && paired){"请先登录私人空间，完成同步后再创建邮件批次"}
        val d=desk?:return@work
        require(d.raw.i("rev")==revision) { "预览后资料有更新，请重新核对" }
        require(drafts.size in 1..8 && drafts.map { it.to.lowercase() }.distinct().size==drafts.size) { "每批最多八封，同一邮箱只能选一个职位" }
        val photo=portrait()
        val port=remote()
        val letters=JSONArray()
        for(draft in drafts){
            val m=d.row(draft.id)?:error("找不到该岗位")
            require(m.contactReady && draft.to==m.j.contact && draft.subject.isNotBlank() && draft.body.isNotBlank()) { "请核对邮箱和投递条件" }
            val sig=port.exchange("action",desk!!.raw.i("rev"),obj("op" to "signature","id" to draft.id)).s("result")
            require(sig.matches(Regex("[a-f0-9]{64}"))) { "请重新核对资料" }
            val packet=withContext(Dispatchers.Default) {Resume(m).render(photo,sig)}
            val item=port.exchange("pdf",desk!!.raw.i("rev"),obj("id" to draft.id,"content" to Base64.encodeToString(packet.bytes,Base64.NO_WRAP)))
            val sha=item.s("result")
            require(sha==hash(packet.bytes) && packet.filename==draft.filename){"附件校验失败"}
            adopt(item.getJSONObject("data"))
            letters.put(obj("id" to draft.id,"to" to draft.to,"subject" to draft.subject.trim(),"body" to draft.body.trim(),"filename" to packet.filename,"sha" to sha))
        }
        val key=execute(obj("op" to "batch","list" to letters)).s("result")
        selection=emptySet()
        tab(2);goto("batch",key);tip("批次已锁定，等待在 ChatGPT 中确认")
    }
}
