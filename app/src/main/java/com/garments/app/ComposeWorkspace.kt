package com.garments.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

private val MotionEase=CubicBezierEasing(.2f,0f,0f,1f)
private data class SyncState(val percent:Int,val message:String,val active:Boolean,val failed:Boolean)
private data class ScreenState(val page:String,val light:Boolean,val revision:Int,val ribbon:Boolean=false)
object ComposeWorkspace {
    private class Session(initial:ScreenState){var screen by mutableStateOf(initial);var sync by mutableStateOf(SyncState(0,"",false,false));val notices=kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity=8,onBufferOverflow=kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)}
    @JvmStatic fun syncProgress(activity:MainActivity,percent:Int,message:String,active:Boolean,failed:Boolean){sessions[activity]?.sync=SyncState(percent,message,active,failed)}
    private val sessions=java.util.WeakHashMap<MainActivity,Session>()
    @JvmStatic fun notice(activity:MainActivity,message:String):Boolean{val session=sessions[activity]?:return false;return session.notices.tryEmit(message)}
    @JvmStatic fun unmount(activity:MainActivity){sessions.remove(activity)}
    @JvmStatic fun mount(activity: MainActivity, page: String, light: Boolean) { mountScreen(activity,page,light,false) }
    @JvmStatic fun mountRibbon(activity: MainActivity,page:String,light:Boolean){mountScreen(activity,page,light,true)}
    @JvmStatic fun changeTheme(activity:MainActivity,light:Boolean){val session=sessions[activity]?:return;session.screen=session.screen.copy(light=light)}
    private fun mountScreen(activity:MainActivity,page:String,light:Boolean,ribbon:Boolean){
        val current=sessions[activity]
        if(current!=null){current.screen=ScreenState(page,light,current.screen.revision+1,ribbon);return}
        val session=Session(ScreenState(page,light,0));sessions[activity]=session
        activity.setContent {
            val screen=session.screen
            MaterialTheme(colorScheme = if(screen.light) lightColorScheme(
                primary=Color(0xFF087EA0), onPrimary=Color.White, background=Color(0xFFF1F6FA), surface=Color(0xFFF8FCFF), onSurface=Color(0xFF12283D), surfaceVariant=Color(0xFFF0EAF0),secondaryContainer=Color(0xFFE9E1EF)
            ) else darkColorScheme(
                primary=Color(0xFFB9AFF8), onPrimary=Color(0xFF160F32), background=Color(0xFF100925), surface=Color(0xFF211B3E), onSurface=Color(0xFFF4FAFF), surfaceVariant=Color(0xFF302B52),secondaryContainer=Color(0xFF443B69)
            )) {
                Workspace(activity,screen.page,screen.light,screen.revision,session.sync,screen.ribbon,session.notices)
            }
        }
    }
}
@Composable private fun Modifier.tapMotion(source:MutableInteractionSource):Modifier{
    val pressed by source.collectIsPressedAsState()
    val scale=animateFloatAsState(if(pressed).97f else 1f,tween(70,easing=MotionEase),label="tap")
    return this.graphicsLayer{scaleX=scale.value;scaleY=scale.value}
}
private val Champagne=Color(0xFFD8C5A4)
private val Pearl=Color(0xFFDDE3ED)
private val BubbleInk=Color(0xFF302C38)
private val BubbleRim=Color(0xFFF0F3FA)
private val BubbleGradient=Brush.verticalGradient(listOf(Color(0xFFE0E4EE),Color(0xFFC8CEDA)))
@Composable private fun Modifier.bubble(radius:Int):Modifier{
    if(LocalLight.current)return this.tabShadow(radius)
    val shape=RoundedCornerShape(radius.dp)
    return this.shadow(7.dp,shape,clip=false,ambientColor=Color.Black,spotColor=Color.Black).pearlBubble(radius)
}
private fun Modifier.topShine(radius:Int,light:Boolean):Modifier=this.drawWithCache{
    val inset=minOf(10.dp.toPx(),size.width*.12f)
    val highlightHeight=minOf(3.dp.toPx(),size.height*.09f)
    val top=minOf(5.dp.toPx(),size.height*.10f)
    val highlightWidth=(size.width-inset*2).coerceAtLeast(0f)
    onDrawWithContent{
        drawContent()
        if(highlightWidth>0f){
            if(light)drawRoundRect(Color(0xFFAC9DB6).copy(alpha=.22f),topLeft=Offset(inset,top+1.dp.toPx()),size=androidx.compose.ui.geometry.Size(highlightWidth,highlightHeight),cornerRadius=androidx.compose.ui.geometry.CornerRadius(highlightHeight/2))
            drawRoundRect(Color.White.copy(alpha=if(light).98f else .82f),topLeft=Offset(inset,top),size=androidx.compose.ui.geometry.Size(highlightWidth,highlightHeight),cornerRadius=androidx.compose.ui.geometry.CornerRadius(highlightHeight/2))
        }
    }
}
private fun Modifier.pearlBubble(radius:Int):Modifier=this.clip(RoundedCornerShape(radius.dp)).background(BubbleGradient).topShine(radius,false)
@Composable private fun Modifier.bubbleFill(radius:Int):Modifier=if(LocalLight.current)this.topShine(radius,true) else this.pearlBubble(radius)
@Composable private fun BubbleContent(content:@Composable ()->Unit){
    if(LocalLight.current)content()
    else MaterialTheme(colorScheme=remember{lightColorScheme(primary=Color(0xFF3B4962),onPrimary=Color.White,background=Pearl,onBackground=BubbleInk,surface=Pearl,onSurface=BubbleInk,surfaceVariant=Color(0xFFE4E8F1),onSurfaceVariant=Color(0xFF48424A),outline=Color(0xFF78859A),secondaryContainer=Color(0xFFB9C5D9),onSecondaryContainer=BubbleInk,error=Color(0xFF9A2424))}){
        CompositionLocalProvider(LocalContentColor provides BubbleInk){content()}
    }
}
@Composable private fun Modifier.raisedIcon(radius:Int=10):Modifier{
    val ink=if(LocalLight.current)Color(0xFF64596E)else Color(0xFF273346)
    return this.shadow(4.dp,RoundedCornerShape(radius.dp),clip=false,ambientColor=ink.copy(alpha=.46f),spotColor=ink.copy(alpha=.7f))
}
@Composable private fun TactileGlyph(icon:ImageVector,description:String?=null,tint:Color=MaterialTheme.colorScheme.primary,size:Int=20){
    val shade=if(LocalLight.current)Color(0xFF62596D)else Color(0xFF293447)
    Box(Modifier.size((size+8).dp),contentAlignment=Alignment.Center){
        Icon(icon,null,tint=shade.copy(alpha=.28f),modifier=Modifier.size(size.dp).offset(y=2.dp,x=1.dp))
        Icon(icon,description,tint=tint,modifier=Modifier.size(size.dp))
    }
}
@Composable private fun sampleSurface()=if(LocalLight.current)Color(0xFFF8F2F4).copy(alpha=.90f)else Color(0xFFE7EBF3)
@Composable private fun sampleBorder()=BorderStroke(1.dp,if(LocalLight.current)Color(0xFFDED5E3)else Color(0xFF9AA5B8))
@Composable private fun sampleButtonColors()=ButtonDefaults.buttonColors(containerColor=sampleSurface(),contentColor=if(LocalLight.current)MaterialTheme.colorScheme.onSurface else BubbleInk)
@Composable private fun tabElevation()=if(LocalLight.current)5.dp else 5.dp
@Composable private fun tabShadowColor()=if(LocalLight.current)Color(0xFF64596E).copy(alpha=.45f)else Color.Black.copy(alpha=.85f)
@Composable private fun Modifier.tabShadow(radius:Int=14):Modifier=shadow(tabElevation(),RoundedCornerShape(radius.dp),clip=false,ambientColor=tabShadowColor(),spotColor=tabShadowColor()).then(if(LocalLight.current)Modifier.topShine(radius,true)else Modifier)
private data class Nav(val page:String,val title:String,val icon:ImageVector)
private val navs=listOf(Nav("Home","Home",Icons.Default.Home),Nav("Barcode","Scan",Icons.Default.Search),Nav("Samples","Samples",Icons.Default.List),Nav("Masters","Masters",Icons.Default.Refresh),Nav("More","More",Icons.Default.Settings))

private val WhiteIce=Color(0xFFF2FAFF)
private val Mint=Color(0xFF66E3D5)
private val Navy=Color(0xFF071C35)
private val LocalLight=compositionLocalOf{false}

@Composable private fun BackgroundPlate(light:Boolean,home:Boolean){
    Box(Modifier.fillMaxSize().drawWithCache {
        val w=size.width;val h=size.height
        val baseBrush=Brush.linearGradient(if(light)listOf(Color(0xFFF9F4E9),Color(0xFFE0DFE5),Color(0xFFF2DFD7))else listOf(Color(0xFF070319),Color(0xFF100632),Color(0xFF040312)),end=Offset(w,h))
        val paths=(0..36).map{i->
            val t=i/36f
            val path=Path().apply{moveTo(-w*.4f,h*(t*.95f-.28f));cubicTo(w*.20f,h*(t*.72f-.12f),w*.04f,h*(t*.68f+.31f),w*.58f,h*(t*.62f+.35f));cubicTo(w*.85f,h*(t*.65f+.36f),w*.91f,h*(t*.86f+.08f),w*1.25f,h*(t*.75f+.44f))}
            path
        }
        val colors=if(light)listOf(Color(0xFFB8A28A),Color(0xFFFDF4E1),Color(0xFF7591AB),Color(0xFFF5E5D8),Color(0xFFC9B0B8))else listOf(Color(0xFF180941),Color(0xFF3621A6),Color(0xFF6416B3),Color(0xFF9A23C8),Color(0xFF211078))
        val waveBrush=Brush.horizontalGradient(colors)
        val waveStroke=Stroke(width=if(light)w*.075f else 2.4.dp.toPx())
        onDrawBehind { drawRect(baseBrush); paths.forEach{drawPath(it,waveBrush,alpha=if(light).32f else .65f,style=waveStroke)}; drawRect(if(light)Color.White.copy(alpha=.18f)else Color(0xFF08051B).copy(alpha=.18f)) }
    })
}

