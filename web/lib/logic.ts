import {type Job,type Profile,type Desk,type RecordInfo,type Hist,day,inDays,remain,blank,steps,labels,cities,clock,nums,dt,homeSlot,hrTypes} from './types';
export type Lesson={base:string;hours:number;tasks:string[];check:string;quiz:[string,string[],number];lab?:boolean};
import guides from './guides.json';
import {z} from 'zod';
const unit=z.object({base:z.string(),hours:z.number().nonnegative(),tasks:z.array(z.string()),check:z.string(),quiz:z.tuple([z.string(),z.array(z.string()),z.number()]),lab:z.boolean().optional()});
export const catalogue:Record<string,Lesson>=z.record(unit).parse(guides);
export const lesson=(s:string):Lesson=>Object.hasOwn(catalogue,s)?catalogue[s]:{base:'尚无经核实的个人能力记录',hours:0,lab:true,tasks:['对照岗位原文整理必须项，确认企业考核方式。','记录现有证据和需要带教的部分。'],check:'先验证学习路径，暂不估算达标时间。',quiz:['能力未经验证时怎样表述？',['已经熟练','如实标明待验证'],1]};
export function timeBudget(p:Profile,j?:Job,t=Date.now()){const ds=Math.min(p.studyDays,j?Math.max(0,inDays(j.deadline,t)):Infinity);return Math.floor(ds*p.hours)}
export function budget(p:Profile,j:Job){
 const c=p.costs[j.city];const n=j.unit==='月'?1:Math.min(p.workdays,j.days>0?Math.round(4*j.days):p.workdays);
 const mealCredit=j.mealCredit??Number(j.perks?.match(/每月餐卡\s*([0-9]{2,4})\s*元/)?.[1]||0);
 const income=j.pay.map(x=>x*n+j.subsidy);const costs={rent:j.room==='免费'?[0,0]:c.rent,food:j.food?[0,0]:c.food.map(n=>Math.max(0,n-mealCredit)),travel:c.travel};
 const spend=[0,1].map(i=>costs.rent[i]+costs.food[i]+costs.travel[i]);const balance=[income[0]-spend[1],income[1]-spend[0]];
 return {income,costs,n,spend,balance,mealCredit,has:j.pay[1]>0,base:c.custom,caption:!j.pay[1]?'收入待确认':balance[0]>=0?'预算可覆盖':balance[1]<0?'预计需补贴':'视租住成本而定'}
}
export const closed=(j:Job,t=Date.now())=>j.state==='下线'||j.state==='过期'||remain(j.deadline,t)<0;
export const known=(d:Desk,s:string)=>d.profile.facts.some(f=>f.title===s&&['独立完成','带教下完成'].includes(f.level))||!!d.learning[s]?.passed&&!lesson(s).lab;
const monthN=(s:string)=>Number(s.slice(0,4))*12+Number(s.slice(-2));
export const active=(r:RecordInfo)=>!r.hidden&&r.stage==='待处理'&&!r.batch;
export const inactive=(r:RecordInfo)=>r.hidden||r.stage==='未通过'||r.stage==='已放弃';
export function evaluate(j:Job,d:Desk,t=Date.now()){
 const p=d.profile,b=budget(p,j),no=[...j.barriers],ask=[...j.questions],why:string[]=[],intern=j.type==='实习',fresh=(t-j.checked)/86400000;
 const expired=closed(j,t),hardSkills:string[]=[];
 if(expired)no.unshift(j.state==='下线'?'招聘详情已下线':'已超过投递截止时间');
 if(!p.cities.includes(j.city))no.push('不在选定城市内');
 no.push(...j.flags.filter(f=>p.hide.includes(f)).map(s=>'已排除'+s));
 if(j.cet&&p.english==='尚未确认通过')no.push('明确要求英语四级，档案尚未确认通过');
 if(j.years>0)no.push('至少 '+j.years+' 年岗位经验，实习不折算正式年限');
 if(j.cohorts?.length&&!j.cohorts.includes(p.grad.slice(0,4)))no.push('招聘届别为 '+j.cohorts.join('、')+' 届');
 if(j.major==='不符合')no.push('专业不在要求范围内');
 if(['本科','硕士','博士'].indexOf(j.degree)>['本科','硕士','博士'].indexOf(p.degree))no.push('学历要求为'+j.degree+'及以上');
 if(j.major==='待确认')ask.push('需核实招聘方是否接受'+p.major+'专业。');
 if(j.major==='相近')ask.push('招聘方向相近，请确认是否接受'+(p.major||'当前')+'专业。');
 if(j.degree==='待核实')ask.push('学历要求待核实。');
 if(intern){
 const available=monthN(p.grad)-Math.max(monthN(p.start),monthN(day(t).slice(0,7)))+1;
 if(j.days>p.days&&!j.flexible)no.push('要求每周 '+j.days+' 天，超过可到岗的 '+p.days+' 天');
 if(j.months>available&&!j.flexible)no.push('实习时长超过毕业前可用时间');
 if(j.months&&j.months===available)ask.push('实习期覆盖整个可用窗口，需确认学校返校时间。');
 if(available<=0)no.push('可实习窗口已结束');
 if(!/每周\s*\d+\s*天/.test(j.priority)&&j.days>0&&j.days<=p.days&&j.months<available&&j.months>0)why.push('每周 '+j.days+' 天、'+j.months+' 个月，在毕业前可安排。');
 }else if(j.pay[0]>=p.salary[0])why.push('公开薪资下限已达到你的月薪参考值。');
 const have=j.skills.filter(s=>known(d,s)),gaps=j.skills.filter(s=>!known(d,s)),h=timeBudget(p,j,t);
 for(const s of gaps)if(lesson(s).lab||!lesson(s).hours)hardSkills.push(s);
 const possible=gaps.filter(s=>!hardSkills.includes(s));const need=possible.reduce((sum,s)=>sum+lesson(s).hours,0);
 if(j.health==='连接失败')ask.unshift('最近核验未成功，保留上次记录，请打开原文复核。');
 if(fresh>7||j.health==='需复查')ask.push('信息需要重新核验。');
 const older=j.published&&inDays(j.published,t)<-180;
 if(older&&!expired&&!ask.some(q=>q.includes('刷新')))ask.push('信息发布或刷新时间较早，请核对当前名额。');
 if(j.priority)why.unshift(j.priority);
 if(j.major==='匹配'&&j.degree!=='待核实')why.push('所列专业范围与当前学历背景相符。');
 if(have.length)why.push('可用经历包括'+have.slice(0,3).join('、')+'。');
 if(!j.pay[1])ask.push('薪资和补贴未公开，请先核实。');
 if(j.room==='未知'&&!ask.some(q=>/住宿|食宿|宿舍/.test(q)))ask.push('食宿和通勤安排待确认。');
 const uncertain=j.source==='转载线索'||j.state==='待核实'||j.degree==='待核实'||j.health!=='已核对'||fresh>7||j.major!=='匹配'||!!older||(!j.days&&intern)||(!j.months&&intern)|| (intern&&j.months>=monthN(p.grad)-monthN(p.start)+1)||(!j.pay[1]&&intern)||j.flexible||j.questions.some(q=>/冲突|概览|先确认|尽快|先核实|英文工作/.test(q));
 const l=no.length?3:uncertain||(!p.facts.length&&gaps.length)?2:need>0&&need<=h?1:(need>h||(!have.length&&hardSkills.length))?2:0;
 let score=(intern?35:0)+({动物实验:32,生物实验:23,质量检测:24,技术支持:14,项目运营:6})[j.track]+Math.min(18,have.length*6)
 + (j.source==='企业官网'||j.source==='科研院所'?9:j.source==='转载线索'?-9:4)+(j.major==='匹配'?8:0)
 + (b.has&&b.balance[0]>=0?10:b.has&&b.balance[1]<0?-6:0)+(j.room==='免费'?7:j.room==='提供'?5:0)+(j.transfer==='有机会'?5:0)
 + (!intern&&j.pay[0]>=p.salary[0]?8:0)+(inDays(j.deadline,t)<=2?4:0)-(l===3?1000:l===2?16:l===1?5:0)-(older?13:0);
 if(p.priority==='正式优先')score+=intern?-35:55;else if(p.priority==='同等考虑'&&intern)score-=35;
 const r=d.records[j.id]||blank();
 if(r.star)score+=15;
 if(p.useFeedback){
 let n=0;for(const a of d.jobs){const v=d.records[a.id];if(a.track===j.track&&v&&j.id!==a.id)n+=v.hidden?-1:v.stage==='面试'||v.stage==='录用'?3:v.star||v.sentAt?1:0}
 score+=Math.min(6,Math.max(-6,n));
 }
 return {j,r,b,no,ask:Array.from(new Set(ask)),why,l,label:labels[l],score,have,gaps,h,possible,need,hardSkills,expired,urgent:!expired&&remain(j.deadline,t)<=48}
}
export type Ranked=ReturnType<typeof evaluate>;
export const ranked=(d:Desk,t=Date.now())=>d.jobs.map(j=>evaluate(j,d,t)).sort((a,b)=>b.score-a.score||b.j.first-a.j.first||a.j.id.localeCompare(b.j.id));
export function picks(rows:Ranked[],limit=5){
 const pool=rows.filter(a=>a.l!==3&&active(a.r)&&!a.j.checkedNote?.includes('仅见企业列表'));const result:Ranked[]=[];
 for(const r of pool){if(result.length>=limit)break;if(!result.some(b=>b.j.company===r.j.company))result.push(r)}
 for(const r of pool)if(result.length<limit&&!result.includes(r))result.push(r);
 return result
}
export function alerts(rows:Ranked[],t=Date.now()){
 const notes:{id:string;msg:string;short:string;urgent:boolean}[]=[];
 for(const a of rows){
  if(inactive(a.r))continue;
  const r=a.r,ev=r.events.find(e=>(hrTypes as readonly string[]).includes(e.kind)&&!e.handled&&e.kind!=='自动回执');
  if(r.date&&r.stage==='面试'&&Date.parse(r.date+'+08:00')>=t) notes.push({id:a.j.id,msg:'面试 · '+r.date.replace('T',' '),short:'面试安排',urgent:true});
  if(ev)notes.push({id:a.j.id,msg:ev.kind+' · '+ev.text,short:'有回复',urgent:['面试邀请','实质沟通','录用意向'].includes(ev.kind)});
  if(!a.no.length&&a.urgent&&!r.sentAt)notes.push({id:a.j.id,msg:dt(a.j.deadline)+' 截止',short:'即将截止',urgent:true});
  if(r.stage==='已投递'&&r.sentAt&&t-r.sentAt>=5*86400000&&!ev&&!r.events.some(e=>e.kind==='已跟进'))notes.push({id:a.j.id,msg:'已投递超过 5 天，可礼貌跟进一次。',short:'建议跟进',urgent:false})
 }
 return notes.sort((a,b)=>Number(b.urgent)-Number(a.urgent))
}
export function digest(d:Desk,mode:'晨报'|'晚报',t=Date.now(),since?:number){
 const rows=ranked(d,t);
 const begin=since??(Date.parse(day(t)+'T08:00:00+08:00')-(mode==='晨报'?86400000:0));
 const all=rows.filter(a=>a.j.first>begin&&a.j.first<=t&&!a.expired);
 const shortlist=mode==='晨报'?picks(rows):picks(all.filter(a=>a.l<=1||a.score>=68));
 const notices=alerts(rows,t).filter(n=>mode==='晨报'||n.urgent);
 return {mode,newCount:all.filter(a=>a.l!==3).length,jobs:shortlist.map(a=>({id:a.j.id,company:a.j.company,role:a.j.role,city:a.j.city,choice:a.label,why:a.why[0],ask:a.ask[0],url:a.j.url})),notices,quiet:mode==='晚报'&&!shortlist.length&&!notices.length}
}
export function lessons(d:Desk,t=Date.now()){
 const list=ranked(d,t).filter(a=>!a.expired&&!a.no.length&&!a.r.hidden&&!a.j.checkedNote?.includes("仅见企业列表")&&a.j.first>=t-30*86400000);
 const names=Array.from(new Set([...list.flatMap(a=>a.j.skills),...Object.keys(d.learning)]));
 return names.map(s=>{const rows=list.filter(a=>a.j.skills.includes(s));const item=lesson(s);
 const unlock=rows.filter(a=>a.possible.length===1&&a.possible[0]===s&&!a.hardSkills.length&&a.need<=a.h&&a.l===1);
 return {s,item,n:rows.length,total:list.length,rows,unlock,known:known(d,s),plan:d.learning[s],days:Math.ceil(item.hours/d.profile.hours)}})
 .sort((a,b)=>Number(a.known)-Number(b.known)||b.unlock.length-a.unlock.length||b.n-a.n||a.item.hours-b.item.hours)
}
export function assessHR(raw:string){
 const text=raw.replace(/\s+/g,' ').trim();
 const sets:[RegExp,typeof hrTypes[number],string,string][]=[
 [/不合适|很遗憾|暂不(?:考虑|合适|推进)|未(?:能)?通过|暂时没有|另有安排|未能进入|不再推进|没有通过|另觅|取消.*面试|not moving|unfortunately/i,'婉拒','机会暂时结束，保留沟通记录。','谢谢您告知结果，感谢这次交流。若后续有更匹配的机会，也期待再次联系。'],
 [/录用通知|拟录用|发放.{0,4}offer|offer letter|恭喜.*录用/i,'录用意向','核实书面条件、报到日期和签约期限。','感谢您的认可！可以请您提供书面录用条件、到岗时间及回复期限吗？我会仔细核对后答复。'],
 [/面试邀请|邀.{0,5}面试|安排.{0,8}(面试|复试|初试|视频|电话)|(?:明天|今天|周[一二三四五六日]|上午|下午|\d{1,2}[:：点]).{0,15}(面试|聊|方便|通话)|面试时间|复试通知|interview invite/i,'面试邀请','正在约面，确认时间、地点、形式和准备材料。','感谢邀请，我很期待进一步交流。请问具体时间、面试形式和需要提前准备的材料是什么？'],
 [/系统自动|自动回复|^((?!到岗|实习多久|请问|提供|面试|工作地点|薪资|补充|每周|出勤).)*已收到.{0,8}(申请|简历)((?!到岗|实习多久|请问|提供|面试|工作地点|薪资|补充|每周|出勤).)*$|请勿回复|投递成功|投递已送达|自动回执|do not reply|application received/i,'自动回执','仅记录送达，暂不计入人工回复。',''],
 [/到岗|每周|实习多久|薪资|期望|住宿|做过|工作地点|出勤|几个月|方便聊|最快什么时候|可否.*(工作|来)/,'实质沟通','对方正在确认具体条件，请按真实安排回复。','感谢联系！我可以进一步说明实习安排和相关经历，也想了解岗位的出勤要求与主要工作内容。'],
 [/发.*简历|简历.*发|初筛|提供.*材料|(?:发|提供|上传|补交|提交).*成绩单|补充.*资料/,'初步筛选','先核实招聘主体和材料范围，谨慎分享个人信息。','您好，请问需要补充哪些与岗位直接相关的材料，发送到哪个官方渠道最合适？']
 ];
 const x=sets.find(([re])=>re.test(text));const risk=/押金|转账|缴费|培训费|身份证|银行卡|验证码|扫码支付|保证金/.test(text);
 return {kind:x?.[1]??'暂不明确',meaning:x?.[2]??'礼貌回应或信息不足，尚不能判断下一轮安排。',reply:risk?'':x?.[3]??'谢谢您的回复，期待后续消息。',risk}
}
