import {z} from 'zod';

export const cities = ['上海','赣州','广州','深圳'] as const;
export type City = typeof cities[number];
export const tracks = ['动物实验','生物实验','质量检测','技术支持','项目运营'] as const;
export const channels = ['企业官网','高校就业网','科研院所','政府网站','招聘平台','转载线索','个人录入'] as const;
export const labels = ['建议投递','建议补技能','需要核实','建议跳过'] as const;
export const steps = ['待处理','待投递','已投递','已沟通','面试','录用','未通过','已放弃'] as const;
export type Step = typeof steps[number];
export const exclude = ['纯销售','纯饲养','长期夜班'] as const;
export const area = ['主攻','拓展','探索'] as const;
export const day = (t=Date.now())=> new Date(t+28800000).toISOString().slice(0,10);
export const clock = (t=Date.now())=> new Date(t+28800000).toISOString().slice(11,16);
export const dt = (d:string)=>d? d.slice(5,7)+'月'+d.slice(8,10)+'日':'未注明';
export const when=(t:number)=>day(t)===day()?'今天 '+clock(t):dt(day(t))+' '+clock(t);
export const str = (max=250)=>z.string().trim().max(max);
export const simple = (max=100)=>str(max).min(1).refine(v=>!/[\r\n\u0000-\u001f]/.test(v),'单行内容格式有误');
export const id = z.string().regex(/^[a-zA-Z0-9_-]{2,80}$/).refine(v=>!Object.hasOwn(Object.prototype,v));
export const validDate=str(10).refine(v=>!v||(/^\d{4}-\d\d-\d\d$/.test(v)&&Number.isFinite(Date.parse(v))&&new Date(v).toISOString().slice(0,10)===v),'日期无效');
export const publicUrl=z.string().url().max(1400).refine(v=>{try{const u=new URL(v);return u.protocol==='https:'&&!u.username&&!u.password&&u.hostname.includes('.')&&!/^(?:127|0|192\.168|10|169\.254|172\.(1[6-9]|2\d|3[0-1]))\.|^localhost|\.local$/.test(u.hostname)}catch{return false}},'请使用公开 https 岗位网址');
export const email = z.union([z.literal(''),z.string().email().max(150).regex(/^[^\s,;<>]+@[^\s,;<>]+$/)]);
const amount=z.number().finite().min(0).max(100000);
const range = z.tuple([amount,amount]).refine(v=>v[1]>=v[0],'金额下限不能高于上限');
export const jobSchema=z.object({
  id, company:simple(72), role:simple(82), city:z.enum(cities), district:str(60).default(''), type:z.enum(['实习','正式']), track:z.enum(tracks),
  source:z.enum(channels), url:publicUrl, via:str(40).default(''), published:validDate.default(''), dateKind:z.enum(['发布','刷新']).default('发布'), deadline:validDate.default(''),
  checked:z.number().default(0), first:z.number().default(0), state:z.enum(['在列','下线','待核实','过期']).default('待核实'),
  schedule:str(180).default(''),days:z.number().int().min(0).max(7).default(0),months:z.number().int().min(0).max(36).default(0), flexible:z.boolean().default(false),
  pay:range.default([0,0]),unit:z.enum(['天','月']).default('月'),perks:str(200).default(''),room:z.enum(['未知','提供','免费','自理']).default('未知'),
  food:z.boolean().default(false),shuttle:z.boolean().default(false),subsidy:amount.default(0),mealCredit:amount.optional(),transfer:z.enum(['有机会','未说明','不承诺']).default('未说明'),
  cohorts:z.array(z.string().regex(/^20\d{2}$/)).max(6).optional(),campus:z.boolean().optional(),
  degree:z.enum(['不限','大专','本科','硕士','博士','待核实']).default('待核实'), years:z.number().min(0).max(30).default(0),cet:z.boolean().default(false), major:z.enum(['匹配','相近','待确认','不符合']).default('待确认'),
  summary:simple(500), requires:simple(500), skills:z.array(simple(30).refine(v=>!Object.hasOwn(Object.prototype,v))).max(18).default([]),priority:str(230).default(''), questions:z.array(simple(170)).max(8).default([]),
  barriers:z.array(simple(120)).max(6).default([]),flags:z.array(z.enum(exclude)).default([]),contact:email.default(''),subject:str(150).refine(v=>!/[\r\n]/.test(v)).default(''),filename:str(100).default(''),
  otherUrls:z.array(publicUrl).max(8).default([]), detailCode:str(50).default(''),checkedNote:str(150).default(''),health:z.enum(['已核对','连接失败','需复查']).default('需复查')
});
export type Job=z.infer<typeof jobSchema>;
export const costSchema=z.object({rent:range,food:range,travel:range,custom:z.boolean().default(false)});
export const costKeys=['rent','food','travel'] as const;
export const levels=['独立完成','带教下完成','协助或观摩','练习经历','课程接触','尚待学习'] as const;
export const factSchema=z.object({title:simple(32),level:z.enum(levels),text:simple(135),include:z.boolean()});
export const profileSchema=z.object({
  name:simple(30).or(z.literal('')),tel:str(26).refine(s=>!s||/^[\d+() -]{7,26}$/.test(s)),mail:email,school:simple(40).or(z.literal('')),faculty:simple(40).or(z.literal('')),major:simple(30).or(z.literal('')),degree:z.enum(['本科','硕士','博士']),
  grad:str(7).regex(/^\d{4}-(0[1-9]|1[0-2])$/),start:str(7).regex(/^\d{4}-(0[1-9]|1[0-2])$/),
  days:z.number().int().min(1).max(7), workdays:z.number().int().min(1).max(31),
  hours:z.number().min(.25).max(10),studyDays:z.number().int().min(1).max(90),company:simple(55).or(z.literal('')),period:simple(36).or(z.literal('')),title:simple(35).or(z.literal('')),
  english:z.enum(['尚未确认通过','已通过四级','已通过六级']),salary:range, hide:z.array(z.enum(exclude)), cities:z.array(z.enum(cities)).min(1).max(4),photo:str(95),
  costs:z.object({上海:costSchema,赣州:costSchema,广州:costSchema,深圳:costSchema}),
  facts:z.array(factSchema).max(22),extra:str(190),courses:str(130),education:str(32),priority:z.enum(['实习优先','正式优先','同等考虑']),useFeedback:z.boolean()
});
export type Profile=z.infer<typeof profileSchema>;
export const hrTypes=['自动回执','初步筛选','实质沟通','面试邀请','婉拒','录用意向','暂不明确'] as const;
export const eventSchema=z.object({time:z.number(),kind:simple(40),text:str(400),msg:str(130).default(''),reply:str(600).default(''),handled:z.boolean().default(false)});
export type Hist=z.infer<typeof eventSchema>;
export type RecordInfo={stage:Step;star:boolean;hidden:boolean;note:string;date:string;events:Hist[];version:string;thread:string;sentAt:number;batch:string;channel:string;file?:string;interested?:boolean;viaEmail?:string;seen?:number};
export function blank():RecordInfo{return {stage:'待处理',star:false,hidden:false,note:'',date:'',events:[],version:'',thread:'',sentAt:0,batch:'',channel:''}}
export type Learn={done:number[];proof:string;passed:boolean;updated:number}
export type Mail={id:string;company:string;role:string;to:string;subject:string;body:string;filename:string;pdf:string;sha:string;fileSize:number;variant:string;jobHash:string;status:'待确认'|'发送中'|'已发送'|'失败'|'待核实'|'已取消';messageId?:string;thread?:string;receipt?:string;lock?:string}
export type Batch={code:string;created:number;list:Mail[];hash:string;until:number}
export type Run = {channels?:import('./market').ChannelResult[];ok?:number;time:number;source:string;kind:'首轮'|'晨报'|'晚报'|'手动'|'核验'|'补充';added:number;updated:number;errors:string[];urls:number;note:string;rid:string;cities:string[]};
export type Desk={rev:number;profile:Profile;jobs:Job[];records:Record<string,RecordInfo>;learning:Record<string,Learn>;batches:Batch[];runs:Run[];requests:{time:number;id:string;prompt:string;state:string;kind:string;answer?:string}[];created:number}
export const empty=()=>({rev:0,jobs:[],records:{},learning:{},batches:[],runs:[],requests:[],created:0} as unknown as Desk);
export function money(n:number){return Math.round(n).toLocaleString('zh-CN')}
export function nums(a:number,b:number){return a===b?money(a):money(a)+'～'+money(b)}
export const payText=(j:Job)=>j.pay[1]?nums(...j.pay)+' 元/'+j.unit:'薪资待确认';
export const skillLevel=(t:number)=>['适配','补齐','核实','跳过'][t];
export const inDays=(d:string,t=Date.now())=>d?Math.round((Date.parse(d)-Date.parse(day(t)))/86400000):Infinity;
export const remain=(d:string,t=Date.now())=>d?(Date.parse(d+'T23:59:59+08:00')-t)/3600000:Infinity;
export const homeSlot=(t=Date.now())=>{const hr=Number(clock(t).slice(0,2));return {date:day(hr<8?t-86400000:t),name:hr>=20||hr<8?'晚报':'晨报',hour:hr>=20||hr<8?20:8}};
export const revVersion='v1';

