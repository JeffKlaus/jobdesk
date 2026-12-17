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
class SearchTest {
    private val ctx get()=ApplicationProvider.getApplicationContext<Context>()
    private val job="https://www.shixiseng.com/intern/inn_abcdefghijkl?pcm=pc_SearchList"
    private val listing="<a href=\"$job\">查看详情</a>"
    private val sample="<title>检测助理实习招聘-示例医学实习生招聘-实习僧</title><script>过时的下线消息</script>"+
        "2026-11-15 14:02:13 刷新 150-170/天 深圳 本科 5天／周 实习4个月 可转正实习 投个简历 职位描述：生物样品检测和资料整理 投递要求：截止日期：2027-01-15"
    private val time= ZonedDateTime.of(2026,12,18,8,0,0,0, zone).toInstant().toEpochMilli()
    @Test fun untrustedPages(){
        assertEquals(listOf(job),JobSearch.links(listing+listing+"<a href=\"https://localhost/redirect\">新链接</a>"))
        assertFalse(JobSearch.allowed(job+"&target=https://example.org"))
        assertFalse(JobSearch.allowed(job.replace("https:","http:")))
        assertFalse(JobSearch.allowed(job.replace(".com/",".com.evil.test/")))
        assertFalse(JobSearch.allowed("https://user@obiosh.com/RD_Technology/46"))
        assertNull(JobSearch.readPost(sample,job,"广州",time))
        assertNull(JobSearch.readPost("<title>需要登录</title>",job,"深圳",time))
        val j=JobSearch.readPost(sample,job,"深圳",time)!!
        assertEquals("在列",j.s("state"))
        assertEquals("检测助理",j.s("role"))
        assertEquals(150..170,j.range("pay"))
        assertEquals(5,j.i("days"))
        assertEquals(4,j.i("months"))
        assertEquals("2027-01-15",j.s("deadline"))
        assertEquals("下线",JobSearch.readPost(sample+" 当前职位已下线",job,"深圳",time)!!.s("state"))
        assertNull(JobSearch.readPost(sample.replace("检测助理","医药代表"),job,"深圳",time))
    }
    @Test fun cacheAndFailures()=runBlocking {
        val data=Obj(ctx.assetText("blank.json"))
        val guide=Obj(ctx.assetText("guides.json"))
        val calls=AtomicInteger()
        val read:(String)->String={url->
            require(JobSearch.allowed(url))
            calls.incrementAndGet()
            when{
                url==job -> sample
                url.contains("/interns?")->"实习僧 深圳 $listing"
                else->error("unavailable")
            }
        }
        val added=JobSearch.refresh(Desk(data,guide),0,read)
        val run=added.objects("runs").first()
        assertEquals(1,run.i("added"))
        assertTrue(run.items("errors").isNotEmpty())
        val n=calls.get()
        val same=JobSearch.refresh(Desk(added,guide),0,read)
        assertEquals(n,calls.get())
        assertEquals(1,same.arr("jobs").length())
        assertEquals(1,same.arr("runs").length())
        assertEquals("",same.objects("jobs").first().s("contact"))
    }
}
