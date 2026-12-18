package dev.career.desk

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.*

internal typealias Obj = JSONObject
internal fun obj(vararg pairs: Pair<String, Any?>): Obj = Obj().apply {
    pairs.forEach { (key, value) -> put(key, if (value is Collection<*>) JSONArray(value) else value) }
}
internal fun Obj.cloneJson() = Obj(toString())
internal fun Obj.s(name: String, default: String = ""): String =
    if (isNull(name)) default else optString(name, default)
internal fun Obj.i(name: String, default: Int = 0) = optInt(name, default)
internal fun Obj.flag(name: String, default: Boolean = false) = optBoolean(name, default)
internal fun Obj.o(name: String) = optJSONObject(name) ?: Obj()
internal fun Obj.arr(name: String) = optJSONArray(name) ?: JSONArray()
internal fun Obj.objects(name: String) = arr(name).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
internal fun Obj.items(name: String) = arr(name).let { a -> (0 until a.length()).map { a.optString(it) } }
internal fun Obj.range(name: String): IntRange = arr(name).let { it.optInt(0)..it.optInt(1) }
internal fun IntRange.pretty() = if (first == last) "$first" else "$first～$last"
internal fun IntRange.scale(scale: Int, plus: Int = 0) = first * scale + plus..last * scale + plus
internal operator fun IntRange.plus(x: IntRange) = first + x.first..last + x.last
internal operator fun IntRange.minus(x: IntRange) = first - x.last..last - x.first
internal val cities = listOf("上海", "赣州", "广州", "深圳")
internal val tracks = listOf("动物实验", "生物实验", "质量检测", "技术支持", "项目运营")
internal val levels = listOf("独立完成", "带教下完成", "协助或观摩", "练习经历", "课程接触", "尚待学习")
internal val stages = listOf("待处理","待投递","已投递","已沟通","面试","录用","未通过","已放弃")
internal val zone: ZoneId = ZoneId.of("Asia/Shanghai")
internal fun moment(ms: Long = System.currentTimeMillis()): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(zone)
internal fun stamp(ms: Long) = if (ms <= 0L) "待核实" else moment(ms).format(DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA))
internal fun dateOf(v: String) = runCatching { LocalDate.parse(v) }.getOrNull()
internal fun hostSafe(url: String): Boolean = runCatching {
    val parsed = java.net.URI(url)
    val h = parsed.host?.lowercase().orEmpty()
    parsed.scheme == "https" && parsed.rawUserInfo == null &&
        parsed.port in setOf(-1,443) && h.contains('.') && !h.endsWith(".local") &&
        h.matches(Regex("[a-z0-9.-]+\\.[a-z]{2,24}")) && url.length <= 1400
}.getOrDefault(false)

