'use client';
import React,{useRef,useState,useId,useLayoutEffect,type ReactNode} from 'react';
import {createPortal} from 'react-dom';
import {Check,ChevronDown,ChevronLeft,ChevronRight,CalendarDays} from 'lucide-react';
import {gentle,Flow} from './Motion';

type Anchor=React.RefObject<HTMLButtonElement|null>;
function Popup({anchor,id,close,children,role,name,wide=false,onKey}:{anchor:Anchor;id:string;close:()=>void;children:ReactNode;role:'listbox'|'dialog';name:string;wide?:boolean;onKey?:(e:React.KeyboardEvent)=>void}){
 const panel=useRef<HTMLDivElement>(null),done=useRef(close);
 done.current=close;
 useLayoutEffect(()=>{
    const el=panel.current,button=anchor.current;
    if(!el||!button)return;
    const vp=window.visualViewport;
    let frame=0,closing=false;
    const reposition=()=>{
      const p=button.getBoundingClientRect(),w=vp?.width??innerWidth,h=vp?.height??innerHeight;
      const x=vp?.offsetLeft||0,y=vp?.offsetTop||0;
      const margin=12,compact=w<600,above=p.top-y-16,below=h+y-p.bottom-16;
      if(!button.isConnected||button.closest('[inert]')||p.bottom<y||p.top>h+y){done.current();return}
      const width=Math.min(w-margin*2,Math.max(wide?336:compact?212:196,p.width));
      el.style.width=width+'px';
      const useTop=below<Math.min(el.scrollHeight,280)&&above>below;
      const middle=Math.max(above,below)<188||wide&&el.scrollHeight>Math.max(above,below);
      const limit=middle?h-32:Math.max(above,below);
      el.style.maxHeight=Math.max(96,Math.min(h-24,limit,wide?500:394))+'px';
      const height=el.offsetHeight;
      const left=Math.max(x+margin,Math.min(x+w-margin-width,middle?x+(w-width)/2:p.left+Math.min(0,(p.width-width)/2)));
      const top=middle?y+(h-height)/2:useTop?p.top-height-7:p.bottom+7;
      el.style.left=Math.round(left)+'px';el.style.top=Math.round(Math.max(y+margin,Math.min(y+h-height-margin,top)))+'px';
      el.style.transformOrigin=Math.max(14,Math.min(width-14,p.left+p.width/2-left))+'px '+(middle?'50%':useTop?'100%':'0%');
      el.dataset.side=middle?'center':useTop?'top':'bottom'
    };
    const exit=(restore:boolean)=>{
       if(closing)return;closing=true;
       if(restore)button.focus({preventScroll:true});
       done.current()
    };
    const key=(e:KeyboardEvent)=>{
      if(e.key==='Escape'){e.stopImmediatePropagation();e.preventDefault();exit(true)}
      else if(e.key==='Tab'){
        if(!wide){exit(true);return}
        const buttons=[...el.querySelectorAll<HTMLElement>('button:not([disabled]),input')];
        if(buttons.length&&(e.shiftKey&&document.activeElement===buttons[0]||!e.shiftKey&&document.activeElement===buttons.at(-1))){
          e.preventDefault();buttons[e.shiftKey?buttons.length-1:0].focus({preventScroll:true})
        }
      }
    };
    function outside(e:Event){const a=e.target as Node;if(!el!.contains(a)&&!button!.contains(a))exit(false)}
    const place=()=>{cancelAnimationFrame(frame);frame=requestAnimationFrame(reposition)};
    const watcher=(window as any).CloseWatcher?new (window as any).CloseWatcher():null;
    watcher?.addEventListener('close',()=>exit(true));
    reposition();
    el.animate([{opacity:.02,transform:gentle()?'none':'translateY('+(el.dataset.side==='top'?5:-5)+'px) scale(.937)'},{opacity:1,transform:'none'}],
      {duration:gentle()?88:253,easing:'cubic-bezier(.18,.87,.21,1)',fill:'backwards'});
    const ro=new ResizeObserver(place);ro.observe(button);
    window.addEventListener('keydown',key,true);window.addEventListener('pointerdown',outside,true);
    document.addEventListener('scroll',place,true);window.addEventListener('resize',place);vp?.addEventListener('resize',place);
    const focus=el.querySelector<HTMLElement>('[aria-selected=true],[aria-current=date],.pickerStart,button[tabindex="0"]')||el;
    focus.focus({preventScroll:true});if(!wide)focus.scrollIntoView({block:'nearest'});
    return ()=>{
      watcher?.destroy();ro.disconnect();cancelAnimationFrame(frame);
      window.removeEventListener('keydown',key,true);window.removeEventListener('pointerdown',outside,true);
      document.removeEventListener('scroll',place,true);window.removeEventListener('resize',place);vp?.removeEventListener('resize',place);
      if(!gentle()&&button.isConnected&&!button.closest('[inert]')&&el.isConnected){
        const ghost=el.cloneNode(true) as HTMLElement;
        ghost.inert=true;ghost.removeAttribute('id');ghost.setAttribute('aria-hidden','true');ghost.classList.add('pickerExit');ghost.removeAttribute('role');
        ghost.querySelectorAll('[id]').forEach(n=>n.removeAttribute('id'));
        document.body.appendChild(ghost);ghost.scrollTop=el.scrollTop;
        const animation=ghost.animate([{opacity:1,transform:'scale(1)'},{opacity:0,transform:'scale(.965)'}],{duration:132,easing:'ease-out',fill:'forwards'});
        animation.finished.then(()=>ghost.remove(),()=>ghost.remove())
      }
    }
 },[anchor,wide]);
 return createPortal(<div className={'pickerPanel'+(wide?' datePanel':'')} ref={panel} id={id} role={role} tabIndex={-1} aria-label={name}
    onKeyDown={onKey} onClick={e=>{e.stopPropagation();e.preventDefault()}}>{children}</div>,document.body)
}

