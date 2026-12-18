'use client';
import {useEffect,useMemo,useState,useRef} from 'react';
import {ArrowUpRight,AtSign,Bookmark,Calendar,Check,CheckCircle,ChevronRight,Circle,ClipboardCheck,Clock,FileText,Inbox,Mail,MessageCircle,Paperclip,ScanText,Shield,Trash2,Upload,UserRound,ChartNoAxesColumn,SquarePen,X} from 'lucide-react';
import {day,dt,clock,when,type Desk,type Hist,type Step,type RecordInfo,steps,hrTypes,type Job,withHistory,needReview,performanceOf,payText} from '@/lib/types';
import {type Ranked,assessHR,alerts,active} from '@/lib/logic';
import {DatePick} from "./Picker";
import {Flow} from "./Motion";
import {letters,startText} from '@/lib/letters';
import {useDesk,Shell,Card,Liquid,Line,JobRow,Blank,Spin,Label,Copy,Source,CheckBox,Field,Select,Star,Help,short,timeTag,swatch,styleVars,type Route} from './ui';
const stages=['待投递','已投递','沟通中','已结束','邮件批次'];
const groupFor=(s:Step)=>['待投递'].includes(s)?0:s==='已投递'?1:['已沟通','面试'].includes(s)?2:3;
const latest=(a:Ranked)=>a.r.events[0]?.time||a.r.sentAt||0;

