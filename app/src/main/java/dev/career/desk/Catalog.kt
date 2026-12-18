package dev.career.desk

import android.content.Intent
import kotlinx.coroutines.*
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import org.json.JSONArray
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*

@Composable private fun QueryField(text:String,set:(String)->Unit,placeholder:String="搜索职位、公司或技能") {
    val palette=C
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).background(C.card,pill).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
        Glyph(R.drawable.ic_search,C.gray,19);H(9)
        Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart){
            if(text.isEmpty())T(placeholder,15,C.gray.copy(.88f))
            BasicTextField(text, {set(it.take(160))},Modifier.fillMaxWidth().semantics { contentDescription="搜索岗位" }.padding(vertical=12.dp),
                singleLine=true,textStyle=TextStyle(fontSize=16.sp,color=palette.ink),cursorBrush=SolidColor(palette.blue))
        }
        if(text.isNotBlank())Box(Modifier.size(34.dp).press(desc="清空搜索"){ set("") },contentAlignment=Alignment.Center){Glyph(R.drawable.ic_x,C.gray,18)}
    }
}

@Composable internal fun Library(route:ViewRoute?=null) {
    val w=W
    val d=D
    val labels= listOf("全部")+cities
    val statusChoices=listOf("可考虑","今日新增","建议投递","建议补技能","需要核实","已收藏","不感兴趣","已失效","所有记录")
    var ix by rememberSaveable {mutableIntStateOf(labels.indexOf(route?.id?.takeIf{it in cities}?:route?.filter).coerceAtLeast(0))}
    var keyword by rememberSaveable {mutableStateOf("")}
    var status by rememberSaveable {mutableStateOf(route?.filter?.takeIf {it in statusChoices}?:"可考虑")}
    var direction by rememberSaveable {mutableStateOf("全部方向")}
    var type by rememberSaveable {mutableStateOf("实习和正式")}
    var channel by rememberSaveable {mutableStateOf("所有来源")}
    var order by rememberSaveable {mutableStateOf("综合推荐")}
    var options by rememberSaveable {mutableStateOf(false)}
    var urgent by rememberSaveable {mutableStateOf(false)}
    var dorm by rememberSaveable {mutableStateOf(false)}
    var budget by rememberSaveable {mutableStateOf(false)}
    var mail by rememberSaveable {mutableStateOf(false)}
    var multi by rememberSaveable {mutableStateOf(false)}
    var limit by rememberSaveable {mutableIntStateOf(35)}
    var selection by remember {mutableStateOf(setOf<String>())}
    val advance=urgent||dorm||budget||mail||type!="实习和正式"||direction!="全部方向"||channel!="所有来源"
    val results=d.rows.filter { a ->
        val j=a.j
        (ix==0 || j.city==labels[ix]) && j.matches(keyword) &&
            when(status) {
                "已收藏"->a.isStarred
                "不感兴趣"->a.hidden
                "已失效"->a.past
                "所有记录"->true
                "今日新增"->!a.hidden && a.fresh && a.advice!=Advice.SKIP
                "可考虑"->!a.hidden && a.advice!=Advice.SKIP && a.stage !in listOf("已放弃","未通过")
                else->a.eligible && a.advice.text==status
            } && (type=="实习和正式" || type==j.raw.s("type")) &&
            (direction=="全部方向"||direction==j.track) && (channel=="所有来源"||channel==j.raw.s("source")||channel==j.source) &&
            (!urgent || a.urgent) && (!dorm || j.raw.s("room") in listOf("免费","提供")) &&
            (!budget || a.finance.known && a.finance.balance.first>=0) && (!mail || a.contactReady)
    }.let { list -> when(order){
        "最近收录"->list.sortedByDescending { it.j.added }
        "截止优先"->list.sortedBy {it.daysLeft?:Int.MAX_VALUE}
        "月结余下限"->list.sortedByDescending {if(it.finance.known)it.finance.balance.first else Int.MIN_VALUE}
        else->list
    }}
    Page("岗位库", tools={
        CircleAction(R.drawable.ic_plus,"添加岗位"){ w.goto("add") }
    }) {
        QueryField(keyword,{keyword=it})
        V(13)
        Segments(labels,ix){ix=it}
        V(13)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Choice(statusChoices,status){status=it}
            H(6);Choice(listOf("综合推荐","最近收录","截止优先","月结余下限"),order){order=it}
            Spacer(Modifier.weight(1f))
            CircleAction(R.drawable.ic_slidershorizontal,"更多筛选",tint=if(options || advance) C.blue else C.ink,glass=false,size=42){options=!options}
        }
        AnimatedVisibility(options,enter=expandVertically(tween(305,easing=Ease))+fadeIn(),exit=shrinkVertically(tween(210,easing=Ease))+fadeOut()){
            Column {
                V(12)
                Panel{
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        T("筛选条件",16,C.ink,Semi,Modifier.weight(1f))
                        Link("重置"){
                            type="实习和正式";direction="全部方向";channel="所有来源";dorm=false;budget=false;mail=false;urgent=false;status="可考虑";ix=0;keyword="";order="综合推荐"
                        }
                    }
                    V(6)
                    Row{Choice(listOf("实习和正式","实习","正式"),type){type=it};H(9);Choice(listOf("全部方向")+tracks,direction){direction=it}}
                    V(9)
                    Choice((listOf("所有来源")+Markets.names+"实习僧"+d.jobs.map {it.raw.s("source")}).distinct(),channel){channel=it}
                    V(5)
                    Option("提供住宿",dorm){dorm=it}
                    Option("结余下限不为负",budget){budget=it}
                    Option("48 小时内截止",urgent){urgent=it}
                    Option("可准备邮件批次",mail){mail=it}
                }
            }
        }
        V(10)
        Row(Modifier.fillMaxWidth().padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
            T("共 ${results.size} 个",14,C.gray,modifier=Modifier.weight(1f))
            if(!multi){Link("找新岗位"){w.goto("assistant")};H(15)}
            Link(if(multi)"取消" else "多选"){multi=!multi;selection=emptySet()}
        }
        if(multi) {
            V(7)
            Action("加入投递 · "+selection.size,Modifier.fillMaxWidth(),enabled=selection.isNotEmpty()&&!w.busy){
                w.queue(selection.toList()){selection=emptySet();multi=false}
            }
        }
        V(6)
        val reduce=LocalLightMotion.current
        val view=listOf(status,direction,type,channel,order,urgent,dorm,budget,mail)
        AnimatedContent(Triple(ix,view,results),contentKey={it.first to it.second},
            transitionSpec={flowMotion(targetState.first,initialState.first,reduce)},label="results"){shown->
            val matches=shown.third
            Column {
                if(matches.isEmpty()) Empty("没有符合条件的岗位","试试换个城市或放宽筛选条件。","查找新岗位"){w.goto("assistant")}
                else {
                    Column(Modifier.fillMaxWidth().panel) {
                        matches.take(limit).forEachIndexed { pos,a-> key(a.j.id){
                            JobLine(a,last=pos+1==min(limit,matches.size),check=if(multi) a.j.id in selection else null){
                                if(!multi)w.goto("detail",a.j.id)
                                else if(!a.eligible)w.tip("该岗位已处理或不适合投递")
                                else if(a.j.id in selection)selection=selection-a.j.id
                                else if(selection.size<40)selection=selection+a.j.id
                            }
                        }}
                    }
                    if(matches.size>limit){V(15);Action("显示更多",Modifier.fillMaxWidth(),primary=false){limit+=35}}
                }
            }
        }
        V(16)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){Link("查看来源与核验记录",true,C.gray){w.goto("source")}}
    }
}

