'use client';
import {useRef,useMemo,useState,useLayoutEffect} from 'react';
import {ChevronRight,Bookmark,ChevronDown,Check,Plus,CalendarDays,Search,ArrowUpRight,ArrowRight,PanelTop,BriefcaseBusiness,Send,ChartNoAxesColumn,UserRound,Sun,Newspaper,Bell} from 'lucide-react';
import {type Ranked,picks,alerts,active} from '@/lib/logic';
import {cities,day,clock,nums,payText} from '@/lib/types';
import {Postcards,Flow} from "./Motion";
import {rollup} from "@/lib/market";
import {useDesk,Liquid,Label,Star,Blank,styleVars,type Page} from './ui';
const tabs=['home','library','activity','skills','profile'] as const;
const NavIcons=[CalendarDays,BriefcaseBusiness,Send,ChartNoAxesColumn,UserRound];
const tablabels=['今日','岗位','投递','技能','我的'];
export const tabIndex=(page:Page)=>tabs.findIndex(x=>x===page);
export function Dock({page,change}:{page:Page;change:(p:Page)=>void}){
 const index=tabIndex(page);
 return <nav className={'glassNav'+(index<0?' away':'')} inert={index<0} aria-label="主导航"><Liquid
  labels={NavIcons.map((I,i)=><span key={i}><I size={22} strokeWidth={1.85}/>{tablabels[i]}</span>)} descs={tablabels}
  value={Math.max(0,index)} onPick={i=>change(tabs[i])} name="切换页面" className="dockLens"/>
 </nav>
}

