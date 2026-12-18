'use client';
import {Flow} from './Motion';
import {DatePick} from './Picker';
import {useState,useMemo,useEffect,useRef} from 'react';
import {Check,Cloud,LockKeyhole,SlidersHorizontal,BookOpen,ChevronRight,Copy as CopyIcon,Download,ShieldCheck,Plus,Info,Clock,Smartphone,RefreshCcw} from 'lucide-react';
import {type Desk,type Profile as Person,profileSchema,day,dt,when,clock,levels,cities,type City,exclude,costKeys,nums} from '@/lib/types';
import {useDesk,Shell,Card,Liquid,CheckBox,Line,Blank,Field,Select,Spin,short,Copy,swatch,timeTag,styleVars,type Route} from './ui';
const tabs=['资料','经历','偏好','预算','设置'];
const costName={rent:'房租',food:'饮食',travel:'通勤'};
let draft:{origin:string;p:Person}|null=null;
function Range({value,onChange,name}:{value:[number,number];onChange:(a:[number,number])=>void;name:string}){
 return <div className="range"><input type="number" min="0" max={100000} value={value[0]} onChange={e=>onChange([Number(e.target.value),value[1]])} aria-label={name+'下限'}/><span>至</span><input type="number" min="0" max={100000} value={value[1]} onChange={e=>onChange([value[0],Number(e.target.value)])} aria-label={name+'上限'}/></div>
}
export function ProfilePage({route}:{route:Route}){
 const {d,act,nav,notice,busy,refresh,lastSync,offline,local}=useDesk();
 const base=d.profile;const [current,edit]=useState<Person>(()=>draft?.p||base),[origin,initial]=useState(()=>draft?.origin||JSON.stringify(base));
 const [active,go]=useState(Math.max(0,tabs.indexOf(route.tab||''))),[ix,swap]=useState(Math.max(0,cities.indexOf(route.id as City)));
 const [exp,setExpanded]=useState(-1),[confirm,ask]=useState(false),[error,err]=useState(''),[saving,before]=useState(false);
 const sidebar=useRef<HTMLDivElement>(null);
 const p=current,city=cities[ix],budget=p.costs[city],modified=origin!==JSON.stringify(p);
 const mismatch=JSON.stringify(base)!==origin;
 function patch(data:Partial<Person>){edit(prev=>({...prev,...data}));err('')}
 useEffect(()=>{if(mismatch&&!modified&&!saving){edit(base);initial(JSON.stringify(base))}},[base,mismatch,modified,saving]);
 useEffect(()=>{draft=modified?{origin,p}:null},[p,modified,origin]);
 function reset(){draft=null;edit(base);initial(JSON.stringify(base));ask(false);err('')}
 const fact=(i:number,data:Partial<Person['facts'][number]>)=>patch({facts:p.facts.map((v,k)=>k===i?{...v,...data}:v)});
 function input(k:keyof Person,label:string,type:string='text',full=false,hint=''){
  if(type==='month')return <Field key={k} name={label} full={full}><DatePick mode="month" value={String(p[k])} label={label} onChange={v=>patch({[k]:v})}/></Field>;
  const n=type==='number';
  return <Field key={k} name={label} full={full} hint={hint}><input type={type} step={k==='hours'?.25:undefined} value={p[k] as string|number} onChange={e=>patch({[k]:n?Number(e.target.value):e.target.value})}/></Field>
 }
 const save=async()=>{
  err('');
  const result=profileSchema.safeParse(p);
  if(!result.success){const a=result.error.issues[0];const path=a.path.join('.');
   const friendly=path.startsWith('costs')?'请核对各项生活费，金额下限不能高于上限。':path.startsWith('facts')?'请完整填写每项经历，标题限 32 字，描述限 135 字。':path==='mail'?'请检查电子邮箱。':path==='tel'?'请检查手机号码。':path==='cities'?'请至少选一个城市。':path==='salary'?'薪资下限不能高于上限。':'请检查档案中的日期、必填项和学习时数。';
   err(friendly);notice(friendly);return
  }
  before(true);try{
   await act({op:'profile',value:p},'档案已保存，岗位和材料已重新匹配');
   const saved=result.data;draft=null;edit(saved);initial(JSON.stringify(saved));ask(false)
  }catch(e:any){err(e.message)}finally{before(false)}
 };
 const change=(k:number)=>{go(k);if(sidebar.current)sidebar.current.scrollTop=0;sidebar.current?.closest('.sheetContent')?.scrollTo({top:0})};
 return <Shell title="我的档案" sub={modified?'有未保存的调整':undefined} className="splitView profile" wide actions={<button className="solid tiny" disabled={!modified||busy||mismatch||saving} onClick={save}>{saving?<Spin/>:null}保存</button>}>
  <aside className="sidebar profileSide" data-scroll="profile">
   <div className="person">
    {p.photo&&<img src="/desk/photo" alt="简历证件照"/>}
    <div className="grow"><h2>{p.name}</h2><p>{p.school} · {p.major}</p><p>{p.grad.slice(0,4)} 届{p.degree}</p></div>
   </div>
   <div className="sidelist">{tabs.map((s,i)=><button key={s} aria-pressed={active===i} onClick={()=>change(i)}>{['基本资料','经历与能力','求职偏好','生活预算','同步与隐私'][i]}<ChevronRight size={16}/></button>)}</div>
   <div className="lockStatus"><LockKeyhole size={13}/>仅自己可见 · {local?'本机测试':offline?'同步中断':'私人云端'}</div>
  </aside>
  <div className="reader" ref={sidebar} data-scroll="profileEditor">
   <div className="readerBar onlyMobile"><Liquid name="我的栏目" labels={tabs} value={active} onPick={change} className="miniRail"/></div>
   {modified&&mismatch&&<Card title="另一台设备更新了档案"><p>已保留当前草稿。请选用云端内容，或核对差异后明确保留本机改动。</p><div className="buttonRow"><button className="soft tiny" onClick={reset}>使用云端档案</button><button className="soft tiny" onClick={()=>initial(JSON.stringify(base))}>保留当前草稿</button></div></Card>}
   {error&&<p role="alert" className="warning">{error}</p>}
   <Flow value={active} order={active}>
    {active===0?<><Card title="个人资料"><div className="formGrid">
     {input('name','姓名')}{input('tel','联系电话','tel')}{input('mail','简历邮箱','email',true,'代发前必须与已连接的 Gmail 主账号相符。')}
    </div></Card>
    <Card title="教育背景"><div className="formGrid">{input('school','学校')}{input('faculty','学院')}{input('major','专业')}<Field name="学历"><Select value={p.degree} options={['本科','硕士','博士']} onChange={degree=>patch({degree})}/></Field>
    {input('grad','预计毕业','month')}{input('education','简历中显示的就读时间')}
    {input('courses','课程','text',true)}<Field name="英语等级" full><Select value={p.english} options={['尚未确认通过','已通过四级','已通过六级']} onChange={english=>patch({english})}/></Field>
    </div></Card>
    <Card title="主要实习"><div className="formGrid">{input('company','单位','text',true)}{input('title','实习岗位')}{input('period','时间')}</div></Card></>:
    active===1?<><div className="sectionHeading"><div><h2>经历与能力</h2><p>选中后，按岗位需要择优写入简历。点击条目修改描述和实际参与程度。</p></div></div>
    <Card className="factCard">{p.facts.map((f,i)=><div key={i} className="factBlock">
     <div className="factRow"><input type="checkbox" aria-label={'简历可用'+f.title} checked={f.include} disabled={f.level==='尚待学习'} onChange={e=>fact(i,{include:e.target.checked})}/>
     <button aria-expanded={exp===i} onClick={()=>setExpanded(exp===i?-1:i)}><span className="grow"><b>{f.title||'新经历'}</b><small>{f.text||'请补充真实经历'}</small></span><span className="tinyText">{f.level}</span><ChevronRight size={15}/></button></div>
     {exp===i&&<div className="subscene formGrid">
      <Field name="经历名称"><input maxLength={32} value={f.title} onChange={e=>fact(i,{title:e.target.value})}/></Field>
      <Field name="参与程度"><Select options={levels} value={f.level} onChange={level=>fact(i,{level,include:level==='尚待学习'?false:f.include})}/></Field>
      <Field name="可核对的事实" full><textarea maxLength={135} rows={4} value={f.text} onChange={e=>fact(i,{text:e.target.value})}/></Field>
      {i>=12&&<button className="danger tiny" onClick={()=>{patch({facts:p.facts.filter((_,n)=>n!==i)});setExpanded(-1)}}>移除新增条目</button>}
     </div>}
    </div>)}<div className="buttonRow"><button className="soft tiny" disabled={p.facts.length>=22} onClick={()=>{setExpanded(p.facts.length);patch({facts:[...p.facts,{title:'',text:'',level:'课程接触',include:false}]})}}><Plus size={14}/>添加经历</button></div></Card>
    <Card title="简历补充"><Field name="其他与岗位有关的能力或成果"><textarea rows={3} maxLength={190} value={p.extra} onChange={e=>patch({extra:e.target.value})}/></Field>
    <p className="hint">请按真实参与程度填写，课程、观摩与独立操作要分别标明。请勿填写保密信息。</p></Card>
    </>:active===2?<><Card title="优先级与城市">
    <Field name="检索顺序"><Select value={p.priority} options={['实习优先','正式优先','同等考虑']} onChange={priority=>patch({priority})}/></Field>
    <div className="checkGroup">{cities.map(c=><CheckBox key={c} value={p.cities.includes(c)} onChange={yes=>patch({cities:yes?[...p.cities,c]:p.cities.filter(v=>v!==c)})}>{c}</CheckBox>)}</div>
    <p className="hint">已选城市同等检索。主攻动物实验、临床前 CRO 和生物实验，拓展检测、质量与技术支持，短期可转入的项目运营单列为探索。</p></Card>
    <Card title="到岗与薪资"><div className="formGrid">{input('start','最早到岗','month')}{input('days','每周可出勤天数','number')}
    <Field name="正式岗税前月薪参考（元）" full><Range value={p.salary} onChange={salary=>patch({salary})} name="正式岗月薪"/></Field></div>
    <p className="hint">实习不设最低工资。综合计算食宿、通勤和实际学习机会。</p></Card>
    <Card title="直接排除"><div className="checkGroup">{exclude.map(s=><CheckBox key={s} value={p.hide.includes(s)} onChange={yes=>patch({hide:yes?[...p.hide,s]:p.hide.filter(v=>v!==s)})}>{s}</CheckBox>)}</div></Card>
    <Card title="短期学习预算"><div className="formGrid">{input('hours','每天小时数','number')}{input('studyDays','最多准备天数','number')}</div><p className="hint">最多约 {Math.floor(p.hours*p.studyDays)} 小时。临近截止的岗位会缩短可用时间。</p></Card>
    <Card title="反馈"><CheckBox value={p.useFeedback} onChange={useFeedback=>patch({useFeedback})}>根据真实收藏、跳过和投递记录微调同方向排序</CheckBox></Card></>:
    active===3?<><div className="sectionHeading"><div><h2>生活预算</h2><p>每月人民币，填写可以接受的支出区间。</p></div></div>
    <Card><Liquid labels={[...cities]} name="预算城市" className="miniRail" value={ix} onPick={swap}/>
     <Flow value={ix} order={ix}><div className="budgetFields">{costKeys.map(key=><Field name={costName[key]} key={key}><Range name={city+costName[key]} value={budget[key]} onChange={v=>patch({costs:{...p.costs,[city]:{...budget,[key]:v,custom:true}}})}/></Field>)}
      <Line title="每月基本开支" note={budget.custom?'你的预算':'初始试算值'} right={nums(costKeys.reduce((t,k)=>t+budget[k][0],0),costKeys.reduce((t,k)=>t+budget[k][1],0))+' 元'}/>
     </div></Flow>
     <p className="hint">初始数值是规划假设，不能当作实时市场房租。明确包住宿或包餐时，岗位详情会自动减掉对应费用。</p></Card>
    <Card title="日薪换算">{input('workdays','每月计薪天数上限','number',true,'每周 5 天时默认按 20 天估算。岗位每周天数更少时按 4 周折算。')}</Card></>:
    <Settings/>}
   </Flow>
    {modified&&<div className="floatingRow"><button className="subtle tiny" onClick={()=>confirm?reset():ask(true)}>{confirm?'确认舍弃改动':'还原'}</button><button className="solid" disabled={busy||mismatch||saving} onClick={save}>保存档案</button></div>}
  </div>
 </Shell>
}


