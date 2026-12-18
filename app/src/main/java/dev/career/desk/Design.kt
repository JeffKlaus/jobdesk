package dev.career.desk

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.shadow.Shadow as CastShadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import kotlin.math.*

@Immutable internal data class Colors(
    val paper:Color,val card:Color,val ink:Color,val gray:Color,val faint:Color,val blue:Color,val good:Color,
    val caution:Color,val red:Color,val sky:Color,val glass:Color,val shade:Color,val border:Color,val dark:Boolean
)
internal val Light=Colors(
    Color(0xFFF5F6F9),Color.White,Color(0xFF151619),Color(0xFF686C76),Color(0xFFECEEF2),
    Color(0xFF086EDE),Color(0xFF148151),Color(0xFFAB6006),Color(0xFFC44239),Color(0xFFE8F2FF),
    Color(0xBDFDFEFF),Color(0xFF2D405F),Color(0x150D1723),false
)
internal val Dark=Colors(
    Color(0xFF0E0F12),Color(0xFF1C1D21),Color(0xFFF6F7FB),Color(0xFFA6AAB5),Color(0xFF292B30),
    Color(0xFF62A9FF),Color(0xFF61D396),Color(0xFFFFBD60),Color(0xFFFF736D),Color(0xFF16273C),
    Color(0xAB292B30),Color(0xFF000000),Color(0x22FFFFFF),true
)
internal val LocalPalette=staticCompositionLocalOf { Light }
internal val C:Colors @Composable @ReadOnlyComposable get()=LocalPalette.current
internal val LocalWorkspace=staticCompositionLocalOf<Workspace> { error("Workspace required") }
internal val W:Workspace @Composable @ReadOnlyComposable get()=LocalWorkspace.current
internal val D:Desk @Composable @ReadOnlyComposable get()=W.desk!!
internal val LocalGlass=compositionLocalOf<Backdrop?> { null }
internal val LocalLightMotion=compositionLocalOf{false}
internal val Ease= CubicBezierEasing(.20f,.84f,.18f,1f)
internal val LeaveEase= CubicBezierEasing(.27f,.05f,.23f,1f)
internal val Side=20.dp
internal val TopSafe: Dp @Composable get()=WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
internal val BottomSafe: Dp @Composable get()=WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
internal val Tail: Dp @Composable get()= BottomSafe+112.dp
internal val shape=RoundedCornerShape(24.dp)
internal val squircle=RoundedCornerShape(17.dp)
internal val pill=RoundedCornerShape(50)
internal val Modifier.panel: Modifier @Composable get()=this.clip(shape).background(C.card)
internal val Advice.tint:Color @Composable get()=when(this) {
    Advice.APPLY -> C.good; Advice.CHECK -> C.caution; Advice.LEARN->C.blue; Advice.SKIP->C.red
}
@Composable internal fun T(
    text:String, size:Int=15, color:Color=C.ink, weight:FontWeight=FontWeight.Normal,
    modifier:Modifier=Modifier, lines:Int=Int.MAX_VALUE,align:TextAlign?=null,space:Float=if(size>=26)-.85f else if(size>=17)-.29f else -.08f,
    leading:Float=if(size>=26)1.23f else 1.43f,
    balanced:Boolean=false
) {
    Text(text,modifier,color,fontSize=size.sp,fontWeight=weight,letterSpacing=space.sp,textAlign=align,
        lineHeight=(size*leading).sp,maxLines=lines,overflow=TextOverflow.Ellipsis,
        style=TextStyle(platformStyle=PlatformTextStyle(includeFontPadding=false),
              lineBreak=if(balanced) LineBreak.Heading else LineBreak.Simple,lineHeightStyle=LineHeightStyle(LineHeightStyle.Alignment.Center,LineHeightStyle.Trim.Both)))
}
internal val Med=FontWeight.Medium
internal val Semi=FontWeight.SemiBold
internal val Bold=FontWeight.Bold
@Composable internal fun Glyph(@DrawableRes res:Int,color:Color=C.ink,size:Int=20,desc:String?=null,modifier:Modifier=Modifier){
    Icon(painterResource(res),contentDescription=desc,modifier=modifier.size(size.dp),tint=color)
}
@Composable internal fun V(n:Int)=Spacer(Modifier.height(n.dp))
@Composable internal fun H(n:Int)=Spacer(Modifier.width(n.dp))
@Composable internal fun DividerLine(inset:Int=18) = Box(Modifier.fillMaxWidth().padding(start=inset.dp).height(.7.dp).background(C.border))
@Composable internal fun Modifier.press(enabled:Boolean=true,amount:Float=.974f,desc:String?=null,role:Role?=Role.Button,click:()->Unit):Modifier {
    val interactions=remember { MutableInteractionSource() }
    val down by interactions.collectIsPressedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val light=LocalLightMotion.current
    val tone=C.blue
    val emphasis=animateFloatAsState(if(!enabled)0f else if(down).13f else if(focused||hovered).075f else 0f,tween(if(light)55 else 128),label="highlight")
    val scale=animateFloatAsState(if(down && !light)amount else 1f,if(down)tween(78) else spring(.72f,560f),label="press")
    return this.graphicsLayer { scaleX=scale.value;scaleY=scale.value }
        .drawWithContent {
            drawContent()
            if(emphasis.value>.001f){
                val corner=androidx.compose.ui.geometry.CornerRadius(minOf(size.height/2f,20.dp.toPx()))
                drawRoundRect(tone.copy(alpha=emphasis.value),cornerRadius=corner)
                if(focused)drawRoundRect(tone.copy(.64f),cornerRadius=corner,style=androidx.compose.ui.graphics.drawscope.Stroke(1.7.dp.toPx()))
            }
        }
        .then(if(desc==null)Modifier else Modifier.semantics { contentDescription=desc })
        .clickable(enabled=enabled,role=role,interactionSource=interactions,indication=null,onClick=click)
}
@Composable internal fun Modifier.glass(outline:Shape=pill,lift:Int=10,refraction:Float=4f,light:Boolean=false): Modifier {
    val palette=C
    val behind=LocalGlass.current
    val reduced=LocalLightMotion.current
    val shine=if(palette.dark)Color.White.copy(.18f) else Color.White.copy(.93f)
    val pigment=if(light) palette.glass.copy(alpha=.62f) else if(lift>=10) palette.glass.copy(alpha=if(palette.dark).695f else .735f) else palette.glass
    val wide=lift>=10
    val base=this
        .dropShadow(outline,CastShadow(radius=(if(wide)19 else 9).dp,
            offset=DpOffset(0.dp,(if(wide)7 else 3).dp),spread=(-2).dp,
            color=palette.shade.copy(if(palette.dark).40f else if(wide).155f else .094f)))
        .dropShadow(outline,CastShadow(radius=(if(wide)3 else 2).dp,
            offset=DpOffset(0.dp,.8.dp),color=palette.shade.copy(if(palette.dark).18f else .066f)))
    val body=if(Build.VERSION.SDK_INT>=31 && behind!=null && !reduced && Build.FINGERPRINT!="robolectric") {
        base.drawPlainBackdrop(behind,shape={outline},effects={
            blur(12.dp.toPx())
            if (Build.VERSION.SDK_INT>=33 && refraction>0f) lens(10.dp.toPx(),refraction.dp.toPx(),true)
        },onDrawSurface={drawRect(pigment)})
    } else base.background((if(palette.dark)palette.faint else Color(0xFFFAFBFE)).copy(if(reduced)1f else .985f),outline)
    return body.clip(outline).border(.8.dp,Brush.linearGradient(listOf(shine,shine.copy(.18f),shine.copy(if(palette.dark).1f else .58f))),outline)
}
@Composable internal fun CircleAction(res:Int,label:String,mod:Modifier=Modifier,tint:Color=C.ink,glass:Boolean=true,size:Int=43,action:()->Unit){
    Box(mod.size(size.dp).press(amount=.9f,desc=label,click=action).then(if(glass) Modifier.glass(CircleShape,5) else Modifier.background(C.faint,CircleShape)),contentAlignment=Alignment.Center) {
        Glyph(res,tint,if(size>=40)21 else 18)
    }
}
@Composable internal fun Action(text:String,mod:Modifier=Modifier,primary:Boolean=true,icon:Int?=null,
    enabled:Boolean=true,danger:Boolean=false,height:Int=49,click:()->Unit) {
    val accent=if(danger)C.red else C.blue
    val bg=if(primary) if(danger)C.red else Color(0xFF0878EF) else if(danger)C.red.copy(.095f) else C.faint
    val fg=if(primary) Color.White else if(danger)C.red else C.ink
    Row(mod.heightIn(min=height.dp).alpha(if(enabled)1f else .43f).press(enabled=enabled,click=click).background(bg,pill)
        .padding(horizontal=17.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
        if(icon!=null){Glyph(icon,fg,17);H(6)}
        T(text,if(height<44)14 else 16,fg,if(primary)Semi else Med,lines=1)
    }
}
@Composable internal fun Link(text:String,arrow:Boolean=false,color:Color=C.blue,action:()->Unit){
    Row(Modifier.heightIn(min=44.dp).press(click=action),verticalAlignment=Alignment.CenterVertically) {
        T(text,14,color,Med,lines=1);if(arrow){H(1);Glyph(R.drawable.ic_chevronright,color,15)}
    }
}
@Composable internal fun Header(text:String,small:String?=null,trailing:@Composable RowScope.()->Unit={}) {
    Row(Modifier.fillMaxWidth().padding(start=3.dp,end=3.dp).heightIn(min=40.dp),verticalAlignment=Alignment.CenterVertically) {
        T(text,21,C.ink,Bold,Modifier.weight(1f),2)
        if(small!=null)T(small,13,C.gray,Med)
        trailing()
    }
}
@Composable internal fun Panel(mod:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    Column(mod.fillMaxWidth().panel.padding(19.dp),content=content)
}
@Composable internal fun Info(text:String,mod:Modifier=Modifier){
    T(text,13,C.gray,modifier=mod,leading=1.55f)
}
@Composable internal fun Empty(text:String,note:String="",label:String="",click:()->Unit={}) {
    Column(Modifier.fillMaxWidth().padding(vertical=46.dp,horizontal=18.dp),horizontalAlignment=Alignment.CenterHorizontally){
        T(text,19,C.ink,Semi,align=TextAlign.Center)
        if(note.isNotBlank()){V(9);T(note,14,C.gray,align=TextAlign.Center)}
        if(label.isNotBlank()){V(14);Action(label,primary=false,height=43,click=click)}
    }
}
@Composable internal fun PairRow(label:String,value:String,c:Color=C.ink) {
    Row(Modifier.fillMaxWidth().padding(vertical=7.dp),verticalAlignment=Alignment.Top){
        T(label,14,C.gray,modifier=Modifier.widthIn(min=84.dp,max=122.dp));H(12)
        T(value.ifBlank { "待确认" },15,c,Med,Modifier.weight(1f),align=TextAlign.End)
    }
}
@Composable internal fun NavRow(title:String,detail:String="",icon:Int?=null,value:String="",color:Color=C.ink,last:Boolean=false,action:()->Unit) {
    Column(Modifier.fillMaxWidth()){
        Row(Modifier.fillMaxWidth().press(amount=.986f,click=action).padding(vertical=16.dp,horizontal=18.dp),verticalAlignment=Alignment.CenterVertically){
            if(icon!=null){Glyph(icon,if(color==C.ink) C.blue else color,21);H(13)}
            Column(Modifier.weight(1f)) {
                T(title,16,color,Med)
                if(detail.isNotBlank()){V(4);T(detail,13,C.gray,lines=3)}
            }
            if(value.isNotBlank()){H(6);T(value,14,C.gray,lines=1)}
            H(6);Glyph(R.drawable.ic_chevronright,C.gray.copy(.63f),17)
        }
        if(!last)DividerLine(if(icon==null)18 else 52)
    }
}
@Composable internal fun Point(value:String,tone:Color=C.good) {
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp)){
        Box(Modifier.padding(top=8.dp).size(6.dp).background(tone,CircleShape));H(11)
        T(value,15,C.ink,modifier=Modifier.weight(1f),leading=1.54f)
    }
}
@Composable internal fun Tag(a:Match,sz:Int=12){
    val pending=a.awaitingProfile && a.advice!=Advice.SKIP && !a.stale && a.j.raw.s("health")=="已核对" && a.j.raw.s("state")!="待核实"
    val tint=if(pending)C.gray else a.advice.tint
    Row(verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(5.5.dp).background(tint,CircleShape));H(5)
        T(if(a.past) if(a.j.closed)"已下线" else "已过期" else if(pending)"待匹配" else a.advice.text,sz,tint,Med,lines=1)
    }
}
@Composable internal fun Field(label:String,value:String,onChange:(String)->Unit,mod:Modifier=Modifier,hint:String="",multi:Boolean=false,keyboard:KeyboardType=KeyboardType.Text,limit:Int=180,readonly:Boolean=false) {
    Column(mod.padding(vertical=5.dp)) {
        if(label.isNotEmpty()){T(label,13,C.gray,Med,Modifier.padding(start=4.dp,bottom=7.dp))}
        TextField(value=value,onValueChange={ if(it.length<=limit) onChange(it) },readOnly=readonly,
            singleLine=!multi,minLines=if(multi)3 else 1,maxLines=if(multi)9 else 1,
            keyboardOptions=KeyboardOptions(keyboardType=keyboard),
            modifier=Modifier.fillMaxWidth(),shape=squircle,textStyle=TextStyle(color=C.ink,fontSize=15.sp,lineHeight=22.sp),
            placeholder={T(hint,14,C.gray)},colors=TextFieldDefaults.colors(
                cursorColor=C.blue,focusedContainerColor=C.faint,unfocusedContainerColor=C.faint,
                focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent,
                disabledIndicatorColor=Color.Transparent
            ))
    }
}
@Composable internal fun Option(title:String,checked:Boolean,note:String="",enabled:Boolean=true,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().press(enabled=enabled,role=Role.Switch){onChange(!checked)}.semantics { selected=checked }.padding(vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){T(title,15,C.ink,Med);if(note.isNotBlank()){V(4);Info(note)}}
        H(10)
        Switch(checked,onCheckedChange=null,enabled=enabled,colors=SwitchDefaults.colors(
            checkedTrackColor=Color(0xFF31BC62),checkedThumbColor=Color.White,
            uncheckedTrackColor=C.gray.copy(.26f),uncheckedThumbColor=Color.White,uncheckedBorderColor=Color.Transparent))
    }
}
@Composable internal fun Choice(items:List<String>,value:String,onPick:(String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    val light=LocalLightMotion.current
    val fill by animateColorAsState(if(expanded)C.blue.copy(.102f) else C.faint,tween(if(light)75 else 190),label="choice tint")
    val angle by animateFloatAsState(if(expanded&&!light)180f else 0f,spring(.85f,520f),label="turn")
    Box{
        Row(Modifier.heightIn(min=46.dp).press { expanded=true }.background(fill,pill)
            .padding(horizontal=13.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            T(value,14,if(expanded)C.blue else C.ink,Med,lines=1);H(6)
            Glyph(R.drawable.ic_chevronsupdown,if(expanded)C.blue else C.gray,15,modifier=Modifier.graphicsLayer{rotationZ=angle})
        }
        DropdownMenu(expanded,{expanded=false},modifier=Modifier.widthIn(min=180.dp,max=290.dp).heightIn(max=390.dp),
            shape=RoundedCornerShape(23.dp),containerColor=C.card.copy(.985f),shadowElevation=13.dp,
            border=BorderStroke(.8.dp,if(C.dark)Color.White.copy(.14f) else Color.White.copy(.95f))){
            items.forEach { item ->
                val selected=item==value
                Row(modifier=Modifier.padding(horizontal=7.dp,vertical=1.dp).fillMaxWidth().heightIn(min=46.dp)
                    .background(if(selected)C.blue.copy(.1f) else Color.Transparent,RoundedCornerShape(15.dp))
                    .press(role=Role.RadioButton){expanded=false;onPick(item)}.semantics { this.selected=selected }
                    .padding(horizontal=13.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                    T(item,15,if(selected)C.blue else C.ink,if(selected)Semi else Med,Modifier.weight(1f))
                    if(selected){H(12);Glyph(R.drawable.ic_check,C.blue,17)}
                }
            }
        }
    }
}
@Composable internal fun Prompt(title:String,description:String,yes:String,negative:String="取消",danger:Boolean=false,dismiss:()->Unit,accept:()->Unit){
    AlertDialog(onDismissRequest=dismiss,containerColor=C.card,shape=RoundedCornerShape(28.dp),
        title={T(title,20,C.ink,Semi)},text={T(description,15,C.gray,leading=1.53f)},
        confirmButton={Link(yes,color=if(danger)C.red else C.blue,action=accept)},
        dismissButton={Link(negative,action=dismiss)})
}
