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

const images=['city_sh','city_gz','city_can','city_sz'];
const wrap=(v:number)=>((v%4)+4)%4;
const nearest=(q:number,t:number)=>t+Math.round((q-t)/4)*4;
const clamp=(n:number)=>Math.max(0,Math.min(n,1));
const smooth=(x:number)=>x*x*(3-2*x);
function angleFor(i:number,phase:number,mix:number,hot:number){
 const r=(i-phase)*Math.PI/2,c=Math.cos(r),s=Math.sin(r),d=.5+.5*c;
 const scale=.30+.086*d+.348*Math.max(0,c)**2.7;
 const w=scale+mix*(.33+.208*d-scale);
 const arc=Math.abs(s)*(.313+.055*c+mix*(.072-.122*c)),edge=.486-.461*w;
 const blend=Math.max(0,.022-Math.abs(arc-edge));
 const x=.5+Math.sign(s)*(Math.min(arc,edge)-blend*blend/.088);
 const low=.165+.12*d+.113*d*d,floor=low+mix*(.183+.231*d-low);
 const light=.42+.58*d;
 const alpha=(light+.08*mix*(1-d))*((1-mix)*smooth(clamp((c+1)/.63))+mix);
 return {i,x,y:floor-hot*.009,w:w*(1+hot*.029),z:c,a:Math.min(1,alpha+hot*.15),yaw:s*4}
}
type View=ReturnType<typeof angleFor>;
// Each texture has a full-size hero, then four pairs of genuine camera views.
// Both the plinth and its reflection were ray-traced at the same angle.
function frame(k:number){
 const w=k?448:896;
 return {x:k>0?448:0,y:k?840+420*(Math.abs(k)-1):0,w,h:w*15/16}
}
export function Postcards({selected,label,onPick}:{selected:number;label:string;onPick:(n:number)=>void}){
 const host=useRef<HTMLCanvasElement>(null);
 const state=useRef({selected,onPick}),go=useRef<((n:number)=>void)|null>(null);
 useLayoutEffect(()=>{state.current={selected,onPick};go.current?.(selected)},[selected,onPick]);
 useLayoutEffect(()=>{
   const node=host.current!,g=node.getContext('2d',{alpha:true});
   if(!g)return;
   const layers=images.map(()=>new Image());
   const bank=document.createElement('canvas'),aux=bank.getContext('2d')!;
   bank.width=720;bank.height=675;
   const which=state.current.selected;
   let phase=which?which-1:.5,aim=phase,mix=which?0:1,wide=mix;
   let speed=0,zoom=0,prev=0,raf=0,alive=true,hover=-1,held=-1;
   const hot=[0,0,0,0],moves=matchMedia('(prefers-reduced-motion: reduce)');
   let down:{x:number;y:number;phase:number;lastX:number;lastT:number;id:number;time:number;drag:boolean;v:number}|null=null;
   let views:View[]=[];
   function paint(){
     if(!g||!node.width||!node.hasAttribute("data-ready"))return;
     const width=node.width;
     g.clearRect(0,0,width,node.height);
     g.imageSmoothingEnabled=true;g.imageSmoothingQuality='high';
     views=images.map((_,i)=>angleFor(i,phase,clamp(mix),hot[i])).sort((a,b)=>a.z-b.z);
     for(const view of views){
       const {i,x,y,w,a,yaw}=view,im=layers[i];
       if(!im.naturalWidth||a<.002)continue;
       const left=(x-w*.5)*width,top=(y-.625*w)*width,sw=w*width,sh=sw*.9375;
       const lo=Math.floor(yaw),t=yaw-lo;
       g.globalAlpha=a;
       if(t<.016||t>.984){
         const f=frame(Math.round(yaw));g.drawImage(im,f.x,f.y,f.w,f.h,left,top,sw,sh)
       }else{
         const b=Math.min(bank.width,Math.ceil(sw/16)*16),h=b*15/16;
         aux.clearRect(0,0,b,h);
         aux.globalCompositeOperation='lighter';
         for(let j=0;j<2;j++){
           const f=frame(lo+j);aux.globalAlpha=j?t:1-t;
           aux.drawImage(im,f.x,f.y,f.w,f.h,0,0,b,h)
         }
         g.drawImage(bank,0,0,b,h,left,top,sw,sh)
       }
     }
     g.globalAlpha=1
     // Keep the reflected silhouettes away from the metrics, including mid-turn.
     const fade=g.createLinearGradient(0,width*.467,0,node.height*.99);
     fade.addColorStop(0,'#000');fade.addColorStop(.75,'#0003');fade.addColorStop(1,'#0000');
     g.globalCompositeOperation='destination-in';g.fillStyle=fade;g.fillRect(0,0,width,node.height);
     g.globalCompositeOperation='source-over'
   }
   function tick(now:number){
     raf=0;
     let dt=prev?Math.min((now-prev)*.001,.05):1/60;prev=now;
     const dragging=!!down?.drag,reduced=moves.matches;
     for(let i=0;i<4;i++){
       const target=held===i?-.49:hover===i?1:0;
       hot[i]+=(target-hot[i])*(reduced?1:1-Math.exp(-dt*19))
     }
     while(dt>0){
       const h=Math.min(.008,dt);dt-=h;
       if(!dragging){speed+=(225*(aim-phase)-27.2*speed)*h;phase+=speed*h}
       zoom+=(223*(wide-mix)-27*zoom)*h;mix+=zoom*h
     }
     const more=!reduced&&(Math.abs(aim-phase)>.0009||Math.abs(speed)>.008||Math.abs(wide-mix)>.001||Math.abs(zoom)>.008);
     const movingHot=hot.some((v,i)=>Math.abs(v-(held===i?-.49:hover===i?1:0))>.006);
     if(!dragging&&!more){phase=aim;speed=0;mix=wide;zoom=0}
     paint();
     if((more&&!dragging)||movingHot||dragging&&Math.abs(wide-mix)>.003&&!reduced)request();
   }
   function request(){if(!raf&&alive)raf=requestAnimationFrame(tick)}
   function choose(n:number){
     wide=n===0?1:0;aim=nearest(phase,n?n-1:.5);
     if(moves.matches){phase=aim;mix=wide;speed=zoom=0}
     request()
   }
   go.current=n=>{if(!down)choose(n)};
   function resize(){
     const px=Math.max(1,Math.min(1560,Math.round(node.clientWidth*Math.min(devicePixelRatio,3))));
     if(px<=1)return;
     node.width=px;node.height=Math.round(px*node.clientHeight/node.clientWidth);paint()
   }
   function hit(ev:PointerEvent){
     const r=node.getBoundingClientRect(),u=(ev.clientX-r.left)/r.width,v=(ev.clientY-r.top)/r.width;
     for(let k=views.length-1;k>=0;k--){
       const a=views[k],dx=Math.abs(u-a.x)/a.w,dy=(a.y-v)/a.w;
       if(a.a>.2&&dx<.465&&dy>-.102&&dy<.54-.55*dx)return a.i
     }
     return -1
   }
   function start(e:PointerEvent){
     if(down||!e.isPrimary||e.button!==0)return;
     down={x:e.clientX,y:e.clientY,phase,lastX:e.clientX,lastT:e.timeStamp,id:e.pointerId,time:e.timeStamp,drag:false,v:0};
     held=hit(e);hover=-1;node.setPointerCapture(e.pointerId);request()
   }
   function move(e:PointerEvent){
     if(!down){if(e.pointerType==='mouse'){const next=hit(e);if(hover!==next){hover=next;request()}}return}
     if(e.pointerId!==down.id)return;
     const dx=e.clientX-down.x,dy=e.clientY-down.y;
     if(!down.drag&&Math.abs(dx)>6&&Math.abs(dx)>Math.abs(dy)*1.15){down.drag=true;held=-1;wide=0}
     if(!down.drag)return;
     const distance=node.clientWidth*.48;
     const dt=e.timeStamp-down.lastT;
     if(dt>1){down.v=.56*down.v+.44*(down.lastX-e.clientX)/distance*1000/dt;down.lastT=e.timeStamp;down.lastX=e.clientX}
     phase=down.phase-dx/distance;aim=phase;speed=0;request()
   }
   function finish(e:PointerEvent){
     if(!down||e.pointerId!==down.id)return;
     const p=down,pressed=held;down=null;held=hover=-1;
     if(node.hasPointerCapture(e.pointerId))node.releasePointerCapture(e.pointerId);
     let n=state.current.selected;
     if(e.type==='pointerup'){
       if(p.drag){
          const v=e.timeStamp-p.lastT>92?0:Math.max(-4.5,Math.min(4.5,p.v));
          const distance=phase-p.phase;
          let index=Math.round(phase+v*.101);
          if(n&&Math.abs(distance)>.23&&index===Math.round(p.phase))index+=Math.sign(distance);
          n=wrap(index)+1;speed=v
       }else if(pressed>=0&&pressed===hit(e)&&Math.hypot(e.clientX-p.x,e.clientY-p.y)<10)n=pressed+1
     }
     choose(n);if(n!==state.current.selected)state.current.onPick(n)
   }
   function leave(){if(!down){hover=-1;request()}}
   function stop(){if(!down)choose(state.current.selected)}
   const observer=new ResizeObserver(resize);observer.observe(node);
   const events={pointerdown:start,pointermove:move,pointerup:finish,pointercancel:finish,lostpointercapture:finish,pointerleave:leave};
   for(const [name,fn] of Object.entries(events))node.addEventListener(name,fn as EventListener);
   moves.addEventListener('change',stop);resize();
   let loaded=0;
   function reveal(){
      if(!alive||node.hasAttribute("data-ready"))return;
      node.dataset.ready='yes';paint();
      if(!moves.matches)node.animate([{opacity:0,transform:'translateY(5px) scale(.98)'},{opacity:1,transform:'none'}],{duration:314,easing:arrive})
   }
   const timer=window.setTimeout(()=>{if(loaded)reveal()},1900);
   const begin=performance.now();
   for(const [i,im] of layers.entries()){
     im.onload=im.onerror=()=>{loaded++;if(loaded===4||performance.now()-begin>1900)reveal();request()};
     im.decoding='async';im.src='/assets/'+images[i]+'.webp?v=21'
   }
   return ()=>{go.current=null;alive=false;clearTimeout(timer);delete node.dataset.ready;cancelAnimationFrame(raf);observer.disconnect();
     moves.removeEventListener('change',stop);
     for(const [name,fn] of Object.entries(events))node.removeEventListener(name,fn as EventListener);
     layers.forEach(im=>im.onload=im.onerror=null);bank.width=1;bank.height=1
   }
 },[]);
 return <canvas ref={host} className="postcards" role="img" aria-label={label+'城市转盘，可左右拖动或选择下方城市'}/>
}