export function Select({value,options,onChange,label}:{value:string;options:readonly string[];onChange:(s:any)=>void;label?:string}){
 const [opened,set]=useState(false),btn=useRef<HTMLButtonElement>(null),uid=useId();
 const [focus,highlight]=useState(0),current=Math.max(0,options.indexOf(value));
 const [caption,describe]=useState(label||'选项');
 const show=()=>{describe(label||btn.current?.closest('label')?.querySelector('span')?.textContent||'选项');highlight(current);set(true)};
 const choose=(i:number)=>{set(false);btn.current?.focus({preventScroll:true});if(i>=0&&i<options.length&&value!==options[i])onChange(options[i])};
 const key=(e:React.KeyboardEvent)=>{
   if(e.key==='Tab'||e.key==='Escape')return;
   const list=['ArrowDown','ArrowUp','Home','End','Enter',' '];
   if(!list.includes(e.key))return;
   e.preventDefault();e.stopPropagation();
   if(!opened){show();return}
   if(e.key==='Enter'||e.key===' '){choose(focus);return}
   const i=e.key==='Home'?0:e.key==='End'?options.length-1:(focus+(e.key==='ArrowDown'?1:-1)+options.length)%options.length;
   highlight(i);
   const el=document.getElementById(uid+'-'+i);el?.focus({preventScroll:true});el?.scrollIntoView({block:'nearest'})
 };
 return <>
   <button ref={btn} type="button" className="pickButton" aria-label={label} aria-haspopup="listbox" aria-controls={opened?uid:undefined}
    aria-expanded={opened} onKeyDown={key} onClick={()=>opened?set(false):show()}><span>{value||'请选择'}</span><ChevronDown size={16}/></button>
   {opened&&<Popup id={uid} anchor={btn} name={caption} role="listbox" close={()=>set(false)} onKey={key}>
    {options.map((s,i)=><button type="button" role="option" aria-selected={s===value} className="pickItem" id={uid+'-'+i} key={s}
       tabIndex={i===focus?0:-1} onFocus={()=>highlight(i)} onClick={()=>choose(i)}><span>{s}</span>{value===s&&<Check size={17} strokeWidth={2.35}/>}</button>)}
   </Popup>}
 </>
}
const pad=(n:number)=>String(n).padStart(2,'0');
const stamp=(year:number,month:number)=>year+'-'+pad(month+1);
export function DatePick({value,onChange,mode='date',label}:{value:string;onChange:(s:string)=>void;mode?:'date'|'month'|'datetime-local';label:string}){
 const [open,toggle]=useState(false),btn=useRef<HTMLButtonElement>(null),uid=useId();
 const today=new Date(Date.now()+28800000).toISOString().slice(0,10);
 const [draft,set]=useState(value||today),[cursor,turn]=useState(Date.now()),[time,at]=useState('10:00');
 const c=new Date(cursor),y=c.getUTCFullYear(),m=c.getUTCMonth(),monthly=mode==='month',timed=mode==='datetime-local';
 const start=(new Date(Date.UTC(y,m,1)).getUTCDay()+6)%7,count=new Date(Date.UTC(y,m+1,0)).getUTCDate();
 const prefix=stamp(y,m);
 function show(){
   const d=value.slice(0,10)||today;
   turn(Date.parse(d.slice(0,7)+'-01T00:00Z'));set(d);at(value.slice(11,16)||'10:00');toggle(true)
 }
 function commit(v:string){onChange(v);toggle(false);btn.current?.focus({preventScroll:true})}
 function move(n:number){turn(Date.UTC(y,monthly?m+n*12:m+n,1))}
 return <>
  <button type="button" ref={btn} className="pickButton" onClick={()=>open?toggle(false):show()} aria-haspopup="dialog" aria-expanded={open} aria-controls={open?uid:undefined} aria-label={label}>
   <span>{value?value.replace('T',' '):'选择日期'}</span><CalendarDays size={16}/>
  </button>
  {open&&<Popup anchor={btn} id={uid} name={label} role="dialog" close={()=>toggle(false)} wide>
   <div className="calTop"><button type="button" aria-label="上一页" onClick={()=>move(-1)}><ChevronLeft size={19}/></button>
    <b>{y} 年{!monthly&&' '+(m+1)+' 月'}</b><button type="button" aria-label="下一页" onClick={()=>move(1)}><ChevronRight size={19}/></button></div>
   <Flow value={monthly?y:cursor} order={cursor}>
    <div className={'calCells'+(monthly?' months':'')}>
     {!monthly&&[...'一二三四五六日'].map(n=><small key={n}>{n}</small>)}
     {Array.from({length:monthly?12:count+start},(_,i)=>{
       if(!monthly&&i<start)return <i key={i}/>;
       const day=monthly?stamp(y,i):prefix+'-'+pad(i-start+1);
       return <button type="button" key={day} aria-label={day} aria-current={day===draft?'date':undefined} data-today={day===today}
         onClick={()=>timed?set(day):commit(day)}>{monthly?i+1+'月':i-start+1}</button>
     })}
    </div>
   </Flow>
   {timed&&<div className="calTime"><span>北京时间</span><input aria-label="面试时刻" type="time" value={time} onChange={e=>at(e.target.value)}/></div>}
   <div className="calActions">{!monthly&&<button type="button" onClick={()=>commit('')}>清除</button>}
    <button type="button" onClick={()=>{turn(Date.parse(today.slice(0,7)+'-01T00:00Z'));set(monthly?today.slice(0,7):today)}}>{monthly?'本月':'今天'}</button>
    <button type="button" disabled={timed&&!time} onClick={()=>commit(timed?draft+'T'+time:draft.slice(0,monthly?7:10))}>完成</button></div>
  </Popup>}
 </>
}
