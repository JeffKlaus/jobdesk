import assert from 'node:assert/strict'
import { buildSync } from 'esbuild'
const code=['logic','types','profile','storage','mailbox','mcp','letters','discovery','market','paste','source'].map(k=>'export * from "./lib/'+k+'.ts"').join(';')
const {outputFiles}=buildSync({logLevel:"error",stdin:{contents:code,loader:'ts',resolveDir:process.cwd()},platform:'node',format:'esm',bundle:true,write:false,define:{'import.meta.env.DEV':'false','import.meta.env.VITE_DESK_ORIGIN':'""'}})
const app=await import('data:text/javascript;base64,'+Buffer.from(outputFiles[0].contents).toString('base64')).catch(e=>{throw new Error(e.message)})
try {
 const d=app.initial()
 assert.equal(d.profile.name,'')
 assert.equal(d.profile.facts.length,0)
 assert.equal(d.jobs.length,0)
 const t=Date.now()
 const candidate=app.jobSchema.parse({id:'post-1',company:'示例公司',city:'广州',role:'质量实习',type:'实习',track:'质量检测',source:'企业官网',url:'https://example.org/verify',days:5,months:4,degree:'本科',major:'匹配',unit:'天',pay:[150,180],summary:'质量资料整理。',requires:'核查原始记录。',state:'在列',checked:t,health:'已核对',first:t,skills:['Excel']})
 d.jobs.push(candidate)
 assert.deepEqual(app.budget(d.profile,candidate).income,[3000,3600])
 assert.equal(app.evaluate({...candidate,state:'下线'},d,t).l,3)
 assert.equal(app.evaluate({...candidate,flags:['纯销售']},d,t).l,3)
 assert.equal(app.evaluate({...candidate,years:2},d,t).l,3)
 assert.equal(app.known(d,'Excel'),false)
 assert.equal(app.evaluate(candidate,d,t).l,2)
 d.profile.facts.push({title:'Excel',text:'整理课程数据。',level:'独立完成',include:true})
 assert.equal(app.known(d,'Excel'),true)
 const forged=new Request('https://example.org/desk/data',{headers:{'oai-authenticated-user-id':'spoof','oai-authenticated-user-email':'test@example.org'}})
 await assert.rejects(app.owner(forged,{DESK_OWNER:'test@example.org'}))
 assert.throws(()=>app.sameOrigin(new Request('https://example.org/desk/action',{headers:{origin:'https://elsewhere.example.org','x-folio-action':'desk'}})))
 await assert.rejects(app.createBatch({},d,[]))
 assert.equal(d.batches.length,0)
 const local=Date.parse("2027-01-01T00:00:00Z");
 assert.equal(app.windowOf(local-1,app.cities).kind,'晚报');
 assert.equal(app.windowOf(local,app.cities).kind,'晨报');
 assert.equal(app.windowOf(local+43200000,app.cities).kind,'晚报');
 assert.notEqual(app.windowOf(local,['上海']).key,app.windowOf(local,app.cities).key);
 const link='https://www.zhaopin.com/jobdetail/CC12345678901.htm';
 for(const b of app.platforms)assert.equal(new Set(app.cities.map(c=>app.findLink(b,c,"实验岗位"))).size,4);
 assert(!app.marketAllowed(link+'?token=a'));
 assert(!app.marketAllowed(link.replace('.com/','.com.evil.net/')));
 assert.equal(app.safeDetail('分享 '+link+'?token=a'),link);
 const text='生物检测实习生招聘_测试生命科技公司招聘 - 智联招聘 举报 160-200元/天 上海 浦东新区 本科 实习 4个月 5天/周 立即投递 职位描述 生物科学本科在读，负责实验记录与资料核对，餐补600元/月（充值到餐卡），提供住宿。';
 const ad=app.parseOpening(text,link,'上海');
 const related=app.parseOpening(text.replace("生物科学本科在读","生物工程、生物技术等相关专业在校生，偶尔周六到岗"),link,"上海");
 assert.equal(related.major,"相近");
 assert(related.questions.some(q=>q.includes("周末")));
 const mismatch=app.parseOpening(text.replace("生物科学本科在读","仅限2036届生物科学本科在读"),link,"上海");
 assert.deepEqual(mismatch.cohorts,["2036"]);
 assert.equal(app.evaluate(mismatch,d,t).l,3);
 assert.equal(ad.days,5);
 assert.equal(ad.months,4);
 assert.deepEqual(ad.pay,[160,200]);
 assert.equal(ad.mealCredit,600);
 const budget=app.budget(d.profile,ad);
 assert.equal(budget.income[0],160*budget.n);
 assert.equal(budget.costs.food[1],Math.max(0,d.profile.costs['上海'].food[1]-600));
 assert.equal(app.parseOpening('安全验证 '+text,link),undefined);
 assert.equal(app.parseOpening(text,link,'赣州'),undefined);
 const shared={role:'QA 实习生',company:'演示制药有限公司',city:'深圳',url:'https://www.zhipin.com/job_detail/a987654321a.html?securityId=ignored',pay:'140-160元/天'};
 const parsed=app.parseList('JOBDESK/2\n'+JSON.stringify([shared,shared,{...shared,url:'http://example.org'}]));
 assert.equal(parsed.length,1);assert(!parsed[0].url.includes('?'));assert.deepEqual(parsed[0].pay,[140,160]);
 const blank=app.initial();
 let hits=0,protectedCalls=0;
 const fetchPage=async (url)=>{
   hits++;
   if(url.includes('zhipin.com')){protectedCalls++;return '请稍候 - BOSS直聘'}
   if(url===app.publicBoards('上海',0)[0].url)return text;
   throw Error("Offline")
 };
 const run=await app.discover(blank,0,fetchPage);
 assert.equal(protectedCalls,1);assert.equal(run.added,1);
 assert.equal(run.channels.filter(x=>x.name==='BOSS直聘'&&x.status==='需打开').length,4);
 assert(!app.openingDue(blank.runs,Date.now(),blank.profile.cities));
 const before=hits;
 assert.equal(run,await app.discover(blank,0,fetchPage));
 assert.equal(hits,before);
 assert.equal(blank.jobs.length,1);
 const handset=app.initial();
 const mobile=await app.discover(handset,0,fetchPage,true,true);
 assert.equal(mobile.source,"手机后台更新");
 const jobsFetched=hits;
 assert.equal(mobile,await app.discover(handset,0,fetchPage,true));
 assert.equal(hits,jobsFetched);
 console.log('OK. Public catalogs, share preview, city scope, duplicate windows, card credit and access challenges.');
 console.log('OK. Empty profile, pay, filters, experience levels, owner gate, origins and batch safety.')
} catch(e) {console.error(e.name,e.message);process.exitCode=1}