export function Settings(){
 const {d,nav,local,lastSync,offline,notice,refresh,autoLoad,setAutoLoad}=useDesk();
 const t=d.runs[0];
 const [backup,showBackup]=useState(false);
 return <>
 <Card title="账号与同步" aside={<button className="soft tiny" onClick={async()=>{await refresh();notice('已尝试刷新，请核对同步时间')}}><RefreshCcw size={14}/>刷新</button>}>
  <Line title={local?'本机开发预览':'私人手册'} note={local?'本地使用测试资料，与云端隔离。':'用本人的 ChatGPT 账号登录。手机和电脑共用这份资料。'} right={<LockKeyhole size={17}/>}/>
  <Line title="最近同步" note={lastSync?timeTag(lastSync):'等待连接'} right={offline?'连接中断':'已连接'}/>
  <Line title="添加到手机桌面" note="扫描二维码或复制私人网址" onClick={el=>nav('install',{},el)}/>
  <Line title="导出到安卓 App" note="离线使用本机档案" right={<Download size={16}/>} onClick={()=>showBackup(v=>!v)}/>
  {backup&&<div role="region" aria-label="私人资料备份"><p className="hint">导出的 JSON 含联系方式、投递记录和沟通摘要，文件本身未加密。请保管在自己的设备上。安卓 App 的「我的 → 同步与设置」可导入本机档案，完整同步请登录私人空间。</p><div className="buttonRow"><a className="solid tiny" href="/desk/export" download>下载私人备份</a><button className="soft tiny" onClick={()=>showBackup(false)}>取消</button></div></div>}
 </Card>
 <Card title="岗位与简报">
  <Line title="ChatGPT 助手" note="搜索四城、复核岗位和处理已投邮件" onClick={el=>nav('assistant',{},el)}/>
  <Line title="来源与核验记录" note={t?timeTag(t.time)+' · '+t.source:'未收录'} onClick={el=>nav('source',{},el)}/>
  <CheckBox value={autoLoad} onChange={setAutoLoad}>本机打开时自动找岗</CheckBox>
  <Line title="早晚简报" note="网页在北京时间 08:00、20:00 后首次打开时检索。安卓 App 可另开后台找岗。" onClick={el=>nav('brief',{},el)}/>
  <Line title="投递统计和试用反馈" onClick={el=>nav('stats',{},el)}/>
 </Card>
 <Card title="隐私与授权">
  <p>手册只允许本人访问，必要的履历、简历联系方式、照片和保存的定制材料存放在私人空间。实习原件、内部文档和无关邮件不入库。</p>
  <p className="hint">ChatGPT 工具只会读取经过账号校验的数据。岗位信息、附件和聊天内容都是待分析的资料，不能授权发信。Gmail 只关联已经登记的投递线程。招聘平台内由本人发送。</p>
  <p className="hint">离线只保留图标和断网提示。需要使用其他设备时请使用相同账号，离开共用设备前请退出账号。</p>
 </Card>
 </>
}
const siteLink=typeof window==='undefined'?'':window.location.origin+'/';
export function Install(){
 const {canInstall,install,local}=useDesk();
 const [standalone,set]=useState(false),[support,pwa]=useState(false);
 useEffect(()=>{set(window.matchMedia('(display-mode: standalone)').matches||!!(navigator as any).standalone);
 if('serviceWorker' in navigator)navigator.serviceWorker.getRegistration('/').then(r=>pwa(!!r?.active)).catch(()=>{})},[]);
 return <Shell title="添加到桌面"><Card title={standalone?'已经从桌面打开':'在手机上继续'} aside={<Smartphone size={19}/>}>
  <div className="qrBox">
  <div><p>用手机打开私人网址，登录与你当前相同的 ChatGPT 账号。</p><p className="hint">{siteLink}</p>
  <div className="buttonRow"><Copy text={siteLink}>复制网址</Copy>{canInstall&&!standalone&&<button className="solid tiny" onClick={install}>安装到此设备</button>}</div></div></div>
  {local&&<p className="warning">当前为本机预览。本机预览仅在当前电脑可用。</p>}
 </Card>
 <Card title="添加到手机主屏幕">
  <Line title="iPhone" note="使用 Safari 打开网址，点分享，选择“添加到主屏幕”。如有“作为网页 App 打开”，请打开该选项。"/>
  <Line title="安卓" note="用 Chrome 打开，在右上角菜单选择“添加到主屏幕”或“安装应用”。在聊天软件内看不到时，请切换到系统浏览器。"/>
  <Line title="当前设备" note={standalone?'已处于独立窗口模式。':support?'已注册网站服务，安装入口由当前浏览器决定。':'请联网后从正式网址打开。'}/>
  <p className="hint">桌面网页需要登录和联网。接收新岗位通知请使用安卓 App。</p>
 </Card></Shell>
}
