package dev.career.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.floor

private fun hoursText(value:Double)=if(value%1.0==0.0)value.toInt().toString() else String.format(Locale.ROOT,"%.2f",value).trimEnd('0')

@Composable internal fun Skills(){
    val d=D
    val w=W
    val all=remember(d){d.skills()}
    val p=d.plan
    val total=floor(p.daysToStudy*p.hours).toInt()
    val planned=all.filter { !it.known && it.fits }
    var tab by rememberSaveable{mutableIntStateOf(0)}
    val list=when(tab){
        0 -> planned
        1 -> all.filter{!it.known&&!it.fits}
        else -> all.filter{it.known}
    }
    val sample=all.flatMap { it.rows }.distinctBy{it.j.id}.size
    Page("技能",tools={CircleAction(R.drawable.ic_timer,"学习预算"){w.goto("profile","偏好")}}){
        Panel{
            T("未来 "+p.daysToStudy+" 天",14,C.gray,Med)
            V(4)
            Row(verticalAlignment=Alignment.CenterVertically){
                T("$total 小时",30,C.ink,Bold,Modifier.weight(1f));H(6)
                T("每天 "+hoursText(p.hours)+" 小时",14,C.blue,Med)
            }
            V(8)
            val top=planned.firstOrNull()
            if(top!=null){
                val count=top.unlock
                T("先学 "+top.name+"，预计 "+top.hours+" 小时。"+if(count>0)"有 $count 个岗位只差这项技能。" else "先看哪些岗位来得及准备。",15,C.ink,Med)
                V(12)
                ProgressBar(top.hours,total,C.blue)
                V(8)
                Row(verticalAlignment=Alignment.CenterVertically){
                    T("还可安排 "+(total-top.hours).coerceAtLeast(0)+" 小时",13,C.gray,modifier=Modifier.weight(1f))
                    Link("查看练习",true){w.goto("lesson",top.name)}
                }
            }else Info("从最近 30 天的岗位提取学习需求，学历、资质和年限单独判断。")
        }
        V(19);Header("岗位需求",if(sample>0)"近 30 天 · $sample 岗" else null)
        Segments(listOf("短期可学","需长期准备","已有基础"),tab,Modifier.fillMaxWidth()){tab=it}
        V(12)
        if(list.isEmpty())Empty(if(all.isEmpty())"暂无近期岗位" else "这一组暂无技能",if(all.isEmpty())"添加岗位后会根据真实需求更新。" else "可以查看其他能力分组。",if(all.isEmpty())"添加岗位" else ""){w.goto("add")}
        else{
            val max=list.maxOf{it.count}.coerceAtLeast(1)
            Column(Modifier.panel){
                list.forEachIndexed { i,s->
                    Column(Modifier.fillMaxWidth().press{w.goto("lesson",s.name)}.padding(horizontal=18.dp,vertical=16.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            T(s.name,16,C.ink,Semi,Modifier.weight(1f));H(12)
                            T(s.count.toString()+" 个岗位",14,C.ink,Med);H(5);Glyph(R.drawable.ic_chevronright,C.gray,15)
                        }
                        V(8)
                        T(s.subtitle+if(s.unlock>0)" · 可拓展 "+s.unlock+" 岗" else "",13,C.gray)
                        V(11)
                        ProgressBar(s.count,max,when{ s.known->C.good;s.supervised->C.caution;else->C.blue })
                    }
                    if(i!=list.lastIndex)DividerLine()
                }
            }
            V(9)
            Info("按岗位、公司与城市去重。仅一项可补缺口且能在截止前完成，才计入可拓展岗位。",Modifier.padding(horizontal=5.dp))
        }
        V(8)
        Link("请 ChatGPT 帮我排学习计划",true){w.goto("assistant","","study")}
    }
}