@Composable internal fun Detail(id:String) {
    val w=W
    val d=D
    val a=d.row(id)?:return
    val j=a.j
    val v=j.raw
    val context=LocalContext.current
    val money=a.finance
    var proof by rememberSaveable { mutableStateOf(false) }
    Page("岗位详情",compact=true,tools={
        CircleAction(if(a.isStarred)R.drawable.ic_check else R.drawable.ic_bookmark,if(a.isStarred)"取消收藏" else "收藏",
            tint=if(a.isStarred)C.blue else C.ink){w.toggleStar(a)}
    }, foot={
        if(a.advice==Advice.SKIP || a.hidden){
            if(a.hidden)Action("恢复推荐",Modifier.weight(1f),false){w.action("hide",id,false,"已恢复")}
            Action("招聘原文",Modifier.weight(1f),icon=R.drawable.ic_externallink){w.link(context,j.url)}
        } else {
            Action("准备材料",Modifier.weight(1f),false){w.goto("material",id)}
            if(a.eligible)Action("加入投递",Modifier.weight(1f),icon=R.drawable.ic_plus,enabled=!w.busy){w.queue(listOf(id))}
            else Action("投递进度",Modifier.weight(1f)){w.goto("timeline",id)}
        }
    }) {
        Column(Modifier.padding(start=3.dp,end=3.dp,top=15.dp)){
            Tag(a,14)
            V(12);T(j.role,29,C.ink,Bold,leading=1.31f,balanced=true)
            V(7);T(j.company,17,C.ink,Med)
            V(8);T(j.location+"  ·  "+v.s("type"),14,C.gray)
            V(22);T(j.quote,24,C.ink,Semi)
            if(j.schedule!=v.s("type")){V(6);T(j.schedule,14,C.gray)}
            val deadline=v.s("deadline")
            if(deadline.isNotBlank()){V(10);T(deadline+" 截止",14,if(a.urgent||a.past)C.red else C.gray)}
        }
        V(22)
        if(a.blocks.isNotEmpty()) {
            Panel { T("不匹配的条件",17,C.ink,Semi);V(6);a.blocks.distinct().forEach {Point(it,C.red)} }
            V(13)
        }
        Panel {
            T("匹配分析",18,C.ink,Semi);V(8)
            if(a.reasons.isEmpty())Info("目前缺少足够的匹配证据，请先核对岗位原文和个人档案。")
            a.reasons.distinct().forEach { Point(it) }
            if(a.questions.isNotEmpty()) {
                V(11);T("建议先问",15,C.gray,Med);V(3)
                a.questions.distinct().forEach {Point(it,C.caution)}
            }
            if(a.awaitingProfile) {
                V(11);T("岗位涉及",15,C.gray,Med);V(5)
                T(a.j.skills.joinToString("、"),15)
                V(8);Info("还没有读取经历，暂不判断哪些技能需要补。")
                if(!w.cloud && w.defaultSite.isNotEmpty())Link("登录并匹配",true){w.startLogin(w.defaultSite)}
                else Link("补充经历",true){w.goto("profile","经历")}
            } else if(a.shortSkills.isNotEmpty()) {
                V(11)
                T("还需准备",15,C.gray,Med);V(5)
                T(a.shortSkills.joinToString("、")+"，预计 "+a.prep+" 小时。截止前可安排 "+a.usefulHours+" 小时。",15)
                Link("查看练习",true){w.goto("lesson",a.shortSkills.first())}
            }
            if(!a.awaitingProfile && a.supervised.isNotEmpty()){
                V(9);Info("需要带教或进一步核实的能力包括"+a.supervised.joinToString("、")+"。暂不计入短期可补齐的技能。")
            }
        }
        V(14)
        Panel {
            T("收支估算",18,C.ink,Semi)
            V(12)
            T(money.detail,21,if(money.known && money.balance.last<0)C.caution else C.ink,Semi)
            if(j.daily){V(6);Info("按每月 "+money.days+" 天估算，实际以考勤为准。")}
            V(9)
            PairRow("月收入",if(money.known)money.income.pretty()+" 元" else "待确认")
            PairRow("房租",money.rent.pretty()+" 元")
            PairRow("饮食",money.food.pretty()+" 元")
            PairRow("通勤",money.travel.pretty()+" 元")
            V(6);DividerLine(0);V(7)
            PairRow("住宿",when(v.s("room")){"提供"->"提供，费用待确认";"免费"->"免费";"自理"->"自理";else->"待确认"})
            PairRow("餐食",when{v.flag("food")->"已计入包餐";j.mealCredit>0->"餐卡每月 "+j.mealCredit+" 元，仅抵餐费";else->"补贴待确认"})
            PairRow("交通",if(v.flag("shuttle"))"有班车，路线待确认" else "补贴待确认")
            if(v.i("subsidy")>0)PairRow("固定补贴",v.i("subsidy").toString()+" 元/月")
            if(v.s("perks").isNotBlank())Info(v.s("perks"))
            V(6);Info("按税前收入及个人预算测算，未扣社保、公积金和个税。未确认的补贴按零计。")
            Link("修改"+j.city+"预算",true){w.goto("profile","预算",j.city)}
        }
        V(14)
        Panel {
            T("工作内容",17,C.ink,Semi);V(7)
            T(v.s("summary"),15,C.ink,leading=1.63f);V(16)
            T("任职要求",17,C.ink,Semi);V(7)
            T(v.s("requires"),15,C.ink,leading=1.63f)
            if(v.s("schedule").isNotBlank()){V(12);Info(v.s("schedule"))}
            if(j.contact.isNotBlank()){
                V(15);DividerLine(0);V(10);PairRow("招聘邮箱",j.contact)
                if(v.s("subject").isNotBlank())PairRow("标题要求",v.s("subject").replace("{","").replace("}",""))
            }
        }
        V(13)
        Panel {
            Row(verticalAlignment=Alignment.CenterVertically){
                T("招聘来源",17,C.ink,Semi,Modifier.weight(1f))
                Link("查看原文",true){w.link(context,j.url)}
            }
            PairRow("信息来源",j.source)
            PairRow(v.s("dateKind","发布")+"日期",v.s("published"))
            PairRow("上次核验",stamp(j.checked))
            PairRow("来源状态",if(a.past)"已失效" else if(a.stale)"需重新核实" else v.s("health"))
            if(v.s("checkedNote").isNotBlank())Info(v.s("checkedNote"))
            if(!a.past)Link("更新核验状态"){proof=true}
        }
        V(11)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Link("请 ChatGPT 分析",true){w.goto("assistant",id)}
            if(!a.hidden && a.stage=="待处理" && a.batch.isBlank()) Link("不感兴趣",color=C.gray){
                w.act(obj("op" to "hide","id" to id,"value" to true),"已隐藏，可在岗位库恢复"){w.pop()}
            }
        }
    }
    if(proof) AlertDialog(onDismissRequest={proof=false},containerColor=C.card,title={T("核对招聘原文",19,C.ink,Semi)},
        text={T("请只根据刚刚打开的原页面记录招聘状态。无法打开时请取消。",15,C.gray)},
        confirmButton={Link("仍在招聘"){proof=false;w.act(obj("op" to "sourceSeen","id" to id,"confirmed" to true,"down" to false),"已记录核验")}},
        dismissButton={Row{Link("取消",color=C.gray){proof=false};H(10);Link("已下线",color=C.red){proof=false;w.act(obj("op" to "sourceSeen","id" to id,"confirmed" to true,"down" to true),"已排除")}}})
}

