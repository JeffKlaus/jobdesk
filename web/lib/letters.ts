import {type Job,type Profile,type Desk,type Hist,jobSchema,cities,day,labels,type RecordInfo,steps} from './types';
import {evaluate,lesson} from './logic';
const priorities:Record<Job['track'],string[]>={
 '动物实验':['数据整理','动物操作','原始记录','SOP 文档','仪器管理','实验基础'],
 '生物实验':['实验基础','原始记录','SOP 文档','数据整理','课程实验','仪器管理','动物操作'],
 '质量检测':['SOP 文档','原始记录','数据整理','实验基础','仪器管理','课程实验','沟通协调'],
 '技术支持':['仪器管理','SOP 文档','原始记录','数据整理','实验基础','沟通协调','课程实验'],
 '项目运营':['SOP 文档','原始记录','数据整理','沟通协调','Excel','实验基础','仪器管理']
};
export const describe=(j:Job,s:string)=>s.replace(/\{岗位\}/g,j.role).replace(/\{城市\}/g,j.city).replace(/\{单位\}/g,j.company);
export const startText=(p:Profile)=>p.start.slice(0,4)+' 年 '+Number(p.start.slice(5))+' 月';
export function letters(j:Job,p:Profile){
 const fmt=(s:string)=>describe(j,s).replace(/\{姓名\}/g,p.name).replace(/\{专业\}/g,p.major).replace(/\{学校\}/g,p.school).replace(/\{毕业年份\}/g,p.grad.slice(0,4));
 const year=p.grad.slice(0,4), identity=p.school+p.major+'专业'+year+'届'+p.degree+'生';
 const timing=j.type==='实习'?'计划从 '+startText(p)+'起每周到岗 '+p.days+' 天，可实习至毕业前。':'预计于 '+year+' 年 '+Number(p.grad.slice(5))+' 月毕业。';
 const order=[...new Set([...priorities[j.track],...j.skills,...p.facts.map(f=>f.title)])];
 const facts=order.map(k=>p.facts.find(f=>f.title===k&&f.include&&!['尚待学习'].includes(f.level))).filter(Boolean) as Profile['facts'];
 const experience=facts.filter(f=>!['沟通协调','实验基础','课程实验','Excel'].includes(f.title)).slice(0,j.track==='动物实验'?5:4);
 const skills=facts.filter(f=>['实验基础','课程实验','Excel'].includes(f.title)&&f.level!=='尚待学习').slice(0,3);
 const campus=facts.find(f=>f.title==='沟通协调');
 const brief=experience.slice(0,2).map(f=>f.text).join('');
 const intro='您好！我是'+identity+p.name+'，希望应聘贵单位的'+j.role+'岗位。';
 const subject=fmt(j.subject||'应聘{岗位} - {姓名} - {学校}{专业} - {城市}');
 const filename=fmt(j.filename||'{姓名}_{单位}_{岗位}').replace(/[\\/:*?"<>|\r\n]/g,'-').replace(/\.pdf$/i,'').slice(0,118)+'.pdf';
 const focus={动物实验:'实验动物观察、规范操作与数据记录',生物实验:'实验执行、样本记录及基础数据整理',质量检测:'实验记录复核、质量文件维护及检验支持',技术支持:'实验仪器资料维护、记录管理与用户支持',项目运营:'项目资料管理、数据整理及团队协作'}[j.track];
 const body=j.company+'招聘老师，您好！\n\n我是'+identity+p.name+'，申请'+j.city+'的'+j.role+'岗位。'+timing+'\n\n'+(p.company&&p.title?'曾在'+p.company+'担任'+p.title+'。':'')+brief+'希望将相关经历用于'+focus+'。\n\n随信附上个人简历，期待有机会进一步交流。感谢您的时间！\n\n'+[p.name,p.tel,p.mail].filter(Boolean).join('\n');
 const talk=intro+timing+(experience[0]?.text||'')+(j.major!=='匹配'?'请问该岗位接受'+p.major+'背景的同学吗？':'请问目前还在招吗？方便的话，我可以发送简历供您参考。');
 const interview=[
 {q:'为什么申请'+j.company+'的这个岗位？',a:'先用自己的话概括职责。“'+j.summary+'” 然后从'+(experience[0]?.title||'本人经历')+'挑出一个具体例子，说明你做了什么、如何核对。'},
 {q:'实习期间你独立负责哪一部分？',a:brief+' 区分带教、协助、练习和独立完成的内容，说明自己的实际分工。'},
 {q:j.track==='质量检测'?'遇到记录和样本编号不一致时会怎么处理？':j.track==='动物实验'?'你怎样保证实验记录准确？':j.track==='技术支持'?'如何说明自己使用过的仪器与操作权限？':'如何在多个任务并行时保证可追溯？',a:'选用真实的记录核对或操作规范起草经历，讲清发现问题、保留原记录、反馈给带教和复核的过程。没有经历过的情境以假设回答。'},
 {q:'你想向面试官了解什么？',a:j.questions[0]||'这个岗位入职后的带教、考核和日常工作是怎样安排的？'}
 ];
 return {subject,filename,body,talk,experience,skills,campus,interview,focus,timing,identity,variant:j.track+' · '+j.type};
}
export function autoSkills(s:string){
 const a:[string,RegExp][]=[['动物操作',/动物实验|实验动物|小鼠|动物药效|动物模型/],['实验基础',/实验|样品|配液|移液|检测|离心/],['原始记录',/记录|复核|核对|可追溯/],['SOP 文档',/SOP|规程|文件编写|操作规范/i],['Excel',/Excel|Office|办公软件|数据分析/i],['GMP 基础',/GMP/i],['GLP 基础',/GLP/i],['质量偏差',/偏差|CAPA|OOS/i],['质量检测',/质控|QA|QC|质量控制|检验/i],['仪器管理',/仪器|设备|台账/],['英文阅读',/英语|英文/],['项目文档',/文件|资料|文档|归档/],['沟通协调',/沟通|协调|培训/],['数据整理',/数据整理|统计/],['课程实验',/电泳|细胞培养|PCR/i]];
 return a.filter(([,re])=>re.test(s)).map(([k])=>k)
}
export function parseSignals(s:string){
 const mandatory=(v:RegExp)=>s.split(/[；;。，\n！]/).some(x=>v.test(x)&&!(/优先|不限|不要求|无需|可接受|非必要|不强制/.test(x)));
 const matchN=(re:RegExp)=>Number(s.match(re)?.[1]||0);
 const flags:Job['flags']=[];
 if(/纯销售|销售代表|医药代表|电话销售|销售顾问/.test(s)&&!/非销售|无销售|不含销售|不做销售/.test(s))flags.push('纯销售');
 if(/纯饲养|饲养员|饲养技工|动物饲养岗/.test(s)&&!/动物实验|实验技术|兼实验/.test(s))flags.push('纯饲养');
 if(/长期夜班|长期上夜班|固定夜班|常夜班|纯夜班/.test(s)&&!/无夜班|非夜班|无需夜班|无长期夜班/.test(s))flags.push('长期夜班');
 const barriers:string[]=[];
 if(/限.*已毕业|离校.{0,7}未就业|须已毕业|仅限往届/.test(s))barriers.push('仅接受已毕业人员。');
 if(/仅限20(2[0-689]|3\d)届|限2026届/.test(s))barriers.push('届别与 2027 届不一致。');
 if(/必须.*资格证|持有.*执业证|须有.{1,12}资格证/.test(s))barriers.push('明确要求持证，档案未确认该证书。');
 const degree:Job['degree']=mandatory(/博士(?:及以上|学历|起步|研究生|起)|限博士/)&&!/本科|硕士/.test(s)?'博士':mandatory(/硕士(?:及以上|学历|起步|研究生|起)|限硕士|研究生及以上/)&&!/本科/.test(s)?'硕士':/本科/.test(s)?'本科':/专科|大专/.test(s)?'大专':/学历不限/.test(s)?'不限':'待核实';
 return {degree,days:matchN(/每周(?:至少|可出勤|出勤|到岗)?\s*([1-7])\s*天|\b([1-7])天[\/／]周/)||matchN(/([1-7])天[\/／]周/),months:matchN(/实习(?:期|时间|时长)?(?:至少|不少于|要求)?\s*(\d{1,2})\s*个?月/),cet:mandatory(/CET[- ]?[46]|[英大]学?语[四六]级/i),years:/应届|经验不限/.test(s)?0:matchN(/(\d{1,2})\s*年(?:及)?以上.{0,15}经验/),skills:autoSkills(s),flags,barriers}
}
export function normalizeJob(raw:any,first=Date.now(),curated=false):Job{
 const s=[raw.role,raw.summary,raw.requires,raw.schedule].filter(Boolean).join('。');
 const v=parseSignals(s);
 const data={...v,...raw,first,checked:first};
 if(!curated){
 data.flags=[...new Set([...v.flags,...(raw.flags||[])])];
 data.barriers=[...new Set([...v.barriers,...(raw.barriers||[])])];
 data.cet=v.cet||!!raw.cet;
 if(v.degree==='硕士'||v.degree==='博士')data.degree=v.degree;
 if(v.years&&!raw.years)data.years=v.years;
 if(!raw.skills?.length)data.skills=v.skills;
 if(/当前职位已下线|岗位已下架|招聘已结束|停止招聘/.test(s))data.state='下线';
 }
 return jobSchema.parse(data)
}
export function canonical(link:string){
 const u=new URL(link);u.hash='';
 if(/^(?:www\.zhaopin\.com|www\.zhipin\.com|jobs\.51job\.com)$/.test(u.hostname))u.search='';
 for(const k of Array.from(u.searchParams.keys()))if(/^(?:utm_.*|pcm|from|ref|spm|track|share|source)$/i.test(k))u.searchParams.delete(k);
 u.searchParams.sort();return u.toString().replace(/\/$/,'')
}
export const cleanKey=(s:string)=>s.normalize('NFKC').toLowerCase().replace(/股份有限公司|有限责任公司|有限公司|[\s\d]{2,}届|[（）()，,·\-_/：: ]/gu,'');
export function sameJob(a:Job,b:Job){
 const position=(v:Job)=>cleanKey(v.role).replace(/实习生$|实习岗$|实习$/,'');
 if(a.city!==b.city||a.type!==b.type)return false;
 const sameCompany=cleanKey(a.company)===cleanKey(b.company);
 const sameUrl=canonical(a.url)===canonical(b.url);
 const uniqueLink=/\/intern\/inn_|\/jobdetail\/|\/job_detail\/|jobs\.51job\.com\/|\/jobs\/\d+|job-detail\?id=/.test(a.url);
 return (sameUrl&&uniqueLink)||(sameCompany&&((a.detailCode&&b.detailCode)?a.detailCode===b.detailCode:position(a)===position(b)));
}
export function mergeJob(jobs:Job[],item:Job){
 const existing=jobs.find(a=>sameJob(a,item));
 if(!existing){if(jobs.some(a=>a.id===item.id)) throw Error('岗位编号已占用，请换一个编号');jobs.push(item);return true}
 const old=existing.url,other=Array.from(new Set([...existing.otherUrls,old,...item.otherUrls,item.url]));
 const sources=['企业官网','科研院所','政府网站','高校就业网','招聘平台','转载线索','个人录入'];
 const replace=canonical(old)===canonical(item.url)||sources.indexOf(item.source)<sources.indexOf(existing.source);
 if(replace)Object.assign(existing,{...item,id:existing.id,first:existing.first});
 existing.otherUrls=other.filter(x=>x!==existing.url).slice(0,8);return false
}
