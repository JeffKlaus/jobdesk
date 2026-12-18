'use client';
import {useState,useMemo,useRef,useEffect} from 'react';
import {Search,Plus,X,ChevronRight,Calendar,Bookmark,Check,Filter,SlidersHorizontal,FileSearch,Inbox,SquareCheck,CheckCircle2,Circle,MapPin,Clock3,BookOpenText} from 'lucide-react';
import {type Job,type RecordInfo,type City,type Profile,day,dt,clock,payText,cities,steps,tracks,channels,area,direction,labels,stateView,costKeys,nums,when} from '@/lib/types';
import {type Ranked,active,alerts,closed,picks,lessons} from '@/lib/logic';
import {Flow} from './Motion';
import {DatePick} from './Picker';
import {parseList,parseShared} from '@/lib/paste';
import {platforms,safeDetail,boardOf} from '@/lib/market';
import {parseSignals} from '@/lib/letters';
import {useDesk,Shell,JobRow,Liquid,Blank,Card,Line,Label,Field,Star,Select,Source,Help,type Route,Copy,timeTag,short,swatch,styleVars,moneySpan,CheckBox,Spin} from './ui';

const cityOptions=['全部城市',...cities];
const defaults={state:'可考虑',track:'全部方向',trackGroup:'各类岗位',type:'不限类型',label:'全部建议',sort:'综合推荐',source:'全部来源',live:false,budget:false,dorm:false,mail:false};
export function Library({route}:{route:Route}){
 const {rows,d,nav,act,notice,chosen,choose,busy,now}=useDesk();
 const [city,set]=useState(Math.max(0,cityOptions.indexOf(route.tab||'')));
 const [query,search]=useState(''),[filters,update]=useState({...defaults,...(route.id==='建议投递'?{label:route.id}:route.id==='新增'?{sort:'最近收录',state:'今日新增'}:route.id?{state:route.id}:{})}),[adjust,adjusting]=useState(false),[multi,select]=useState(false);
 const [selected,pick]=useState<string[]>([]),pane=useRef<HTMLDivElement>(null);
 function setFilter(prop:string,v:any){update(f=>({...f,[prop]:v}))}
 const filterBy=(k:keyof typeof defaults,opts:readonly string[],name:string)=><Field name={name}><Select label={name} value={String(filters[k])} onChange={s=>setFilter(k,s)} options={opts}/></Field>;
 const q=query.trim().toLowerCase().split(/\s+/).filter(Boolean);
 const results=rows.filter(a=>{
  const {j,r}=a;
  if(filters.state==='今日新增'&&(day(j.first)!==day(now)||a.l===3||r.hidden||['已放弃','未通过'].includes(r.stage)))return false;
  if(route.id==='建议投递'&&filters.label==='建议投递'&&!active(r))return false;
  if(city&&j.city!==cities[city-1])return false;
  if(q.some(x=>![j.company,j.role,j.city,j.district,j.via,j.track,j.summary,j.requires,j.perks,j.schedule,...j.skills].join(' ').toLowerCase().includes(x)))return false;
  let f=filters;
  if(f.state==='可考虑'&&(a.l===3||r.hidden||['未通过','已放弃'].includes(r.stage)))return false;
  if(f.state==='已过期'&&!a.expired||f.state==='已收藏'&&!r.star||f.state==='不感兴趣'&&!r.hidden)return false;
  if(f.track!=='全部方向'&&j.track!==f.track||f.trackGroup!=='各类岗位'&&direction(j)!==f.trackGroup||f.type!=='不限类型'&&j.type!==f.type||f.label!=='全部建议'&&a.label!==f.label||f.source!=='全部来源'&&j.source!==f.source&&j.via!==f.source&&boardOf(j.url)!==f.source)return false;
  if(f.dorm&&!['免费','提供'].includes(j.room)||f.mail&&!j.contact||f.budget&&(!a.b.has||a.b.balance[0]<0)||f.live&&(!a.urgent||a.l===3))return false;
  return true
 });
 if(filters.sort==='最近收录')results.sort((a,b)=>b.j.first-a.j.first);
 if(filters.sort==='最早截止')results.sort((a,b)=>(a.j.deadline||'9999').localeCompare(b.j.deadline||'9999'));
 if(filters.sort==='月入下限')results.sort((a,b)=>b.b.income[0]-a.b.income[0]);
 if(filters.sort==='结余下限')results.sort((a,b)=>Number(b.b.has)-Number(a.b.has)||b.b.balance[0]-a.b.balance[0]);
 const available=results.filter(a=>a.l!==3&&active(a.r));
 const extent=useMemo(()=>Object.keys(defaults).filter(s=>filters[s as keyof typeof defaults]!==defaults[s as keyof typeof defaults]).length,[filters]);
 const fallback=()=>{search('');set(0);update({...defaults,state:'全部状态'})};
 useEffect(()=>{if(pane.current)pane.current.scrollTop=0},[filters,query,city]);
 return <Shell title="岗位库" sub={results.length+' / '+rows.length+' 个岗位'} wide className="splitView library" actions={<><button className="soft tiny" onClick={()=>{select(!multi);pick([])}}>{multi?'取消多选':'多选'}</button><button className="round ctrl" aria-label="添加岗位" onClick={e=>nav('create',{},e.currentTarget)}><Plus size={19}/></button></>}>
  <aside className="sidebar" data-scroll="filters">
    <div className="search" role="search"><Search size={18}/><input type="search" placeholder="公司、岗位、技能或地点" aria-label="搜索岗位" value={query} onChange={e=>search(e.target.value)}/>{query&&<button aria-label="清空搜索" onClick={()=>search('')}><X size={15}/></button>}</div>
    <div className="mobileRow">
     <Liquid name="选择城市" className="miniRail cities" labels={['全部',...cities]} value={city} onPick={set}/>
     <button className={'round mobileFilter'+(adjust||extent?' marked':'')} onClick={()=>adjusting(!adjust)} aria-label="筛选条件"><SlidersHorizontal size={16}/></button>
    </div>
    <div className={'filterDetail'+(adjust?' expanded':'')}>
     <div className="formGrid">
      {filterBy('state',[...stateView,"今日新增"],'记录范围')}{filterBy('sort',['综合推荐','最近收录','最早截止','月入下限','结余下限'],'排序')}
      {filterBy('type',['不限类型','实习','正式'],'类型')}{filterBy('trackGroup',['各类岗位',...area],'范围')}
      {filterBy('track',['全部方向',...tracks],'方向')}{filterBy('source',['全部来源',...platforms,'实习僧',...channels],'来源')}
      <div className="full">{filterBy('label',['全部建议',...labels],'投递建议')}</div>
     </div>
     <div className="checkGroup">{([['dorm','提供住宿'],['mail','提供邮箱'],['budget','保守预算能覆盖'],['live','48 小时内截止']] as const).map(([k,v])=><CheckBox key={k} value={filters[k]} onChange={n=>setFilter(k,n)}>{v}</CheckBox>)}</div>
     <div className="controlRow">
      <button className="subtle tiny" onClick={()=>{update({...defaults});search('');set(0)}}>重置{extent?' ('+extent+')':''}</button>
      <button className="soft tiny" onClick={e=>nav('source',{},e.currentTarget)}>来源核验</button>
      <button className="solid tiny onlyMobile" onClick={()=>adjusting(false)}>完成</button>
     </div>
    </div>
   </aside>
   <div className="reader" ref={pane} data-scroll="jobs">
    <div className="sectionHeading"><div><h2>{city?cities[city-1]:'四城'}{filters.state==='可考虑'?'机会':filters.state==='全部状态'?'岗位':filters.state}</h2><p>{results.length} 个结果 · {filters.sort}</p></div>
     {multi?<button className="soft tiny" disabled={!available.length} onClick={()=>pick(available.every(a=>selected.includes(a.j.id))?[]:available.slice(0,40).map(a=>a.j.id))}>全选可加入项</button>:
     <button className="soft tiny" onClick={e=>nav('assistant',{},e.currentTarget)}>检索新岗位</button>}
    </div>
    <Flow value={city+JSON.stringify(filters)} order={city} className="resultFlow">
    {!results.length?<Blank title="没有符合当前条件的岗位" note="已下线和明确不符的职位保留在“全部状态”里。" button={<button className="soft" onClick={fallback}>显示全部记录</button>}/>:
     <div className="results">{results.map(a=>{
      const {j,r}=a;
      const picked=selected.includes(j.id),pickable=active(r)&&a.l!==3;
      const toggle=()=>pick(v=>v.includes(j.id)?v.filter(t=>t!==j.id):[...v,j.id]);
      return <article className={'vacancy'+(picked?' picked':'')+(a.l===3?' skipped':'')} key={j.id}>
       <div className="vacTop">
        {multi&&<button className="pick" role="checkbox" aria-checked={picked} aria-label={'选择'+j.company+j.role} onClick={toggle} disabled={!pickable}>{picked?<CheckCircle2 size={21}/>:<Circle size={21}/>}</button>}
        <button className="vacMain" onClick={e=>multi&&pickable?toggle():nav('detail',{id:j.id},e.currentTarget)}>
         <span className="grow">
          <span className="kicker"><span style={{color:swatch(j.city)}}>{j.city}{j.district&&' · '+j.district}</span><i/>{j.type}<i/>{direction(j)}</span>
          <b>{j.role}</b><span className="vacCo">{j.company}</span>
         </span>
         <span className="vacPay"><b>{payText(j)}</b><Label a={a}/></span></button>
        {!multi&&<Star a={a}/>}
       </div>
       <button className="abstract" onClick={e=>nav('detail',{id:j.id},e.currentTarget)}>
        {a.no[0]||a.why[0]||j.summary}</button>
       <div className="controlRow vacFoot">
        <span>{[j.days?j.days+' 天/周':'',j.months?j.months+' 个月':'',j.deadline?dt(j.deadline)+'截止':j.via||j.source].filter(Boolean).join('  ·  ')}</span>
        {r.hidden?<button className="subtle tiny" onClick={()=>act({op:'hide',id:j.id,value:false},'已恢复').catch(()=>{})}>恢复</button>:r.stage!=='待处理'?<span className="stageTag">{r.stage}</span>
        :multi?null:a.l===3?<span>已排除</span>:<button className="soft tiny" disabled={busy} onClick={()=>act({op:'queue',ids:[j.id]},'已加入投递').catch(()=>{})}><Plus size={14}/>加入投递</button>}
       </div>
      </article>
     })}</div>}
    </Flow>
    {multi&&<div className="floatingRow"><span>已选 {selected.length} 个</span><button className="solid" disabled={!selected.length||busy} onClick={async()=>{try{await act({op:'queue',ids:selected},'已加入投递');choose([...selected]);select(false);pick([]);nav('activity',{tab:'待投递'})}catch{}}}>加入投递</button></div>}
   </div>
 </Shell>
}

