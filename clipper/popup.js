const el=sel=>document.querySelector(sel);
const scan=el('#scan'),statusLine=el('#status'),main=el('main'),copy=el('#copy');
let jobs=[];
const selection=()=>jobs.filter((_,i)=>main.querySelectorAll('input')[i]?.checked);
function update(){
 const chosen=selection();copy.disabled=!chosen.length;copy.textContent='复制已选 '+chosen.length+' 条';
 el('footer').hidden=el('#tools').hidden=!jobs.length
}
function view(){
 main.replaceChildren();
 for(const j of jobs){
    const label=document.createElement('label'),input=document.createElement('input'),box=document.createElement('div');
    input.type='checkbox';input.checked=false;input.addEventListener('change',update);
    const title=document.createElement('strong'),sub=document.createElement('small');
    title.textContent=j.city+' · '+j.role;sub.textContent=j.company+' · '+(j.pay||'薪资待核实');
    box.append(title,sub);label.append(input,box);main.append(label)
 }
 update()
}
scan.onclick=async()=>{
 scan.disabled=true;
 try{
   const [tab]=await chrome.tabs.query({active:true,currentWindow:true});
   if(!tab?.url||!/^https:\/\/(?:(?:www\.)?zhaopin\.com|(?:we|jobs|companyadc)\.51job\.com|(?:www|m)\.zhipin\.com)\//.test(tab.url))throw Error();
   const [{result}]=await chrome.scripting.executeScript({target:{tabId:tab.id},func:readPage});
   jobs=result.jobs||[];
   statusLine.textContent=result.error||(jobs.length?'已识别 '+jobs.length+' 条。只选择需要带回岗位库的职位。':'未识别到完整的四城职位卡。请复制具体职位链接或文字。')
 }catch{
   jobs=[];statusLine.textContent='请在受支持的招聘结果页使用。原页面未做改动。'
 }finally{view();scan.disabled=false}
};
el('#all').onclick=()=>{main.querySelectorAll('input').forEach(c=>c.checked=true);update()};
el('#none').onclick=()=>{main.querySelectorAll('input').forEach(c=>c.checked=false);update()};
copy.onclick=async()=>{
 const data=selection();if(!data.length)return;
 try{await navigator.clipboard.writeText('JOBDESK/2\n'+JSON.stringify(data));el('#next').textContent='已复制。打开求职网页的「岗位库 → ＋」，粘贴后核对并收录。'}
 catch{el('#next').textContent='复制失败。请检查浏览器剪贴板权限后重试。'}
};
