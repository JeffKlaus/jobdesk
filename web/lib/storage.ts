import {type Desk, type Job, empty, blank, day, type RecordInfo} from './types';
import {initial} from './profile';
import {z} from 'zod';

export type Env=Cloudflare.Env;
export class DeskError extends Error{constructor(message:string, public status=400){super(message)}}
export function check(v:unknown,msg:string,status=400):asserts v {if(!v)throw new DeskError(msg,status)}
export function safeError(e:unknown){return e instanceof DeskError?e.message:e instanceof z.ZodError?'请检查输入的 '+e.issues.slice(0,3).map(x=>x.path.join('.')+' '+(x.message.match(/[\u4e00-\u9fa5]/)?x.message:'格式有误')).join('、'):'服务暂时没有完成请求，请稍后重试。'}
export const common={'cache-control':'private, no-store, max-age=0','x-content-type-options':'nosniff','referrer-policy':'no-referrer','cross-origin-resource-policy':'same-origin'};
export const json=(value:unknown,status=200)=>Response.json(value,{headers:common,status});
export const hex=(a:ArrayBuffer)=>Array.from(new Uint8Array(a),x=>x.toString(16).padStart(2,'0')).join('');
export const digestHex=async(a:string|ArrayBuffer)=>hex(await crypto.subtle.digest('SHA-256',typeof a==='string'?new TextEncoder().encode(a):a));
export const rnd=(n=8)=>hex(crypto.getRandomValues(new Uint8Array(n)).buffer);
export const cleanId=(s:string)=>/^[\w-]{2,80}$/.test(s)&&!Object.hasOwn(Object.prototype,s);
export const realDate=(s:string)=>!s||/^\d{4}-\d\d-\d\dT\d\d:\d\d$/.test(s)&&Number.isFinite(Date.parse(s+':00+08:00'))&&s.slice(0,10)===day(Date.parse(s+':00+08:00'));
export const locate=(d:Desk,id:string)=>{const j=d.jobs.find(j=>j.id===id);check(j&&cleanId(id),'没有找到该岗位。',404);return j};
export function record(d:Desk,id:string){locate(d,id);return d.records[id]??(d.records[id]=blank())}
export function log(r:RecordInfo,kind:string,text='',msg='',reply='',when=Date.now()){r.events.unshift({kind,text,time:when,msg,reply,handled:false})}
export const apiHost=import.meta.env.VITE_DESK_ORIGIN||'';
export const isLocal=(r:Request)=>import.meta.env.DEV&&['localhost','127.0.0.1','[::1]'].includes(new URL(r.url).hostname);
export async function owner(r:Request,e:Env){
 const local=isLocal(r);
 if(!local)check(Boolean(apiHost)&&new URL(r.url).origin===apiHost&&apiHost.endsWith('.chatgpt.site'),'需要受信任的站点入口。',403);
 const uid=local?'local_only':r.headers.get('oai-authenticated-user-id');
 const mail=local?'local@example.invalid':r.headers.get('oai-authenticated-user-email')?.toLowerCase().trim();
 check(uid&&mail,'请先使用 ChatGPT 账号登录。',401);
 check(local?uid==='local_only':e.DESK_OWNER&&mail===e.DESK_OWNER.toLowerCase().trim(),'仅限网站所有者使用。',403);
 const fingerprint=await digestHex(uid);
 const db=e.DB;
 const key='owner';
 const get=()=>db.prepare('select v from records where k=?').bind(key).first<string>('v');
 let val=await get();
 if(!val){await db.prepare('insert or ignore into records(k,v) values (?,?)').bind(key,fingerprint).run();val=await get()}
 check(fingerprint===val,'请使用首次登录的账号。',403)
}
export function sameOrigin(r:Request){
 const o=r.headers.get('origin'),site=r.headers.get('sec-fetch-site');
 check(!site||site==='same-origin','请求来源不受信任。',403);
 check((!!apiHost&&o===apiHost)||isLocal(r)&&o===new URL(r.url).origin,'请从自己的求职手册发起操作。',403);
 check(r.headers.get('x-folio-action')==='desk','请求缺少校验信息。',403);
}
export async function readBody(r:Request,size=320000){
 check(Number(r.headers.get('content-length')||0)<=size,'请求过大。',413);
 const bytes=await r.arrayBuffer();check(bytes.byteLength<=size,'请求过大。',413);
 return bytes
}
export async function readJson(r:Request){
 check(r.headers.get('content-type')?.includes('application/json'),'请输入 JSON 数据。',415);
 const b=await readBody(r);
 try{const v=JSON.parse(new TextDecoder().decode(b));check(v&&typeof v==='object'&&!Array.isArray(v),'请求格式错误。');return v}
 catch{throw new DeskError('请求格式错误。')}
}
function rows(d:Desk){
 const out=new Map<string,string>();
 const set=(k:string,v:any)=>{const s=JSON.stringify(v);check(new TextEncoder().encode(s).length<1400000,'单组数据过大，请缩短内容。');out.set(k,s)};
 set('profile',d.profile);set('created',d.created);set('runs',d.runs);set('requests',d.requests);
 d.jobs.forEach(j=>set('j:'+j.id,j));d.batches.forEach(b=>set('b:'+b.code,b));
 Object.entries(d.records).forEach(([k,v])=>set('r:'+k,v));
 Object.entries(d.learning).forEach(([k,v])=>set('l:'+k,v));return out
}
export type Snapshot={d:Desk;before:Map<string,string>};
export async function snapshot(e:Env):Promise<Snapshot>{
 const [values,revs]=await e.DB.batch<{k:string;v:string;n:number}>([e.DB.prepare("select k,v from records where k<>'owner' order by rowid"),e.DB.prepare("select coalesce(max(n),0) as n from revisions")]);
 const before=new Map(values.results.map(row=>[row.k,row.v]));
 const d=empty();d.rev=revs.results[0].n;
 if(!d.rev){
  const seed=initial();
  return {before,d:seed}
 }
 for(const [k,v] of before){
   const val=JSON.parse(v),name=k.slice(2);
   if(k.startsWith('j:'))d.jobs.push(val);
   else if(k.startsWith('l:')&&!Object.hasOwn(Object.prototype,name))d.learning[name]=val;
   else if(k.startsWith('b:'))d.batches.unshift(val);
   else if(k.startsWith('r:')&&cleanId(name))d.records[name]=val;
   else if(k==='profile'||k==='created'||k==='requests'||k==='runs')Object.assign(d,{[k]:val});
 }
 d.batches.sort((a,b)=>b.created-a.created);
 check(d.profile&&Array.isArray(d.jobs),'求职数据未就绪。',503);
 return {d,before}
}
export async function save(e:Env,s:Snapshot){
 const d=s.d;d.requests=d.requests.slice(0,80);d.runs=d.runs.slice(0,200);
 const changes=Array.from(rows(d)).filter(([k,v])=>s.before.get(k)!==v);
 if(!changes.length)return;
 const next=d.rev+1;
 const queries=[e.DB.prepare("insert into revisions(n,ts) values (?,?)").bind(next,Date.now())];
 // A unique next revision and all writes form one atomic D1 batch.
 for(let i=0;i<changes.length;i+=28){
  const chunk=changes.slice(i,i+28);
  queries.push(e.DB.prepare("insert into records(k,v) values "+chunk.map(()=>'(?,?)').join(',')+" on conflict(k) do update set v=excluded.v").bind(...chunk.flat()))
 }
 try{await e.DB.batch(queries);d.rev=next}
 catch(err){if(/unique|primary key|constraint/i.test(String(err)))throw new DeskError('另一台设备刚刚更新了这里，已保留你的草稿，请核对后重试。',409);throw err}
}
export async function open(e:Env){
 const s=await snapshot(e);
 if(!s.d.rev){
  try{await save(e,s)}catch(err){if(!(err instanceof DeskError&&err.status===409))throw err}
  return snapshot(e)
 }
 return s
}
export async function signature(j:Job,d:Desk){
 const {checked,first,checkedNote,otherUrls,...stable}=j;
 return digestHex(JSON.stringify([stable,d.profile]))
}
export function allowFile(d:Desk,key:string){
 return d.batches.some(b=>b.list.some(m=>m.pdf===key))||Object.values(d.records).some(v=>v.file===key)
}
