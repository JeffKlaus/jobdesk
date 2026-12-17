'use client';
import {useState,useMemo,useRef,useEffect} from 'react';
import {CheckCircle2,BookOpen,ChevronRight,Clock,Check,Plus,Sparkles} from 'lucide-react';
import {dt,day,when,type Profile,type Learn,labels,levels,nums,cities,steps,inDays} from '@/lib/types';
import {lessons,lesson,known,timeBudget,type Ranked} from '@/lib/logic';
import {useDesk,Shell,Card,Line,JobRow,CheckBox,Field,Help,Blank,Label,Liquid,Spin,type Route} from './ui';

type Skill=ReturnType<typeof lessons>[number];
export function Skills({route}:{route:Route}){
 const {d,nav,byId,rows,now}=useDesk(),p=d.profile;
 const skills=useMemo(()=>lessons(d,now),[d,now]);
 const [mode,to]=useState(route.id?3:0);
 const selected=byId.get(route.id||'');
 const available=timeBudget(p,undefined,now),allWords=['可练习','待验证','已有基础',...(selected?['本岗位']:[])];
 const short=skills.filter(v=>!v.known&&v.item.hours>0&&v.item.hours<=available&&!v.item.lab);
 const handsOn=skills.filter(v=>!v.known&&!short.includes(v));
 const list=mode===0?short:mode===1?handsOn:mode===2?skills.filter(v=>v.known):skills.filter(v=>selected?.j.skills.includes(v.s));
 const recent=rows.filter(a=>a.j.first>=now-30*86400000&&!a.expired);
 const hard=recent.filter(a=>a.no.length&&a.no.some(q=>/英语|证书|学历|届别|毕业|工作|年岗位|专业不/.test(q)));
 const count=skills[0]?.total||0;
 const planned:Skill[]=[];let h=0;
 for(const s of short){if(s.n&&h+s.item.hours<=available){planned.push(s);h+=s.item.hours}}
 return <Shell title="技能提升" className="splitView skills" wide actions={<button className="soft tiny" onClick={e=>nav('profile',{tab:'偏好'},e.currentTarget)}>学习预算</button>}>
  <aside className="sidebar" data-scroll="plan">
   <div className="kicker">近 30 天 · {count} 个岗位</div>
   <h2 className="largeTitle">{p.studyDays} 天，{available} 小时</h2>
   <p className="muted">每天 {p.hours} 小时。根据近期收录的有效岗位去重统计，已排除隐藏和存在硬性冲突的岗位。</p>
   {planned.length>0&&<div className="path">
    <h4>建议顺序 · 共 {h} 小时</h4>
    {planned.map((v,i)=>{const start=planned.slice(0,i).reduce((a,b)=>a+b.item.hours,0);
     return <button key={v.s} className="pathItem" onClick={e=>nav('lesson',{id:v.s},e.currentTarget)}><span className="stepNumber">{i+1}</span><span className="grow"><b>{v.s}</b><small>第 {1+Math.floor(start/p.hours)}～{Math.ceil((start+v.item.hours)/p.hours)} 天</small></span><ChevronRight size={16}/></button>})}
   </div>}
   <div className="explain"><p className="hint">这是短期练习时间估计。岗位数量表示出现该要求的次数，完成自测不能代替工作经验或正式认证。</p></div>
  </aside>
  <div className="reader" data-scroll="skills">
   <div className="readerBar"><Liquid labels={allWords} value={mode} name="准备程度" className="miniRail" onPick={to}/></div>
   <div className="subscene" key={mode}>
    {mode===3&&selected&&<div className="sectionHeading"><div><h2>{selected.j.company}</h2><p>{selected.j.role} · 按截止日期最多可安排 {selected.h} 小时</p></div></div>}
    {!list.length&&<Blank title="暂无该类技能" note="新岗位入库或档案变更后会重新计算。"/>}
    {list.map(v=>{
     const feasible=!v.known&&!v.item.lab&&v.item.hours>0&&v.item.hours<=available;
     const progress=v.plan?.done?.length||0;
     return <button className="skillButton card" key={v.s} onClick={e=>nav('lesson',{id:v.s},e.currentTarget)}>
      <div className="controlRow"><h3>{v.s}</h3><span>{v.known?(v.plan?.passed?'自测已完成':'已有经历'):v.item.lab?'需带教或核实':v.item.hours?v.item.hours+' 小时 · 约 '+v.days+' 天':'时长待估'}</span></div>
      <p>{p.facts.find(f=>f.title===v.s)?.level||v.item.base}</p>
      <div className="skillBar"><i style={{width:(v.total?v.n/v.total*100:0)+'%'}}/></div>
      <div className="controlRow"><small>{v.n} 个岗位涉及{feasible?' · 仅差此项 '+v.unlock.length+' 个':''}</small>
      <span>{progress?progress+' / '+v.item.tasks.length+' 项练习':v.known?'查看依据':'查看计划'}<ChevronRight size={14}/></span></div>
     </button>
    })}
    {mode===1&&<Card title="单独处理的门槛"><p>学历、从业年限、毕业届别及必需证书不折算成练习时间。</p>
     {hard.length?hard.map(a=><Line title={a.j.company+' · '+a.j.role} note={a.no[0]} key={a.j.id} onClick={el=>nav('detail',{id:a.j.id},el)}/>):<p className="hint">本期没有对应的硬性冲突。</p>}</Card>}
   </div>
  </div>
 </Shell>
}
export function LessonPage({route}:{route:Route}){
 const {d,nav,act,notice,busy,now}=useDesk();
 const skill=lessons(d,now).find(l=>l.s===route.id);
 const [tasks,check]=useState(skill?.plan?.done||[]),[proof,write]=useState(skill?.plan?.proof||''),[ans,pick]=useState(skill?.plan?.passed?skill.item.quiz[2]:-1);
 const [marked,mark]=useState(!!skill?.plan?.passed);
 if(!skill)return <Shell title="练习计划"><Blank title="该项目已不在近期需求中"/></Shell>;
 const {item,plan,s,rows,unlock}=skill,full=tasks.length===item.tasks.length;
 const save=(pass=false)=>act({op:'learn',name:s,proof,done:tasks,passed:pass,answer:ans},pass?'已标记为通过自测，简历不会自动添加技能':'练习进度已保存').catch(()=>{});
 const before=d.profile.facts.find(f=>f.title===s);
 return <Shell title="练习计划" sub={s}>
  <div className="sectionHeading"><div><h2>{s}</h2><p>{skill.n} 个岗位涉及 · {item.lab?'需要带教或额外验证':item.hours+' 小时 · 预计 '+skill.days+' 天'}</p></div><Help kind="技能规划" prompt={'请根据近 30 天的真实岗位，为“'+s+'”准备适合我基础的练习和验收。每天 '+d.profile.hours+' 小时，优先考虑截止时间和可交付的作品。'}/></div>
  <Card title="当前基础"><p>{before?before.level+' · '+before.text:item.base}</p>
   {plan?.passed&&<p className="hint">已通过本地自测。不等同于熟练掌握，未自动写入简历。</p>}
   {item.lab&&<p className="warning">仅可记录准备过程，无法通过线上自测认定能独立完成。</p>}
  </Card>
  <Card title="练习任务" aside={<span className="tinyText">{tasks.length} / {item.tasks.length}</span>}>
   <div className="taskList">{item.tasks.map((t,i)=><CheckBox key={t} value={tasks.includes(i)} onChange={v=>{check(v?[...tasks,i]:tasks.filter(n=>n!==i));mark(false)}}>{t}</CheckBox>)}</div>
   <div className="queries"><h4>验收标准</h4><p>{item.check}</p></div>
   <Field name="成果记录"><textarea maxLength={400} value={proof} rows={3} onChange={e=>{write(e.target.value);mark(false)}} placeholder="写下作品名、检查结果和还需要核实的步骤。请勿粘贴原始公司资料。"/></Field>
  </Card>
  <Card title="自测"><p>{item.quiz[0]}</p>
   <div className="quiz">{item.quiz[1].map((v,i)=><label key={i} className="checkBox"><input type="radio" name="quiz" checked={ans===i} onChange={()=>{pick(i);mark(false)}}/><span>{v}</span></label>)}</div>
   {marked&&<p className="hint">{ans!==item.quiz[2]?'答案还需要检查，请对照验收要求再想一想。':'回答正确。'+(!full?'请完成上面的练习。':proof.trim().length<6?'请记录可核对的成果。':'')}</p>}
   <div className="buttonRow">
    <button className="soft" disabled={busy} onClick={()=>save(!!plan?.passed&&full&&proof.trim().length>=6&&ans===item.quiz[2])}>保存练习进度</button>
    {marked&&ans===item.quiz[2]&&!item.lab?<button className="solid" disabled={!full||proof.trim().length<6||busy} onClick={()=>save(true)}>记录通过自测</button>:<button className="solid" disabled={ans<0} onClick={()=>mark(true)}>检查答案</button>}
   </div>
  </Card>
  <Card title="岗位与截止时间">{!rows.length?<p>没有近期符合条件的岗位。</p>:rows.map(a=>
    <Line title={a.j.company+' · '+a.j.role} key={a.j.id}
    note={(a.j.deadline?dt(a.j.deadline)+' 截止':'截止日未知')+' · '+(item.lab?'需额外验证':a.h<item.hours?'按当前安排来不及':unlock.includes(a)?'仅剩这项可练习的缺口':a.gaps.length>1?'另有其他能力待核实':'仍需核对其他条件')}
    onClick={el=>nav('detail',{id:a.j.id},el)}/>)}</Card>
 </Shell>
}
