package dev.career.desk

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import org.json.JSONArray

internal object JobSearch {
    private const val host="https://www.shixiseng.com"
    private const val obio="https://obiosh.com"
    private const val campus="$obio/campus_recruitment"
    private const val qf="https://www.qfyy.com.cn/join-list"
    val groups=listOf(listOf("实验","QC"),listOf("生物","质量"),listOf("医药","检测"),listOf("医药运营","科研助理"))
    private fun encode(value:String)=URLEncoder.encode(value,"UTF-8")
    private fun query(city:String,keyword:String):String =
        "$host/interns?page=1&type=intern&keyword="+encode(keyword)+"&city="+encode(city)
    private val indexes=cities.flatMap{ c-> groups.flatten().map{query(c,it)} }.toSet()+listOf(campus,qf,"$qf?page=3")
    private val publicPost=Regex("""https://www\.shixiseng\.com/intern/inn_[a-z0-9]{10,20}(?:\?pcm=pc_SearchList)?""")
    private val labPage=Regex("""https://obiosh\.com/RD_Technology/\d{1,5}""")
    internal fun allowed(url:String)=url in indexes || publicPost.matches(url) || labPage.matches(url) || Markets.allowed(url)
    private val anchor=Regex("""<a\b[^>]{0,520}?\shref=["'](https://www\.shixiseng\.com/intern/inn_[a-z0-9]{10,20}(?:\?pcm=pc_SearchList)?)["']""",RegexOption.IGNORE_CASE)
    private val shanghai=Regex("""<a\b[^>]{0,210}?\shref=["'](/RD_Technology/\d{1,5})["']""",RegexOption.IGNORE_CASE)
    internal fun links(html:String)=anchor.findAll(html).map{it.groupValues[1]}.filter(::allowed).distinct().take(16).toList()
    private val tags=Regex("""<[^>]{0,4000}>|&[a-zA-Z#0-9]{2,12};""")
    private val whitespace=Regex("""\s+""")
    private val serverBlocks=Regex("""验证码验证|请完成安全验证|频率过高|访问过于频繁|网站维护中|验证您的身份|需要登录""")
    // Skip non-visible blocks in one pass; never run scripts or decode protected list text.
    internal fun plain(raw:String):String {
        val out=StringBuilder()
        var at=0
        val blocks=listOf("script","style","noscript","template")
        val open=Regex("""<(script|style|template|noscript)\b|<!--""",RegexOption.IGNORE_CASE)
        while(at<raw.length){
            val start=open.find(raw,at)?:break
            out.append(raw,at,start.range.first).append(" ")
            val name=start.groupValues[1].lowercase()
            val end=if(name in blocks)"</$name>" else "-->"
            val stop=raw.indexOf(end,start.range.last+1,true)
            if(stop<0){at=raw.length;break}
            at=stop+end.length
        }
        if(at<raw.length)out.append(raw,at,raw.length)
        return out.toString().replace(tags," ").replace(whitespace," ").trim().take(100000)
    }
    private val skip=Regex("建筑|道路桥梁|主播|游戏运营|房产|人力|招聘专员|校园大使|会计|财务|人事|纯销售|销售顾问|电话销售|销售代表|招商|医药代表|法务|律师|总监|经理|高级|主管|总裁|组长|司机|保安|操作员|焊工|电工|桥梁|软件测试|土木|汽车工程|研发负责人")
    private val relevant=Regex("医药|药物|制药|药业|临床|生物|细胞|分子|药学|医疗|动物|实验室|微生物|检测技术|食品|试剂|医学|实验员|生命科学|药厂|化学|科研|药品|医院|质检|诊断")
    private val directions=listOf(
        "动物实验|实验动物|药效|临床前|药理|毒理|动物技术" to "动物实验",
        "QC|QA|质量管理|质量控制|质量体系|质量检测|质量检验|质量实习|微生物检验|质量保证|食品检测|药品检验|微生物检测|理化检验|检测技术" to "质量检测",
        "仪器|设备验证|技术支持|实验室管理|应用工程师" to "技术支持",
        "生物|细胞|实验室|试剂|实验员|免疫|分子|微生物|实验助理|实验技术|药物研发|药学|工艺研发" to "生物实验",
        "医药运营|临床试验|临床研究|文档|数据整理|科研服务|科研助理|学术|项目运营|项目助理|注册专员|医学资料|数据管理|研发助理" to "项目运营"
    ).map{Regex(it.first,RegexOption.IGNORE_CASE) to it.second}
    internal fun item(company:String,role:String,city:String,desc:String,intern:Boolean,url:String,time:Long):Obj? {
        if(Regex("学术推广|生产普工|流水线|[五六]险一金.*质[量检]|压铸|电子厂|汽车零配件").containsMatchIn(role))return null
        if(company.length !in 1..72 || role.length !in 1..82 || skip.containsMatchIn(role))return null
        if(!relevant.containsMatchIn("$role $company $desc") || city !in cities || !allowed(url))return null
        if(Regex("设备工程师|工艺员").containsMatchIn(role)&&!Regex("应届|专业不限|可实习|生物类").containsMatchIn(desc))return null
        val direction=(directions.firstOrNull {it.first.containsMatchIn(role)}?:directions.firstOrNull {it.first.containsMatchIn(desc)})?.second?:return null
        val j=localJob(obj("company" to company,"role" to role,"summary" to desc,"city" to city,"url" to url,
            "type" to if(intern)"实习" else "正式","unit" to "月","track" to direction,"pay" to listOf(0,0)))
        val degree=j.s("degree")
        val skills=j.items("skills").take(4).joinToString("、")
        val related=Regex("生物科学|生命科学|生物学类|生物类|(?:生物技术|生物工程|生物学)[^。；]{0,30}(?:专业|在校|毕业|学历|方向)")
        val major=if(related.containsMatchIn(desc))"相近" else "待确认"
        val cohorts=Regex("""(?<![0-9])(?:20)?(2[0-9]|3[0-9])\s*届""").findAll("$role $desc")
            .map { "20"+it.groupValues[1] }.distinct().take(6).toList()
        val students=cohorts.isNotEmpty() || Regex("应届生|应届毕业生|校园招聘|校招").containsMatchIn("$role $desc")
        val checks=mutableListOf("可否接受当前专业、毕业年份和到岗安排？")
        if(Regex("(?:周六|星期六|周末)[^。；]{0,28}(?:值班|轮值|到岗|上班)").containsMatchIn(desc) &&
            !Regex("(?:无需|无须|不用)(?:周六|星期六|周末)").containsMatchIn(desc))
            checks.add("有周末到岗安排，请确认频率、调休和出勤要求。")
        val requirement=if(major=="相近")"生物相关" else "专业范围待确认"
        val original=if(publicPost.matches(url))"实习僧" else "$company 官网"
        val years=if(j.i("years")>0)"，原文涉及工作经验要求" else ""
        val detail=if(skills.isBlank())"详情请见招聘原文。" else "可能涉及$skills。"
        val blocks=mutableListOf<String>()
        if(Regex("不(?:接受|招收|考虑)应届|仅限社招").containsMatchIn(desc))blocks.add("不接受应届生")
        if(Regex("须已毕业|仅限往届|限已毕业|离校.{0,7}未就业").containsMatchIn(desc))blocks.add("限毕业生")
        if(Regex("必须.{0,12}资格证|持有.{0,12}执业证|须有.{1,12}资格证").containsMatchIn(desc))blocks.add("明确要求证书，请核对证书条件")
        return j.put("id","post-"+id()).put("state","在列").put("source",if(publicPost.matches(url))"招聘平台" else "企业官网").put("via",original)
            .put("first",time).put("checked",time).put("health","已核对").put("checkedNote","依据公开详情提取，工作地点和到岗安排请与招聘方确认。")
            .put("summary",direction+"方向的"+j.s("type")+"岗位。"+detail)
            .put("major",major).put("requires",listOf(degree,requirement).joinToString(" · ")+years+"。")
            .put("cohorts",JSONArray(cohorts)).put("campus",students)
            .put("barriers",JSONArray(blocks)).put("questions",JSONArray(checks))
    }

