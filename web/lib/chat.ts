import {type Job,type Profile,type Hist,type RecordInfo,hrTypes} from './types';
import {assessHR} from './logic';
import {startText} from './letters';
export function analyze(s:string,j:Job,p:Profile){
 const result=assessHR(s),raw=s.replace(/\s+/g,'');
 const risk=result.risk;
 const requested=/每周|实习多久|到岗|哪天|什么时候来|实习几个月|出勤/.test(raw);
 const timing=j.type==='实习'?'我可以从 '+startText(p)+'起每周到岗 '+p.days+' 天，可实习到毕业前。':'我预计在 '+p.grad.slice(0,4)+' 年 '+Number(p.grad.slice(5))+' 月毕业，具体入职日期希望与您进一步沟通。';
 const hasDate=/\d{1,2}月\d{1,2}(日|号)|(?:明|后|今)天|\d{4}[-/]\d{1,2}[-/]\d{1,2}|周[一二三四五六日]/.test(raw);
 let reply=result.reply;
 if(result.kind==='实质沟通'&&requested)reply='您好，感谢联系！'+timing+'请问这样的时间安排符合目前的要求吗？';
 else if(result.kind==='实质沟通'&&/期望|薪资/.test(raw))reply=j.type==='正式'?'您好，谢谢联系。我目前的税前月薪参考为 '+p.salary[0]+' 至 '+p.salary[1]+' 元，也会综合考虑岗位职责和福利待遇。请问这个岗位的薪酬结构是怎样的？':'您好，谢谢联系！我比较关注实际的学习机会、实习补贴及食宿通勤。方便介绍一下具体安排吗？';
 if(result.kind==='面试邀请'&&hasDate)reply='您好，感谢邀请！我已收到面试时间安排，会尽快核对日程并回复您。请问需要提前准备哪些材料？';
 return {...result,reply:risk?'':reply,priority:risk?'先核实身份':result.kind==='面试邀请'||result.kind==='录用意向'?'尽快处理':result.kind==='实质沟通'||result.kind==='初步筛选'?'值得回复':result.kind==='自动回执'?'无需回复':result.kind==='婉拒'?'可归档':'再确认意图'}
}
export function calendarFile(j:Job,s:string){
 if(!s)return;
 const dt=Date.parse(s+':00+08:00');
 const f=(date:number)=>new Date(date).toISOString().replace(/[.]\d+|[-:]/g,'');
 const title=(j.company+' · '+j.role+' 面试').replace(/[\\,;]/g,' ');
 const ics=['BEGIN:VCALENDAR','VERSION:2.0','CALSCALE:GREGORIAN','PRODID:-//JobDesk//Careers//ZH','BEGIN:VEVENT','UID:'+j.id+'-'+dt+'@folio.private','DTSTAMP:'+f(Date.now()),'DTSTART:'+f(dt),'DTEND:'+f(dt+3600000),'SUMMARY:'+title,'DESCRIPTION:请再次核对招聘方确认的具体时间与地点。时长按一小时预留。','BEGIN:VALARM','TRIGGER:-PT1H','ACTION:DISPLAY','DESCRIPTION:面试提醒','END:VALARM','END:VEVENT','END:VCALENDAR',''].join('\r\n');
 const href=URL.createObjectURL(new Blob([ics],{type:'text/calendar;charset=utf-8'}));
 const a=document.createElement('a');a.href=href;a.download=title+'.ics';a.click();setTimeout(()=>URL.revokeObjectURL(href),2000)
}
export async function recognize(file:File,on:(s:string)=>void){
 if(file.size>12*1024*1024||!['image/png','image/jpeg','image/webp'].includes(file.type))throw Error('请选择 12 MB 以下的 PNG、JPG 或 WebP 截图。');
 on('正在设备上读取截图');
 const bitmap=await createImageBitmap(file);if(bitmap.width*bitmap.height>24000000){bitmap.close();throw Error('图片太大，请裁剪到本次对话。')}
 const canvas=document.createElement('canvas'),scale=Math.min(2400/Math.max(bitmap.width,bitmap.height),Math.max(1,1260/bitmap.width));
 canvas.width=Math.floor(bitmap.width*scale);canvas.height=Math.floor(bitmap.height*scale);
 const c=canvas.getContext('2d',{willReadFrequently:true})!;c.fillStyle='#fff';c.fillRect(0,0,canvas.width,canvas.height);c.drawImage(bitmap,0,0,canvas.width,canvas.height);bitmap.close();
 const {createWorker}=await import('tesseract.js');
 const base=location.origin+'/ocr';
 const worker=await createWorker('chi_sim',1,{
   workerPath:base+'/worker.min.js',corePath:base+'/tesseract-core-lstm.wasm.js',langPath:base,gzip:false,workerBlobURL:false,
   logger:m=>{if(m.status==='recognizing text')on('正在识别 '+Math.floor(100*m.progress)+'%');else on('载入本地中文字库')}
 });
 try{
  const out=await worker.recognize(canvas);
  if(!out.data.text.trim())throw Error('没有识别到文字，请裁剪聊天区域，或直接粘贴消息。');
  return out.data.text.replace(/([一-龥]) (?=[一-龥])/g,'$1').trim().slice(0,3000)
 }finally{await worker.terminate()}
}
