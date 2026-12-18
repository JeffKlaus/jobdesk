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
 [/QC|QA|质量(?:管理|控制|体系|检测|检验|实习|保证)|食品检测|药品检验|微生物检验|微生物检测|理化检验|检测技术/i,'质量检测'],
 [/仪器|设备验证|技术支持|实验室管理|应用工程师/,'技术支持'],
 [/生物|细胞|实验室|试剂|实验员|免疫|分子|微生物|实验助理|实验技术|药物研发|药学|工艺研发/,'生物实验'],
 [/医药运营|临床试验|临床研究|文档|数据整理|科研服务|科研助理|学术|项目运营|项目助理|注册专员|医学资料|数据管理|研发助理/,'项目运营']
];
function trackOf(role:string,text:string){
 const t=role+' '+text;
 if(/学术推广|生产普工|流水线|[五六]险一金.*质[量检]|压铸|电子厂|汽车零配件|建筑|道路桥梁|电商主播|游戏运营|房产|房地产|人力资源|招聘专员|校园大使|会计|财务|人事|纯销售|销售顾问|电话销售|销售代表|招商|医药代表|人力|法务|律师|总监|经理|高级|主管|总裁|总监|组长|司机|保安|操作员|焊工|电工|桥梁|互联网开发|土木|汽车工程|地产|软件测试|研发负责人/.test(role))return;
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
 const majors=/生物科学|生命科学|生物学类|生物类|(?:生物技术|生物工程|生物学)[^。；]{0,30}(?:专业|在校|毕业|学历|方向)/.test(description)?'相近':'待确认';
 const cohorts=Array.from(new Set(Array.from((role+' '+description).matchAll(/(?<![0-9])(?:20)?(2[0-9]|3[0-9])\s*届/g),m=>'20'+m[1]))).slice(0,6);
 const campus=cohorts.length>0||/应届生|应届毕业生|校园招聘|校招/.test(role+' '+description);
 const weekend=/(?:周六|星期六|周末)[^。；]{0,28}(?:值班|轮值|到岗|上班)/.test(description)&&!/(?:无需|无须|不用)(?:周六|星期六|周末)/.test(description);
 if(/不(?:接受|招收|考虑)应届|仅限社招/.test(description))s.barriers.push('不接受应届生');
 const skillText=s.skills.length?'，涉及'+s.skills.slice(0,4).join('、'):'';
 return {id:'post-'+rnd(),...s,company,role,city,url,track,type:kind,health:'已核对',major:majors,cohorts,campus,
     checked:now,first:now,state:'在列',source:'企业官网',unit:'月',contact:'',checkedNote:'来自公开招聘正文，金钱、地点与到岗时间请以原文或 HR 确认为准。',
     summary:track+'方向的'+kind+'岗位'+skillText+'。',requires:[degree,subject,years].join('，')+'。',
     questions:['到岗安排、部门名额和实际工作内容是否与本人计划一致？',...(weekend?['有周末到岗安排，请确认频率、调休和出勤要求。']:[])],priority:''}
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


import {boardOf,publicBoards,browseIndex,windowOf,type ChannelResult,type Board} from './market';

const gated=/^(?:请稍候|安全验证|访问验证|登录|验证|滑动验证|Security Verification)|请进行验证|请完成验证|账号异常|请滑动|页面跳转|访问过于频繁|暂无访问权限/i;
const useful=/实验|生物|药理|病理|临床前|药效|质控|质量|无菌|验证专员|QC|QA|检测|药物|科研助理|细胞|微生物|药学|体外诊断|试剂|化验/i;
const unrelated=/主任|科学家|首席|讲师|资深|硕士或博士|[限仅]硕士|助教|学科|物理老师|算法工程师|汽车|计算机|建材|土建|锂电|土木|电力|半导体材料|混凝土|招聘顾问|外贸|房地产|建筑|物业|高级|主管|总监|保安|经理|人事|管理培训生|销售|首饰|煤矿|服装|土壤采样/;
export function parseOpening(html:string,url:string,city?:City,now=Date.now()){
 const board=boardOf(url);
 if(!board||!html)return;
 const s=plain(html).slice(0,24000);
 if(gated.test(s.slice(0,360)))return;
 const head=s.split(/职位描述|岗位职责|工作职责|职位信息|任职要求/)[0].slice(0,950);
 let role='',org='',location='',desc='',daily=false;
 if(board==='智联招聘'){
  const title=s.match(/^(.{1,82}?)招聘_(.{1,72}?)招聘\s*[-–]\s*智联招聘/);
  if(!title)return;
  role=title[1];org=title[2];location=head.split('举报').at(-1)!.split(/立即投递|查看更多相似|实习职位特点|暂无内容|发起沟通/)[0];
  if(!/职位描述|职位已下线|已停止招聘/.test(s))return;
  desc=s.split('职位描述')[1]?.split(/登录查看完整内容|工作地点|公司简介|您可能感兴趣|职位推荐/)[0]||'';
 }else if(board==='前程无忧'){
  const title=s.match(/^(.{1,82}?)招聘\s*\|\s*([^|]{1,40})\|\s*([^|]{1,44})\|\s*([^|]{1,72})\|\s*前程无忧/);
  if(!title)return;
  role=title[1].trim();org=title[4].trim();location=title[2].trim()+' '+title[3]+' '+head.slice(title[0].length,600);
  desc=s.split(/职位信息|职位描述|岗位职责/)[1]?.split(/职能类别|工作地址|公司信息|相似职位/)[0]||'';
 }else{
  const title=s.match(/^[「【](.{1,82}?)招聘[」】][-— ]*(.{1,70}?)\s*[-_]\s*BOSS直聘/i);
  if(!title)return;role=title[1];org=title[2];location=head.slice(title[0].length,480);
  desc=s.split('职位描述')[1]?.split(/公司介绍|工作地址|相似职位/)[0]||'';
 }
 const place=location.match(/上海|赣州|广州|深圳/)?.[0] as City|undefined;
 if(!place||city&&city!==place||unrelated.test(role))return;
 const closed=/当前职位已下线|职位已下架|职位已停止招聘|职位已关闭|职位已过期/.test(s.slice(0,500));
 if(!closed&&desc.length<16)return;
 const text=(location+' '+desc).slice(0,5200);
 const intern=/实习/.test(role.replace('研究实习员','')+' '+location)||/总实习月数|实习岗位|实习时长/.test(s.slice(0,900));
 const v=jobBase(org,role,place,text,intern?'实习':'正式',url,now);if(!v)return;
 const edu=location.match(/不限学历|学历不限|大专|本科|硕士|博士/)?.[0]||v.degree;
 const degree=/不限/.test(edu)?'不限':edu;
 const months=Number((head+' '+desc).match(/(?:实习(?:时间|时长)?[：:\s约至少]*)?(\d{1,2})\s*个月/)?.[1]||0);
 const days=Number((head+' '+desc).match(/([1-7])\s*天\s*[\/／]\s*周|(?:每周|周实习天数)[^\d]{0,8}([1-7])\s*天/)?.slice(1).find(Boolean)||0);
 let pay=[0,0];
 const dayPay=location.match(/(\d{2,4})(?:\s*[-~～至]\s*(\d{2,4}))?\s*元?\s*[\/／]天/);
 const monthly=location.match(/(\d{1,5}(?:\.\d+)?)\s*([万千kK]?)\s*[-~～至]\s*(\d{1,5}(?:\.\d+)?)\s*([万千kK]|元)/);
 const scale=(v:string)=>v==='万'?10000:/[千kK]/.test(v)?1000:1;
 const explicit=desc.match(/(?:本科|实习(?:薪资|工资|补贴)|月薪|补贴)[：:为（( ]{0,6}(\d{3,5})\s*元?\s*[\/／]月/);
 const stipend=desc.match(/(?:补贴|日薪)[：:为 ]{0,4}(\d{2,3})\s*元?\s*\/天/);
 if(dayPay){daily=true;pay=[+dayPay[1],+(dayPay[2]||dayPay[1])]}
 else if(explicit)pay=[+explicit[1],+explicit[1]];
 else if(stipend){daily=true;pay=[+stipend[1],+stipend[1]]}
 else if(monthly)pay=[Math.round(+monthly[1]*scale(monthly[2]||monthly[4])),Math.round(+monthly[3]*scale(monthly[4]))];
 if(pay[0]>pay[1]||pay[1]>(daily?3000:100000))pay=[0,0];
 const stay=intern?desc.replace(/转正后[^。；]{0,30}/g,''):desc;
 const room=/自理住宿|住宿自理|不包住|不提供住宿/.test(stay)?'自理':/免费住宿|住宿免费|包住|提供免费宿舍/.test(stay)?'免费':/提供住宿|有宿舍|提供宿舍/.test(stay)?'提供':'未知';
 const mealCredit=/餐卡|饭卡/.test(desc)?Number(desc.match(/餐补\s*([0-9]{2,4})\s*元?\/月/)?.[1]||0):0;
 const shifts=/轮班|倒班|两班倒|夜班/.test(desc)&&!/无夜班|无需倒班/.test(desc);
 const skills=Array.from(new Set([...v.skills,...['PCR','ELISA','HPLC','GMP','Excel','SOP'].filter(x=>desc.toUpperCase().includes(x.toUpperCase())&&!v.skills.some(y=>y.includes(x)))]));
 const qs=[...v.questions,...(shifts?['需要轮班，请确认夜班频率和连续时长。']:[]),...(room==='提供'?['宿舍是否收费，水电如何结算？']:[]),...(/尽快到岗|天内到岗/.test(desc)?['招聘方希望尽快到岗，请核对最早入职日。']:[])];
 const years=Math.max(Number(location.match(/([1-9])(?:[-~至][1-9])?年(?:经验|以上|\s|$)/)?.[1]||0),Number(desc.match(/([1-9])\s*年(?:及)?以上[^。；，]{0,18}(?:工作|岗位|行业)经验/)?.[1]||0));
 return finish({...v,via:board,source:'招聘平台',state:closed?'下线':'在列',degree,room,mealCredit,skills:skills.slice(0,18),
   district:location.match(/(?:上海|赣州|广州|深圳)市?[·\s-]*([\u4e00-\u9fa5]{1,8}[区县])/)?.[1]||'',
   days:intern?days:0,months:intern&&months<=36?months:0,unit:daily?'天':'月',pay,
   transfer:/不承诺转正|不转正/.test(desc)?'不承诺':/可转正|转正机会/.test(s.slice(0,2700))?'有机会':'未说明',
   years:Math.max(years,v.years),perks:[room!=='未知'?'住宿'+room:'',mealCredit?'每月餐卡 '+mealCredit+' 元':'',/工作餐|提供午餐/.test(desc)?'有工作餐':''].filter(Boolean).join(' · '),
   questions:qs,requires:[degree,v.requires.split('，')[1],years?years+' 年起':'',shifts?'有轮班安排':''].filter(Boolean).join(' · '),
   checkedNote:closed?'原页显示停止招聘。':'已读取招聘详情。未公开的薪资、名额和到岗条件请向招聘方确认。'},now)
}
type Listed={name:string;url:string};
export function listPostings(html:string,board:Board,city:City){
 const out:Listed[]=[];
 for(const a of html.slice(0,680000).matchAll(/<a\b[^>]{0,580}?\shref=["'](https:\/\/[^"'\s]{12,260})["'][^>]{0,500}>([\s\S]{1,550}?)<\/a>/ig)){
   const url=a[1].split(/[?#]/)[0],name=plain(a[2]);
   if(boardOf(url)!==board||!name||name.length>80||!useful.test(name)||unrelated.test(name)||out.some(x=>x.url===url))continue;
   if(board==='智联招聘'&&a[0].includes('jobinfo__name')){
     const area=html.slice(a.index!+a[0].length,a.index!+a[0].length+880).match(/jobinfo__city[^>]*>([^<]*)</i)?.[1];
     if(area&&!area.includes(city))continue
   }
   if(board==='前程无忧'&&!html.slice(a.index!+a[0].length,a.index!+a[0].length+94).match(/[\[(（]\s*([^\])）]{1,42})[\])）]/)?.[1].includes(city))continue;
   out.push({name,url});if(out.length>=32)break;
 }
 return out.sort((a,b)=>Number(/实习|应届|校招|2027/.test(b.name))-Number(/实习|应届|校招|2027/.test(a.name)))
}

type Grab=(url:string,timeout:number)=>Promise<string>;
type Target={city:City,link:string,kind:'platform'|'company'};
export async function discover(d:Desk,input:unknown,grab:Grab=publicHtml,opening=false,phone=false){
 const now=Date.now(),win=windowOf(now,d.profile.cities);
 const slot=opening?win.slot:z.number().int().min(0).max(subjects.length-1).parse(input);
 const words=subjects[slot];
 const rid=opening?win.key:'public-'+slot+'-'+Math.floor(now/600000)+'-'+win.mask;
 const prior=d.runs.find(a=>a.rid===rid||!opening&&a.rid.startsWith('public-'+slot+'-')&&a.time>now-600000&&cities.every(c=>a.cities.includes(c)===d.profile.cities.includes(c)));
 if(prior)return prior;
 const places=cities.filter(c=>d.profile.cities.includes(c));
 check(places.length,'至少选一座城市。');
 const candidates:Target[]=[],seen=new Set<string>(),notes:string[]=[],got:Job[]=[];
 let added=0,updated=0,urls=0,ok=0;
 const channels:ChannelResult[]=[];
 const report=(name:string,city:string)=>{
   const row:ChannelResult={city,name,found:0,added:0,updated:0,status:'未命中'};
   channels.push(row);return row
 };
 async function read(url:string,reason:string){
   const remaining=33000-(Date.now()-now);
   if(remaining<1200||urls>=43){notes.push(reason+' · 检索达到时间上限，稍后重试。');return ''}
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
    const links=platformLinks(html);ok++;
    byCity.get(city)!.push(...links)
 });
 const oldAt=(url:string)=>d.jobs.find(j=>canonical(j.url)===canonical(url));
 const orig=new Map(d.jobs.map(j=>[j.id,j.checked]));
 const from=new Map<string,ChannelResult>();
 const marketRefs:{city:City;link:string;row:ChannelResult}[]=[];
 function accept(j:Job,row:ChannelResult){
  const old=oldAt(j.url);
  if(old){
   if(old.city!==j.city)return;
   const changed=(old.days&&j.days&&old.days!==j.days)||(old.pay[0]&&j.pay[0]&&old.pay.join()!==j.pay.join());
   old.checked=now;old.health=changed?'需复查':'已核对';
   if(j.state==='下线')old.state='下线';
   if(old.state==='待核实'&&old.checkedNote.includes('企业列表')&&!changed&&!old.contact)Object.assign(old,{...j,id:old.id,first:old.first,otherUrls:old.otherUrls});
   old.checkedNote=changed?'工资或出勤有变，请回到详情核对。':j.checkedNote;
   updated++;row.updated++;
  }else if(!from.has(j.url)){got.push(j);from.set(j.url,row)}
 }
 const catalogRows=places.flatMap(c=>publicBoards(c,slot));
 const visit=async({board,city,url}:typeof catalogRows[number])=>{
    const row=report(board,city);
    const index=board==='智联招聘'?browseIndex(city,slot):'';
    if(index){
      const list=await read(index,city+' · 智联职位目录');
      const hits=listPostings(list,board,city);
      if(hits.length){
        ok++;row.found=hits.length;
        const choices=hits.filter(l=>!seen.has(l.url)).sort((a,b)=>Number(!!oldAt(a.url))-Number(!!oldAt(b.url)));
        const fresh=choices.filter(l=>!oldAt(l.url));
        const pool=fresh.length?fresh:choices;
        if(pool.length){
           const at=fresh.length?0:Math.floor(now/43200000)%pool.length;
           const pick=pool[at];marketRefs.push({city,link:pick.url,row});seen.add(pick.url)
        }
      }
    }
    const html=await read(url,city+' · '+board);
    if(!html){row.status='访问失败';return}
    const prefix=plain(html.slice(0,60000)).slice(0,250);
    const links=listPostings(html,board,city);
    if(gated.test(prefix)||(!links.length&&!boardOf(url)&&!html.includes('jobs.51job.com/'))){
      row.status='需打开';row.info='需在平台打开或验证，保留旧记录。';return
    }
    const main=boardOf(url)?parseOpening(html,url,city,now):undefined;
    if(!main&&!links.length&&boardOf(url)){row.status='需打开';return}
    ok++;row.found+=links.length+(main?1:0);
    if(main){row.status='已核对';accept(main,row)}
    if(board==='前程无忧'){
      const employer=prefix.match(/【([^【】]{2,70})招聘，求职】/)?.[1];
      if(links.length&&!employer){row.status='需打开';return}
      if(employer)for(const link of links.filter(x=>!oldAt(x.url)).slice(0,2)){
        const v=jobBase(employer,link.name,city,'',/实习/.test(link.name)?'实习':'正式',link.url,now);if(!v)continue;
        const j=finish({...v,source:'招聘平台',via:board,state:'待核实',health:'需复查',checkedNote:'仅见企业列表中的岗位和城市，打开详情核实要求与有效期。',priority:'需打开详情核实，暂不按已验证职位处理。'},now);
        if(j)accept(j,row)
      }
      if(links.length)row.status='仅线索';
    }else{
     const choices=links.filter(a=>!oldAt(a.url)&&!seen.has(a.url));
     const link=choices.find(x=>/实习|应届|校招|2027/.test(x.name))||choices[0]||links.find(x=>!seen.has(x.url));
     if(link&&!marketRefs.some(x=>x.row===row)){marketRefs.push({city,link:link.url,row});seen.add(link.url)}
    }
 };
 const boss=catalogRows.filter(r=>r.board==='BOSS直聘');
 await pool(catalogRows.filter(r=>r.board!=='BOSS直聘'||r===boss[0]),visit);
 if(channels.some(c=>c.name==='BOSS直聘'&&['需打开','访问失败'].includes(c.status))){
    for(const row of boss.slice(1)){
       const detail=report(row.board,row.city);detail.status='需打开';detail.info='平台受限，已停止后续访问。'
    }
 }else await pool(boss.slice(1),visit);
 await pool(marketRefs,async({city,link,row})=>{
    const html=await read(link,city+' · '+row.name+'详情');
    const j=parseOpening(html,link,city,now);
    if(!j){if(row.status!=='已核对')row.status=!html?'访问失败':gated.test(plain(html).slice(0,240))?'需打开':'未命中';return}
    row.status='已核对';accept(j,row)
 });
 // Round robin prevents the biggest city from exhausting the detail budget.
 for(let rank=0;rank<2;rank++)for(const city of places){
    const links=[...new Set(byCity.get(city)!)].sort((a,b)=>Number(!!oldAt(a))-Number(!!oldAt(b))||a.localeCompare(b));
    const link=links[rank];
    if(link&&!seen.has(link)){candidates.push({city,link,kind:'platform'});seen.add(link)}
 }
 if(places.includes('上海')){
    const page=await read(directory,'上海 · 和元校园招聘');
    const links=shanghaiLinks(page);if(links.length)ok++;
    if(page&&!links.length)notes.push('和元生物 · 无法确认校园岗位入口。');
    for(const link of links.slice(0,2))candidates.push({city:'上海',kind:'company',link})
 }
 if(places.includes('赣州')){
    await pool([qf,qf+'?page=3'],async url=>{
        const html=await read(url,'赣州 · 青峰医药');
        if(!html)return;
        if(!html.includes('class="f_item"'))notes.push('青峰医药 · 不能识别岗位列表。');
        else {ok++;got.push(...readQingFeng(html,url,now))}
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
    if(!places.includes(j.city))continue;
    const dup=d.jobs.find(v=>sameJob(v,j)||canonical(v.url)===canonical(j.url)&&(!!boardOf(j.url)||v.company===j.company&&v.role.includes('实习')&&j.role==='实习生'));
    if(!dup&&d.jobs.length>=2500){notes.push('岗位已达本机同步上限，请整理历史记录。');continue}
    if(dup){if(dup.url!==j.url&&!dup.otherUrls.includes(j.url)&&dup.otherUrls.length<8)dup.otherUrls.push(j.url);continue}
    d.jobs.push(j);added++;
    const row=from.get(j.url);if(row)row.added++;
 }
 for(const city of places){
   const row=report('实习僧',city);const entries=d.jobs.filter(j=>j.city===city&&j.url.includes('shixiseng.com')&&j.checked===now);
   row.found=new Set(byCity.get(city)).size;row.added=entries.filter(j=>!orig.has(j.id)).length;
   row.updated=entries.length-row.added;
   const err=notes.some(n=>n.startsWith(city+' · ')&&words.some(w=>n.includes(w)));
   row.status=entries.length?'已核对':err?'访问失败':'未命中';
 }
 const run:Run={time:now,kind:opening?win.kind:'手动',source:opening?(phone?'手机后台更新':'打开时更新'):'公开招聘快查',urls,ok,channels,added,updated,errors:[...new Set(notes)].slice(0,29),rid,cities:places,
   note:'检索 '+words.join('、')+'。核对智联、实习僧、前程无忧、BOSS 和可访问的企业页面。仅有列表的职位需验证，平台受限时可打开原站。'};
 d.runs.unshift(run);d.runs.length=Math.min(180,d.runs.length);
 return run
}
