package dev.career.desk

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.ZonedDateTime
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rCN-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkflowTest {
    private val ctx get()=ApplicationProvider.getApplicationContext<Context>()
    private val time=ZonedDateTime.of(2026,12,17,20,0,0,0,zone)
    private val guides by lazy {Obj(ctx.assetText("guides.json"))}
    private fun siteData()=Obj(ctx.assetText("blank.json")).apply {
        o("profile").put("name","测试同学").put("school","示例大学").put("major","生物科学")
            .put("mail","student@example.org").put("company","研究部").put("title","实习生")
            .put("period","2026 年暑期").put("grad","2027-06").put("start","2027-01")
        o("profile").arr("facts").put(obj("title" to "数据整理","text" to "合并与核对已脱敏的项目数据。","level" to "带教下完成","include" to true))
        o("profile").arr("facts").put(obj("title" to "操作练习","text" to "在老师指导下练习。","level" to "练习经历","include" to true))
        o("profile").arr("facts").put(obj("title" to "未掌握","text" to "等待机会。","level" to "尚待学习","include" to true))
    }
    private fun listing(code:String="demo1",city:String="广州")=obj(
        "id" to code,"company" to ("示例研究公司"+code),"city" to city,"role" to "质量实习生",
        "degree" to "本科","major" to "匹配","state" to "在列","type" to "实习","track" to "质量检测",
        "pay" to listOf(150,180),"unit" to "天","days" to 5,"months" to 4,
        "checked" to time.toInstant().toEpochMilli(),"first" to time.toInstant().toEpochMilli(),
        "skills" to listOf("数据整理"),"source" to "企业官网","health" to "已核对","contact" to "example@example.org",
        "url" to "https://example.org/test/$code","deadline" to "2027-01-08"
    )
    private fun data(vararg items:Obj)=Desk(validateSnapshot(siteData().put("jobs",JSONArray(items.toList()))),guides,time)
    private fun read(a:Obj)=data(a).rows.single()
    private fun modify(d:Desk,a:Obj)=Desk(updateLocal(d,a),guides,time)
    private fun blocked(job:Obj)=assertEquals(Advice.SKIP,read(job).advice)
    private fun fails(task:()->Any){assertTrue(runCatching{ task() }.isFailure)}

    @Test fun onlyOtherJobsInTheSameTrackContributeFeedback(){
        val seed=siteData()
        val jobs=(0..7).map { listing("code"+it).put("track",if(it==7)"生物实验" else "质量检测") }
        seed.put("jobs",JSONArray(jobs))
        val baseline=Desk(validateSnapshot(Obj(seed.toString())),guides,time)
        val records=seed.o("records")
        records.put("code0",obj("star" to true))
        records.put("code1",obj("hidden" to true))
        records.put("code2",obj("stage" to "面试","sentAt" to 1L))
        records.put("code3",obj("stage" to "录用"))
        records.put("code4",obj("sentAt" to 1L))
        records.put("code7",obj("stage" to "面试"))
        val input=Desk(validateSnapshot(Obj(seed.toString())),guides,time)
        fun scores(d:Desk)=(0..7).map { n->
            d.row("code"+n)!!.score-baseline.row("code"+n)!!.score
        }
        assertEquals(listOf(21,6,4,4,6,6,6,0),scores(input))
        seed.o("profile").put("useFeedback",false)
        assertEquals(listOf(15,0,0,0,0,0,0,0),scores(Desk(validateSnapshot(seed),guides,time)))
    }

    @Test fun emptyEvidenceIsNotNegative(){
        val input=siteData().put("jobs",JSONArray().put(listing()))
        input.o("profile").put("facts",JSONArray())
        val candidate=Desk(validateSnapshot(input),guides,time).rows.single()
        assertTrue(candidate.awaitingProfile)
        assertEquals(Advice.CHECK,candidate.advice)
        val closed=listing().put("state","下线")
        assertEquals(Advice.SKIP,Desk(input.put("jobs",JSONArray().put(closed)),guides,time).rows.single().advice)
    }
    @Test fun filtersAndDates() {
        assertEquals(Advice.APPLY,read(listing()).advice)
        blocked(listing().put("degree","硕士"))
        blocked(listing().put("years",2))
        blocked(listing().put("months",7))
        blocked(listing().put("days",6))
        blocked(listing().put("major","不符合"))
        blocked(listing().put("deadline","2026-12-16"))
        blocked(listing().put("state","下线"))
        for(f in listOf("纯销售","纯饲养","长期夜班")) blocked(listing().put("flags",JSONArray(listOf(f))))
        val failed=read(listing().put("health","连接失败"))
        assertFalse(failed.contactReady)
        assertEquals(Advice.CHECK,failed.advice)
        assertTrue(read(listing().put("deadline","2026-12-18")).urgent)
        assertFalse(read(listing().put("deadline","2026-12-19")).urgent)
        assertFalse(read(listing().put("checked",0)).contactReady)
        val jobs=(0..7).map{listing("d$it",cities[it%4])}
        val d=data(*jobs.toTypedArray())
        assertEquals(5,d.picks().size)
        for(c in cities)assertEquals(2,d.picks(c).size)
        assertTrue(d.jobs.first().matches("上海 质量"))
        assertFalse(d.jobs.first().matches("赣州 质量"))
    }
    @Test fun monthlyBudget() {
        assertEquals(3000..3600,read(listing()).finance.income)
        val basic=read(listing().put("days",3)).finance
        assertEquals(12,basic.days)
        assertEquals(1800..2160,basic.income)
        val withRoom=read(listing().put("room","免费").put("food",true).put("subsidy",100)).finance
        assertEquals(3100..3700,withRoom.income)
        assertEquals(120..280,withRoom.total)
        assertEquals(2820..3580,withRoom.balance)
        assertFalse(read(listing().put("pay",JSONArray(listOf(0,0)))).finance.known)
        assertEquals(6000..7000,read(listing().put("type","正式").put("unit","月").put("pay",JSONArray(listOf(6000,7000)))).finance.income)
    }
    @Test fun handoffAndMailSafety(){
        var d=data(listing())
        val m=d.rows.first()
        assertTrue(analyze("请发验证码，先转账保证金",m).risk)
        assertTrue(analyze("请转账，参加面试",m).response.isBlank())
        assertEquals("婉拒",analyze("很遗憾，您未能进入下一轮",m).kind)
        assertEquals("面试邀请",analyze("邀请您参加明天下午三点的面试。",m).kind)
        val call=obj("op" to "reply","id" to "demo1","kind" to "面试邀请","summary" to "约定面试","date" to "2026-12-18T14:20")
        fails { updateLocal(d,call) }
        fails { updateLocal(d,obj("op" to "batch","id" to "demo1")) }
        val send=obj("op" to "stage","id" to "demo1","stage" to "已投递","channel" to "招聘平台")
        fails { updateLocal(d,send) }
        d=modify(d,obj("op" to "queue","ids" to listOf("demo1")))
        assertEquals(1,d.todo.size)
        assertTrue(d.sent.isEmpty())
        assertTrue(d.picks().isEmpty())
        d=modify(d,send.put("ack",true))
        assertEquals(1,d.sent.size)
        assertFalse(d.sent.first().contactReady)
        d=modify(d,call)
        assertEquals(1,d.inbox.size)
        assertEquals("面试",d.sent.first().stage)
        assertTrue(d.alerts(true).any{it.title=="面试安排"})
        val event=d.sent.first().pending.first().optLong("time")
        d=modify(d,obj("op" to "handled","id" to "demo1","key" to event,"value" to true))
        assertTrue(d.inbox.isEmpty())
        fails {updateLocal(d,obj("op" to "queue","ids" to listOf("demo1")))}
    }
    @Test fun shortTermLearning(){
        val v=listing().put("skills",JSONArray(listOf("Excel")))
        val d=data(v)
        assertEquals(Advice.LEARN,d.rows.first().advice)
        assertEquals(1,d.skills().first().unlock)
        assertEquals(Advice.CHECK,read(v.cloneJson().put("deadline","2026-12-18")).advice)
        val test=obj("op" to "learn","name" to "Excel","passed" to true,"answer" to 1)
        fails { updateLocal(d,test) }
        val complete=modify(d,test.put("done",JSONArray(listOf(0,1,2,3))).put("proof","用模拟记录核对数据透视表"))
        assertEquals(Advice.APPLY,complete.rows.first().advice)
        assertTrue(complete.plan.facts.none {it.s("title")=="Excel"})
        val past=v.cloneJson().put("first",time.minusDays(31).toInstant().toEpochMilli())
        assertTrue(data(past).skills().isEmpty())
    }
    @Test fun importBoundaries(){
        fails {data(listing().put("url","file:///data/data/private"))}
        fails {data(listing(),listing())}
        fails {data(listing().put("days",-2))}
        fails {data(listing().put("pay",JSONArray(listOf(6000,1000))))}
        fails {data(listing().put("pay",JSONArray(listOf(1,Int.MAX_VALUE))))}
        val clone=localJob(listing().put("requires","长期夜班，仅限硕士学历，2年以上工作经验"))
        assertTrue(clone.s("contact").isEmpty())
        assertNotEquals("已核对",clone.s("health"))
        assertTrue("长期夜班" in clone.items("flags"))
        assertEquals("硕士",clone.s("degree"))
        assertEquals(2,clone.i("years"))
    }
    @Test fun renderResume(){
        val a=read(listing().put("subject","{姓名}+{学校}+{专业}+{岗位}+{城市}"))
        val resume=Resume(a)
        assertEquals("测试同学+示例大学+生物科学+质量实习生+广州",resume.subject)
        assertTrue(resume.facts.none { it.s("title")=="未掌握" })
        assertEquals("练习经历",resume.facts.first {it.s("title")=="操作练习"}.s("level"))
        resume.validate()
        assertTrue(resume.filename.endsWith(".pdf"))
        // Exercise the same Android Canvas layout. Robolectric cannot initialize the OS PDF backend.
        val image=android.graphics.Bitmap.createBitmap(1190,1684,android.graphics.Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(image)
        canvas.scale(2f,2f)
        resume.paintResume(canvas,null)
        val file=java.io.File("build/reports/frames/resume-demo.png")
        file.parentFile?.mkdirs()
        file.outputStream().use{image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        assertTrue(file.length()>8000)
        image.recycle()
    }
}
