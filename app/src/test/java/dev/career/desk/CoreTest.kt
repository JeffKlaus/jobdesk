package dev.career.desk

import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider
import android.content.Context

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], qualifiers="zh-rCN-w393dp-h854dp-xxhdpi")
class CoreTest {
    private val ctx get()=ApplicationProvider.getApplicationContext<Context>()
    @Test fun normalize() {
        assertEquals("远航",Integration.companyKey("远航（中国）有限公司"))
        assertEquals("质量qa",Integration.identity("质　量 QA "))
        assertEquals("我的备注\n现场回复",Integration.mergeNote("旧的","我的备注","旧的\n现场回复"))
        assertEquals(55,Integration.payBand(5000,6500,6000..7000))
        assertFalse(hostSafe("javascript:alert(1)"))
        assertFalse(hostSafe("https://user@example.com"))
        assertTrue(hostSafe("https://example.com/job?id=12"))
        assertTrue(runCatching { siteOrigin("https://foo.chatgpt.site.example.com") }.isFailure)
        assertTrue(runCatching { siteOrigin("https://example.org@my.app.chatgpt.site") }.isFailure)
    }
    @Test fun loadLocal() {
        val d=Desk(validateSnapshot(ctx.newDesk()),Obj(ctx.assetText("guides.json")))
        assertTrue(d.plan.name.isBlank())
        val inDb=d.jobs.firstOrNull {it.id=="tp-qc"}?:return
        val b=Budget(inDb,d.plan)
        assertEquals(3000..3600,b.income)
        assertEquals(20,b.days)
        assertTrue(d.row("bgi-off")!!.past)
        assertEquals(Advice.SKIP,d.row("bgi-off")!!.advice)
        assertTrue(d.picks().none { it.j.id=="bgi-off" })
    }
}