@Composable internal fun NewJob() {
    val w=W
    val scope=rememberCoroutineScope()
    val shared=rememberSaveable{ w.sharedText.also{ w.sharedText="" } }
    var pasted by rememberSaveable{mutableStateOf(shared)}
    var reading by remember { mutableStateOf(false) }
    var recognition by rememberSaveable{ mutableStateOf("") }
    var employer by rememberSaveable{mutableStateOf("")}
    var role by rememberSaveable{mutableStateOf("")}
    var url by rememberSaveable{mutableStateOf(Markets.cleanLink(shared))}
    var city by rememberSaveable{mutableIntStateOf(0)}
    var kind by rememberSaveable{mutableIntStateOf(0)}
    var direction by rememberSaveable{mutableStateOf(tracks.first())}
    var unit by rememberSaveable{mutableIntStateOf(0)}
    var low by rememberSaveable{mutableStateOf("")}
    var high by rememberSaveable{mutableStateOf("")}
    var days by rememberSaveable{mutableStateOf("")}
    var months by rememberSaveable{mutableStateOf("")}
    var summary by rememberSaveable{mutableStateOf("")}
    var requirements by rememberSaveable{mutableStateOf("")}
    var end by rememberSaveable{mutableStateOf("")}
    val enabled=employer.isNotBlank()&&role.isNotBlank()&&hostSafe(url.trim())&&summary.isNotBlank()&&requirements.isNotBlank()
    fun fill(item:Obj) {
        val j=Job(item)
        if(j.company.isNotBlank())employer=j.company.take(72)
        if(j.role.isNotBlank())role=j.role.take(82)
        if(j.url.isNotBlank())url=j.url
        if(j.city in cities)city=cities.indexOf(j.city)
        if(j.track in tracks)direction=j.track
        kind=if(j.internship)0 else 1;unit=if(j.daily)0 else 1
        low=j.pay.first.takeIf{it>0}?.toString().orEmpty()
        high=j.pay.last.takeIf{it>0}?.toString().orEmpty()
        days=j.days.takeIf{it>0}?.toString().orEmpty()
        months=j.months.takeIf{it>0}?.toString().orEmpty()
        summary=item.s("summary");requirements=item.s("requires")
        end=item.s("deadline")
    }
    fun identify(){
        val source=pasted
        val link=Markets.cleanLink(url).ifBlank{Markets.cleanLink(source)}
        val local=Markets.preview(source)
        if(link.isEmpty()&&source.isBlank()){w.tip("请粘贴职位说明或完整的招聘链接");return}
        reading=true
        scope.launch{
            try {
                val result=if(link.isEmpty())null else withContext(Dispatchers.IO){
                    runCatching{Markets.parse(JobSearch.readPage(link),link)}.getOrNull()
                }
                if(result!=null&&Job(result).closed){recognition="这个职位已下线，建议跳过。";return@launch}
                if(result==null&&source.isNotBlank()||result!=null)fill(result?:local)
                if(link.isNotEmpty())url=link
                recognition=when{
                    result!=null->"已读到公开详情，请核对下方信息后保存。"
                    local.s("summary").isNotEmpty()->"已从文字提取线索，请核对城市、薪资和空缺字段。"
                    else->"原站需要登录或未提供完整信息。请复制职位描述，再从文字识别。"
                }
            } finally {reading=false}
        }
    }
    fun save(){
        val minimum=low.toIntOrNull()?:0
        val maximum=high.toIntOrNull()?:minimum
        if(maximum<minimum || minimum<0 || maximum>100000){w.tip("请检查薪资区间");return}
        if(end.isNotBlank() && dateOf(end)==null){w.tip("截止日期请写成 2027-01-08");return}
        val job=obj("company" to employer.singleLine(72),"role" to role.singleLine(82),"url" to Markets.cleanLink(url).ifBlank{url.trim()},
            "city" to cities[city],"type" to if(kind==0)"实习" else "正式","track" to direction,
            "unit" to if(unit==0)"天" else "月","pay" to listOf(minimum,maximum),
            "days" to (days.toIntOrNull()?:0).coerceIn(0,7),"months" to (months.toIntOrNull()?:0).coerceIn(0,36),
            "deadline" to end.trim(),"summary" to summary.singleLine(500),"requires" to requirements.singleLine(500))
        if(w.desk?.jobs?.any { Integration.sameListing(it,Job(localJob(job))) || Markets.board(job.s("url"))>=0&&Markets.cleanLink(it.url)==job.s("url") }==true){w.tip("这个岗位已在岗位库中");return}
        w.act(obj("op" to "import","job" to job),"已添加，招聘状态待核实"){w.pop()}
    }
    Page("添加岗位",foot={Action("保存到岗位库",Modifier.fillMaxWidth(),enabled=enabled&&!w.busy&&!reading){save()}}) {
        Panel {
            Field("公开招聘链接",url,{url=it;recognition=""},hint="智联、前程无忧或 BOSS 职位网址",keyboard=KeyboardType.Uri,limit=1400)
            Field("职位分享",pasted,{pasted=it;recognition="";Markets.cleanLink(it).takeIf{it.isNotEmpty()}?.let{link->url=link}},hint="粘贴招聘 App 里的岗位说明",multi=true,limit=8000)
            V(10)
            Action(if(reading)"正在识别…" else "识别并填入下方",Modifier.fillMaxWidth(),primary=false,enabled=!reading&&(url.isNotBlank()||pasted.isNotBlank())){ identify() }
            V(8)
            Info(recognition.ifBlank{"只检查公开职位页。遇到验证时用粘贴的文字识别，保存前可以修改。"})
        }
        V(14)
        Panel{
            Field("公司",employer,{employer=it},limit=72)
            Field("岗位",role,{role=it},limit=82)
            V(10);Segments(cities,city){city=it}
            V(10);Segments(listOf("实习","正式"),kind){kind=it;unit=it}
            V(12);Choice(tracks,direction){direction=it}
        }
        V(14)
        Panel {
            T("薪资和时间",17,C.ink,Semi)
            V(10);Segments(listOf("元 / 天","元 / 月"),unit){unit=it}
            V(8)
            Row {Field("最低",low,{low=it.filter(Char::isDigit)},Modifier.weight(1f),"待定",keyboard=KeyboardType.Number,limit=6);H(10)
                Field("最高",high,{high=it.filter(Char::isDigit)},Modifier.weight(1f),"同最低",keyboard=KeyboardType.Number,limit=6)}
            if(kind==0)Row{Field("每周天数",days,{days=it.filter(Char::isDigit)},Modifier.weight(1f),"未知留空",keyboard=KeyboardType.Number,limit=1);H(10)
                Field("持续月数",months,{months=it.filter(Char::isDigit)},Modifier.weight(1f),"未知留空",keyboard=KeyboardType.Number,limit=2)}
            Field("投递截止",end,{end=it},hint="如 2027-01-08，未知留空",limit=10)
        }
        V(14)
        Panel {
            Field("工作内容",summary,{summary=it},hint="粘贴或概括招聘原文",multi=true,limit=500)
            Field("任职要求",requirements,{requirements=it},hint="学历、经验、资格证或技能要求",multi=true,limit=500)
            Info("系统按文字提取线索，保留来源供复查。手动录入的邮箱不能用于批量发送。")
        }
    }
}
