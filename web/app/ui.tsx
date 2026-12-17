'use client';
import React,{useState,useRef,useEffect,useLayoutEffect,useContext,createContext,type ReactNode,type CSSProperties} from 'react';
import {ChevronLeft,ChevronRight,Copy as ClipboardCopy,Check,CloudOff,Bookmark,Plus,BookOpenText,Ellipsis,LoaderCircle,Search,X,ExternalLink,SlidersHorizontal} from 'lucide-react';
import {cities,day,dt,clock,when,type Desk, type Job,type Profile, payText,nums, type Batch} from '@/lib/types';
import {type Ranked} from '@/lib/logic';
const tones=['#1674dd','#6964c3','#18815e','#176592'];

export type Page='home'|'library'|'detail'|'materials'|'skills'|'activity'|'profile'|'brief'|'source'|'review'|'batch'|'create'|'inbox'|'install'|'assistant'|'stats'|'lesson'|'check';
export type Route={page:Page;id?:string;tab?:string;ids?:string[];x?:number;y?:number;w?:number;h?:number;key?:number;delay?:number};
export type Jump=(page:Page,args?:Partial<Route>,origin?:Element|null)=>void;
export type Packet={sha:string;bytes:Uint8Array;filename:string;src:string;commands:import('@/lib/pdf-layout').Paint[]};
export interface Model {
 d:Desk;rows:Ranked[];byId:Map<string,Ranked>;nav:Jump;back:()=>void;root:()=>void;prev:string;
 act:(a:any,note?:string)=>Promise<any>;busy:boolean;notice:(s:string)=>void;refresh:()=>Promise<void>;lastSync:number;offline:boolean;local:boolean;
 pdf:(j:Job,change?:(v:string)=>void)=>Promise<Packet>;savePdf:(packet:Packet,id:string)=>Promise<string>;
 chosen:string[];choose:(ids:string[])=>void;install:()=>void;canInstall:boolean;now:number;active:boolean
}
export const AppContext=createContext<Model>(null!);
export const useDesk=()=>useContext(AppContext);
export const short=(s:string,len=14)=>s.length<=len?s:s.slice(0,len-1)+'…';
export const swatch=(city:string)=>tones[cities.indexOf(city as any)]||tones[0];
export const styleVars=(o:Record<string,string|number>)=>o as CSSProperties;
export const titles:Record<Page,string>={home:'今日推荐',library:'岗位库',detail:'岗位详情',materials:'求职材料',skills:'技能提升',activity:'投递进度',profile:'我的档案',brief:'今日简报',source:'来源核验',review:'预览投递',batch:'投递批次',create:'添加岗位',inbox:'沟通记录',install:'添加到桌面',assistant:'ChatGPT 助手',stats:'投递分析',lesson:'练习计划',check:'核验记录'};
export function Shell({title,sub,actions,children,wide=false,className=''}:{title:string;sub?:string;actions?:ReactNode;children:ReactNode;wide?:boolean;className?:string}){
 const {back,prev}=useDesk();
 return <div className={'sheet '+className}>
  <header className="sheetBar"><div className="sheetLeft">
    <button onClick={back} className="back" aria-label="返回"><ChevronLeft size={21} strokeWidth={2.2}/><span>{prev||'返回'}</span></button></div>
    <div className="sheetTitle"><h1>{title}</h1>{sub&&<small>{sub}</small>}</div>
    <div className="sheetRight">{actions}</div>
  </header>
  <div className={'sheetContent'+(wide?' wide':'')} data-scroll="body">{children}</div>
 </div>
}
type RailProps={labels:ReactNode[];value:number;onPick:(i:number)=>void;name:string;className?:string;descs?:string[];onOver?:(i:number)=>void;allowRepeat?:boolean};
export function Liquid({labels,value,onPick,name,className='',descs,onOver,allowRepeat}:RailProps){
 const outer=useRef<HTMLDivElement>(null),lens=useRef<HTMLSpanElement>(null),drag=useRef<{start:number;index:number;rect:DOMRect;move:boolean;pid:number;delta:number}|null>(null);
 const release=useRef(0),clickAt=useRef(0);
 const count=labels.length;
 const move=(ix:number,scale=1)=>{
  if(lens.current)lens.current.style.transform='translate3d('+(ix*100).toFixed(3)+'%,0,0) scale('+scale+','+(1+(scale-1)*.46)+')'
 };
 useLayoutEffect(()=>{
  if(!lens.current||!count)return;
  const l=lens.current;move(value);
  if(l.dataset.at!==undefined&&Number(l.dataset.at)!==value&&!matchMedia('(prefers-reduced-motion: reduce)').matches){
   const glass=l.firstElementChild as HTMLElement;glass.getAnimations().forEach(a=>{if(a instanceof CSSAnimation)a.cancel()});
   glass.style.animation='none';void glass.offsetWidth;glass.style.animation=''
  }
  l.dataset.at=String(value)
 },[value,count]);
 useEffect(()=>()=>clearTimeout(release.current),[]);
 function pick(i:number){if(allowRepeat||i!==value)onPick(i)}
 const activate=(ev:React.PointerEvent<HTMLDivElement>)=>{
  if(!ev.isPrimary||ev.button!==0)return;
  const rect=ev.currentTarget.getBoundingClientRect(),target=(ev.target as HTMLElement).closest('button');
  if(!target)return;
  const index=Number(target.dataset.index);
  drag.current={start:ev.clientX,index,rect,move:false,pid:ev.pointerId,delta:0};
  outer.current?.classList.add('holding')
 };
 const slide=(ev:React.PointerEvent<HTMLDivElement>)=>{
  const a=drag.current;if(!a||a.pid!==ev.pointerId)return;
  a.delta=ev.clientX-a.start;
  if(!a.move&&Math.abs(a.delta)>5){
    a.move=true;outer.current?.setPointerCapture(ev.pointerId);outer.current?.classList.add('glide')
  }
  if(a.move){const n=Math.max(-.04,Math.min(count-.96,(ev.clientX-a.rect.left)/a.rect.width*count-.5));move(n,1.045);onOver?.(Math.max(0,Math.min(count-1,Math.round(n))))}
 };
 const lift=(ev:React.PointerEvent<HTMLDivElement>,cancel=false)=>{
  const a=drag.current;if(!a)return;drag.current=null;
  outer.current?.classList.remove('glide','holding');
  if(a.move){
   const ix=cancel?value:Math.max(0,Math.min(count-1,Math.floor((ev.clientX-a.rect.left)/a.rect.width*count)));
   move(ix);if(!cancel){clickAt.current=performance.now();pick(ix)}
   onOver?.(-1)
  }
 };
 if(!count)return null;
 return <div className={'liquid '+className} role="group" aria-label={name} style={styleVars({'--n':count})} ref={outer}
 onPointerDown={activate} onPointerMove={slide} onPointerUp={e=>lift(e)} onPointerCancel={e=>lift(e,true)}
 onPointerLeave={e=>{if(!drag.current?.move){lift(e,true);onOver?.(-1)}}}
 onKeyDown={e=>{if(['ArrowRight','ArrowLeft','Home','End'].includes(e.key)){e.preventDefault();const i=e.key==='Home'?0:e.key==='End'?count-1:(value+(e.key==='ArrowRight'?1:-1)+count)%count;pick(i);outer.current?.querySelectorAll('button')[i]?.focus()}}}>
   <span ref={lens} className="lens" aria-hidden="true"><i/></span>
   {labels.map((v,i)=><button key={i} type="button" data-index={i} aria-label={descs?.[i]} aria-pressed={i===value} onPointerEnter={e=>{if(e.pointerType==='mouse')onOver?.(i)}} onClick={e=>{if(e.detail>0&&clickAt.current&&performance.now()-clickAt.current<350)return;pick(i)}}>{v}</button>)}
  </div>
}
export function Copy({text,children='复制',className='soft tiny'}:{text:string;children?:ReactNode;className?:string}){
 const [ok,set]=useState(false);const {notice}=useDesk();
 return <button className={className} onClick={async()=>{try{await navigator.clipboard.writeText(text);set(true);setTimeout(()=>set(false),1500)}catch{notice('浏览器不允许读取剪贴板，请长按文字复制。')}}}>{ok?<Check size={15}/>:<CopyIcon/>}{ok?'已复制':children}</button>
}
function CopyIcon(){return <ClipboardCopy size={15}/>}
export function Label({a}:{a:Ranked}){return <span className={'status s'+a.l}><i/>{a.expired?a.j.state==='下线'?'已下线':'已过期':a.label}</span>}
export function Card({title,aside,children,className=''}:{title?:ReactNode;aside?:ReactNode;children:ReactNode;className?:string}){
 return <section className={'card '+className}>{(title||aside)&&<div className="cardTitle"><h3>{title}</h3><div>{aside}</div></div>}{children}</section>
}
export function Blank({title,note,button}:{title:string;note?:string;button?:ReactNode}){return <div className="blank"><h3>{title}</h3>{note&&<p>{note}</p>}{button}</div>}
export function Line({title,note,right,onClick}:{title:ReactNode;note?:ReactNode;right?:ReactNode;onClick?:(el:Element)=>void}){
 const content=<><div className="grow"><strong>{title}</strong>{note&&<small>{note}</small>}</div>{right}{onClick&&<ChevronRight size={16}/>}</>;
 return onClick?<button className="line" onClick={e=>onClick(e.currentTarget)}>{content}</button>:<div className="line">{content}</div>
}
export function Star({a}:{a:Ranked}){
 const {act}=useDesk();return <button className={'round ctrl'+(a.r.star?' marked':'')} aria-label={a.r.star?'取消收藏':'收藏'} aria-pressed={a.r.star} onClick={()=>act({op:'star',id:a.j.id,value:!a.r.star},a.r.star?'已取消收藏':'已收藏到岗位库').catch(()=>{})}><Bookmark size={18} fill={a.r.star?'currentColor':'none'}/></button>
}
export function Source({a,text='查看原文',className='soft tiny'}:{a:Ranked;text?:string;className?:string}){
 return <a className={className} target="_blank" rel="noopener noreferrer" referrerPolicy="no-referrer" href={a.j.url}>{text}<ExternalLink size={14}/></a>
}
export function JobRow({a,right,show='fit'}:{a:Ranked;right?:ReactNode;show?:'fit'|'stage'|'pay'|'none'}){
 const {nav}=useDesk();return <div className="jobRow">
 <button className="rowBody" onClick={e=>nav('detail',{id:a.j.id},e.currentTarget)}>
 <span className="miniBook" style={{background:swatch(a.j.city)}}>{a.j.city}</span>
 <span className="grow"><b>{a.j.role}</b><small>{a.j.company} · {show==='pay'?payText(a.j):a.j.type}</small></span>
 {show==='fit'?<Label a={a}/>:show==='stage'?<span className="tinyText">{a.r.stage}</span>:null}
 {!right&&<ChevronRight size={15}/>}</button>{right}</div>
}
export function Field({name,children,full=false,hint}:{name:ReactNode;children:ReactNode;full?:boolean;hint?:ReactNode}){return <label className={'field'+(full?' full':'')}><span>{name}</span>{children}{hint&&<small>{hint}</small>}</label>}
export function Select({value,options,onChange,label}:{value:string;options:readonly string[];onChange:(s:any)=>void;label?:string}){return <select aria-label={label} value={value} onChange={e=>onChange(e.target.value)}>{options.map(s=><option key={s} value={s}>{s}</option>)}</select>}
export function CheckBox({value,onChange,children,disabled=false}:{value:boolean;onChange:(b:boolean)=>void;children:ReactNode;disabled?:boolean}){
 return <label className="checkBox"><input type="checkbox" checked={value} disabled={disabled} onChange={e=>onChange(e.target.checked)}/><span>{children}</span></label>
}
export const moneySpan=(values:number[])=>nums(values[0],values[1])+' 元';
export function Help({kind,prompt}:{kind:string;prompt:string}){
 const {nav,act}=useDesk();return <button className="soft tiny" onClick={e=>{const el=e.currentTarget;act({op:'request',kind,prompt}).then(v=>nav('assistant',{id:v},el)).catch(()=>{})}}>请 ChatGPT 分析</button>
}
export const timeTag=(t:number)=>day(t).slice(0,10)+' '+clock(t);
export function Spin(){return <LoaderCircle className="spin" size={17}/>}