@Composable private fun ShirtStack(){
    Canvas(Modifier.size(62.dp)){
        val w=size.width;val h=size.height
        fun shirt(y:Float,fill:Color,edge:Color){
            val p=Path().apply{moveTo(w*.09f,y+h*.18f);lineTo(w*.36f,y);lineTo(w*.72f,y+h*.035f);lineTo(w*.93f,y+h*.24f);lineTo(w*.80f,y+h*.35f);lineTo(w*.15f,y+h*.30f);close()}
            drawContext.transform.translate(0f,2.dp.toPx());drawPath(p,Color(0xFF283447).copy(alpha=.23f));drawContext.transform.translate(0f,-2.dp.toPx());drawPath(p,fill);drawPath(p,edge,style=Stroke(1.dp.toPx()))
            drawLine(edge,Offset(w*.20f,y+h*.25f),Offset(w*.80f,y+h*.30f),1.dp.toPx())
        }
        shirt(h*.55f,Color(0xFF80C5B1),Color(0xFF397F74));shirt(h*.38f,Color(0xFFE4A9C5),Color(0xFFA46D96));shirt(h*.20f,Color(0xFF83B7F5),Color(0xFF356CA8))
        val collar=Path().apply{moveTo(w*.36f,h*.20f);lineTo(w*.44f,h*.12f);lineTo(w*.62f,h*.14f);lineTo(w*.68f,h*.24f);lineTo(w*.53f,h*.34f);close()}
        drawPath(collar,Color(0xFF315F9E));drawLine(Color(0xFFD9E9FF),Offset(w*.53f,h*.34f),Offset(w*.55f,h*.46f),2.dp.toPx())
    }
}

