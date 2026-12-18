package dev.career.desk

import java.net.URLEncoder
import kotlin.math.roundToInt
import org.json.JSONArray

internal object Markets {
    val names=listOf("智联招聘","前程无忧","BOSS直聘")
    val terms=listOf("生物实验","动物实验","检测实习生","生物实习生")
    private val codes=listOf(
        listOf("538","020000","101020100"),listOf("697","130800","101240700"),
        listOf("763","030200","101280100"),listOf("765","040000","101280600"))
    private val seeds=listOf(
        listOf("CCL1347051750J40890668011","CC000518670J40755684506"),
        listOf("CC190164120J40108918504","CC190164120J41028125104"),
        listOf("CC245784810J40419506508","CC855482070J40737213810"),
        listOf("CC240000210J40835674116","CC240000210J40858870016"))
    private val hubs=listOf(listOf("5a026f5cf5e249009f55f7eb9f3f3045","ead60080b8e543a6b96d0b74fb812502"),listOf("",""),listOf("6d7327bf7d454c6ea04932f8980fee3d","a06158b11b76454e9909fa7ef8d36c98"),listOf("2b26ce14380a4e90a89fb08f35e86094","1f4a09a072e945b1a623f0a84371dd1a"))
    fun index(city:String,slot:Int)=hubs[cities.indexOf(city)][slot%2].let{if(it.isEmpty())"" else "https://www.zhaopin.com/zhaopin/"+it+"/"}
    private val firms=listOf("37/36544/36543284","","38/37922/37921042","39/38245/38244499")
    private val patterns=listOf(
        Regex("""https://www\.zhaopin\.com/jobdetail/CC[A-Za-z0-9]{8,52}\.htm"""),
        Regex("""https://jobs\.51job\.com/[a-z0-9-]{1,48}/\d{6,12}\.html"""),
        Regex("""https://www\.zhipin\.com/job_detail/[a-zA-Z0-9_~-]{10,70}\.html"""))
    fun board(url:String)=patterns.indexOfFirst { it.matches(url) }
    fun cleanLink(value:String):String {
        val normalized=value.take(16000).replace("https://m.zhipin.com/job_detail/","https://www.zhipin.com/job_detail/")
        val link=Regex("""https://[a-zA-Z0-9._~/-]{8,170}""").findAll(normalized).map{it.value}.firstOrNull{board(it)>=0}
        return link.orEmpty()
    }
    fun search(platform:Int,city:String,query:String):String {
        val (z,f,b)=codes[cities.indexOf(city).coerceAtLeast(0)]
        val q=URLEncoder.encode(query.trim().take(35).ifEmpty{terms.first()},"UTF-8").replace("+","%20")
        return when(platform){
            0->"https://www.zhaopin.com/jobs/?jl=$z&pageMode=search&kw=$q"
            1->"https://we.51job.com/pc/search?jobArea=$f&keyword=$q"
            else->"https://www.zhipin.com/web/geek/job?query=$q&city=$b"
        }
    }
    fun catalog(k:Int,city:String,slot:Int):String {
        val i=cities.indexOf(city)
        if(k==0)return "https://www.zhaopin.com/jobdetail/"+seeds[i][slot%2]+".htm"
        if(k==1&&firms[i].isNotEmpty())return "https://companyadc.51job.com/companyads/ads/"+firms[i]+"/index.htm"
        return search(k,city,terms[slot%4])
    }
    private val known by lazy {cities.flatMap {c-> names.indices.flatMap{k->terms.indices.flatMap{listOf(catalog(k,c,it),index(c,it))}.filter{it.isNotEmpty()}} }.toSet()}
    fun allowed(url:String) = board(url)>=0 || url in known
    fun gate(text:String)=Regex("^(请稍候|安全验证|访问验证|登录|滑动验证|Security Verification)|请进行验证|请完成验证|请滑动|频率限制|访问过于频繁|账号异常").containsMatchIn(text.trim().take(300))
    private val useful=Regex("实验|生物|药理|临床前|微生物|免疫学|质控|质量|QC|QA|检测|药物|科研助理|细胞|药学|化验|试剂",RegexOption.IGNORE_CASE)
    private val reject=Regex("主任|科学家|首席|讲师|资深|硕士或博士|[限仅]硕士|助教|学科|物理老师|算法工程师|汽车|计算机|建材|土建|锂电|土木|电力|混凝土|招聘顾问|外贸|房地产|建筑|物业|高级|主管|总监|保安|经理|人事|销售|首饰|煤矿|服装")
    private val anchors=Regex("""<a\b[^>]{0,580}?\shref=["'](https://[^"'\s]{12,260})["'][^>]{0,500}>([\s\S]{1,550}?)</a>""",RegexOption.IGNORE_CASE)
    data class Lead(val title:String,val link:String)
    fun list(html:String,k:Int,city:String):List<Lead> {
        val out=mutableListOf<Lead>()
        for(m in anchors.findAll(html.take(680000))){
            val u=m.groupValues[1].substringBefore('?').substringBefore('#')
            if(board(u)!=k || out.any { it.link==u })continue
            val name=JobSearch.plain(m.groupValues[2])
            if(name.length !in 1..80||!useful.containsMatchIn(name)||reject.containsMatchIn(name))continue
            if(k==1 && Regex("""[\[(（]\s*([^\])）]{1,42})[\])）]""").find(html.substring(m.range.last+1,minOf(html.length,m.range.last+95)))?.value?.contains(city)!=true)continue
            out.add(Lead(name,u));if(out.size>=32)break
        }
        return out.sortedByDescending {Regex("实习|应届|校招|2027").containsMatchIn(it.title)}
    }
    fun lead(title:String,org:String,city:String,url:String,now:Long):Obj? {
        val row=JobSearch.item(org,title,city,"","实习" in title,url,now)?:return null
        return row.put("source","招聘平台").put("via",names[board(url)]).put("state","待核实").put("health","需复查")
            .put("checkedNote","仅见企业列表中的岗位与城市，详情和时效待确认。")
    }
    // Local preview only. A shared message cannot select a recipient, save, fetch or apply by itself.
    fun preview(raw:String):Obj {
        val link=cleanLink(raw)
        val clean=raw.take(8000).replace(Regex("""https?://\S+|[\w.-]+@[\w.-]+\.\w+|(?<!\d)1[3-9]\d{9}(?!\d)""")," ").trim()
        val parts=clean.split(Regex("""[\r\n|｜]+""")).map{it.trim()}.filter{it.isNotBlank()}
        fun field(key:String)=Regex("(?:"+key+""")\s*[:：]\s*([^\r\n|｜]{1,72})""").find(clean)?.groupValues?.get(1)?.trim().orEmpty()
        val employer=field("用人单位|公司名称|公司|企业").ifEmpty{
            parts.firstOrNull{it.length in 3..72&&Regex("公司|研究院|研究所|实验室|检测中心|医院").containsMatchIn(it)&&!it.contains("招聘")}.orEmpty()
        }
        val role=field("职位名称|岗位名称|岗位|职位").ifEmpty{
            Regex("""[【「](.{2,65}?)(?:招聘)?[】」]""").find(clean)?.groupValues?.get(1)
                ?:parts.firstOrNull{it!=employer&&it.length in 2..55&&useful.containsMatchIn(it)&&'：' !in it}?.split(Regex("""\s{1,8}\d"""))?.first().orEmpty()
        }
        val location=Regex("上海|赣州|广州|深圳").find(clean)?.value.orEmpty()
        val day=Regex("""(\d{2,4})(?:\s*[-~～至]\s*(\d{2,4}))?\s*元?\s*[/／]天""").find(clean)
        val month=Regex("""(\d{1,5})\s*[kK千]?\s*[-~～至]\s*(\d{1,5})\s*([Kk千]|元/月|元)""").find(clean)
        val pay=(day?:month)?.groupValues
        val mult=if(day==null&&pay?.getOrNull(3) in listOf("K","k","千"))1000 else 1
        val low=(pay?.getOrNull(1)?.toIntOrNull()?:0)*mult
        val high=(pay?.getOrNull(2)?.toIntOrNull()?.times(mult)?:low)
        val valid=low in 1..high&&high<=if(day==null)100000 else 3000
        val days=maxOf(numbers(clean,"""([1-7])\s*天\s*[/／]\s*周"""),numbers(clean,"""每周.{0,5}?([1-7])\s*天"""))
        val months=numbers(clean,"""(\d{1,2})\s*个月""").coerceIn(0,36)
        val dir=when{
            Regex("动物|临床前|药效|毒理").containsMatchIn(role)->"动物实验"
            Regex("检测|检验|质量|QC|QA",RegexOption.IGNORE_CASE).containsMatchIn(role)->"质量检测"
            Regex("技术支持|仪器").containsMatchIn(role)->"技术支持"
            Regex("运营|项目|数据|文档").containsMatchIn(role)->"项目运营"
            else->"生物实验"
        }
        return obj("role" to role,"company" to employer,"url" to link,"city" to location,
            "type" to if("实习" in clean||day!=null||days>0)"实习" else "正式","track" to dir,
            "days" to days,"months" to months,"unit" to if(day!=null)"天" else "月",
            "pay" to if(valid) listOf(low,high) else listOf(0,0),
            "summary" to clean.split(Regex("任职要求|岗位要求|职位要求"),limit=2).first().singleLine(500),
            "requires" to clean.split(Regex("任职要求|岗位要求|职位要求"),limit=2).getOrNull(1).orEmpty().trim('：',':',' ').singleLine(500))
    }
    private fun numbers(text:String,re:String):Int=Regex(re).find(text)?.groupValues?.get(1)?.toIntOrNull()?:0
    fun parse(html:String,url:String,city:String?=null,now:Long=System.currentTimeMillis()):Obj? {
        val k=board(url)
        if(k<0||html.isBlank())return null
        val s=JobSearch.plain(html).take(24000)
        if(gate(s))return null
        val t=Regex(when(k){
            0->"""^(.{1,82}?)招聘_(.{1,72}?)招聘\s*[-–]\s*智联招聘"""
            1->"""^(.{1,82}?)招聘\s*\|\s*([^|]{1,40})\|\s*([^|]{1,44})\|\s*([^|]{1,72})\|\s*前程无忧"""
            else->"""^[「【](.{1,82}?)招聘[」】][-— ]*(.{1,70}?)\s*[-_]\s*BOSS直聘"""
        }).find(s)?:return null
        val role=t.groupValues[1].trim();val org=t.groupValues[if(k==1)4 else 2].trim()
        val head=s.split(Regex("职位描述|岗位职责|工作职责|职位信息|任职要求"),limit=2)[0].take(950)
        val loc=when(k){
            0->head.substringAfterLast("举报").split(Regex("立即投递|查看更多相似|实习职位特点|暂无内容|发起沟通"),limit=2)[0]
            1->t.groupValues[2]+" "+t.groupValues[3]+" "+head.drop(t.value.length).take(450)
            else->head.drop(t.value.length).take(420)
        }
        val place=Regex("上海|赣州|广州|深圳").find(loc)?.value?:return null
        if(city!=null&&city!=place||reject.containsMatchIn(role))return null
        val closed=Regex("职位已下线|职位已下架|职位已停止招聘|职位已关闭|职位已过期").containsMatchIn(s.take(500))
        val desc=s.split(Regex("职位描述|职位信息|工作职责|岗位职责"),limit=2).getOrNull(1)?.split(Regex("登录查看完整内容|工作地点|公司简介|职位推荐|职能类别|工作地址|公司介绍"),limit=2)?.first()?.take(5100).orEmpty()
        if(!closed&&desc.length<16)return null
        val intern="实习" in role.replace("研究实习员","")+loc||Regex("总实习月数|实习岗位|实习时长").containsMatchIn(s.take(900))
        val row=JobSearch.item(org,role,place,"$loc $desc",intern,url,now)?:return null
        val education=Regex("学历不限|不限学历|大专|本科|硕士|博士").find(loc)?.value?:row.s("degree","待核实")
        val degree=if("不限" in education)"不限" else education
        val months=numbers(head+" "+desc,"""(\d{1,2})\s*个月""").takeIf {intern&&it<=36}?:0
        val days=if(intern)maxOf(numbers(head,"""([1-7])\s*天\s*[/／]\s*周"""),numbers(head+" "+desc,"""(?:每周|周实习天数)[^\d]{0,8}([1-7])\s*天""")) else 0
        val eachDay=Regex("""(\d{2,4})(?:\s*[-~～至]\s*(\d{2,4}))?\s*元?\s*[/／]天""").find(loc)?.groupValues
        val monthly=Regex("""(\d{1,5}(?:\.\d+)?)\s*([万千kK]?)\s*[-~～至]\s*(\d{1,5}(?:\.\d+)?)\s*([万千kK]|元)""").find(loc)?.groupValues
        val explicit=numbers(desc,"""(?:本科|实习(?:薪资|工资|补贴)|月薪|补贴)[：:为（( ]{0,6}(\d{3,5})\s*元?\s*[/／]月""")
        val stipend=numbers(desc,"""(?:补贴|日薪)[：:为 ]{0,4}(\d{2,3})\s*元?\s*/天""")
        val day=eachDay!=null||explicit==0&&stipend>0
        fun scale(v:String)=if(v=="万")10000 else if(v=="元")1 else 1000
        val pay=when {
            eachDay!=null->listOf(eachDay[1].toInt(),eachDay[2].ifBlank{eachDay[1]}.toInt())
            explicit>0->listOf(explicit,explicit)
            stipend>0->listOf(stipend,stipend)
            monthly!=null->listOf((monthly[1].toDouble()*scale(monthly[2].ifBlank {monthly[4]})).roundToInt(),(monthly[3].toDouble()*scale(monthly[4])).roundToInt())
            else->listOf(0,0)
        }.takeIf{it[0]<=it[1]&&it[1]<=(if(day)3000 else 100000)}?:listOf(0,0)
        val stay=if(intern)desc.replace(Regex("转正后[^。；]{0,30}"),"") else desc
        val room=when {
            Regex("自理住宿|住宿自理|不包住|不提供住宿").containsMatchIn(stay)->"自理"
            Regex("免费住宿|住宿免费|包住|提供免费宿舍").containsMatchIn(stay)->"免费"
            Regex("提供住宿|有宿舍|提供宿舍").containsMatchIn(stay)->"提供"
            else->"未知"
        }
        val credit=if("餐卡" in desc||"饭卡" in desc)numbers(desc,"""餐补\s*([0-9]{2,4})\s*元?/月""") else 0
        val questions=row.items("questions").toMutableList()
        if(Regex("轮班|倒班|两班倒|夜班").containsMatchIn(desc)&&!Regex("无夜班|无需倒班").containsMatchIn(desc))questions.add("需要轮班，请确认夜班频率和连续时长。")
        if(Regex("尽快到岗|天内到岗").containsMatchIn(desc))questions.add("需核实是否接受计划入职时间。")
        if(room=="提供")questions.add("宿舍是否收费，水电如何结算？")
        val required=numbers(desc,"""([1-9])\s*年(?:及)?以上[^。；，]{0,18}(?:工作|岗位|行业)经验""")
        val years=maxOf(row.i("years"),required,numbers(loc,"""([1-9])(?:[-~至][1-9])?年(?:经验|以上|\s|$)"""))
        val skills=row.items("skills").toMutableList()
        listOf("PCR","ELISA","HPLC","GMP","Excel","SOP").filter{desc.contains(it,true)&&skills.none{s->it in s}}.forEach{skills.add(it)}
        return row.put("source","招聘平台").put("via",names[k]).put("state",if(closed)"下线" else "在列")
            .put("degree",degree).put("room",room).put("mealCredit",credit).put("skills",JSONArray(skills.take(18)))
            .put("days",days).put("months",months).put("unit",if(day)"天" else "月").put("pay",JSONArray(pay))
            .put("district",Regex("""(?:上海|赣州|广州|深圳)市?[·\s-]*([\u4e00-\u9fa5]{1,8}[区县])""").find(loc)?.groupValues?.get(1).orEmpty())
            .put("perks",listOfNotNull(if(credit>0)"餐卡每月 "+credit+" 元" else null, if("工作餐" in desc)"有工作餐" else null).joinToString(" · "))
            .put("transfer",when{Regex("不承诺转正|不转正").containsMatchIn(desc)->"不承诺";Regex("可转正|转正机会").containsMatchIn(s.take(2700))->"有机会";else->"未说明"})
            .put("requires",degree+" · "+(if(row.s("major")=="相近")"生物相关" else "专业范围待确认")+(if(years>0)" · 经验 "+years+" 年起" else ""))
            .put("years",years).put("questions",JSONArray(questions))
    }
}
internal data class Period(val key:String,val kind:String,val slot:Int,val mask:String)
internal fun periodOf(time:Long,scope:List<String>):Period {
    val p=time/43200000L
    val mask=cities.joinToString(""){if(it in scope)"1" else "0"}
    return Period("open-$p-$mask",if(p%2L==0L)"晨报" else "晚报",(p%4).toInt(),mask)
}
internal fun due(d:Desk,time:Long=System.currentTimeMillis()):Boolean {
    val scope=d.plan.citiesEnabled
    val key=periodOf(time,scope).key
    return d.raw.objects("runs").none { it.s("rid")==key || it.s("rid").startsWith("public-")&&it.optLong("time")>=time-600000&&it.items("cities").toSet()==scope.toSet() }
}
internal fun runLine(run:Obj?):String {
    if(run==null)return "打开简报"
    if(run.i("ok",1)==0)return "未能更新 · 保留上次结果"
    val partial=run.objects("channels").filter{it.s("status") in listOf("需打开","访问失败")}.map{it.s("name")}.distinct().size
    return "新增 "+run.i("added")+" · 复核 "+run.i("updated")+(if(partial>0)" · "+partial+" 个平台待查" else if(run.arr("errors").length()>0)" · 部分待查" else "")
}