export function Activity({route}:{route:Route}){
 const {d,rows:all,byId,nav,act,busy,notice,chosen,choose,now}=useDesk();
 const city=route.city,rows=city?all.filter(a=>a.j.city===city):all;
 const batches=city?d.batches.filter(b=>b.list.some(j=>byId.get(j.id)?.j.city===city)):d.batches;
 const [interviews,onlyInterviews]=useState(route.tab==='面试');
 const groups=[0,1,2,3].map(k=>rows.filter(a=>withHistory(a.r)&&groupFor(a.r.stage)===k).sort((a,b)=>latest(b)-latest(a)));
 const [part,goto]=useState(()=>route.tab==='面试'?2:route.tab&&stages.indexOf(route.tab)>=0?stages.indexOf(route.tab):route.id&&byId.get(route.id)?.r.stage?groupFor(byId.get(route.id)!.r.stage):groups[0].length?0:groups[2].length?2:groups[1].length?1:0);
 const pane=useRef<HTMLDivElement>(null);
 const [pending,ask]=useState(''),[channel,setChannel]=useState('招聘平台'),[version,changeVersion]=useState('');
 const queue=groups[0],open=queue.filter(a=>!a.r.batch&&a.l!==3),available=open.filter(a=>a.j.contact&&a.j.health==='已核对'&&now-a.j.checked<=7*86400000);
 const selected=available.filter(a=>chosen.includes(a.j.id));
 const mailIds=selected.map(a=>a.j.id);
 const duplicates=new Set(selected.map(a=>a.j.contact.toLowerCase())).size<selected.length;
 const urgent=alerts(rows,now).filter(n=>byId.get(n.id)?.r.sentAt);
 const list=interviews&&part===2?groups[2].filter(a=>a.r.stage==='面试'):groups[part]||[];
 const menu=stages.map((s,i)=>({s,n:i===4?batches.length:groups[i].length}));
 const to=(i:number)=>{goto(i);onlyInterviews(false);ask('');if(pane.current)pane.current.scrollTop=0};
 function external(a:Ranked){ask(pending===a.j.id?'':a.j.id);setChannel(a.j.contact?'邮件自投':'招聘平台');changeVersion(letters(a.j,d.profile).variant)}
 useEffect(()=>{if(route.id)setTimeout(()=>document.getElementById('apply-'+route.id)?.scrollIntoView({block:'center'}),160)},[route.id]);
 const pick=(id:string)=>{if(!chosen.includes(id)&&selected.length>=8)return notice('一批最多预览 8 封邮件。');choose(chosen.includes(id)?chosen.filter(t=>t!==id):[...chosen,id])};
 return <Shell title={city?city+"投递":"投递进度"} className="splitView activity" wide actions={<button className="soft tiny" onClick={e=>nav('stats',{},e.currentTarget)}><ChartNoAxesColumn size={15}/>统计</button>}>
  <aside className="sidebar progressAside" data-scroll="stages">
   <h2 className="largeTitle">投递进度</h2>
   <div className="sidelist">{menu.map(({s,n},i)=><button key={s} onClick={()=>to(i)} aria-pressed={i===part}><span className="grow"><b>{s}</b></span><span>{n}</span></button>)}</div>
   <div className="stageLinks"><Line title="查看收藏" onClick={el=>nav('library',{id:'已收藏'},el)}/>
   <Line title="核对 HR 回复" note={'跟踪 '+rows.filter(a=>a.r.thread).length+' 个已投递邮件线程'} onClick={el=>nav('assistant',{tab:'邮件'},el)}/></div>
  </aside>
  <div className="reader" ref={pane} data-scroll="pipeline">
   <div className="sectionHeading">
    <div><h2>{city?city+' · ':''}{interviews?'面试邀请':stages[part]}</h2>
    <p>{part===0?'网站只准备材料，发信须在 ChatGPT 中另行确认。':part===1?'按最近投递时间排序。':part===2?'查看沟通记录，确认面试安排。':part===3?'保留结果与复盘记录。':'每个批次分别保留确认和投递结果。'}</p></div>
    {part===0&&available.length>0&&<button className="soft tiny" onClick={()=>choose(selected.length===Math.min(8,available.length)?[]:available.slice(0,8).map(a=>a.j.id))}>{selected.length===Math.min(8,available.length)?'取消全选':'全选邮件'}</button>}
   </div>
   <Flow value={part} order={part}>
   {part===4?batches.length?batches.map(b=>{
     const conf=b.list.filter(m=>m.status==='待确认').length,sent=b.list.filter(m=>m.status==='已发送').length;
     return <Card key={b.code}><Line title={b.code+' · '+b.list.length+' 封'} note={timeTag(b.created)+'\n'+b.list.map(m=>m.company).join('、')} right={<span className="tinyText">{conf?(b.until<now?'确认过期':conf+' 封待确认'):sent===b.list.length?'已发送':b.list.map(m=>m.status).join(' / ')}</span>} onClick={el=>nav('batch',{id:b.code},el)}/></Card>
   }):<Blank title="还没有邮件批次" note="在待投递中勾选有核实邮箱的岗位，核对简历和正文后生成。"/>:
   !list.length?<Blank title={['还没有待投递的岗位','还没有登记投递','暂时没有进行中的沟通','还没有结束的申请'][part]} note={['在岗位库多选，或在详情页加入投递。','招聘平台投递后，请在待投递中登记实际进度。','Gmail 只核对已投递的线程。招聘平台截图可在投递记录里分析。','已放弃、已录用和未通过的记录保留在这里。'][part]} button={part===0?<button className="solid" onClick={()=>nav('library')}>去岗位库</button>:undefined}/>:
   list.map(a=>{
    const {j,r}=a,c=letters(j,d.profile),alert=urgent.find(n=>n.id===j.id);
    const byMail=!!j.contact,can=available.includes(a),choice=mailIds.includes(j.id);
    return <Card className="trackCard" key={j.id}><div id={'apply-'+j.id} className="trackTitle">
      {part===0&&byMail&&!r.batch&&<button className="pick" role="checkbox" aria-label={'选择'+j.company} aria-checked={choice} disabled={!can} onClick={()=>pick(j.id)}>{choice?<CheckCircle size={22}/>:<Circle size={22}/>}</button>}
      <button className="rowBody" onClick={e=>nav('detail',{id:j.id},e.currentTarget)}>
       <span className="grow"><b>{j.company} · {j.role}</b><small>{j.city} · {part===0?byMail?'邮件投递':'平台或官网':r.channel+' · '+(r.sentAt?timeTag(r.sentAt):'未投递')}</small></span>
       {part===0?<Label a={a}/>:<span className="tinyText">{r.stage}</span>}<ChevronRight size={15}/></button>
     </div>
     {r.batch?<Line title="查看待处理批次" note={r.batch} onClick={el=>nav('batch',{id:r.batch},el)}/>:
      part===0?<>
       {byMail?<p className="hint">收件人　{j.contact}{!can?'　发信前请在详情中核对当前来源及硬性条件。':''}</p>:
        <div className="talkBox"><p>{c.talk}</p><Copy text={c.talk}>复制话术</Copy></div>}
       <div className="buttonRow">
        <button className="soft tiny" onClick={e=>nav('materials',{id:j.id},e.currentTarget)}><FileText size={14}/>材料</button>
        <Source a={a} text={byMail?'投递要求':'前往投递'} className={byMail?'soft tiny':'solid tiny'}/>
        <button className="soft tiny" onClick={()=>external(a)}>登记已投</button>
        <button className="subtle tiny" disabled={busy} onClick={()=>act({op:'stage',id:j.id,stage:'待处理'},'已移出待投递').catch(()=>{})}>移出</button>
       </div>
       {pending===j.id&&<div className="queries subscene"><h4>确认已在站外完成投递</h4>
        <p>仅登记进度，不发送简历。自行发出的邮件不会自动关联 Gmail。</p>
        <div className="formGrid"><Field name="渠道"><Select options={['招聘平台','邮件自投','单位官网','其他渠道']} value={channel} onChange={setChannel}/></Field>
        <Field name="简历版本"><input maxLength={70} value={version} onChange={e=>changeVersion(e.target.value)}/></Field></div>
        <div className="buttonRow"><button className="solid tiny" disabled={busy} onClick={async()=>{try{await act({op:'stage',id:j.id,stage:'已投递',ack:true,version,channel},'已登记投递');to(1)}catch{}}}>我已实际投递</button><button className="subtle tiny" onClick={()=>ask('')}>取消</button></div></div>}
      </>:<>
       {alert&&<p className={'hint'+(alert.urgent?' urgent':'')}>{alert.msg}</p>}
       {r.note&&<p className="note">{short(r.note,108)}</p>}
       <div className="buttonRow"><button className="solid tiny" onClick={e=>nav('inbox',{id:j.id},e.currentTarget)}>{r.sentAt?'沟通与跟进':'查看记录'}</button>
       {r.sentAt&&<button className="soft tiny" onClick={e=>nav('materials',{id:j.id},e.currentTarget)}>面试材料</button>}
       {r.file&&<a className="soft tiny" href={'/desk/pdf?sha='+r.file} target="_blank" rel="noreferrer">已存简历</a>}</div>
      </>}
    </Card>
   })}
   </Flow>
   {part===0&&available.length>0&&<div className="floatingRow"><span>{duplicates?'同一收件人请仅选一个岗位':'已选 '+selected.length+' 封邮件'}</span><button className="solid" disabled={!selected.length||duplicates||busy} onClick={e=>nav('review',{ids:mailIds},e.currentTarget)}>逐封预览</button></div>}
   <div className="onlyMobile stageLinks"><Line title="查看收藏" onClick={el=>nav('library',{id:'已收藏'},el)}/><Line title="核对 HR 回复" onClick={el=>nav('assistant',{tab:'邮件'},el)}/></div>
  </div>
 </Shell>
}