internal class Job(val raw: Obj) {
    val id = raw.s("id")
    val company = raw.s("company")
    val role = raw.s("role")
    val city = raw.s("city")
    val location = listOf(city,raw.s("district")).filter(String::isNotBlank).joinToString(" · ")
    val url = raw.s("url")
    val source = raw.s("via").ifBlank { raw.s("source","个人录入") }
    val track = raw.s("track")
    val internship = raw.s("type") == "实习"
    val skills = raw.items("skills").distinct()
    val pay = raw.range("pay")
    val mealCredit=if(raw.has("mealCredit"))raw.i("mealCredit").coerceIn(0,9999) else
        Regex("""每月餐卡\s*([0-9]{2,4})\s*元""").find(raw.s("perks"))?.groupValues?.get(1)?.toIntOrNull()?:0
    val daily = raw.s("unit") == "天"
    val quote = if (pay.last<=0) "薪资待确认" else pay.pretty()+" 元/"+if (daily) "天" else "月"
    val days = raw.i("days")
    val months = raw.i("months")
    val schedule = listOfNotNull(
        if (days>0) "每周 $days 天" else null,
        if (months>0) "$months 个月" else null,
        when(raw.s("transfer")) { "有机会" -> "有转正机会"; "不承诺" -> "不承诺转正";else -> null }
    ).joinToString(" · ").ifBlank { raw.s("type") }
    val contact = raw.s("contact").trim()
    val end = dateOf(raw.s("deadline"))
    val checked = raw.optLong("checked")
    val added = raw.optLong("first")
    val closed = raw.s("state") in listOf("下线","过期")
    fun expired(today: LocalDate) = closed || end?.isBefore(today)==true
    fun matches(query:String): Boolean {
        val fields = listOf(company,Integration.companyKey(company),role,location,source,track,
            raw.s("summary"),raw.s("requires"), raw.s("schedule"),raw.s("perks"),raw.s("type")) + skills
        return query.trim().split(Regex("\\s+")).all { word -> fields.any { it.contains(word,true) } }
    }
}
internal class Plan(val raw: Obj) {
    val days = raw.i("days",5)
    val workDays = raw.i("workdays",20)
    val daysToStudy = raw.i("studyDays",30)
    val hours = raw.optDouble("hours",2.0)
    val start = raw.s("start")
    val grad = raw.s("grad")
    val degree = raw.s("degree","本科")
    val name = raw.s("name")
    val major = raw.s("major")
    val salary = raw.range("salary")
    val citiesEnabled = raw.items("cities").ifEmpty { cities }
    val filters = raw.items("hide")
    val facts = raw.objects("facts")
    val edu = listOf(raw.s("school"),major,degree).filter { it.isNotBlank() }.joinToString(" · ")
    fun available(today: LocalDate): Int = runCatching {
        val first = maxOf(YearMonth.parse(start), YearMonth.from(today))
        first.until(YearMonth.parse(grad), ChronoUnit.MONTHS).toInt()+1
    }.getOrDefault(0)
    fun fact(s:String) = facts.find { it.s("title") == s }
    fun known(s: String) = fact(s)?.s("level") in levels.take(2) ||
        (s=="数据整理" && facts.any {
            it.s("title").endsWith("数据") && it.s("level")=="独立完成" &&
                it.s("text").let { note-> "导出" in note && ("核对" in note || "检查" in note) }
        })
}
internal class Budget(j:Job,p:Plan) {
    private val cost = p.raw.o("costs").o(j.city)
    val days = if (j.daily) min(p.workDays,if(j.days>0) j.days*4 else p.workDays) else 1
    val income = j.pay.scale(days,j.raw.i("subsidy"))
    val rent = if(j.raw.s("room") == "免费") 0..0 else cost.range("rent")
    private val credit=j.mealCredit
    val food = if(j.raw.flag("food")) 0..0 else cost.range("food").let {
        (it.first-credit).coerceAtLeast(0)..(it.last-credit).coerceAtLeast(0)
    }
    val travel = cost.range("travel")
    val total = rent+food+travel
    val balance = income-total
    val known = j.pay.last>0
    val caption = when {
        !known -> "收入待确认"
        balance.first>=0 -> "预算可覆盖"
        balance.last<0 -> "预计有缺口"
        else -> "取决于食宿"
    }
    val detail = when {
        !known -> "薪资待核实"
        balance.first>=0 -> "每月可余 "+balance.pretty()+" 元"
        balance.last<0 -> "每月缺口 "+(-balance.last..-balance.first).pretty()+" 元"
        else -> "每月结余 "+balance.pretty()+" 元"
    }
}
internal enum class Advice(val text:String) {
    APPLY("建议投递"), LEARN("建议补技能"), CHECK("需要核实"), SKIP("建议跳过")
}
private fun feedbackDelta(row:Obj?):Int = when {
    row==null -> 0
    row.flag("hidden") -> -1
    row.s("stage")=="面试" || row.s("stage")=="录用" -> 3
    row.flag("star") || row.optLong("sentAt")>0 -> 1
    else -> 0
}