// A short, deterministic intro. Progress represents the intro sequence, not master synchronization.
@Composable private fun FabricStartup(name:String,light:Boolean,onDone:()->Unit){
    val timeline=remember{Animatable(0f)}
    val complete by rememberUpdatedState(onDone)
    LaunchedEffect(Unit){
        timeline.animateTo(1f,tween(2200,easing=androidx.compose.animation.core.LinearEasing))
        complete()
    }
    Box(Modifier.fillMaxSize().background(if(light)Color(0xFFF1EAF0)else Color(0xFF100925))){
        BackgroundPlate(light,false)
        Column(Modifier.fillMaxSize().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            Text("CLOTH ‘O’ FIT",fontSize=13.sp,fontWeight=FontWeight.SemiBold,letterSpacing=3.sp,color=if(light)Navy else WhiteIce)
            Spacer(Modifier.height(22.dp))
            Box(Modifier.fillMaxWidth().height(245.dp),contentAlignment=Alignment.Center){
                Canvas(Modifier.fillMaxSize()){
                    val t=timeline.value
                    val w=size.width;val h=size.height
                    fun phase(a:Float,b:Float)=((t-a)/(b-a)).coerceIn(0f,1f)
                    val enter=phase(0f,.30f);val fold=phase(.25f,.59f)
                    val ease=1f-(1f-enter)*(1f-enter)
                    val x=w*.5f-(1f-ease)*w*1.25f
                    val y=h*.48f-(1f-ease)*h*.38f
                    val hw=w*(.43f-.095f*fold)
                    val hh=h*(.43f-.10f*fold)
                    val wrinkle=(1f-fold)*h*.085f
                    val shadow=Path().apply{
                        moveTo(x-hw*.9f,y+hh*.66f)
                        quadraticBezierTo(x,y+hh*1.10f,x+hw*.93f,y+hh*.67f)
                        quadraticBezierTo(x,y+hh*.87f,x-hw*.9f,y+hh*.66f);close()
                    }
                    drawPath(shadow,Color.Black.copy(alpha=.23f*enter))
                    val cloth=Path().apply{
                        moveTo(x-hw,y-hh*.75f)
                        cubicTo(x-hw*.45f,y-hh-wrinkle,x+hw*.36f,y-hh+wrinkle,x+hw,y-hh*.75f)
                        quadraticBezierTo(x+hw+wrinkle,y,x+hw*.88f,y+hh*.75f)
                        cubicTo(x+hw*.22f,y+hh+wrinkle,x-hw*.34f,y+hh-wrinkle,x-hw*.88f,y+hh*.75f)
                        quadraticBezierTo(x-hw-wrinkle,y,x-hw,y-hh*.75f);close()
                    }
                    drawPath(cloth,Brush.linearGradient(listOf(Color(0xFF9D7CC5),Color(0xFFE1C9E6),Color(0xFF805BA9)),start=Offset(x-hw,y-hh),end=Offset(x+hw,y+hh)))
                    drawPath(cloth,Color(0xFFECE0F3).copy(alpha=.7f),style=Stroke(1.2.dp.toPx()))
                    for(i in 0..5){
                        val q=i/5f
                        val p=Path().apply{moveTo(x-hw*.88f,y-hh*.60f+q*hh*1.30f);cubicTo(x-hw*.38f,y-hh*.7f+q*hh*1.30f+wrinkle,x+hw*.38f,y-hh*.5f+q*hh*1.30f-wrinkle,x+hw*.87f,y-hh*.60f+q*hh*1.30f)}
                        drawPath(p,Color.White.copy(alpha=.07f),style=Stroke(1.dp.toPx()))
                    }
                    if(fold>0f){
                        val side=hw*(.20f+.10f*fold)
                        val left=Path().apply{moveTo(x-hw,y-hh*.75f);lineTo(x-hw+side*fold,y-hh*.62f);lineTo(x-hw+side*fold,y+hh*.67f);lineTo(x-hw*.88f,y+hh*.75f);close()}
                        val right=Path().apply{moveTo(x+hw,y-hh*.75f);lineTo(x+hw-side*fold,y-hh*.62f);lineTo(x+hw-side*fold,y+hh*.67f);lineTo(x+hw*.88f,y+hh*.75f);close()}
                        drawPath(left,Color(0xFF543777).copy(alpha=.28f*fold))
                        drawPath(right,Color(0xFF543777).copy(alpha=.28f*fold))
                        drawLine(Color.White.copy(alpha=.45f*fold),Offset(x-hw+side*fold,y-hh*.60f),Offset(x-hw+side*fold,y+hh*.60f),1.2.dp.toPx())
                        drawLine(Color.White.copy(alpha=.45f*fold),Offset(x+hw-side*fold,y-hh*.60f),Offset(x+hw-side*fold,y+hh*.60f),1.2.dp.toPx())
                    }
                    val stitching=phase(.58f,.97f)
                    if(t>=.58f){
                        val sy=y+hh*.49f;val sx=x-hw*.72f;val length=hw*1.44f
                        drawLine(Color(0xFF553A73).copy(alpha=.24f),Offset(sx,sy),Offset(sx+length,sy),1.dp.toPx())
                        for(i in 0 until 19){
                            val pos=i/19f
                            if(pos<stitching){
                                val end=minOf(stitching,pos+.033f)
                                drawLine(Color(0xFFFFF2D1),Offset(sx+length*pos,sy),Offset(sx+length*end,sy),2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                            }
                        }
                        val nx=sx+length*stitching
                        val bob=kotlin.math.sin(stitching*19f*2f*kotlin.math.PI.toFloat())*3.dp.toPx()
                        val needleTip=Offset(nx,sy+bob)
                        val needleEnd=Offset(nx+12.dp.toPx(),sy-20.dp.toPx()+bob)
                        drawLine(Color(0xFF45465B),needleTip,needleEnd,3.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(Color(0xFFF9FBFF),needleTip,needleEnd,1.5.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                        drawCircle(Color(0xFFFFF2D1),2.dp.toPx(),needleEnd,style=Stroke(1.dp.toPx()))
                    }
                }
                val reveal=((timeline.value-.45f)/.15f).coerceIn(0f,1f)
                Column(Modifier.fillMaxWidth(.66f).graphicsLayer{alpha=reveal;translationY=(1f-reveal)*10.dp.toPx()},horizontalAlignment=Alignment.CenterHorizontally){
                    Text("WELCOME",fontSize=10.sp,letterSpacing=3.sp,color=Color(0xFF392450))
                    Text(name,fontSize=24.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis,color=Color(0xFF30203F))
                }
            }
            Spacer(Modifier.height(16.dp))
            val percent=(timeline.value*100).toInt()
            Text(if(percent<55)"Preparing your workspace" else "Finishing the stitch · "+percent+"%",color=if(light)Navy else WhiteIce,style=MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Workspace(a:MainActivity,page:String,light:Boolean,revision:Int,sync:SyncState,ribbon:Boolean,notices:kotlinx.coroutines.flow.Flow<String>){
    val snackbar=remember{SnackbarHostState()}
    val pageScroll=remember{mutableMapOf<String,androidx.compose.foundation.ScrollState>()}
    val libraryScroll=remember{androidx.compose.foundation.lazy.LazyListState()}
    val barcodeScroll=remember{androidx.compose.foundation.lazy.LazyListState()}
    LaunchedEffect(notices){notices.collectLatest{message->snackbar.currentSnackbarData?.dismiss();snackbar.showSnackbar(message,duration=SnackbarDuration.Short)}}
    var displayName by remember{mutableStateOf(a.userName())}
    var editName by remember{mutableStateOf(false)}
    var startupFinished by remember{mutableStateOf(false)}
    if(displayName.isBlank()||editName){
        var draft by remember(editName){mutableStateOf(displayName)}
        AlertDialog(onDismissRequest={if(displayName.isNotBlank())editName=false},title={Text(if(displayName.isBlank())"Welcome to Cloth ’O’ Fit" else "Edit your name")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Enter your name to personalize your workspace.");OutlinedTextField(value=draft,onValueChange={draft=it.take(80)},label={Text("Full name")},singleLine=true)}},confirmButton={TextButton(enabled=draft.isNotBlank(),onClick={if(a.saveUserName(draft)){displayName=a.userName();editName=false}}){Text("Continue")}},dismissButton={if(displayName.isNotBlank())TextButton(onClick={editName=false}){Text("Cancel")}})
    }
    if(displayName.isBlank()){Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background));return}
    if(!startupFinished&&displayName.isNotBlank()){
        CompositionLocalProvider(LocalLight provides light){
            FabricStartup(displayName,light){startupFinished=true}
        }
        return
    }
    CompositionLocalProvider(LocalLight provides light){
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
            BackgroundPlate(light,false)
            Scaffold(
                snackbarHost={SnackbarHost(snackbar){data->Snackbar(snackbarData=data,containerColor=if(light)Color(0xFF30445A)else Pearl,contentColor=if(light)Color.White else BubbleInk,shape=RoundedCornerShape(14.dp))}},
                topBar={Column{TopAppBar(
                    colors=TopAppBarDefaults.topAppBarColors(containerColor=Color.Transparent,titleContentColor=if(light)Navy else WhiteIce,navigationIconContentColor=if(light)Navy else WhiteIce,actionIconContentColor=if(light)Navy else WhiteIce),
                    title={Row(verticalAlignment=Alignment.CenterVertically){
                        if(page=="Home"){
                            Image(painterResource(R.drawable.garments_launcher),"Cloth O Fit logo",Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Crop)
                            Spacer(Modifier.width(6.dp))
                        }
                        Column(Modifier.weight(1f)){
                            Text(if(page=="Home")"Cloth ’O’ Fit" else if(page=="Masters")"Masters & sync" else if(page=="Barcode")"Barcode master" else page,fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(page=="Home")Text("GARMENT WORKSPACE",fontSize=8.sp,maxLines=1,overflow=TextOverflow.Ellipsis,color=if(light)Navy.copy(alpha=.75f)else WhiteIce.copy(alpha=.7f))
                        }
                    }},
                    navigationIcon={if(page!="Home")IconButton(onClick={a.navigate("Home")},modifier=Modifier.size(40.dp)){Icon(Icons.Default.ArrowBack,"Back",modifier=Modifier.size(20.dp))}},
                    actions={
                        if(page!="More")CompactHeaderButton(light,if(light)"Switch to dark mode" else "Switch to light mode",{a.action("theme")}){ThemeGlyph(light)}
                        NotificationDropdown(a,light,sync)
                        CompactHeaderButton(light,"Refresh masters",{a.action("refresh")}){Icon(Icons.Default.Refresh,null,modifier=Modifier.size(18.dp),tint=if(light)Navy else Mint)}
                        Spacer(Modifier.width(4.dp))
                    });Box(Modifier.fillMaxWidth().height(3.dp)){if(sync.active)LinearProgressIndicator(progress={sync.percent.coerceIn(0,100)/100f},modifier=Modifier.fillMaxSize())}}},
                bottomBar={ColourGlideBar(a,page,light)},
                containerColor=Color.Transparent,
                contentColor=if(light)Navy else WhiteIce
            ){padding->
                // Keep the scaffold mounted; only the inner destination changes.
                // One consistent page entrance. Draw-phase animation only; no outgoing page composition.
                val motion=remember{Animatable(1f)}
                LaunchedEffect(page){motion.snapTo(0f);motion.animateTo(1f,tween(220,easing=CubicBezierEasing(.2f,0f,0f,1f)))}
                key(page,revision){
                    val frame=Modifier.padding(padding).fillMaxSize().graphicsLayer{
                        translationY=(1f-motion.value)*8.dp.toPx()
                        alpha=.96f+.04f*motion.value
                    }
                    when(page){
                        "New Sample"->SampleForm(a,frame)
                        "Barcode"->BarcodeWorkspace(a,frame,sync.active,barcodeScroll)
                        "Samples"->SampleLibrary(a,frame,libraryScroll)
                        else->Column(frame.verticalScroll(pageScroll.getOrPut(page){androidx.compose.foundation.ScrollState(0)}).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                            when(page){"Home"->Dashboard(a,displayName);"Masters"->Masters(a);"Notifications"->Notifications(a);"Connection"->Connection(a);else->Settings(a,light,sync,displayName){editName=true}}
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun CompactHeaderButton(light:Boolean,description:String,onClick:()->Unit,content:@Composable ()->Unit){
    // 44dp touch region with a smaller visual button.
    IconButton(onClick=onClick,modifier=Modifier.size(44.dp).semantics{contentDescription=description}){
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(if(light)Color.White.copy(alpha=.82f)else Color(0xFF30264B)),contentAlignment=Alignment.Center){content()}
    }
}
@Composable private fun ThemeGlyph(light:Boolean){
    val tint=if(light)Navy else Color(0xFFF6CB72)
    Canvas(Modifier.size(18.dp)){
        val c=center;val r=size.minDimension*.25f
        if(light){
            drawCircle(tint,size.minDimension*.40f)
            drawCircle(Color(0xFFF8F6FA),size.minDimension*.36f,center=Offset(c.x+size.width*.18f,c.y-size.height*.13f))
        }else{
            drawCircle(tint,r,style=Stroke(width=1.6.dp.toPx()))
            for(i in 0..7){val theta=i*kotlin.math.PI/4;val x=kotlin.math.cos(theta).toFloat();val y=kotlin.math.sin(theta).toFloat();drawLine(tint,Offset(c.x+x*r*1.35f,c.y+y*r*1.35f),Offset(c.x+x*r*1.85f,c.y+y*r*1.85f),strokeWidth=1.4.dp.toPx())}
        }
    }
}
@Composable private fun NotificationDropdown(a:MainActivity,light:Boolean,sync:SyncState){
    var expanded by remember{mutableStateOf(false)}
    var update by remember{mutableStateOf(a.updateMessage())}
    var available by remember{mutableStateOf(a.hasUpdate())}
    var upload by remember{mutableStateOf(a.sampleSyncStatus())}
    LaunchedEffect(expanded){if(expanded){while(true){update=a.updateMessage();available=a.hasUpdate();upload=a.sampleSyncStatus();kotlinx.coroutines.delay(1000)}}}
    Box{
        CompactHeaderButton(light,"Notifications",{update=a.updateMessage();available=a.hasUpdate();upload=a.sampleSyncStatus();expanded=!expanded}){
            Box(Modifier.size(22.dp),contentAlignment=Alignment.Center){
                Icon(Icons.Default.Notifications,null,modifier=Modifier.size(18.dp),tint=if(light)Navy else WhiteIce)
                if(available||sync.failed)Box(Modifier.align(Alignment.TopEnd).size(6.dp).background(Color(0xFFFF516C),RoundedCornerShape(4.dp)))
            }
        }
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.widthIn(min=220.dp,max=290.dp)){
            Text("Latest notifications",modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
            if(available)DropdownMenuItem(text={Text(update,maxLines=4,overflow=TextOverflow.Ellipsis)},onClick={expanded=false;a.installAvailableUpdate()})
            if(sync.message.isNotEmpty())DropdownMenuItem(text={Column{Text("Master update",fontWeight=FontWeight.Medium);Text(sync.message,style=MaterialTheme.typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)}},onClick={expanded=false})
            if(upload.isNotBlank()&&upload!="Samples saved locally; ready to sync")DropdownMenuItem(text={Column{Text("Sample upload",fontWeight=FontWeight.Medium);Text(upload,style=MaterialTheme.typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)}},onClick={expanded=false})
            if(!available&&sync.message.isEmpty()&&(upload.isBlank()||upload=="Samples saved locally; ready to sync"))Text("No new notifications",modifier=Modifier.padding(16.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable private fun ColourGlideBar(a:MainActivity,page:String,light:Boolean){
    val accents=if(light)listOf(Color(0xFF087EAB),Color(0xFF16835C),Color(0xFF7653C9),Color(0xFF986809),Color(0xFFBC487C))else listOf(Color(0xFF57D8F2),Color(0xFF73E1BA),Color(0xFFB4A0FF),Color(0xFFF6CB72),Color(0xFFF6A6C5))
    val selectedIndex=navs.indexOfFirst{it.page==page||(page=="New Sample"&&it.page=="Samples")}.coerceAtLeast(0)
    var hover by remember{mutableStateOf(-1)}
    val currentPage by rememberUpdatedState(page)
    BoxWithConstraints(Modifier.navigationBarsPadding().padding(horizontal=12.dp,vertical=8.dp).fillMaxWidth()){
    Surface(modifier=Modifier.fillMaxWidth().shadow(6.dp,RoundedCornerShape(26.dp)),shape=RoundedCornerShape(26.dp),color=if(light)Color(0xFFFDFBFF).copy(alpha=.94f)else Color(0xFF1B1638).copy(alpha=.94f),border=BorderStroke(1.dp,if(light)Color.White else Color(0xFF786BA6).copy(alpha=.65f))){
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=8.dp).pointerInput(a){
            fun at(x:Float)=(x/(size.width/5f)).toInt().coerceIn(0,4)
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                val start=down.position
                var dragged=false
                var destination=at(start.x)
                down.consume()
                try{
                    while(true){
                        val event=awaitPointerEvent(PointerEventPass.Initial)
                        val change=event.changes.firstOrNull{it.id==down.id}?:break
                        destination=at(change.position.x)
                        if(kotlin.math.abs(change.position.x-start.x)>viewConfiguration.touchSlop)dragged=true
                        if(dragged)hover=destination
                        change.consume()
                        if(!change.pressed){
                            val valid=change.position.x>=-size.width*.05f&&change.position.x<=size.width*1.05f&&change.position.y>=-size.height&&change.position.y<=size.height*2f
                            hover=-1
                            if(valid&&currentPage!=navs[destination].page){
                                if(dragged)a.navigateFromRibbon(navs[destination].page)else a.navigate(navs[destination].page)
                            }
                            break
                        }
                    }
                }finally{hover=-1}
            }
        }){
            val cell=maxWidth/5
            val target=if(hover>=0)hover else selectedIndex
            val indicator=animateFloatAsState(target.toFloat(),tween(if(hover>=0)85 else 110,easing=MotionEase),label="glide indicator")
            Box(Modifier.width(cell).height(58.dp).graphicsLayer{translationX=indicator.value*cell.toPx()}.padding(horizontal=2.dp).background(if(light)Color(0xFF8A9ACB).copy(alpha=.13f)else Color(0xFFA99BEB).copy(alpha=.11f),RoundedCornerShape(18.dp)),contentAlignment=Alignment.Center){}
            // A non-window overlay is drawn in the parent layout; no popup window steals the gesture.
            Row(Modifier.fillMaxWidth()){
                navs.forEachIndexed{index,n->
                    val active=index==selectedIndex
                    val lifted=index==hover
                    val lift=animateFloatAsState(if(lifted)-8f else 0f,tween(85,easing=MotionEase),label="lift")
                    val zoom=animateFloatAsState(if(lifted)1.05f else 1f,tween(85,easing=MotionEase),label="icon lift")
                    Column(Modifier.weight(1f).semantics{selected=active;onClick{if(currentPage!=n.page)a.navigate(n.page);true}}.padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Box(Modifier.graphicsLayer{translationY=lift.value;scaleX=zoom.value;scaleY=zoom.value}.size(width=44.dp,height=34.dp).clip(RoundedCornerShape(13.dp)).background(accents[index].copy(alpha=if(active||lifted).24f else .12f)),contentAlignment=Alignment.Center){
                            NavArtwork(index,accents[index])
                        }
                        Text(n.title,style=MaterialTheme.typography.labelSmall,color=if(active)accents[index]else if(light)Color(0xFF374358)else Color(0xFFD0C9E8),fontWeight=if(active)FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
    val preview=hover
    if(preview in navs.indices){
        val cell=(maxWidth-8.dp)/5
        val popupWidth=76.dp
        val x=animateFloatAsState(preview.toFloat(),tween(85,easing=MotionEase),label="preview position")
        Surface(modifier=Modifier.align(Alignment.TopStart).graphicsLayer{translationX=(4.dp+cell*(x.value+.5f)-popupWidth/2).toPx();translationY=-66.dp.toPx()}.width(popupWidth).height(56.dp).then(if(light)Modifier.tabShadow(17)else Modifier.bubble(17)),shape=RoundedCornerShape(17.dp),color=if(light)Color(0xFFFFFAFF)else Color.Transparent,contentColor=if(light)Navy else BubbleInk,border=BorderStroke(1.dp,if(light)accents[preview].copy(alpha=.7f)else BubbleRim)){
            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){NavArtwork(preview,if(light)accents[preview]else BubbleInk);Spacer(Modifier.height(4.dp));Text(navs[preview].title,fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=if(light)accents[preview]else BubbleInk)}
        }
    }
    }
}
@Composable private fun NavArtwork(index:Int,tint:Color){
    Canvas(Modifier.size(22.dp)){
        val s=size.width/24f
        fun line(vararg coords:Float){val p=Path();p.moveTo(coords[0]*s,coords[1]*s);for(i in 2 until coords.size step 2)p.lineTo(coords[i]*s,coords[i+1]*s);drawPath(p,tint,style=Stroke(1.8f*s,cap=androidx.compose.ui.graphics.StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))}
        when(index){
            0->line(3f,11f,12f,3f,21f,11f,21f,21f,15f,21f,15f,14f,9f,14f,9f,21f,3f,21f,3f,11f)
            1->{line(3f,7f,3f,3f,7f,3f);line(17f,3f,21f,3f,21f,7f);line(21f,17f,21f,21f,17f,21f);line(7f,21f,3f,21f,3f,17f);for(x in listOf(7f,10f,14f,17f))line(x,7f,x,17f)}
            2->line(8f,3f,2f,7f,5f,12f,8f,10f,8f,21f,16f,21f,16f,10f,19f,12f,22f,7f,16f,3f,12f,6f,8f,3f)
            3->{line(12f,3f,22f,8f,12f,13f,2f,8f,12f,3f);line(2f,12f,12f,17f,22f,12f);line(2f,16f,12f,21f,22f,16f)}
            else->for(x in listOf(5f,19f))for(y in listOf(5f,19f))drawCircle(tint,2f*s,Offset(x*s,y*s),style=Stroke(1.6f*s))
        }
    }
}
@Composable private fun SyncProgressPanel(sync:SyncState,light:Boolean){
    val tint=if(sync.failed)MaterialTheme.colorScheme.error else if(light)Color(0xFF087EA0)else Color(0xFF59462E)
    Surface(modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp).bubble(16),shape=RoundedCornerShape(16.dp),color=if(light)Color.White.copy(alpha=.88f)else Color.Transparent,contentColor=if(light)Navy else BubbleInk,border=BorderStroke(1.dp,if(light)tint.copy(alpha=.35f)else BubbleRim)){
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Text(sync.message,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,maxLines=2);Text(sync.percent.toString()+"%",fontWeight=FontWeight.Bold,color=tint)}
            LinearProgressIndicator(progress={sync.percent/100f},modifier=Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(8.dp)),color=tint,trackColor=tint.copy(alpha=.16f))
            if(sync.failed)Text("Previous data retained for any failed import.",style=MaterialTheme.typography.labelSmall)
        }
    }
}
@Composable private fun Section(text:String){Text(text,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}
@Composable private fun Panel(content:@Composable ColumnScope.()->Unit){
    val light=LocalLight.current
    Card(elevation=CardDefaults.cardElevation(defaultElevation=0.dp),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=if(light)Color.White.copy(alpha=.82f) else Color.Transparent,contentColor=if(light)Color(0xFF12283D) else BubbleInk),border=BorderStroke(1.dp,if(light)Color(0xFFDCE6EF) else BubbleRim),modifier=Modifier.fillMaxWidth().then(if(light)Modifier.tabShadow(22)else Modifier.bubble(22))){
        BubbleContent{Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)}
    }
}
@Composable private fun FastListCard(content:@Composable ColumnScope.()->Unit){
    val light=LocalLight.current
    val shape=remember{RoundedCornerShape(18.dp)}
    Column(Modifier.fillMaxWidth().clip(shape).then(if(light)Modifier.background(Color(0xFFF9F7FA))else Modifier.background(BubbleGradient)).topShine(18,light).padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        CompositionLocalProvider(LocalContentColor provides BubbleInk){content()}
    }
}
@Composable private fun EmptyState(title:String,subtitle:String){
    FastListCard{
        Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.size(48.dp).background(Color(0xFFB9C5D9),RoundedCornerShape(18.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.List,null,tint=BubbleInk)}
            Spacer(Modifier.height(12.dp));Text(title,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center);Text(subtitle,fontSize=12.sp,textAlign=TextAlign.Center)
        }
    }
}
@Composable private fun SkeletonRows(){
    repeat(3){FastListCard{Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.size(48.dp).background(Color(0xFFB2B9C7),RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp)){Box(Modifier.fillMaxWidth(.7f).height(11.dp).background(Color(0xFFB2B9C7),RoundedCornerShape(4.dp)));Box(Modifier.fillMaxWidth(.45f).height(9.dp).background(Color(0xFFB2B9C7),RoundedCornerShape(4.dp)))}
    }}}
}
@Composable private fun Action(text:String,sub:String,icon:ImageVector,onClick:()->Unit){
    val light=LocalLight.current
    Surface(onClick=onClick,shape=RoundedCornerShape(13.dp),color=if(light)sampleSurface()else Color.Transparent,contentColor=if(light)Navy else BubbleInk,border=sampleBorder(),modifier=Modifier.fillMaxWidth().then(if(light)Modifier.tabShadow(13)else Modifier.bubbleFill(13))){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){TactileGlyph(icon);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(text,fontWeight=FontWeight.Medium);Text(sub,style=MaterialTheme.typography.bodySmall)};TactileGlyph(Icons.Default.KeyboardArrowRight,size=16)}
    }
}
@Composable private fun Tile(title:String,value:String,icon:ImageVector,tint:Color,modifier:Modifier,onClick:()->Unit){
    val interaction=remember{MutableInteractionSource()}
    Surface(onClick=onClick,interactionSource=interaction,modifier=modifier.tapMotion(interaction).then(if(LocalLight.current)Modifier.tabShadow(22)else Modifier.bubble(22)),shape=RoundedCornerShape(22.dp),color=if(LocalLight.current)Color.White.copy(alpha=.65f)else Color.Transparent,contentColor=if(LocalLight.current)Navy else BubbleInk,border=BorderStroke(1.dp,if(LocalLight.current)WhiteIce.copy(alpha=.25f)else BubbleRim)){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Box(Modifier.size(39.dp).raisedIcon(13).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(tint.copy(alpha=.9f),tint.copy(alpha=.65f)))).topShine(13,LocalLight.current),contentAlignment=Alignment.Center){Icon(icon,null,tint=Color.White,modifier=Modifier.size(23.dp))}
            Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis);Text(value,fontSize=23.sp,fontWeight=FontWeight.Bold,color=if(title=="Pending sync")Color(0xFF76511B)else if(LocalLight.current)Navy else BubbleInk,maxLines=1)}
        }
    }
}
@Composable private fun QuickTile(text:String,icon:ImageVector,tint:Color,modifier:Modifier,onClick:()->Unit){
    val light=LocalLight.current
    val interaction=remember{MutableInteractionSource()}
    Surface(onClick=onClick,interactionSource=interaction,modifier=modifier.tapMotion(interaction).then(if(light)Modifier.tabShadow(18)else Modifier.bubble(18)),shape=RoundedCornerShape(18.dp),color=if(light)Color.White.copy(alpha=.80f)else Color.Transparent,contentColor=if(light)Navy else BubbleInk,border=BorderStroke(1.dp,if(light)Color(0xFFD9E5EF)else BubbleRim)){
        Column(Modifier.padding(10.dp).height(84.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            Box(Modifier.size(38.dp).raisedIcon(13).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(tint,tint.copy(alpha=.75f)))).topShine(13,LocalLight.current),contentAlignment=Alignment.Center){Icon(icon,null,tint=Color.White,modifier=Modifier.size(22.dp))}
            Spacer(Modifier.height(7.dp));Text(text,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=2)
        }
    }
}

// Animated aperture drawn with simple polygons; no camera preview or bitmap while idle.
@Composable private fun ApertureArtwork(openState:()->Float,modifier:Modifier=Modifier){
    Canvas(modifier){
        val open=openState()
        val r=size.minDimension*.43f;val c=center
        drawCircle(Color(0xFF949CAC),r*1.12f)
        drawCircle(Color(0xFFF2F4F8),r*1.08f,style=Stroke(1.5.dp.toPx()))
        drawCircle(Color(0xFF161C29),r)
        drawCircle(Color(0xFF354052),r*.91f,style=Stroke(2.dp.toPx()))
        val blades=6
        for(i in 0 until blades){
            val a=i*2*kotlin.math.PI/blades+open*.72
            fun p(radius:Float,angle:Double)=Offset(c.x+radius*kotlin.math.cos(angle).toFloat(),c.y+radius*kotlin.math.sin(angle).toFloat())
            val outer=r*.87f
            val inner=r*(.045f+.67f*open)
            val points=listOf(p(inner,a),p(outer,a-.65),p(outer,a+.42),p(inner,a+1.047))
            val blade=Path().apply{moveTo(points[0].x,points[0].y);for(v in points.drop(1))lineTo(v.x,v.y);close()}
            drawPath(blade,if(i%2==0)Color(0xFF424B5B)else Color(0xFF343D4C))
            drawPath(blade,Color(0xFF181F2D),style=Stroke(1.2.dp.toPx()))
        }
        if(open>.05f){
            val half=r*.36f*open
            drawLine(Color(0xFFFA5565).copy(alpha=open),Offset(c.x-half,c.y),Offset(c.x+half,c.y),1.5.dp.toPx())
        }
    }
}

// The camera view lives inside the existing scanner card and is released on close or navigation.
@Composable private fun EmbeddedBarcodeCamera(a:MainActivity,modifier:Modifier,onCode:(String)->Unit,onError:(String)->Unit){
    val codeCallback by rememberUpdatedState(onCode)
    val errorCallback by rememberUpdatedState(onError)
    val camera=remember(a){com.journeyapps.barcodescanner.DecoratedBarcodeView(a).apply{
        setStatusText("")
        barcodeView.decoderFactory=com.journeyapps.barcodescanner.DefaultDecoderFactory()
    }}
    DisposableEffect(camera,a){
        val observer=LifecycleEventObserver{_,event->
            try{
                when(event){
                    Lifecycle.Event.ON_RESUME->camera.resume()
                    Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP->camera.pause()
                    else->Unit
                }
            }catch(e:Exception){errorCallback("Camera unavailable: "+(e.message?:"Unable to start camera"))}
        }
        camera.decodeSingle(object:com.journeyapps.barcodescanner.BarcodeCallback{
            override fun barcodeResult(result:com.journeyapps.barcodescanner.BarcodeResult){val value=result.text.orEmpty();if(value.isNotBlank())codeCallback(value)}
            override fun possibleResultPoints(points:MutableList<com.google.zxing.ResultPoint>?){}
        })
        val stateListener=object:com.journeyapps.barcodescanner.CameraPreview.StateListener{
            override fun previewSized(){}
            override fun previewStarted(){}
            override fun previewStopped(){}
            override fun cameraClosed(){}
            override fun cameraError(error:Exception){errorCallback("Camera unavailable: "+(error.message?:"Camera error"))}
        }
        camera.barcodeView.addStateListener(stateListener)
        a.lifecycle.addObserver(observer)
        onDispose{a.lifecycle.removeObserver(observer);camera.pause()}
    }
    AndroidView(factory={camera},modifier=modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BarcodeWorkspace(a:MainActivity,modifier:Modifier,masterUpdating:Boolean,listState:androidx.compose.foundation.lazy.LazyListState){
    val filters=remember{mutableStateMapOf<String,String>()}
    val fieldNames=listOf("DGN No.","Brand","MRP","Barcode / Item Code")
    var picker by remember{mutableStateOf<String?>(null)}
    var rows by remember{mutableStateOf<List<Map<String,String>>>(emptyList())}
    var selected by remember{mutableStateOf<Map<String,String>?>(null)}
    var loading by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var searched by remember{mutableStateOf(false)}
    var sequence by remember{mutableStateOf(0)}
    val aperture=remember{Animatable(0f)}
    val lensZoom=remember{Animatable(0f)}
    var transitionJob by remember{mutableStateOf<kotlinx.coroutines.Job?>(null)}
    var closing by remember{mutableStateOf(false)}
    var scanning by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    fun lookup(){
        val token=++sequence;error="";selected=null;searched=true
        if(filters.values.all{it.isBlank()}){loading=false;rows=emptyList();searched=false;return}
        loading=true
        a.searchBarcodes(filters.toMap(),{if(sequence==token){rows=it;loading=false;if(it.size==1)selected=it[0]}},{if(sequence==token){error=it;loading=false;rows=emptyList()}})
    }
    var cameraVisible by remember{mutableStateOf(false)}
    var cameraError by remember{mutableStateOf("")}
    var lastDecoded by remember{mutableStateOf(false)}
    fun closeScanner(code:String=""){
        if(!scanning||closing)return
        closing=true;transitionJob?.cancel()
        cameraVisible=false
        transitionJob=scope.launch{
            lensZoom.animateTo(0f,tween(280,easing=MotionEase))
            aperture.animateTo(0f,tween(300,easing=MotionEase))
            scanning=false;closing=false
        }
        if(code.isNotBlank()){
            filters.clear();filters["Barcode / Item Code"]=code;lookup()
        }
    }
    fun openScanner(){
        if(scanning)return
        scanning=true;closing=false;lastDecoded=false;cameraError=""
        transitionJob=scope.launch{
            lensZoom.snapTo(0f)
            aperture.animateTo(1f,tween(320,easing=MotionEase))
            kotlinx.coroutines.delay(80)
            lensZoom.animateTo(1f,tween(300,easing=MotionEase))
            cameraVisible=true
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(granted)openScanner()else cameraError="Allow camera permission to scan, or search by barcode below."
    }
    fun requestScanner(){
        if(androidx.core.content.ContextCompat.checkSelfPermission(a,android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)openScanner()
        else permission.launch(android.Manifest.permission.CAMERA)
    }
    androidx.activity.compose.BackHandler(enabled=scanning){closeScanner()}
    LaunchedEffect(masterUpdating){if(!masterUpdating&&filters.isNotEmpty())lookup()}
    LazyColumn(modifier.padding(horizontal=16.dp),state=listState,verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=12.dp)){
        item{
            val light=LocalLight.current
            val shape=RoundedCornerShape(22.dp)
            Surface(modifier=Modifier.fillMaxWidth().then(if(light)Modifier.tabShadow(22)else Modifier.bubble(22)),shape=shape,color=if(light)Color.White.copy(alpha=.90f)else Color.Transparent,contentColor=BubbleInk,border=BorderStroke(1.dp,if(light)Color(0xFFDCE6EF)else BubbleRim)){
                BoxWithConstraints(Modifier.fillMaxWidth().height(218.dp).clip(shape)){
                    if(cameraVisible){
                        EmbeddedBarcodeCamera(a,Modifier.fillMaxSize(),onCode={code->
                            if(!lastDecoded){lastDecoded=true;closeScanner(code)}
                        },onError={message->cameraError=message;closeScanner()})
                        Box(Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Color.Black.copy(alpha=.60f)).padding(horizontal=12.dp,vertical=6.dp)){
                            Text("Align barcode inside the frame",color=Color.White,fontSize=12.sp,modifier=Modifier.align(Alignment.CenterStart))
                            TextButton(onClick={closeScanner()},modifier=Modifier.align(Alignment.CenterEnd)){Text("Close",color=Color.White)}
                        }
                    }else{
                        Column(Modifier.fillMaxSize().clickable(enabled=!scanning){requestScanner()}.padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                            ApertureArtwork({aperture.value},Modifier.size(140.dp).graphicsLayer{val scale=1f+lensZoom.value*(maxOf(this@BoxWithConstraints.maxWidth.value,218f)/140f*1.8f-1f);scaleX=scale;scaleY=scale;translationY=lensZoom.value*15.dp.toPx()})
                            Text(if(scanning) " " else "Tap to scan barcode",fontWeight=FontWeight.Bold,color=BubbleInk,modifier=Modifier.graphicsLayer{alpha=1f-lensZoom.value})
                            Text(if(scanning)" " else "Camera shutter closed",style=MaterialTheme.typography.labelSmall,color=BubbleInk,modifier=Modifier.graphicsLayer{alpha=1f-lensZoom.value})
                        }
                    }
                }
            }
        }
        if(cameraError.isNotBlank())item{Panel{Text(cameraError,color=MaterialTheme.colorScheme.error)}}
        item{
            Panel{
                Section("Search barcode / Item Master")
                fieldNames.chunked(2).forEach{pair->
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        pair.forEach{f->
                            Surface(onClick={picker=f},shape=RoundedCornerShape(12.dp),color=if(LocalLight.current)sampleSurface()else Color.Transparent,border=sampleBorder(),modifier=Modifier.weight(1f).bubbleFill(12)){
                                Column(Modifier.padding(12.dp)){Text(f,fontSize=11.sp,fontWeight=FontWeight.Medium);Row(verticalAlignment=Alignment.CenterVertically){Text(filters[f].orEmpty().ifEmpty{"Select / search"},Modifier.weight(1f),fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis);TactileGlyph(Icons.Default.ArrowDropDown,size=16)}}
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){TextButton(onClick={filters.clear();sequence++;rows=emptyList();selected=null;error="";loading=false;searched=false}){Text("Clear filters")};Button(onClick={lookup()},enabled=filters.isNotEmpty(),colors=sampleButtonColors()){Text("Search")}}
            }
        }
        if(loading)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(error.isNotBlank())item{Panel{Text(error,color=MaterialTheme.colorScheme.error);TextButton(onClick={lookup()}){Text("Retry")}}}
        if(searched&&!loading&&error.isBlank())item{Text(if(rows.size>200)"200+ matches · narrow filters to see more" else rows.size.toString()+" matching items",color=if(LocalLight.current)Navy else WhiteIce,fontWeight=FontWeight.Medium)}
        if(loading&&rows.isEmpty())item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){SkeletonRows()}}
        if(searched&&!loading&&rows.isEmpty()&&error.isBlank())item{EmptyState("No matching items","Try another barcode or narrow your master filters.")}
        selected?.let{detail->item{
            Panel{
                Row(verticalAlignment=Alignment.CenterVertically){Text("Item details",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));TextButton(onClick={selected=null}){Text("Close")}}
                detail.forEach{(name,value)->if(name!="_lookup_code"){Row(Modifier.fillMaxWidth().padding(vertical=3.dp)){Text(name.replace('_',' '),Modifier.weight(1f),fontSize=12.sp);Text(value,Modifier.weight(1.2f),fontSize=13.sp,fontWeight=FontWeight.Medium)}}}
            }
        }}
        if(selected==null)items(rows.take(200),key={it["_lookup_code"].orEmpty()},contentType={"barcode-result"}){row->
            FastListCard{
                Surface(onClick={selected=row},color=Color.Transparent,contentColor=BubbleInk,modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(6.dp)){
                        Text(row["_lookup_code"].orEmpty(),fontWeight=FontWeight.Bold)
                        val description=remember(row){row.entries.filter{it.key.lowercase().replace("_","") in listOf("category1","category2","mrp","itemname","description","itemdescription")}.map{it.value}.filter{it.isNotBlank()}.joinToString(" · ")}
                        if(description.isNotBlank())Text(description,fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text("View full item details",fontSize=11.sp)
                    }
                }
            }
        }
    }
    picker?.let{field->
        var query by remember(field){mutableStateOf("")}
        var choices by remember(field){mutableStateOf<List<String>>(emptyList())}
        var busy by remember(field){mutableStateOf(true)}
        var failed by remember(field){mutableStateOf("")}
        var request by remember(field){mutableStateOf(0)}
        LaunchedEffect(field,query){
            val token=++request
            busy=true;failed=""
            kotlinx.coroutines.delay(85)
            a.barcodeOptions(field,filters.toMap(),query,{if(request==token){choices=it;busy=false}},{if(request==token){failed=it;busy=false}})
        }
        ModalBottomSheet(onDismissRequest={picker=null},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
            Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Select "+field,fontWeight=FontWeight.Bold,fontSize=19.sp)
                OutlinedTextField(value=query,onValueChange={query=it},label={Text("Search master")},singleLine=true,modifier=Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(3.dp)){if(busy)LinearProgressIndicator(Modifier.fillMaxSize())}
                if(failed.isNotBlank())Text(failed,color=MaterialTheme.colorScheme.error)
                LazyColumn(Modifier.fillMaxWidth().height(280.dp)){
                    if(!busy&&choices.isEmpty()&&failed.isBlank())item{Text("No matching master values")}
                    items(choices,key={it},contentType={"choice"}){value->
                        Row(Modifier.fillMaxWidth().height(46.dp).clickable{filters[field]=value;picker=null;lookup()}.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){Text(value,maxLines=1,overflow=TextOverflow.Ellipsis)}
                    }
                }
                if(field=="Barcode / Item Code"&&query.isNotBlank())Button(onClick={filters.clear();filters[field]=query.trim();picker=null;lookup()},modifier=Modifier.fillMaxWidth()){Text("Search barcode / item code")}
                if(choices.size>=150)Text("Type more characters to narrow results",fontSize=11.sp)
                TextButton(onClick={filters.remove(field);picker=null;lookup()}){Text("Clear "+field)}
            }
        }
    }
}

@Composable private fun Dashboard(a:MainActivity,displayName:String){
    val light=LocalLight.current
    var metrics by remember{mutableStateOf<Map<String,String>>(emptyMap())}
    LaunchedEffect(Unit){a.loadMetrics{metrics=it}}
    val now=remember{java.util.Calendar.getInstance()}
    val hour=now.get(java.util.Calendar.HOUR_OF_DAY)
    val greeting=if(hour<12)"Good morning" else if(hour<17)"Good afternoon" else "Good evening"
    Text(greeting,color=if(light)Navy.copy(alpha=.75f)else WhiteIce.copy(alpha=.75f),style=MaterialTheme.typography.bodyLarge)
    Text(displayName.ifBlank{"Your workspace"},color=if(light)Navy else WhiteIce,fontSize=30.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.SpaceBetween){
        Text(java.text.SimpleDateFormat("h:mm a",java.util.Locale.getDefault()).format(now.time),color=if(light)Navy else WhiteIce,fontSize=32.sp,fontWeight=FontWeight.Bold)
        Text(java.text.SimpleDateFormat("EEEE, d MMM",java.util.Locale.getDefault()).format(now.time),color=if(light)Navy.copy(alpha=.78f)else WhiteIce.copy(alpha=.78f),style=MaterialTheme.typography.bodySmall)
    }
    Surface(modifier=Modifier.bubble(18),shape=RoundedCornerShape(18.dp),color=if(light)Color.White.copy(alpha=.68f)else Color.Transparent,contentColor=if(light)Navy else BubbleInk,border=BorderStroke(1.dp,if(light)WhiteIce.copy(alpha=.17f)else BubbleRim)){
        Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){TactileGlyph(Icons.Default.Refresh,tint=if(light)Color(0xFF087EA0)else Color(0xFF17604C),size=19);Spacer(Modifier.width(8.dp));Text("Master sync",Modifier.weight(1f),fontWeight=FontWeight.Medium);Text(if(a.configured())"Configured" else "Setup required",color=if(light)Color(0xFF087EA0)else Color(0xFF17604C),style=MaterialTheme.typography.labelMedium)}
    }
    Surface(shape=RoundedCornerShape(24.dp),color=if(light)Color.White.copy(alpha=.72f)else Color.Transparent,border=BorderStroke(1.dp,if(light)WhiteIce.copy(alpha=.25f)else Color.Transparent)){
        Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                Tile("Total samples",metrics["samples"]?:"—",Icons.Default.List,Color(0xFF238BDB),Modifier.weight(1f)){a.navigate("Samples")}
                Tile("Vendors",metrics["vendors"]?:"—",Icons.Default.Person,Color(0xFF18B698),Modifier.weight(1f)){a.navigate("Masters")}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                Tile("Item master",metrics["items"]?:"—",Icons.Default.Search,Color(0xFF9479C9),Modifier.weight(1f)){a.navigate("Barcode")}
                Tile("Pending sync",metrics["pending"]?:"—",Icons.Default.Refresh,Color(0xFFB69A42),Modifier.weight(1f)){a.navigate("Masters")}
            }
        }
    }
    val sampleInteraction=remember{MutableInteractionSource()}
    Surface(onClick={a.navigate("New Sample")},interactionSource=sampleInteraction,modifier=Modifier.tapMotion(sampleInteraction).then(if(light)Modifier.tabShadow(24)else Modifier.bubble(24)),shape=RoundedCornerShape(24.dp),color=if(light)Color.White.copy(alpha=.95f)else Color.Transparent,contentColor=if(light)Navy else BubbleInk,border=BorderStroke(1.dp,if(light)Color(0xFFD9E5EF)else BubbleRim)){
        Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically){
            ShirtStack()
            Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text("Create new sample",fontSize=19.sp,fontWeight=FontWeight.Bold);Text("Add product, size, colour and more",style=MaterialTheme.typography.bodySmall)}
            TactileGlyph(Icons.Default.ArrowForward,tint=if(light)Color(0xFF087EA0)else Color(0xFF3B4962))
        }
    }
    Text("Quick access",fontSize=20.sp,fontWeight=FontWeight.Bold,color=if(light)Navy else WhiteIce)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        QuickTile("Scan barcode",Icons.Default.Search,Color(0xFF18A99C),Modifier.weight(1f)){a.navigate("Barcode")}
        QuickTile("Sample library",Icons.Default.List,Color(0xFF258BCF),Modifier.weight(1f)){a.navigate("Samples")}
        QuickTile("Masters & sync",Icons.Default.Refresh,Color(0xFFB69A42),Modifier.weight(1f)){a.navigate("Masters")}
    }
    Panel{
        Text("APP VERSION · "+a.versionLabel(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
        Text("What's new",fontWeight=FontWeight.Bold,fontSize=19.sp)
        Text("Silk themes · Five transitions · Notification centre",style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={a.action("update")}){Text("Check for updates")}
    }
}
@Composable private fun Masters(a:MainActivity){
    var metrics by remember{mutableStateOf<Map<String,String>>(emptyMap())}
    LaunchedEffect(Unit){a.loadMetrics{metrics=it}}
    Panel{
        Section("Backend connection");Text(if(a.configured())"Connection configured" else "Activate this device to connect")
        Action("Scan setup QR","Activate this phone",Icons.Default.Add){a.action("setup")}
        Action("Show setup QR","Share with authorised staff",Icons.Default.Share){a.action("share")}
        Action("Connection settings","URL and access key",Icons.Default.Settings){a.action("configure")}
    }
    Panel{Section("Item master");Text((metrics["items"]?:"—")+" records • "+a.masterStatus(101));OutlinedButton(colors=ButtonDefaults.outlinedButtonColors(containerColor=sampleSurface(),contentColor=MaterialTheme.colorScheme.onSurface),border=sampleBorder(),onClick={a.action("item")}){Text("Import CSV")}}
    Panel{Section("Vendor master");Text((metrics["vendors"]?:"—")+" records • "+a.masterStatus(102));OutlinedButton(onClick={a.action("vendor")}){Text("Import CSV")}}
    Button(colors=sampleButtonColors(),border=sampleBorder(),elevation=ButtonDefaults.buttonElevation(defaultElevation=3.dp,pressedElevation=3.dp,focusedElevation=3.dp,hoveredElevation=3.dp),onClick={a.action("refresh")},modifier=Modifier.fillMaxWidth()){Text("Refresh master data")}
    OutlinedButton(onClick={a.action("sync")},modifier=Modifier.fillMaxWidth()){Text("Sync pending samples")}
}
@Composable private fun Settings(a:MainActivity,light:Boolean,sync:SyncState,displayName:String,onEditName:()->Unit){
    Panel{Section("Profile");Text(displayName);TextButton(onClick=onEditName){Text("Edit name")}}
    if(!sync.active&&sync.message.isNotEmpty()){Panel{Section("Master data update");SyncProgressPanel(sync,light)}}
    SampleSyncPanel(a)
    Panel{Section("Appearance")
        var smoothDisplay by remember{mutableStateOf(a.smoothDisplayEnabled())}
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("High refresh rate");Text("Request smoother motion on supported displays",fontSize=11.sp)};Switch(checked=smoothDisplay,onCheckedChange={smoothDisplay=it;a.setSmoothDisplay(it)})}
        var themeMode by remember{mutableStateOf(a.themeMode())}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            listOf("Light" to "☀","Dark" to "☾","Adaptive" to "◐").forEach{(mode,symbol)->
                val active=themeMode==mode
                Surface(onClick={themeMode=mode;a.setThemeMode(mode)},modifier=Modifier.weight(1f).tabShadow(13),shape=RoundedCornerShape(13.dp),color=if(active)MaterialTheme.colorScheme.primaryContainer else sampleSurface(),contentColor=BubbleInk,border=BorderStroke(1.dp,if(active)MaterialTheme.colorScheme.primary else Color(0xFF9AA5B8))){
                    Column(Modifier.padding(vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(symbol,fontSize=24.sp);Text(mode,fontSize=12.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal);if(active)Text("Selected",fontSize=9.sp)}
                }
            }
        }
        if(themeMode=="Adaptive")Text("Light: 6 AM–6 PM · Dark: 6 PM–6 AM · Device local time",style=MaterialTheme.typography.bodySmall)

    }
    Panel{Section("Device setup");Action("Scan setup QR","Scan camera or import saved QR",Icons.Default.Add){a.action("setup")};Action("Import QR from gallery","Select a saved setup QR image",Icons.Default.List){a.action("setup_gallery")};Action("Tap to Share","Send or receive setup from a nearby phone",Icons.Default.Share){a.action("tap_share")};Action("Show setup QR","Share private connection",Icons.Default.Share){a.action("share")};Action("Backend settings","Manage connection",Icons.Default.Settings){a.action("configure")}}
    Panel{Section("App updates");Text(a.versionLabel());Button(colors=sampleButtonColors(),border=sampleBorder(),elevation=ButtonDefaults.buttonElevation(defaultElevation=3.dp,pressedElevation=3.dp,focusedElevation=3.dp,hoveredElevation=3.dp),onClick={a.action("update")},modifier=Modifier.fillMaxWidth()){Text("Check for updates")}}
}

