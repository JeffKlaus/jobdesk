import {z} from 'zod';
import {cities,day,type Desk,type Job,type Run,validDate,jobSchema} from './types';
import {directory,subjects,searchUrl,parseSource,publicHtml,extractState} from './source';
import {canonical,normalizeJob,parseSignals,sameJob} from './letters';
import {rnd,DeskError,check} from './storage';

type City=typeof cities[number];
const platform='https://www.shixiseng.com';
const company='https://obiosh.com';
const qf='https://www.qfyy.com.cn/join-list';
const plain=(s:string)=>parseSource(s).replace(/&[a-z#\d]+;/gi,' ').replace(/\s+/g,' ').trim();
const untrusted=/验证码验证|请完成安全验证|访问过于频繁|需要登录|网站维护中|请求受限|验证您的身份/;
const rules:[RegExp,Job['track']][]=[
 [/动物实验|实验动物|药效|临床前|药理|毒理|动物技术/i,'动物实验'],
 [/QC\b|QA\b|质量(?:管理|控制|体系|检测|检验|实习|保证)|食品检测|药品检验|微生物检测|理化检验|检测技术/i,'质量检测'],
 [/仪器|设备验证|技术支持|实验室管理|应用工程师/,'技术支持'],
 [/生物|细胞|实验室|试剂|实验员|免疫|分子|微生物|实验助理|实验技术|药物研发|药学|工艺研发/,'生物实验'],
 [/医药运营|临床试验|临床研究|文档|数据整理|科研服务|科研助理|学术|项目运营|项目助理|注册专员|医学资料|数据管理|研发助理/,'项目运营']
];
function trackOf(role:string,text:string){
 const t=role+' '+text;
 if(/建筑|道路桥梁|电商主播|游戏运营|房产|房地产|人力资源|招聘专员|校园大使|会计|财务|人事|纯销售|销售顾问|电话销售|销售代表|招商|医药代表|人力|法务|律师|总监|经理|高级|主管|总裁|总监|组长|司机|保安|操作员|焊工|电工|桥梁|互联网开发|土木|汽车工程|地产|软件测试|研发负责人/.test(role))return;
 if(!/医药|药物|制药|药业|临床|生物|细胞|分子|药学|医疗|动物|实验室|微生物|检测技术|食品|试剂|医学|实验员|生命科学|药厂|化学|科研|药品|医院|质检|诊断/i.test(t))return;
 return (rules.find(([r])=>r.test(role))||rules.find(([r])=>r.test(text)))?.[1]
}
function jobBase(company:string,role:string,city:City,description:string,kind:Job['type'],url:string,now:number){
 const track=trackOf(role,company+' '+description);
 if(!track||!company||company.length>72||!role||role.length>82)return;
 if(/设备工程师|工艺员/.test(role)&&!/应届|专业不限|可实习|生物类/.test(description))return;
 const s=parseSignals(role+'。'+description);
 const subject=/生物科学|生物学|生物类|生物技术|生命科学/.test(description)?'生物相关':'专业范围待确认';
 const degree=s.degree==='待核实'?'学历待确认':s.degree;
 const years=s.years?'需核实 '+s.years+' 年经验要求':'未提取到明确工作年限';
 const majors=/生物科学|生命科学|生物学类|生物类/.test(description)?'相近':'待确认';
 const skillText=s.skills.length?'，涉及'+s.skills.slice(0,4).join('、'):'';
 return {id:'post-'+rnd(),...s,company,role,city,url,track,type:kind,health:'已核对',major:majors,
     checked:now,first:now,state:'在列',source:'企业官网',unit:'月',contact:'',checkedNote:'来自公开招聘正文，金钱、地点与到岗时间请以原文或 HR 确认为准。',
     summary:track+'方向的'+kind+'岗位'+skillText+'。',requires:[degree,subject,years].join('，')+'。',
     questions:['到岗安排、部门名额和实际工作内容是否与本人计划一致？'],priority:''}
}
function finish(v:any,now:number){
 if(!v)return;
 try{const record=normalizeJob(v,now,true);return jobSchema.parse(record)}catch{return}
}
export function platformLinks(html:string){
 const urls=new Set<string>();
 for(const item of html.matchAll(/<a\b[^>]{0,520}?\shref=["'](https:\/\/www\.shixiseng\.com\/intern\/inn_[a-z0-9]{10,20}(?:\?pcm=pc_SearchList)?)["']/gi)){
   urls.add(item[1]);if(urls.size>=16)break;
 }
 return [...urls]
}
export function readInternship(html:string,url:string,city:City,now=Date.now()){
 const s=plain(html);
 if(!url.startsWith(platform+'/intern/')||untrusted.test(s.slice(0,220))||!s.includes('职位描述')||!s.includes('投递要求'))return;
 const title=s.match(/^(.{1,82}?)实习招聘-(.{1,72}?)实习生招聘-实习僧/);
 const terms=s.match(/(\d{4}-\d{2}-\d{2})\s+\d{2}:\d{2}:\d{2}\s+刷新\s+(.{1,38}?)\s+(上海|广州|深圳|赣州)\s+(\S{1,10})\s+([1-7])天[\/／]周\s+实习(\d{1,2})个月/);
 if(!title||!terms||terms[3]!==city)return;
 const desc=s.split('职位描述')[1]?.split('投递要求')[0]?.slice(0,5400)||'';
 const v=jobBase(title[2].trim(),title[1].trim(),city,desc,'实习',url,now);
 if(!v)return;
 const ended=/当前职位已下线|职位已下架|该职位已关闭/.test(s);
 if(!ended&&!/(投个简历|立即投递)/.test(s))return;
 const pay=terms[2].match(/^(\d{2,4})\s*[-~～]\s*(\d{2,4})\s*\/天$/);
 const until=validDate.safeParse(s.match(/截止日期\s*[:：]?\s*(\d{4}-\d{2}-\d{2})/)?.[1]||'');
 const deadline=until.success?until.data:'';
 const published=validDate.safeParse(terms[1]);
 if(!published.success||published.data>day(now))return;
 const degree=/^(大专|本科|硕士|博士)$/.test(terms[4])?terms[4]:/不限/.test(terms[4])?'不限':v.degree;
 const housing=/免费住宿|住宿免费|提供免费宿舍/.test(desc)?'免费':/提供住宿|有宿舍|提供宿舍|包住/.test(desc)?'提供':'未知';
 const district=s.match(new RegExp(city+'市?\\s*[/／]\\s*([\\u4e00-\\u9fa5]{1,9}[区县])'))?.[1]||'';
 const source='招聘平台';
 return finish({...v,source,via:'实习僧',district,dateKind:'刷新',deadline,published:published.data,days:+terms[5],months:+terms[6],
    schedule:'每周 '+terms[5]+' 天 · '+terms[6]+' 个月',degree,unit:'天',room:housing,
    pay:pay?[+pay[1],+pay[2]]:[0,0],transfer:/不承诺转正|不可转正/.test(s)?'不承诺':/可转正实习/.test(s)?'有机会':'未说明',
    state:ended?'下线':deadline&&deadline<day(now)?'过期':'在列',
    requires:degree+' · '+v.requires.split('，').slice(1).join('，'),
    checkedNote:ended?'招聘详情显示已下线。':'已查看招聘详情的地点、投递入口和出勤要求。需确认岗位名额。'},now)
}
export function readQingFeng(html:string,url:string,now=Date.now()){
 const out:Job[]=[];
 const parts=html.split(/<div\s+class=["']f_item["']\s*>/i).slice(1,23);
 for(const item of parts){
   const role=plain(item.match(/<p class=["']f_wen["']>([\s\S]{1,130}?)<\/p>/i)?.[1]||'');
   const fields=[...item.matchAll(/<p class=["']f_text["']>([^<]{0,70})<\/p>/gi)].map(a=>a[1].trim());
   const location=fields[2]||'';
   const city=cities.find(c=>c===location||location===c+'市');
   if(!city||!role)continue;
   const desc=plain(item).split('立即申请')[0].split('简历投递')[0].slice(0,2800);
   const isIntern=/实习/.test(role);
   if(!/岗位要求|任职要求|招聘要求/.test(desc))continue;
   const v=jobBase('青峰医药',role,city,desc,isIntern?'实习':'正式',url,now);
   if(!v)continue;
   const value=finish({...v,via:'青峰医药官网',transfer:/不承诺转正/.test(desc)?'不承诺':'未说明',state:'待核实',
      degree:fields[0]?.match(/大专|本科|硕士|博士/)?.[0]||v.degree,priority:'用人部门和入职时间需向企业确认。',
      questions:['是否接受当前专业与毕业年份？',...(isIntern?['需核对在校学籍、实习协议和补贴。']:[])]},now);
   if(value)out.push(value)
 }
 return out
}
export function shanghaiLinks(html:string){
 return [...new Set([...html.matchAll(/<a\b[^>]{0,200}?\bhref=["'](\/RD_Technology\/\d{1,5})["']/gi)].map(m=>company+m[1]))].slice(0,5)
}
export function readShanghai(html:string,url:string,now=Date.now()){
 const s=plain(html);
 const role=s.match(/^(.{1,76}?)\s*-\s*上海和元生物/)?.[1]?.trim();
 if(!role||!s.includes('岗位要求')||!/工作地点[：:]\s*上海/.test(s))return;
 const desc=s.split('岗位职责').at(-1)?.split('简历投递')[0].slice(0,1800)||'';
 const v=jobBase('和元生物',role,'上海',desc,/实习/.test(role)?'实习':'正式',url,now);
 if(!v)return;
 return finish({...v,state:'待核实',via:'和元生物官网',degree:s.match(/学历[：:]\s*(大专|本科|硕士|博士)/)?.[1]||v.degree,
   questions:[/实习/.test(role)?'请核实在读实习名额、所属部门和出勤要求。':'请核实应届生名额与入职月份。']},now)
}


type Grab=(url:string,timeout:number)=>Promise<string>;
type Target={city:City,link:string,kind:'platform'|'company'};
export async function discover(d:Desk,input:unknown,grab:Grab=publicHtml){
 const slot=z.number().int().min(0).max(subjects.length-1).parse(input);
 const words=subjects[slot];
 const now=Date.now();
 const rid='public-'+slot+'-'+Math.floor(now/600000);
 const prior=d.runs.find(a=>a.rid===rid);
 if(prior)return prior;
 const places=cities.filter(c=>d.profile.cities.includes(c));
 check(places.length,'至少选一座城市。');
 const candidates:Target[]=[],seen=new Set<string>(),notes:string[]=[],got:Job[]=[];
 let added=0,updated=0,urls=0;
 async function read(url:string,reason:string){
   const remaining=33000-(Date.now()-now);
   if(remaining<1200){notes.push(reason+' · 检索达到时间上限，稍后重试。');return ''}
   urls++;
   try {
     const html=await grab(url,Math.min(5400,remaining));
     if(!html||untrusted.test(parseSource(html).slice(0,250)))throw new DeskError('需要人工核对');
     return html
   }catch(e){
     notes.push(reason+' · '+(e instanceof DeskError?e.message:'网络或站点受限'));return ''
   }
 }
 async function pool<T>(jobs:T[],job:(item:T)=>Promise<void>){
    let i=0;
    await Promise.all(Array.from({length:Math.min(jobs.length,3)},async ()=>{
     while(i<jobs.length)await job(jobs[i++]);
    }))
 }
 const byCity=new Map<City,string[]>(places.map(c=>[c,[]]));
 const catalogs=words.flatMap(word=>places.map(city=>({word,city})));
 await pool(catalogs,async({word,city})=>{
    const html=await read(searchUrl(city,word),city+' · '+word);
    if(!html)return;
    if(!/实习僧/.test(html)||!html.includes(city)){notes.push(city+' · 无法确认搜索页城市。');return}
    const links=platformLinks(html);
    byCity.get(city)!.push(...links)
 });
 const oldAt=(url:string)=>d.jobs.find(j=>canonical(j.url)===canonical(url));
 // Round robin prevents the biggest city from exhausting the detail budget.
 for(let rank=0;rank<2;rank++)for(const city of places){
    const links=[...new Set(byCity.get(city)!)].sort((a,b)=>Number(!!oldAt(a))-Number(!!oldAt(b))||a.localeCompare(b));
    const link=links[rank];
    if(link&&!seen.has(link)){candidates.push({city,link,kind:'platform'});seen.add(link)}
 }
 if(places.includes('上海')){
    const page=await read(directory,'上海 · 和元校园招聘');
    const links=shanghaiLinks(page);
    if(page&&!links.length)notes.push('和元生物 · 无法确认校园岗位入口。');
    for(const link of links.slice(0,2))candidates.push({city:'上海',kind:'company',link})
 }
 if(places.includes('赣州')){
    await pool([qf,qf+'?page=3'],async url=>{
        const html=await read(url,'赣州 · 青峰医药');
        if(!html)return;
        if(!html.includes('class="f_item"'))notes.push('青峰医药 · 不能识别岗位列表。');
        else got.push(...readQingFeng(html,url,now))
    })
 }
 await pool(candidates,async candidate=>{
    const {city,link,kind}=candidate;
    const html=await read(link,city+' · '+link.split('/').at(-1)!.split('?')[0]);
    if(!html)return;
    const current=oldAt(link);
    if(current){
        const check=extractState(current,parseSource(html));
        if(check){
            current.checked=now;current.health=check.changed?'需复查':'已核对';current.checkedNote=check.note;
            if(current.state!=='下线')current.state=check.state;
            current.deadline=check.deadline;updated++;
        }else notes.push(current.company+' · 原文有变，需复查。');
        return
    }
    const item=kind==='company'?readShanghai(html,link,now):readInternship(html,link,city,now);
    if(item)got.push(item);
    else if(kind==='platform'&&!/职位描述/.test(html))notes.push(city+' · 详情页内容不足，未加入。')
 });
 for(const j of got){
    // Machine-parsed records never replace curated detail, recipients or human decisions.
    if(!places.includes(j.city)||d.jobs.some(v=>sameJob(v,j)||canonical(v.url)===canonical(j.url)&&v.company===j.company&&v.role.includes('实习')&&j.role==='实习生'))continue;
    d.jobs.push(j);added++
 }
 const run:Run={time:now,kind:'手动',source:'公开招聘快查',urls,added,updated,errors:[...new Set(notes)].slice(0,29),rid,cities:places,
   note:'关键词 '+words.join('、')+'。逐城查实习僧公开详情，补看和元与青峰官网。只记录能定位到本地的相关岗位，未抓取登录后的内容。待核实的专业和名额请打开原文确认。'};
 d.runs.unshift(run);
 return run
}
