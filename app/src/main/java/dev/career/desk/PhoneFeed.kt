package dev.career.desk

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

// Both the activity and the system service live in the default app process. The disk
// lock is only held for short storage operations, never for a network request.
internal object FeedLocks {
    val disk=Mutex()
    val search=Mutex()
    val version=MutableStateFlow(0L)
    fun changed(){ version.value++ }
}

internal object PhoneFeed {
    const val INBOX="phone-inbox"
    private const val DAY=86_400_000L

    fun status(c:Context,now:Long,line:String) {
        PhoneJobs.prefs(c).edit().putLong("last",now).putString("result",line).apply()
    }
    fun suffix(c:Context,value:String) {
        val p=PhoneJobs.prefs(c)
        p.edit().putString("result",p.getString("result","")+value).apply()
    }
    fun key(j:Job):String=hash(listOf(j.city,Integration.identity(j.company),Integration.identity(j.role))
        .joinToString("\n").toByteArray())

    private fun suitable(a:Match):Boolean {
        val j=a.j
        val v=j.raw
        if(!a.eligible || a.submitted || a.past || a.stale || a.blocks.isNotEmpty() ||
            v.s("health")!="已核对" || v.s("state")!="在列" || !hostSafe(j.url) ||
            v.s("source") in listOf("个人录入","转载线索") || "仅见企业列表" in v.s("checkedNote"))return false
        if(a.advice==Advice.APPLY || a.advice==Advice.LEARN)return true
        // Public parsers deliberately say "related" rather than claiming a degree is accepted.
        // Keep these openings conditional. Never promote a catalogue stub to a match.
        val window=if(j.internship)j.days in 1..a.plan.days && j.months in 1..a.plan.available(a.time.toLocalDate())
            else v.flag("campus") && (v.items("cohorts").isEmpty() || a.plan.grad.take(4) in v.items("cohorts"))
        return window && a.advice==Advice.CHECK && j.track in tracks.take(3) &&
            v.s("major") in listOf("匹配","相近") && v.s("degree") in listOf("不限","大专","本科") &&
            v.i("years")==0 &&
            a.prep<=a.usefulHours && !v.flag("flexible") &&
            a.questions.none { q->listOf("冲突","尽快","倒班","轮班","发布时间较早","计划入职时间").any{it in q} }
    }
    fun select(d:Desk,since:Long,seen:Set<String>):List<Match> {
        val now=d.now.toInstant().toEpochMilli()
        val floor=maxOf(since,now-2*DAY)
        val potential=d.live.asSequence().filter { it.j.added in floor..(now+60_000L) && suitable(it) }
            .distinctBy { key(it.j) }.filter { key(it.j) !in seen }.toList()
            .sortedBy { if(it.advice==Advice.CHECK)1 else 0 }
        return (potential.distinctBy { it.j.company }+potential).distinctBy { it.j.id }.take(5)
    }

    // Reuse the same origin-limited WebMessagePort as interactive sync. Do not export
    // cookies, script login pages, open a browser or store a new API key.
    private suspend fun remote(c:Context,site:String,token:String):Obj=withContext(Dispatchers.Main.immediate){
        val origin=siteOrigin(site)
        val pinned=runCatching {siteOrigin(Obj(c.assetText("connection.json")).s("origin"))}.getOrNull()
        check(pinned==null || pinned==origin)
        val ready=CompletableDeferred<MobilePort>()
        val channel=MobilePort(c.applicationContext,origin,{ready.complete(it)},
            {ready.completeExceptionally(CloudError(0,"连接不可用"))})
        try {
            channel.start(false)
            val port=withTimeout(15_000L){ready.await()}
            val data=port.exchange("data").getJSONObject("data")
            val period=periodOf(System.currentTimeMillis(),Plan(data.o("profile")).citiesEnabled)
            if(data.objects("runs").any {it.s("rid")==period.key})return@withContext data
            check(PhoneJobs.valid(c,token))
            try {
                port.exchange("action",data.i("rev"),obj("op" to "discover","slot" to period.slot,
                    "opening" to true,"phone" to true)).getJSONObject("data")
            }catch(e:CloudError){
                if(e.code!=409)throw e
                port.exchange("data").getJSONObject("data")
            }
        }finally{channel.close()}
    }

    internal fun latest(raw:Obj,now:Long):Obj? {
        val rid=periodOf(now,Plan(raw.o("profile")).citiesEnabled).key
        return raw.objects("runs").firstOrNull { it.s("rid")==rid }
    }

