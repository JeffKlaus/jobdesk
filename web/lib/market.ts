import {cities,type City,type Run} from './types';

export const platforms=['智联招聘','前程无忧','BOSS直聘'] as const;
export type Board=typeof platforms[number];
const ids=[
 ['538','020000','101020100'],['697','130800','101240700'],
 ['763','030200','101280100'],['765','040000','101280600']
];
export function findLink(board:Board,city:City,query:string){
 const [zl,area,boss]=ids[Math.max(0,cities.indexOf(city))],term=encodeURIComponent(query.trim().slice(0,35)||'生物实验');
 return board==='智联招聘'?'https://www.zhaopin.com/jobs/?jl='+zl+'&pageMode=search&kw='+term:
 board==='前程无忧'?'https://we.51job.com/pc/search?jobArea='+area+'&keyword='+term:
 'https://www.zhipin.com/web/geek/job?query='+term+'&city='+boss
}
// Beijing 08:00 and 20:00 coincide with 00:00 and 12:00 UTC.
export function windowOf(now:number,scope:readonly string[]){
 const period=Math.floor(now/43200000),mask=cities.map(c=>scope.includes(c)?1:0).join('');
 return {key:'open-'+period+'-'+mask,kind:period%2?'晚报' as const:'晨报' as const,slot:period%4,mask}
}
export function openingDue(runs:Run[],now:number,scope:readonly string[]){
 const win=windowOf(now,scope);
 return !runs.some(r=>r.rid===win.key||r.rid.startsWith('public-')&&r.time>=now-600000&&cities.every(c=>r.cities.includes(c)===scope.includes(c)))
}
export function boardOf(link:string):Board|undefined{
 if(/^https:\/\/www\.zhaopin\.com\/jobdetail\/CC[A-Za-z0-9]{8,52}\.htm$/.test(link))return platforms[0];
 if(/^https:\/\/jobs\.51job\.com\/[a-z0-9-]{1,48}\/\d{6,12}\.html$/.test(link))return platforms[1];
 if(/^https:\/\/www\.zhipin\.com\/job_detail\/[a-zA-Z0-9_~-]{10,70}\.html$/.test(link))return platforms[2];
}
export function safeDetail(value:string){
 const url=value.replace("https://m.zhipin.com/job_detail/","https://www.zhipin.com/job_detail/").match(/https:\/\/(?:www\.zhaopin\.com\/jobdetail\/CC[a-zA-Z0-9]+\.htm|jobs\.51job\.com\/[a-z0-9-]+\/\d+\.html|www\.zhipin\.com\/job_detail\/[a-zA-Z0-9_~-]+\.html)(?![a-zA-Z\d./])/i)?.[0]||'';
 return boardOf(url)?url:''
}
export const topics=['生物实验','动物实验','检测实习生','生物实习生'];
// Independent public indexes. Search dialogs can point the applicant to a logged-in
// platform. The server only fetches exactly these catalogs and typed job pages.
const zlSeeds=[
 ['CCL1347051750J40890668011','CC000518670J40755684506'],
 ['CC190164120J40108918504','CC190164120J41028125104'],
 ['CC245784810J40419506508','CC855482070J40737213810'],
 ['CC240000210J40835674116','CC240000210J40858870016']
];
const hubs=[["5a026f5cf5e249009f55f7eb9f3f3045","ead60080b8e543a6b96d0b74fb812502"],["",""],["6d7327bf7d454c6ea04932f8980fee3d","a06158b11b76454e9909fa7ef8d36c98"],["2b26ce14380a4e90a89fb08f35e86094","1f4a09a072e945b1a623f0a84371dd1a"]];
const ads=['37/36544/36543284','','38/37922/37921042','39/38245/38244499'];
export function browseIndex(city:City,slot:number){
 const key=hubs[cities.indexOf(city)][slot%2];return key?'https://www.zhaopin.com/zhaopin/'+key+'/':''
}
export function publicBoards(city:City,slot:number){
 const i=cities.indexOf(city),s=slot%4;
 return platforms.map((board,n)=>({board,city,url:n===0?'https://www.zhaopin.com/jobdetail/'+zlSeeds[i][s%2]+'.htm':
 n===1&&ads[i]?'https://companyadc.51job.com/companyads/ads/'+ads[i]+'/index.htm':findLink(board,city,topics[s])}))
}
const allowedIndexes=new Set(cities.flatMap(c=>topics.flatMap((_,i)=>[...publicBoards(c,i).map(x=>x.url),browseIndex(c,i)])).filter(Boolean));
export const marketAllowed=(url:string)=>!!boardOf(url)||allowedIndexes.has(url);
export type ChannelResult={name:string;city:string;found:number;added:number;updated:number;status:'已核对'|'仅线索'|'未命中'|'需打开'|'访问失败';info?:string};
export const rollup=(run?:Run)=>{
 if(!run)return '查看来源';
 const channels=run.channels||[];
 if(run.ok===0)return '更新未成功 · 保留上次结果';
 const n=new Set(channels.filter(x=>x.status==='需打开'||x.status==='访问失败').map(x=>x.name)).size;
 return '新增 '+run.added+' · 复核 '+run.updated+(n?' · '+n+' 个平台待查':run.errors.length?' · 部分待查':'')
};
