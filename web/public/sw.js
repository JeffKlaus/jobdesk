// No cached personal responses, documents or signed-in HTML on shared devices.
const NAME='jobs-public-4';
const listed=['/offline.html','/favicon.svg','/icon-192.png','/icon-512.png','/icon-mask-512.png','/icon-180.png','/manifest.webmanifest'];
self.addEventListener('install',event=>event.waitUntil(caches.open(NAME).then(x=>x.addAll(listed)).then(()=>self.skipWaiting())));
self.addEventListener('activate',event=>event.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>(k.startsWith('folio-public-')||k.startsWith('jobs-public-'))&&k!==NAME).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
self.addEventListener('fetch',event=>{
 const r=event.request,u=new URL(r.url);
 if(r.method!=='GET'||u.origin!==location.origin)return;
 if(r.mode==='navigate'&&u.pathname==='/')event.respondWith(fetch(r).catch(()=>caches.match('/offline.html')));
 else if(listed.includes(u.pathname))event.respondWith(caches.match(r).then(hit=>hit||fetch(r)))
});
