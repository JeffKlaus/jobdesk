package dev.career.desk

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

// The system holds the next network-constrained request. There is no resident process.
// Asia/Shanghai 08:00 and 20:00 are exactly the UTC 12-hour boundaries used by periodOf.
internal object PhoneJobs {
    const val HALF_DAY=43_200_000L
    const val FIRST=8710
    const val SECOND=8711
    const val RETRY=8712
    const val PROBE=8713
    private const val RETRY_DELAY=20*60_000L
    fun next(now:Long)=(now/HALF_DAY+1)*HALF_DAY
    fun prefs(c:Context)=c.getSharedPreferences("phone-search",Context.MODE_PRIVATE)
    fun active(c:Context)=prefs(c).getBoolean("enabled",false)
    fun scope(c:Context)=prefs(c).getString("scope","").orEmpty()
    fun valid(c:Context,token:String)=token.isNotEmpty() && active(c) && token==scope(c)
    fun scheduler(c:Context)=c.getSystemService(JobScheduler::class.java)
    private fun pending(c:Context,id:Int)=scheduler(c).getPendingJob(id)
    fun probing(c:Context)=runCatching { pending(c,PROBE)!=null }.getOrDefault(false)
    fun plan(c:Context,id:Int,target:Long,now:Long):JobInfo {
        val extras=PersistableBundle().apply {
            putLong("when",target)
            putString("scope",scope(c))
        }
        return JobInfo.Builder(id,ComponentName(c,FeedService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency((target-now).coerceAtLeast(0L))
            .setBackoffCriteria(15*60_000L,JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .setPersisted(id!=PROBE)
            .setExtras(extras)
            .build()
    }
    private fun submit(c:Context,id:Int,at:Long,now:Long):Boolean=runCatching {
        scheduler(c).schedule(plan(c,id,at,now))==JobScheduler.RESULT_SUCCESS
    }.getOrDefault(false)

    // Called by explicit user action, or the repair path for an existing opt-in.
    @Synchronized fun change(c:Context,enable:Boolean,now:Long=System.currentTimeMillis()):Boolean {
        prefs(c).edit().clear().putBoolean("enabled",enable).putString("scope",id())
            .putLong("since",now).putLong("target",next(now)).apply()
        for(job in FIRST..PROBE)runCatching { scheduler(c).cancel(job) }
        PhoneNotices.dismiss(c)
        if(!enable)return true
        PhoneNotices.channel(c)
        return repair(c,now)
    }
    @Synchronized fun resetIdentity(c:Context) {
        if(active(c))change(c,true)
    }
    @Synchronized fun repair(c:Context,now:Long=System.currentTimeMillis(),clockChanged:Boolean=false):Boolean {
        if(!active(c))return false
        val p=prefs(c)
        val job=p.getInt("job",FIRST)
        val saved=p.getLong("target",next(now))
        val at=if(saved>now)next(now) else now
        val current=runCatching { pending(c,job) }.getOrNull()
        if(!clockChanged && current!=null && current.extras.getString("scope")==scope(c) &&
            current.extras.getLong("when")==saved && saved<=next(now))return true
        return book(c,job,at,now)
    }
    private fun book(c:Context,job:Int,at:Long,now:Long):Boolean {
        val ok=submit(c,job,at,now)
        prefs(c).edit().putInt("job",job).putLong("target",at).putBoolean("rejected",!ok).apply()
        return ok
    }
    @Synchronized fun advance(c:Context,job:Int,now:Long):Boolean {
        if(!active(c) || job!=prefs(c).getInt("job",FIRST))return false
        // Do not reschedule the running ID. Android would cancel the active service.
        return book(c,if(job==FIRST)SECOND else FIRST,next(now),now)
    }
    @Synchronized fun retry(c:Context,now:Long,window:Long):Boolean {
        if(!active(c) || now/HALF_DAY!=window || next(now)-now<=RETRY_DELAY)return false
        if(prefs(c).getLong("retried",-1L)==window)return false
        return submit(c,RETRY,now+RETRY_DELAY,now).also {
            if(it)prefs(c).edit().putLong("retried",window).apply()
        }
    }
    @Synchronized fun probe(c:Context):Boolean {
        if(!active(c)||probing(c))return false
        val now=System.currentTimeMillis()
        return submit(c,PROBE,now,now)
    }
}

class FeedClock:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action in setOf(Intent.ACTION_TIME_CHANGED,Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED))
            PhoneJobs.repair(context,clockChanged=intent.action==Intent.ACTION_TIME_CHANGED)
    }
}