@Composable private fun InlineUploadStatus(a:MainActivity){
    var status by remember{mutableStateOf(a.sampleSyncStatus())}
    LaunchedEffect(Unit){while(true){status=a.sampleSyncStatus();kotlinx.coroutines.delay(1000)}}
    Text(status,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
}
@Composable private fun LibraryPhoto(a:MainActivity,path:String){
    val bitmap by produceState<Bitmap?>(null,path){value=if(path.isBlank())null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){a.libraryThumbnail(path)}}
    val image=remember(bitmap){bitmap?.asImageBitmap()}
    if(image!=null)Image(image,"Sample photo",Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)),contentScale=ContentScale.Crop)
    else Box(Modifier.size(76.dp).background(Color(0xFFCACFDB),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.List,null,tint=BubbleInk)}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SampleLibrary(a:MainActivity,modifier:Modifier,listState:androidx.compose.foundation.lazy.LazyListState){
    val rows=remember{mutableStateListOf<Map<String,String>>()}
    var busy by remember{mutableStateOf(false)}
    var refreshing by remember{mutableStateOf(false)}
    var more by remember{mutableStateOf(true)}
    var error by remember{mutableStateOf("")}
    var generation by remember{mutableStateOf(0)}
    fun load(reset:Boolean){
        if(busy)return
        val token=++generation
        busy=true;error=""
        val before=if(reset)0L else rows.lastOrNull()?.get("localId")?.toLongOrNull()?:0L
        a.loadSamplePage(before,{data->if(generation==token){if(reset)rows.clear();rows.addAll(data);more=data.size==30;busy=false;refreshing=false}},{message->if(generation==token){busy=false;error=message}})
    }
    LaunchedEffect(Unit){load(true)}
    LaunchedEffect(listState){snapshotFlow{listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?:0}.collect{last->if(last>=rows.size-5&&rows.isNotEmpty()&&more&&!busy&&error.isBlank())load(false)}}
    PullToRefreshBox(isRefreshing=refreshing,onRefresh={if(!busy){refreshing=true;load(true)}},modifier=modifier.fillMaxSize()){
    LazyColumn(Modifier.padding(horizontal=16.dp),state=listState,contentPadding=PaddingValues(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{
            Button(onClick={a.navigate("New Sample")},colors=sampleButtonColors(),border=sampleBorder(),modifier=Modifier.fillMaxWidth()){Text("+ Add New Sample")}
            Row(verticalAlignment=Alignment.CenterVertically){Text("Sample library",color=if(LocalLight.current)Navy else WhiteIce,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));TextButton(onClick={load(true)},enabled=!busy){Text("Refresh")}}
            InlineUploadStatus(a)
        }
        items(rows,key={it["localId"].orEmpty()},contentType={"sample"}){row->
            FastListCard{
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    if(row["Photo"].orEmpty().isNotBlank())LibraryPhoto(a,row["Photo"].orEmpty())
                    Column(Modifier.weight(1f)){
                        Text(row["Design"].orEmpty(),fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(listOf(row["Vendor"],row["Brand"],row["Category"]).filter{!it.isNullOrBlank()}.joinToString(" · "),fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text("₹"+row["Rate"].orEmpty()+" · "+row["status"].orEmpty(),fontSize=12.sp)
                    }
                }
            }
        }
        if(busy)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(error.isNotBlank())item{Panel{Text(error);TextButton(onClick={load(rows.isEmpty())}){Text("Retry")}}}
        if(!busy&&more&&rows.isNotEmpty()&&error.isBlank())item{OutlinedButton(onClick={load(false)},modifier=Modifier.fillMaxWidth()){Text("Load more samples")}}
        if(busy&&rows.isEmpty())item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){SkeletonRows()}}
        if(!busy&&rows.isEmpty()&&error.isBlank())item{EmptyState("No samples yet","Create your first sample using Add New Sample.")}
    }
    }
}

