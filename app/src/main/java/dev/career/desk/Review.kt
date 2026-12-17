package dev.career.desk

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.io.File

@Composable internal fun JobMaterials(id:String){
    val w=W;val d=D
    val a=d.row(id)?:return
    val context=LocalContext.current
    val job=a.j
    val doc=remember(a){Resume(a)}
    val reason=runCatching { doc.validate() }.exceptionOrNull()?.message
    var ix by rememberSaveable{mutableIntStateOf(if(job.contact.isNotBlank())0 else 1)}
    Page("求职材料",subtitle=job.company+" · "+job.role,foot={
        if(reason!=null)Action("完善档案",Modifier.weight(1f)){w.goto("profile",if(d.plan.name.isBlank())"资料" else "经历")}
        else Action("预览简历",Modifier.weight(1f),false,R.drawable.ic_filetext,enabled=!w.busy){w.preview(id)}
        when{
            a.batch.isNotBlank() ->Action("查看批次",Modifier.weight(1f)){w.goto("batch",a.batch)}
            a.contactReady && a.stage=="待投递" ->Action("核对邮件",Modifier.weight(1f),enabled=reason==null){w.selection=setOf(id);w.goto("review")}
            a.eligible ->Action("加入投递",Modifier.weight(1f),enabled=!w.busy){w.queue(listOf(id))}
            else ->Action("招聘页面",Modifier.weight(1f)){w.link(context,job.url)}
        }
    }) {
        Segments(listOf("邮件","招呼","简历","面试"),ix){ix=it}
        V(16)
        if(reason!=null){
            Panel {
                T(reason,15,C.caution,Med)
                V(6);Info("下方是内容草稿，补全个人资料后方可生成简历。")
            }
            V(14)
        }
        AnimatedContent(ix,label="material type"){selected->
            Column{
                when(selected){
                    0->{
                        Panel{
                            T("收件人",13,C.gray);V(5)
                            SelectionContainer{T(job.contact.ifBlank { "未公布邮箱，请在招聘平台沟通" },15,C.ink,Med)}
                            V(15);DividerLine(0);V(13);T("主题",13,C.gray);V(5)
                            SelectionContainer{T(doc.subject,16,C.ink,Semi)}
                            if(job.raw.s("subject").isNotBlank()){V(6);Info("已按招聘原文的标题格式填写。")}
                            V(15);DividerLine(0);V(14)
                            SelectionContainer{T(doc.body,15,C.ink,leading=1.68f)}
                            V(13)
                            Row(horizontalArrangement=Arrangement.spacedBy(21.dp)){
                                Link("复制主题"){w.copy(context,doc.subject)}
                                Link("复制正文"){w.copy(context,doc.body)}
                            }
                        }
                        V(15);Info("附件  "+doc.filename,Modifier.padding(horizontal=4.dp))
                    }
                    1->{
                        Panel{
                            T("打招呼",17,C.ink,Semi);V(11)
                            SelectionContainer{T(doc.talk,16,C.ink,leading=1.65f)}
                            V(18)
                            Action("复制沟通内容",Modifier.fillMaxWidth(),icon=R.drawable.ic_copy,enabled=reason==null){w.copy(context,doc.talk)}
                            V(7)
                            Link("打开对应岗位",true){w.link(context,job.url)}
                        }
                        V(12);Info("请在招聘 App 中检查后自行发送。",Modifier.padding(horizontal=5.dp))
                    }
                    2->{
                        Panel{
                            T("针对本岗位的取舍",17,C.ink,Semi);V(10)
                            Info("优先展示与"+job.track+"相关的已确认事实。")
                            if(doc.facts.isEmpty()){V(12);Info("还没有可写入的经历。")}
                            doc.facts.forEachIndexed { i,f->
                                V(13);DividerLine(0);V(12)
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    T(f.s("title"),16,C.ink,Semi,Modifier.weight(1f))
                                    T(f.s("level"),13,if(f.s("level") in levels.take(2))C.good else C.caution,Med)
                                }
                                V(6);T(f.s("text"),14,C.gray,leading=1.58f)
                            }
                            V(9);Link("核对原始经历",true){w.goto("profile","经历")}
                        }
                    }
                    else -> doc.interview.forEachIndexed {i,(q,v)->
                        Panel{
                            T(q,17,C.ink,Semi);V(9);T(v,15,C.gray,leading=1.6f)
                        }
                        V(12)
                    }
                }
            }
        }
        V(10)
        Link("用 ChatGPT 进一步适配",true){w.goto("assistant",id,"resume")}
    }
}