internal class Match(
    val j:Job, val r:Obj, val plan:Plan, val study:Obj, val guides:Obj, val time:ZonedDateTime, relatedFeedback:Int
) {
    val isStarred = r.flag("star")
    val hidden = r.flag("hidden")
    val stage = r.s("stage","待处理")
    val submitted = r.optLong("sentAt")>0
    val batch = r.s("batch")
    val history = r.objects("events")
    val pending = history.filter { !it.flag("handled") && it.s("kind") in listOf("初步筛选","实质沟通","面试邀请","录用意向","暂不明确") }
    val fresh = moment(j.added).toLocalDate()==time.toLocalDate()
    val finance = Budget(j,plan)
    val past = j.expired(time.toLocalDate())
    val urgent = !past && j.end?.plusDays(1)?.atStartOfDay(zone)?.let { !it.isAfter(time.plusHours(48)) }==true
    val daysLeft = j.end?.let { ChronoUnit.DAYS.between(time.toLocalDate(),it).toInt() }
    val stale = j.checked==0L || moment(j.checked).isBefore(time.minusDays(7))
    val usefulHours = (min(plan.daysToStudy,daysLeft?.coerceAtLeast(0) ?: plan.daysToStudy)*plan.hours).toInt()
    val have = j.skills.filter { plan.known(it) || (study.o(it).flag("passed") && !guides.o(it).flag("lab")) }
    val missing = j.skills.filterNot { it in have }
    val supervised = missing.filter { val s=guides.o(it); s.flag("lab") || s.i("hours")<1 }
    val shortSkills = missing-supervised.toSet()
    // Empty evidence is common before sign-in. It says nothing about ability.
    val awaitingProfile = plan.facts.isEmpty() && missing.isNotEmpty()
    val prep = shortSkills.sumOf { guides.o(it).i("hours") }
    val blocks = j.raw.items("barriers").toMutableList()
    val questions = j.raw.items("questions").toMutableList()
    val reasons = mutableListOf<String>()
    val advice:Advice
    val score:Int
    val eligible get() = !hidden && advice!=Advice.SKIP && stage=="待处理" && batch.isBlank()
    val contactReady get() = !stale && !hidden && !submitted && batch.isBlank() && advice!=Advice.SKIP &&
        j.raw.s("health")=="已核对" && j.raw.s("source") in listOf("企业官网","高校就业网","科研院所","政府网站") &&
        j.contact.matches(Regex("^[^<>\\s@,;]+@[^<>\\s@,;]+\\.[a-zA-Z]{2,}$"))

    init {
        val v = j.raw
        val window = plan.available(time.toLocalDate())
        val older = dateOf(v.s("published"))?.isBefore(time.toLocalDate().minusDays(180))==true
        if(past) blocks.add(0,if (v.s("state")=="下线") "招聘详情已下线" else "投递已截止")
        if(j.city !in plan.citiesEnabled) blocks.add("不在目标城市内")
        v.items("flags").filter { it in plan.filters }.forEach { blocks.add("已排除"+it) }
        if(v.flag("cet") && plan.raw.s("english")=="尚未确认通过") blocks.add("职位要求英语四级，档案尚未确认通过")
        if(v.i("years")>0) blocks.add("需要 "+v.i("years")+" 年工作经验")
        val cohorts=v.items("cohorts")
        if(cohorts.isNotEmpty() && plan.grad.take(4) !in cohorts)blocks.add("招聘届别为 "+cohorts.joinToString("、")+" 届")
        if(v.s("major")=="不符合") blocks.add("专业不在要求范围内")
        val degrees = listOf("大专","本科","硕士","博士")
        if(degrees.indexOf(v.s("degree"))>degrees.indexOf(plan.degree)) blocks.add("学历门槛为"+v.s("degree"))
        if(j.internship) {
            if(j.days>plan.days && !v.flag("flexible")) blocks.add("每周出勤超过可用天数")
            if(j.months>window && !v.flag("flexible") || window<=0) blocks.add("实习周期超过毕业前的可用时间")
            if(j.months==window) questions.add("实习覆盖全部可用月份，需确认答辩和返校安排。")
            if(j.days in 1..plan.days && j.months in 1 until window) reasons.add("每周可到岗 "+j.days+" 天，毕业前能完成 "+j.months+" 个月的实习。")
        } else if (j.pay.first>=plan.salary.first && j.pay.first>0) reasons.add("薪资下限达到你的月薪参考值。")
        if(v.s("major")=="匹配" && plan.major.isNotBlank()) reasons.add("专业和学历与招聘要求相关。")
        if(v.s("major")=="待确认") questions.add("招聘方是否接受当前专业？")
        if(v.s("major")=="相近") questions.add("招聘方向相近，请确认是否接受"+plan.major.ifBlank { "当前" }+"专业。")
        if(have.isNotEmpty()) reasons.add("可以用"+have.take(3).joinToString("、")+"经历说明相关能力。")
        if(stale || v.s("health")!="已核对") questions.add(0,if(v.s("health")=="连接失败")"核验失败，请查看原文。" else "请重新核实原文和招聘状态。")
        if(older) questions.add("发布时间较早，先确认本期名额。")
        if(!finance.known) questions.add("薪资和补贴待确认。")
        if(v.s("room")=="未知" && questions.none { it.contains("宿") }) questions.add("需确认住宿和通勤。")
        val uncertain = v.s("source")=="转载线索" || v.s("state")=="待核实" || v.s("degree")=="待核实" ||
            v.s("health")!="已核对" || stale || v.s("major")!="匹配" || older ||
            (j.internship && (j.days==0 || j.months==0 || j.months>=window || !finance.known)) ||
            v.flag("flexible") || questions.any { Regex("冲突|概览|先确认|尽快|先核实|英文工作").containsMatchIn(it) }
        advice = when {
            blocks.isNotEmpty() -> Advice.SKIP
            uncertain || awaitingProfile -> Advice.CHECK
            prep in 1..usefulHours -> Advice.LEARN
            prep>usefulHours || (have.isEmpty() && supervised.isNotEmpty()) -> Advice.CHECK
            else -> Advice.APPLY
        }
        var points = if(j.internship) 35 else 0
        points += listOf(32,23,24,14,6).getOrElse(tracks.indexOf(j.track)) { 0 }
        points += min(18,have.size*6)
        points += when(v.s("source")){ "企业官网","科研院所"->9; "转载线索"->-9; else->4 }
        if(v.s("major")=="匹配") points+=8
        if(finance.known) points+=when { finance.balance.first>=0->10;finance.balance.last<0->-6;else->0 }
        points+= when(v.s("room")){"免费"->7; "提供"->5; else->0}
        if(v.s("transfer")=="有机会") points+=5
        if(!j.internship && (Integration.payBand(j.pay.first,j.pay.last,plan.salary)?:0)>=85) points+=8
        if(daysLeft!=null && daysLeft<=2) points+=4
        points-= when(advice){Advice.SKIP->1000; Advice.CHECK->16; Advice.LEARN->5; else->0}
        if(older) points-=13
        if(isStarred) points+=15
        when(plan.raw.s("priority")){
            "正式优先" -> points+=if(j.internship)-35 else 55
            "同等考虑" -> if(j.internship) points-=35
        }
        score=points+relatedFeedback.coerceIn(-6,6)
    }
}
internal class Desk(val raw:Obj, val guides:Obj, val now:ZonedDateTime=moment()) {
    val plan = Plan(raw.o("profile"))
    val records = raw.o("records")
    val jobs = raw.objects("jobs").map(::Job)
    // Each signal is counted once per track. Exclude the candidate itself
    // before applying the cap so favourites never count twice.
    private val useFeedback=plan.raw.flag("useFeedback",true)
    private val totals=if(useFeedback) jobs.groupingBy { it.track }.fold(0) { acc,job ->
        acc+feedbackDelta(records.optJSONObject(job.id))
    } else emptyMap()
    val rows = jobs.map { job ->
        val row=records.o(job.id)
        val others=if(useFeedback) totals.getValue(job.track)-feedbackDelta(row) else 0
        Match(job,row,plan,raw.o("learning"),guides,now,others)
    }
        .sortedWith(compareByDescending<Match> { it.score }.thenByDescending { it.j.added }.thenBy { it.j.id })
    val live = rows.filter { it.advice!=Advice.SKIP && !it.hidden }
    val todo = rows.filter { it.stage=="待投递" && !it.hidden }
    val sent = rows.filter { it.submitted }
    val inbox = sent.filter { it.pending.isNotEmpty() }
    fun row(id:String) = rows.find { it.j.id==id }
    fun picks(city:String="全部", limit:Int=5): List<Match> {
        val potential = live.filter { it.eligible && !it.j.raw.s("checkedNote").contains("仅见企业列表") && (city=="全部" || city==it.j.city) }
        return (potential.distinctBy { it.j.company }+potential).distinctBy { it.j.id }.take(limit)
    }
    fun skills():List<Skill> {
        val recent = live.filter { !it.j.raw.s("checkedNote").contains("仅见企业列表") && !moment(it.j.added).isBefore(now.minusDays(30)) }.distinctBy {
            listOf(it.j.company,it.j.role,it.j.city).joinToString("|") { part -> Integration.identity(part) }
        }
        return (recent.flatMap { it.j.skills }+raw.o("learning").keys().asSequence().toList()).distinct().map { name ->
            val jobs=recent.filter { name in it.j.skills }
            Skill(name,guides.o(name),raw.o("learning").o(name),plan,jobs)
        }.sortedWith(compareByDescending<Skill> { it.unlock }.thenBy { it.known }.thenByDescending { it.count })
    }
}
internal class Skill(val name:String,val guide:Obj,val learning:Obj,val plan:Plan,val rows:List<Match>) {
    val hours=guide.i("hours")
    val supervised=guide.flag("lab") || hours<=0
    val count=rows.size
    val passed=learning.flag("passed") && !supervised
    val known=plan.known(name)||passed
    val unlock=rows.count { it.advice==Advice.LEARN && it.missing==listOf(name) && hours<=it.usefulHours }
    val fits=!supervised && hours<=plan.daysToStudy*plan.hours
    val subtitle=when { passed -> "已通过自测";known->"有经历依据";supervised->"需带教或资质";!fits -> "超过当月预算"; else -> "$hours 小时 · 约 "+ceil(hours/plan.hours).toInt()+" 天" }
}
