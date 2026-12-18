import {z} from 'zod';
import {type Desk, type Job,type Profile, type RecordInfo,id,simple,str,steps,day,validDate,profileSchema,jobSchema,hrTypes} from './types';
import {check,DeskError,record,rnd,log,locate,signature,realDate,type Env} from './storage';
import {evaluate,lessons,lesson,closed} from './logic';
import {normalizeJob,mergeJob,letters,sameJob} from './letters';
import {createBatch,cancelBatch,applyReply} from './mailbox';
import {verifySources} from './source';
import {discover,parseOpening} from './discovery';
import {publicHtml} from './source';
import {safeDetail,boardOf} from './market';
function stage(d:Desk,j:Job,r:RecordInfo,a:any){
 const next=z.enum(steps).parse(a.stage);
 check(!r.batch,'请先处理或撤销待确认批次。');
 if(r.stage===next)return;
 if(next==='待投递')check(!r.sentAt&&evaluate(j,d).l!==3&&!r.hidden,'暂不可投递此岗位。');
 if(next==='待处理')check(!r.sentAt,'已投递不能回退至未投递。');
 if(['已投递','已沟通','面试','未通过','录用'].includes(next)&&!r.sentAt){
  check(a.ack===true,'请确认已经在招聘平台或其他渠道实际投递了这个岗位。');
  r.channel=z.enum(['招聘平台','邮件自投','单位官网','其他渠道']).parse(a.channel);
  r.sentAt=Date.now();r.version=simple(70).parse(a.version||letters(j,d.profile).variant)
 }
 if(next!=='面试')r.date='';
 r.stage=next;r.hidden=false;log(r,next,next==='已投递'?r.channel:'')
}
export async function change(e:Env,d:Desk,a:any){
 const now=Date.now();
 switch(a.op){
 case 'profile':{
  const p=profileSchema.parse(a.value);
  check(p.grad>=p.start,'到岗时间不能晚于毕业时间。');
  check(new Set(p.facts.map(f=>f.title)).size===p.facts.length,'经历名称重复，请区分后保存。');
  check(p.photo===d.profile.photo,'照片路径不可通过表单修改。');
  d.profile=p;return
 }
 case 'import': {
  const detail=safeDetail(String(a.job?.url||'')),board=boardOf(detail);
  const j=normalizeJob({...a.job,...(board?{url:detail}:{}),id:'my-'+rnd(),source:board?'招聘平台':'个人录入',via:board||'自己收集',health:'需复查',state:'待核实',contact:'',subject:'',filename:'',otherUrls:[]});
  const match=d.jobs.find(k=>sameJob(k,j)||!!detail&&safeDetail(k.url)===detail);if(match)return {duplicate:true,id:match.id};
  d.jobs.push(j);
  d.runs.unshift({rid:rnd(),time:now,source:'个人录入',kind:'手动',urls:1,added:1,updated:0,errors:[],cities:[j.city],note:'个人添加的岗位，安排投递前请先核验来源。'});
  return {duplicate:false,id:j.id}
 }
 case 'request':{
  const q={id:rnd(),kind:z.enum(['搜索四城','岗位分析','简历优化','HR 回复','技能规划']).parse(a.kind),prompt:simple(750).parse(a.prompt),time:now,state:'待处理'};
  const existing=d.requests.find(r=>r.state==='待处理'&&r.prompt===q.prompt);
  if(existing)return existing.id;
  d.requests.unshift(q);return q.id
 }
 case 'closeRequest':{
  const q=d.requests.find(v=>v.id===a.id);check(q,'找不到此请求。');q.state='归档';return
 }
 case 'learn':{
  const name=simple(30).parse(a.name);
  check(lessons(d).some(x=>x.s===name)&&!Object.hasOwn(Object.prototype,name),'技能不在清单中。');
  const item=lesson(name);const proof=str(400).parse(a.proof),done=Array.from(new Set(z.array(z.number().int().min(0).max(item.tasks.length-1)).max(item.tasks.length).parse(a.done)));
  const passed=!!a.passed&&done.length===item.tasks.length&&proof.length>=6&&a.answer===item.quiz[2]&&!item.lab;
  if(a.passed)check(passed,'完成练习、写下验收依据并答对测试后再标记。');
  d.learning[name]={done,proof,passed,updated:now};return
 }
 case 'batch':return await createBatch(e,d,a.list);
 case 'cancel':return cancelBatch(d,a.code);
 case 'check':return await verifySources(d,a.ids);
 case 'discover':return await discover(d,a.slot,publicHtml,a.opening===true,a.phone===true);
 case 'readDetail':{
    const link=safeDetail(str(1800).parse(a.url));check(link,'请粘贴三大平台的完整职位链接。');
    const j=parseOpening(await publicHtml(link,9500),link);check(j,'无法读取完整详情，请打开原站并粘贴职位内容。');
    return j
 }
 case 'reply':return applyReply(d,a,false);
 case 'queue':{
  const list=[...new Set(z.array(id).min(1).max(40).parse(a.ids))];
  for(const jid of list)stage(d,locate(d,jid),record(d,jid),{stage:'待投递'});
  return list.length
 }
 }
 const j=locate(d,a.id),r=record(d,a.id);
 switch(a.op){
 case 'stage':stage(d,j,r,a);break;
 case 'star':r.star=z.boolean().parse(a.value);if(r.star)r.hidden=false;break;
 case 'hide':
  check(!r.sentAt&&!r.batch,'已投递岗位请在进度中管理。');r.hidden=z.boolean().parse(a.value);
  if(r.hidden){r.star=false;r.stage='待处理'}break;
 case 'note':r.note=str(1600).parse(a.value);break;
 case 'date':
  check(r.sentAt&&realDate(a.date),'请先登记投递，并确认面试日期。');r.date=a.date;
  if(r.date){r.stage='面试';log(r,'面试',r.date.replace('T',' ')+' 北京时间')}break;
 case 'handled':{
  const it=r.events.find(x=>x.time===a.key);check(it,'沟通记录不存在。');it.handled=z.boolean().parse(a.value);break
 }
 case 'follow':
  check(r.sentAt,'请先完成投递。');log(r,'已跟进',str(240).parse(a.value||'已自行跟进'));break;
 case 'sourceSeen':
  check(a.confirmed===true,'请逐项核对原网站。');
  j.health='已核对';j.checked=now;j.checkedNote='已由本人打开原文确认。';if(a.down===true)j.state='下线';break;
 case 'signature':return signature(j,d);
 default:throw new DeskError('未支持的操作。');
 }
}