import {analyze,calendarFile,recognize} from '@/lib/chat';
function ReplyForm({a,done}:{a:Ranked;done:()=>void}){
 const {d,act,busy,notice}=useDesk(),{r,j}=a;
 const [raw,edit]=useState(''),[analysis,show]=useState<ReturnType<typeof analyze>>(),[summary,title]=useState(''),[reply,suggest]=useState('');
 const [kind,pick]=useState<string>(hrTypes[0]),[date,setDate]=useState(''),[status,say]=useState('');
 const input=useRef<HTMLInputElement>(null);
 const process=async(file?:File)=>{
  if(!file)return;
  try{const s=await recognize(file,say);edit(s);show(undefined);notice('请核对识别结果并删去无关内容')}
  catch(e:any){notice(e.message||'识别失败，请直接粘贴对话。')}finally{say('');if(input.current)input.current.value=''}
 };
 function judge(){
  const result=analyze(raw,j,d.profile);show(result);pick(result.kind);suggest(result.reply);title(result.meaning);setDate('')
 }
 async function save(){
  try{
   await act({op:'reply',id:j.id,summary:summary.trim().replace(/\s+/g,' '),reply,kind,date:kind==='面试邀请'?date:''},'已保存这条沟通摘要');
   done()
  }catch{}
 }
 return <Card title="记录新的 HR 回复" className="replyForm">
  <p className="hint">识别在这台设备上完成。先删去无关聊天与隐私信息，再分析。确认后仅保存沟通摘要、回复草稿和你选择的时间。</p>
  <Field name="只粘贴对方与这个岗位相关的内容">
   <textarea rows={5} maxLength={3000} placeholder="例如，对方询问每周能到岗几天…" value={raw} onChange={e=>{edit(e.target.value);show(undefined)}}/>
  </Field>
  <input hidden ref={input} type="file" accept="image/jpeg,image/png,image/webp" onChange={e=>process(e.target.files?.[0])}/>
  <div className="buttonRow">
   <button className="soft tiny" disabled={!!status} onClick={()=>input.current?.click()}>{status?<Spin/>:<ScanText size={15}/>}{status||'识别聊天截图'}</button>
   <button className="solid tiny" disabled={!!status||!raw.trim()} onClick={judge}>分析回复</button>
  </div>
  {analysis&&<div className="subscene replyResult">
   <h3>{analysis.kind} · {analysis.priority}</h3>
   {analysis.risk&&<div className="warning">涉及证件、账户、付款或验证码，请通过企业公开渠道核实。未生成快捷回复。</div>}
   <p>{analysis.meaning}</p>
   <p className="hint">这是本地关键词初判。请根据上下文更正分类和摘要。没有收到正式书面通知前，不自动标为录用。</p>
   <div className="formGrid">
    <Field name="沟通阶段"><Select value={kind} options={hrTypes} onChange={pick}/></Field>
    {kind==='面试邀请'&&<Field name="面试时间（北京，可待定）"><DatePick label="面试时间" mode="datetime-local" value={date} onChange={setDate}/></Field>}
    <Field name="要保存的摘要" full><textarea rows={2} value={summary} maxLength={400} onChange={e=>title(e.target.value)}/></Field>
    {!analysis.risk&&<Field name="拟回复内容" full><textarea rows={4} value={reply} maxLength={600} onChange={e=>suggest(e.target.value)}/></Field>}
   </div>
   <div className="buttonRow"><button className="solid" disabled={busy||!summary.trim()} onClick={save}>保存沟通记录</button>
    {reply&&!analysis.risk&&<Copy text={reply}>复制草稿</Copy>}</div>
  </div>}
 </Card>
}

