'use client';
import {useEffect,useMemo,useRef,useState} from 'react';
import {FileText,Download,Expand,Check,Mail,UploadCloud,ShieldCheck,X,BookOpen,Files,CheckCircle,Copy as CopyIcon,Send,AlertCircle,Paperclip,LockKeyhole} from 'lucide-react';
import {type Job,type Batch,type Desk,type Mail as DraftMail,confirmPhrase,day,dt,clock,when,cities,payText,steps} from '@/lib/types';
import {type Ranked,evaluate,active} from '@/lib/logic';
import {letters} from '@/lib/letters';
import {useDesk,Shell,Liquid,Blank,Card,Line,Label,JobRow,Field,CheckBox,Copy,Select,Star,Spin,Source,Help,short,timeTag,styleVars,swatch,type Route,type Packet} from './ui';

export function Paper({packet,alt}:{packet:Packet;alt?:string}){
 const ref=useRef<HTMLCanvasElement>(null);
 const [error,set]=useState(''),[zoom,change]=useState(false);
 useEffect(()=>{
  let alive=true;
  import('@/lib/resume').then(m=>{if(alive&&ref.current)return m.preview(ref.current,packet.commands)}).catch(()=>{if(alive)set('预览暂时不可用，请打开 PDF 核对。')});
  return ()=>{alive=false}
 },[packet.sha]);
 return <div className={'paperWrap'+(zoom?' enlarged':'')}>{error?<p>{error}</p>:<button className="paper" aria-label={zoom?'缩小简历':'放大简历'} onClick={()=>change(!zoom)}>
   <canvas ref={ref} width={595} height={842} role="img" aria-label={alt||packet.filename}/></button>}</div>
}
export function DownloadFile({packet,label='下载 PDF'}:{packet:Packet;label?:string}){
 return <a download={packet.filename} href={packet.src} className="solid tiny"><Download size={15}/>{label}</a>
}
export function Materials({a,start}:{a:Ranked;start?:string}){
 const {d,act,nav,pdf,savePdf,notice,busy,active:here}=useDesk(),{j,r}=a;
 const [tab,setTab]=useState(start==='面试'?3:0),[file,setFile]=useState<Packet>(),[loading,load]=useState('正在准备'),[error,setError]=useState(''),[attempt,retry]=useState(0);
 const info=useMemo(()=>letters(j,d.profile),[d.profile,j]);
 const reader=useRef<HTMLDivElement>(null);
 const printKey=JSON.stringify([j,d.profile]);
 useEffect(()=>{
  if(!here||tab!==0)return;let alive=true;
  setError('');load('核实材料版本');setFile(undefined);
  pdf(j,t=>alive&&load(t)).then(f=>{if(alive)setFile(f)}).catch(e=>alive&&setError(e.message)).finally(()=>{if(alive)load('')});
  return ()=>{alive=false}
 },[printKey,attempt,here,tab]);
 const pick=(n:number)=>{setTab(n);if(reader.current)reader.current.scrollTop=0};
 return <Shell title="求职材料" sub={j.company} wide className="splitView materials" actions={file&&tab===0?<DownloadFile packet={file}/>:<Source a={a}/>}>
 <aside className="sidebar materialAside" data-scroll="summary" style={styleVars({'--accent':swatch(j.city)})}>
  <div className="kicker">{j.city}<i/>{info.variant}</div><h2 className="largeTitle">{j.role}</h2><p className="muted">{j.company}</p>
  <div className="evidence"><h4>这份简历突出</h4><p>{info.focus}</p>
  {info.experience.map(f=><Line key={f.title} title={f.title} right={<span className="tinyText">{f.level}</span>}/>)}
  </div>
  <div className="actionStack">
   {active(r)&&a.l!==3&&<button className="solid" disabled={busy} onClick={()=>act({op:'queue',ids:[j.id]},'已加入待投递').catch(()=>{})}>加入投递</button>}
   {r.stage==='待投递'&&!r.batch&&<button className="solid" onClick={e=>nav(j.contact?'review':'activity',j.contact?{ids:[j.id]}:{id:j.id},e.currentTarget)}>{j.contact?'预览投递邮件':'登记自主投递'}</button>}
   <button className="soft" onClick={e=>nav('profile',{tab:'经历'},e.currentTarget)}>选择展示的经历</button>
   <Help kind="简历优化" prompt={'请阅读 '+j.company+' 的'+j.role+'（编号 '+j.id+'）说明与我的简历草案，分别检查针对性和事实边界，给出可用于本岗位的简短改写。不得把练习写成正式经历。'}/>
  </div>
 </aside>
 <div className="reader" ref={reader} data-scroll="materials">
  <div className="readerBar"><Liquid name="材料类型" labels={['单页简历','邮件','打招呼','面试']} className="miniRail" value={tab} onPick={pick}/></div>
  <div key={tab} className="subscene">
   {tab===0?file?<><div className="paperTools"><span>{file.filename}</span><button className="soft tiny" disabled={busy||file.sha===r.file} onClick={()=>savePdf(file,j.id).then(()=>notice('已存入私人简历库')).catch(()=>{})}><UploadCloud size={15}/>{file.sha===r.file?'已保存':'云端保存'}</button></div><Paper packet={file}/>
    <div className="controlRow paperFoot"><small>点按简历可放大 · 1 页</small><a className="soft tiny" href={file.src} target="_blank" rel="noreferrer">打开 PDF</a></div>
    </>:error?<Blank title="暂时无法生成简历" note={error} button={<button className="soft" onClick={()=>retry(attempt+1)}>重试</button>}/>:<div className="busyCard"><Spin/>{loading}</div>:
    tab===1?<><Card title="投递邮件" aside={<Copy text={info.body}>复制正文</Copy>}>
     <Line title="收件人" note={j.contact||'没有核实的招聘邮箱，请使用原申请入口。'}/><Line title="主题" note={info.subject} right={<Copy text={info.subject}/>}/>
     <p className="preText">{info.body}</p><div className="attachment"><Paperclip size={16}/>{info.filename}</div>
    </Card><p className="hint">主题按招聘原文要求生成。仅展示草稿，在“投递进度”中勾选后才能建立待确认批次。</p></>:
    tab===2?<><Card title="首次联系" aside={<Copy text={info.talk}/>}><p className="preText">{info.talk}</p></Card>
      {a.ask.length>0&&<Card title="还可以询问">{a.ask.map((q,k)=><Line title={q} key={k} right={<Copy text={q}/>}/>)}</Card>}
      <Source a={a} text="打开招聘入口" className="solid"/><p className="hint">招聘平台内由你自行发送，岗位不会自动登记为已投递。</p></>:
    <>{info.interview.map((it,k)=><Card title={(k+1)+'　'+it.q} key={it.q}><p>{it.a}</p></Card>)}<p className="hint">面试要点用于准备。请使用自己的表达，不要补充未实际完成的工作。</p></>}
   </div>
 </div>
 </Shell>
}

