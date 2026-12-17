'use client';
import React,{useState,useContext,useEffect,useLayoutEffect,useMemo,useRef,useCallback,type ReactNode} from 'react';
import {CloudOff,LockKeyhole,X,RotateCw} from 'lucide-react';
import {type Desk,type Job,clock,day} from '@/lib/types';
import {ranked} from '@/lib/logic';
import {AppContext,type Model,type Route,type Page,type Packet,type Jump,Shell,Spin,titles} from './ui';
import Home,{Dock,tabIndex} from './Home';
import Views from './Views';

const rootRoute:Route={page:'home',key:0};
const REDUCE='(prefers-reduced-motion: reduce)';
const frames=(route:Route,back=false)=>{
 const w=window.innerWidth,h=window.innerHeight;
 const sx=route.x??w*.5,sy=route.y??h*.55;
 const hero=route.page==='detail'&&route.delay!=null;
 const mobile=w<740;
 const scale=hero?Math.max(.38,Math.min(.75,(route.w||w*.5)/w)):(mobile?.88:.8);
 const base='translate3d('+((sx-w/2)*(hero?.96:mobile?.22:.27))+'px,'+((sy-h/2)*(hero?.94:.35))+'px,0) scale('+scale+')';
 const end={transform:'translate3d(0,0,0) scale(1)',borderRadius:'0px',opacity:1};
 const a:Keyframe[]=hero?[
   {transform:base,borderRadius:'50px',opacity:0,offset:0},
   {opacity:.97,offset:.38},
   end]:[
   {transform:base,borderRadius:'48px',opacity:0,offset:0},
   {opacity:1,offset:.43},end];
 return back?a.slice().reverse().map(x=>({...x,offset:x.offset!=null?1-x.offset:0})):a
};
function Layer({route,top,leaving,model,popDone,previous}:{route:Route;top:boolean;leaving:boolean;model:Model;popDone:(n:number)=>void;previous:string}){
 const ref=useRef<HTMLElement>(null),last=useRef(''),active=top&&!leaving;
 const enter=useRef<Animation|null>(null);
 useLayoutEffect(()=>{
  const el=ref.current;if(!el)return;
  const state=leaving?'exit':top?'active':'under';
  if(last.current===state)return;
  const reduced=matchMedia(REDUCE).matches;const initial=!last.current;
  last.current=state;
  const old=enter.current;
  const partial=old&&old.playState==='running';
  const style=partial?getComputedStyle(el):null;
  const current=style?{transform:style.transform,opacity:Number(style.opacity),borderRadius:style.borderRadius}:null;
  old?.cancel();
  if(reduced){if(leaving)popDone(route.key!);return}
  const normal={transform:'translate3d(0,0,0) scale(1)',opacity:1};
  const under={transform:'translate3d(-9%,0,0) scale(.97)',opacity:.55};
  const delay=initial&&top?(route.delay??0):0;
  let steps:Keyframe[],duration=450;
  if(leaving){
   steps=frames(route,true);duration=route.delay!=null?440:354;
   if(current)steps[0]={...current,offset:0}
  }else if(!top){steps=[current||normal,under];duration=405}
  else if(!initial){steps=[current||under,normal];duration=436}
  else if(route.page!=='home'){
   steps=frames(route);duration=route.delay!=null?575:453
  }else{steps=[{opacity:0,transform:'translate3d(0,9px,0) scale(.994)'},normal];duration=415}
  if(route.page!=='home'&&tabIndex(route.page)>=0&&(leaving||initial)){
    const origin={opacity:0,transform:'translate3d(0,10px,0) scale(.992)'};
    steps=leaving?[current||normal,origin]:[origin,normal];duration=leaving?210:315;
  }else if(route.page!=='home'&&route.delay==null&&(leaving||initial)){
    const front={opacity:.65,transform:'translate3d('+ (innerWidth<760?'91%':'20%')+',0,0)',borderRadius:'26px'};
    const middle={...normal,borderRadius:'0px'};
    steps=leaving?[current||middle,{opacity:.8,offset:.35},{...front,opacity:0}]:[front,{opacity:1,offset:.33},middle];
    duration=leaving?310:415;
  }
  const anim=el.animate(steps,{delay,duration,easing:leaving?'cubic-bezier(.34,.02,.22,.99)':'cubic-bezier(.19,.88,.19,1)',fill:'both'});
  enter.current=anim;
  anim.onfinish=()=>{
    if(enter.current!==anim)return;
    if(leaving)popDone(route.key!);
    else if(top){anim.cancel();enter.current=null}
  }
 },[route.key,top,leaving]);
 useEffect(()=>()=>{enter.current?.cancel()},[]);
 useEffect(()=>{
  if(!active)return;
  const focus=ref.current?.querySelector<HTMLElement>('.sheetTitle h1');
  if(focus){focus.setAttribute('tabindex','-1');focus.focus({preventScroll:true})}
 },[active]);
 return <AppContext.Provider value={{...model,prev:previous,active}}>
  <section className={'layer '+(tabIndex(route.page)>=0?'tabPage ':'')+(active?'topLayer':leaving?'leaving':'underLayer')} aria-label={titles[route.page]} ref={ref} inert={!active}>
    {route.page==='home'?<Home/>:<Views route={route}/>}
  </section>
 </AppContext.Provider>
}
async function decode(r:Response){
 const data:any=await r.json().catch(()=>null);
 if(!r.ok||!data){const e=Object.assign(new Error(data?.error||'没有连接到私人求职手册。'),{code:r.status});throw e}
 return data
}
export default function DeskApp(){
 const [d,setD]=useState<Desk>(),mirror=useRef<Desk|undefined>(undefined),[local,setLocal]=useState(false),[offline,setOffline]=useState(false),[loadingError,setLoadingError]=useState<any>(null);
 const [lastSync,setLastSync]=useState(0),[now,setNow]=useState(()=>Date.now());
 const [toast,setToast]=useState(''),timer=useRef(0),[busy,setBusy]=useState(false),queue=useRef(Promise.resolve()),pending=useRef(0),[chosen,choose]=useState<string[]>([]);
 const [stack,setStack]=useState<Route[]>([rootRoute]),[removed,setRemoved]=useState<Route[]>([]),navStack=useRef(stack),serial=useRef(1),popGuard=useRef(false);
 const [installer,setInstaller]=useState<any>(null);
 const files=useRef(new Map<string,Promise<Packet>>());
 const notice=useCallback((s:string)=>{setToast(s);clearTimeout(timer.current);timer.current=window.setTimeout(()=>setToast(''),3350)},[]);
 const adopt=(doc?:Desk)=>{
  if(!doc||doc.rev<(mirror.current?.rev||0))return;
  setOffline(false);setLastSync(Date.now());setLoadingError(null);
  if(doc.rev!==mirror.current?.rev){setD(doc);mirror.current=doc}
 };
 const refresh=useCallback(async(forced=true)=>{
  try{
   if(!forced&&mirror.current){
    const v=await decode(await fetch('/desk/revision',{cache:'no-store'}));
    if(v.rev===mirror.current.rev){setLastSync(Date.now());setOffline(false);return}
   }
   const a=await decode(await fetch('/desk/data',{cache:'no-store'}));setLocal(a.local);adopt(a.data)
  }catch(err:any){
   if(!mirror.current||err.code===401||err.code===403){
    setLoadingError(err);setD(undefined);mirror.current=undefined;files.current.clear()
   }
   setOffline(true)
  }
 },[]);
 useEffect(()=>{
  refresh();const tick=()=>{if(!document.hidden){setNow(Date.now());if(!pending.current)refresh(false)}};
  const interval=window.setInterval(tick,35000);
  const off=()=>setOffline(true);
  const install=(e:Event)=>{e.preventDefault();setInstaller(e)};
  window.addEventListener('beforeinstallprompt',install);window.addEventListener('online',tick);window.addEventListener('offline',off);document.addEventListener('visibilitychange',tick);
  if('serviceWorker' in navigator&&location.protocol==='https:')navigator.serviceWorker.register('/sw.js',{scope:'/'}).catch(()=>{});
  return ()=>{clearInterval(interval);clearTimeout(timer.current);window.removeEventListener('online',tick);window.removeEventListener('offline',off);window.removeEventListener('beforeinstallprompt',install);document.removeEventListener('visibilitychange',tick)}
 },[]);
 const nav=useCallback<Jump>((page,args={},el)=>{
  const r=el?.getBoundingClientRect(),old=navStack.current;
  if(old.length>14){notice('请先回到上一级。');return}
  const route:Route={page,...args,key:serial.current++,...(r?{x:r.left+r.width/2,y:r.top+r.height/2,w:r.width,h:r.height}:{})};
  const next=[...old,route];navStack.current=next;setStack(next);
  window.history.pushState({...history.state,folio:next},'',location.pathname+'#'+page);
 },[notice]);
 const back=useCallback(()=>{
  if(navStack.current.length<=1||popGuard.current)return;
  popGuard.current=true;history.back();window.setTimeout(()=>{popGuard.current=false},180)
 },[]);
 const root=useCallback(()=>{if(navStack.current.length>1)history.go(1-navStack.current.length)},[]);
 const popDone=useCallback((k:number)=>setRemoved(rs=>rs.filter(q=>q.key!==k)),[]);
 useEffect(()=>{
  const first=history.state?.folio;
  if(Array.isArray(first)&&first.length&&first.every((v:any)=>v&&Object.hasOwn(titles,v.page))){
   serial.current=Math.max(...first.map((v:Route)=>v.key||0))+1;navStack.current=first;setStack(first)
  }else history.replaceState({...history.state,folio:[rootRoute]},'',location.pathname);
  const pop=(ev:PopStateEvent)=>{
   popGuard.current=false;const old=navStack.current;
   const next:Route[]=Array.isArray(ev.state?.folio)&&ev.state.folio.length?ev.state.folio:[rootRoute];
   const top=old[old.length-1];const exit=old.length>next.length&&!next.find(q=>q.key===top.key);
   setRemoved(exit?[top]:[]);navStack.current=next;setStack(next)
  };
  const keys=(e:KeyboardEvent)=>{if(e.key==='Escape'&&!e.defaultPrevented&&navStack.current.length>1){e.preventDefault();back()}};
  addEventListener('popstate',pop);addEventListener('keydown',keys);return ()=>{removeEventListener('popstate',pop);removeEventListener('keydown',keys)}
 },[back]);
 const request=useCallback((body:any,note?:string,upload?:{id:string;bytes:Uint8Array})=>{
  pending.current++;setBusy(true);
  async function fn(){
   try{
    const current=mirror.current;
    if(!current)throw Error('请先登录。');
    const res=await fetch('/desk/'+(upload?'pdf?id='+encodeURIComponent(upload.id):'action'),{method:'POST',headers:{'Content-Type':upload?'application/pdf':'application/json','x-folio-action':'desk','x-folio-version':String(current.rev)},body:upload?new Uint8Array(upload.bytes):JSON.stringify(body)});
    const out=await decode(res);adopt(out.data);if(note)notice(note);return out.result
   }catch(err:any){
    if(err.code===409||err.code===401||err.code===403)await refresh();
    if(!err.code)setOffline(true);notice(err.code?err.message:'连接中断，请检查网络后重试。');throw err
   }finally{pending.current--;if(!pending.current)setBusy(false)}
  }
  const task=queue.current.then(fn,fn);queue.current=task.then(()=>{},()=>{});return task
 },[notice,refresh]);
 const pdf=useCallback(async(j:Job,on?:(t:string)=>void)=>{
  const signature=await request({op:'signature',id:j.id});const p=mirror.current!.profile;
  if(!files.current.has(signature)){
   if(files.current.size>14)files.current.delete(files.current.keys().next().value!);
   const item=import('@/lib/resume').then(m=>m.generate(j,p,signature,on));
   files.current.set(signature,item);item.catch(()=>files.current.delete(signature))
  }
  return files.current.get(signature)!
 },[request]);
 const rows=useMemo(()=>d?ranked(d,now):[],[d,now]),byId=useMemo(()=>new Map(rows.map(q=>[q.j.id,q])),[rows]);
 if(!d)return <main className="welcome">
 {loadingError?<><p>{loadingError.code?loadingError.message:'暂时没有连接到网络。'}</p>{[401,403].includes(loadingError.code)?<a className="solid" href="/signin-with-chatgpt?return_to=/"><LockKeyhole size={16}/>使用 ChatGPT 登录</a>:<button className="solid" onClick={()=>refresh()}>重新连接</button>}</>:<div className="loadingLine" role="status" aria-label="正在读取求职手册"><span/></div>}</main>;
 const model:Model={d,now,rows,byId,nav,back,root,act:request,busy,notice,refresh,offline,local,lastSync,prev:'',pdf,active:true,savePdf:(q,id)=>request({},undefined,{id,bytes:q.bytes}),chosen,choose,canInstall:!!installer,install:async()=>{if(!installer)return;await installer.prompt();setInstaller(null)}};
 const current=stack[stack.length-1].page;
 function change(page:Page){
  if(page===current)return;
  if(page==='home'){root();return}
  if(stack.length===1){nav(page);return}
  const next=[rootRoute,{page,key:serial.current++}];navStack.current=next;setStack(next);
  setRemoved([]);
  history.replaceState({...history.state,folio:next},'',location.pathname+'#'+page)
 }
 const all=[...stack,...removed.filter(v=>!stack.some(q=>q.key===v.key))];
 return <div className="appShell">
  {all.map((v,i)=><Layer key={v.key} route={v} previous={titles[stack[i-1]?.page]||''} model={model} top={i===stack.length-1} leaving={i>=stack.length} popDone={popDone}/>)}
  <Dock page={stack.length<3?current:'detail'} change={change}/>
  {offline&&<button className="network" onClick={()=>refresh()}><CloudOff size={16}/>同步中断 · 重新连接</button>}
  {toast&&<div role="status" className="toast" key={toast}><span>{toast}</span><button onClick={()=>setToast('')} aria-label="关闭提示"><X size={16}/></button></div>}
 </div>
}