    internal fun readPost(html:String,url:String,city:String,time:Long):Obj? {
        if(!publicPost.matches(url))return null
        val s=plain(html)
        if(!s.contains("职位描述")||!s.contains("投递要求")||serverBlocks.containsMatchIn(s.take(220)))return null
        val title=Regex("^(.{1,82}?)实习招聘-(.{1,72}?)实习生招聘-实习僧").find(s)?.groupValues?:return null
        val terms=Regex("""(\d{4}-\d{2}-\d{2})\s+\d{2}:\d{2}:\d{2}\s+刷新\s+(.{1,38}?)\s+(上海|广州|深圳|赣州)\s+(\S{1,10})\s+([1-7])天[/／]周\s+实习(\d{1,2})个月""").find(s)?.groupValues?:return null
        if(terms[3]!=city||dateOf(terms[1])?.let{it<=moment(time).toLocalDate()}!=true)return null
        val desc=s.substringAfter("职位描述").substringBefore("投递要求").take(5400)
        val post=item(title[2].trim(),title[1].trim(),city,desc,true,url,time)?:return null
        val down=Regex("当前职位已下线|职位已下架|该职位已关闭").containsMatchIn(s)
        if(!down && !Regex("投个简历|立即投递").containsMatchIn(s))return null
        val pay=Regex("""^(\d{2,4})\s*[-~～]\s*(\d{2,4})\s*/天$""").find(terms[2])?.groupValues
        val deadline=dateOf(Regex("""截止日期\s*[:：]?\s*(\d{4}-\d{2}-\d{2})""").find(s)?.groupValues?.get(1).orEmpty())
        val state=when{down->"下线";deadline!=null&&deadline<moment(time).toLocalDate()->"过期";else->"在列"}
        val degree=terms[4].takeIf{it in listOf("大专","本科","硕士","博士","不限")}?:post.s("degree")
        val room=when{
            Regex("免费住宿|住宿免费|提供免费宿舍").containsMatchIn(desc)->"免费"
            Regex("提供住宿|有宿舍|提供宿舍|包住").containsMatchIn(desc)->"提供"
            else->"未知"
        }
        if(pay!=null&&pay[1].toInt()<=pay[2].toInt())post.put("pay",JSONArray(listOf(pay[1].toInt(),pay[2].toInt())))
        val district=Regex(city+"""市?\s*[/／]\s*([\u4e00-\u9fa5]{1,9}[区县])""").find(s)?.groupValues?.get(1).orEmpty()
        val months=terms[6].toInt().takeIf{it in 1..36}?:return null
        return post.put("unit","天").put("district",district).put("dateKind","刷新").put("published",terms[1])
            .put("state",state).put("degree",degree).put("room",room).put("days",terms[5].toInt()).put("months",months)
            .put("deadline",deadline?.toString().orEmpty()).put("requires",degree+" · "+post.s("requires").substringAfter(" · "))
            .put("transfer",if(Regex("不承诺转正|不可转正").containsMatchIn(s))"不承诺" else if("可转正实习" in s)"有机会" else "未说明")
    }


