package dev.career.desk

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONArray
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal fun Context.assetText(name:String) = assets.open(name).bufferedReader().use { it.readText() }
internal fun blankRecord() = obj("stage" to "待处理", "star" to false, "hidden" to false, "note" to "",
    "date" to "", "events" to JSONArray(), "version" to "", "thread" to "", "sentAt" to 0L,
    "batch" to "", "channel" to "")
internal fun hash(bytes:ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    .joinToString("") { "%02x".format(it.toInt() and 255) }
internal fun id() = UUID.randomUUID().toString()
internal fun String.singleLine(max:Int) = trim().replace(Regex("[\\r\\n]+")," ").take(max)

/** Atomic encrypted cache. No cross-device credentials belong here. */
internal interface FeedStore {
    fun load(slot:String):Obj?
    fun save(slot:String,data:Obj)
}

internal class Locker(context:Context, private val alias:String="job-desk-v1"):FeedStore {
    private val dir=context.noBackupFilesDir
    private val key:SecretKey by lazy {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias,null) as? SecretKey) ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }
    override fun load(slot:String):Obj? {
        val f=AtomicFile(File(dir,"desk-$slot"))
        if (!f.baseFile.exists() && !File(f.baseFile.path+".bak").exists()) return null
        val b=f.readFully()
        require(b.size in 30..(20*1024*1024) && b[0]==1.toByte())
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,b,1,12))
        cipher.updateAAD(slot.toByteArray())
        return Obj(String(cipher.doFinal(b,13,b.size-13),Charsets.UTF_8))
    }
    @Synchronized override fun save(slot:String,data:Obj) {
        val f=AtomicFile(File(dir,"desk-$slot"))
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        require(cipher.iv.size==12)
        cipher.updateAAD(slot.toByteArray())
        val payload=cipher.doFinal(data.toString().toByteArray())
        val out=f.startWrite()
        try { out.write(1);out.write(cipher.iv);out.write(payload);f.finishWrite(out) }
        catch(e:Throwable){ f.failWrite(out); throw e }
    }
    fun clear(slot:String)=AtomicFile(File(dir,"desk-$slot")).delete()
}

internal fun Context.newDesk(): Obj {
    val data=Obj(assetText("blank.json"))
    val source=runCatching { Obj(assetText("listings.json")) }.getOrNull()
    if(source!=null) {
        data.put("jobs",source.arr("jobs")).put("runs",source.arr("runs"))
        data.o("profile").put("major","生物科学")
    } else {
        val now=moment()
        data.o("profile").put("start",now.plusMonths(1).toLocalDate().toString().take(7))
            .put("grad",now.plusMonths(6).toLocalDate().toString().take(7))
    }
    return data.put("created",System.currentTimeMillis())
}

internal fun validateSnapshot(input:Obj):Obj {
    require(input.has("profile") && input.has("jobs") && input.has("records")) { "请选择求职助手导出的数据文件" }
    require(input.optJSONArray("jobs")!=null && input.optJSONObject("profile")!=null && input.optJSONObject("records")!=null)
    val jobs=input.objects("jobs")
    require(jobs.size==input.arr("jobs").length() && jobs.size<=2500) { "岗位数据不完整" }
    val ids=mutableSetOf<String>()
    jobs.forEach { j ->
        require(j.s("city") in cities && j.s("company").length in 1..90 && j.s("role").length in 1..100)
        require(j.s("id").matches(Regex("[a-zA-Z0-9_-]{1,90}")) && ids.add(j.s("id")))
        require(j.s("url").isEmpty() || hostSafe(j.s("url")))
        require(j.i("mealCredit") in 0..9999)
        require(j.i("days") in 0..7 && j.i("months") in 0..48)
        require(j.arr("pay").length()==2 && (0..1).all { j.arr("pay").optDouble(it) in 0.0..100000.0 } &&
            j.range("pay").last>=j.range("pay").first && j.i("subsidy") in 0..100000) { "请检查薪资和补贴" }
        require(j.s("deadline").isEmpty() || dateOf(j.s("deadline"))!=null) { "截止日期无效" }
        require(j.s("unit") in listOf("天","月") && j.s("type") in listOf("实习","正式"))
    }
    val profile=Plan(input.o("profile"))
    require(profile.days in 1..7 && profile.hours in 0.25..10.0 && profile.daysToStudy in 1..90 && profile.workDays in 1..31)
    require(profile.facts.size<=30 && profile.start.matches(Regex("\\d{4}-(0[1-9]|1[0-2])")) &&
        profile.grad.matches(Regex("\\d{4}-(0[1-9]|1[0-2])")) && profile.grad>=profile.start) { "请检查到岗和毕业月份" }
    require(input.o("records").keys().asSequence().all { it in ids })
    require((listOf(profile.salary)+cities.flatMap{c->listOf("rent","food","travel").map{k->profile.raw.o("costs").o(c).range(k)}})
        .all{it.first>=0 && it.last>=it.first && it.last<=100000}) { "生活成本或月薪区间无效" }
    return input
}