export function AddJob(){
 const {nav,act,back,busy,notice}=useDesk();
 const [v,set]=useState({company:'',role:'',city:'上海',district:'',type:'实习',track:'生物实验',url:'',summary:'',requires:'',major:'待确认',deadline:'',pay:[0,0],unit:'天',days:0,months:0,room:'未知',perks:''});
 const [clip,paste]=useState(''),[message,say]=useState(''),[working,read]=useState(false);
 const batch=useMemo(()=>parseList(clip),[clip]);
 const [checked,choose]=useState<number[]>([]);
 const identify=async()=>{
    if(busy||working)return;
    const details=parseShared(clip),url=safeDetail(v.url)||details.url;
    let entry:any=null;read(true);
    try{
      if(url)try{entry=await act({op:'readDetail',url})}catch{}
      if(entry?.state==='下线'){say('该岗位已下线，建议跳过。');return}
      if(!entry&&!details.summary){say('无法读取详情。请复制职位文字后重试。');return}
      const item=entry||details;
      set(old=>{
        const next={...old};
        for(const k of Object.keys(old) as (keyof typeof old)[]){
           if(item[k]!==undefined&&item[k]!==null&&item[k]!=='')(next as any)[k]=item[k]
        }
        if(url)next.url=url;
        return next
      });
      say(entry?'已识别公开详情。核对下方信息后保存。':'已从文字提取线索。请确认城市、薪资和缺失条件。')
    }finally{read(false)}
 };
 async function addBatch(){
   if(!checked.length||working)return;
   read(true);let count=0,duplicates=0;
   try{
     for(const ix of checked){
       const result=await act({op:'import',job:batch[ix]});
       if(result.duplicate)duplicates++;else count++;
       choose(list=>list.filter(n=>n!==ix))
     }
     say('已收录 '+count+' 条，跳过重复 '+duplicates+' 条。请到岗位库核对详情。')
   }catch{say('已收录 '+count+' 条。尚未处理的岗位仍保持勾选。')}finally{read(false)}
 }
 const signal=parseSignals(v.role+'。'+v.summary+'。'+v.requires);
 const field=(key:keyof typeof v,name:string,type='text',opts?:string[]|readonly string[])=>{
  const change=(x:any)=>set(o=>({...o,[key]:type==='number'?Number(x):x}));
  if(type==='date')return <Field name={name}><DatePick label={name} value={String(v[key])} onChange={change}/></Field>;
  return <Field name={name} full={type==='url'||type==='area'||key==='perks'}>{opts?<Select options={opts} value={String(v[key])} onChange={change}/>:type==='area'?<textarea required maxLength={500} value={String(v[key])} onChange={e=>change(e.target.value)} placeholder={key==='summary'?'摘录与工作有关的内容即可，不要包含身份证、私人聊天或内部文件。':'填写学历、专业、经验、出勤等要求。'}/>:<input required={['company','role','url'].includes(key)} type={type} value={String(v[key])} placeholder={key==='url'?'https://…':undefined} onChange={e=>change(e.target.value)}/>}</Field>
 };
 return <Shell title="添加岗位"><form className="narrow" onSubmit={async e=>{
  e.preventDefault();try{const out=await act({op:'import',job:{...v,summary:v.summary.replace(/\s+/g,' '),requires:v.requires.replace(/\s+/g,' '),days:v.days||signal.days,months:v.months||signal.months}});
   notice(out.duplicate?'已找到相同岗位，未重复收录':'已收入岗位库，原文待核实');nav('detail',{id:out.id})}catch{}
 }}>
  <Card title="从平台识别">
    <Field name="粘贴分享链接、职位说明或多条岗位" full>
      <textarea rows={3} value={clip} disabled={working} placeholder="支持智联招聘、前程无忧和 BOSS 直聘" maxLength={190000} onChange={e=>{paste(e.target.value);choose([]);say('')}}/>
    </Field>
    {batch.length?<><div className="controlRow"><b>识别到 {batch.length} 条岗位</b>
      <button type="button" className="soft tiny" disabled={working} onClick={()=>choose(checked.length===batch.length?[]:batch.map((_,i)=>i))}>{checked.length===batch.length?'清空':'全选'}</button></div>
      {batch.map((j,i)=><CheckBox key={j.url} disabled={working} value={checked.includes(i)} onChange={v=>choose(xs=>v?[...xs,i]:xs.filter(n=>n!==i))}>
         {j.city} · {j.role}　{j.company} · {j.pay[0]?j.pay.join('～')+' 元/'+j.unit:'薪资待核实'}</CheckBox>)}
      <button type="button" className="solid submit" disabled={working||!checked.length} onClick={addBatch}>收录已选 {checked.length} 条线索</button>
    </>:<button type="button" className="soft submit" disabled={working||busy||!(clip.trim()||v.url)} onClick={identify}>{working?'正在识别…':'识别并填入下方'}</button>}
    <p role="status" className="hint">{message||'只读取公开详情。遇到验证时可粘贴招聘说明，经你核对后保存。'}</p>
  </Card>
  <Card title="招聘原文"><div className="formGrid">
   {field('company','公司')}{field('role','岗位')}{field('city','城市','text',cities)}{field('district','区县')}
   {field('type','类型','text',['实习','正式'])}{field('track','方向','text',tracks)}{field('url','招聘详情地址','url')}{field('summary','工作内容','area')}{field('requires','任职条件','area')}
   {field('major','专业范围','text',['匹配','相近','待确认','不符合'])}{field('deadline','截止日期','date')}
  </div></Card>
  <Card title="收入与出勤"><p className="muted">金额和天数填 0 表示未知。</p><div className="formGrid">
   {(['下限（元）','上限（元）']).map((s,i)=><Field key={i} name={s}><input type="number" min={0} max={100000} value={v.pay[i]} onChange={e=>{let pay=v.pay.slice();pay[i]=Number(e.target.value);set({...v,pay})}}/></Field>)}
   {field('unit','计薪单位','text',['天','月'])}{field('room','住宿','text',['未知','提供','免费','自理'])}
   {field('days','每周几天','number')}{field('months','实习月数','number')}{field('perks','福利说明')}
  </div></Card>
  <Card title="从文字中识别"><Line title="学历与经验" right={signal.degree+' · '+(signal.years?signal.years+' 年':'年限待确认')}/><p className="note">{[...signal.flags,...signal.barriers,...signal.skills].join(' · ')||'填写要求后会在这里显示。'}</p></Card>
  <button className="solid submit" disabled={busy||working}>保存到岗位库</button>
 </form></Shell>
}


