package dev.career.desk

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private lateinit var w:Workspace
    private var dark by mutableStateOf(false)
    @Before fun init() {
        val app=ApplicationProvider.getApplicationContext<Application>()
        compose.runOnUiThread { w=Workspace(app,Desk(validateSnapshot(app.newDesk()), Obj(app.assetText("guides.json")))) }
        compose.waitUntil(20000){ w.desk!=null || w.readyError.isNotEmpty() }
        assertNotNull(w.desk)
        compose.setContent { DeskApp(w,dark) }
        compose.waitForIdle()
    }
    @OptIn(ExperimentalTestApi::class)
    private fun capture(name:String) {
        compose.mainClock.advanceTimeBy(700L)
        compose.waitForIdle()
        val image=compose.runOnIdle {
            val root=compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bitmap))
            bitmap
        }
        val dir=File("build/reports/frames")
        dir.mkdirs()
        File(dir,"$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
        assertTrue(image.width>260)
        assertTrue(image.height>500)
    }
    @Test fun homeAndNavigation(){
        compose.onNodeWithText("优先推荐").assertIsDisplayed()
        capture("home")
        compose.onNodeWithText("上海").performClick()
        capture("sh")
        compose.onNodeWithText("全部").performClick()
        compose.runOnIdle { dark=true }
        capture("dark")
        compose.runOnIdle { dark=false }
        if(w.desk!!.jobs.isEmpty())return
        val job=w.desk!!.picks().first().j
        compose.onAllNodesWithText(job.role).onFirst().performClick()
        capture("detail")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("优先推荐").assertIsDisplayed()
        compose.onNodeWithText("岗位").performClick()
        capture("library")
        compose.onNodeWithText("岗位库").assertIsDisplayed()
        compose.onNodeWithText("投递").performClick()
        capture("tracking")
        compose.onNodeWithText("技能").performClick()
        capture("skills")
        compose.onNodeWithText("我的").performClick()
        capture("account")
        compose.onNodeWithText("每月预算").performClick()
        capture("budget")
        compose.onNodeWithText("深圳").performClick()
        capture("budget-sz")
        compose.onNodeWithText("深圳每月开销").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("今日").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("今日简报").performClick()
        capture("brief")
        compose.onNodeWithContentDescription("核验记录").performClick()
        capture("sources")
        repeat(2){
            compose.onNodeWithContentDescription("返回").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("优先推荐").assertIsDisplayed()
    }
    @Test @Config(qualifiers="zh-rCN-w320dp-h665dp-xhdpi") fun compactPhone(){
        capture("short")
        compose.onNodeWithText("岗位").performClick()
        capture("short-list")
        compose.onNodeWithText("技能").performClick()
        capture("short-skills")
        compose.onNodeWithText("我的").performClick()
        capture("short-account")
        compose.onNodeWithText("同步与设置").performClick()
        capture("settings")
    }
    @Test fun backgroundControls() {
        val app=ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(PhoneNotices.manager(app)).setNotificationsEnabled(true)
        compose.runOnIdle { w.goto("settings") }
        capture("phone-off")
        compose.onNodeWithText("早晚后台找岗").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(PhoneJobs.active(app))
        compose.runOnIdle { PhoneFeed.status(app,System.currentTimeMillis(),"新增 2 · 复核 6 · 已提醒 1") }
        capture("phone-on")
        compose.onNodeWithText("有合适的新岗位时提醒").assertIsDisplayed()
        compose.onNodeWithText("后台试跑").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(PhoneJobs.probing(app))
        compose.runOnIdle { dark=true }
        capture("phone-dark")
        compose.onNodeWithText("早晚后台找岗").performClick()
        compose.waitForIdle()
        assertFalse(PhoneJobs.active(app))
        assertFalse(PhoneJobs.probing(app))
        compose.onNodeWithText("后台试跑").assertDoesNotExist()
    }

    @Test fun illustrativePortfolio() {
        // Invented fixtures exist only inside this test. All links resolve to example.org.
        val app=ApplicationProvider.getApplicationContext<Application>()
        val base=Obj(app.assetText("blank.json"))
        val p=base.o("profile")
        p.put("start","2027-04").put("grad","2027-10").put("major","生物科学")
        p.arr("facts").put(obj("title" to "原始记录","text" to "汇总课程数据并逐项核对。","level" to "独立完成","include" to true))
        val sampleTime=java.time.ZonedDateTime.of(2027,3,8,9,25,0,0,zone)
        val epoch=sampleTime.toInstant().toEpochMilli()
        fun sample(id:String,org:String,work:String,city:String,track:String,rate:Int,extras:List<String>,room:String="未知") {
            base.arr("jobs").put(obj("id" to id,"company" to org,"role" to work,"city" to city,"track" to track,
                "type" to "实习","unit" to "天","days" to 5,"months" to 4,"pay" to listOf(rate,rate+20),
                "url" to "https://example.org/jobs/$id","degree" to "本科","major" to "匹配",
                "summary" to "记录、审核与归档。","requires" to "能按时到岗，认真核对项目记录。",
                "source" to "企业官网","health" to "已核对","checked" to epoch,"first" to epoch,
                "skills" to listOf("原始记录")+extras,"state" to "在列","deadline" to "2027-04-03",
                "room" to room,"questions" to listOf("实习期间是否提供餐补？")))
        }
        sample("one","青屿实验室","实验技术实习生","广州","生物实验",180,emptyList(),"免费")
        sample("two","蓝湾检测","质量控制实习生","上海","质量检测",160,listOf("GMP 基础","Excel"),"提供")
        sample("three","新叶研究所","数据整理实习生","赣州","项目运营",130,listOf("Excel"),"提供")
        sample("four","云港仪器","技术支持实习生","深圳","技术支持",200,listOf("项目文档","Excel"))
        sample("five","杉林健康","质量文档实习生","广州","质量检测",170,listOf("项目文档"))
        val desk=Desk(validateSnapshot(base),Obj(app.assetText("guides.json")),sampleTime)
        compose.runOnIdle { w.desk=desk }
        compose.waitForIdle()
        assertEquals(5,w.desk!!.picks().size)
        compose.waitUntil(12000L){compose.onAllNodesWithContentDescription("四城合景").fetchSemanticsNodes().isNotEmpty()}
        compose.waitForIdle()
        capture("example-home")
        compose.runOnIdle { w.goto("detail","one") }
        capture("example-detail")
        compose.runOnIdle { w.pop() }
        compose.waitForIdle()
        compose.runOnIdle { w.tab(3);dark=true }
        capture("example-skills")
        compose.onAllNodesWithText("技能").onFirst().assertIsDisplayed()
    }
    @Test fun scrubAndCancel(){
        val current=compose.onNodeWithText("全部")
        val dest=compose.onNodeWithText("深圳")
        val a=current.getUnclippedBoundsInRoot()
        val b=dest.getUnclippedBoundsInRoot()
        val offset=with(compose.density){(b.left-a.left).toPx()}
        current.performTouchInput { down(center);moveTo(center.copy(x=center.x+offset*.78f));cancel() }
        compose.waitForIdle()
        current.assertIsSelected()
        current.performTouchInput { swipe(center,center.copy(x=center.x+offset),360L) }
        compose.waitForIdle()
        dest.assertIsSelected()
        capture("scrub")
        dest.performTouchInput { swipe(center,center.copy(x=center.x-offset),330L) }
        compose.waitForIdle()
        current.assertIsSelected()
    }
}
