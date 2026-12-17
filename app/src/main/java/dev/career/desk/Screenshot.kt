package dev.career.desk

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

private const val OCR_ORIGIN="https://appassets.androidplatform.net/assets/ocr/"
private val resources=setOf("index.html","read.js","tesseract.min.js","worker.min.js","tesseract-core-lstm.wasm.js","chi_sim.traineddata")
private suspend fun readPhoto(context:Context,uri:Uri)=withContext(Dispatchers.IO){
    val resolver=context.contentResolver
    require(uri.scheme=="content" && resolver.getType(uri)?.startsWith("image/")==true){"请选择一张聊天截图"}
    val info=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,info) }
    require(info.outHeight in 30..15000 && info.outWidth in 30..15000 &&
        info.outHeight.toLong()*info.outWidth<=30_000_000L) { "请先把截图裁到本次对话范围" }
    var sample=1
    while((info.outHeight.toLong()*info.outWidth/(sample*sample))>3_100_000L || maxOf(info.outWidth,info.outHeight)/sample>3400)sample*=2
    val options=BitmapFactory.Options().apply{inSampleSize=sample}
    val image=resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }?:error("无法读取图片")
    try{
        ByteArrayOutputStream().use {
            check(image.compress(android.graphics.Bitmap.CompressFormat.JPEG,96,it))
            it.toByteArray()
        }
    }finally { image.recycle() }
}

private class OcrFiles(private val ctx:Context,private val jpeg:ByteArray):WebViewClient(){
    private fun reject()=WebResourceResponse("text/plain","UTF-8",403,"Forbidden",mapOf("Cache-Control" to "no-store"),ByteArrayInputStream(byteArrayOf()))
    override fun shouldOverrideUrlLoading(view:WebView,r:WebResourceRequest)=true
    override fun shouldInterceptRequest(view:WebView,r:WebResourceRequest):WebResourceResponse {
        val raw=r.url.toString()
        if(!raw.startsWith(OCR_ORIGIN)||r.method!="GET")return reject()
        val name=raw.removePrefix(OCR_ORIGIN)
        val type=when{
            name=="selected.jpg" -> "image/jpeg"
            name !in resources -> return reject()
            name.endsWith(".html")->"text/html"
            name.endsWith(".js")->"application/javascript"
            else->"application/octet-stream"
        }
        val data=if(name=="selected.jpg")ByteArrayInputStream(jpeg) else ctx.assets.open("ocr/$name")
        return WebResourceResponse(type,if(type=="text/html"||type=="application/javascript")"UTF-8" else null,
            200,"OK", mapOf("Cache-Control" to "no-store","X-Content-Type-Options" to "nosniff","Referrer-Policy" to "no-referrer"),data)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable private fun ReadImage(image:ByteArray,onProgress:(String)->Unit,onDone:(String,String)->Unit) {
    val context=LocalContext.current
    val current by rememberUpdatedState(onDone)
    val onStatus by rememberUpdatedState(onProgress)
    val view=remember(image) {
        runCatching {
            WebView(context).apply{
                settings.javaScriptEnabled=true
                settings.allowContentAccess=false
                settings.allowFileAccess=false
                settings.domStorageEnabled=false
                settings.cacheMode=WebSettings.LOAD_NO_CACHE
                settings.javaScriptCanOpenWindowsAutomatically=false
                settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setBackgroundColor(0)
                importantForAccessibility=android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                webViewClient=OcrFiles(context.applicationContext,image)
                loadUrl(OCR_ORIGIN+"index.html")
            }
        }.getOrNull()
    }
    if(view==null){
        LaunchedEffect(Unit){current("","系统网页组件不可用，请手动粘贴消息")}
        return
    }
    AndroidView(factory={view},modifier=Modifier.size(1.dp))
    var disposed by remember(image) {mutableStateOf(false)}
    DisposableEffect(view){
        onDispose{disposed=true;view.stopLoading();view.destroy();image.fill(0)}
    }
    LaunchedEffect(view){
        var finished=false
        repeat(300){
            delay(250)
            if(finished||disposed)return@LaunchedEffect
            view.evaluateJavascript("window.ocrState || null"){ json->
                if(!disposed&&!finished){
                    val state=runCatching{Obj(json)}.getOrNull()
                    when(state?.s("status")){
                        "reading"->onStatus("正在识别 "+state.i("progress")+"%")
                        "done"->{finished=true;current(state.s("text").take(2400),"请核对姓名、日期与时间")}
                        "empty"->{finished=true;current("","未识别出文字，请裁剪聊天区域重试")}
                        "error"->{finished=true;current("","识别未完成，请重试或粘贴消息")}
                    }
                }
            }
        }
        if(!finished&&!disposed)current("","读取超时，请裁剪后重试")
    }
}

@Composable internal fun ScreenshotReader(hasDraft:Boolean,onText:(String)->Unit){
    val w=W
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var image by remember {mutableStateOf<ByteArray?>(null)}
    var task by remember {mutableStateOf<kotlinx.coroutines.Job?>(null)}
    var status by remember {mutableStateOf("")}
    var proposed by remember {mutableStateOf("")}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){uri->
        if(uri!=null){
            task=scope.launch{
                status="正在读取截图"
                try {image=readPhoto(context,uri);status="载入本机中文字库"}
                catch(e:CancellationException){throw e}
                catch(e:Exception){status="";w.tip(if(e is IllegalArgumentException)e.message?:"无法读取图片" else "请裁剪图片后重试")}
            }
        }
    }
    if(status.isEmpty()){
        Link("从聊天截图提取文字",true){
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }else{
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            CircularProgressIndicator(modifier=Modifier.size(17.dp),strokeWidth=2.dp,color=C.blue)
            H(9);T(status,14,C.gray,modifier=Modifier.weight(1f))
            Link("取消"){task?.cancel();image=null;status=""}
        }
    }
    image?.let{jpeg->
        ReadImage(jpeg,{status=it}){result,note->
            status="";image=null
            if(result.isNotBlank()){if(hasDraft) proposed=result else onText(result)}
            w.tip(note)
        }
    }
    if(proposed.isNotBlank())Prompt("替换当前消息？","识别到的文字将替换编辑框里的内容，原始截图不会上传。","替换",negative="保留原文",dismiss={proposed=""}){
        onText(proposed);proposed=""
    }
}