internal fun localJob(a:Obj):Obj {
    val v=a.cloneJson()
    val text=listOf(v.s("role"),v.s("requires"),v.s("summary")).joinToString("。")
    val filters=mutableListOf<String>()
    if(Regex("纯销售|销售代表|销售顾问|电话销售").containsMatchIn(text) &&
        !Regex("非销售|无销售|不做销售").containsMatchIn(text)) filters.add("纯销售")
    if(Regex("纯饲养|专职饲养").containsMatchIn(text)) filters.add("纯饲养")
    if(Regex("常年夜班|固定夜班|长期夜班").containsMatchIn(text) && !Regex("无需夜班|无夜班|无长期夜班").containsMatchIn(text)) filters.add("长期夜班")
    val skillNames=mapOf("Excel" to "excel|办公软件","SOP 文档" to "sop|规程","原始记录" to "记录|复核|核对",
        "质量检测" to "质控|检验|qc|qa", "GMP 基础" to "gmp", "数据整理" to "统计|整理数据|数据整理",
        "项目文档" to "归档|文件管理","动物操作" to "动物实验|实验动物", "实验基础" to "生物实验|检测|样品",
        "沟通协调" to "沟通|协调", "英文阅读" to "英语|英文", "仪器管理" to "仪器|台账")
    val skills=skillNames.filterValues { Regex(it,RegexOption.IGNORE_CASE).containsMatchIn(text) }.keys
    val degree = listOf("博士","硕士","本科","大专").firstOrNull {
        Regex("$it(及以上|学历|在读|应届|毕业)").containsMatchIn(text)
    } ?: v.s("degree","待核实")
    val yrs = Regex("([1-9])\\s*年(及)?以上.{0,6}经验").find(text)?.groupValues?.get(1)?.toInt() ?: 0
    val now=System.currentTimeMillis()
    val source=Markets.names.getOrNull(Markets.board(v.s("url")))
    return v.put("id","my-"+id()).put("source",if(source==null)"个人录入" else "招聘平台").put("via",source?:"个人录入").put("state","待核实")
        .put("first",now).put("checked",0).put("health","需复查").put("questions",JSONArray())
        .put("barriers",JSONArray()).put("skills",JSONArray(skills)).put("degree",degree)
        .put("major","待确认").put("flags",JSONArray(filters)).put("contact","").put("subject","")
        .put("room","未知").put("years",yrs).put("transfer","未说明")
}

