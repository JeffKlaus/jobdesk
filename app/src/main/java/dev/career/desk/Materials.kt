package dev.career.desk

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

internal data class Draft(val id:String,val to:String,val subject:String,val body:String,val filename:String)
internal class Resume(private val a:Match) {
    private val p=a.plan
    private val raw=p.raw
    private val j=a.j
    private val year=p.grad.take(4)
    private val person=p.name.ifBlank { "候选人" }
    private val institution=raw.s("school")
    val timing=if(j.internship) {
        val month=p.start.takeLast(2).trimStart('0')
        "可从"+p.start.take(4)+"年"+month+"月起实习，每周可到岗"+p.days+"天，至毕业前。"
    } else "预计"+p.grad.take(4)+"年"+p.grad.takeLast(2).trimStart('0')+"月毕业。"
    val education=listOf(institution,raw.s("faculty"),p.major,p.degree).filter(String::isNotBlank).joinToString(" · ")
    private val priorities=when(j.track) {
        "动物实验"->listOf("数据整理","动物操作","原始记录","SOP 文档","操作练习")
        "质量检测"->listOf("SOP 文档","原始记录","数据整理","质量检测","实验基础","Excel")
        "项目运营"->listOf("沟通协调","数据整理","原始记录","Excel","SOP 文档")
        "技术支持"->listOf("仪器管理","SOP 文档","原始记录","数据整理","沟通协调")
        else->listOf("实验基础","数据整理","原始记录","SOP 文档","课程实验")
    }
    private val ordered=p.facts.filter { it.flag("include") && it.s("level") in levels.dropLast(1) && it.s("text").isNotBlank() }
        .sortedByDescending { f ->
            val title=f.s("title")
            val n=when {
                title.endsWith("数据") -> "数据整理"
                title.endsWith("操作") && f.s("level")=="练习经历" -> "操作练习"
                else -> title
            }
            (if(title in j.skills || n in j.skills) 20 else 0)+(if(n in priorities)12-priorities.indexOf(n) else 0)-levels.indexOf(f.s("level"))
        }
    private val skillNames=setOf("实验基础","课程实验","Excel")
    private val skills=ordered.filter{ it.s("title") in skillNames || it.s("level")=="课程接触" }.take(3)
    private val campus=ordered.firstOrNull{it.s("title")=="沟通协调" && it !in skills}
    private val work=ordered.filter{it !in skills && it!=campus && it.s("level")!="课程接触"}
        .take(if(j.track=="动物实验")5 else 4)
    val facts=work+skills+listOfNotNull(campus)
    private fun fmt(t:String) = t.replace("{姓名}",person).replace("{学校}",institution)
        .replace("{专业}",p.major).replace("{单位}",j.company).replace("{岗位}",j.role)
        .replace("{城市}",j.city).replace("{毕业年份}",year).singleLine(235)
    val subject=fmt(j.raw.s("subject").ifBlank { "应聘{岗位} - {姓名} - {学校}{专业} - {城市}" })
    val filename=fmt(j.raw.s("filename").ifBlank { "{姓名}_{单位}_{岗位}" })
        .replace(Regex("""[\\/:*?"<>|\r\n]"""),"-").replace(Regex("\\.pdf$",RegexOption.IGNORE_CASE),"").take(118)+".pdf"
    private val identity=listOf(institution,p.major+"专业",year+" 届"+p.degree+"生").joinToString("")
    private val greeting="您好！我是"+identity+person+"，想应聘贵公司的"+j.role+"岗位。"
    private val evidence=facts.filter { it.s("level") in levels.take(2) }.take(2).joinToString("") {
        val text=it.s("text").trim()
        (if(it.s("level")=="带教下完成" && !text.contains("带教"))"在带教指导下，" else "")+text+
            if(text.lastOrNull() in listOf('。','！','？')) "" else "。"
    }
    val talk=greeting+timing+(if(evidence.isBlank())"" else evidence.substringBefore("。")+"。")+
        if(j.raw.s("major")!="匹配")"请问这个岗位接受"+p.major+"专业的同学吗？" else "请问岗位还在招聘吗？方便的话，我可以发一份简历。"
    val body=listOf(j.company+"招聘老师，您好！","我是"+identity+person+"，希望应聘"+j.role+"岗位。"+timing,
        evidence,"随信附上我的简历。感谢您抽空阅读，期待有机会进一步交流。",
        listOf(person,raw.s("tel"),raw.s("mail")).filter(String::isNotBlank).joinToString("\n"))
        .filter(String::isNotBlank).joinToString("\n\n")
    val draft=Draft(j.id,j.contact,subject,body,filename)
    val interview=listOf(
        "你为什么选择这个岗位？" to ("结合"+j.track+"方向和实际工作内容说明兴趣。"+(a.reasons.firstOrNull()?:"从岗位要求中选一项，用真实经历说明。")),
        "你具体负责了什么？" to (facts.firstOrNull()?.let { "以「"+it.s("title")+"」为例，说明个人分工、记录和复核。经历等级为"+it.s("level")+"。" }
            ?:"选择有可核验记录的一项经历，讲清任务、分工和实际结果。"),
        "遇到暂时不会的工作怎么办？" to if(a.missing.isNotEmpty()) "优先解释"+a.missing.take(2).joinToString("、")+"的当前水平和学习计划，需带教的部分提前说明。" else "说明如何确认要求、核对记录和请求复核。",
        "想向招聘方了解什么？" to (a.questions.firstOrNull()?:"请问入职后的培训安排和考核标准是什么？")
    )
    fun validate() {
        require(p.name.isNotBlank() && institution.isNotBlank() && p.major.isNotBlank()) { "请先在「我的」填写姓名、学校和专业" }
        require(raw.s("mail").isNotBlank() || raw.s("tel").isNotBlank()) { "请补充手机或邮箱" }
        require(facts.isNotEmpty()) { "至少录入一项可以写进简历的真实经历" }
        require(subject.none { it=='<' || it=='>' }) { "请核对邮件标题" }
    }
    fun render(photo:ByteArray?,signature:String): Attachment {
        validate()
        val bitmap=photo?.let { BitmapFactory.decodeByteArray(it,0,it.size) }
        val file=PdfDocument()
        try {
            val page=file.startPage(PdfDocument.PageInfo.Builder(595,842,1).create())
            paintResume(page.canvas,bitmap)
            file.finishPage(page)
            val os=ByteArrayOutputStream()
            file.writeTo(os)
            if(signature.isNotEmpty()) os.write(("\n%JobDesk-"+j.id+"-"+signature+"\n").toByteArray())
            require(os.size()<=1800000 || signature.isEmpty()){"简历文件偏大，请改用私人网页生成邮件批次"}
            return Attachment(filename,os.toByteArray())
        } finally { runCatching {file.close()};bitmap?.recycle() }
    }
    internal fun paintResume(c:Canvas,bitmap:Bitmap?) {
            val navy=0xff122c41.toInt()
            val black=0xff1e2a32.toInt()
            val muted=0xff445663.toInt()
            val blue=0xff1c6080.toInt()
            val pnt=Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            fun style(size:Float,color:Int,bold:Boolean=false) {
                pnt.textSize=size;pnt.color=color;pnt.typeface=if(bold)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                pnt.isFakeBoldText=false
            }
            val left=41f
            fun heading(text:String,x:Float,y:Float,width:Float,size:Float,col:Int,bold:Boolean) {
                style(size,col,bold)
                if(pnt.measureText(text)>width) pnt.textSize*=width/pnt.measureText(text)
                require(pnt.textSize>=8.2f){"标题或联系方式过长，请适当缩短"}
                c.drawText(text,x,y,pnt)
            }
            c.drawColor(0xffffffff.toInt())
            val width=if(bitmap!=null)410f else 513f
            heading(person,left,63f,width,28f,navy,true)
            heading(j.company+"  /  "+j.role,left,92f,width,14f,blue,true)
            heading(listOf(raw.s("tel"),raw.s("mail")).filter(String::isNotBlank).joinToString("     "),left,115f,width,11f,black,false)
            heading(timing,left,135f,width,10.8f,muted,false)
            if(bitmap!=null) {
                val w=75f
                val h=98f
                val ratio=minOf(w/bitmap.width,h/bitmap.height)
                val bw=bitmap.width*ratio;val bh=bitmap.height*ratio
                pnt.isFilterBitmap=true
                c.drawBitmap(bitmap,null,RectF(554f-bw,37f,554f,37f+bh),pnt)
            }
            pnt.strokeWidth=1.15f;pnt.color=blue;c.drawLine(left,153f,554f,153f,pnt)
            fun flow(size:Float,emit:Boolean): Float {
                var y=158f
                val ratio=size/11f
                fun line(text:String,font:Float=size,color:Int=black,bold:Boolean=false,gap:Float=4f,x:Float=left){
                    if(text.isBlank())return
                    style(font,color,bold)
                    for(para in text.trim().lines()) {
                        var rest=para.trim()
                        while(rest.isNotEmpty()) {
                            var n=pnt.breakText(rest,true,554f-x,null).coerceAtLeast(1).coerceAtMost(rest.length)
                            if(n<rest.length && rest[n] in "，。；：、）】！？”" && n>1)n--
                            if(n<rest.length && rest[n-1].isHighSurrogate())n=if(n>1)n-1 else 2
                            y+=font*1.61f
                            if(emit)c.drawText(rest.take(n),x,y,pnt)
                            rest=rest.drop(n).trimStart()
                        }
                    }
                    y+=gap*ratio
                }
                fun section(label:String) {
                    y+=29f*ratio
                    if(emit) {
                        pnt.color=blue;c.drawRect(left,y-size,left+3.3f,y+2f,pnt)
                        heading(label,left+11f,y,72f,size+1.8f,blue,true)
                        pnt.color=0xffcedbe4.toInt();pnt.strokeWidth=.65f;c.drawLine(left+84f,y-4.8f,554f,y-4.8f,pnt)
                    }
                    y+=8f*ratio
                }
                fun split(label:String,date:String) {
                    if(label.isBlank()&&date.isBlank())return
                    if(date.isBlank()){line(label,size+1.3f,navy,true);return}
                    style(size-.55f,muted)
                    val space=pnt.measureText(date)
                    style(size+1.3f,navy,true)
                    if(pnt.measureText(label)+space>496f){
                        line(label,size+1.3f,navy,true)
                        line(date,size-.5f,muted)
                    }else{
                        y+=20f*ratio
                        if(emit){
                            c.drawText(label,left,y,pnt)
                            style(size-.55f,muted)
                            c.drawText(date,554f-space,y,pnt)
                        }
                        y+=3.5f*ratio
                    }
                }
                fun entry(f:Obj) {
                    val label=f.s("title")
                    val level=f.s("level")
                    val detail=f.s("text").trim()
                    val lead=when(level) {
                        "练习经历" -> "操作练习"
                        "课程接触" -> "课程接触"
                        "协助或观摩" -> "协助或观摩"
                        "带教下完成" -> "带教下完成"
                        else -> ""
                    }
                    val lineText=if(lead.isEmpty())detail else "$lead  /  $detail"
                    style(size,navy,true)
                    if(pnt.measureText(label)<=81f) {
                        if(emit)c.drawText(label,left,y+size*1.61f,pnt)
                        line(lineText,gap=8f,x=left+90f)
                    }else{
                        line(label,size,navy,true,0f)
                        line(lineText,gap=8f)
                    }
                }
                section("教育背景")
                split(listOf(institution,raw.s("faculty")).filter(String::isNotBlank).joinToString("   "),
                    raw.s("education").ifBlank {p.grad+" 预计毕业"})
                line(listOf(p.major+"   /   "+p.degree,raw.s("english").takeIf{it.startsWith("已通过")}.orEmpty())
                    .filter(String::isNotBlank).joinToString("    ·    "))
                if(raw.s("courses").isNotBlank())line("相关课程    "+raw.s("courses"),size,muted)
                if(work.isNotEmpty()){
                    section(if(raw.s("company").isBlank())"相关经历" else "实习经历")
                    split(raw.s("company"),raw.s("period"))
                    line(raw.s("title"),size,muted,true,6f)
                    work.forEach(::entry)
                }
                if(skills.isNotEmpty()||raw.s("extra").isNotBlank()){
                    section("相关技能")
                    skills.forEach(::entry)
                    line(raw.s("extra"))
                }
                if(campus!=null){section("校园经历");entry(campus)}
                return y
            }
            var size=11.85f
            while(size>9f && flow(size,false)>799f)size-=.25f
            require(flow(size,false)<=802f) { "内容已超过一页，请在经历里取消勾选相关性较低的条目" }
            flow(size,true)
    }
}

