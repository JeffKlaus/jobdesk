import {safeDetail,boardOf} from './market';
import {cities,type City} from './types';

const valid=(x:string,max:number)=>x&&x.length<=max?x.trim():'';
export function parseShared(raw:string){
 const url=safeDetail(raw),text=raw.slice(0,8000).replace(/https?:\/\/\S+|[\w.-]+@[\w.-]+\.\w+|(?<!\d)1[3-9]\d{9}(?!\d)/g,' ').trim();
 const fields=text.split(/[\n\r|｜]+/).map(s=>s.trim()).filter(Boolean);
 const get=(k:string)=>text.match(new RegExp('(?:'+k+')\\s*[:：]\\s*([^\\r\\n|｜]{1,72})'))?.[1]?.trim()||'';
 const company=get('公司|用人单位|公司名称|企业')||fields.find(s=>/公司|医院|研究院|研究所|检测中心/.test(s)&&s.length<=72&&!/招聘|[:：]/.test(s))||'';
 const role=get('岗位|职位|职位名称|岗位名称')||text.match(/[【「](.{2,65}?)(?:招聘)?[】」]/)?.[1]||fields.find(s=>s!==company&&/生物|动物|检验|检测|试剂|药学|实验|QC|QA|技术支持|质量|实习生/.test(s)&&s.length<=55&&!/[:：]/.test(s))?.split(/\s{1,8}\d/)[0]||'';
 const loc=get('城市|工作地点|地点')||text;
 const city=loc.match(/上海|赣州|广州|深圳/)?.[0] as City|undefined;
 const day=text.match(/(\d{2,4})(?:\s*[-~～至]\s*(\d{2,4}))?\s*元?\s*[/／]天/);
 const month=text.match(/(\d{1,5}(?:\.\d+)?)\s*([万千kK]?)\s*[-~～至]\s*(\d{1,5}(?:\.\d+)?)\s*([万千kK]|元)/);
 const unit=day?'天':'月';
 function scale(v:string){return v==='万'?10000:v==='元'?1:1000}
 const money=day?[+day[1],+(day[2]||day[1])]:month?[Math.round(+month[1]*scale(month[2]||month[4])),Math.round(+month[3]*scale(month[4]))]:[0,0];
 const pay=money[0]<=money[1]&&money[1]<=(day?3000:100000)?money:[0,0];
 const days=Number(text.match(/([1-7])\s*天\s*[/／]周/)?.[1]||text.match(/每周[^\d]{0,7}([1-7])\s*天/)?.[1])||0;
 const months=Number(text.match(/(\d{1,2})\s*个月/)?.[1])||0;
 const split=text.split(/任职要求|岗位要求|职位要求/);
 const summary=split[0].replace(/\s+/g,' ').trim().slice(0,500),requires=(split[1]||'').replace(/^[：:\s]+/,'').replace(/\s+/g,' ').trim().slice(0,500);
 const track=/动物|药效|临床前|毒理/.test(role)?'动物实验':/质量|QC|QA|检测|检验/i.test(role)?'质量检测':/技术支持|仪器/.test(role)?'技术支持':/运营|项目|数据|文档/.test(role)?'项目运营':'生物实验';
 return {url,role:valid(role,82),company:valid(company,72),city,unit,pay,days,months:months<=36?months:0,type:/实习/.test(text)||day||days?'实习':'正式',track,summary,requires}
}
// Only the previewed text fields and canonical public detail URLs can cross the clipper boundary.
export function parseList(value:string) {
 if(!value.startsWith('JOBDESK/2\n')||value.length>190000)return [];
 try{
   const data:unknown=JSON.parse(value.slice(10));
   if(!Array.isArray(data)||data.length>60)return [];
   const seen=new Set<string>();
   return data.flatMap((item:any)=>{
     if(!item||!['url','role','company','city','pay'].every(k=>typeof item[k]==='string'))return [];
     const link=safeDetail(item.url);
     if(!link||seen.has(link)||!boardOf(link)||!cities.includes(item.city)||!valid(item.company,72)||!valid(item.role,82))return [];
     const clean=(s:string,len:number)=>s.replace(/\s+/g,' ').replace(/[<>]/g,'').trim().slice(0,len);
     const role=clean(item.role,82),company=clean(item.company,72);
     if(!company||!role||/纯销售|销售代表|专职饲养|长期夜班|经理|总监|主管|高级|首席/.test(role))return [];
     seen.add(link);
     const reviewed=parseShared('岗位：'+role+'\n公司：'+company+'\n城市：'+item.city+'\n'+clean(item.pay,50)+'\n'+link);
     return [{...reviewed,city:item.city as City,url:link,role,company,summary:'来自'+boardOf(link)+'的职位列表，需阅读完整职责。',requires:'学历与岗位要求待确认',major:'待确认',room:'未知'}]
   })
 }catch{return []}
}