function DetailActions({a}:{a:Ranked}){
 const {nav,act,busy}=useDesk();const {j,r}=a;
 const material=()=>nav('materials',{id:j.id});
 return <div className="actionStack">
  {r.hidden?<button className="solid" onClick={()=>act({op:'hide',id:j.id,value:false},'已恢复').catch(()=>{})}>恢复此岗位</button>
  :r.stage!=='待处理'?<button className="solid" onClick={e=>nav(r.sentAt?'inbox':'activity',{id:j.id},e.currentTarget)}>{r.sentAt?'跟进沟通':'查看投递进度'}</button>
  :a.l!==3?<button className="solid" disabled={busy} onClick={()=>act({op:'queue',ids:[j.id]},'已加入投递，尚未发送').catch(()=>{})}><Plus size={16}/>加入投递</button>:null}
  {a.l!==3&&!r.hidden&&<button className="soft" onClick={material}><BookOpenText size={16}/>定制求职材料</button>}
  {!r.hidden&&!r.sentAt&&!r.batch&&r.stage==='待处理'&&<button className="subtle" onClick={()=>act({op:'hide',id:j.id,value:true},'不再推荐，可在岗位库恢复').catch(()=>{})}>不感兴趣</button>}
 </div>
}
export function Economics({a}:{a:Ranked}){
 const {d,nav}=useDesk(),{j,b}=a;
 return <Card title="每月能剩多少" aside={<button className="soft tiny" onClick={e=>nav('profile',{tab:'预算',id:j.city},e.currentTarget)}>改预算</button>}>
 <div className="moneyMain"><div><span>预计月结余</span><h2>{b.has?moneySpan(b.balance):'收入待确认'}</h2></div><span>{b.has?b.caption:'暂不估算'}</span></div>
 <Line title="税前月收入" note={j.unit==='天'?'按 '+b.n+' 天出勤估算':'按月计薪'} right={b.has?moneySpan(b.income):'待确认'}/>
 <Line title="房租" note={j.room==='提供'?'有住宿，收费未明，保留原预算':j.room==='免费'?'写明提供免费住宿，水电另问':j.room==='未知'?'宿舍情况待核实':'需自理'} right={moneySpan(b.costs.rent)}/>
 <Line title="饮食" note={j.food?'按包餐估算':b.mealCredit?'餐卡每月 '+b.mealCredit+' 元，仅用于抵扣餐费':j.perks.includes('餐')?j.perks:'未核实的餐补不扣除'} right={moneySpan(b.costs.food)}/>
 <Line title="通勤" note={j.shuttle?'有班车，路线与站点另问':'按自行通勤预算'} right={moneySpan(b.costs.travel)}/>
 <Line title="现金补贴" note={j.perks||'未说明'} right={j.subsidy?j.subsidy+' 元/月':'未另计'}/>
 <p className="hint">{b.base?'采用你保存的预算。':'采用可修改的试算值，未采集实时房源及通勤报价。'}扣除三项基本开支，未计个税、社保和押金。{j.unit==='天'?'日薪按每周出勤 × 4 周计算，最多 '+d.profile.workdays+' 天。':''}</p>
 </Card>
}
function PersonalNote({a}:{a:Ranked}){
 const {act,busy}=useDesk();const [s,set]=useState(a.r.note);
 return <Card title="个人备注" aside={<button className="soft tiny" disabled={busy||a.r.note===s} onClick={()=>act({op:'note',id:a.j.id,value:s},'备注已保存').catch(()=>{})}>保存</button>}>
  <textarea aria-label="个人备注" value={s} rows={3} placeholder="例如通勤路线、希望了解的待遇…" maxLength={1600} onChange={e=>set(e.target.value)}/>
 </Card>
}
export function Details({a}:{a:Ranked}){
 const {d,nav,act,notice,busy}=useDesk(),{j,b,r}=a;
 const [tab,choose]=useState(0);const reader=useRef<HTMLDivElement>(null);
 const [opened,open]=useState(false),[confirm,setConfirmation]=useState(false);
 const tabs=['岗位说明','生活成本','来源记录'];
 const t=(i:number)=>{if(i===tab)return;choose(i);if(reader.current){reader.current.scrollTop=0;if(innerWidth<=750)reader.current.scrollIntoView({block:'start',behavior:'instant'})}};
 return <Shell title="岗位详情" sub={j.company} className="splitView detail" wide actions={<><Star a={a}/><Source a={a} text="招聘原文"/></>}>
  <aside className="sidebar detailAside" data-scroll="summary" style={styleVars({'--accent':swatch(j.city)})}>
   <div className="kicker">{j.city}{j.district?' · '+j.district:''}<i/>{j.type}<i/>{direction(j)}</div>
   <h2>{j.role}</h2>
   <p className="firm">{j.company}</p>
   <strong className="headlinePay">{payText(j)}</strong>
   <div className="detailTerms">{[j.days?'每周 '+j.days+' 天':'',j.months?j.months+' 个月':'',j.degree,j.type==='实习'&&j.transfer!=='未说明'?(j.transfer==='有机会'?'有转正机会':'不承诺转正'):''].filter(Boolean).map(v=><span key={String(v)}>{v}</span>)}</div>
   {j.deadline&&<div className={'deadline'+(a.urgent?' urgent':'')}><Calendar size={15}/>{j.deadline} 截止{a.urgent?' · 48 小时内':''}</div>}
   <div className="miniMoney"><Label a={a}/><span>{b.has?'月结余 '+moneySpan(b.balance):'结余待确认'}</span></div>
   <DetailActions a={a}/>
  </aside>
  <div className="reader detailBody" ref={reader} data-scroll="detail">
   <div className="readerBar"><Liquid className="miniRail" name="详情栏目" labels={tabs} value={tab} onPick={t}/></div>
   <div className="subscene" key={tab}>
   {tab===0?<><Card title={a.no.length?'需要跳过的原因':'你和岗位的匹配点'} aside={<Label a={a}/>}>
    <div className="reasons">{(a.no.length?a.no:a.why.length?a.why:[j.summary]).map((x,i)=><p key={i}>{a.no.length?<X size={17}/>:<Check size={17}/>}{x}</p>)}</div>
    {a.ask.length>0&&!a.expired&&<div className="queries"><h4>先向招聘方确认</h4>{a.ask.map((q,i)=><p key={i}>{q}</p>)}</div>}
   </Card>
   <Card title="工作内容"><p>{j.summary}</p><h4>招聘要求</h4><p>{j.requires}</p>
   {j.schedule&&<><h4>地点与出勤</h4><p>{j.schedule}</p></>}
   {j.perks&&<><h4>食宿及其他待遇</h4><p>{j.perks}</p></>}
   </Card>
   <Card title="技能与准备时间" aside={<button className="soft tiny" onClick={e=>nav('skills',{id:j.id},e.currentTarget)}>学习清单</button>}>
    <Line title="已有相关经历" note={a.have.join('、')||'档案暂无对应证据'}/>
    {!!a.possible.length&&<Line title={'短期可练习 · 约 '+a.need+' 小时'} note={a.possible.join('、')+'。可安排 '+a.h+' 小时，'+(a.need>a.h?'需先与招聘方确认是否必须。':'可在学习预算内准备。')}/>}
    {!!a.hardSkills.length&&<Line title="需要带教或额外验证" note={a.hardSkills.join('、')+'。仅凭课程接触或自测无法确认独立操作水平。'}/>}
    {a.no.length>0&&<p className="hint">学历、届别、证书和工作年限等硬性条件不能靠短期练习补齐。</p>}
   </Card>
   <PersonalNote a={a}/><Help kind="岗位分析" prompt={'请结合个人能力边界和实际招聘原文，复核 '+j.company+' 的'+j.role+'（编号 '+j.id+'），比较到岗和经济可行性，给出先向 HR 确认的问题。'}/>
   </>:tab===1?<Economics a={a}/>:<Card title="信息来源" aside={<Source a={a}/>}>
    <Line title={j.source} note={j.via||new URL(j.url).hostname} right={j.health}/>
    <Line title={j.dateKind+'日期'} right={j.published||'原文未注明'}/><Line title="首次收录" right={timeTag(j.first)}/>
    <Line title="最近核验" note={j.checkedNote||'以招聘详情页为准。'} right={timeTag(j.checked)}/>
    <Line title="招聘状态" right={a.expired?(j.state==='下线'?'下线':'过期'):j.state}/>
    <Line title="投递方式" note={j.contact||'到招聘平台或官网，核实后由本人提交。'} right={j.contact?'邮件':'自主投递'}/>
    {j.subject&&<Line title="招聘方要求的主题" note={j.subject.replace(/[{}]/g,'')}/>}
    {j.otherUrls.map(v=><a key={v} className="line" href={v} target="_blank" rel="noreferrer">其他来源 · {new URL(v).hostname}<ChevronRight size={15}/></a>)}
    <div className="buttonRow">
     <button className="soft tiny" disabled={busy} onClick={()=>act({op:'check',ids:[j.id]}).then(result=>notice(result.errors[0]||'已核对招聘页面')).catch(()=>{})}>{busy?<Spin/>:'重新核验'}</button>
     <button className="subtle tiny" onClick={()=>open(!opened)}>手动标记原文状态</button>
    </div>
    {opened&&<div className="queries"><CheckBox value={confirm} onChange={setConfirmation}>我已打开招聘原文并检查职位和投递联系方式</CheckBox>
     <div className="buttonRow"><button className="soft tiny" disabled={!confirm||a.expired} onClick={()=>act({op:'sourceSeen',id:j.id,confirmed:true},'已更新核验时间').then(()=>open(false)).catch(()=>{})}>与记录一致</button><button className="danger tiny" disabled={!confirm||a.expired} onClick={()=>act({op:'sourceSeen',id:j.id,down:true,confirmed:true},'已标为下线').then(()=>open(false)).catch(()=>{})}>已下线</button></div></div>}
   </Card>}
   </div>
  </div>
 </Shell>
}
