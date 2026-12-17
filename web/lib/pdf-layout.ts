import {letters} from './letters';
import type {Job,Profile} from './types';

export const PAGE_W=595.276,PAGE_H=841.89;
export type Paint=
 | {kind:'text';x:number;y:number;text:string;size:number;ink:string;bold:boolean}
 | {kind:'rule';x:number;y:number;w:number;h:number;ink:string}
 | {kind:'photo';x:number;y:number;w:number;h:number};
export type Measure=(s:string,sz:number)=>number;
const colors=['#161d21','#224c43','#57606a','#c7cdca','#eaeeec','#476372'];
export function design(j:Job,p:Profile,photo:boolean,width:Measure):Paint[]{
 const L=43,R=PAGE_W-43,W=R-L,info=letters(j,p);
 const [ink,deep,mute,line,bg]=colors;
 const accent=({动物实验:deep,生物实验:'#3d5049',质量检测:'#324d63',项目运营:'#533e4f',技术支持:'#385260'})[j.track];
 const role=j.company+'  /  '+j.role;
 function wrap(t:string,s:number,w:number){
  const rows:string[]=[];let word='';
  for(const block of t.replace(/[\t\r\n]+/g,' ').match(/[a-zA-Z0-9_+.#@-]+|./gu)||[]){
   if(word&&width(word+block,s)>w){
    if(/^[。；，、！）：“”]$/.test(block)&&word.length>=2){
     rows.push(word.slice(0,-1));word=word.slice(-1)+block;continue
    }
    rows.push(word.trim());word=''
   }
   if(width(block,s)>w){for(const letter of block){if(width(word+letter,s)>w){rows.push(word);word=''}word+=letter}}
   else word+=block
  }
  if(word)rows.push(word.trim());return rows
 }
 function layout(scale:number){
  const ops:Paint[]=[];
  function text(t:string,x:number,y:number,sz:number,color=ink,bold=false,max=R-x){
   if(!t)return;
   const actual=width(t,sz);if(actual>max)sz=Math.max(7.8,sz*max/actual);
   if(width(t,sz)>max+1)throw Error('有一行文字过长，请缩短公司名、求职意向或联系方式。');
   ops.push({kind:'text',x,y,text:t,size:sz,ink:color,bold})
  }
  const bar=(x:number,y:number,w:number,h:number,color:string)=>ops.push({kind:'rule',x,y,w,h,ink:color});
  const right=(v:string,y:number,n:number)=>text(v,R-width(v,n)-1,y,n,mute);
  const tw=photo?W-96:W;
  if(photo)ops.push({kind:'photo',x:R-72,y:37,w:72,h:93.375});
  text(p.name,L,66,29,ink,true,tw);
  text(role,L,94,14.1,accent,true,tw);
  text([p.tel,p.mail].filter(Boolean).join('    /    '),L,116,10.7,ink,false,tw);
  text(info.timing,L,135,10.4,mute,false,tw);
  bar(L,152,W,1.3,accent);
  let y=157;
  function section(title:string){
    y+=28*scale;bar(L,y-11,3.5,13,accent);text(title,L+10,y,13.1*scale,accent,true);bar(L+79,y-4.4,W-79,.55,line);
    y+=25*scale
  }
  function para(txt:string,x=L,sz=10.65,bold=false,colour=ink,room=R-x,space=17.8){
   for(const ln of wrap(txt,sz*scale,room)){text(ln,x,y,sz*scale,colour,bold,room);y+=space*scale}
  }
  function entry(f:Profile['facts'][number],showLevel=true){
    const hdr=f.title;
    const hh=y;
    const lead=showLevel&&['协助或观摩','练习经历','课程接触','带教下完成'].includes(f.level)?f.level+'  /  ':'';
    const col=80;
    text(hdr,L,y,10.55*scale,ink,true,col-7);
    para(lead+f.text,L+col,10.55,false,ink,W-col,17.6);y=Math.max(hh+18.7*scale,y)+6.6*scale
  }
  section('教育背景');
  text(p.school+'   '+p.faculty,L,y,12.15*scale,ink,true,W-165);
  right(p.education,y,10.2*scale);y+=20*scale;
  para([p.major+'  /  '+p.degree,p.english==='尚未确认通过'?'':p.english].filter(Boolean).join('    ·    '));
  if(p.courses)para('相关课程    '+p.courses,L,10.4,false,mute);
  section('实习经历');
  text(p.company,L,y,12.1*scale,ink,true,W-137);right(p.period,y,10.2*scale);y+=21*scale;
  text(p.title,L,y,10.9*scale,mute,true);y+=24*scale;
  for(const item of info.experience)entry(item);
  if(info.skills.length||p.extra){
   section('相关技能');
   for(const item of info.skills)entry(item);
   if(p.extra)para(p.extra)
  }
  if(info.campus){section('校园经历');entry(info.campus,false)}
  return {ops,y}
 }
 for(let i=0;i<16;i++){
  const doc=layout(1.035-i*.015);
  if(doc.y<PAGE_H-30)return doc.ops
 }
 throw Error('材料超出一页，请在档案中减少展示的经历或缩短描述。')
}
