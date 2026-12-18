// Standalone activeTab action. No background worker, network, storage, login or navigation.
function readPage(){
 const domain=location.hostname;
 const rules=[
  [/^(?:www\.)?zhaopin\.com$/,/^https:\/\/www\.zhaopin\.com\/jobdetail\/CC[A-Za-z0-9]{8,52}\.htm$/],
  [/^(?:we|jobs|companyadc)\.51job\.com$/,/^https:\/\/jobs\.51job\.com\/[a-z0-9-]{1,48}\/[0-9]{6,12}\.html$/],
  [/^(?:www|m)\.zhipin\.com$/,/^https:\/\/www\.zhipin\.com\/job_detail\/[A-Za-z0-9_~-]{10,70}\.html$/]
 ];
 const index=rules.findIndex(([host])=>host.test(domain));
 if(index===-1||location.protocol!=='https:')return {error:'请切换到支持的招聘网站，再点读取本页。'};
 if(!/^\/(jobs(?:\/|$)|job_detail\/|jobdetail\/|zhaopin\/|companydetail\/|pc\/search|web\/geek\/job(?:\/|$)|companyads\/|[a-z0-9-]+\/\d{6,12}\.html$)/.test(location.pathname))return {error:'请先在平台上搜索职位。此工具不会读取消息、简历或账号页。'};
 if(/验证您的身份|请完成验证|安全验证|请稍候|验证访问|登录注册/.test(document.title))return {error:'页面要求验证或登录，已停止读取。'};
 const jobs=[],seen=new Set();
 const visible=e=>e&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden'&&getComputedStyle(e).opacity!=='0'&&!e.closest('[hidden],[aria-hidden=true]');
 const clean=(s,max)=>String(s||'').replace(/[\s\u00a0]+/g,' ').trim().slice(0,max);
 const cardSelector='.job-card-wrapper,.job-card-box,.job-card-body,.job-list-item,.job-card,.joblist-box__iteminfo,.joblist-box__item,.job_item,.joblist-item,.j_joblist,.joblist-item-box,.joblistItem,.job-item,.job-list-box>li,.joblist>li,.job-detail-header,.job-banner,.job-detail-title,.job-detail,.jl-list,.jlist-item,[data-jobid]';
 function get(el,sels,max){
   for(const sel of sels.split(',')){
      const sub=el.querySelector(sel);
      if(visible(sub)&&sub.innerText.trim())return clean(sub.innerText,max)
   }
   return ''
 }
 function add(card,link,isDetail=false){
   let url;
   try{const pos=new URL(link,location.href);if(pos.username||pos.password||pos.port)return;
       url=(pos.origin+pos.pathname).replace('https://m.zhipin.com/','https://www.zhipin.com/')}catch{return}
   if(!visible(card)||!rules[index][1].test(url)||seen.has(url)||jobs.length>=60)return;
   if(card.closest('aside,.recommend-list,.recommend-job-list,.similar-job-list,.job-recommend,.sidebar,.similar,.chat,.chat-container'))return;
   const role=get(card,'.job-name,.job-card__name,.jobinfo__name,.job-title,.jname,.joblist-item-job-name,.jobinfo__name-text,.jobname,.jobName,.name h1,h1,.t:first-child,.job-title-text',82)
     ||(isDetail?'':clean(card.querySelector('a[href*="jobdetail/"],a[href*="/job_detail/"],a[href*="jobs.51job.com"]')?.innerText,82));
   const company=get(card,'.company-name,.companyinfo__name,.job-card__company-name,.companyinfo__name-text,.job-card__company,.cname,.companyName,.company-title,.company-name-text,.companyname,.cname a,.company-text a,.info-company .name,.company .name,.company-info a,.com-name,.companyinfo__content a,.job-card__company a,.company-link-wrapper>a,a[href*="companydetail/"],a[href*="/gongsi/"],a[href*="jobs.51job.com/all/co"]',72);
   let area=get(card,'.job-area,.job-area-wrapper,.jobinfo__city,.jobinfo__location,.job-card__city,.job-card__location,.area,.city,.joblist-item-job-area,.workarea,.job-city,.txt,.job-info__address,.job-address,.jobinfo__other-info,.info-primary p',65);
   if(!area)area=(card.innerText||'').split('\n').filter(s=>s.trim()!==role&&s.trim()!==company&&!/有限公司|研究院|研究所|专业|招聘/.test(s)).slice(0,10).join('|');
   const city=area.match(/上海|赣州|广州|深圳/)?.[0];
   if(!role||!company||!city||role===company||role.length>82||company.length>72||/已下线|已过期|停止招聘|职位已关闭/.test(card.innerText))return;
   const salary=get(card,'.salary,.job-card__salary,.jobinfo__salary,.job-sal,.sal,.job-salary,.salary-text,.job_salary,.job_money,.salary-info',55);
   // Ignore icon fonts, obfuscated values and non-numeric text. Never reconstruct them.
   const pay=/^[\d\s.,\-~～至万千kK元薪天月·/／×+]{2,48}$/.test(salary)&&/\d/.test(salary)?salary:'';
   seen.add(url);jobs.push({role,company,city,pay,url});
 }
 const here=location.origin+location.pathname;
 if(rules[index][1].test(here)){
   const hero=document.querySelector('.job-banner,.job-detail-header,.job-detail-title,.job-detail,.job-info');
   if(hero)add(hero,here,true)
 }else{
   for(const a of [...document.querySelectorAll('a[href]')].slice(0,900)){
     const card=a.closest('.job-card-wrapper,.joblist-box__iteminfo,.job-list-box>li,.joblist-item,.job-card')||a.closest(cardSelector);
     if(card&&visible(a))add(card,a.href)
   }
 }
 return {jobs}
}
