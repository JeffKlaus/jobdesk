package dev.career.desk

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers

private class MemoryDisk:FeedStore {
    private val items=mutableMapOf<String,String>()
    override fun save(slot:String,data:Obj){items[slot]=data.toString()}
    override fun load(slot:String)=items[slot]?.let{Obj(it)}
}

private fun fixture(c:Context):Obj {
    val data=Obj(c.assetText("blank.json"))
    val m=moment()
    data.o("profile").put("cities",JSONArray(listOf("深圳"))).put("major","生物科学")
        .put("start",m.toString().take(7)).put("grad",m.plusMonths(7).toString().take(7))
    return data
}

private const val post="https://www.shixiseng.com/intern/inn_abcdefghijkl"
private fun html(url:String):String=when {
    url==post->"<title>检测助理实习招聘-虚构示例医药实习生招聘-实习僧</title>"+
        "${moment().minusDays(2).toLocalDate()} 14:02:13 刷新 150-170/天 深圳 本科 5天／周 实习4个月 投个简历 "+
        "职位描述：生物科学专业，实验室样品检测和资料整理 投递要求：截止日期：${moment().plusDays(20).toLocalDate()}"
    "/interns?" in url->"实习僧 深圳 <a href=\"$post\">公开职位</a>"
    else->""
}