    internal fun readShanghai(html:String,url:String,time:Long):Obj? {
        if(!labPage.matches(url))return null
        val s=plain(html)
        if(!Regex("工作地点[：:]\\s*上海").containsMatchIn(s)||"岗位要求" !in s)return null
        val role=Regex("^(.{1,76}?)\\s*-\\s*上海和元生物").find(s)?.groupValues?.get(1)?.trim()?:return null
        val desc=s.substringAfter("岗位职责").substringBefore("简历投递").take(1800)
        val j=item("和元生物",role,"上海",desc,role.contains("实习"),url,time)?:return null
        val degree=Regex("学历[：:]\\s*(大专|本科|硕士|博士)").find(s)?.groupValues?.get(1)?:j.s("degree")
        return j.put("degree",degree).put("requires",degree+" · "+j.s("requires").substringAfter(" · "))
    }
    internal fun readQingFeng(html:String,url:String,time:Long):List<Obj>{
        if(url!=qf && url!="$qf?page=3")return emptyList()
        return html.split(Regex("""<div\s+class=["']f_item["']\s*>"""),limit=25).drop(1).take(22).mapNotNull{ row->
            val role=Regex("""<p class=["']f_wen["']>([^<]{1,130})</p>""").find(row)?.groupValues?.get(1)?.trim()?:return@mapNotNull null
            val fields=Regex("""<p class=["']f_text["']>([^<]{0,70})</p>""").findAll(row).map{it.groupValues[1].trim()}.take(5).toList()
            val city=fields.getOrNull(2)?.removeSuffix("市")?:return@mapNotNull null
            val desc=plain(row).substringBefore("立即申请").substringBefore("简历投递").take(2800)
            if(!Regex("岗位要求|任职要求|招聘要求").containsMatchIn(desc))return@mapNotNull null
            val j=item("青峰医药",role,city,desc,role.contains("实习"),url,time)?:return@mapNotNull null
            val degree=Regex("大专|本科|硕士|博士").find(fields.first())?.value?:j.s("degree")
            j.put("degree",degree).put("requires",degree+" · "+j.s("requires").substringAfter(" · "))
                .put("transfer",if("不承诺转正" in desc)"不承诺" else "未说明")
        }
    }
    private fun canonical(u:String)=u.removeSuffix("?pcm=pc_SearchList").substringBefore('#')
    internal fun readPage(link:String):String {
        require(allowed(link))
        val conn=URL(link).openConnection() as HttpsURLConnection
        conn.instanceFollowRedirects=false
        conn.connectTimeout=4000;conn.readTimeout=5500;conn.useCaches=false
        conn.setRequestProperty("Accept","text/html,application/xhtml+xml")
        conn.setRequestProperty("Accept-Language","zh-CN,zh;q=0.9")
        conn.setRequestProperty("Accept-Encoding","identity")
        try {
            check(conn.responseCode==200 && conn.contentType?.contains("text/html",ignoreCase=true)==true)
            val cap=if("www.zhaopin.com/" in link)3_400_000 else 1_600_000
            require(conn.contentLengthLong<=cap)
            val stream=object:ByteArrayOutputStream(){
                fun prefix()=String(buf,0,minOf(2500,size()),Charsets.ISO_8859_1)
            }
            val deadline=System.nanoTime()+7_000_000_000L
            conn.inputStream.use { input->
                val buffer=ByteArray(16384)
                while(true){
                    val n=input.read(buffer)
                    if(n<0)break
                    check(n+stream.size()<=cap && System.nanoTime()<deadline)
                    stream.write(buffer,0,n)
                }
            }
            val header=conn.contentType.orEmpty()+" "+stream.prefix()
            return stream.toString(if(Regex("""(?:charset|encoding)\s*=\s*["']?(gbk|gb2312|gb18030)""",RegexOption.IGNORE_CASE).containsMatchIn(header))"GB18030" else "UTF-8")
        }finally{conn.disconnect()}
    }

