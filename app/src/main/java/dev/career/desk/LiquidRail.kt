package dev.career.desk

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*

import kotlin.math.*

private val tabNames=listOf("今日","岗位","投递","技能","我的")
private val tabIcons=listOf(R.drawable.ic_calendardays,R.drawable.ic_briefcasebusiness,
    R.drawable.ic_send,R.drawable.ic_chartnoaxescolumn,R.drawable.ic_userround)

@Composable internal fun Dock(index:Int,count:Int,pick:(Int)->Unit) {
    Box(Modifier.padding(horizontal=15.dp).widthIn(max=456.dp).fillMaxWidth().glass(pill,14,6f)) {
        LiquidRail(tabNames,index,Modifier.padding(5.dp),tabIcons,count,pick)
    }
}
@Composable internal fun Segments(items:List<String>,value:Int,mod:Modifier=Modifier,select:(Int)->Unit){
    LiquidRail(items,value,mod.background(C.gray.copy(.105f),pill).padding(3.dp),pick=select)
}

/**
 * Continuous lens with a single commit point. Only the active lens/ink is redrawn
 * while scrubbing. The screen behind it stays put until a successful release.
 */
@Composable private fun LiquidRail(
    labels:List<String>, selectedIndex:Int, mod:Modifier=Modifier,
    icons:List<Int>?=null, counter:Int=0, pick:(Int)->Unit
) {
    val dock=icons!=null
    val palette=C
    val haptics=LocalHapticFeedback.current
    val count=labels.size
    val handler by rememberUpdatedState(pick)
    val selection by rememberUpdatedState(selectedIndex)
    val soft=LocalLightMotion.current
    var drag by remember(count){mutableFloatStateOf(Float.NaN)}
    var down by remember(count){mutableStateOf(false)}
    var release by remember(count){mutableIntStateOf(0)}
    var tracking by remember(count){mutableStateOf(false)}
    var direction by remember { mutableFloatStateOf(0f) }
    var width by remember {mutableIntStateOf(0)}
    val target=selectedIndex.toFloat()
    val follower=remember(count){Animatable(target)}
    // Keep touch samples in the drawing phase. Hand off the exact last
    // position on release, including a cancelled swipe to the same tab.
    fun position():Float = if(drag.isNaN()) follower.value else drag
    LaunchedEffect(count,selectedIndex,release,soft) {
        if(!tracking && !drag.isNaN()) {
            follower.snapTo(drag)
            drag=Float.NaN
        }
        if(soft) follower.snapTo(target)
        else if(follower.value!=target) follower.animateTo(target,spring(.79f,610f,.001f))
    }
    val expand=animateFloatAsState(if(down && !soft)1f else 0f,if(down)tween(100,easing=Ease) else spring(.66f,480f),label="press scale")
    val k=if(dock) 55.dp else 36.dp
    val cs=if(dock)palette.blue else palette.ink
    val normal=if(dock)palette.ink.copy(.82f) else palette.gray
    val n=count.toFloat()
    BoxWithConstraints(mod.fillMaxWidth().heightIn(min=k)
        .onSizeChanged {width=it.width}
        .semantics {isTraversalGroup=true}
        .pointerInput(count,soft) {
            awaitEachGesture {
                val first=awaitFirstDown(requireUnconsumed=false)
                val unit=size.width/n
                if(unit<=0f)return@awaitEachGesture
                val start=selection
                val startItem=(first.position.x/unit).toInt().coerceIn(0,count-1)
                var previous=start
                var sliding=false
                var rejected=false
                var last=first.position.x
                var end=start
                down=true
                try {
                    do {
                        val e=awaitPointerEvent()
                        val f=e.changes.find { it.id==first.id } ?: break
                        if(f.isConsumed || e.changes.size>1){rejected=true;break}
                        val dx=f.position.x-first.position.x
                        val dy=f.position.y-first.position.y
                        if(!sliding && abs(dy)>viewConfiguration.touchSlop && abs(dy)>abs(dx)){rejected=true;break}
                        if(abs(dy)>size.height*1.38f){rejected=true;break}
                        if(!sliding && abs(dx)>viewConfiguration.touchSlop*.52f){sliding=true;tracking=true}
                        if(sliding){
                            val value=if(startItem==start)start+dx/unit else f.position.x/unit-.5f
                            val clamped=value.coerceIn(0f,n-1)
                            drag=clamped+(value-clamped).coerceIn(-1f,1f)*.085f
                            direction=((f.position.x-last)/unit).coerceIn(-.23f,.23f)
                            last=f.position.x
                            end=clamped.roundToInt().coerceIn(0,count-1)
                            if(end!=previous && !soft){haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); previous=end}
                            f.consume()
                        }
                        if(!f.pressed) {
                            if(!sliding)end=startItem
                            f.consume()
                            if(!rejected && end!=selection){
                                if(!sliding && !soft) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                handler(end)
                            }
                            break
                        }
                    } while(true)
                }finally{
                    down=false
                    direction=0f
                    tracking=false
                    if(sliding)release++
                }
            }
        }) {
        val cell=maxWidth/count
        val tint=if(dock) palette.blue.copy(if(palette.dark).19f else .103f) else if(palette.dark)Color(0xFF3B3D44) else palette.card
        Box(Modifier.width(cell).matchParentHeight(k)
            .graphicsLayer {
                val at=position()
                translationX=at*width/n
                val momentum=if(soft)0f else if(!drag.isNaN())abs(direction)*.32f else min(.11f,abs(at-target)*.055f)
                scaleX=1f+expand.value*(if(dock).058f else .02f)+momentum
                scaleY=1f+expand.value*(if(dock).07f else .046f)-momentum*.29f
            }
            .then(if(!dock)Modifier.shadow(2.dp,pill,ambientColor=palette.shade.copy(.09f),spotColor=palette.shade.copy(.20f)) else Modifier)
            .background(if(dock && down)palette.blue.copy(.14f) else tint,pill)
            .border(if(down).95.dp else .52.dp,Brush.linearGradient(
                listOf(Color.White.copy(if(palette.dark).15f else if(down).96f else .66f),
                    palette.card.copy(if(down).36f else .07f),Color.White.copy(if(palette.dark).05f else .65f))),pill)
        )
        @Composable fun items(active:Boolean){
            Row(Modifier.fillMaxWidth().heightIn(min=k).then(if(active)
                Modifier.clearAndSetSemantics{}.drawWithContent {
                    val w=size.width/n
                    val start=position()*w
                    clipRect(left=start,top=-10f,right=start+w,bottom=size.height+10f){this@drawWithContent.drawContent()}
                } else Modifier),verticalAlignment=Alignment.CenterVertically) {
                labels.forEachIndexed { i,label->
                    val accent=if(active)cs else normal
                    Column(Modifier.weight(1f).heightIn(min=k)
                        .then(if(!active)Modifier.semantics(mergeDescendants=true) {
                            role=Role.Tab
                            selected=i==selectedIndex
                            onClick { handler(i);true }
                        } else Modifier)
                        .graphicsLayer{
                            if(dock&&!soft) {
                                val closeness=(1f-abs(position()-i)).coerceIn(0f,1f)
                                scaleX=1f+expand.value*closeness*.09f;scaleY=scaleX
                                translationY=-expand.value*closeness*1.75.dp.toPx()
                            }
                        },horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        if(icons!=null){
                            Box{
                                Glyph(icons[i],accent,22)
                                if(i==2 && counter>0)Box(Modifier.align(Alignment.TopEnd).offset(3.dp,(-1).dp).size(7.dp).background(palette.red,CircleShape))
                            }
                            V(3)
                        }
                        T(label,if(dock)11 else if(count>=6)12 else 14,accent,if(dock || !active)Med else Semi,lines=1,space=0f)
                    }
                }
            }
        }
        items(false)
        items(true)
    }
}
private fun Modifier.matchParentHeight(h:Dp)=height(h)