@Composable private fun ProgressBar(amount:Int,total:Int,tint:Color) {
    Box(Modifier.fillMaxWidth().height(5.dp).background(C.faint,pill)){
        Box(Modifier.fillMaxWidth((amount.toFloat()/total.coerceAtLeast(1)).coerceIn(0f,1f)).fillMaxHeight().background(tint,pill))
    }
}
@Composable internal fun Lesson(id:String){
    val w=W
    val d=D
    val s=remember(d,id){d.skills().firstOrNull{it.name==id}}
    if(s==null){Page("技能详情",compact=true){Empty("近期岗位没有这项要求","请刷新技能列表后重试。")};return}
    val quiz=s.guide.arr("quiz")
    val q=quiz.optJSONArray(1)
    val tasks=s.guide.items("tasks")
    val fact=d.plan.fact(s.name)
    var answer by rememberSaveable(id){ mutableIntStateOf(if(s.passed)quiz.optInt(2,-1) else -1) }
    var failed by rememberSaveable(id){ mutableStateOf(false) }
    var proof by rememberSaveable(id){mutableStateOf(s.learning.s("proof"))}
    var bits by rememberSaveable(id){mutableStateOf(tasks.indices.joinToString(""){if(it.toString() in s.learning.items("done"))"1" else "0"})}
    val done=tasks.indices.filter {bits.getOrNull(it)=='1'}
    val canTest=!s.supervised&&q!=null&&q.length()>1&&tasks.isNotEmpty()
    val enough=proof.trim().length>=6 && done.size==tasks.size && answer>=0
    fun save(pass:Boolean) {
        if(pass && (!enough||!canTest)){w.tip("请先完成练习、验收记录和自测");return}
        if(pass && answer!=quiz.optInt(2,-1)){failed=true;return}
        val keep=pass || (s.passed && enough && answer==quiz.optInt(2,-1))
        w.act(obj("op" to "learn","name" to id,"done" to done,"proof" to proof.trim(),"passed" to keep,"answer" to answer),
            if(keep)"已通过自测，求职经历保持原样" else "学习进度已保存"){w.pop()}
    }
    Page(id,compact=true,foot=if(tasks.isEmpty())null else ({
        Action("保存进度",Modifier.weight(1f),primary=!canTest,enabled=!w.busy){save(false)}
        if(canTest){H(10);Action("提交自测",Modifier.weight(1f),enabled=!w.busy&&enough){save(true)}}
    })){
        Panel {
            PairRow("目前水平",fact?.s("level")?:when{s.passed->"已通过自测";d.plan.known(id)->"有相关经历";else->"暂无经历依据"})
            PairRow("准备时间",s.subtitle)
            PairRow("岗位需求",s.count.toString()+" 个")
            PairRow("可拓展",s.unlock.toString()+" 个",C.blue)
            fact?.let { V(8);Info(it.s("text")) }
            if(s.supervised){V(9);Info("这项能力需要专业带教或资质。线上练习不会计入独立工作经历。")}
        }
        if(tasks.isNotEmpty()){
            V(17);Header("练习",done.size.toString()+" / "+tasks.size)
            Panel{
                tasks.forEachIndexed{index,t->
                    Option(t,index in done){
                        val a=bits.toCharArray();a[index]=if(it)'1' else '0';bits=String(a)
                    }
                }
            }
            V(17);Header("作品验收")
            Panel{
                T(s.guide.s("check"),15,C.ink,leading=1.6f);V(12)
                Field("记录作品和核对结果",proof,{proof=it},multi=true,limit=400,hint="至少 6 个字，不要粘贴内部资料")
            }
            if(canTest){
                V(17);Header("自测")
                Panel{
                    T(quiz.optString(0),16,C.ink,Semi)
                    V(10)
                    repeat(q.length()){i->
                        Row(Modifier.fillMaxWidth().press{answer=i;failed=false}.padding(vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
                            Glyph(if(answer==i)R.drawable.ic_circlecheck else R.drawable.ic_circle,if(answer==i)C.blue else C.gray,22)
                            H(12);T(q.optString(i),15,if(answer==i)C.blue else C.ink,modifier=Modifier.weight(1f))
                        }
                    }
                    if(failed){V(8);T("再看一遍验收标准，重新选一个答案。",14,C.caution)}
                    V(8);Info("通过自测可以调整岗位建议，简历只引用你在档案中确认的经历。")
                }
            }
        }
        if(s.rows.isNotEmpty()){
            V(17);Header("相关岗位")
            val late=s.rows.filter{ it.j.end!=null && !s.known && s.hours>it.usefulHours }
            if(late.isNotEmpty()){
                Info(late.take(3).joinToString("、"){it.j.company}+"等岗位可能来不及补齐。请核对截止日。")
                V(8)
            }
            Jobs(s.rows)
        }
    }
}