    // Only apply untouched job records. Retain stars, skipped items, drafts, new jobs and profile edits.
    internal fun mergeChanges(before:Desk,latest:Desk,result:Obj):Obj {
        val next=latest.raw.cloneJson()
        val run=result.objects("runs").first().cloneJson()
        if(next.objects("runs").any { it.s("rid")==run.s("rid")&&it.i("ok",1)>0 })return next
        val base=before.jobs.associateBy{it.id}
        val rows=next.objects("jobs").toMutableList()
        var added=0
        for(item in result.objects("jobs")){
            val job=Job(item)
            val prev=base[job.id]
            if(prev==null){
                if(rows.size<2500 && rows.none { Integration.sameListing(Job(it),job)||Markets.board(job.url)>=0&&Markets.cleanLink(it.s("url"))==job.url }){
                    next.arr("jobs").put(item);rows.add(item);added++
                }
            }else if(item.optLong("checked")!=prev.checked){
                val i=rows.indexOfFirst{it.s("id")==job.id}
                if(i>=0&&rows[i].toString()==prev.raw.toString())next.arr("jobs").put(i,item)
            }
        }
        run.put("added",added)
        next.put("runs",JSONArray((listOf(run)+next.objects("runs").filterNot { it.s("rid")==run.s("rid") }).take(180)))
        return next.put("rev",next.i("rev")+1)
    }

