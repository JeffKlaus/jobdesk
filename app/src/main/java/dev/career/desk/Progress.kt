package dev.career.desk

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal fun selectDate(context:Context,onResult:(String)->Unit){
    val tomorrow=moment().plusDays(1)
    DatePickerDialog(context,{_,y,m,d ->
        TimePickerDialog(context,{_,hour,minute->
            onResult(LocalDateTime.of(y,m+1,d,hour,minute).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")))
        },10,0,true).show()
    },tomorrow.year,tomorrow.monthValue-1,tomorrow.dayOfMonth).show()
}
private fun addToCalendar(context:Context,a:Match,w:Workspace) {
    runCatching {
        val start=LocalDateTime.parse(a.r.s("date")).atZone(zone).toInstant().toEpochMilli()
        val event=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE,a.j.company+" · "+a.j.role+"面试")
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,start+3600000)
            .putExtra(CalendarContract.Events.EVENT_TIMEZONE,zone.id)
        context.startActivity(event)
    }.onFailure {w.tip("没有找到可添加日程的日历应用")}
}
private val human=listOf("初步筛选","实质沟通","面试邀请","录用意向","婉拒")
private fun Match.answered()=history.any { it.s("kind") in human } || stage in listOf("已沟通","面试","录用","未通过")
private fun Match.interviewed()=history.any { it.s("kind") in listOf("面试","面试邀请") } || stage=="面试"
@Composable internal fun Applications(route:ViewRoute?=null){
    val d=D
    val w=W
    val city=route?.id?.takeIf{it in cities}
    fun filter(old:List<Match>)=if(city==null)old else old.filter{it.j.city==city}
    val rows=filter(d.rows);val sent=filter(d.sent);val todo=filter(d.todo);val inbox=filter(d.inbox)
    val groups=listOf("待投递","等回复","沟通","面试","已结束")
    val data=listOf(
        todo,sent.filter{it.stage=="已投递"},sent.filter{it.stage=="已沟通"},
        sent.filter{it.stage=="面试"}, rows.filter { it.stage in listOf("未通过","已放弃","录用") }
    )
    var ix by rememberSaveable {mutableIntStateOf(when(route?.filter) {
        "等待回复"->1;"面试邀请"->3;else->data.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)
    })}
    var picking by rememberSaveable {mutableStateOf(false)}
    val batches=d.raw.objects("batches")
    val ready=todo.filter { it.contactReady }
    val selected=ready.filter { it.j.id in w.selection }
    var stats by rememberSaveable{mutableStateOf(false)}
    Page(if(city==null)"投递进度" else city+"投递",tools={ CircleAction(R.drawable.ic_chartnoaxescolumn,"投递分析",tint=if(stats)C.blue else C.ink){stats=!stats} }) {
        if(inbox.isNotEmpty()){
            Column(Modifier.fillMaxWidth().panel) {
                inbox.take(4).forEachIndexed { i,a ->
                    NavRow(a.pending.first().s("kind")+" · "+a.j.company,a.pending.first().s("text"),R.drawable.ic_mail,last=i==minOf(inbox.lastIndex,3)){w.goto("timeline",a.j.id)}
                }
            }
            V(14)
        }
        AnimatedVisibility(stats,enter=expandVertically()+fadeIn(),exit=shrinkVertically()+fadeOut()){
            Panel {
                fun fraction(count:Int,n:Int)=if(n==0)"—" else "$count/$n（"+(100.0*count/n).roundToInt()+"%）"
                T("按实际投递统计",17,C.ink,Semi);V(9)
                PairRow("投递总数",sent.size.toString())
                PairRow("人工回复率",fraction(sent.count {it.answered()},sent.size))
                PairRow("面试率",fraction(sent.count {it.interviewed()},sent.size))
                sent.groupBy { it.r.s("version").ifBlank {"未标注版本"} }.forEach { (version,items)->
                    V(8);DividerLine(0);V(10)
                    T(version,15,C.ink,Med)
                    Info("投递 ${items.size} 次，人工回复 ${items.count {it.answered()}} 次，面试 ${items.count{it.interviewed()}} 次。")
                }
                V(8);Info("不把自动回执计入人工回复。样本较少时只看记录，不预测录取概率。")
            }
        }
        if(stats)V(16)
        Segments(groups,ix){ix=it;picking=false}
        V(10)
        Row(Modifier.fillMaxWidth().padding(horizontal=3.dp),verticalAlignment=Alignment.CenterVertically) {
            T("${groups[ix]}  ·  ${data[ix].size}",14,C.gray,Med,Modifier.weight(1f))
            if(ix==0 && ready.isNotEmpty())Link(if(picking)"完成" else "邮件批次"){picking=!picking}
        }
        V(7)
        if(picking&&ix==0) {
            Info("只列出已核验联系方式的岗位。同一公司邮箱每批仅选一项。")
            V(9)
            Column(Modifier.fillMaxWidth().panel) {
                ready.forEachIndexed { pos,a->
                    JobLine(a,pos==ready.lastIndex,false,a.j.id in w.selection){
                        when {
                            a.j.id in w.selection->w.selection=w.selection-a.j.id
                            selected.any { it.j.contact.equals(a.j.contact,true) }->w.tip("同一收件邮箱本批只能选择一个岗位")
                            selected.size>=8->w.tip("为了逐封核对，每批最多 8 封")
                            else -> w.selection=w.selection+a.j.id
                        }
                    }
                }
            }
            V(12)
            Action("预览 ${selected.size} 封邮件",Modifier.fillMaxWidth(),enabled=selected.isNotEmpty()){
                w.selection=selected.map {it.j.id}.toSet()
                w.goto("review")
            }
        } else {
            val reduce=LocalLightMotion.current
            AnimatedContent(ix,transitionSpec={flowMotion(targetState,initialState,reduce)},label="stages"){current->
              if(data[current].isEmpty()){
            val blank=listOf("还没有待投的岗位","还没有等待回复的岗位","还没有正在沟通的岗位","还没有面试安排","还没有结束的申请")
            Empty(blank[current],when(current){0->"加入投递后，可在这里逐份核对简历。";1->"完成实际投递并登记后，跟进记录会显示在这里。";3->"收到面试邀请后，可将时间加入手机日历。";else->""},
                if(current==0)"挑选岗位" else ""){w.goto("library",id=city.orEmpty())}
        } else Jobs(data[current],stage=true){w.goto("timeline",it.j.id)}
            }
        }
        if(ix==0&&todo.isNotEmpty() && !picking){
            V(12)
            Info("招聘平台内需由你亲自发送。已在 App 或网页提交后，点开岗位登记为已投。",Modifier.padding(horizontal=4.dp))
        }
        if(batches.isNotEmpty()){
            V(20);Header("邮件批次");V(8)
            Column(Modifier.fillMaxWidth().panel) {
                batches.forEachIndexed { i,b ->
                    val ms=b.objects("list")
                    NavRow("${ms.size} 封 · "+b.s("code"),stamp(b.optLong("created")),R.drawable.ic_mail,
                        if(ms.any {it.s("status")=="待确认"})"待确认" else "已发 "+ms.count {it.s("status")=="已发送"},last=i==batches.lastIndex){ w.goto("batch",b.s("code")) }
                }
            }
        }
    }
}

