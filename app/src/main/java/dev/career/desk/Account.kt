package dev.career.desk

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray

@Composable internal fun Account(){
    val w=W
    val d=D
    val p=d.plan
    val title=p.name.ifEmpty{"我的档案"}
    val source=when {w.paired->"已同步"; w.cloud->"离线副本";else->"仅本机"}
    Page("我的",tools={
        CircleAction(R.drawable.ic_slidershorizontal,"同步与设置"){w.goto("settings")}
    }){
        Panel(Modifier.press { w.goto("profile","资料") }){
            Row(verticalAlignment=Alignment.CenterVertically){
                T(title,24,C.ink,Bold,Modifier.weight(1f))
                T("编辑",15,C.blue,Med);H(2);Glyph(R.drawable.ic_chevronright,C.blue,15)
            }
            V(7)
            T(p.edu.ifBlank { "补充专业和教育经历，生成定向简历" },15,C.gray)
            V(15)
            T(p.start.replace("-"," 年 ")+" 月起  ·  每周 "+p.days+" 天",15,C.ink,Med)
            V(4)
            T(p.citiesEnabled.joinToString("、"),14,C.gray)
        }
        V(19);Header("求职档案")
        Column(Modifier.panel) {
            NavRow("经历与技能","按实际参与程度写进简历",R.drawable.ic_filetext,p.facts.size.toString()+" 项"){w.goto("profile","经历")}
            NavRow("求职偏好","城市、到岗时间与排除条件",R.drawable.ic_listfilter,p.raw.s("priority")){w.goto("profile","偏好")}
            NavRow("每月预算","房租、餐费与通勤",R.drawable.ic_wallet,last=true){w.goto("profile","预算")}
        }
        V(19);Header("数据与服务")
        Column(Modifier.panel) {
            NavRow("与 ChatGPT 协作",icon=R.drawable.ic_sparkles){w.goto("assistant")}
            NavRow("岗位来源",icon=R.drawable.ic_globe){w.goto("source")}
            NavRow("同步与设置",icon=if(w.paired)R.drawable.ic_cloudcheck else R.drawable.ic_cloud,value=source,last=true){w.goto("settings")}
        }
        if(!w.cloud && w.defaultSite.isNotEmpty()){
            V(16)
            Action("登录私人空间",Modifier.fillMaxWidth(),enabled=!w.busy){w.startLogin(w.defaultSite)}
            V(8);Info("使用个人账号同步电脑里的档案与投递进度。本机档案单独保留。",Modifier.padding(horizontal=5.dp))
        }
    }
}

private val sections=listOf("资料","经历","偏好","预算")
private val costs=listOf("rent" to "房租","food" to "餐费","travel" to "通勤")
private fun validatePlan(p:Obj,cloud:Boolean):String? {
    val plan=Plan(p)
    val yearMonth=Regex("\\d{4}-(0[1-9]|1[0-2])")
    if(!plan.start.matches(yearMonth)||!plan.grad.matches(yearMonth)||plan.grad<plan.start) return "请检查到岗与毕业月份，格式为年-月"
    if(plan.days !in 1..7 || plan.workDays !in 1..31)return "请检查每周及每月出勤天数"
    if(plan.hours !in .25..10.0 || plan.daysToStudy !in 1..90)return "每天可学 0.25 至 10 小时，学习周期为 1 至 90 天"
    if(p.s("mail").isNotEmpty()&&!p.s("mail").matches(Regex("[^\\s,;<>@]+@[^\\s,;<>@]+\\.[A-Za-z]{2,}"))) return "请检查邮箱格式"
    if(p.s("tel").isNotEmpty()&&!p.s("tel").matches(Regex("[\\d+() -]{7,26}")))return "请检查电话号码"
    if(cloud && (listOf("name","school","faculty","major","company","title","period").any{p.s(it).isBlank()}||plan.facts.isEmpty()))
        return "云端档案需要基本教育资料和至少一项真实经历"
    if(plan.facts.any{it.s("title").isBlank() || it.s("text").isBlank()})return "每项经历都需要标题和说明"
    if(plan.facts.distinctBy{it.s("title").trim()}.size!=plan.facts.size)return "请区分同名经历"
    if((listOf(plan.salary)+cities.flatMap{c->costs.map{(k,_)->p.o("costs").o(c).range(k)}}).any{it.first<0||it.last<it.first||it.last>100000})return "请检查各项预算和月薪的上下限"
    return null
}