    private data class Page(val link:String,val name:String,val city:String="")
    internal suspend fun refresh(d:Desk,slot:Int,reader:(String)->String=::readPage)=collect(d,slot,false,reader)
    internal suspend fun onOpen(d:Desk,reader:(String)->String=::readPage)=collect(d,periodOf(System.currentTimeMillis(),d.plan.citiesEnabled).slot,true,reader)
    internal suspend fun scheduled(d:Desk,reader:(String)->String=::readPage)=
        collect(d,periodOf(System.currentTimeMillis(),d.plan.citiesEnabled).slot,true,reader,true)
    private suspend fun collect(d:Desk,slot:Int,opening:Boolean,reader:(String)->String,background:Boolean=false):Obj=coroutineScope {
        require(slot in groups.indices)
        val now=System.currentTimeMillis()
        val win=periodOf(now,d.plan.citiesEnabled)
        val tag=if(opening)win.key else "public-$slot-"+(now/600000)+"-"+win.mask
        if(d.raw.objects("runs").any{it.s("rid")==tag && (!background||it.i("ok",1)>0)||!opening&&it.s("rid").startsWith("public-$slot-")&&
                it.optLong("time")>now-600000&&it.items("cities").toSet()==d.plan.citiesEnabled.toSet()})return@coroutineScope d.raw
        val start=System.nanoTime()
        val scopeCities=cities.filter { it in d.plan.citiesEnabled }
        val words=groups[slot]
        val jobs=d.jobs.associateBy {canonical(it.url)}
        val errors=mutableListOf<String>()
        val found=mutableListOf<Obj>()
        val total=AtomicInteger(0)
        var ok=0
        val channels=mutableListOf<Obj>()
        fun report(platform:String,c:String):Obj=channels.firstOrNull {it.s("city")==c&&it.s("name")==platform}
            ?:obj("name" to platform,"city" to c,"found" to 0,"added" to 0,"updated" to 0,"status" to "未命中").also {channels+=it}
        fun status(row:Obj,state:String){
            if(row.s("status")!="已核对")row.put("status",state)
        }
        // Keep three downloads in flight and release each raw page as soon as it has
        // been parsed, preserving source order without holding the whole round in RAM.
        suspend fun visit(targets:List<Page>,read:(Page,String)->Unit)=coroutineScope{
            val remaining=targets.iterator()
            val queue=ArrayDeque<Deferred<Pair<Page,String>>>()
            fun launchNext(){
                if(!remaining.hasNext())return
                val p=remaining.next()
                val allowed=(System.nanoTime()-start)/1000000<=33000L && total.get()<43
                if(allowed)total.incrementAndGet()
                queue.addLast(async(Dispatchers.IO){
                    if(!allowed)return@async p to ""
                    val html=try { reader(p.link) } catch(e:CancellationException){throw e}catch(e:Exception){""}
                    p to if(html.isBlank()||serverBlocks.containsMatchIn(plain(html.take(3500)).take(220)))"" else html
                })
            }
            repeat(3){launchNext()}
            while(queue.isNotEmpty()){
                val (page,html)=queue.removeFirst().await()
                launchNext()
                read(page,html)
            }
        }
        val lists=words.flatMap {term->scopeCities.map { c->Page(query(c,term),"$c · $term",c) }}.toMutableList()
        if("赣州" in scopeCities){lists.add(Page(qf,"赣州 · 青峰医药"));lists.add(Page("$qf?page=3","赣州 · 青峰实习"))}
        if("上海" in scopeCities)lists.add(Page(campus,"上海 · 和元校园招聘"))
        // Stop after a challenge. A protected result is neither an empty city nor a reason to open a browser.
        val boss=Markets.names.last()
        for(c in scopeCities)for(k in Markets.names.indices){
            val name=Markets.names[k]
            report(name,c)
            if(k==0) Markets.index(c,slot).takeIf {it.isNotEmpty()}?.let { lists.add(Page(it,name,c)) }
            if(name!=boss||c==scopeCities.first())lists.add(Page(Markets.catalog(k,c,slot),name,c))
        }
        val byCity=scopeCities.associateWith{mutableSetOf<String>()}
        val detail=mutableListOf<Page>()
        val related=mutableMapOf<Pair<String,String>,Page>()
        fun marketplace(src:Page,html:String){
            val k=Markets.names.indexOf(src.name)
            val row=report(src.name,src.city)
            if(html.isBlank()){ status(row,"访问失败");return }
            val prefix=plain(html.take(65000)).take(300)
            val postings=Markets.list(html,k,src.city)
            val main=if(Markets.board(src.link)>=0)Markets.parse(html,src.link,src.city,now) else null
            if(Markets.gate(prefix)||main==null&&postings.isEmpty()&&"jobs.51job.com/" !in html){
                status(row,"需打开");return
            }
            ok++
            row.put("found",row.i("found")+postings.size+(if(main==null)0 else 1))
            if(main!=null){found.add(main);status(row,"已核对")}
            if(k==1){
                val org=Regex("【([^【】]{2,70})招聘，求职】").find(prefix)?.groupValues?.get(1)
                if(org==null){status(row,"需打开");return}
                if(postings.isNotEmpty())status(row,"仅线索")
                for(l in postings.filterNot {jobs.containsKey(it.link)}.take(2))Markets.lead(l.title,org,src.city,l.link,now)?.let{found+=it}
                return
            }
            val key=src.name to src.city
            if(related.containsKey(key))return
            val fresh=postings.filterNot {jobs.containsKey(it.link)}
            val choice=fresh.firstOrNull()?:postings.takeIf{it.isNotEmpty()}?.let{it[((now/43200000L)%it.size).toInt()]}
            if(choice!=null)related[key]=Page(choice.link,src.name,src.city)
        }
        visit(lists){src,html->
            if(src.name in Markets.names){marketplace(src,html);return@visit}
            if(html.isEmpty()){errors.add(src.name+" · 未能访问或超时");return@visit}
            when(src.link){
                campus->{
                    val links=shanghai.findAll(html).map {obio+it.groupValues[1]}.distinct().take(2).toList()
                    if(links.isEmpty())errors.add(src.name+" · 未能识别岗位链接")
                    if(links.isNotEmpty())ok++
                    for(link in links)detail.add(Page(link,"上海 · 和元生物","上海"))
                }
                qf,"$qf?page=3"->{
                    if("class=\"f_item\"" !in html)errors.add(src.name+" · 未识别到招聘列表")
                    else {ok++;found+=readQingFeng(html,src.link,now)}
                }
                else->{
                    if("实习僧" !in html || src.city !in html)errors.add(src.name+" · 搜索页需复核")
                    else {ok++;byCity.getValue(src.city).addAll(links(html))}
                }
            }
        }
        val initialBoss=scopeCities.firstOrNull()?.let{report(boss,it)}
        if(initialBoss?.s("status") in listOf("需打开","访问失败")){
            for(c in scopeCities.drop(1))report(boss,c).put("status","需打开").put("info","平台要求验证，已停止继续请求。")
        }else visit(scopeCities.drop(1).map{Page(Markets.catalog(2,it,slot),boss,it)},::marketplace)
        visit(related.values.distinctBy{it.link}){src,html->
            val row=report(src.name,src.city)
            val entry=Markets.parse(html,src.link,src.city,now)
            if(entry!=null){status(row,"已核对");found+=entry}
            else if(html.isEmpty())status(row,"访问失败")
            else if(Markets.gate(plain(html.take(4000))))status(row,"需打开")
        }
        for(c in scopeCities){
            val row=report("实习僧",c)
            row.put("found",byCity.getValue(c).size)
            if(errors.any{it.startsWith(c+" · ")&&words.any { word->it.contains(word)}})row.put("status","访问失败")
        }
        for(rank in 0..1)for(c in scopeCities){
            val link=byCity.getValue(c).sortedWith(compareBy<String>{jobs.containsKey(canonical(it))}.thenBy {it}).getOrNull(rank)?:continue
            if(detail.none{it.link==link})detail.add(Page(link,"$c · 实习僧",c))
        }
        val data=d.raw.cloneJson()
        val existing=data.objects("jobs").toMutableList()
        var checked=0
        visit(detail){src,html->
            if(html.isEmpty()){errors.add(src.name+" · 无法打开详情");return@visit}
            val entry=if(labPage.matches(src.link))readShanghai(html,src.link,now) else readPost(html,src.link,src.city,now)
            val old=existing.firstOrNull {canonical(it.s("url"))==canonical(src.link)}
            if(entry==null){
                if(old!=null || ("职位描述" !in html && "岗位要求" !in html))errors.add(src.name+" · 无法核对详情")
                return@visit
            }
            if(publicPost.matches(src.link))status(report("实习僧",src.city),"已核对")
            if(old==null)found.add(entry)
            else if(old.s("city")==src.city && old.s("state")!="下线"){
                val previous=Job(old)
                val current=Job(entry)
                if(previous.contact.isNotBlank())return@visit
                if(current.closed)old.put("state",entry.s("state"))
                if(current.end!=null)old.put("deadline",entry.s("deadline"))
                val differs=current.daily && (previous.days!=current.days||previous.months!=current.months||previous.pay!=current.pay)
                old.put("checked",now).put("health",if(differs)"需复查" else "已核对")
                    .put("checkedNote",if(differs)"薪资或出勤信息有变化，请查看原文。" else "已查看公开详情。")
                if(publicPost.matches(src.link))report("实习僧",src.city).apply{put("updated",i("updated")+1)}
                if(differs)errors.add(previous.company+" · 薪资或出勤需复查")
                checked++
            }
        }
        var count=0
        val observed=mutableSetOf<String>()
        for(row in found){
            val j=Job(row)
            if(j.city !in scopeCities)continue
            val channel=channels.firstOrNull{it.s("city")==j.city&&it.s("name")==j.source}
            if(Markets.board(j.url)>=0){
                if(!observed.add(j.url))continue
                val prior=existing.firstOrNull{canonical(it.s("url"))==j.url}
                if(prior!=null){
                    if(prior.s("city")!=j.city||prior.s("contact").isNotBlank()||row.s("state")=="待核实")continue
                    val previous=Job(prior)
                    val different=previous.days*j.days>0&&previous.days!=j.days||previous.pay.last>0&&j.pay.last>0&&(previous.pay!=j.pay||previous.daily!=j.daily)
                    if(j.closed)prior.put("state","下线")
                    if(!different&&prior.s("state")=="待核实"&&"企业列表" in prior.s("checkedNote")){
                        row.keys().forEach{field->if(field !in listOf("id","first","otherUrls"))prior.put(field,row.get(field))}
                    }
                    prior.put("checked",now).put("health",if(different)"需复查" else "已核对")
                        .put("checkedNote",if(different)"薪资或出勤信息有变化，请查看原文。" else row.s("checkedNote"))
                    checked++;channel?.apply {put("updated",i("updated")+1)}
                    continue
                }
            }
            val duplicate=existing.any{old->
                val prior=Job(old)
                Integration.sameListing(prior,j)||
                    canonical(prior.url)==canonical(j.url) && (publicPost.matches(j.url)||labPage.matches(j.url)||
                    (prior.company==j.company&&prior.internship&&j.role=="实习生"))
            }
            if(!duplicate&&existing.size<2500){data.arr("jobs").put(row);existing.add(row);count++;channel?.apply{put("added",i("added")+1)}}
        }
        val run=obj("time" to now,"source" to if(background)"手机后台更新" else if(opening)"打开时更新" else "公开招聘快查",
            "kind" to if(opening)win.kind else "手动","rid" to tag,"channels" to channels,"ok" to ok,
            "urls" to total.get(),"updated" to checked,"added" to count,"errors" to errors.distinct().take(29),"cities" to scopeCities,
            "note" to "检索 "+words.joinToString("、")+"。核对智联、实习僧、前程无忧、BOSS 和可访问的企业页面。仅有列表的岗位需核实。")
        data.put("runs",JSONArray((listOf(run)+data.objects("runs").filterNot { it.s("rid")==tag }).take(180))).put("rev",data.i("rev")+1)
        validateSnapshot(data)
    }
}