class FixtureFeedService:FeedService() {
    private val disk=MemoryDisk()
    internal override suspend fun dispatch(c:Context,token:String,probe:Boolean):Boolean {
        disk.save("local",fixture(c))
        return PhoneFeed.run(c,token,probe,disk,::html)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class BackgroundTest {
    private val app get()=ApplicationProvider.getApplicationContext<Application>()
    private val settings get()=app.getSharedPreferences("settings",0)
    private val scheduler get()=PhoneJobs.scheduler(app)
    private val messages get()=shadowOf(PhoneNotices.manager(app))
    private val token get()=PhoneJobs.scope(app)
    private val disk=MemoryDisk()
    private val first=ZonedDateTime.of(2026,12,18,8,0,0,0,zone).toInstant().toEpochMilli()
    private val period=PhoneJobs.HALF_DAY

    @Before fun prepare(){
        settings.edit().clear().commit()
        PhoneJobs.prefs(app).edit().clear().commit()
        scheduler.cancelAll()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        messages.setNotificationsEnabled(true)
        disk.save("local",fixture(app))
    }

    @Test fun wallClockAndReboot(){
        assertFalse(PhoneJobs.active(app))
        FeedClock().onReceive(app,Intent(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(scheduler.allPendingJobs.isEmpty())
        assertEquals(first,PhoneJobs.next(first-1))
        assertEquals(first+period,PhoneJobs.next(first))
        assertEquals(first+period*2,PhoneJobs.next(first+period+33))
        assertEquals("晨报",periodOf(first,cities).kind)
        assertEquals("晚报",periodOf(first+period,cities).kind)
        assertTrue(PhoneJobs.change(app,true,first-1000))
        val plan=scheduler.getPendingJob(PhoneJobs.FIRST)!!
        assertEquals(1000L,plan.minLatencyMillis)
        assertEquals(JobInfo.NETWORK_TYPE_ANY,plan.networkType)
        assertTrue(plan.isPersisted)
        assertEquals(FeedService::class.java.name,plan.service.className)
        assertEquals(first,plan.extras.getLong("when"))
        assertTrue(PhoneJobs.repair(app,first-500))
        assertEquals(1,scheduler.allPendingJobs.size)
        assertTrue(PhoneJobs.advance(app,PhoneJobs.FIRST,first+79*60_000))
        assertEquals(first+period,scheduler.getPendingJob(PhoneJobs.SECOND)!!.extras.getLong("when"))
        scheduler.cancelAll()
        FeedClock().onReceive(app,Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(1,scheduler.allPendingJobs.size)
        val invalid=token
        assertTrue(PhoneJobs.change(app,false))
        assertFalse(PhoneJobs.valid(app,invalid))
        assertTrue(scheduler.allPendingJobs.isEmpty())
    }

    @Test fun retriesAreBoundedAndProbeDoesNotReplaceSchedule(){
        PhoneJobs.change(app,true,first-50)
        assertTrue(PhoneJobs.probe(app))
        assertFalse(PhoneJobs.probe(app))
        assertFalse(scheduler.getPendingJob(PhoneJobs.PROBE)!!.isPersisted)
        assertTrue(PhoneJobs.retry(app,first+100,first/period))
        assertFalse(PhoneJobs.retry(app,first+200,first/period))
        assertFalse(PhoneJobs.retry(app,first+period+200,first/period))
        assertFalse(PhoneJobs.retry(app,first+2*period-900,first/period+1))
        assertEquals(3,scheduler.allPendingJobs.size)
        assertEquals(first,scheduler.getPendingJob(PhoneJobs.FIRST)!!.extras.getLong("when"))
    }

    @Test fun serviceStartsWithoutAnActivityAndReservesNextRound(){
        val now=System.currentTimeMillis()
        PhoneJobs.change(app,true,now-period)
        val job=scheduler.getPendingJob(PhoneJobs.FIRST)!!
        val params=Shadow.newInstanceOf(JobParameters::class.java)
        ReflectionHelpers.setField(params,"jobId",job.id)
        ReflectionHelpers.setField(params,"extras",job.extras)
        val controller=Robolectric.buildService(FixtureFeedService::class.java).create()
        val service=controller.get()
        assertTrue(service.onStartJob(params))
        assertEquals(PhoneJobs.next(now),scheduler.getPendingJob(PhoneJobs.SECOND)!!.extras.getLong("when"))
        val end=System.nanoTime()+12_000_000_000L
        while(!shadowOf(service).isJobFinished && System.nanoTime()<end){
            shadowOf(Looper.getMainLooper()).idle()
            Thread.yield()
        }
        assertTrue(shadowOf(service).isJobFinished)
        assertFalse(shadowOf(service).isRescheduleNeeded)
        assertNotNull(messages.getNotification(PhoneNotices.DIGEST))
        controller.destroy()
    }

    @Test fun isolatedRunIsIdempotentAndPrivate()=runBlocking {
        PhoneJobs.change(app,true,System.currentTimeMillis()-20_000)
        val pages=AtomicInteger()
        val reader:(String)->String={pages.incrementAndGet();html(it)}
        assertFalse(PhoneFeed.run(app,token,false,disk,reader))
        assertTrue(pages.get()>0)
        val data=disk.load("local")!!
        assertEquals(1,data.arr("jobs").length())
        assertEquals("手机后台更新",data.objects("runs").first().s("source"))
        assertEquals(1,disk.load(PhoneFeed.INBOX)!!.arr("items").length())
        val n=messages.getNotification(PhoneNotices.DIGEST)!!
        assertEquals(Notification.VISIBILITY_PRIVATE,n.visibility)
        assertFalse(n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT)!!.contains("检测助理"))
        val i=shadowOf(n.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name,i.component!!.className)
        assertEquals(PhoneNotices.ACTION,i.action)
        assertEquals(token,i.getStringExtra("scope"))
        assertFalse(i.getBooleanExtra("settings",true))
        assertNull(i.data)
        assertTrue(n.contentIntent.isImmutable)
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_TEXT)!!.contains("需核实"))
        val prior=pages.get()
        PhoneNotices.dismiss(app)
        assertFalse(PhoneFeed.run(app,token,false,disk,reader))
        assertEquals(prior,pages.get())
        assertNull(messages.getNotification(PhoneNotices.DIGEST))
        assertFalse(PhoneFeed.run(app,token,true,disk,reader))
        assertNotNull(messages.getNotification(PhoneNotices.DIAGNOSTIC))
        assertEquals(prior,pages.get())
    }

    @Test fun deniedNotificationsDoNotDisableSearch()=runBlocking {
        PhoneJobs.change(app,true,System.currentTimeMillis()-10_000)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(PhoneNotices.allowed(app))
        assertFalse(PhoneFeed.run(app,token,false,disk,::html))
        assertEquals(1,disk.load("local")!!.arr("jobs").length())
        assertNull(messages.getNotification(PhoneNotices.DIGEST))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(PhoneFeed.run(app,token,false,disk,::html))
        assertNotNull(messages.getNotification(PhoneNotices.DIGEST))
    }

    @Test fun offlineThenRecoveryReplacesFailure()=runBlocking {
        PhoneJobs.change(app,true,System.currentTimeMillis()-10_000)
        assertTrue(PhoneFeed.run(app,token,false,disk,{""}))
        assertNull(messages.getNotification(PhoneNotices.DIGEST))
        assertEquals(0,disk.load("local")!!.objects("runs").first().i("ok"))
        assertFalse(PhoneFeed.run(app,token,false,disk,::html))
        assertEquals(1,disk.load("local")!!.arr("runs").length())
        assertEquals(1,disk.load("local")!!.arr("jobs").length())
        assertNotNull(messages.getNotification(PhoneNotices.DIGEST))
    }

    @Test fun expiredAccountUsesSeparatePhoneResult()=runBlocking {
        PhoneJobs.change(app,true,System.currentTimeMillis()-10_000)
        settings.edit().putString("site","https://example.org").commit()
        disk.save("remote",fixture(app))
        val previous=disk.load("remote").toString()
        assertFalse(PhoneFeed.run(app,token,false,disk,::html){_,_,_->throw CloudError(401,"expired")})
        assertEquals(previous,disk.load("remote").toString())
        assertEquals(0,disk.load("local")!!.arr("jobs").length())
        assertEquals(post,disk.load(PhoneFeed.INBOX)!!.objects("items").first().s("url"))
        assertTrue(PhoneJobs.prefs(app).getString("result","")!!.contains("未同步"))
        assertNotNull(messages.getNotification(PhoneNotices.DIGEST))
        assertFalse(PhoneFeed.run(app,token,false,disk,{error("no second public request")}){_,_,_->error("no second sign-in")})
        assertEquals(previous,disk.load("remote").toString())
        val old=token
        PhoneJobs.resetIdentity(app)
        assertFalse(PhoneJobs.valid(app,old))
        assertNull(messages.getNotification(PhoneNotices.DIGEST))
        assertFalse(PhoneFeed.run(app,old,false,disk,{error("must not read")}))
    }

    @Test fun cloudRoundIsReusedWithoutSecondNetworkPass()=runBlocking {
        PhoneJobs.change(app,true,System.currentTimeMillis()-10_000)
        settings.edit().putString("site","https://example.org").commit()
        disk.save("remote",fixture(app))
        val synced=JobSearch.scheduled(Desk(fixture(app),Obj()),::html)
        val account=AtomicInteger()
        repeat(2) {
            assertFalse(PhoneFeed.run(app,token,false,disk,{error("no duplicate download")}){_,_,_->
                account.incrementAndGet()
                synced
            })
        }
        assertEquals(1,account.get())
        assertEquals(1,disk.load("remote")!!.arr("jobs").length())
        assertEquals(0,disk.load("local")!!.arr("jobs").length())
    }

    @Test fun editsWhileSearchingAndOptOutAreRespected()=runBlocking {
        PhoneJobs.change(app,true,System.currentTimeMillis()-10_000)
        val hit=AtomicInteger()
        val reader:(String)->String={url->
            if(hit.incrementAndGet()==1){
                val edited=disk.load("local")!!
                edited.o("profile").put("title","edited during search")
                disk.save("local",edited.put("rev",1))
            }
            html(url)
        }
        assertFalse(PhoneFeed.run(app,token,false,disk,reader))
        assertEquals("edited during search",disk.load("local")!!.o("profile").s("title"))
        assertEquals(1,disk.load("local")!!.arr("jobs").length())
        val empty=fixture(app)
        disk.save("local",empty)
        val once=AtomicInteger()
        assertFalse(PhoneFeed.run(app,token,false,disk,{url->
            if(once.incrementAndGet()==1)PhoneJobs.change(app,false)
            html(url)
        }))
        assertEquals(empty.toString(),disk.load("local").toString())
        assertNull(messages.getNotification(PhoneNotices.DIGEST))
    }

    @Test fun excludesOldHiddenSubmittedBlockedAndUnverified() {
        val t=System.currentTimeMillis()
        val guides=Obj(app.assetText("guides.json"))
        val j=JobSearch.readPost(html(post),post,"深圳",t)!!
        fun checkRow(edit:(Obj,Obj)->Unit):List<Match>{
            val data=fixture(app)
            val rec=blankRecord()
            val item=j.cloneJson()
            edit(item,rec)
            data.arr("jobs").put(item)
            data.o("records").put(item.s("id"),rec)
            return PhoneFeed.select(Desk(data,guides,moment(t)),t-5000,emptySet())
        }
        assertEquals(Advice.CHECK,checkRow{_,_->}.single().advice)
        assertEquals(Advice.APPLY,checkRow{row,_->row.put("major","匹配").put("skills",JSONArray())}.single().advice)
        assertTrue(checkRow{_,r->r.put("hidden",true)}.isEmpty())
        assertTrue(checkRow{_,r->r.put("stage","已投递")}.isEmpty())
        assertTrue(checkRow{_,r->r.put("sentAt",t-100)}.isEmpty())
        assertTrue(checkRow{row,_->row.put("deadline",moment(t).minusDays(1).toLocalDate().toString())}.isEmpty())
        assertTrue(checkRow{row,_->row.put("state","下线")}.isEmpty())
        assertTrue(checkRow{row,_->row.put("major","待确认")}.isEmpty())
        assertTrue(checkRow{row,_->row.put("health","需复查")}.isEmpty())
        assertTrue(checkRow{row,_->row.put("checkedNote","仅见企业列表中的岗位")}.isEmpty())
        assertTrue(checkRow{row,_->row.put("days",6)}.isEmpty())
        assertTrue(checkRow{row,_->row.put("years",1)}.isEmpty())
        assertTrue(checkRow{row,_->row.put("first",t-9000)}.isEmpty())
        assertTrue(checkRow{row,_->row.put("degree","硕士")}.isEmpty())
        assertTrue(checkRow{row,_->row.put("flags",JSONArray(listOf("长期夜班")))}.isEmpty())
    }

    @Test fun adjacentDisciplineAndGraduationYearAreNotSilent(){
        val now=System.currentTimeMillis()
        val page=html(post).replace("生物科学专业","生物工程、生物技术等相关专业，偶尔周六到岗")
        val j=JobSearch.readPost(page,post,"深圳",now)!!
        assertEquals("相近",j.s("major"))
        assertTrue(j.items("questions").any { "周末" in it })
        fun choices(item:Obj):List<Match> {
            val data=fixture(app)
            data.arr("jobs").put(item)
            return PhoneFeed.select(Desk(data,Obj(),moment(now)),now,emptySet())
        }
        assertEquals(Advice.CHECK,choices(j).single().advice)
        val grad=fixture(app).o("profile").s("grad").take(4)
        val campus=JobSearch.item("示例医药","质量检测","深圳",grad+"届本科毕业生，生物科学专业",false,post,now)!!
        assertEquals(Advice.CHECK,choices(campus).single().advice)
        assertTrue(choices(campus.put("cohorts",JSONArray(listOf("2001")))).isEmpty())
        assertTrue(choices(campus.put("cohorts",JSONArray()).put("campus",false)).isEmpty())
    }
}