internal fun updateLocal(d:Desk,a:Obj):Obj {
    val s=d.raw.cloneJson()
    val now=System.currentTimeMillis()
    val id=a.s("id")
    fun record(k:String) = s.o("records").optJSONObject(k) ?: blankRecord().also { s.o("records").put(k,it) }
    fun log(r:Obj,kind:String,text:String,reply:String="") {
        val event=obj("kind" to kind,"time" to now,"text" to text,"reply" to reply,"handled" to false,"msg" to "")
        r.put("events",JSONArray(listOf(event)+r.objects("events")))
    }
    when(a.s("op")) {
        "profile" -> {
            val p=a.o("value")
            require(p.objects("facts").all { it.s("level") in levels && it.s("title").isNotBlank() && it.s("text").isNotBlank() }) { "请检查经历中的内容和熟练程度" }
            require(p.objects("facts").map { it.s("title") }.distinct().size==p.objects("facts").size) { "请区分同名经历" }
            s.put("profile",p)
        }
        "import" -> {
            val job=localJob(a.o("job"))
            require(d.jobs.none { Integration.sameListing(it,Job(job)) || Markets.board(job.s("url"))>=0 && Markets.cleanLink(it.url)==job.s("url") }) { "已收录同一岗位，请直接搜索" }
            s.arr("jobs").put(job)
        }
        "learn" -> {
            val skill=d.skills().first { it.name==a.s("name") }
            if(a.flag("passed")) {
                require(!skill.supervised && a.i("answer",-1)==skill.guide.arr("quiz").optInt(2,-2)
                    && a.items("done").toSet()==skill.guide.items("tasks").indices.map{it.toString()}.toSet() && a.s("proof").trim().length>=6) { "请完成练习并核对自测结果" }
            }
            s.o("learning").put(skill.name,obj("done" to a.arr("done"),"proof" to a.s("proof"),"passed" to a.flag("passed"),"updated" to now))
        }
        "queue" -> a.items("ids").distinct().forEach { k ->
            require(d.row(k)?.eligible==true) { "岗位已处理、失效或不符合要求" }
            val r=record(k);r.put("stage","待投递");log(r,"待投递","已加入投递清单")
        }
        "request" -> {
            val items=s.objects("requests")
            if(items.none{it.s("prompt")==a.s("prompt") && it.s("state")=="待处理"})
                s.put("requests",JSONArray(listOf(a.cloneJson().put("id",dev.career.desk.id()).put("time",now).put("state","待处理"))+items))
        }
        "closeRequest" -> s.objects("requests").firstOrNull{it.s("id")==id}?.put("state","归档")
        else -> {
            val match=d.row(id) ?: error("岗位不存在")
            val r=record(id)
            when(a.s("op")) {
                "star" -> { r.put("star",a.flag("value"));if(a.flag("value")) r.put("hidden",false) }
                "hide" -> {
                    require(!match.submitted && match.batch.isBlank())
                    r.put("hidden",a.flag("value"))
                    if(a.flag("value")) r.put("star",false).put("stage","待处理")
                }
                "note" -> r.put("note",a.s("value").take(1600))
                "date" -> { require(match.submitted);r.put("date",a.s("date"));if(a.s("date").isNotBlank()){r.put("stage","面试");log(r,"面试",a.s("date").replace("T"," "))} }
                "stage" -> {
                    val stage=a.s("stage")
                    require(stage in stages && match.batch.isBlank())
                    if(!match.submitted && stage !in listOf("已放弃","待处理")) require(match.advice!=Advice.SKIP) { "该岗位已过期或不符合条件" }
                    if(stage in listOf("待投递","待处理")) require(!match.submitted)
                    if(stage !in listOf("待处理","待投递","已放弃") && !match.submitted) {
                        require(a.flag("ack")) { "请先确认已完成实际投递" }
                        r.put("sentAt",now).put("channel",a.s("channel")).put("version",a.s("version"))
                    }
                    if(stage!="面试") r.put("date","")
                    r.put("stage",stage).put("hidden",false);log(r,stage,a.s("channel"))
                }
                "reply" -> {
                    require(match.submitted) { "只跟踪已投岗位" }
                    log(r,a.s("kind"),a.s("summary"),a.s("reply"))
                    val next=when(a.s("kind")) {
                        "面试邀请" -> "面试"
                        "婉拒" -> "未通过"
                        "初步筛选","实质沟通","录用意向" -> if(match.stage=="已投递")"已沟通" else null
                        else -> null
                    }
                    next?.let { r.put("stage",it) }
                    if(a.s("date").isNotBlank()) r.put("date",a.s("date"))
                }
                "handled" -> r.objects("events").firstOrNull{ it.optLong("time")==a.optLong("key") }?.put("handled",a.flag("value"))
                "sourceSeen" -> s.objects("jobs").find { it.s("id")==id }?.let {
                    require(a.flag("confirmed"))
                    it.put("checked",now).put("health","已核对")
                    if(a.flag("down")) it.put("state","下线")
                }
                "follow" -> { require(match.submitted);log(r,"已跟进",a.s("value")) }
                else -> error("该操作需要连接私人空间")
            }
        }
    }
    return validateSnapshot(s.put("rev",s.i("rev")+1))
}