export function Conversation({a}:{a:Ranked}){
 const {d,nav,act,notice,busy}=useDesk(),{j,r}=a;
 const [add,setAdd]=useState(false),[date,stamp]=useState(r.date),[phase,change]=useState<Step>(r.stage),[might,ask]=useState(false);
 useEffect(()=>{change(r.stage);stamp(r.date)},[r.stage,r.date]);
 const follow='您好，我是'+d.profile.name+'，此前申请了贵单位的'+j.role+'。想请问目前的招聘进度，是否需要我补充其他材料？谢谢！';
 return <Shell title="沟通与跟进" sub={j.company} actions={r.sentAt>0?<button className="solid tiny" onClick={()=>setAdd(!add)}>{add?'收起':'记回复'}</button>:undefined}>
  <div className="sectionHeading"><div><h2>{j.role}</h2><p>{j.company} · {r.stage}{r.sentAt?' · '+r.channel:''}</p></div><Source a={a}/></div>
  {add&&<ReplyForm a={a} done={()=>setAdd(false)}/>}
  {r.sentAt>0&&<Card title="当前进度">
    <div className="controlRow">
     <Select label="修改投递状态" options={['已投递','已沟通','面试','录用','未通过','已放弃']} value={phase} onChange={change}/>
     <button className="soft tiny" disabled={phase===r.stage||busy} onClick={()=>act({op:'stage',id:j.id,stage:phase},'已更新状态').catch(()=>{})}>更新状态</button>
    </div>
    {r.thread&&<Line title="已关联 Gmail 线程" note="只跟踪这个岗位已核实的来信。" onClick={el=>nav('assistant',{tab:'邮件'},el)}/>}
    {(r.stage==='面试'||phase==='面试')&&<div className="queries">
     <Field name="面试时间（北京时间）"><DatePick label="面试时间" mode="datetime-local" value={date} onChange={stamp}/></Field>
     <div className="buttonRow"><button className="solid tiny" disabled={busy||date===r.date} onClick={()=>act({op:'date',id:j.id,date},'已保存时间').catch(()=>{})}>{date?'保存时间':'清除时间'}</button>
     {r.date&&<button className="soft tiny" onClick={()=>calendarFile(j,r.date)}><Calendar size={14}/>下载日历提醒</button>}</div>
     <p className="hint">导入日历后可提前一小时提醒。默认预留一小时，准确时长请与 HR 确认。</p>
    </div>}
    <div className="buttonRow"><button className="soft tiny" onClick={e=>nav('materials',{id:j.id,tab:'面试'},e.currentTarget)}>面试准备</button>
     {r.stage==='已投递'&&<button className="soft tiny" onClick={()=>ask(!might)}>跟进话术</button>}</div>
    {might&&<div className="queries"><p>{follow}</p><div className="buttonRow"><Copy text={follow}/><button className="subtle tiny" onClick={()=>act({op:'follow',id:j.id},'已记录你自行完成的跟进').then(()=>ask(false)).catch(()=>{})}>我已自行跟进</button></div></div>}
   </Card>}
  <Card title="往来记录">
   {r.events.length===0?<p className="hint">还没有沟通记录。</p>:r.events.map((v,i)=><div className="history" key={i+'-'+v.time}>
    <div className="controlRow"><b>{v.kind}</b><small>{timeTag(v.time)}</small></div>
    {v.text&&<p>{v.text}</p>}
    {v.reply&&<div className="draft"><h4>回复建议</h4><p>{v.reply}</p></div>}
    {(needReview(v.kind)||v.reply)&&<div className="buttonRow">{v.reply&&<Copy text={v.reply}/>}{needReview(v.kind)&&<button className="soft tiny" disabled={busy} onClick={()=>act({op:'handled',id:j.id,key:v.time,value:!v.handled},v.handled?'已重新提醒':'已标记处理').catch(()=>{})}>{v.handled?'改为待处理':'已处理'}</button>}
    <Help kind="HR 回复" prompt={'请分析 '+j.company+' 的'+j.role+'（岗位 '+j.id+'）这次沟通的意向、下一步和回复措辞。仅供我审阅，不能发出。沟通摘要为「'+short(v.text,380)+'」'}/></div>}
   </div>)}
  </Card>
  <p className="hint">保存草稿和标记已处理均不发送消息。任何代发邮件都需要你在对话中另行确认。</p>
 </Shell>
}

