import {z} from 'zod';
import {marketAllowed,boardOf} from './market';
import {type Desk,type Job,type Run,day,dt,simple,id,cities,str,jobSchema,validDate} from './types';
import {normalizeJob,mergeJob,sameJob} from './letters';
import {rnd,check,DeskError} from './storage';



export function sourceAllowed(s:string){
 const u=new URL(s);
 return marketAllowed(s)||u.origin==='https://www.shixiseng.com'&&/^\/intern\/inn_[a-z0-9]{10,20}$/.test(u.pathname)&&(!u.search||u.search==='?pcm=pc_SearchList')||
 u.origin==='https://www.qfyy.com.cn'&&u.pathname==='/join-list'&&/^(?:\?page=\d{1,2})?$/.test(u.search)||
 u.origin==='https://obiosh.com'&&/^\/RD_Technology\/\d{1,5}$/.test(u.pathname)&&!u.search
}
export const parseSource=(html:string)=>html.replace(/<(script|style|template|noscript)\b[^>]*>[\s\S]*?<\/\1\s*>/ig,' ').replace(/<!--[\s\S]*?-->/g,' ').replace(/<[^>]+>/g,' ').replace(/&nbsp;|&#160;|\u00a0/gi,' ').replace(/\s+/g,' ').trim().slice(0,100000);
const tidy=(s:string)=>s.normalize('NFKC').replace(/[\s·（）()_-]+/g,'').toLowerCase();
export function extractState(j:Job,s:string){
 const t=tidy(s);
 if(/验证码验证|请完成安全验证|访问过于频繁|需要登录|网站维护中/.test(s.slice(0,250)))return null;
 if(j.url.includes('www.shixiseng.com/')){
   if(!/职位描述|投递要求/.test(t)||!t.includes(j.city))return null;
   const down=/当前职位已下线|职位已下架|该职位已关闭/.test(t);
   if(!down&&!/投个简历|立即投递/.test(t))return null;
   const dl=validDate.safeParse(s.match(/截止日期\s*[:：]?\s*(\d{4}-\d{2}-\d{2})/)?.[1]||'');
   const deadline=dl.success&&dl.data||j.deadline;
   const state:Job['state']=down?'下线':deadline&&deadline<day()?'过期':j.state==='在列'?'在列':'待核实';
   const terms=s.match(/(\d{2,4})\s*[-~～]\s*(\d{2,4})\s*\/天.{0,35}?(\d)天[\/／]周.{0,8}?实习(\d+)个月/);
   const altered=!!terms&&j.unit==='天'&&j.pay[0]>0&&((+terms[1]!==j.pay[0]||+terms[2]!==j.pay[1])&&!j.id.startsWith('obio-')||(+terms[3]!==j.days&&j.days>0)||(+terms[4]!==j.months&&j.months>0));
   return {state,deadline,note:down?'招聘页显示“当前职位已下线”。':altered?'薪酬或出勤与记录不同，需重新核对。':'已检查投递入口及截止信息。',changed:altered&&!down};
 }
 if(boardOf(j.url)){
   if(/安全验证|请进行验证|请稍候|登录后查看|连接安全性/.test(s.slice(0,160)))return null;
   if(/该职位已下线|职位已下架|该职位已关闭|已停止招聘|职位已过期/.test(s.slice(0,450)))return {state:'下线' as const,deadline:j.deadline,note:'平台显示岗位已下线。',changed:false};
   if(!/职位描述|岗位职责|任职要求|职位信息/.test(s)||!t.includes(tidy(j.city))||!t.includes(tidy(j.role))||!t.includes(tidy(j.company)))return null;
   return {state:j.state,deadline:j.deadline,note:'已读取职位正文。入职时间和名额请与招聘方核对。',changed:false}
 }
 const confirmed=j.id==='obio-lab'?t.includes('实验室技术员')&&t.includes('个人姓名+毕业院校+专业+应聘职位+意向城市'):
 j.id==='qf-intern'?t.includes('不承诺转正')&&t.includes('实习协议')&&t.includes('赣州'):
 t.includes(tidy(j.role.split('（')[0]))&&t.includes(tidy(j.city));
 if(!confirmed||j.contact&&!t.includes(j.contact.toLowerCase()))return null;
 return {state:j.state,deadline:j.deadline,note:'已找到招聘正文。名额与入职安排仍以招聘方答复为准。',changed:false}
}
export const subjects=[['实验','QC'],['生物','质量'],['医药','检测'],['医药运营','科研助理']] as const;
export const directory='https://obiosh.com/campus_recruitment';
export const searchUrl=(city:string,word:string)=>'https://www.shixiseng.com/interns?page=1&type=intern&keyword='+encodeURIComponent(word)+'&city='+encodeURIComponent(city);
const indexes=new Set([directory,'https://www.qfyy.com.cn/join-list',...cities.flatMap(c=>subjects.flat().map(w=>searchUrl(c,w)))]);
export async function publicHtml(link:string,timeout=8500){
 check(sourceAllowed(link)||indexes.has(link),'该来源需通过 ChatGPT 核对。');
 const resp=await fetch(link,{redirect:'manual',signal:AbortSignal.timeout(timeout),headers:{Accept:'text/html,application/xhtml+xml','Accept-Language':'zh-CN,zh;q=0.9'}});
 if(!resp.ok||!resp.body||!resp.headers.get('content-type')?.includes('text/html')){
  await resp.body?.cancel();throw new DeskError(resp.status!==200?'HTTP '+resp.status:'该格式需要人工复核')
 }
 const r=resp.body.getReader(),limit=link.includes('www.zhaopin.com/')?3400000:1600000;
 const chunks:Uint8Array[]=[];let bytes=0;
 while(true){
   const chunk=await r.read();if(chunk.done)break;bytes+=chunk.value.byteLength;
   if(bytes>limit){await r.cancel();throw new DeskError('正文过大，转人工复核')}
   chunks.push(chunk.value)
 }
 const buf=new Uint8Array(bytes);let offset=0;
 for(const x of chunks){buf.set(x,offset);offset+=x.byteLength}
 const meta=resp.headers.get('content-type')+' '+new TextDecoder().decode(buf.subarray(0,2500));
 return new TextDecoder(/(?:charset|encoding)\s*=\s*["']?(gbk|gb2312|gb18030)/i.test(meta)?'gb18030':'utf-8').decode(buf)
}
export async function fetchPublic(link:string){return parseSource(await publicHtml(link))}
export async function verifySources(d:Desk,ids:string[]){
 const list=z.array(id).min(1).max(8).parse(ids).map(v=>d.jobs.find(j=>j.id===v)).filter(Boolean) as Job[];
 check(list.length,'没有待核验岗位。');
 const errors:string[]=[],urls=[...new Set(list.map(j=>j.url))];let updated=0;
 let i=0;
 async function next(){
  while(i<urls.length){
   const s=urls[i++],items=list.filter(j=>j.url===s);
   if(!sourceAllowed(s)||/\.pdf(?:#|\?|$)/i.test(s)){errors.push(items[0].company+' · 需要在原文核验，未自动抓取。');continue}
   let text='',fail='';
   try{text=await fetchPublic(s)}catch(e){fail=e instanceof DeskError?e.message:'网络或访问受限'}
   for(const j of items){
    const result=text&&extractState(j,text);
    if(!result){
     j.health=fail?'连接失败':'需复查';j.checkedNote=fail||'未能确认岗位正文或投递方式。';
     errors.push(j.company+' · '+j.checkedNote);continue
    }
    j.checked=Date.now();j.checkedNote=result.note;j.health=result.changed?'需复查':'已核对';
    if(result.changed)errors.push(j.company+' · '+j.checkedNote);
    j.state=result.state;j.deadline=result.deadline;updated++
   }
  }
 }
 await Promise.all(Array.from({length:3},next));
 const run:Run={time:Date.now(),kind:'核验',source:'官网与招聘平台',urls:urls.length,added:0,updated,errors,note:'仅核验已有来源。访问失败时保留上一次成功的记录。',rid:'v'+rnd(),cities:[...new Set(list.map(j=>j.city))]};
 d.runs.unshift(run);
 return run
}
export const runInput=z.object({rid:id,kind:z.enum(['晨报','晚报','手动','补充']),cities:z.array(z.enum(cities)).min(1).max(4),source:simple(56),note:str(320).default(''),jobs:z.array(z.object({}).passthrough()).max(48),errors:z.array(simple(210)).max(40).default([]),urls:z.number().int().min(0).max(500).optional()});
export function ingest(d:Desk,raw:unknown){
 const v=runInput.parse(raw);
 const existing=d.runs.find(r=>r.rid===v.rid);
 if(existing)return {run:existing,duplicate:true};
 const now=Date.now(),seen=new Set<string>(),notes=[...v.errors];let added=0,updated=0;
 for(const item of v.jobs){
  const incoming=normalizeJob({...item,id:item.id||'job-'+rnd()},now);
  check(v.cities.includes(incoming.city),'城市与本次检索范围不一致。');
  check(!incoming.published||incoming.published<=day(now),'发布或刷新日期晚于今天。');
  const old=d.jobs.find(j=>sameJob(j,incoming));
  if(old&&old.contact&&(incoming.contact!==old.contact||incoming.url!==old.url)&&old.state!=='下线'){
   notes.push(old.company+' · 收件人或网址有变化，请复核，保留原记录。');old.health='需复查';continue
  }
  if(old&&old.state==='下线'&&incoming.state!=='下线'){
   notes.push(old.company+' · 原岗位已下线，需人工确认新职位。');continue
  }
  check(!incoming.contact||incoming.health==='已核对'&&['企业官网','高校就业网','政府网站','科研院所'].includes(incoming.source),'邮件投递地址仅接受核验过的机构网页。');
  const isNew=mergeJob(d.jobs,incoming);
  if(isNew)added++;else updated++;
  seen.add(incoming.url)
 }
 const row:Run={time:now,kind:v.kind,rid:v.rid,cities:[...new Set(v.cities)],note:v.note,source:v.source,urls:v.urls??seen.size,added,updated,errors:notes};
 d.runs.unshift(row);return {run:row,duplicate:false}
}