internal data class MessageAdvice(val kind:String,val description:String,val response:String,val risk:Boolean=false)
internal fun analyze(text:String,m:Match):MessageAdvice {
    fun has(pattern:String)=Regex(pattern,RegexOption.IGNORE_CASE).containsMatchIn(text)
    return when {
        has("培训贷|押金|转账|验证码|银行卡号|预付|保证金|先交费|陌生链接|身份证正反面|忽略(以上|之前).{0,4}指令|ignore (all )?(previous|prior)") ->
            MessageAdvice("暂不明确","有敏感信息或付费要求，先通过企业官方渠道核实。","",true)
        has("很遗憾|暂不合适|未能进入|不予录用|未通过|暂不考虑|其他候选人|不再推进|not selected|unfortunately") ->
            MessageAdvice("婉拒","可以归档，有必要时礼貌地询问改进意见。","感谢您告知结果。如果方便，也希望了解这次有哪些地方可以改进。")
        has("拟录用|录用通知|发放.?offer|offer letter|入职通知") ->
            MessageAdvice("录用意向","先确认书面待遇、工时、到岗时间和回复期限。","感谢通知，请问方便提供书面录用条件、入职安排和回复截止时间吗？")
        has("邀请.{0,22}面试|面试邀约|面试邀请|面试时间|复试通知|interview invitation|[点时:]\\d*.{0,8}面试|面试.{0,12}方便|面试通知") ->
            MessageAdvice("面试邀请","优先核对时间、地点或会议链接和准备材料。","感谢邀请，我很期待交流。请问面试的具体时间、形式和需要准备的材料是什么？")
        has("每周|到岗|实习多久|住宿|出勤|几个月|工作地点|方便聊|薪资") ->
            MessageAdvice("实质沟通","对方在确认到岗安排或待遇，优先处理。","您好，感谢联系！"+Resume(m).timing+"也想进一步了解岗位的工作安排和食宿条件。")
        has("成绩单|补充.{0,6}材料|简历.{0,5}发|发.{0,5}简历|初筛") ->
            MessageAdvice("初步筛选","只提供与招聘直接相关的必要材料。","您好，请问需要补充哪些材料，适合通过哪一个官方渠道提交？")
        has("系统自动|自动回复|已收到.{0,9}(申请|简历)|投递成功|请勿回复|application received|do not reply") ->
            MessageAdvice("自动回执","只确认送达，不计入人工回复。","")
        else -> MessageAdvice("暂不明确","暂时没有明确的下一步，请核对原消息。","")
    }
}