function amount(a:Ranked){
 const j=a.j;if(!j.pay[1])return '薪资待确认';
 return nums(...j.pay)+' 元/'+j.unit
}
function schedule(a:Ranked){
 const j=a.j;
 return [j.days?'每周 '+j.days+' 天':'',j.months?j.months+' 个月':'',j.transfer==='有机会'?'有转正机会':j.transfer==='不承诺'?'不承诺转正':''].filter(Boolean).join(' · ')
}
function Recommendation({a}:{a:Ranked}){
 const {nav,act,busy}=useDesk(),{j}=a;
 return <div className="recPanel" key={j.id}>
  <div className="recTop"><Label a={a}/><Star a={a}/></div>
  <h3>{j.role}</h3>
  <p className="recCompany">{j.company} · {j.city}{j.district?' '+j.district:''}</p>
  <div className="recPay"><strong>{amount(a)}</strong><span>{schedule(a)||j.type}</span></div>
  <div className="recLines">
   <p><i/>{a.have.length?a.have.slice(0,3).join('、')+'的经历与岗位相关。':a.why[0]||j.summary}</p>
   {a.b.has&&<p><i/>月收入约 {nums(a.b.income[0],a.b.income[1])} 元，{a.b.caption}。</p>}
   {a.gaps.length>0&&a.l===1&&<p><i/>投前补习{a.gaps.slice(0,2).join('、')}。</p>}
   {!!a.ask[0]&&<p className="recNote"><i/>{a.ask[0]}</p>}
  </div>
  <div className="recFoot">
   <button className="solid" disabled={busy} onClick={()=>act({op:'queue',ids:[j.id]},'已加入投递，尚未发送').catch(()=>{})}><Plus size={18}/>加入投递</button>
   <button className="soft" onClick={e=>nav('detail',{id:j.id},e.currentTarget)}>查看详情</button>
   <button className="subtle" disabled={busy} onClick={()=>act({op:'hide',id:j.id,value:true},'可以在岗位库中恢复').catch(()=>{})}>不感兴趣</button>
  </div>
 </div>
}
export default function Home(){
 const {d,rows,nav,now,active:visible,discovering,feedError,autoLoad}=useDesk();
 const [filter,setFilter]=useState(0),[picked,pick]=useState('');
 const city=cities[filter-1],recent=d.runs.find(r=>r.channels?.length);
 const filtered=useMemo(()=>!filter?rows:rows.filter(a=>a.j.city===city),[rows,filter,city]);
 const stats=useMemo(()=>{
  const live=filtered.filter(a=>a.l<3&&!a.r.hidden&&!['未通过','已放弃'].includes(a.r.stage));
  return [
   {key:'今日新增',n:live.filter(a=>day(a.j.first)===day(now)).length,to:()=>nav('library',{id:'新增',tab:city})},
   {key:'建议投递',n:live.filter(a=>active(a.r)&&a.l===0).length,to:()=>nav('library',{id:'建议投递',tab:city})},
   {key:'等待回复',n:filtered.filter(a=>a.r.stage==='已投递').length,to:()=>nav('activity',{tab:'已投递',city})},
   {key:'面试邀请',n:filtered.filter(a=>a.r.stage==='面试').length,to:()=>nav('activity',{tab:'面试',city})}
  ]
 },[filtered,city,now,nav]);
 const list=useMemo(()=>picks(filtered),[filtered]);
 const current=list.find(a=>a.j.id===picked)||list[0];
 const hour=Number(clock(now).slice(0,2)),time=hour>=18||hour<5?'晚上好':hour<11?'早上好':hour<14?'中午好':'下午好';
 const date=day(now),week='日一二三四五六'[new Date(date).getUTCDay()],dateText=Number(date.slice(5,7))+'月'+Number(date.slice(-2))+'日';
 const todo=alerts(rows,now).filter(x=>x.urgent);
 const change=(i:number)=>{setFilter(i);pick('')};
 const host=useRef<HTMLDivElement>(null),pressed=useRef<HTMLSpanElement>(null);
 const idx=list.indexOf(current);
 useLayoutEffect(()=>{
  const parent=host.current,bar=pressed.current,item=parent?.querySelector<HTMLElement>('[aria-current=true]');
  if(!item||!parent||!bar||!visible)return;
  function size(){if(item&&bar){bar.style.transform='translate3d(0,'+item.offsetTop+'px,0)';bar.style.height=item.offsetHeight+'px'}}
  const obs=new ResizeObserver(size);obs.observe(parent);size();return ()=>obs.disconnect()
 },[idx,filter,visible,list]);
 function open(j:string,el:Element){
   if(innerWidth<900||current?.j.id===j){nav('detail',{id:j},el);return}
   pick(j)
 }
 return <main className="home" data-scroll="body">
   <div className="todayWrap">
    <div className="morning">
     <div className="morningTitle">
      <div className="localDay">{dateText}<span>星期{week}</span></div>
      <h1 className="cityName">{time}{d.profile.name?'，'+d.profile.name:''}</h1>
     </div>
     <button className="briefLink" aria-label="今日简报" onClick={e=>nav('brief',{},e.currentTarget)}>
      <Newspaper size={19} strokeWidth={1.9}/><span>今日简报</span>{!!todo.length&&<i/>}
     </button>
     <div className="panorama">
      <Postcards selected={filter} label={city||"四城"}/>
      {!filter&&cities.map((c,i)=><button key={c} aria-label={'查看'+c+'推荐'} onClick={()=>change(i+1)} title={c}/>)}
     </div>
     <div className="metrics">
      {stats.map(s=><button key={s.key} onClick={s.to}><strong key={s.n} className="liveNumber">{s.n}</strong><span>{s.key}</span></button>)}
     </div>
    </div>
    <div className="todayHead">
     <h2>优先推荐</h2>
     <button className="moreJobs" onClick={()=>nav('library',{tab:cities[filter-1]})}>全部岗位<ChevronRight size={15}/></button>
     <Liquid name="推荐城市" className="cityRail" value={filter} labels={['全部',...cities]} onPick={change}/>
    </div>
    <Flow value={filter} order={filter} className="cityFlow">
    {list.length?<div className="todayGrid">
      <div className="todayList" ref={host}>
       <span className="currentItem" ref={pressed}/>
       {list.map((a,i)=>{const j=a.j;return <button className="todayJob" aria-current={a===current} key={j.id} onClick={e=>open(j.id,e.currentTarget)} onKeyDown={e=>{if(e.key==='ArrowDown'||e.key==='ArrowUp'){e.preventDefault();const n=(list.length+i+(e.key==='ArrowUp'?-1:1))%list.length;pick(list[n].j.id);host.current?.querySelectorAll('button')[n]?.focus()}}}>
        <span className="jobName">{j.role}</span>
        <span className="jobComp">{j.company} · {j.city}{j.days?' · '+j.days+' 天/周':''}</span>
        <strong className="jobCash">{amount(a)}</strong><Label a={a}/>
       </button>})}
      </div>
      <aside className="recPane"><Flow value={current.j.id} order={idx} className="recFlow"><Recommendation a={current}/></Flow></aside>
    </div>:<Blank title="这里的推荐都处理完了" note="你可以看看其他城市，或到岗位库中回顾。" button={<button className="soft" onClick={()=>nav('library',{tab:city})}>查看岗位库</button>}/>}
    </Flow>
    <div className="feedLine" role="status"><button type="button" onClick={e=>nav(feedError||!recent?'assistant':'source',{},e.currentTarget)}>
      <i className={discovering?'active':''}/>{discovering?'正在查找岗位':feedError||(!autoLoad?'已暂停打开时更新':recent?clock(recent.time)+' · '+rollup(recent):'查找新岗位')}<ChevronRight size={14}/>
    </button></div>
   </div>
 </main>
}
