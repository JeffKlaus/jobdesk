"use strict";
// The host serves a single downsampled image from memory. There is no account bridge.
window.ocrState = {status:"loading",progress:0};
(async () => {
  let worker;
  try {
    const img = new Image();
    img.src = new URL("selected.jpg",location.href).href;
    await img.decode();
    const canvas=document.querySelector("canvas");
    const scale=Math.min(2400/Math.max(img.width,img.height),Math.max(1,1250/img.width));
    canvas.width=Math.max(1,Math.round(img.width*scale));
    canvas.height=Math.max(1,Math.round(img.height*scale));
    const ctx=canvas.getContext("2d",{willReadFrequently:true});
    ctx.fillStyle="#fff";ctx.fillRect(0,0,canvas.width,canvas.height);
    ctx.drawImage(img,0,0,canvas.width,canvas.height);
    const base = location.origin + "/assets/ocr";
    worker=await Tesseract.createWorker("chi_sim",1,{
      workerPath:base+"/worker.min.js",corePath:base+"/tesseract-core-lstm.wasm.js",
      langPath:base,cacheMethod:"none",workerBlobURL:false,gzip:false,
      logger: m=>{
        if(m.status==="recognizing text")window.ocrState={status:"reading",progress:Math.floor(100*m.progress)};
      }
    });
    const result=await worker.recognize(canvas);
    const clean=result.data.text.replace(/([一-龥]) (?=[一-龥])/g,"$1").trim().slice(0,2400);
    window.ocrState={status:clean?"done":"empty",text:clean};
    canvas.width=0;
  } catch(_e) { window.ocrState={status:"error"}; }
  finally {if(worker)await worker.terminate()}
})();