@Composable internal fun Timeline(id:String){
    val w=W;val d=D
    val a=d.row(id)?:return
    val j=a.j
    val context=LocalContext.current
    var confirm by rememberSaveable{mutableStateOf(false)}
    var kind by rememberSaveable {mutableStateOf("招聘平台")}
    var version by rememberSaveable {mutableStateOf(j.track+" · "+j.raw.s("type"))}
    var base by rememberSaveable { mutableStateOf(a.r.s("note")) }
    var edit by rememberSaveable {mutableStateOf(base)}
    var next by rememberSaveable {mutableStateOf("")}
    var append by rememberSaveable {mutableStateOf("")}
    var merge by rememberSaveable {mutableStateOf(false)}
    val whenText=a.r.s("date")
    Page(j.company,compact=true,foot={
        if(a.batch.isNotBlank())Action("查看邮件批次",Modifier.fillMaxWidth()){w.goto("batch",a.batch)}
        else if(a.submitted) {
            Action("准备材料",Modifier.weight(1f),false){w.goto("material",id)}
            Action("记录 HR 回复",Modifier.weight(1.2f)){w.goto("hr",id)}
        } else {
            Action("准备材料",Modifier.weight(1f),false){w.goto("material",id)}
            Action("登记为已投",Modifier.weight(1f)){confirm=true}
        }
    }) {
        V(12);T(a.stage,14,C.blue,Semi);V(8);T(j.role,26,C.ink,Bold);V(7);T(j.location+" · "+j.quote,15,C.gray)
        V(21)
        Column(Modifier.panel.fillMaxWidth()){
            NavRow("岗位详情",j.company,R.drawable.ic_briefcasebusiness,last=false){w.goto("detail",id)}
            if(!a.submitted && a.contactReady)NavRow("预览投递邮件",j.contact,R.drawable.ic_mail){w.selection=setOf(id);w.goto("review")}
            NavRow(if(a.submitted)"查看原招聘信息" else "前往招聘页面",j.source,R.drawable.ic_externallink,last=true){w.link(context,j.url)}
        }
        if(a.submitted) {
            V(15)
            Panel {
                PairRow("投递时间",stamp(a.r.optLong("sentAt")))
                PairRow("渠道",a.r.s("channel"))
                PairRow("简历版本",a.r.s("version"))
                Row(verticalAlignment=Alignment.CenterVertically){
                    T("进度",14,C.gray,modifier=Modifier.weight(1f))
                    Choice(listOf("已投递","已沟通","面试","录用","未通过","已放弃"),a.stage) {if(it!=a.stage)next=it}
                }
                V(7)
                Link(if(whenText.isEmpty())"登记面试时间" else "面试  "+whenText.replace("T"," ")+" 北京时间",true) {
                    selectDate(context){ v->w.act(obj("op" to "date","id" to id,"date" to v),"面试时间已记录") }
                }
                if(whenText.isNotBlank())Row(horizontalArrangement=Arrangement.spacedBy(18.dp)){
                    Link("加入日历"){addToCalendar(context,a,w)}
                    Link("清除时间",color=C.gray){w.act(obj("op" to "date","id" to id,"date" to ""),"已清除")}
                }
            }
        }
        V(16)
        Panel {
            Field("我的备注",edit,{edit=it},hint="记录沟通重点、联系人或下一次跟进",multi=true,limit=1600)
            if(edit!=base)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                Link("保存备注"){
                    if(base!=a.r.s("note")) {
                        edit=Integration.mergeNote(base,edit,a.r.s("note")).take(1600)
                        base=a.r.s("note");merge=true
                    }else w.act(obj("op" to "note","id" to id,"value" to edit),"备注已保存"){base=edit;merge=false}
                }
            }
            if(merge)Info("另一端也修改过，已合并成草稿。请核对后再次保存。")
            if(a.submitted){
                V(6);Field("跟进记录",append,{append=it},hint="已完成的沟通或待办",limit=240)
                if(append.isNotBlank())Link("记录本次跟进"){w.act(obj("op" to "follow","id" to id,"value" to append),"已记录"){append=""}}
            }
        }
        if(a.history.isNotEmpty()){
            V(20);Header("时间线");V(6)
            Panel {
                a.history.forEachIndexed{ i,h->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        T(h.s("kind"),15,C.ink,Semi,Modifier.weight(1f));T(stamp(h.optLong("time")),12,C.gray)
                    }
                    if(h.s("text").isNotBlank()){V(7);T(h.s("text"),14,C.gray)}
                    if(h.s("reply").isNotBlank()) {
                        V(8);T("回复草稿",13,C.blue,Med);V(5)
                        SelectionContainer { T(h.s("reply"),14,leading=1.54f) }
                        Link("复制草稿"){w.copy(context,h.s("reply"))}
                    }
                    if(h in a.pending)Link("标记已处理"){w.act(obj("op" to "handled","id" to id,"key" to h.optLong("time"),"value" to true),"已处理")}
                    if(i<a.history.lastIndex){V(13);DividerLine(0);V(13)}
                }
            }
        }
        if(!a.submitted && a.batch.isEmpty() && a.stage=="待投递"){
            V(12)
            Link("移出投递清单",color=C.gray){w.act(obj("op" to "stage","id" to id,"stage" to "待处理"),"已移出"){w.pop()}}
        }
    }
    if(confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest={confirm=false},containerColor=C.card,title={T("已经实际提交了吗？",19,C.ink,Semi)},
        text={Column{
            Info("此操作只登记进度，不会发送邮件或代替你投递。")
            V(12);Choice(listOf("招聘平台","邮件自投","单位官网","其他渠道"),kind){kind=it}
            V(10);Field("使用的简历版本",version,{version=it},limit=70)
        }},confirmButton={Link("已提交，登记"){
            if(version.isNotBlank())w.act(obj("op" to "stage","id" to id,"stage" to "已投递","ack" to true,"channel" to kind,"version" to version),"已记录投递"){confirm=false}
        }},dismissButton={Link("还没有",color=C.gray){confirm=false}})
    if(next.isNotBlank())Prompt("更新为「$next」","请根据真实沟通结果记录，简历版本和历史消息会保留。","确认",dismiss={next=""}){
        w.act(obj("op" to "stage","id" to id,"stage" to next),"记录已更新"){next=""}
    }
}
@Composable internal fun MessageScreen(id:String){
    val w=W
    val a=D.row(id)?:return
    val context=LocalContext.current
    var text by remember {mutableStateOf("")}
    var kind by remember {mutableStateOf("")}
    var reply by remember {mutableStateOf("")}
    var summary by remember {mutableStateOf("")}
    var date by rememberSaveable { mutableStateOf("") }
    var open by remember {mutableStateOf(false)}
    val advice=remember(text){analyze(text,a)}
    Page("沟通记录",subtitle=a.j.company+" · "+a.j.role,foot={
        Action("保存摘要",Modifier.fillMaxWidth(),enabled=summary.isNotBlank() && kind.isNotBlank() && !w.busy && a.submitted) {
            val cleaned=summary.singleLine(400)
            w.act(obj("op" to "reply","id" to id,"kind" to kind,"summary" to cleaned,"reply" to if(advice.risk)"" else reply,
                "date" to if(kind=="面试邀请")date else ""),"已保存，没有对外回复"){w.pop()}
        }
    }) {
        Panel{
            ScreenshotReader(text.isNotEmpty()){text=it;open=false;kind="";summary="";reply="";date=""}
            Field("对方的消息",text,{text=it;open=false;kind="";summary="";reply="";date=""},hint="粘贴岗位相关消息，去掉无关个人信息",multi=true,limit=2400)
            V(8);Info("截图和原文仅在本机分析。请核对识别结果，只保存你确认的摘要和回复草稿。")
            V(14)
            Action("分析回复",Modifier.fillMaxWidth(),primary=false,enabled=text.isNotBlank()){
                open=true;kind=advice.kind;reply=advice.response
                summary=if(advice.risk)"对方提出敏感要求，需核实身份。" else advice.description
            }
            Link("用 ChatGPT 分析截图",true){w.goto("assistant",id,"hr")}
        }
        if(open) {
            V(13)
            Panel{
                T(advice.description,16,if(advice.risk)C.red else C.ink,Med)
                V(13)
                Choice(listOf("初步筛选","实质沟通","面试邀请","婉拒","录用意向","自动回执","暂不明确"),kind){kind=it}
                V(11)
                if(kind=="面试邀请")Link(if(date.isBlank())"添加面试时间" else date.replace("T"," ")+" 北京时间",true){
                    selectDate(context){date=it}
                }
                Field("记录摘要",summary,{summary=it},multi=true,limit=400)
                if(!advice.risk){
                    Field("回复草稿",reply,{reply=it},multi=true,limit=600)
                    if(reply.isNotBlank())Link("复制草稿"){w.copy(context,reply)}
                }
            }
        }
    }
}