private fun raster(context:Context,p:Attachment):Bitmap {
    val file=File.createTempFile("view-",".pdf",context.cacheDir)
    try {
        file.writeBytes(p.bytes)
        val descriptor=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)
        PdfRenderer(descriptor).use { doc->
            check(doc.pageCount==1)
            doc.openPage(0).use { page->
                val image=Bitmap.createBitmap(page.width*2,page.height*2,Bitmap.Config.ARGB_8888)
                image.eraseColor(android.graphics.Color.WHITE)
                page.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return image
            }
        }
    }finally{file.delete()}
}
@Composable internal fun ReadPdf() {
    val w=W
    val packet=w.resumePreview?:return
    val context=LocalContext.current
    val target=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri->uri?.let{w.exportFile(it,packet)}}
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var problem by remember {mutableStateOf(false)}
    var large by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(packet) {
        runCatching {withContext(Dispatchers.IO){raster(context,packet)}}.onSuccess {bitmap=it}.onFailure { problem=true }
    }
    Page("预览简历",compact=true,foot={
        Action("保存 PDF",Modifier.fillMaxWidth(),icon=R.drawable.ic_filedown){target.launch(packet.filename)}
    }){
        V(12)
        T(packet.filename,15,C.ink,Med,lines=3);V(6)
        Info("单页 · "+(packet.bytes.size/1024)+" KB · 点按放大")
        V(16)
        val b=bitmap
        if(b!=null) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val width=maxWidth
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Image(b.asImageBitmap(),"单页简历",Modifier.width(if(large)width*1.83f else width)
                        .aspectRatio(b.width.toFloat()/b.height).clip(RoundedCornerShape(5.dp)).clickable{large=!large},
                        contentScale=ContentScale.FillWidth,filterQuality=FilterQuality.High)
                }
            }
        } else if(problem)Info("无法渲染预览，请保存后在手机查看。") else Info("正在渲染这一页…")
    }
}