@Composable internal fun QuickFinder(){
    val w=W
    val d=D
    var slot by rememberSaveable {mutableIntStateOf(0)}
    val context=LocalContext.current
    var area by rememberSaveable {mutableIntStateOf(cities.indexOf(d.plan.citiesEnabled.first()).coerceAtLeast(0))}
    var term by rememberSaveable {mutableStateOf("")}
    var result by rememberSaveable{mutableStateOf("")}
    val latest=d.raw.objects("runs").firstOrNull {if(result.isEmpty())it.has("channels") else it.s("rid")==result}
    Panel{
        T("一键找岗",19,C.ink,Bold)
        V(13)
        Segments(listOf("实验","生物","检测","运营"),slot,Modifier.fillMaxWidth()){slot=it;result=""}
        V(12)
        Info("查找"+JobSearch.groups[slot].joinToString("、")+"岗位，检查四个平台和企业官网。相同条件 10 分钟内复用，遇到验证自动停止。")
        V(12)
        Action(if(w.searching)"正在核对招聘页…" else "查找新岗位",Modifier.fillMaxWidth(),
            icon=R.drawable.ic_search,enabled=!w.busy&&!w.searching&&(!w.cloud||w.paired)){
            w.discover(slot,{tag->result=tag})
        }
        if(!w.cloud){V(8);Info("本机查询仅发送城市和关键词，结果保存在此设备。")}
        else if(!w.paired)Link("重新连接私人空间",true){w.startLogin(w.site)}
        if(latest!=null){
            V(12)
            T(runLine(latest),15,C.ink,Med)
            Info(stamp(latest.optLong("time"))+" · "+latest.i("urls")+" 个来源")
            Row(horizontalArrangement=Arrangement.spacedBy(24.dp)){
                Link("查看记录",true){w.goto("source")}
                Link("打开岗位库",true){w.tab(1)}
            }
        }
    }
    V(19)
    Header("打开招聘平台")
    Panel {
        Segments(cities,area){area=it}
        V(10)
        Field("关键词",term,{term=it},hint=Markets.terms[slot],limit=35)
        V(6)
        Info("会打开你选择的原站。登录后可分享职位到「求职」，也可以复制招聘内容。")
    }
    V(10)
    Column(Modifier.fillMaxWidth().panel){
        Markets.names.forEachIndexed { ix,name->
            val report=latest?.objects("channels")?.find{it.s("city")==cities[area]&&it.s("name")==name}
            NavRow(name,cities[area]+" · "+(report?.s("status")?:"未检索"),icon=R.drawable.ic_externallink,
                value=if(report!=null&&report.i("added")>0)"新增 "+report.i("added") else "打开"){
                w.link(context,Markets.search(ix,cities[area],term.ifBlank{Markets.terms[slot]}))
            }
        }
        NavRow("粘贴职位","读取详情或识别文字",icon=R.drawable.ic_plus,last=true){w.goto("add")}
    }
}