function Rates({data}:{data:RecordInfo[]}){
 const r=performanceOf(data);
 return <div className="rates">{[['已投递',r.total],['人工回复',r.answered],['回复率',r.rate(r.answered)],['面试率',r.rate(r.interviews)]].map(([k,n])=><div key={k}><strong>{n}</strong><span>{k}</span></div>)}</div>
}
export function Stats(){
 const {d,rows,now,nav}=useDesk();
 const sent=Object.values(d.records).filter(r=>r.sentAt);
 const versions=Array.from(new Set(sent.map(r=>r.version||'未标注')));
 const since=day(d.created);
 const n=Math.min(7,1+Math.floor((Date.parse(day(now))-Date.parse(since))/86400000));
 return <Shell title="投递分析">
  <div className="sectionHeading"><div><h2>真实投递表现</h2><p>按申请统计，不重复计算同一岗位的多次沟通。</p></div></div>
  <Card title="总体表现"><Rates data={sent}/><p className="hint">自动回执不计入人工回复。婉拒属于人工反馈，面试率以有面试邀请或已确认面试的岗位为准。没有实际投递时不计算比率。</p></Card>
  <Card title="简历版本">{versions.length?versions.map(v=><div key={v}><h4>{v}</h4><Rates data={sent.filter(r=>(r.version||'未标注')===v)}/></div>):<p>当前没有可以比较的版本。投递后会显示每个版本的实际回复率和面试率。</p>}<p className="hint">版本按方向和岗位类型分组。这里不推算录取概率。</p></Card>
  <Card title={'七天试用 · '+(n>=7?'第 7 天及以后':'第 '+n+' 天')} aside={<button className="soft tiny" onClick={()=>nav('profile',{tab:'偏好'})}>{d.profile.useFeedback?'排序微调中':'未启用微调'}</button>}>
   <p className="hint">{since} 开始。根据真实收藏、跳过、投递和面试记录小幅调整同方向的顺序，保留硬性条件和四城范围。</p>
   {Array.from(new Set(rows.map(a=>a.j.track))).map(track=>{const group=rows.filter(a=>a.j.track===track);return <Line key={track} title={track} note={'收藏 '+group.filter(a=>a.r.star).length+' · 跳过 '+group.filter(a=>a.r.hidden).length} right={<span className="tinyText">已投 {group.filter(a=>a.r.sentAt).length}</span>}/>})}
  </Card>
 </Shell>
}