@Composable internal fun Review(){
    val w=W
    val d=D
    val rows=remember(w.selection){w.selection.mapNotNull { d.row(it) }}
    var rev by remember {mutableIntStateOf(d.raw.i("rev"))}
    var ix by rememberSaveable{mutableIntStateOf(0)}
    var drafts by remember { mutableStateOf(rows.map {Resume(it).draft}) }
    var verified by remember {mutableStateOf(setOf<String>())}
    var confirm by remember {mutableStateOf(false)}
    if(rows.isEmpty()) {Page("预览批次"){Empty("没有选中岗位")};return}
    val a=rows[ix]
    val current=drafts[ix]
    val warning=runCatching {Resume(a).validate()}.exceptionOrNull()?.message
    val canCreate=rows.all {it.contactReady && it.stage=="待投递"} && w.paired && rev==d.raw.i("rev") &&
        drafts.map {it.to.lowercase()}.distinct().size==drafts.size &&
        drafts.all {it.id in verified && it.subject.isNotBlank() && it.body.length>=16} && !w.busy
    fun edit(v:Draft) {
        drafts=drafts.map {if(it.id==current.id)v else it}
        verified=verified-current.id
    }
    Page("预览邮件",subtitle="第 "+(ix+1)+" 封，共 "+rows.size+" 封",foot={
        if(ix>0)CircleAction(R.drawable.ic_chevronleft,"上一封",glass=false){ix--}
        if(ix<rows.lastIndex)Action("下一封",Modifier.weight(1f),false){ix++}
        Action("生成批次",Modifier.weight(1.2f),enabled=canCreate){confirm=true}
    }) {
        if(!w.paired){Panel{Info("登录私人空间后可生成供 ChatGPT 核对的批次。请在登录后的清单重新选择要投递的岗位。");Link("登录",true){w.goto("settings")}};V(13)}
        if(d.raw.i("rev")!=rev){
            Panel{Info("预览期间档案或岗位有更新，请退回检查后重新选择。")};V(12)
        }
        key(current.id) {
            Panel{
                T(a.j.role,19,C.ink,Semi);V(6);Info(a.j.company)
                V(12);PairRow("收件人",current.to)
                Field("主题",current.subject,{edit(current.copy(subject=it))},limit=235,readonly=a.j.raw.s("subject").isNotBlank())
                if(a.j.raw.s("subject").isNotBlank())Info("企业指定了主题格式。")
                Field("正文",current.body,{edit(current.copy(body=it))},multi=true,limit=3600)
                V(10)
                T("附件",13,C.gray);V(5);T(current.filename,15,C.ink,Med)
                Link("查看这份简历",true){w.preview(current.id)}
            }
            V(13)
            Panel{
                if(warning!=null)T(warning,14,C.red)
                Option("我已核对这封邮件",current.id in verified,"收件人、岗位、正文及附件均正确。",warning==null){
                    verified=if(it)verified+current.id else verified-current.id
                }
            }
        }
        V(12);Info("生成后仅保存材料，不会发送。请在 ChatGPT 查看并确认对应批次。")
    }
    if(confirm)Prompt("保存 ${drafts.size} 封待确认邮件","每个岗位会绑定单独的附件和校验值。批次创建后 24 小时内有效。","生成批次",
        dismiss={confirm=false}){confirm=false;w.makeBatch(drafts,rev)}
}

@Composable internal fun BatchView(code:String) {
    val w=W
    val b=D.raw.objects("batches").firstOrNull {it.s("code")==code}?:return
    val context=LocalContext.current
    val items=b.objects("list")
    val pending=items.any {it.s("status")=="待确认"}
    val stale=b.optLong("until")<System.currentTimeMillis()
    val ask="请读取我私人求职空间的批次 "+code+"，核对 "+b.s("hash").take(10)+"。逐封展示收件人、主题、正文和附件，告诉我当前状态。只预览，等待我在对话中另行确认，不要发送。"
    var cancel by remember {mutableStateOf(false)}
    Page("邮件批次",subtitle=code+" · "+stamp(b.optLong("created")),foot={
        if(pending) Action("取消批次",Modifier.weight(1f),false,danger=true){cancel=true}
        Action("复制预览请求",Modifier.weight(1.45f),enabled=pending&&!stale){w.copy(context,ask,"已复制，请在 ChatGPT 中预览")}
    }) {
        if(stale && pending)Info("批次已过期，请先取消再生成。")
        else if(pending)Info("在 "+stamp(b.optLong("until"))+" 前，复制请求到 ChatGPT 核对。只有你在对话中明确确认这一批后，才能逐封发送。")
        else Info("每封邮件的发送结果单独记录。")
        V(16)
        items.forEach { m->
            Panel{
                T(m.s("company"),18,C.ink,Semi)
                V(9)
                PairRow("岗位",m.s("role"))
                PairRow("状态",m.s("status"),C.blue)
                PairRow("收件人",m.s("to"))
                PairRow("主题",m.s("subject"))
                PairRow("附件",m.s("filename"))
                V(7);DividerLine(0);V(12)
                SelectionContainer{T(m.s("body"),14,C.ink,leading=1.61f)}
                if(m.s("receipt").isNotBlank()){V(10);Info(m.s("receipt"))}
            }
            V(14)
        }
    }
    if(cancel)Prompt("取消待发邮件","已发送或正在发送的记录将保留。","确定取消",negative="保留批次",danger=true,dismiss={cancel=false}){
        cancel=false;w.act(obj("op" to "cancel","code" to code),"已取消待发部分")
    }
}