type Compose={id:string;to:string;subject:string;body:string;filename:string;packet?:Packet;error?:string;checked:boolean};
function planMail(d:Desk,j:Job):Compose{
 const {subject,filename,body}=letters(j,d.profile);
 return {id:j.id,to:j.contact,subject,filename,body,checked:false}
}
export function Review({route}:{route:Route}){
 const {d,byId,nav,pdf,savePdf,act,notice,busy,choose,active:here}=useDesk();
 const group=useMemo(()=>[...new Set(route.ids||[])].map(id=>byId.get(id)).filter((a):a is Ranked=>!!a&&!!a.j.contact),[route.ids,byId]);
 const [cards,set]=useState<Compose[]>(()=>group.map(a=>planMail(d,a.j)));
 const [target,go]=useState(0),[work,working]=useState(''),[published,finish]=useState('');
 const payload=JSON.stringify([d.profile,...group.map(a=>a.j)]),base=useRef(payload),changed=base.current!==payload;
 const [attempt,tick]=useState(0);const r=useRef<HTMLDivElement>(null);
 const current=cards[target],row=group[target];
 const eligible=group.every(a=>a.l!==3&&!a.r.batch&&a.r.stage==='待投递'&&!a.r.sentAt&&a.j.health==='已核对'&&Date.now()-a.j.checked<=7*86400000);
 const ready=cards.length>0&&cards.every(c=>c.packet&&c.checked&&c.to&&c.subject.trim()&&c.body.trim().length>=16);
 const modify=(n:number,patch:Partial<Compose>)=>set(v=>v.map((c,i)=>i===n?{...c,...patch}:c));
 useEffect(()=>{
  if(!here||published||changed)return;let active=true;
  (async()=>{for(let i=0;i<group.length;i++){
    if(!active)break;if(cards[i]?.packet)continue;
    try{const q=await pdf(group[i].j);if(active)modify(i,{packet:q,error:''})}
    catch(e:any){if(active)modify(i,{error:e.message})}
  }})();return ()=>{active=false}
 },[attempt,here,published,changed]);
 function select(i:number){go(i);if(r.current){r.current.scrollTop=0;if(innerWidth<750)r.current.scrollIntoView({block:'start'})}}
 async function submit(){
  if(work||!ready||changed||!eligible)return;
  try{
   const list=[];
   for(const [n,c] of cards.entries()){
    working('核验附件 '+(n+1)+' / '+cards.length);
    const sha=await savePdf(c.packet!,c.id);
    if(sha!==c.packet?.sha)throw Error('附件校验失败，未提交此批次。');
    list.push({id:c.id,to:c.to,subject:c.subject,body:c.body,filename:c.filename,sha})
   }
   working('保存预览');
   const code=await act({op:'batch',list});choose([]);finish(code);nav('batch',{id:code})
  }catch(err:any){notice(err.message)}finally{working('')}
 }
 if(published)return <Shell title="投递预览"><Blank title="批次已保存" note="尚未发信。可在投递进度查看或撤销。" button={<button className="solid" onClick={()=>nav('batch',{id:published})}>查看批次</button>}/></Shell>;
 if(!current||!row)return <Shell title="投递预览"><Blank title="未选择有公开邮箱的岗位" note="请先到投递进度勾选邮件岗位。"/></Shell>;
 const checkCount=cards.filter(x=>x.checked).length;
 return <Shell title="逐封预览" sub={'已核对 '+checkCount+' / '+cards.length} className="splitView review" wide>
  <aside className="sidebar" data-scroll="recipients"><h2 className="largeTitle">核对投递材料</h2>
   <p className="muted">每家公司各收一封。生成批次后还要在 ChatGPT 确认，网页本身不会发送。</p>
   <div className="sidelist">{cards.map((c,i)=><button key={c.id} aria-pressed={i===target} onClick={()=>select(i)}><span className="grow"><b>{group[i]?.j.company}</b><small>{c.to}</small></span>{c.checked?<CheckCircle size={18}/>:<span>{i+1}</span>}</button>)}</div>
   {!eligible&&!changed&&<p className="warning">存在已处理或超过 7 天未核验的记录，请先回岗位详情核对来源。</p>}
  </aside>
  <div ref={r} className="reader" data-scroll="mail">
   {changed?<Blank title="资料或招聘内容已更新" note="为防止把旧附件交给新收件人，请回到投递进度重新选择。"/>:
   <div className="subscene" key={target}>
   <Card title={row.j.company+' · '+row.j.role} aside={<Source a={row}/>}>
    <Line title="收件人" note={current.to}/>
    <Line title="发件账号" note={d.profile.mail||'尚未填写'}/>
    <Field name={row.j.subject?'主题 · 遵循原文指定格式':'邮件主题'} full><input value={current.subject} maxLength={236} readOnly={!!row.j.subject||!!work} onChange={e=>modify(target,{subject:e.target.value,checked:false})}/></Field>
    <Field name="正文" full><textarea rows={11} maxLength={3800} value={current.body} readOnly={!!work} onChange={e=>modify(target,{body:e.target.value,checked:false})}/></Field>
    {row.ask.length>0&&<div className="queries"><h4>投递前留意</h4><p>{row.ask.join(' ')}</p></div>}
   </Card>
   <div className="paperTools"><span><Paperclip size={15}/>{current.filename}</span>{current.packet&&<DownloadFile packet={current.packet}/>}</div>
   {current.packet?<Paper packet={current.packet}/>:current.error?<Blank title="材料生成遇到问题" note={current.error} button={<button className="soft" onClick={()=>tick(v=>v+1)}>重新生成</button>}/>:<div className="busyCard"><Spin/>正在准备对应简历</div>}
   <div className="reviewFoot">
    <CheckBox value={current.checked} disabled={!current.packet||!!work} onChange={checked=>modify(target,{checked})}>我已核对这封信的收件人、正文、岗位条件和附件</CheckBox>
    {current.checked&&checkCount<cards.length?<button className="soft" onClick={()=>select(cards.findIndex(c=>!c.checked))}>下一封</button>:
     <button className="solid" onClick={submit} disabled={!!work||busy||!eligible||!ready}>{work||'生成待确认批次'}</button>}
   </div>
   </div>}
  </div>
 </Shell>
}


