// Serve this document only after verifying the owner of the current session.
// It receives a single origin-bound Android WebMessagePort, never an API key.
export function bridgePage(): Response {
  const nonce=crypto.randomUUID().replace(/-/g,'')
  const body=String.raw`<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
  <title>正在连接</title><body><p>正在与手机建立连接…</p>
  <script nonce="${nonce}">
  (() => {
    if (window.top!==window.self || window.opener) return;
    let paired=false;
    window.addEventListener('message', e=>{
      if(paired || e.data!=='career-desk-v1' || e.ports.length!==1) return;
      if(e.origin && e.origin!=='null' && e.origin!==location.origin) return;
      if(e.source && e.source!==window) return;
      paired=true;
      const port=e.ports[0];
      const ops=new Set(['profile','import','request','closeRequest','learn','batch','cancel','check','reply','queue','stage','star','hide','note','date','handled','follow','sourceSeen','signature','discover','readDetail']);
      port.onmessage=async ev=>{
        let token='';
        try {
          const req=JSON.parse(ev.data);
          const {operation,rev,args}=req;token=req.token;
          if(!/^[0-9a-f-]{36}$/.test(token))return;
          let path='',init={cache:'no-store',redirect:'error',credentials:'same-origin'};
          if(['data','revision','photo'].includes(operation)){path=operation}
          else if(operation==='action' && args && ops.has(args.op)) {
            path='action';
            init.method='POST';
            init.body=JSON.stringify(args);
            init.headers={'Content-Type':'application/json'};
          } else if(operation==='pdf' && /^[\w-]{2,80}$/.test(args.id) && args.content.length<=2450000) {
            path='pdf?id='+encodeURIComponent(args.id);
            init.method='POST';
            init.body=Uint8Array.from(atob(args.content),c=>c.charCodeAt(0));
            init.headers={'Content-Type':'application/pdf'};
          } else throw Error();
          if(init.method==='POST'){
            init.headers['x-folio-action']='desk';init.headers['x-folio-version']=String(rev);
          }
          const response=await fetch('/desk/'+path,init);
          let value;
          if(operation==='photo'&& response.ok) {
            const v=new Uint8Array(await response.arrayBuffer());
            if(v.length>300000)throw Error();
            let s='';for(let i=0;i<v.length;i+=8192) s+=String.fromCharCode(...v.slice(i,i+8192));
            value={content:btoa(s)}
          } else value=await response.json();
          port.postMessage(JSON.stringify({token,status:response.status,value}));
        }catch{
          port.postMessage(JSON.stringify({token,status:503,value:{error:'同步中断，请刷新后核对'}}))
        }
      };
      port.start();
      port.postMessage(JSON.stringify({kind:'ready'}))
    })
  })()
  </script></body></html>`;
  return new Response(body,{headers:{
    'Content-Type':'text/html; charset=utf-8',
    'Cache-Control':'private, no-store, max-age=0',
    'Referrer-Policy':'no-referrer',
    'Cross-Origin-Resource-Policy':'same-origin',
    'Content-Security-Policy':"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'; connect-src 'self'; script-src 'nonce-"+nonce+"'",
    'X-Frame-Options':'DENY','X-Content-Type-Options':'nosniff'
  }})
}
