'use client';
import React,{Component,createRef,useLayoutEffect,useRef,type ReactNode} from 'react';

export const gentle=()=>typeof matchMedia!=='undefined'&&matchMedia('(prefers-reduced-motion: reduce)').matches;
const arrive='cubic-bezier(.19,.81,.19,1)';
const depart='cubic-bezier(.26,.08,.18,1)';
type Props={value:string|number;order?:number;className?:string;children:ReactNode};
type Frame={ghost:HTMLElement;height:number;dir:number;offset:string;alpha:number}|null;

// A non-interactive snapshot keeps the outgoing rows alive for one transition.
// It has no event handlers, no focusable descendants and never participates in layout.
export class Flow extends Component<Props,{},Frame>{
 root=createRef<HTMLDivElement>();
 current=createRef<HTMLDivElement>();
 previous=createRef<HTMLDivElement>();
 animations:Animation[]=[];
 getSnapshotBeforeUpdate(prev:Props):Frame{
  const live=this.current.current,host=this.root.current;
  if(prev.value===this.props.value||!live||!host||!host.offsetWidth||host.closest('[inert]'))return null;
  const height=host.offsetHeight,style=getComputedStyle(live),clone=live.cloneNode(true) as HTMLElement;
  clone.querySelectorAll('[id]').forEach(n=>n.removeAttribute('id'));
  clone.querySelectorAll('video,iframe,object,embed,canvas,.flowPast').forEach(n=>n.remove());
  clone.inert=true;clone.setAttribute('aria-hidden','true');clone.style.height=live.offsetHeight+'px';
  return {ghost:clone,height,dir:(this.props.order??0)<(prev.order??0)?-1:1,offset:style.transform,alpha:Number(style.opacity)}
 }
 clear(){
  this.animations.splice(0).forEach(a=>a.cancel());
  this.previous.current?.replaceChildren()
 }
 componentWillUnmount(){this.clear()}
 componentDidUpdate(_:Props,__:{},snap:Frame){
  if(!snap)return;
  const live=this.current.current,host=this.root.current,past=this.previous.current;
  if(!live||!host||!past)return;
  this.clear();
  const still=gentle(),h=live.offsetHeight,dx=still?0:snap.dir*Math.min(98,host.clientWidth*.168);
  const time=still?95:446;
  past.replaceChildren(snap.ghost);
  const exit=past.animate([{opacity:snap.alpha,transform:snap.offset},{opacity:0,transform:'translate3d('+(-dx*.72)+'px,0,0) scale('+(still?1:.973)+')'}],
     {duration:still?76:243,easing:depart,fill:'both'});
  const entry=live.animate([
     {opacity:0,transform:'translate3d('+dx+'px,0,0) scale('+(still?1:.979)+')'},
     {opacity:1,offset:.65},
     {opacity:1,transform:'translate3d(0,0,0) scale(1)'}],
     {delay:still?0:31,duration:time,easing:arrive,fill:'both'});
  this.animations=[exit,entry];
  if(!still&&Math.abs(h-snap.height)>2&&Math.max(h,snap.height)<window.innerHeight*3){
     this.animations.push(host.animate([{height:snap.height+'px'},{height:h+'px'}],{duration:time,easing:arrive}))
  }
  exit.onfinish=()=>{if(this.animations[0]===exit)past.replaceChildren()};
  entry.onfinish=()=>{if(this.animations[1]===entry)this.clear()}
 }
 render(){return <div className={'flowWindow '+(this.props.className||'')} ref={this.root}>
   <div aria-hidden="true" inert className="flowPast" ref={this.previous}/>
   <div className="flowLive" ref={this.current}>{this.props.children}</div>
 </div>}
}

const images=['skyline','city_sh','city_gz','city_can','city_sz'];
export function Postcards({selected,label}:{selected:number;label:string}){
 const host=useRef<HTMLDivElement>(null),last=useRef(selected);
 useLayoutEffect(()=>{
   const all=host.current?.querySelectorAll('img');if(!all)return;
   let alive=true;
   const ix=selected;
   function show(){
     if(!alive||!all)return;
     const reduced=gentle(),sign=ix>last.current?1:-1;
     const first=last.current===ix;
     all.forEach((img,i)=>{
        const s=getComputedStyle(img),opacity=Number(s.opacity),transform=s.transform;
        img.getAnimations().forEach(a=>a.cancel());
        img.style.opacity=i===ix?'1':'0';
        img.style.zIndex=i===ix?'2':'1';
        if(first||opacity<.002&&i!==ix)return;
        const show=i===ix,dist=(show?1:-.74)*sign*(reduced?0:Math.min(125,img.clientWidth*.23));
        const edge={opacity:0,transform:'translate3d('+dist+'px,'+(reduced?0:5)+'px,0) scale('+(reduced?1:show?.92:.95)+') rotate('+(reduced?0:sign*(show?1.15:-.85))+'deg)'};
        const here={opacity,transform};
        const rest={opacity:1,transform:'translate3d(0,0,0) scale(1) rotate(0)'};
        img.animate(show?[opacity>.005?here:edge,{opacity:1,offset:.59},rest]:[here,edge],
          {duration:reduced?100:show?542:282,delay:reduced?0:show?24:0,easing:show?arrive:depart,fill:'backwards'})
     });
     last.current=ix
   }
   const next=all[ix];
   if(next?.complete&&next.naturalWidth)show();else next?.decode().then(show).catch(()=>{});
   return ()=>{alive=false}
 },[selected]);
 return <div className="postcards" role="img" aria-label={label+'城市景观'} ref={host}>
   {images.map((name,i)=><img key={name} src={'/assets/'+name+'.webp'} alt="" draggable="false" decoding="async" loading="eager" fetchPriority={i===0?'high':'auto'}/>)}
 </div>
}
