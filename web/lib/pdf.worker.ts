import {PDFDocument, rgb, pushGraphicsState, popGraphicsState, setTextRenderingMode, TextRenderingMode, setLineWidth, setStrokingRgbColor} from 'pdf-lib';
import fontkit from '@pdf-lib/fontkit';
import {design, PAGE_W, PAGE_H} from './pdf-layout';
import type {Profile,Job} from './types';
const ctx=self as any;
let face:Promise<ArrayBuffer>|undefined;
const color=(s:string)=>rgb(parseInt(s.slice(1,3),16)/255,parseInt(s.slice(3,5),16)/255,parseInt(s.slice(5,7),16)/255);
async function run(j:Job,p:Profile,sig:string,photo:ArrayBuffer|null){
 const file=await PDFDocument.create({updateMetadata:false});
 file.setTitle(p.name+' - '+j.role);file.setAuthor(p.name);file.setSubject(j.company);file.setProducer('JobDesk');
 file.registerFontkit(fontkit);
 if(!face)face=fetch('/assets/FourCitiesSC.ttf').then(async r=>{if(!r.ok)throw Error('本地中文字库暂时无法读取。');return await r.arrayBuffer()});
 const font=await file.embedFont(await face,{subset:true,customName:'FourCitiesSC'});
 const has=new Set(font.getCharacterSet());
 const cache=new Map<string,number>();
 const measure=(v:string,h:number)=>{if(!cache.has(v))cache.set(v,font.widthOfTextAtSize(v,1));return cache.get(v)!*h};
 const commands=design(j,p,!!photo,measure);
 const unknown=[...new Set(commands.flatMap(op=>op.kind==='text'?[...op.text].filter(ch=>!has.has(ch.codePointAt(0)!)):[]))];
 if(unknown.length)throw Error('简历暂不能显示以下字符，请换用常用字后再导出 '+unknown.slice(0,12).join(' '));
 const page=file.addPage([PAGE_W,PAGE_H]);
 for(const op of commands){
  const {x,y}=op;
  if(op.kind==='rule')page.drawRectangle({x,y:PAGE_H-y-op.h,width:op.w,height:op.h,color:color(op.ink)});
  else if(op.kind==='photo'&&photo){const image=await file.embedJpg(photo);page.drawImage(image,{x,y:PAGE_H-y-op.h,width:op.w,height:op.h})}
  else if(op.kind==='text'){
   const pigment=color(op.ink);
   if(op.bold)page.pushOperators(pushGraphicsState(),setStrokingRgbColor(pigment.red,pigment.green,pigment.blue),setLineWidth(op.size*.018),setTextRenderingMode(TextRenderingMode.FillAndOutline));
   page.drawText(op.text,{font,x,y:PAGE_H-y,size:op.size,color:pigment});
   if(op.bold)page.pushOperators(popGraphicsState())
  }
 }
 const buf=await file.save({useObjectStreams:false});
 const tail=new TextEncoder().encode('\n%JobDesk-'+j.id+'-'+sig+'\n');
 const bytes=new Uint8Array(buf.byteLength+tail.byteLength);bytes.set(buf);bytes.set(tail,buf.byteLength);
 return {bytes,commands}
}
ctx.onmessage=async(evt:MessageEvent)=>{
 const {job,p,sig,photo,key}=evt.data;
 try{const r=await run(job,p,sig,photo);ctx.postMessage({key,...r},[r.bytes.buffer])}
 catch(err:any){ctx.postMessage({key,error:err?.message||'排版失败，请重试。'})}
};
