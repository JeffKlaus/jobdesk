package dev.career.desk

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class MarketsTest {
    private val ctx=ApplicationProvider.getApplicationContext<Context>()
    private val link="https://www.zhaopin.com/jobdetail/CC12345678901.htm"
    private val card="生物检测实习生招聘_测试生命科技公司招聘 - 智联招聘 举报 160-200元/天 上海 浦东新区 本科 实习 4个月 5天/周 立即投递 职位描述 生物科学本科在读，负责实验记录与资料核对，餐补600元/月（充值到餐卡），提供住宿。"
    @Test fun clockAndLinks(){
        val start=ZonedDateTime.of(2027,1,1,8,0,0,0,zone).toInstant().toEpochMilli()
        assertEquals("晚报",periodOf(start-1,cities).kind)
        assertEquals("晨报",periodOf(start,cities).kind)
        assertEquals("晚报",periodOf(start+43200000L,cities).kind)
        assertNotEquals(periodOf(start,cities).key,periodOf(start,listOf("赣州")).key)
        for(i in Markets.names.indices)assertEquals(4,cities.map{ Markets.search(i,it,"实验") }.toSet().size)
        assertTrue(Markets.cleanLink("发布 $link?source=1")==link)
        assertFalse(Markets.allowed(link+"?source=1"))
        assertFalse(Markets.allowed(link.replace(".com/",".com.evil.net/")))
        assertNull(Markets.parse("安全验证 "+card,link))
        assertNull(Markets.parse(card,link,"广州"))
        val record=Markets.parse(card,link,"上海")!!
        assertEquals(160..200,record.range("pay"))
        assertEquals(5,record.i("days"))
        assertEquals(600,record.i("mealCredit"))
        val plan=Plan(Obj(ctx.assetText("blank.json")).o("profile"))
        val budget=Budget(Job(record),plan)
        assertEquals(160*budget.days,budget.income.first)
        assertEquals((plan.raw.o("costs").o("上海").range("food").last-600).coerceAtLeast(0),budget.food.last)
    }
    @Test fun gatedAndMerged()=runBlocking {
        val before=Desk(Obj(ctx.assetText("blank.json")),Obj(ctx.assetText("guides.json")))
        val blocked=AtomicInteger()
        val read:(String)->String={url->
            require(JobSearch.allowed(url))
            when{
                url.contains(".zhipin.com/")->{blocked.incrementAndGet();"安全验证"}
                url==Markets.catalog(0,"上海",0)->card
                else->""
            }
        }
        val out=JobSearch.refresh(before,0,read)
        assertEquals(1,blocked.get())
        assertEquals(1,out.arr("jobs").length())
        val run=out.objects("runs").first()
        assertEquals(4,run.objects("channels").count { it.s("name")=="BOSS直聘"&&it.s("status")=="需打开" })
        val edited=before.raw.cloneJson().apply{ o("profile").put("major","编辑中的专业") }
        val merged=JobSearch.mergeChanges(before,Desk(edited,before.guides),out)
        assertEquals("编辑中的专业",merged.o("profile").s("major"))
        assertEquals(1,merged.arr("jobs").length())
        assertFalse(due(Desk(merged,before.guides)))
        assertEquals(1,JobSearch.refresh(Desk(merged,before.guides),0,read).arr("runs").length())
        assertEquals(1,blocked.get())
    }
    @Test fun shareIsInert(){
        val x=Markets.preview("岗位：QC实习生\n公司：测试制药有限公司\n城市：赣州\n170-190元/天 每周5天 4个月\n任职要求：本科在读，申请请发到 someone@example.com\n$link?token=hidden")
        assertEquals("QC实习生",x.s("role"))
        assertEquals("赣州",x.s("city"))
        assertEquals("质量检测",x.s("track"))
        assertEquals(170..190,x.range("pay"))
        assertEquals(4,x.i("months"))
        assertEquals(5,x.i("days"))
        assertFalse("someone@" in x.toString()||"token=" in x.toString())
        assertEquals("",x.s("contact"))
    }
}