@Composable private fun SampleSyncPanel(a:MainActivity){
    var status by remember{mutableStateOf(a.sampleSyncStatus())}
    LaunchedEffect(Unit){while(true){status=a.sampleSyncStatus();kotlinx.coroutines.delay(1000)}}
    Panel{Section("Sample upload");Text(status,style=MaterialTheme.typography.bodySmall);OutlinedButton(onClick={a.retrySampleSync();status=a.sampleSyncStatus()},modifier=Modifier.fillMaxWidth()){Text("Sync pending samples")}}
}
private data class Field(val title:String,val key:String,val multi:Boolean=false,val custom:Boolean=false)
private val fields=listOf(Field("Division","division"),Field("Section","section"),Field("Vendor","vendor",custom=true),Field("Product","dept"),Field("Size","category4",true,true),Field("Colour","string_desc5",true,true),Field("Style 1","category5",custom=true),Field("Style 2","string_desc1",custom=true),Field("Neck","string_desc4",custom=true),Field("Fabric","string_desc3",custom=true))
private val standardSizes=listOf("XXXS","XXS","XS","S","M","L","XL","XXL/2XL","XXXL/3XL","4XL","5XL","6XL")
private val standardColours=listOf("Black","White","Grey","Red","Blue","Navy Blue","Sky Blue","Green","Olive","Yellow","Orange","Pink","Purple","Maroon","Brown","Beige","Cream","Peach","Mustard","Teal","Lavender","Multicolour")
private fun sizeRank(x:String):Int{
    val n=x.trim().uppercase().replace(" ","")
    val canonical=when(n){"XXL","2XL"->"XXL/2XL";"XXXL","3XL"->"XXXL/3XL";else->n}
    val at=standardSizes.indexOf(canonical)
    return if(at>=0)at else 100+(n.toIntOrNull()?.coerceIn(0,1000)?:1001)
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SampleForm(a:MainActivity,modifier:Modifier){
    val values=remember{mutableStateMapOf<String,String>().apply{putAll(a.sampleDefaults())}}
    val sizes=remember{mutableStateListOf<String>()};val colours=remember{mutableStateListOf<String>()}
    var price by remember{mutableStateOf("")};var photo by remember{mutableStateOf<Bitmap?>(null)}
    var picker by remember{mutableStateOf<Field?>(null)}
    var saving by remember{mutableStateOf(false)}
    var photoMenu by remember{mutableStateOf(false)}
    var confirmClear by remember{mutableStateOf(false)}
    val scroll=rememberScrollState()
    val scope=rememberCoroutineScope()
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    val haptic=androidx.compose.ui.platform.LocalHapticFeedback.current
    fun clearAll(){
        picker=null;photoMenu=false;focus.clearFocus();a.clearSampleDraft()
        values.clear();sizes.clear();colours.clear();price="";photo=null
        scope.launch{scroll.scrollTo(0)}
    }
    val sticky=listOf("division","section","vendor","dept","category2")
    LaunchedEffect(Unit){a.beginComposeSample();a.preloadEntryOptions(values["division"].orEmpty(),values["section"].orEmpty(),values["dept"].orEmpty());a.preloadVendorSizes(values["vendor"].orEmpty());a.preloadVendorBrands(values["vendor"].orEmpty())}
    DisposableEffect(a){a.watchPhoto(Runnable{photo=a.currentPhoto()});onDispose{a.watchPhoto(null)}}
    fun apply(f:Field,x:String){
        if(values[f.key]!=x){
            values[f.key]=x
            if(f.key in listOf("division","section","vendor"))sizes.clear()
            if(f.key=="vendor"){values.remove("category2");a.preloadVendorSizes(x);a.preloadVendorBrands(x)}
            when(f.key){"division"->{values.remove("section");values.remove("vendor");values.remove("dept");values.remove("category2")};"section"->{values.remove("vendor");values.remove("dept");values.remove("category2")}}
            if(f.key in sticky){a.storeSampleDefaults(values.filterKeys{it in sticky});a.preloadEntryOptions(values["division"].orEmpty(),values["section"].orEmpty(),values["dept"].orEmpty())}
        }
    }
    fun enabled(f:Field)=!saving&&when(f.key){"division"->true;"section"->!values["division"].isNullOrEmpty();"vendor","dept"->!values["section"].isNullOrEmpty();"category2"->!values["vendor"].isNullOrEmpty();else->!values["dept"].isNullOrEmpty()}
    if(confirmClear)AlertDialog(onDismissRequest={confirmClear=false},title={Text("Clear sample form?")},text={Text("All current selections, entered details and the selected photo will be cleared. Saved samples will not be affected.")},confirmButton={TextButton(onClick={confirmClear=false;clearAll()}){Text("Clear all")}},dismissButton={TextButton(onClick={confirmClear=false}){Text("Cancel")}})
    Column(modifier.fillMaxSize().imePadding()){
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.weight(1f)){
                Text("Create sample",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,color=if(LocalLight.current)Navy else WhiteIce)
                Text("Common selections retained this session",style=MaterialTheme.typography.bodySmall,color=if(LocalLight.current)Navy else WhiteIce)
            }
            Box{
                Surface(onClick={photoMenu=true},enabled=!saving,modifier=Modifier.size(76.dp).then(if(LocalLight.current)Modifier.tabShadow(14)else Modifier.bubble(14)),shape=RoundedCornerShape(14.dp),color=if(LocalLight.current)sampleSurface()else Color.Transparent,contentColor=BubbleInk,border=sampleBorder()){
                    if(photo!=null){val image=remember(photo){photo!!.asImageBitmap()};Image(image,"Garment photo",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
                    else Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){TactileGlyph(Icons.Default.Add,"Add garment photo",tint=BubbleInk,size=24);Text("Photo (optional)",fontSize=9.sp)}
                }
                DropdownMenu(expanded=photoMenu,onDismissRequest={photoMenu=false}){
                    DropdownMenuItem(text={Text("Camera")},onClick={photoMenu=false;a.captureComposePhoto(false)})
                    DropdownMenuItem(text={Text("Gallery")},onClick={photoMenu=false;a.captureComposePhoto(true)})
                    if(photo!=null){DropdownMenuItem(text={Text("Edit photo background")},onClick={photoMenu=false;a.editComposePhoto()});DropdownMenuItem(text={Text("Remove photo")},onClick={photoMenu=false;a.removeComposePhoto()})}
                }
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.End){
            OutlinedButton(onClick={confirmClear=true},enabled=!saving&&(values.isNotEmpty()||sizes.isNotEmpty()||colours.isNotEmpty()||price.isNotEmpty()||photo!=null),border=sampleBorder(),colors=ButtonDefaults.outlinedButtonColors(contentColor=if(LocalLight.current)Navy else WhiteIce),shape=RoundedCornerShape(12.dp)){Icon(Icons.Default.Refresh,contentDescription=null,modifier=Modifier.size(17.dp));Spacer(Modifier.width(6.dp));Text("Clear all")}
        }
        InlineUploadStatus(a)
        Panel{
            Section("01 · Common selections")
            @Composable fun SelectBox(f:Field,m:Modifier=Modifier){
                val selected=if(f.key=="category4")sizes else colours
                val shown=if(f.multi)selected.joinToString(", ") else values[f.key].orEmpty()
                Surface(modifier=m.bubbleFill(12),shape=RoundedCornerShape(12.dp),color=if(LocalLight.current)sampleSurface()else Color.Transparent,contentColor=if(LocalLight.current)MaterialTheme.colorScheme.onSurface else BubbleInk,border=sampleBorder(),onClick={picker=f},enabled=enabled(f)){
                    Column(Modifier.padding(12.dp)){
                        Text(f.title,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                        Row(verticalAlignment=Alignment.CenterVertically){Text(shown.ifEmpty{"Select"},Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);TactileGlyph(Icons.Default.ArrowDropDown,size=18)}
                    }
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){SelectBox(fields[0],Modifier.weight(1f));SelectBox(fields[1],Modifier.weight(1f))}
            SelectBox(fields[2]);SelectBox(Field("Brand","category2",custom=true));SelectBox(fields[3])
            Section("02 · Item details")
            OutlinedTextField(value=values["category1"].orEmpty(),onValueChange={values["category1"]=it},label={Text("DGN No.")},singleLine=true,enabled=!saving,modifier=Modifier.fillMaxWidth())
            for(i in 4..8 step 2){Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){SelectBox(fields[i],Modifier.weight(1f));SelectBox(fields[i+1],Modifier.weight(1f))}}
            Text(sizes.size.toString()+" sizes × "+colours.size+" colour entries · "+sizes.size*colours.size+" rows",style=MaterialTheme.typography.labelSmall)
        }
        Panel{Section("03 · Pricing");OutlinedTextField(value=price,onValueChange={price=it},label={Text("Rate (INR)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,enabled=!saving,modifier=Modifier.fillMaxWidth())}
    }
    Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)){
        Button(colors=sampleButtonColors(),border=sampleBorder(),enabled=!saving,onClick={
            if(saving)return@Button
            focus.clearFocus();saving=true
            a.saveEntrySample(values.toMap(),sizes.toSet(),colours.toSet(),price){ok->
                saving=false
                if(ok){haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress);values.keys.toList().filter{it !in sticky}.forEach{values.remove(it)};sizes.clear();colours.clear();price="";photo=null}
            }
        },modifier=Modifier.fillMaxWidth().height(54.dp),shape=RoundedCornerShape(14.dp)){Text(if(saving)"Saving…" else "Save & next sample")}
    }
    }
    picker?.let{f->
        val selected=if(f.key=="category4")sizes else colours
        PickerSheet(a,f,values["division"].orEmpty(),values["section"].orEmpty(),values["dept"].orEmpty(),values["vendor"].orEmpty(),if(f.multi)selected.toSet() else emptySet(),onClose={picker=null},onSingle={haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove);apply(f,it);picker=null;focus.clearFocus()},onMulti={haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove);selected.clear();selected.addAll(it);picker=null;focus.clearFocus()})
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun PickerSheet(a:MainActivity,f:Field,division:String,section:String,dept:String,vendor:String,initial:Set<String>,onClose:()->Unit,onSingle:(String)->Unit,onMulti:(Set<String>)->Unit){
    val fixed=if(f.key=="string_desc5")standardColours else null
    val lookupField=when(f.key){"category4"->"vendor_size";"category2"->"vendor_brand";else->f.key}
    val lookupDiv=if(f.key in listOf("category4","category2"))vendor else division
    val cached=remember(f.key,division,section,dept,vendor){fixed?:a.readyEntryOptions(lookupField,lookupDiv,section,dept)}
    var options by remember{mutableStateOf<List<String>>(cached?:emptyList())}
    var loading by remember{mutableStateOf(cached==null)}
    var error by remember{mutableStateOf("")};var query by remember{mutableStateOf("")};var retry by remember{mutableStateOf(0)}
    val selected=remember{mutableStateListOf<String>().apply{addAll(initial)}}
    LaunchedEffect(f.key,vendor,retry){if(cached==null||retry>0){loading=true;error="";a.loadEntryOptions(lookupField,lookupDiv,section,dept,{options=it;loading=false},{error=it;loading=false})}}
    var indexed by remember{mutableStateOf<List<Pair<String,String>>>(emptyList())}
    LaunchedEffect(options){
        indexed=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
            val ordered=if(f.key=="category4")options.sortedWith(compareBy<String>{sizeRank(it)}.thenBy{it.lowercase()})else options
            ordered.map{it to it.lowercase(java.util.Locale.ROOT)}
        }
    }
    var filtered by remember{mutableStateOf<List<String>>(cached?:emptyList())}
    var exactMatch by remember{mutableStateOf(false)}
    var appliedQuery by remember{mutableStateOf("")}
    var filtering by remember{mutableStateOf(true)}
    LaunchedEffect(indexed,query,options){
        filtering=true
        val needle=query.trim().lowercase(java.util.Locale.ROOT)
        if(needle.isNotEmpty())kotlinx.coroutines.delay(60)
        val snapshot=indexed
        val match=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
            Pair(snapshot.asSequence().filter{needle.isEmpty()||it.second.contains(needle)}.map{it.first}.toList(),snapshot.any{it.second==needle})
        }
        filtered=match.first;exactMatch=match.second;appliedQuery=needle;filtering=false
    }
    ModalBottomSheet(onDismissRequest=onClose,containerColor=MaterialTheme.colorScheme.surface,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().padding(horizontal=20.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Select "+f.title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))}
            OutlinedTextField(value=query,onValueChange={query=it},leadingIcon={TactileGlyph(Icons.Default.Search,size=18)},placeholder={Text("Search "+f.title.lowercase())},singleLine=true,modifier=Modifier.fillMaxWidth())
            val raw=query.trim()
            val canAdd=f.custom&&!loading&&!filtering&&appliedQuery==raw.lowercase(java.util.Locale.ROOT)&&indexed.size==options.size&&error.isEmpty()&&raw.isNotEmpty()&&raw.length<=200&&!exactMatch&&selected.none{it.equals(raw,true)}&&(f.key!="string_desc5"||!raw.all{it.isDigit()}||(raw.toIntOrNull()?:0)>0)
            Box(Modifier.fillMaxWidth().height(42.dp)){if(canAdd)TextButton(onClick={
                val x=raw
                if(f.multi){
                    if(f.key=="string_desc5"&&x.all{it.isDigit()}){selected.clear();selected.add(x)}
                    else{if(f.key=="string_desc5")selected.removeAll{it.all{c->c.isDigit()}};selected.add(x)}
                    options=options+x;query=""
                }else {if(f.key=="category2")a.rememberVendorBrand(vendor,x);onSingle(x)}
            },modifier=Modifier.fillMaxWidth()){Text("Add new: "+raw,modifier=Modifier.weight(1f))}}
            Box(Modifier.fillMaxWidth().height(3.dp)){if(loading||filtering)LinearProgressIndicator(Modifier.fillMaxSize())}
            if(error.isNotEmpty()){Text(error,color=MaterialTheme.colorScheme.error);TextButton(onClick={retry++}){Text("Retry")}} else Text(if(f.key=="category4"&&options.isEmpty())"No sizes found for this vendor. Type a size to add it." else filtered.size.toString()+" options",style=MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.fillMaxWidth().height(280.dp)){
                items(filtered,key={it},contentType={"option"}){x->
                    val checked=x in selected
                    Row(Modifier.fillMaxWidth().height(48.dp).background(if(checked)MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).clickable{if(f.multi){if(checked)selected.remove(x) else{if(f.key=="string_desc5")selected.removeAll{it.all{c->c.isDigit()}};selected.add(x)}}else onSingle(x)}.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(x,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(f.multi)Checkbox(checked=checked,onCheckedChange=null)else Icon(Icons.Default.KeyboardArrowRight,null,modifier=Modifier.size(16.dp))
                    }
                }
            }
            if(f.multi){Text(selected.joinToString(", "),style=MaterialTheme.typography.bodySmall);Button(colors=sampleButtonColors(),border=sampleBorder(),onClick={onMulti((if(f.key=="category4")selected.sortedBy{sizeRank(it)}else selected.toList()).toSet())},modifier=Modifier.fillMaxWidth()){Text("Apply ("+selected.size+")")}}
        }
    }
}

@Composable private fun Connection(a:MainActivity){
    var url by remember{mutableStateOf(a.connectionUrl())};var secret by remember{mutableStateOf("")};var reveal by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    Panel{
        Section("Private backend settings")
        Text("Connect to your Apps Script deployment. Leave the access key blank to keep the existing key.",style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(value=url,onValueChange={url=it;error=""},label={Text("Deployment URL")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(value=secret,onValueChange={secret=it;error=""},label={Text("Access key")},modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=if(reveal)VisualTransformation.None else PasswordVisualTransformation(),trailingIcon={TextButton(onClick={reveal=!reveal}){Text(if(reveal)"Hide" else "Show")}})
        if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
        Button(colors=sampleButtonColors(),border=sampleBorder(),elevation=ButtonDefaults.buttonElevation(defaultElevation=3.dp,pressedElevation=3.dp,focusedElevation=3.dp,hoveredElevation=3.dp),onClick={if(a.saveConnection(url.trim(),secret)){a.navigate("Masters")}else error="Enter a valid Apps Script URL and access key (32+ characters)."},modifier=Modifier.fillMaxWidth()){Text("Save connection")}
        TextButton(onClick={a.navigate("Masters")}){Text("Cancel")}
    }
}
@Composable private fun Notifications(a:MainActivity){
    Panel{Section("What's new");Text(a.versionLabel());Text("Silk-inspired light and dark backgrounds, selectable transitions, folded-shirt artwork and refined connection settings.")}
    Panel{Section("App updates");Text(a.updateMessage());Button(colors=sampleButtonColors(),border=sampleBorder(),elevation=ButtonDefaults.buttonElevation(defaultElevation=3.dp,pressedElevation=3.dp,focusedElevation=3.dp,hoveredElevation=3.dp),onClick={a.action("update")},modifier=Modifier.fillMaxWidth()){Text("Check for updates")};if(a.hasUpdate())OutlinedButton(onClick={a.installAvailableUpdate()}){Text("Download & install")}}
}