    // Returns true only for a genuinely unsuccessful scan. A partial page or a
    // login challenge is not a reason to loop against a recruitment service.
    suspend fun run(c:Context,token:String,probe:Boolean,
        disk:FeedStore=Locker(c),reader:(String)->String=JobSearch::readPage,
        sync:suspend(Context,String,String)->Obj=::remote):Boolean {
        if(!PhoneJobs.valid(c,token))return false
        val site=c.getSharedPreferences("settings",0).getString("site","").orEmpty()
        val paired=site.isNotEmpty()
        val slot=if(paired)"remote" else "local"
        fun valid()=PhoneJobs.valid(c,token) &&
            site==c.getSharedPreferences("settings",0).getString("site","").orEmpty()
        val guides=Obj(c.assetText("guides.json"))
        val initial=FeedLocks.disk.withLock {disk.load(slot)}
        if(initial==null && paired) {
            if(valid())status(c,System.currentTimeMillis(),"需重新连接私人空间")
            return false
        }
        val before=initial?:c.newDesk()
        val started=System.currentTimeMillis()
        val old=latest(before,started)
        val savedRound=if(paired && (old==null || old.i("ok",1)==0))FeedLocks.disk.withLock {
            val last=disk.load(INBOX)?.takeIf { it.s("scope")==token }?.optJSONObject("offline")
            val campaign=periodOf(started,Plan(before.o("profile")).citiesEnabled).key
            last?.takeIf { it.objects("runs").firstOrNull()?.s("rid")==campaign }
        }else null
        val synced=if(paired && savedRound==null && (old==null || old.i("ok",1)==0))try {
            withTimeout(69_000L) { validateSnapshot(sync(c,site,token)) }
        }catch(_:TimeoutCancellationException){null}
        catch(e:CancellationException){throw e}
        catch(_:Exception){null}
        else null
        if(!valid())return false
        val current=synced?:before
        val base=Desk(validateSnapshot(current),guides)
        val run=latest(current,System.currentTimeMillis())
        val fromCloud=paired && run!=null && run.i("ok",1)>0
        val result=savedRound?:if(run!=null && run.i("ok",1)>0)current else JobSearch.scheduled(base,reader)
        val now=System.currentTimeMillis()
        currentCoroutineContext().ensureActive()
        return FeedLocks.disk.withLock {
            if(!valid())return@withLock false
            val saved=disk.load(slot)?:before
            if(Plan(saved.o("profile")).citiesEnabled!=Plan(before.o("profile")).citiesEnabled){
                status(c,now,"城市范围已变更，等待下一次更新")
                return@withLock false
            }
            // A paired device without an active session may still read allowlisted public
            // pages. Keep these results separate from the authoritative signed-in cache.
            val fallback=paired&&!fromCloud
            val stored=when {
                paired -> if(synced!=null && synced.i("rev")>=saved.i("rev"))synced else saved
                result===current -> saved
                saved.i("rev")==current.i("rev") -> result
                else -> JobSearch.mergeChanges(base,Desk(saved,guides),result)
            }
            if(!valid())return@withLock false
            if(stored!==saved){
                disk.save(slot,validateSnapshot(stored))
                FeedLocks.changed()
            }
            val display=if(fallback)JobSearch.mergeChanges(base,Desk(stored,guides),result) else stored
            val d=Desk(validateSnapshot(display),guides,moment(now))
            val info=latest(display,now)?:latest(display,started)
            val ok=info!=null&&info.i("ok",1)>0
            val inbox=disk.load(INBOX)?.takeIf { it.s("scope")==token }?:obj("scope" to token)
            if(fallback && ok && savedRound==null && valid()){
                val prior=base.jobs.mapTo(mutableSetOf()){it.id}
                val leads=result.objects("jobs").filter { it.s("id") !in prior && it.s("contact").isBlank() }
                inbox.put("offline",obj("runs" to JSONArray(listOf(info)),"jobs" to JSONArray(leads)))
                disk.save(INBOX,inbox)
            }
            val seen=inbox.objects("seen").filter { it.optLong("time")>=now-30*DAY }
            val p=PhoneJobs.prefs(c)
            val selected=select(d,p.getLong("since",now),seen.map{it.s("id")}.toSet())
            val line=(if(fallback)"本机检索 · 未同步 · " else if(paired)"私人空间 · " else "")+
                (if(ok)runLine(info) else "未能更新 · 保留上次结果")
            if(!valid())return@withLock false
            if(selected.isNotEmpty()){
                // Store only public fields for links not in the signed-in desk.
                val cards=selected.map{a->obj("id" to a.j.id,"city" to a.j.city,"company" to a.j.company,
                    "role" to a.j.role,"url" to a.j.url,"quote" to a.j.quote,"advice" to a.advice.text,
                    "deadline" to a.j.raw.s("deadline"))}
                inbox.put("time",now).put("items",JSONArray(cards))
                disk.save(INBOX,inbox)
                if(!valid())return@withLock false
                p.edit().putLong("report",now).apply()
            }
            val posted=PhoneNotices.show(c,token,selected,probe,line)
            if(posted && selected.isNotEmpty()){
                val notices=selected.map { obj("time" to now,"id" to key(it.j)) }
                inbox.put("seen",JSONArray((notices+seen).take(400)))
                disk.save(INBOX,inbox)
            }
            if(valid()&&ok&&(posted||selected.isEmpty()))p.edit().putLong("since",started).apply()
            if(valid())status(c,now,line+when{
                selected.isEmpty()->""
                posted->" · 已提醒 ${selected.size}"
                else->" · 有 ${selected.size} 条待看"
            })
            !ok
        }
    }
}
