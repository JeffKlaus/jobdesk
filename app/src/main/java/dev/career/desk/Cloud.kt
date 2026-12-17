package dev.career.desk

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import java.net.URI

/** No tokens are packaged. Browser sign-in cookies are owned by WebView.
 * A transient message port is transferred ONLY to the selected HTTPS origin.
 * Login pages, job sites, frames and third-party links never get this port.
 */
internal fun siteOrigin(candidate:String):String {
    val v=URI(candidate.trim())
    val h=v.host?.lowercase().orEmpty()
    require(v.scheme=="https" && v.rawUserInfo==null && v.port in setOf(-1,443) &&
        h.matches(Regex("([a-z0-9-]+\\.)+chatgpt\\.site")) && v.query==null && v.fragment==null &&
        v.path in listOf("","/")) { "请输入完整的私人站点 HTTPS 地址" }
    return "https://"+h
}

internal class CloudError(val code:Int,msg:String): Exception(msg)
internal class MobilePort(
    context: Context,
    val origin:String,
    val ready: (MobilePort)->Unit,
    val problem: (String)->Unit
) {
    val web=WebView(context)
    private val inbox=mutableMapOf<String,CompletableDeferred<Obj>>()
    private var port:WebMessagePort?=null
    private var disposed=false
    private val target=Uri.parse(origin)
    private fun accepted(u:Uri) = u.scheme=="https" && u.host==target.host && u.userInfo==null && u.port in listOf(-1,443)
    private fun validLogin(u:Uri):Boolean {
        val h=u.host?.lowercase().orEmpty()
        return u.scheme=="https" && u.port in listOf(-1,443) && u.userInfo==null &&
            (accepted(u) || h=="chatgpt.com" || h.endsWith(".chatgpt.com") || h=="openai.com" ||
                h.endsWith(".openai.com") || h in listOf("accounts.google.com","appleid.apple.com","login.live.com","login.microsoftonline.com","auth0.openai.com"))
    }
    var connected=false
        private set

    @SuppressLint("SetJavaScriptEnabled")
    fun start(login:Boolean) {
        web.settings.apply {
            javaScriptEnabled=true
            domStorageEnabled=true
            allowFileAccess=false
            allowContentAccess=false
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically=false
            mediaPlaybackRequiresUserGesture=true
            setSupportMultipleWindows(false)
            cacheMode=WebSettings.LOAD_NO_CACHE
            safeBrowsingEnabled=true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(view:WebView, request:WebResourceRequest):Boolean {
                if(!request.isForMainFrame) return false
                return if(login) !validLogin(request.url) else !accepted(request.url)
            }
            override fun onPageStarted(view:WebView,url:String,icon:Bitmap?) {
                drop()
            }
            override fun onPageFinished(view:WebView,url:String) {
                if(disposed || view.url!=url) return
                val u=Uri.parse(url)
                if(!accepted(u) || u.path!="/desk/mobile") {
                    if(accepted(u) && u.path=="/") view.loadUrl("$origin/desk/mobile")
                    else if(!login) problem("登录已过期，可在「我的」重新连接")
                    return
                }
                if(port!=null) return
                val ports=view.createWebMessageChannel()
                val client=ports[0]
                port=client
                client.setWebMessageCallback(object:WebMessagePort.WebMessageCallback(){
                    override fun onMessage(channel:WebMessagePort,message:WebMessage) {
                        if(channel!==port || disposed) return
                        val response=runCatching { Obj(message.data?:"") }.getOrNull()?:return
                        if(response.s("kind")=="ready" && !connected) {
                            connected=true
                            ready(this@MobilePort)
                        } else inbox.remove(response.s("token"))?.complete(response)
                    }
                }, Handler(Looper.getMainLooper()))
                view.postWebMessage(WebMessage("career-desk-v1",arrayOf(ports[1])),target)
                view.postDelayed({ if(!disposed && !connected && port===client) problem("未能验证登录状态，请重新登录或导入私人备份") },5500)
            }
            override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError){
                if(request.isForMainFrame && !disposed) problem("私人空间暂时无法连接，请检查网络后重试")
            }
            override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,errorResponse:WebResourceResponse) {
                if(request.isForMainFrame && !disposed) problem(if(errorResponse.statusCode in listOf(401,403))"请使用站点所有者账号登录" else "站点暂时没有响应")
            }
        }
        val path=if(login) "/signin-with-chatgpt?return_to=%2Fdesk%2Fmobile" else "/desk/mobile"
        web.loadUrl(origin+path)
    }

    suspend fun exchange(operation:String,rev:Int=0,args:Obj=Obj()): Obj {
        val channel=port
        if(!connected || channel==null || disposed) throw CloudError(0,"请先登录私人空间")
        val key=id()
        val task=CompletableDeferred<Obj>()
        inbox[key]=task
        return try {
            val req=obj("token" to key,"operation" to operation,"rev" to rev,"args" to args)
            channel.postMessage(WebMessage(req.toString()))
            val res=withTimeout(55000L) { task.await() }
            if(res.i("status") !in 200..299) throw CloudError(res.i("status"),res.o("value").s("error","同步失败，请重试"))
            res.o("value")
        }finally{inbox.remove(key)}
    }
    private fun drop(){
        connected=false
        val active=port;port=null;runCatching { active?.close() }
        inbox.values.toList().forEach { it.completeExceptionally(CloudError(0,"登录会话已断开")) };inbox.clear()
    }
    fun close(){
        if(disposed)return
        disposed=true
        drop()
        web.stopLoading()
        web.removeAllViews()
        web.destroy()
    }
}