internal object PhoneNotices {
    const val ACTION="dev.career.desk.OPEN_PHONE_REPORT"
    const val CHANNEL="suitable_openings"
    const val DIGEST=821
    const val DIAGNOSTIC=822
    fun manager(c:Context)=c.getSystemService(NotificationManager::class.java)
    fun channel(c:Context) {
        val m=manager(c)
        if(m.getNotificationChannel(CHANNEL)==null)
            m.createNotificationChannel(NotificationChannel(CHANNEL,"新岗位提醒",NotificationManager.IMPORTANCE_DEFAULT).apply {
                description="只在有合适机会或主动试跑时提醒"
                lockscreenVisibility=Notification.VISIBILITY_PRIVATE
            })
    }
    fun allowed(c:Context):Boolean {
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false
        return manager(c).areNotificationsEnabled() && manager(c).getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
    }
    fun dismiss(c:Context) {
        manager(c).cancel(DIGEST)
        manager(c).cancel(DIAGNOSTIC)
    }
    // The only intent data is an opaque local token. A tap never launches a recruitment URL.
    fun show(c:Context,token:String,rows:List<Match>,probe:Boolean,summary:String):Boolean {
        if(!PhoneJobs.valid(c,token)||!allowed(c)||rows.isEmpty()&&!probe)return false
        val num=if(rows.isEmpty())DIAGNOSTIC else DIGEST
        val settings=rows.isEmpty()
        val intent=Intent(c,MainActivity::class.java).setAction(ACTION)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("scope",token).putExtra("settings",settings)
        val tap=PendingIntent.getActivity(c,num,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val lines=rows.take(5).map { a->
            val label=when(a.advice){Advice.CHECK->"需核实";Advice.LEARN->"可补技能";else->"建议投递"}
            a.j.city+" · "+a.j.role.singleLine(38)+"  "+label
        }
        val title=if(settings)"后台试跑完成" else if(rows.size==1)"发现 1 个新机会" else "发现 ${rows.size} 个新机会"
        val body=if(settings)summary else lines.first()
        channel(c)
        val hidden=Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_briefcasebusiness)
            .setContentTitle("求职").setContentText("打开查看更新").build()
        val n=Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_briefcasebusiness)
            .setContentTitle(title).setContentText(body).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(hidden)
            .setCategory(Notification.CATEGORY_RECOMMENDATION).setContentIntent(tap)
            .setOnlyAlertOnce(settings)
        if(!settings)n.setStyle(Notification.InboxStyle().apply {
            lines.forEach { addLine(it) }
            setSummaryText(if(probe)"后台试跑 · 查看岗位" else "查看本次推荐")
        })
        return runCatching { manager(c).notify(num,n.build());true }.getOrDefault(false)
    }
}

open class FeedService:JobService() {
    internal open suspend fun dispatch(c:Context,token:String,probe:Boolean)=PhoneFeed.run(c,token,probe)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private val workers=mutableMapOf<Int,kotlinx.coroutines.Job>()
    override fun onStartJob(params:JobParameters):Boolean {
        val c=applicationContext
        val job=params.jobId
        val token=params.extras.getString("scope").orEmpty()
        if(!PhoneJobs.valid(c,token))return false
        val start=System.currentTimeMillis()
        val target=params.extras.getLong("when")
        val window=start/PhoneJobs.HALF_DAY
        if(job==PhoneJobs.RETRY && target/PhoneJobs.HALF_DAY!=window)return false
        if(job==PhoneJobs.FIRST||job==PhoneJobs.SECOND) {
            // A stopped job may be delivered again alongside its already reserved successor.
            if(PhoneJobs.prefs(c).getInt("job",PhoneJobs.FIRST)==job){
                if(!PhoneJobs.advance(c,job,start)) {
                    PhoneJobs.prefs(c).edit().putInt("job",job).putLong("target",start).apply()
                    scope.launch { jobFinished(params,true) }
                    return true
                }
            }
            if(target>start+1000L)return false
        }
        val work=scope.launch(start=CoroutineStart.LAZY) {
            try {
                val run=withTimeoutOrNull(135_000L) {
                    withContext(Dispatchers.IO){FeedLocks.search.withLock {
                        dispatch(c,token,job==PhoneJobs.PROBE)
                    }}
                }
                if(run==null)failed(c,token,job,window,"检索超时")
                else if(run && job!=PhoneJobs.PROBE && PhoneJobs.valid(c,token)){
                    if(PhoneJobs.retry(c,System.currentTimeMillis(),window))PhoneFeed.suffix(c," · 将重试")
                }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){failed(c,token,job,window,"更新未完成，原有记录已保留")}
            finally{
                if(workers[job]===coroutineContext[kotlinx.coroutines.Job]){
                    workers.remove(job)
                    jobFinished(params,false)
                }
            }
        }
        workers[job]=work
        work.start()
        return true
    }
    private fun failed(c:Context,token:String,job:Int,window:Long,reason:String) {
        if(!PhoneJobs.valid(c,token))return
        val now=System.currentTimeMillis()
        val again=job!=PhoneJobs.PROBE && PhoneJobs.retry(c,now,window)
        val note=reason+if(again)" · 将重试" else ""
        PhoneFeed.status(c,now,note)
        if(job==PhoneJobs.PROBE)PhoneNotices.show(c,token,emptyList(),true,note)
    }
    override fun onStopJob(params:JobParameters):Boolean {
        workers.remove(params.jobId)?.cancel()
        return params.jobId!=PhoneJobs.PROBE && PhoneJobs.valid(this,params.extras.getString("scope").orEmpty())
    }
    override fun onDestroy() {
        workers.clear()
        scope.cancel()
        super.onDestroy()
    }
}