export const appTitle='四城求职手册';
export const stateView=['全部状态','可考虑','已收藏','不感兴趣','已过期'] as const;
export function needReview(s:string){return ['初步筛选','实质沟通','面试邀请','录用意向','暂不明确'].includes(s)}
export const direction=(j:Job)=>j.track==='动物实验'||j.track==='生物实验'?'主攻':j.track==='项目运营'?'探索':'拓展';
export const withHistory=(r:RecordInfo)=>r.stage!=='待处理'||r.sentAt>0||!!r.batch;
export function performanceOf(rs:RecordInfo[]){
 const data=rs.filter(r=>r.sentAt>0);
 const answered=data.filter(r=>r.events.some(e=>['初步筛选','实质沟通','面试邀请','录用意向','婉拒'].includes(e.kind))||['已沟通','面试','录用','未通过'].includes(r.stage)).length;
 const interviews=data.filter(r=>r.events.some(e=>['面试','面试邀请'].includes(e.kind))||r.stage==='面试').length;
 return {total:data.length,answered,interviews,rate:(n:number)=>data.length?Math.round(n/data.length*100)+'%':'—'}
}
export function confirmPhrase(b:Batch){
 return '确认发送批次 '+b.code+' '+b.hash.slice(0,10)+'，共 '+b.list.length+' 封'
}
