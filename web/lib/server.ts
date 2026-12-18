import {type Env,json,common,locate,owner,sameOrigin,readBody,readJson,check,digestHex,open,save,safeError,DeskError,allowFile,signature,record,isLocal} from './storage';
import {change} from './actions';
import {ingest} from './source';
import {registerPDF} from './mailbox';
import {letters,sameJob} from './letters';
import {day,clock} from './types';
import {bridgePage} from './mobile';

export async function router(r:Request,e:Env){
 try{
  const u=new URL(r.url),op=u.pathname.replace(/^\/desk\//,'').replace(/\/$/,'');
  await owner(r,e);
  if(r.method==='GET'){
   if(op==='mobile')return bridgePage();
   if(op==='revision')return json({rev:await e.DB.prepare('select coalesce(max(n),0) as n from revisions').first('n')});
   const s=await open(e),d=s.d;
   if(op==='data')return json({data:d,local:isLocal(r)});
   if(op==='export')return new Response(JSON.stringify(d),{headers:{...common,'content-type':'application/json','content-disposition':'attachment; filename="my-career-'+day()+'.json"','content-security-policy':"default-src 'none'"}});
   if(op==='photo'){
    check(d.profile.photo,'未设置证件照。',404);
    const photo=await e.BUCKET.get('photos/'+d.profile.photo+'.jpg');check(photo,'尚未上传证件照。',404);
    return new Response(photo.body,{headers:{...common,'content-type':'image/jpeg'}})
   }
   if(op==='pdf'){
    const key=u.searchParams.get('sha')||'';
    check(/^[a-f0-9]{64}$/.test(key)&&allowFile(d,key),'未找到该简历。',404);
    const pdf=await e.BUCKET.get('files/'+key+'.pdf');check(pdf,'无法读取文件。',404);
    const j=locate(d,pdf.customMetadata?.id||'');
    const file=d.batches.flatMap(b=>b.list).find(m=>m.sha===key)?.filename||letters(j,d.profile).filename;
    return new Response(pdf.body,{headers:{...common,'content-type':'application/pdf','content-disposition':(u.searchParams.has('download')?'attachment':'inline')+"; filename*=UTF-8''"+encodeURIComponent(file),'content-security-policy':"default-src 'none'; frame-ancestors 'self'"}})
   }
  }
  check(r.method==='POST','未知入口。',404);
  sameOrigin(r);
  const s=await open(e),d=s.d;
  const version=Number(r.headers.get('x-folio-version'));
  check(version===d.rev,'另一台设备已更新。请核对同步内容后重试。',409);
  if(op==='pdf'){
   const j=locate(d,u.searchParams.get('id')||'');
   check(r.headers.get('content-type')==='application/pdf','只接受本站生成的 PDF。');
   const sha=await registerPDF(e,d,j,await readBody(r,1800000));
   record(d,j.id).file=sha;
   await save(e,s);return json({data:d,result:sha})
  }
  if(op==='action'){
   const a=await readJson(r);
   if(a.op==='signature')return json({result:await signature(locate(d,a.id),d)});
   const first=d.runs[0];
   const old=a.op==='discover'?new Map(d.jobs.map(j=>[j.id,JSON.stringify(j)])):null;
   const result=await change(e,d,a);
   if(a.op==='readDetail'||(a.op==='discover'&&d.runs[0]===first))return json({data:d,result});
   try{await save(e,s)}
   catch(err){
     if(!old||!(err instanceof DeskError)||err.status!==409)throw err;
     // A search can overlap a star/note edit. Rebase only unchanged listings on the latest snapshot.
     const fresh=await open(e),dest=fresh.d,run=d.runs[0],duplicate=dest.runs.find(x=>x.rid===run.rid);
     if(duplicate)return json({data:dest,result:duplicate});
     if(dest.profile.cities.join()!==d.profile.cities.join())throw err;
     const priorCount=run.added;run.added=0;
     for(const j of d.jobs){
       const base=old.get(j.id);
       if(!base){
         if(!dest.jobs.some(v=>sameJob(j,v))){dest.jobs.push(j);run.added++}
       }else if(JSON.stringify(j)!==base){
         const index=dest.jobs.findIndex(x=>x.id===j.id);
         if(index>=0&&JSON.stringify(dest.jobs[index])===base)dest.jobs[index]=j
       }
     }
     if(run.added!==priorCount)run.note+=' 已合并其他设备的重复岗位。';
     dest.runs.unshift(run);await save(e,fresh);return json({data:dest,result:run})
   }
   return json({data:d,result})
  }
  throw new DeskError('未找到操作。',404)
 }catch(e1){
  if(isLocal(r)&&!(e1 instanceof DeskError))console.error((e1 as Error)?.name,(e1 as Error)?.message?.slice(0,145));
  return json({error:safeError(e1)},e1 instanceof DeskError?e1.status:e1 instanceof Error&&e1.name==='ZodError'?400:500)
 }
}
