import PdfWorker from './pdf.worker?worker';
import type {Job,Profile} from './types';
import type {Packet} from '../app/ui';
import {letters} from './letters';
import {PAGE_W,PAGE_H,type Paint} from './pdf-layout';

let task:Worker|undefined,face:Promise<FontFace>|undefined;
let seq=1,willClose=0;
const bin=(bytes:Uint8Array)=>Array.from(bytes,n=>n.toString(16).padStart(2,'0')).join('');
export const sha=async(bytes:Uint8Array)=>bin(new Uint8Array(await crypto.subtle.digest('SHA-256',new Uint8Array(bytes))));
let head:Promise<ArrayBuffer>|undefined;
async function photo(p:Profile){
 if(!p.photo)return null;
 if(!head)head=fetch('/desk/photo',{cache:'no-store'}).then(async r=>{
  if(!r.ok||!r.headers.get('content-type')?.includes('image/jpeg'))throw Error('照片尚未就绪，请稍后重试。');
  const data=await r.arrayBuffer();if(await sha(new Uint8Array(data))!==p.photo)throw Error('证件照校验失败。');return data
 }).catch(e=>{head=undefined;throw e});
 return head
}
export async function generate(job:Job,p:Profile,sig:string,cb?:(s:string)=>void):Promise<Packet>{
 cb?.('核对经历与照片');
 const portrait=await photo(p);
 cb?.('排版单页简历');
 clearTimeout(willClose);
 if(!task)task=new PdfWorker();
 const key=seq++,worker=task;
 const {bytes,commands}=await new Promise<{bytes:Uint8Array;commands:Paint[]}>((resolve,reject)=>{
  const timer=window.setTimeout(()=>{cleanup();reject(Error('排版耗时较长，请稍后重试。'))},45000);
  const cleanup=()=>{clearTimeout(timer);worker.removeEventListener('message',receive);worker.removeEventListener('error',error)};
  const receive=(v:MessageEvent)=>{if(v.data.key!==key)return;cleanup();if(v.data.error)reject(Error(v.data.error));else resolve(v.data)};
  const error=(v:ErrorEvent)=>{cleanup();worker.terminate();task=undefined;reject(Error('简历组件未加载，请刷新页面后重试。'))};
  worker.addEventListener('message',receive);worker.addEventListener('error',error);
  worker.postMessage({job,p,sig,photo:portrait,key})
 });
 willClose=window.setTimeout(()=>{task?.terminate();task=undefined},90000);
 const hash=await sha(bytes);const src=URL.createObjectURL(new Blob([new Uint8Array(bytes)],{type:'application/pdf'}));
 return {sha:hash,filename:letters(job,p).filename,bytes,src,commands}
}
export async function preview(c:HTMLCanvasElement,ops:Paint[]){
 if(!face)face=new FontFace('FourCitiesSC','url(/assets/FourCitiesSC.ttf)').load().then(v=>{document.fonts.add(v);return v});
 await face;
 const ctx=c.getContext('2d')!,factor=2.1;
 c.width=Math.round(PAGE_W*factor);c.height=Math.round(PAGE_H*factor);
 ctx.scale(factor,factor);ctx.fillStyle='#fff';ctx.fillRect(0,0,PAGE_W,PAGE_H);
 for(const op of ops){
  if(op.kind==='text'){
   ctx.fillStyle=op.ink;ctx.font=op.size+'px FourCitiesSC';ctx.fillText(op.text,op.x,op.y);if(op.bold)ctx.fillText(op.text,op.x+op.size*.014,op.y)
  }else if(op.kind==='rule'){ctx.fillStyle=op.ink;ctx.fillRect(op.x,op.y,op.w,op.h)}
  else if(op.kind==='photo'&&head){
    const pic=await createImageBitmap(new Blob([await head],{type:'image/jpeg'}));ctx.drawImage(pic,op.x,op.y,op.w,op.h);pic.close()
  }
 }
}
