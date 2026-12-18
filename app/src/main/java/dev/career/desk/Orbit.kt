package dev.career.desk

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.*
import kotlin.math.*

// Hold decoded views across tab changes. Decoding has no dependency on the animation clock.
@Composable internal fun rememberCityViews():Map<Int,Bitmap>{
    val resources=LocalContext.current.resources
    val bank=remember(resources){mutableStateMapOf<Int,Bitmap>()}
    LaunchedEffect(resources){
        val ids=intArrayOf(R.drawable.city_sh,R.drawable.city_gz,R.drawable.city_can,R.drawable.city_sz)
        val half=Runtime.getRuntime().maxMemory()<170L*1024*1024
        // Publish the set in one frame. A cold start must never look like cities are missing.
        val ready=ids.indices.chunked(2).flatMap { pair ->
            pair.map { i -> async(Dispatchers.IO){
                val img=BitmapFactory.decodeResource(resources,ids[i],BitmapFactory.Options().apply {
                    inScaled=false; inSampleSize=if(half)2 else 1
                })
                img.prepareToDraw()
                i to img
            }}.awaitAll()
        }
        bank.putAll(ready.toMap())
    }
    return bank
}

internal data class OrbitView(val id:Int,val x:Float,val y:Float,val w:Float,val depth:Float,val alpha:Float,val yaw:Float)
internal fun orbitViews(phase:Float,overview:Float,touched:Int = -1):List<OrbitView>{
    val mix=overview.coerceIn(0f,1f)
    return List(4){i->
        val angle=(i-phase)*PI.toFloat()*.5f
        val c=cos(angle);val s=sin(angle);val d=.5f+.5f*c
        val scale=.30f+.086f*d+.348f*max(0f,c).pow(2.7f)
        val w=scale+mix*(.33f+.208f*d-scale)
        val arc=abs(s)*(.313f+.055f*c+mix*(.072f-.122f*c))
        val edge=.486f-.461f*w
        val blend=max(0f,.022f-abs(arc-edge))
        val x=.5f+sign(s)*(min(arc,edge)-blend*blend/.088f)
        val low=.165f+.12f*d+.113f*d*d
        val y=low+mix*(.183f+.231f*d-low)
        val light=.42f+.58f*d+.08f*mix*(1f-d)
        val reveal=((c+1f)/.63f).coerceIn(0f,1f)
        val a=light*((1f-mix)*reveal*reveal*(3f-2f*reveal)+mix)
        val held=touched==i
        OrbitView(i,x,y+(if(held).003f else 0f),w*(if(held).987f else 1f),c,a,s*4)
    }.sortedBy {it.depth}
}
internal fun orbitDestination(current:Float,index:Int):Float{
    val target=if(index==0).5f else index-1f
    return target+round((current-target)/4f)*4
}
internal fun orbitHit(phase:Float,mix:Float,point:Offset,width:Float):Int{
    if(width<=0)return -1
    return orbitViews(phase,mix).lastOrNull {
        val dx=abs(point.x/width-it.x)/it.w
        val dy=(it.y-point.y/width)/it.w
        it.alpha>.2f && dx<.465f && dy>-.102f && dy<.54f-.55f*dx
    }?.id?:-1
}
private class WheelPainter{
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val plus=PorterDuffXfermode(PorterDuff.Mode.ADD)
    val fade=Paint().apply{xfermode=PorterDuffXfermode(PorterDuff.Mode.DST_IN)}
    val rect=Rect()
    val bounds=RectF()
    var oldH=-1f
    private fun tile(canvas:android.graphics.Canvas,map:Bitmap,k:Int,alpha:Float){
        val width=map.width
        val size=if(k==0)width else width/2
        val x=if(k>0)width/2 else 0
        val y=if(k==0)0 else (abs(k)+1)*width*15/32
        rect.set(x,y,x+size,y+size*15/16)
        paint.alpha=(alpha*255).roundToInt().coerceIn(0,255)
        canvas.drawBitmap(map,rect,bounds,paint)
    }
    fun draw(canvas:android.graphics.Canvas,bank:Map<Int,Bitmap>,items:List<OrbitView>,width:Float,h:Float){
        if(width<=0 || h<=0)return
        for(v in items){
            if(v.alpha<.002f)continue
            val img=bank[v.id]?:continue
            val x=(v.x-.5f*v.w)*width
            val y=(v.y-.625f*v.w)*width
            val w=width*v.w
            bounds.set(x,y,x+w,y+w*.9375f)
            val lo=floor(v.yaw).toInt()
            val t=v.yaw-lo
            if(t<.016f||t>.984f){
                tile(canvas,img,v.yaw.roundToInt(),v.alpha)
            }else{
                // Interpolate the two physical camera views in premultiplied alpha.
                val count=canvas.saveLayer(bounds,null)
                tile(canvas,img,lo,v.alpha*(1f-t))
                paint.xfermode=plus
                tile(canvas,img,lo+1,v.alpha*t)
                paint.xfermode=null
                canvas.restoreToCount(count)
            }
        }
        if(oldH!=h){
            oldH=h
            fade.shader=LinearGradient(0f,width*.467f,0f,h*.99f,
                intArrayOf(0xff000000.toInt(),0x33000000,0x00000000),floatArrayOf(0f,.75f,1f),Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f,0f,width,h,fade)
    }
}

@Composable internal fun BoxScope.CityOrbit(index:Int,reduced:Boolean,bank:Map<Int,Bitmap>,pick:(Int)->Unit){
    val painter=remember {WheelPainter()}
    val ready=bank.size==4
    val reveal by animateFloatAsState(if(ready)1f else 0f,if(reduced)snap() else tween(274,easing=FastOutSlowInEasing),label="city artwork")
    val phase=remember{Animatable(if(index==0).5f else index-1f)}
    var drag by remember {mutableFloatStateOf(Float.NaN)}
    var held by remember {mutableIntStateOf(-1)}
    var dragActive by remember {mutableStateOf(false)}
    var release by remember {mutableIntStateOf(0)}
    var momentum by remember {mutableFloatStateOf(0f)}
    val ix by rememberUpdatedState(index)
    val select by rememberUpdatedState(pick)
    val mix by animateFloatAsState(if(index==0&&!dragActive)1f else 0f,
        if(reduced)snap() else spring(.91f,223f),label="city overview")
    fun visual()=if(drag.isNaN())phase.value else drag
    LaunchedEffect(index,release,reduced){
        val target=orbitDestination(visual(),index)
        val v=if(!drag.isNaN())momentum else phase.velocity
        if(!drag.isNaN()){phase.snapTo(drag);drag=Float.NaN}
        if(reduced)phase.snapTo(target) else phase.animateTo(target,spring(.91f,225f,.0008f),v)
    }
    Canvas(Modifier.matchParentSize().graphicsLayer{
        compositingStrategy=CompositingStrategy.Offscreen
        alpha=reveal;translationY=(1f-reveal)*size.height*.032f
    }
        .semantics {if(ready)contentDescription=if(index==0)"四城合景" else cities[index-1]+"城市景观"}
        .pointerInput(Unit){
          awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false)
            val width=size.width.toFloat()
            val origin=visual()
            val hit=orbitHit(origin,mix,down.position,width)
            held=hit
            var lastX=down.position.x;var lastTime=down.uptimeMillis
            var fling=0f;var moved=false
            try{
              while(true){
                val event=awaitPointerEvent()
                val p=event.changes.firstOrNull{it.id==down.id}?:break
                val delta=p.position-down.position
                if(p.isConsumed || event.changes.count{it.pressed}>1)break
                if(!moved){
                   if(abs(delta.y)>viewConfiguration.touchSlop && abs(delta.y)>=abs(delta.x))break
                   if(abs(delta.x)>viewConfiguration.touchSlop && abs(delta.x)>abs(delta.y)*1.15f){
                       moved=true;dragActive=true;held=-1
                   }
                }
                if(!p.pressed){
                   if(moved){
                       val speed=if(p.uptimeMillis-lastTime>92L)0f else fling.coerceIn(-4.5f,4.5f)
                       var dest=(visual()+speed*.101f).roundToInt()
                       val distance=visual()-origin
                       if(ix!=0 && abs(distance)>.23f && dest==origin.roundToInt())dest+=sign(distance).toInt()
                       momentum=speed;select(((dest%4+4)%4)+1)
                       p.consume()
                   }else if(hit>=0 && delta.getDistance()<viewConfiguration.touchSlop*1.3f && hit==orbitHit(visual(),mix,p.position,width)){
                       select(hit+1);p.consume()
                   }
                   break
                }
                if(moved){
                    val extent=width*.48f
                    val dt=p.uptimeMillis-lastTime
                    if(dt>1){
                        fling=.56f*fling+.44f*(lastX-p.position.x)/extent*1000f/dt
                        lastX=p.position.x;lastTime=p.uptimeMillis
                    }
                    p.consume();drag=origin-delta.x/extent
                }
              }
            }finally{
                held=-1
                if(moved){dragActive=false;release++}
            }
          }
        }) {
        painter.draw(drawContext.canvas.nativeCanvas,bank,orbitViews(visual(),mix,held),size.width,size.height)
    }
}