export function BatchView({route}:{route:Route}){
 const {d,act,nav,busy,now}=useDesk();
 const b=d.batches.find(v=>v.code===route.id);const [pending,ask]=useState(false);
 if(!b)return <Shell title="投递批次"><Blank title="未找到批次"/></Shell>;
 const left=b.list.filter(m=>m.status==='待确认').length,expired=b.until<now,uncertain=b.list.some(m=>['待核实','发送中'].includes(m.status));
 const prompt='请使用我的“四城求职手册”工具读取批次 '+b.code+'（摘要 '+b.hash.slice(0,10)+'）。逐封向我展示收件人、主题、正文、附件名和需要核实的条件。此消息仅请求预览，不授权发送。等我在这里确认后才能逐封核对 Gmail 和附件哈希、认领、发送并回写。失败或无法确认的邮件不要自动重发。';
 return <Shell title="投递批次" sub={b.code}>
  <div className="sectionHeading"><div><h2>{b.list.length} 封独立邮件</h2><p>{timeTag(b.created)} · {b.hash.slice(0,10)}</p></div>
   {left>0&&<button className="subtle tiny" onClick={()=>ask(!pending)}>撤销待确认项</button>}
  </div>
  {pending&&left>0&&<Card title={'撤销未认领的 '+left+' 封邮件？'}><p>已发出的邮件和正在核实的记录不会变化。</p><div className="buttonRow"><button className="danger tiny" disabled={busy} onClick={()=>act({op:'cancel',code:b.code},'已撤销未领取的邮件').then(()=>ask(false)).catch(()=>{})}>确认撤销</button><button className="soft tiny" onClick={()=>ask(false)}>保留</button></div></Card>}
  {uncertain&&<p className="warning">存在发送中或待核实的邮件。请先在 Gmail 核实结果，避免重复投递。</p>}
  {left>0&&(expired?<p className="warning">确认窗口已过期，请撤销未领取的邮件后重新预览。</p>:
    <Card title="等待你在 ChatGPT 中确认" aside={<LockKeyhole size={19}/>}>
     <p>在已连接本手册和 Gmail 的 ChatGPT 中粘贴下面的预览请求。核对完整内容后，再在同一对话中明确确认该批次。{timeTag(b.until)} 前有效。</p>
     <div className="prompt">{prompt}</div><Copy text={prompt} className="solid">复制预览请求</Copy>
     <p className="hint">仅限你本人明确确认。对话中确认的批次应与“{confirmPhrase(b)}”一致。网页不会直接调用 Gmail。</p>
    </Card>)}
   {b.list.map((m,i)=><Card key={m.id} title={(i+1)+'　'+m.company} aside={<span className="tinyText">{m.status}</span>}>
    <Line title={m.to} note={m.subject}/><p className="preText">{m.body}</p>
    <a href={'/desk/pdf?sha='+m.sha} className="attachment" target="_blank" rel="noreferrer"><Paperclip size={16}/>{m.filename}</a>
    <p className="hint">{m.variant} · {Math.round(m.fileSize/1024)} KB · SHA-256 {m.sha.slice(0,12)}</p>
    {m.receipt&&<p className="hint">{m.receipt}</p>}
    {m.status==='已发送'&&<button className="soft tiny" onClick={()=>nav('inbox',{id:m.id})}>查看后续沟通</button>}
   </Card>)}
 </Shell>
}