@Composable internal fun EditProfile(id:String){
    val w=W
    val d=D
    val city=w.stack.lastOrNull { it.name=="profile" }?.filter.orEmpty()
    val original=rememberSaveable { d.plan.raw.toString() }
    var tab by rememberSaveable {mutableIntStateOf(sections.indexOf(id).coerceAtLeast(0))}
    var cityIndex by rememberSaveable{mutableIntStateOf(cities.indexOf(city).coerceAtLeast(0))}
    var draft by rememberSaveable { mutableStateOf(d.plan.raw.toString()) }
    val p=remember(draft){ Obj(draft) }
    val plan=Plan(p)
    fun put(objectToEdit:Obj,key:String,v:Any){ objectToEdit.put(key,if(v is Collection<*>)JSONArray(v) else v);draft=p.toString() }
    fun text(key:String,v:String){put(p,key,v)}
    fun count(key:String,v:String){put(p,key,v.toIntOrNull()?:0)}
    fun choose(key:String,label:String,on:Boolean){
        val options=p.items(key).toMutableSet()
        if(on)options.add(label)else options.remove(label)
        if(key=="cities"&&options.isEmpty()) {w.tip("至少选择一座城市");return}
        put(p,key,options)
    }
    Page("求职档案",compact=true,foot={
        Action("保存修改",Modifier.weight(1f),enabled=!w.busy){
            val error=validatePlan(p,w.cloud)
            when {
                error!=null -> w.tip(error)
                original!=d.plan.raw.toString() && d.plan.raw.toString()!=draft -> w.tip("资料有更新，返回后重新打开档案")
                else -> w.act(obj("op" to "profile","value" to p.cloneJson()),"求职档案已更新"){ w.pop() }
            }
        }
    }){
        Segments(sections,tab,Modifier.fillMaxWidth()){ tab=it }
        V(17)
        val calm=LocalLightMotion.current
        AnimatedContent(tab,transitionSpec={
            (fadeIn(tween(if(calm)85 else 210,40)) togetherWith fadeOut(tween(95))).using(SizeTransform(clip=false,sizeAnimationSpec={_,_->tween(if(calm)0 else 260,easing=Ease)}))
        },label="profile"){
            Column(Modifier.fillMaxWidth()){
                when(it){
                    0->{
                        Panel{
                            Field("姓名",plan.name,{text("name",it)},limit=30)
                            Field("手机",p.s("tel"),{text("tel",it)},keyboard=KeyboardType.Phone,limit=26)
                            Field("邮箱",p.s("mail"),{text("mail",it.trim())},keyboard=KeyboardType.Email,limit=150)
                        }
                        V(17);Header("教育背景")
                        Panel{
                            Field("学校",p.s("school"),{text("school",it)},limit=40)
                            Field("学院",p.s("faculty"),{text("faculty",it)},limit=40)
                            Field("专业",plan.major,{text("major",it)},limit=30)
                            SelectLine("学历",listOf("本科","硕士","博士"),plan.degree){text("degree",it)}
                            SelectLine("英语",listOf("尚未确认通过","已通过四级","已通过六级"),p.s("english")){text("english",it)}
                            Field("在校时间",p.s("education"),{text("education",it)},limit=32)
                            Field("主要课程",p.s("courses"),{text("courses",it)},multi=true,limit=130)
                            Field("其他说明",p.s("extra"),{text("extra",it)},multi=true,limit=190)
                        }
                    }
                    1->{
                        Panel{
                            Field("实习单位",p.s("company"),{text("company",it)},limit=55)
                            Field("实习岗位",p.s("title"),{text("title",it)},limit=35)
                            Field("实习时间",p.s("period"),{text("period",it)},limit=36)
                        }
                        V(16);Header("经历与技能")
                        Info("请按实际参与程度描述。练习、协助与课程接触会保留原有边界，尚待学习的内容不写入简历。",Modifier.padding(horizontal=4.dp))
                        V(12)
                        plan.facts.forEachIndexed { index,f ->
                            Panel{
                                Field("能力或任务",f.s("title"),{put(f,"title",it)},limit=32)
                                SelectLine("参与程度",levels,f.s("level")){ v->
                                    if(v==levels.last())f.put("include",false)
                                    put(f,"level",v)
                                }
                                Field("具体做过的事",f.s("text"),{put(f,"text",it)},limit=135,multi=true)
                                Option("用于生成简历",f.flag("include"),enabled=f.s("level")!=levels.last()){put(f,"include",it)}
                                Link("移除此项",color=C.red){
                                    p.arr("facts").remove(index);draft=p.toString()
                                }
                            }
                            V(12)
                        }
                        if(plan.facts.size<22)Action("添加经历",Modifier.fillMaxWidth(),primary=false,icon=R.drawable.ic_plus){
                            p.arr("facts").put(obj("title" to "","text" to "","level" to levels[1],"include" to false))
                            draft=p.toString()
                        }
                    }

                    2->{
                        Panel{
                            SelectLine("优先推荐",listOf("实习优先","正式优先","同等考虑"),p.s("priority")){text("priority",it)}
                            V(7)
                            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                                Field("到岗月份",plan.start,{text("start",it)},Modifier.weight(1f),hint="2027-01",limit=7)
                                Field("毕业月份",plan.grad,{text("grad",it)},Modifier.weight(1f),hint="2027-06",limit=7)
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                                NumberEntry("周出勤天数",plan.days,Modifier.weight(1f)){count("days",it)}
                                NumberEntry("每月计薪天数",plan.workDays,Modifier.weight(1f)){count("workdays",it)}
                            }
                            V(6);MoneyRange("正式岗税前月薪",plan.salary){lo,hi->put(p,"salary",listOf(lo,hi))}
                            Info("用于评估正式岗，实习优先看能否覆盖日常开销及学习机会。")
                        }
                        V(15);Header("目标城市")
                        Panel {
                            cities.forEach { cityName ->
                                Option(cityName,cityName in plan.citiesEnabled){choose("cities",cityName,it)}
                            }
                        }
                        V(15);Header("直接排除")
                        Panel {
                            listOf("纯销售","纯饲养","长期夜班").forEach { label->
                                Option(label,label in plan.filters){choose("hide",label,it)}
                            }
                        }
                        V(15);Header("学习与推荐")
                        Panel{
                            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                                var input by rememberSaveable { mutableStateOf(p.s("hours")) }
                                Field("每天小时数",input,{v->
                                    if(v.matches(Regex("\\d{0,2}(\\.\\d{0,2})?"))){
                                        input=v;put(p,"hours",v.toDoubleOrNull()?:0.0)
                                    }
                                },Modifier.weight(1f),keyboard=KeyboardType.Decimal,limit=5)
                                NumberEntry("最多准备天数",plan.daysToStudy,Modifier.weight(1f)){count("studyDays",it)}
                            }
                            Option("根据反馈调整推荐",p.flag("useFeedback"),"用收藏、跳过和投递记录微调同方向岗位的顺序。"){put(p,"useFeedback",it)}
                        }
                    }
                    else->{
                        Segments(cities,cityIndex,Modifier.fillMaxWidth()){ cityIndex=it }
                        val name=cities[cityIndex]
                        val c=p.o("costs").o(name)
                        V(16)
                        key(name){
                            Panel{
                                val total=costs.map{(k,_)->c.range(k)}.reduce{a,b->a+b}
                                T(name+"每月开销",15,C.gray,Med)
                                V(5);T(total.pretty()+" 元",27,C.ink,Bold)
                                V(10)
                                Info(if(c.flag("custom"))"使用自定预算。岗位注明免费食宿时，将扣除对应费用。" else "这是可调整的试算区间，并非实时房价。请按工作地点和实际开销修改。")
                                V(15);DividerLine(0)
                                costs.forEach{(k,label)->
                                    V(14)
                                    MoneyRange(label,c.range(k)){lo,hi->
                                        c.put("custom",true);put(c,k,listOf(lo,hi))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun SelectLine(label:String,options:List<String>,value:String,change:(String)->Unit){
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
        T(label,15,C.ink,Med,Modifier.weight(1f));H(10)
        Choice(options,value,change)
    }
}
@Composable private fun NumberEntry(label:String,number:Int,mod:Modifier,change:(String)->Unit){
    var value by rememberSaveable {mutableStateOf(number.toString())}
    Field(label,value,{ input->
        if(input.all { it.isDigit() }){value=input;change(input)}
    },mod,hint="0",keyboard=KeyboardType.Number,limit=7)
}
@Composable private fun MoneyRange(label:String,d:IntRange,apply:(Int,Int)->Unit){
    T(label,15,C.ink,Med);V(3)
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        NumberEntry("最低",d.first,Modifier.weight(1f)){apply(it.toIntOrNull()?:0,d.last)}
        NumberEntry("最高",d.last,Modifier.weight(1f)){apply(d.first,it.toIntOrNull()?:0)}
    }
}

@Composable internal fun Settings(){
    val w=W
    val context=LocalContext.current
    val reduced=LocalMotionSetting.current
    val prefs=remember { context.getSharedPreferences("settings",Context.MODE_PRIVATE) }
    var url by rememberSaveable { mutableStateOf(w.site.ifEmpty{w.defaultSite}) }
    var exporting by remember {mutableStateOf(false)}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {uri->if(uri!=null)w.exportFile(uri,null)}
    val read=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri->if(uri!=null)w.importFile(uri)}
    Page("同步与设置",compact=true){
        Header("私人空间")
        Panel {
            val paired=w.paired
            T(when{paired->"已连接";w.cloud->"使用离线副本";else->"本机档案"},20,C.ink,Bold)
            V(6)
            Info(when{
                paired->"最近同步于 "+stamp(w.lastRead)+"。在此空间保存的修改会同步到登录同一账号的设备。"
                w.cloud->w.networkNotice.ifEmpty{"暂时无法同步，重新登录或稍后再试。"}
                else->"本机资料加密保存在这台设备。连接私人空间后，将打开云端档案，本机资料仍然保留。"
            })
            if(url.isNotBlank() || w.defaultSite.isEmpty()){
                V(10)
                if(!w.cloud && w.defaultSite.isEmpty()) Field("私人网站地址",url,{url=it.trim()},hint="https://…chatgpt.site",keyboard=KeyboardType.Uri,limit=220)
                else SelectionContainer { T(url,13,C.gray) }
            }
            V(16)
            if(paired)Action("立即同步",Modifier.fillMaxWidth(),icon=R.drawable.ic_refreshcw,enabled=!w.busy){w.refresh()}
            else Action(if(w.cloud)"重新登录" else "登录私人空间",Modifier.fillMaxWidth(),enabled=url.isNotEmpty()&&!w.busy){w.startLogin(url)}
            if(url.isNotBlank()&&(w.cloud||w.defaultSite.isNotEmpty())){
                Link("在浏览器中打开",true){w.link(context,url)}
            }
            if(w.cloud)Link("退出并清除此设备上的云端副本",color=C.red){if(!w.busy)w.pendingLogout=true}
        }
        V(18);Header("资料备份")
        Column(Modifier.panel){
            NavRow("导出资料","保存一份 JSON 文件",R.drawable.ic_filedown,last=w.cloud){exporting=true}
            if(!w.cloud) {
                NavRow("导入本机档案","可从电脑网页版导出",R.drawable.ic_fileup){read.launch(arrayOf("application/json","text/plain","application/octet-stream"))}
                NavRow("恢复上次导入前的档案",icon=R.drawable.ic_archiverestore,last=true){w.undoImport()}
            }
        }
        V(18);Header("交互")
        Panel{
            Option("打开时更新岗位",w.autoLoad,"每天 08:00、20:00 后第一次打开或返回时检索。按北京时间划分，关闭应用后不会唤醒。"){ w.changeFeed(it) }
            DividerLine(0)
            Option("减弱动态效果",reduced.value,"保留淡入淡出，减少位移、回弹和折射。"){
                reduced.value=it;prefs.edit().putBoolean("reduce",it).apply()
            }
        }
        V(18)
        Column(Modifier.panel){
            NavRow("隐私与开源许可",icon=R.drawable.ic_shieldcheck,value="0.2.0",last=true){w.goto("licenses")}
        }
    }
    if(exporting) Prompt("导出私人资料","文件包含联系方式、投递记录和沟通摘要，保存后是明文。请保存在你信任的位置。","选择保存位置",dismiss={exporting=false}){
        exporting=false;save.launch("求职档案-"+moment().toLocalDate()+".json")
    }
}

@Composable internal fun Licenses(){
    val ctx=LocalContext.current
    val files=remember{ctx.assets.list("licenses").orEmpty().sorted()}
    var page by rememberSaveable{mutableStateOf("")}
    Page("隐私与开源许可",compact=true){
        Panel{
            T("你决定何时联系招聘方",17,C.ink,Semi);V(9)
            Info("岗位、截图和来信只作为参考。本应用不申请 Gmail 密码，也不会自动发信。邮件批次需另在 ChatGPT 逐项核对并确认，招聘平台消息由你亲自发出。")
            V(13)
            Info("本机数据使用 Android 密钥库加密。登录后只与指定的私人站点同步。原始简历、沟通截图和导出的明文文件请自行妥善保管。")
        }
        V(18);Header("开源组件")
        Column(Modifier.panel){
            files.forEachIndexed{ i,file->
                NavRow(file.substringBeforeLast("."),last=i==files.lastIndex){page=if(page==file)"" else file}
                if(page==file) {
                    val source=remember(file){ctx.assetText("licenses/$file")}
                    SelectionContainer{T(source,12,C.gray,modifier=Modifier.padding(17.dp),leading=1.52f)}
                }
            }
        }
    }
}
