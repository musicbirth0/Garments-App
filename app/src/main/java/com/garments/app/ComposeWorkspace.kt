package com.garments.app
import android.graphics.Bitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
    private class Session(initial:ScreenState){var screen by mutableStateOf(initial);val sync=mutableStateOf(SyncState(0,"",false,false));val notices=kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity=8,onBufferOverflow=kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)}
    @JvmStatic fun syncProgress(activity:MainActivity,percent:Int,message:String,active:Boolean,failed:Boolean){sessions[activity]?.sync?.value=SyncState(percent,message,active,failed)}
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
                primary=Color(0xFF845215), onPrimary=Color.White, background=Color(0xFFF8F2EA), surface=Color(0xFFFFFAF4), onSurface=Color(0xFF30261F), surfaceVariant=Color(0xFFF1E6D8),secondaryContainer=Color(0xFFF4DFC1)
            ) else darkColorScheme(
                primary=Color(0xFFF3C57B), onPrimary=Color(0xFF271B0B), background=Color(0xFF191817), surface=Color(0xFF262423), onSurface=Color(0xFFFFF8EC), surfaceVariant=Color(0xFF36312D),secondaryContainer=Color(0xFF594328)
            )) {
                Workspace(activity,screen.page,screen.light,screen.revision,session.sync,screen.ribbon,session.notices)
            }
        }
    }
}
@Composable private fun Modifier.tapMotion(source:MutableInteractionSource):Modifier{
    val pressed by source.collectIsPressedAsState()
    val scale=animateFloatAsState(if(pressed).97f else 1f,tween(110,easing=MotionEase),label="tap")
    return this.graphicsLayer{scaleX=scale.value;scaleY=scale.value}
}
private val Champagne=Color(0xFFE3C99B)
private val Pearl=Color(0xFFE8E5E3)
private val BubbleInk=Color(0xFF30261F)
private val BubbleRim=Color(0xFFF7EDDD)
private val BubbleGradient=Brush.horizontalGradient(listOf(Color(0xFFF6ECE0),Color(0xFFF9F4EE)))
@Composable private fun Modifier.bubble(radius:Int):Modifier=this.clip(RoundedCornerShape(radius.dp)).background(BubbleGradient)
@Composable private fun Modifier.bubbleFill(radius:Int):Modifier=if(LocalLight.current)this else this.bubble(radius)
@Composable private fun BubbleContent(content:@Composable ()->Unit){
    if(LocalLight.current)content()
    else MaterialTheme(colorScheme=remember{lightColorScheme(primary=Color(0xFF774C16),onPrimary=Color.White,background=Pearl,onBackground=BubbleInk,surface=Pearl,onSurface=BubbleInk,surfaceVariant=Color(0xFFE4E8F1),onSurfaceVariant=Color(0xFF48424A),outline=Color(0xFF78859A),secondaryContainer=Color(0xFFE2D4BF),onSecondaryContainer=BubbleInk,error=Color(0xFF9A2424))}){
        CompositionLocalProvider(LocalContentColor provides BubbleInk){content()}
    }
}
@Composable private fun TactileGlyph(icon:ImageVector,description:String?=null,tint:Color=MaterialTheme.colorScheme.primary,size:Int=20){
    Box(Modifier.size((size+8).dp),contentAlignment=Alignment.Center){
        Icon(icon,description,tint=tint,modifier=Modifier.size(size.dp))
    }
}
@Composable private fun sampleSurface()=if(LocalLight.current)Color(0xFFFFFAF5).copy(alpha=.90f)else Color(0xFFF6EDE0)
@Composable private fun sampleBorder()=BorderStroke(1.dp,if(LocalLight.current)Color(0xFFE6D7C3)else Color(0xFF9AA5B8))
@Composable private fun sampleButtonColors()=ButtonDefaults.buttonColors(containerColor=sampleSurface(),contentColor=if(LocalLight.current)MaterialTheme.colorScheme.onSurface else BubbleInk)
private fun Modifier.tabShadow(radius:Int):Modifier=this.clip(RoundedCornerShape(radius.dp))
private data class Nav(val page:String,val title:String,val icon:ImageVector)
private val navs=listOf(Nav("Home","Home",Icons.Default.Home),Nav("New Sample","Create",Icons.Default.Add),Nav("Scan","Scan",Icons.Default.Search),Nav("Barcode","Barcode",Icons.Default.Search),Nav("More","Settings",Icons.Default.Settings))
private val WhiteIce=Color(0xFFF2FAFF)
private val Mint=Color(0xFFEAC07B)
private val Navy=Color(0xFF29231F)
private val LocalLight=compositionLocalOf{false}
@Composable private fun BackgroundPlate(light:Boolean,home:Boolean){
    Image(painterResource(if(light)R.drawable.satin0 else R.drawable.satin1),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
    Box(Modifier.fillMaxSize().background((if(light)Color(0xFFFFFAF5) else Color(0xFF100F11)).copy(alpha=if(home).16f else .52f)))
}

// A short, deterministic intro. Progress represents the intro sequence, not master synchronization.
@Composable private fun FabricStartup(name:String,light:Boolean,onDone:()->Unit){
    val timeline=remember{Animatable(0f)}
    val complete by rememberUpdatedState(onDone)
    LaunchedEffect(Unit){
        timeline.animateTo(1f,tween(110,easing=androidx.compose.animation.core.LinearEasing))
        complete()
    }
    Box(Modifier.fillMaxSize().background(if(light)Color(0xFFFBF3E7)else Color(0xFF191817))){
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
                    drawPath(cloth,Brush.linearGradient(listOf(Color(0xFFC99855),Color(0xFFF9E5BE),Color(0xFF9A6B30)),start=Offset(x-hw,y-hh),end=Offset(x+hw,y+hh)))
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
@OptIn(ExperimentalMaterial3Api::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun Workspace(a:MainActivity,page:String,light:Boolean,revision:Int,sync:androidx.compose.runtime.State<SyncState>,ribbon:Boolean,notices:kotlinx.coroutines.flow.Flow<String>){
    val snackbar=remember{SnackbarHostState()}
    val pageScroll=remember{mutableMapOf<String,androidx.compose.foundation.ScrollState>()}
    val libraryScroll=remember{androidx.compose.foundation.lazy.LazyListState()}
    val barcodeScroll=remember{androidx.compose.foundation.lazy.LazyListState()}
    LaunchedEffect(notices){notices.collectLatest{message->snackbar.currentSnackbarData?.dismiss();snackbar.showSnackbar(message,duration=SnackbarDuration.Short)}}
    var displayName by remember{mutableStateOf(a.userName())}
    var editName by remember{mutableStateOf(false)}

    if(displayName.isBlank()||editName){
        var draft by remember(editName){mutableStateOf(displayName)}
        AlertDialog(onDismissRequest={if(displayName.isNotBlank())editName=false},title={Text(if(displayName.isBlank())"Welcome to Cloth ’O’ Fit" else "Edit your name")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Enter your name to personalize your workspace.");OutlinedTextField(value=draft,onValueChange={draft=it.take(80)},label={Text("Full name")},singleLine=true)}},confirmButton={TextButton(enabled=draft.isNotBlank(),onClick={if(a.saveUserName(draft)){displayName=a.userName();editName=false}}){Text("Continue")}},dismissButton={if(displayName.isNotBlank())TextButton(onClick={editName=false}){Text("Cancel")}})
    }
    if(displayName.isBlank()){Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background));return}
    LaunchedEffect(a){
        withFrameNanos { }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
            val legacy=a.getSharedPreferences("studio_seasons",0)
            if(!legacy.getBoolean("shortcuts_repaired_55",false)){
                runCatching{
                    a.repairOldShortcuts()
                    legacy.edit().clear().putBoolean("shortcuts_repaired_55",true).apply()
                }.onFailure{android.util.Log.w("ClothOFit","Legacy shortcut unavailable",it)}
            }
        }
    }
    val atmosphere=rememberAtmosphere(a)
    val homeScroll=pageScroll.getOrPut("Home"){androidx.compose.foundation.ScrollState(0)}
    CompositionLocalProvider(LocalLight provides light,LocalAtmosphere provides atmosphere){
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
        androidx.activity.compose.BackHandler(enabled=page!="Home"){a.backPage()}
            if(atmosphere.index==14)BackgroundPlate(light,page=="Home")
            else AtmosphereBackdrop(a,atmosphere,light,page=="Home",homeScroll)
            Scaffold(
                snackbarHost={SnackbarHost(snackbar){data->Snackbar(snackbarData=data,containerColor=if(data.visuals.message.contains("Sample saved"))Color(0xFF246747) else if(light)Color(0xFF40332A)else Pearl,contentColor=if(light||data.visuals.message.contains("Sample saved"))Color.White else BubbleInk,shape=RoundedCornerShape(14.dp))}},
                topBar={Column{
                    val main=page=="Home"||page=="More"
                    Row(Modifier.fillMaxWidth().statusBarsPadding().height(55.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                        if(main)StudioMark(if(page=="Home")0 else 5,28)
                        else IconButton(onClick={a.backPage()}){Icon(Icons.Default.ArrowBack,"Back")}
                        Spacer(Modifier.width(7.dp))
                        Text(when(page){"Home"->"Cloth O Fit";"More"->"Settings";"New Sample"->"Create Sample";"Scan"->"Scan barcode";"Barcode"->"Barcode Master";"Masters"->"Sync Centre";else->page},Modifier.weight(1f),textAlign=if(main)TextAlign.Start else TextAlign.Center,fontWeight=FontWeight.Bold,fontSize=if(main)22.sp else 19.sp)
                        if(page=="Home")NotificationDropdown(a,light,sync.value)
                        else if(page=="Barcode")IconButton(onClick={a.navigate("Scan")}){NavArtwork(2,studioInk())}
                        else Spacer(Modifier.width(48.dp))
                    }
                    if(sync.value.active)LinearProgressIndicator(progress={sync.value.percent.coerceIn(0,100)/100f},modifier=Modifier.fillMaxWidth().height(2.dp))
                }},
                bottomBar={ColourGlideBar(a,page,light)},
                containerColor=Color.Transparent,
                contentColor=if(light)Navy else WhiteIce
            ){padding->
                // Keep the scaffold mounted; only the inner destination changes.
                // One consistent page entrance. Draw-phase animation only; no outgoing page composition.
                val motion=remember(page){Animatable(0f)}
                LaunchedEffect(page){motion.animateTo(1f,tween(110,easing=CubicBezierEasing(.2f,0f,0f,1f)))}
                key(page,revision){
                    val frame=Modifier.padding(padding).fillMaxSize().graphicsLayer{
                        translationY=(1f-motion.value)*3.dp.toPx()
                        alpha=.88f+.12f*motion.value
                    }
                    when(page){
                        "More"->Settings(a,light,sync.value,displayName,frame){editName=true}
                        "New Sample"->SampleForm(a,frame)
                        "Barcode","Scan"->BarcodeWorkspace(a,frame,sync.value.active,barcodeScroll,page=="Scan")
                        "Samples"->SampleLibrary(a,frame,libraryScroll)
                        else->Column(frame.verticalScroll(pageScroll.getOrPut(page){androidx.compose.foundation.ScrollState(0)}).padding(horizontal=12.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            when(page){"Home"->Dashboard(a,displayName);"Masters"->Masters(a);"Notifications"->Notifications(a);"Connection"->Connection(a);else->Dashboard(a,displayName)}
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
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(if(light)Color(0xFFF5E6D2)else Color(0xFF383028)),contentAlignment=Alignment.Center){content()}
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
                Icon(Icons.Default.Notifications,null,modifier=Modifier.size(20.dp),tint=brass())
                if(available||sync.failed)Box(Modifier.align(Alignment.TopEnd).size(6.dp).background(Color(0xFFFF516C),RoundedCornerShape(4.dp)))
            }
        }
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.widthIn(min=220.dp,max=290.dp)){
            Text("Latest notifications",modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
            DropdownMenuItem(text={Text("Refresh masters")},onClick={expanded=false;a.action("refresh")})
            DropdownMenuItem(text={Text("Switch theme")},onClick={expanded=false;a.action("theme")})
            if(available)DropdownMenuItem(text={Text(update,maxLines=4,overflow=TextOverflow.Ellipsis)},onClick={expanded=false;a.installAvailableUpdate()})
            if(sync.message.isNotEmpty())DropdownMenuItem(text={Column{Text("Master update",fontWeight=FontWeight.Medium);Text(sync.message,style=MaterialTheme.typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)}},onClick={expanded=false})
            if(upload.isNotBlank()&&upload!="Samples saved locally; ready to sync")DropdownMenuItem(text={Column{Text("Sample upload",fontWeight=FontWeight.Medium);Text(upload,style=MaterialTheme.typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)}},onClick={expanded=false})
            if(!available&&sync.message.isEmpty()&&(upload.isBlank()||upload=="Samples saved locally; ready to sync"))Text("No new notifications",modifier=Modifier.padding(16.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable private fun ColourGlideBar(a:MainActivity,page:String,light:Boolean){
    val accents=remember(light){List(5){if(light)Color(0xFF865317)else Color(0xFFF6CE8D)}}
    val selectedIndex=navs.indexOfFirst{it.page==if(page in listOf("Masters","Connection","Samples","Notifications"))"More" else page}
    var hover by remember{mutableStateOf(-1)}
    val currentPage by rememberUpdatedState(page)
    BoxWithConstraints(Modifier.navigationBarsPadding().padding(horizontal=9.dp,vertical=7.dp).fillMaxWidth()){
    Surface(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(32.dp),border=BorderStroke(1.dp,if(light)PearlEdge else MidnightEdge),color=seasonTint(if(light)Color(0xCCFFF9F3)else Color(0xCB312D2B))){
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
            val indicator=animateFloatAsState(target.toFloat(),tween(if(hover>=0)100 else 110,easing=MotionEase),label="glide indicator")
            Box(Modifier.width(cell).height(58.dp).graphicsLayer{translationX=indicator.value*cell.toPx()}.padding(horizontal=2.dp).background(if(light)Color(0xFFC58B34).copy(alpha=.13f)else Color(0xFFE4AC5D).copy(alpha=.11f),RoundedCornerShape(18.dp)),contentAlignment=Alignment.Center){}
            // A non-window overlay is drawn in the parent layout; no popup window steals the gesture.
            Row(Modifier.fillMaxWidth()){
                navs.forEachIndexed{index,n->
                    val active=index==selectedIndex
                    val lifted=index==hover
                    val lift=animateFloatAsState(if(lifted)-8f else 0f,tween(110,easing=MotionEase),label="lift")
                    val zoom=animateFloatAsState(if(lifted)1.05f else 1f,tween(110,easing=MotionEase),label="icon lift")
                    Column(Modifier.weight(1f).semantics{selected=active;onClick{if(currentPage!=n.page)a.navigate(n.page);true}}.padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Box(Modifier.graphicsLayer{translationY=lift.value;scaleX=zoom.value;scaleY=zoom.value}.then(if(index==2)Modifier.offset(y=(-7).dp).size(52.dp).background(Gold,RoundedCornerShape(50))else Modifier.size(25.dp)),contentAlignment=Alignment.Center){
                            if(index==4) Icon(Icons.Default.Settings,null,tint=if(active)brass()else studioInk()) else NavArtwork(index,if(index==2)Color.White else if(active)brass() else studioInk())
                        }
                        if(index!=2)Text(n.title,fontSize=11.sp,color=if(active)brass()else studioInk(),fontWeight=if(active)FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
    val preview=hover
    if(preview in navs.indices){
        val cell=(maxWidth-8.dp)/5
        val popupWidth=76.dp
        val x=animateFloatAsState(preview.toFloat(),tween(110,easing=MotionEase),label="preview position")
        Surface(modifier=Modifier.align(Alignment.TopStart).graphicsLayer{translationX=(4.dp+cell*(x.value+.5f)-popupWidth/2).toPx();translationY=-66.dp.toPx()}.width(popupWidth).height(56.dp).then(if(light)Modifier.tabShadow(17)else Modifier.bubble(17)),shape=RoundedCornerShape(17.dp),color=if(light)Color(0xFFFFFAFF)else Color.Transparent,contentColor=if(light)Navy else BubbleInk,border=BorderStroke(1.dp,if(light)accents[preview].copy(alpha=.7f)else BubbleRim)){
            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){NavArtwork(preview,if(light)accents[preview]else BubbleInk);Spacer(Modifier.height(4.dp));Text(navs[preview].title,fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=if(light)accents[preview]else BubbleInk)}
        }
    }
    }
}
@Composable private fun NavArtwork(index:Int,tint:Color,dimension:Int=22){
    Canvas(Modifier.size(dimension.dp)){
        val s=size.width/24f
        fun line(vararg coords:Float){val p=Path();p.moveTo(coords[0]*s,coords[1]*s);for(i in 2 until coords.size step 2)p.lineTo(coords[i]*s,coords[i+1]*s);drawPath(p,tint,style=Stroke(1.8f*s,cap=androidx.compose.ui.graphics.StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))}
        when(index){
            0->line(3f,11f,12f,3f,21f,11f,21f,21f,15f,21f,15f,14f,9f,14f,9f,21f,3f,21f,3f,11f)
            1->{drawCircle(tint,9f*s,style=Stroke(1.7f*s));line(7f,12f,17f,12f);line(12f,7f,12f,17f)}
            2->{line(3f,7f,3f,3f,7f,3f);line(17f,3f,21f,3f,21f,7f);line(21f,17f,21f,21f,17f,21f);line(7f,21f,3f,21f,3f,17f);line(3f,12f,21f,12f)}
            3->for(x in listOf(3f,6f,10f,12f,16f,21f))line(x,4f,x,20f)
            else->for(x in listOf(5f,19f))for(y in listOf(5f,19f))drawCircle(tint,2f*s,Offset(x*s,y*s),style=Stroke(1.6f*s))
        }
    }
}
@Composable private fun Section(text:String){Text(text,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}
@Composable private fun Panel(content:@Composable ColumnScope.()->Unit){
    val light=LocalLight.current
    Card(elevation=CardDefaults.cardElevation(defaultElevation=0.dp),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=if(light)Color.White.copy(alpha=.82f) else Color.Transparent,contentColor=if(light)Color(0xFF30261F) else BubbleInk),border=BorderStroke(1.dp,if(light)Color(0xFFE6D9C9) else BubbleRim),modifier=Modifier.fillMaxWidth().then(if(light)Modifier.tabShadow(22)else Modifier.bubble(22))){
        BubbleContent{Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)}
    }
}
@Composable private fun FastListCard(content:@Composable ColumnScope.()->Unit){
    val light=LocalLight.current
    val shape=remember{RoundedCornerShape(15.dp)}
    Column(Modifier.fillMaxWidth().trimSeason(20).clip(shape).background(seasonBrush(if(light)Porcelain else Graphite)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        CompositionLocalProvider(LocalContentColor provides studioInk()){content()}
    }
}
@Composable private fun EmptyState(title:String,subtitle:String){
    FastListCard{
        Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.size(48.dp).background(Color(0xFFE2D4BF),RoundedCornerShape(18.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.List,null,tint=BubbleInk)}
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
private val Gold=Brush.linearGradient(listOf(Color(0xFFFFECCA),Color(0xFFD5A254),Color(0xFF88531F),Color(0xFFEECA8B)))
// Elevation can bleed through translucent faces. Use a single gradient rim.
private val PearlEdge=Brush.linearGradient(listOf(Color(0xB3FFFFFF),Color(0x50FFFFFF),Color(0x29785031)))
private val MidnightEdge=Brush.linearGradient(listOf(Color(0x60FFFFFF),Color(0x21FFFFFF),Color(0x34D6BD9F)))
private val Cream=Brush.linearGradient(listOf(Color(0xCEFFFCFA),Color(0x68F9E9D8),Color(0xABFFF9F1)))
private val Porcelain=Brush.linearGradient(listOf(Color(0xF5FFFCFA),Color(0xE8F7EEE6),Color(0xEDFFFBF6)))
private val Graphite=Brush.linearGradient(listOf(Color(0xE94B4544),Color(0xE52D292A),Color(0xE73E3938)))
@Composable private fun studioInk()=if(LocalLight.current)Color(0xFF111215) else Color(0xFFFFF9F0)
@Composable private fun brass()=if(LocalLight.current)Color(0xFF8B540F) else Color(0xFFFFD897)
@Composable private fun StudioMark(index:Int,dpSize:Int=28,tint:Color=brass()){
    when(index){
        1->Box(Modifier.size(dpSize.dp).background(Gold,RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.Add,null,tint=Color.White)}
        2,3->Box(Modifier.size(dpSize.dp),contentAlignment=Alignment.Center){NavArtwork(index,tint,dpSize)}
        4->Canvas(Modifier.size(dpSize.dp)){
            val u=size.width/32f
            val p=Path().apply{
                moveTo(12*u,24*u);cubicTo(1*u,25*u,0f,13*u,7*u,12*u)
                cubicTo(9*u,2*u,23*u,3*u,25*u,12*u)
                cubicTo(33*u,13*u,31*u,25*u,20*u,24*u)
                moveTo(16*u,26*u);lineTo(16*u,15*u);moveTo(12*u,19*u);lineTo(16*u,15*u);lineTo(20*u,19*u)
            }
            drawPath(p,tint,style=Stroke(2*u,cap=androidx.compose.ui.graphics.StrokeCap.Round))
        }
        5->Icon(Icons.Default.Settings,null,tint=tint,modifier=Modifier.size(dpSize.dp))
        else->Canvas(Modifier.size(width=(dpSize*1.45f).dp,height=dpSize.dp)){
            val u=size.width/46f
            val p=Path().apply{
                moveTo(18*u,8*u);cubicTo(18*u,0f,30*u,1*u,27*u,9*u)
                lineTo(23*u,13*u);lineTo(23*u,15*u);lineTo(44*u,27*u)
                lineTo(2*u,27*u);lineTo(23*u,15*u)
            }
            drawPath(p,tint,style=Stroke(width=2*u,cap=androidx.compose.ui.graphics.StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}
@Composable private fun StudioSurface(m:Modifier=Modifier,featured:Boolean=false,press:(()->Unit)?=null,content:@Composable ()->Unit){
    val light=LocalLight.current
    val shape=RoundedCornerShape(17.dp)
    val brush=seasonBrush(if(!light)Graphite else if(featured)Cream else Porcelain)
    Box(m.then(if(featured)Modifier else Modifier.trimSeason()).clip(shape).background(brush).border(1.dp,seasonEdge(),shape).then(if(press!=null)Modifier.clickable(onClick=press)else Modifier)){
        CompositionLocalProvider(LocalContentColor provides studioInk()){content()}
    }
}
@Composable private fun StudioAction(index:Int,title:String,sub:String,m:Modifier,press:()->Unit){
    StudioSurface(m,index==1,press){
        Column(Modifier.fillMaxWidth().padding(horizontal=17.dp,vertical=15.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
            StudioMark(index,33)
            Spacer(Modifier.height(3.dp))
            Text(title,fontSize=14.sp,lineHeight=17.sp,fontWeight=FontWeight.Bold)
            Text(sub,fontSize=12.sp,lineHeight=15.sp)
        }
    }
}
@Composable private fun StudioCount(index:Int,title:String,value:String,m:Modifier,press:()->Unit){
    StudioSurface(m,false,press){
        Column(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=11.dp)){
            StudioMark(index,20)
            Spacer(Modifier.height(6.dp))
            Text(value,fontWeight=FontWeight.Bold,fontSize=16.sp,maxLines=1)
            Text(title,fontSize=10.sp,lineHeight=12.sp)
        }
    }
}
@Composable private fun GarmentBanner(){
    Box(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(14.dp))){
        Image(painterResource(R.drawable.silk),null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
        Image(painterResource(R.drawable.rack),null,Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(151.dp),contentScale=ContentScale.FillBounds)
        val base=if(LocalLight.current)Color(0xFFF6E9DB)else Color(0xFF161619)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to base.copy(alpha=.4f),.44f to base.copy(alpha=.91f),.66f to base.copy(alpha=0f))))
        Column(Modifier.align(Alignment.BottomStart).padding(13.dp)){
            Text("Create Sample",fontWeight=FontWeight.Bold,fontSize=18.sp,color=studioInk())
            Text("Add a new garment sample",fontSize=12.sp,color=studioInk())
        }
    }
}
@Composable private fun Fold(title:String,index:Int,sub:String="",initial:Boolean=false,expand:Int=0,content:@Composable ColumnScope.()->Unit){
    var open by remember{mutableStateOf(initial)}
    LaunchedEffect(expand){if(expand>0)open=true}
    StudioSurface(Modifier.fillMaxWidth()){
        Column{
            Row(Modifier.fillMaxWidth().clickable{open=!open}.heightIn(min=if(sub.isBlank())44.dp else 64.dp).padding(horizontal=14.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                StudioMark(index,21)
                Column(Modifier.weight(1f)){
                    Text(title,fontWeight=FontWeight.Bold,fontSize=14.sp)
                    if(sub.isNotEmpty())Text(sub,fontSize=12.sp,lineHeight=15.sp)
                }
                Icon(Icons.Default.KeyboardArrowRight,if(open)"Collapse" else "Expand",Modifier.size(19.dp).graphicsLayer{rotationZ=if(open)-90f else if(sub.isEmpty())90f else 0f})
            }
            if(open)Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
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
@Composable private fun EmbeddedBarcodeCamera(a:MainActivity,modifier:Modifier,torch:Boolean,onCode:(String)->Unit,onError:(String)->Unit){
    val codeCallback by rememberUpdatedState(onCode)
    val errorCallback by rememberUpdatedState(onError)
    val camera=remember(a){com.journeyapps.barcodescanner.DecoratedBarcodeView(a).apply{
        setStatusText("")
        barcodeView.decoderFactory=com.journeyapps.barcodescanner.DefaultDecoderFactory()
    }}
    LaunchedEffect(torch,camera){if(torch)camera.setTorchOn()else camera.setTorchOff()}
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
        camera.decodeContinuous(object:com.journeyapps.barcodescanner.BarcodeCallback{
            override fun barcodeResult(result:com.journeyapps.barcodescanner.BarcodeResult){val value=result.text.orEmpty();if(value.isNotBlank()&&!value.contains("cloth-o-fit-setup"))codeCallback(value)}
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
        onDispose{a.lifecycle.removeObserver(observer);camera.barcodeView.stopDecoding();camera.pause()}
    }
    AndroidView(factory={camera},modifier=modifier)
}
@OptIn(ExperimentalMaterial3Api::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun BarcodeWorkspace(a:MainActivity,modifier:Modifier,masterUpdating:Boolean,listState:androidx.compose.foundation.lazy.LazyListState,autoScan:Boolean){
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
    var resultPage by remember{mutableStateOf(0)}
    fun lookup(page:Int=0){
        resultPage=page
        val token=++sequence;error="";selected=null;searched=true
        
        loading=true
        a.searchBarcodes(if(page==0)filters.toMap() else filters.toMap()+("_offset" to (page*200).toString()),{if(sequence==token){rows=it;loading=false;if(page==0&&it.size==1&&filters.isNotEmpty())selected=it[0]}},{if(sequence==token){error=it;loading=false;rows=emptyList()}})
    }
    var cameraVisible by remember{mutableStateOf(false)}
    var cameraError by remember{mutableStateOf("")}
    val recent=remember{mutableStateListOf<String>()}
    var continuous by remember{mutableStateOf(true)}
    var torch by remember{mutableStateOf(false)}
    var sound by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    var vibrate by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(true)}
    var lastRead by remember{mutableStateOf("")}
    val lastSeen=remember{longArrayOf(0L)}
    val feedback=androidx.compose.ui.platform.LocalHapticFeedback.current
    fun selectScan(code:String){
        filters.clear();filters["Barcode / Item Code"]=code;lookup()
    }
    var lastDecoded by remember{mutableStateOf(false)}
    var phrase by remember{mutableStateOf("")}
    fun closeScanner(code:String=""){
        if(!scanning||closing)return
        closing=true;transitionJob?.cancel()
        cameraVisible=false;torch=false
        transitionJob=scope.launch{
            lensZoom.animateTo(0f,tween(110,easing=MotionEase))
            aperture.animateTo(0f,tween(110,easing=MotionEase))
            scanning=false;closing=false
        }
        if(code.isNotBlank()){
            phrase="";filters.clear();filters["Barcode / Item Code"]=code;lookup()
        }
    }
    fun openScanner(){
        if(scanning)return
        lastRead="";scanning=true;closing=false;lastDecoded=false;cameraError=""
        transitionJob=scope.launch{
            lensZoom.snapTo(0f)
            aperture.animateTo(1f,tween(110,easing=MotionEase))
            lensZoom.animateTo(1f,tween(110,easing=MotionEase))
            cameraVisible=true
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(granted)openScanner()else cameraError="Allow camera permission to scan, or use Browse."
    }
    fun requestScanner(){
        if(androidx.core.content.ContextCompat.checkSelfPermission(a,android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)openScanner()
        else permission.launch(android.Manifest.permission.CAMERA)
    }
    LaunchedEffect(Unit){if(autoScan){listState.scrollToItem(0);requestScanner()}}
    androidx.activity.compose.BackHandler(enabled=scanning){closeScanner()}
    
    var total by remember{mutableStateOf("")}
    var menuOpen by remember{mutableStateOf(false)}
    val garments=remember{linkedMapOf("All garments" to "","Shirts" to "shirt","Trousers" to "trouser|pant|jean|chino|legging","Jackets" to "jacket|blazer|coat","Dresses" to "dress|gown|frock","Kurtas" to "kurt","Shorts" to "shorts|bermuda","T-shirts" to "t-shirt|tshirt|t shirt|tee ")}
    LaunchedEffect(masterUpdating){if(!masterUpdating)a.barcodeTotal{total=it}}
    var refine by remember{mutableStateOf(false)}
    LaunchedEffect(masterUpdating,phrase){
        if(!masterUpdating){
            if(phrase.isNotBlank())kotlinx.coroutines.delay(160)
            listState.scrollToItem(0)
            if(phrase.isBlank())filters.remove("_text")else filters["_text"]=phrase.trim()
            lookup()
        }
    }
    LazyColumn(modifier.padding(horizontal=12.dp),state=listState,verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=12.dp)){
        item{ModeStrip(listOf("Scan","Browse"),if(autoScan)"Scan" else "Browse"){if((it=="Scan")!=autoScan)a.navigate(if(autoScan)"Barcode" else "Scan")}}
        if(!autoScan)item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                OutlinedTextField(phrase,{phrase=it},singleLine=true,modifier=Modifier.weight(1f),leadingIcon={Icon(Icons.Default.Search,null)},placeholder={Text("Search style, barcode or description",fontSize=12.sp)},shape=RoundedCornerShape(17.dp))
                IconButton(onClick={refine=!refine}){Icon(Icons.Default.List,"Master filters")}
            }
        }
        if(!autoScan)item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Box{
                    Surface(onClick={menuOpen=true},color=brass().copy(alpha=.10f),shape=RoundedCornerShape(16.dp)){
                        Row(Modifier.heightIn(min=44.dp).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
                            Text(garments.entries.firstOrNull{it.value==filters["_dept"]}?.key?:"All garments",color=brass(),fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                            Icon(Icons.Default.ArrowDropDown,"Choose garment type",tint=brass())
                        }
                    }
                    DropdownMenu(expanded=menuOpen,onDismissRequest={menuOpen=false}){
                        garments.forEach{(label,terms)->
                            DropdownMenuItem(text={Text(label)},onClick={
                                menuOpen=false
                                if(terms.isEmpty())filters.remove("_dept")else filters["_dept"]=terms
                                lookup()
                            })
                        }
                    }
                }
                if(total.isNotBlank())Text("$total items",fontSize=13.sp,color=studioInk())
            }
        }
        if(scanning||closing||autoScan)item{
            val light=LocalLight.current
            val shape=RoundedCornerShape(22.dp)
            Surface(modifier=Modifier.fillMaxWidth().then(if(light)Modifier.tabShadow(22)else Modifier.bubble(22)),shape=shape,color=if(light)Color.White.copy(alpha=.90f)else Color.Transparent,contentColor=BubbleInk,border=BorderStroke(1.dp,if(light)Color(0xFFE6D9C9)else BubbleRim)){
                BoxWithConstraints(Modifier.fillMaxWidth().height(218.dp).clip(shape)){
                    if(cameraVisible){
                        EmbeddedBarcodeCamera(a,Modifier.fillMaxSize(),torch,onCode={code->
                            if(!closing&&scanning&&!lastDecoded){
                                val now=android.os.SystemClock.elapsedRealtime()
                                val accept=code!=lastRead||now-lastSeen[0]>1800
                                lastSeen[0]=now
                                if(accept){
                                    lastRead=code;if(sound)a.scanTone();if(vibrate)feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    recent.remove(code);recent.add(0,code);if(recent.size>30)recent.removeAt(recent.lastIndex)
                                    if(continuous){phrase="";selectScan(code)}else{lastDecoded=true;closeScanner(code)}
                                }
                            }
                        },onError={message->cameraError=message;closeScanner()})
                        Box(Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Color.Black.copy(alpha=.60f)).padding(horizontal=12.dp,vertical=6.dp)){
                            Text(if(lastRead.isBlank())"Align barcode inside the frame" else lastRead,color=Color.White,fontSize=13.sp,maxLines=1,modifier=Modifier.align(Alignment.CenterStart).padding(end=68.dp))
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
        if(autoScan||scanning||recent.isNotEmpty())item{
            Column{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Continuous scanning",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                    Switch(checked=continuous,onCheckedChange={continuous=it})
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    if(cameraVisible&&a.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH))FilterChip(selected=torch,onClick={torch=!torch},label={Text("Flashlight")})
                    FilterChip(selected=sound,onClick={sound=!sound},label={Text("Sound")})
                    FilterChip(selected=vibrate,onClick={vibrate=!vibrate},label={Text("Vibrate")})
                }
                if(lastRead.isNotBlank()){
                    val hit=rows.firstOrNull()
                    Text(if(loading)"Finding $lastRead…" else hit?.entries?.firstOrNull{it.key.lowercase() in listOf("category1","itemname","design","description")}?.value?:lastRead,fontWeight=FontWeight.Bold,fontSize=18.sp)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    recent.toList().forEach{code->OutlinedButton(onClick={phrase="";selectScan(code)}){Text(code)}}
                }
            }
        }
        if(cameraError.isNotBlank())item{Panel{Text(cameraError,color=MaterialTheme.colorScheme.error)}}
        if(refine)item{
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
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){TextButton(onClick={filters.clear();phrase="";lookup()}){Text("Clear filters")};Button(onClick={lookup()},enabled=filters.isNotEmpty(),colors=sampleButtonColors()){Text("Search")}}
            }
        }
        if(loading)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(error.isNotBlank())item{Panel{Text(error,color=MaterialTheme.colorScheme.error);TextButton(onClick={lookup()}){Text("Retry")}}}
        if(loading&&rows.isEmpty())item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){SkeletonRows()}}
        if(searched&&!loading&&rows.isEmpty()&&error.isBlank())item{Column{if(filters.isEmpty())EmptyState("Item Master is empty","Import or refresh the Item Master.")else EmptyState("Product not found","Try another barcode or refresh your master data.");TextButton(onClick={a.action("refresh")}){Text("Refresh master data")}}}
        selected?.let{detail->item{
            Panel{
                Row(verticalAlignment=Alignment.CenterVertically){Text("Item details",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));TextButton(onClick={selected=null}){Text("Close")}}
                detail.forEach{(name,value)->if(name!="_lookup_code"){Row(Modifier.fillMaxWidth().padding(vertical=3.dp)){Text(name.replace('_',' '),Modifier.weight(1f),fontSize=12.sp);Text(value,Modifier.weight(1.2f),fontSize=13.sp,fontWeight=FontWeight.Medium)}}}
            }
        }}
        if(selected==null&&(!autoScan||lastRead.isNotBlank()))items(rows.take(200),key={it["_lookup_code"].orEmpty()},contentType={"barcode-result"}){row->
            FastListCard{
                Surface(onClick={selected=row},color=Color.Transparent,contentColor=studioInk(),modifier=Modifier.fillMaxWidth()){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        val item=remember(row){row.mapKeys{it.key.lowercase().replace("_","")}}
                        val title=item["category1"]?:item["dgnno"]?:row["_lookup_code"].orEmpty()
                        val desc=listOf("itemname","description","itemdescription","dept","category2").mapNotNull{item[it]}.firstOrNull{it.isNotBlank()}.orEmpty()
                        val art=remember(row){
                            val text=listOf("dept","product","department","description","itemname","itemdescription").joinToString(" "){item[it].orEmpty()}.lowercase()
                            when{
                                text.contains("jacket")||text.contains("blazer")||text.contains("coat")->R.drawable.atelier_coat
                                text.contains("shorts")||text.contains("bermuda")->R.drawable.atelier_shorts
                                text.contains("trouser")||text.contains("pant")||text.contains("jean")||text.contains("chino")||text.contains("legging")->R.drawable.atelier_pants
                                text.contains("kurt")->R.drawable.atelier_kurta
                                text.contains("dress")||text.contains("gown")||text.contains("frock")->R.drawable.atelier_dress
                                text.contains("t-shirt")||text.contains("tshirt")||text.contains("t shirt")||text.contains("tee ")->R.drawable.atelier_tee
                                text.contains("shirt")->R.drawable.atelier_shirt
                                else->R.drawable.atelier_hanger
                            }
                        }
                        Image(painterResource(art),null,Modifier.size(56.dp).background(if(LocalLight.current)Color(0xFFF6E9D6)else Color(0xFF4A3C30),RoundedCornerShape(16.dp)).padding(5.dp))
                        Column(Modifier.weight(1f)){
                            Text(title,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(desc,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text("▥  "+row["_lookup_code"].orEmpty(),fontSize=12.sp)
                        }
                        val stock=item["stock"]?:item["currentstock"]?:item["stockqty"]
                        val balance=stock?.toDoubleOrNull()
                        if(balance==null)Text("•••",fontSize=11.sp)
                        else Text(if(balance>0)"In Stock" else "Out of Stock",Modifier.background(if(balance>0)Color(0xFFB8ECBE)else Color(0xFFFFD9B4),RoundedCornerShape(50)).padding(horizontal=7.dp,vertical=4.dp),fontSize=11.sp,color=Color(0xFF17271A))
                    }
                }
            }
        }
        if(!autoScan&&!loading&&selected==null&&(resultPage>0||rows.size>200))item{
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                TextButton(enabled=resultPage>0,onClick={lookup(resultPage-1);scope.launch{listState.scrollToItem(0)}}){Text("Previous")}
                Text("Page "+(resultPage+1),fontSize=13.sp)
                TextButton(enabled=rows.size>200,onClick={lookup(resultPage+1);scope.launch{listState.scrollToItem(0)}}){Text("Next")}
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
        ModalBottomSheet(onDismissRequest={picker=null},containerColor=if(LocalLight.current)Color(0xFFFFF9F1) else Color(0xFF292522),sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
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
@Composable private fun RecentSamples(a:MainActivity,metrics:Map<String,String>){
    var cutoff by remember(a){mutableStateOf(a.recentCutoff())}
    var undoTo by remember{mutableStateOf<Long?>(null)}
    var prompt by remember{mutableStateOf<Long?>(null)}
    var clearing by remember{mutableStateOf(false)}
    val sweep=remember{Animatable(0f)}
    val scope=rememberCoroutineScope()
    val newest=metrics["recentId0"]?.toLongOrNull()?:0L
    val hasRecent=newest>cutoff
    if(!hasRecent&&undoTo==null)return
    LaunchedEffect(undoTo,cutoff){
        if(undoTo!=null){kotlinx.coroutines.delay(8000);undoTo=null}
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.weight(1f).heightIn(min=48.dp).clickable{a.navigate("Samples")},verticalAlignment=Alignment.CenterVertically){
            Text("Recent Samples",fontWeight=FontWeight.Bold,fontSize=17.sp)
            Icon(Icons.Default.KeyboardArrowRight,"Open sample library")
        }
        if(hasRecent){
            Surface(onClick={prompt=newest},enabled=!clearing,shape=RoundedCornerShape(50),
                color=brass().copy(alpha=.09f),contentColor=brass(),border=BorderStroke(1.dp,brass().copy(alpha=.26f))){
                Row(Modifier.padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                    Text("✦",fontSize=15.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("Clear",fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
    if(prompt!=null)AlertDialog(
        onDismissRequest={prompt=null},shape=RoundedCornerShape(26.dp),
        icon={Text("✦",fontSize=30.sp,color=brass())},
        title={Text("Clear recent samples?")},
        text={Text("Hide recent samples from Home on this device. Your saved samples, photos and pending uploads stay in the library.")},
        dismissButton={TextButton(onClick={prompt=null}){Text("Cancel")}},
        confirmButton={Button(onClick={
            val through=prompt?:return@Button
            prompt=null;clearing=true
            a.setRecentCutoff(through)
            scope.launch{
                sweep.animateTo(1f,tween(120))
                undoTo=cutoff;cutoff=through
                sweep.snapTo(0f);clearing=false
            }
        }){Text("Clear list")}}
    )
    if(hasRecent){
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))){
            Row(Modifier.fillMaxWidth().clickable(enabled=!clearing){a.navigate("Samples")},horizontalArrangement=Arrangement.spacedBy(8.dp)){
                repeat(3){i->
                    val visible=(metrics["recentId$i"]?.toLongOrNull()?:0L)>cutoff
                    if(!visible)return@repeat
                    val design=metrics["design$i"]
                    val photo=metrics["photo$i"].orEmpty()
                    Box(Modifier.weight(1f).height(90.dp).trimSeason(27).clickable(enabled=visible&&!clearing){a.openLibrary("All","",metrics["recentId$i"].orEmpty())}.graphicsLayer{
                        alpha=1f-(sweep.value*2f-i*.5f).coerceIn(0f,1f)
                    }.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha=.14f)),contentAlignment=Alignment.Center){
                        if(visible&&photo.isNotBlank())LibraryPhoto(a,photo,Modifier.fillMaxSize())
                        else if(visible&&design!=null)Column(horizontalAlignment=Alignment.CenterHorizontally){
                            StudioMark(0,25);Text(design,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=12.sp)
                        }
                    }
                }
            }
            if(clearing)Box(Modifier.fillMaxWidth(.22f).height(90.dp).graphicsLayer{
                translationX=size.width*(5.55f*sweep.value-1f)
            }.background(Brush.horizontalGradient(listOf(Color.Transparent,Color(0xAAFFD582),Color.Transparent))))
        }
    }
    if(undoTo!=null){
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(brass().copy(alpha=.09f)).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Recent list cleared",Modifier.weight(1f),fontSize=14.sp)
            TextButton(onClick={undoTo?.let{a.setRecentCutoff(it);cutoff=it};undoTo=null}){Text("Undo")}
        }
    }
}

@Composable private fun Dashboard(a:MainActivity,displayName:String){
    val light=LocalLight.current
    var metrics by remember{mutableStateOf<Map<String,String>>(emptyMap())}
    var month by remember{mutableStateOf(true)}
    var period by remember{mutableStateOf("Today")}
    var online by remember{mutableStateOf(a.connectedNetwork())}
    LaunchedEffect(Unit){while(true){kotlinx.coroutines.delay(10000);online=a.connectedNetwork()}}
    LaunchedEffect(month){
        while(true){
            if(a.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))a.studioMetrics(month){if(it["range"]==month.toString())metrics=it}
            kotlinx.coroutines.delay(60000)
        }
    }
    val now=java.time.LocalDateTime.now()
    val greeting=when(now.hour){in 0..11->"Good morning";in 12..16->"Good afternoon";else->"Good evening"}
    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Text("$greeting, $displayName",fontWeight=FontWeight.Bold,fontSize=20.sp,lineHeight=24.sp)
            Text(now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")),fontSize=13.sp,color=studioInk().copy(alpha=.75f))
        }
        val pending=metrics["allPending"]?.let{it!="0"}==true
        val label=when{!online->"Offline";!a.configured()->"Set up";pending->"Pending";else->"Online"}
        Row(Modifier.clip(RoundedCornerShape(24.dp)).background(if(light)Color(0xFFF9EFE0)else Color(0xFF1C2634)).clickable{a.navigate("Masters")}.padding(horizontal=11.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(8.dp).background(when(label){"Online"->Color(0xFF439C70);"Offline"->Color(0xFFDC685D);else->Color(0xFFD79A38)},RoundedCornerShape(50)))
            Spacer(Modifier.width(6.dp));Text(label,fontSize=12.sp,fontWeight=FontWeight.Medium)
        }
    }
    Box(Modifier.fillMaxWidth().trimSeason(56).clickable{a.navigate("New Sample")},contentAlignment=Alignment.Center){
        StudioSurface(Modifier.fillMaxWidth().padding(vertical=7.dp).trimSeason(57),true){
            Column(Modifier.fillMaxWidth().heightIn(min=144.dp).padding(start=22.dp,end=8.dp,top=14.dp,bottom=14.dp),verticalArrangement=Arrangement.Center){
                Box(Modifier.size(45.dp).shadow(4.dp,RoundedCornerShape(50)).background(Gold).border(1.dp,Color.White,RoundedCornerShape(50)),contentAlignment=Alignment.Center){Icon(Icons.Default.Add,null,tint=Color.White,modifier=Modifier.size(28.dp))}
                Text(if(metrics["draft"]=="yes")"Continue\ndraft" else "Create\nSample",Modifier.padding(top=7.dp).fillMaxWidth(.43f),fontWeight=FontWeight.Bold,fontSize=23.sp,lineHeight=24.sp)
            }
        }
        Image(painterResource(if(light||LocalAtmosphere.current.index==0)R.drawable.linen0 else R.drawable.linen1),null,Modifier.align(Alignment.CenterEnd).fillMaxWidth(.52f).height(155.dp),contentScale=ContentScale.Fit)
    }
    Row(Modifier.fillMaxWidth()){
        listOf(Triple(3,"Barcode\nMaster","Barcode"),Triple(2,"Scan\nBarcode","Scan"),Triple(4,"Sync\nData","Masters")).forEach{(i,title,destination)->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable{a.navigate(destination)}.padding(bottom=3.dp),horizontalAlignment=Alignment.CenterHorizontally){
                val circle=RoundedCornerShape(50)
                Box(Modifier.size(59.dp).trimSeason(30).clip(circle).background(seasonBrush(if(light)Porcelain else Graphite),circle).border(1.dp,if(light)Color.White.copy(alpha=.75f)else brass().copy(alpha=.72f),circle),contentAlignment=Alignment.Center){StudioMark(i,31)}
                Text(title,Modifier.padding(top=5.dp),fontSize=14.sp,lineHeight=16.sp,textAlign=TextAlign.Center,fontWeight=FontWeight.SemiBold)
            }
        }
    }
    SettingsSheet(dashboard=true){
        Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            ModeStrip(listOf("Today","Month","All time"),period){period=it;month=it!="All time"}
            val start=when(period){"Today"->now.toLocalDate().toString();"Month"->now.toLocalDate().withDayOfMonth(1).toString();else->""}
            val keys=if(period=="Today")listOf("today","vendorsToday","pendingToday")else listOf("samples","rangeVendors","pending")
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                listOf("Samples","Vendors","Pending Sync").forEachIndexed{i,label->
                    if(i>0)Box(Modifier.width(1.dp).height(30.dp).background(brass().copy(alpha=.28f)))
                    Column(Modifier.weight(1f).clickable{a.openLibrary(if(i==2)"Pending" else "All",start,"")},horizontalAlignment=Alignment.CenterHorizontally){
                        Text(metrics[keys[i]]?:"—",fontSize=24.sp,fontWeight=FontWeight.Bold,color=if(i==2)brass()else studioInk())
                        Text(label,fontSize=12.sp)
                    }
                }
            }
            Text("Samples · Last 7 days",fontSize=11.sp,color=studioInk().copy(alpha=.8f))
            val values=(0..6).map{metrics["day$it"]?.toFloatOrNull()?:0f}
            val ink=brass()
            Canvas(Modifier.fillMaxWidth().padding(horizontal=17.dp,vertical=2.dp).height(20.dp).semantics{contentDescription="Samples per day, last seven days: "+values.joinToString{it.toInt().toString()}}){
                val peak=values.maxOrNull()?.coerceAtLeast(1f)?:1f
                val points=values.mapIndexed{i,v->Offset(size.width*i/6f,size.height*(.88f-.76f*v/peak))}
                val line=Path().apply{
                    moveTo(points.first().x,points.first().y)
                    points.zipWithNext().forEach{(start,end)->val mid=(start.x+end.x)/2f;cubicTo(mid,start.y,mid,end.y,end.x,end.y)}
                }
                drawPath(line,ink,style=Stroke(1.3.dp.toPx()))
                points.forEach{drawCircle(ink,2.6.dp.toPx(),it);drawCircle(Color.White,1.5.dp.toPx(),it)}
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
        Text((metrics["variants"]?:"—")+" variants today",Modifier.weight(1f),fontSize=12.sp)
        TextButton(onClick={a.navigate("Barcode")}){Text((metrics["items"]?:"—")+" barcodes",fontSize=12.sp)}
    }
    StudioSurface(Modifier.fillMaxWidth(),true,{a.navigate("Samples")}){
        Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Sample library",Modifier.weight(1f),fontWeight=FontWeight.Bold)
            Icon(Icons.Default.KeyboardArrowRight,null)
        }
    }
    if(metrics.containsKey("design0"))RecentSamples(a,metrics)
    Spacer(Modifier.height(8.dp))
}

private data class SettingItem(val group:String,val title:String,val key:String,val words:String="",val icon:Int=5)
private val studioSettings=listOf(
    SettingItem("Workspace","Profile","profile","name edit user account cloth o fit",6),
    SettingItem("Workspace","Sample library","library","saved garments photos pdf storage history",0),
    SettingItem("Workspace","Masters & sync","masters","google drive offline data storage refresh update import csv item vendor",7),
    SettingItem("Workspace","Sync pending samples","sync","google drive upload backup retry",4),
    SettingItem("Device setup","Scan setup QR","setup","camera connect qr code phone",2),
    SettingItem("Device setup","Import QR from gallery","setup_gallery","image photo file qr code",7),
    SettingItem("Device setup","Show setup QR","share","share private qr code",8),
    SettingItem("Device setup","Tap to Share","tap_share","nearby phone send receive transfer",9),
    SettingItem("Device setup","Connection settings","configure","google drive deployment url backend private access key apps script account"),
    SettingItem("Appearance","Theme","theme","light dark adaptive colour color automatic mode weather seasons festival atmosphere motion winter christmas rain"),
    SettingItem("Appearance","High refresh rate","motion","smooth display 60 90 120 hz fps scrolling"),
    SettingItem("About","Check for updates","update","version apk install",10)
)
@Composable private fun SettingsSheet(dashboard:Boolean=false,content:@Composable ColumnScope.()->Unit){
    val shape=RoundedCornerShape(22.dp)
    val light=LocalLight.current
    Column(Modifier.fillMaxWidth().trimSeason(if(dashboard&&LocalAtmosphere.current.index==0)58 else 26).clip(shape).background(seasonBrush(if(light)Porcelain else Graphite))
        .border(1.dp,seasonEdge(),shape).padding(vertical=4.dp)){
        CompositionLocalProvider(LocalContentColor provides studioInk()){content()}
    }
}
@Composable private fun SettingsLabel(label:String){
    Text(label.uppercase(),Modifier.padding(start=16.dp,top=16.dp,bottom=6.dp),color=brass(),fontSize=11.sp,letterSpacing=1.3.sp,fontWeight=FontWeight.Bold)
}
@Composable private fun SettingsLine(title:String,detail:String="",mark:Int=5,action:()->Unit){
    Row(Modifier.fillMaxWidth().clickable(onClick=action).heightIn(min=50.dp).padding(horizontal=16.dp,vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.size(22.dp),contentAlignment=Alignment.Center){
            when(mark){
                6->Icon(Icons.Default.AccountCircle,null,tint=brass())
                7->Icon(Icons.Default.List,null,tint=brass())
                8->{
                    val ink=brass()
                    Canvas(Modifier.size(18.dp)){
                        val u=size.width/7
                        for((x,y) in listOf(0 to 0,4 to 0,0 to 4)){
                            drawRect(ink,Offset((x+.3f)*u,(y+.3f)*u),androidx.compose.ui.geometry.Size(2.4f*u,2.4f*u),style=Stroke(.6f*u))
                        }
                        for((x,y) in listOf(1 to 1,5 to 1,1 to 5,4 to 4,6 to 4,5 to 5,4 to 6,6 to 6))drawRect(ink,Offset(x*u,y*u),androidx.compose.ui.geometry.Size(u,u))
                    }
                }
                9->Icon(Icons.Default.Share,null,tint=brass())
                10->Icon(Icons.Default.Refresh,null,tint=brass())
                else->StudioMark(mark,if(mark==0)16 else 21)
            }
        }
        Column(Modifier.weight(1f)){
            Text(title,fontWeight=FontWeight.Medium,fontSize=15.sp)
            if(detail.isNotBlank())Text(detail,fontSize=12.sp,lineHeight=16.sp,color=studioInk().copy(alpha=.73f))
        }
        Icon(Icons.Default.KeyboardArrowRight,null,tint=brass(),modifier=Modifier.size(18.dp))
    }
}
@Composable private fun SettingsRule(){
    Box(Modifier.fillMaxWidth().padding(start=48.dp,end=16.dp).height(1.dp).background(studioInk().copy(alpha=.09f)))
}
@Composable private fun Masters(a:MainActivity){
    var metrics by remember{mutableStateOf<Map<String,String>>(emptyMap())}
    var state by remember{mutableStateOf(a.sampleSyncStatus())}
    LaunchedEffect(Unit){
        var last=""
        while(true){
            state=a.sampleSyncStatus()
            if(last!=state||metrics.isEmpty()){last=state;a.loadMetrics{metrics=it}}
            kotlinx.coroutines.delay(1800)
        }
    }
    SettingsSheet{
        SettingsLabel("Sync Centre")
        SettingsLine((metrics["pending"]?:"—")+" pending samples",state,4){a.openLibrary("Pending","","")}
        Text("Last upload · "+a.lastUpload(),Modifier.padding(horizontal=16.dp,vertical=4.dp),fontSize=12.sp)
        Button(onClick={a.retrySampleSync();state=a.sampleSyncStatus()},modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp)){Text("Retry pending uploads")}
        SettingsLabel("Google Drive")
        SettingsLine("Connection settings",if(a.configured())"Configured" else "Setup required"){a.action("configure")}
        SettingsRule()
        SettingsLine("Scan setup QR",mark=2){a.action("setup")}
        SettingsRule()
        SettingsLine("Show setup QR",mark=8){a.action("share")}
        SettingsLabel("Master data")
        SettingsLine("Refresh master data","Daily after midnight · Waits for Wi-Fi or mobile data",mark=4){a.action("refresh")}
        SettingsRule()
        SettingsLine("Import item CSV",(metrics["items"]?:"—")+" records · "+a.masterStatus(101),3){a.action("item")}
        SettingsRule()
        SettingsLine("Import vendor CSV",(metrics["vendors"]?:"—")+" records · "+a.masterStatus(102),0){a.action("vendor")}

    }
}
@Composable private fun Settings(a:MainActivity,light:Boolean,sync:SyncState,displayName:String,frame:Modifier,onEditName:()->Unit){
    var query by remember{mutableStateOf("")}
    val scroll=rememberScrollState()
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    var expanded by remember{mutableStateOf("")}
    val groups=remember(query,displayName){
        val terms=query.trim().lowercase().split(" ").filter{it.isNotEmpty()}
        studioSettings.filter{item->
            val haystack=(item.group+" "+item.title+" "+item.words+if(item.key=="profile")" "+displayName else "").lowercase()
            terms.all{haystack.contains(it)}
        }.groupBy{it.group}
    }
    LaunchedEffect(query){scroll.scrollTo(0)}
    androidx.activity.compose.BackHandler(enabled=query.isNotEmpty()){query="";focus.clearFocus()}
    Column(frame.padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,
            modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),
            placeholder={Text("Search settings")},leadingIcon={Icon(Icons.Default.Search,null,tint=brass())},
            trailingIcon={if(query.isNotEmpty())TextButton(onClick={query="";focus.clearFocus()}){Text("Clear")}},
            keyboardOptions=KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions=androidx.compose.foundation.text.KeyboardActions(onSearch={focus.clearFocus()}))
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom=16.dp)){
            if(groups.isEmpty()){
                Text("No matching settings",Modifier.padding(16.dp),fontWeight=FontWeight.Medium)
                TextButton(onClick={query="";focus.clearFocus()}){Text("Show all settings")}
            }else SettingsSheet{
                groups.forEach{(group,items)->
                    val searching=query.isNotBlank()
                    val open=searching||expanded==group
                    if(group!=groups.keys.first())Box(Modifier.padding(horizontal=16.dp).fillMaxWidth().height(1.dp).background(studioInk().copy(alpha=.12f)))
                    val caption=when(group){
                        "Workspace"->"Profile, samples & sync"
                        "Device setup"->"Setup QR & connection"
                        "Appearance"->"Theme, weather & motion"
                        else->"Version & updates"
                    }
                    Row(Modifier.fillMaxWidth().clickable(enabled=!searching,role=Role.Button){
                        focus.clearFocus();expanded=if(open)"" else group
                    }.padding(horizontal=16.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        when(group){
                            "Workspace"->Icon(Icons.Default.AccountCircle,null,tint=brass())
                            "Device setup"->StudioMark(2,24)
                            "Appearance"->StudioMark(5,24)
                            else->Icon(Icons.Default.Info,null,tint=brass())
                        }
                        Column(Modifier.weight(1f)){
                            Text(group,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                            if(!searching)Text(caption,fontSize=12.sp,lineHeight=17.sp,color=studioInk().copy(alpha=.72f))
                        }
                        if(!searching)Icon(Icons.Default.KeyboardArrowRight,if(open)"Collapse" else "Expand",Modifier.graphicsLayer{rotationZ=if(open)90f else 0f},tint=brass())
                    }
                    if(open)items.forEachIndexed{index,item->
                        if(index>0)SettingsRule()
                        key(item.key){
                            when(item.key){
                                "profile"->SettingsLine(displayName.ifBlank{"Cloth O Fit"},"Edit profile name",6,onEditName)
                                "theme"->ThemeSetting(a)
                                "motion"->{
                                    var enabled by remember{mutableStateOf(a.smoothDisplayEnabled())}
                                    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                                        Text(item.title,Modifier.weight(1f),fontSize=15.sp)
                                        Switch(checked=enabled,onCheckedChange={enabled=it;a.setSmoothDisplay(it)},modifier=Modifier.semantics{contentDescription="High refresh rate"})
                                    }
                                }
                                "sync"->{
                                    var upload by remember{mutableStateOf(a.sampleSyncStatus())}
                                    LaunchedEffect(Unit){while(true){kotlinx.coroutines.delay(2000);if(a.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))upload=a.sampleSyncStatus()}}
                                    SettingsLine(item.title,upload,4){a.retrySampleSync();upload=a.sampleSyncStatus()}
                                }
                                else->{
                                    val detail=when(item.key){
                                        "masters"->if(sync.message.isBlank())"Google Drive · Import CSV" else sync.message+" · "+sync.percent+"%"
                                        "configure"->if(a.configured())"Configured · URL and access key" else "Deployment URL and access key"
                                        "update"->"Cloth O Fit · "+a.versionLabel()
                                        else->""
                                    }
                                    SettingsLine(item.title,detail,item.icon){
                                        focus.clearFocus()
                                        when(item.key){
                                            "library"->a.navigate("Samples")
                                            "masters"->a.navigate("Masters")
                                            else->a.action(item.key)
                                        }
                                    }
                                    if(item.key=="masters"&&sync.active)LinearProgressIndicator(progress={sync.percent.coerceIn(0,100)/100f},modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp))
                                    if(item.key=="masters"&&sync.failed)Text("Previous data retained for failed imports.",Modifier.padding(horizontal=16.dp),fontSize=12.sp,color=MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun ThemeSetting(a:MainActivity){
    var mode by remember{mutableStateOf(a.themeMode())}
    Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=8.dp).clip(RoundedCornerShape(14.dp)).background(studioInk().copy(alpha=.07f)).padding(3.dp)){
        listOf("Light","Dark","Adaptive").forEach{label->
            val active=mode==label
            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if(active)brass() else Color.Transparent)
                .semantics{selected=active}.clickable{mode=label;a.setThemeMode(label)}.heightIn(min=44.dp),contentAlignment=Alignment.Center){
                Text(label,color=if(active){if(LocalLight.current)Color.White else Navy}else studioInk(),fontSize=13.sp,fontWeight=FontWeight.SemiBold)
            }
        }
    }
    AtmosphereControls()
    if(mode=="Adaptive")Text("Light from 6 AM to 6 PM, then dark",Modifier.padding(horizontal=16.dp,vertical=4.dp),fontSize=12.sp)
}
@Composable private fun InlineUploadStatus(a:MainActivity){
    var status by remember{mutableStateOf(a.sampleSyncStatus())}
    LaunchedEffect(Unit){while(true){status=a.sampleSyncStatus();kotlinx.coroutines.delay(1000)}}
    Text(status,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
}
@Composable private fun LibraryPhoto(a:MainActivity,path:String,frame:Modifier=Modifier.size(76.dp)){
    val bitmap by produceState<Bitmap?>(null,path){value=if(path.isBlank())null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){a.libraryThumbnail(path)}}
    val image=remember(bitmap){bitmap?.asImageBitmap()}
    if(image!=null)Image(image,"Sample photo",frame.clip(RoundedCornerShape(12.dp)),contentScale=ContentScale.Crop)
    else Box(Modifier.size(76.dp).background(Color(0xFFCACFDB),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.List,null,tint=BubbleInk)}
}
@Composable private fun PhotoViewer(bitmap:Bitmap,onClose:()->Unit){
    androidx.compose.ui.window.Dialog(onDismissRequest=onClose,properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
        var zoom by remember{mutableStateOf(1f)}
        var pan by remember{mutableStateOf(Offset.Zero)}
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(bitmap){
            detectTransformGestures{_,move,scale,_->
                zoom=(zoom*scale).coerceIn(1f,5f)
                val x=size.width*(zoom-1)/2;val y=size.height*(zoom-1)/2
                pan=Offset((pan.x+move.x).coerceIn(-x,x),(pan.y+move.y).coerceIn(-y,y))
            }
        }){
            Image(bitmap.asImageBitmap(),"Full size photo",Modifier.fillMaxSize().graphicsLayer{scaleX=zoom;scaleY=zoom;translationX=pan.x;translationY=pan.y},contentScale=ContentScale.Fit)
            Button(onClick=onClose,modifier=Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)){Text("Close")}
        }
    }
}
@Composable private fun ModeStrip(options:List<String>,value:String,onPick:(String)->Unit){
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(studioInk().copy(alpha=.08f)).padding(3.dp)){
        options.forEach{label->
            val on=value==label
            Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if(on)brass()else Color.Transparent).semantics{selected=on}.clickable{onPick(label)}.heightIn(min=42.dp),contentAlignment=Alignment.Center){
                Text(label,fontWeight=FontWeight.SemiBold,fontSize=13.sp,color=if(on){if(LocalLight.current)Color.White else Navy}else studioInk())
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun SampleLibrary(a:MainActivity,modifier:Modifier,listState:androidx.compose.foundation.lazy.LazyListState){
    var scope by remember{mutableStateOf(a.libraryScope)}
    var from by remember{mutableStateOf(a.libraryStart)}
    var to by remember{mutableStateOf(from.takeIf{it==java.time.LocalDate.now().toString()}.orEmpty())}
    var query by remember{mutableStateOf("")}
    var grid by remember{mutableStateOf(false)}
    var detail by remember{mutableStateOf<Map<String,String>?>(null)}
    var focusId by remember{mutableStateOf(a.libraryFocus)}
    val today=java.time.LocalDate.now().toString()
    val rows=remember{mutableStateListOf<Map<String,String>>()}
    val picked=remember{mutableStateListOf<String>()}
    var busy by remember{mutableStateOf(false)}
    var more by remember{mutableStateOf(true)}
    var error by remember{mutableStateOf("")}
    var token by remember{mutableStateOf(0)}
    val filter=mapOf("scope" to scope,"from" to from,"to" to to,"q" to query)
    DisposableEffect(Unit){onDispose{a.libraryScope="All";a.libraryStart="";a.libraryFocus=""}}
    var exportFilter by remember{mutableStateOf(filter)}
    var selection by remember{mutableStateOf<Set<String>>(emptySet())}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri->if(uri!=null)a.catalogue(uri,exportFilter,selection)}
    fun load(reset:Boolean){
        val request=++token;busy=true;error=""
        val before=if(reset)0L else rows.lastOrNull()?.get("localId")?.toLongOrNull()?:0L
        a.loadSamplePage(before,filter,{data->if(request==token){
            if(reset)rows.clear()
            rows.addAll(data);more=data.size==30;busy=false
            if(focusId.isNotBlank()){detail=rows.find{it["localId"]==focusId};focusId=""}
        }},{message->if(request==token){busy=false;error=message}})
    }
    LaunchedEffect(filter){
        token++;busy=true;rows.clear();picked.clear();listState.scrollToItem(0)
        if(query.isNotBlank())kotlinx.coroutines.delay(180)
        load(true)
    }
    fun datePicker(first:Boolean){
        val d=java.time.LocalDate.parse((if(first)from else to).ifBlank{today})
        android.app.DatePickerDialog(a,{_,y,m,day->
            val date=java.time.LocalDate.of(y,m+1,day).toString()
            if(first){from=date;if(to.isNotEmpty()&&to<date)to=date}
            else{to=date;if(from>date)from=date}
        },d.year,d.monthValue-1,d.dayOfMonth).show()
    }
    detail?.let{row->
        var preview by remember{mutableStateOf(false)}
        val path=row["Photo"].orEmpty()
        val image by produceState<Bitmap?>(null,path){if(path.isNotBlank())value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){android.graphics.BitmapFactory.decodeFile(path)}}
        if(preview)image?.let{PhotoViewer(it){preview=false}}
        ModalBottomSheet(onDismissRequest={detail=null},containerColor=if(LocalLight.current)Color(0xFFFFF9F1) else Color(0xFF292522),sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=22.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text(row["Design"].orEmpty(),fontSize=24.sp,fontWeight=FontWeight.Bold)
                Text("₹"+row["Rate"]+"   ·   "+row["status"]+"   ·   "+row["date"],color=brass())
                image?.let{Image(it.asImageBitmap(),"Enlarge photo",Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(16.dp)).clickable{preview=true},contentScale=ContentScale.Fit)}
                listOf("Vendor","Brand","Division","Section","Dept","sizes","colors","category5","string_desc1","string_desc3","string_desc4").forEach{k->
                    val label=mapOf("Dept" to "Product","sizes" to "Sizes","colors" to "Colours","category5" to "Style 1","string_desc1" to "Style 2","string_desc3" to "Fabric","string_desc4" to "Neck")[k]?:k
                    if(!row[k].isNullOrBlank())Row{Text(label,Modifier.weight(1f),color=brass());Text(row[k].orEmpty(),Modifier.weight(2f))}
                }
                Button(onClick={a.duplicateRow=row;detail=null;a.navigate("New Sample")},modifier=Modifier.fillMaxWidth()){Text("Duplicate sample")}
                TextButton(onClick={detail=null}){Text("Close")}
            }
        }
    }
    PullToRefreshBox(isRefreshing=busy&&rows.isNotEmpty()&&!more,onRefresh={if(!busy)load(true)},modifier=modifier.fillMaxSize()){
        LazyColumn(Modifier.padding(horizontal=14.dp),state=listState,contentPadding=PaddingValues(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            item{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Sample library",Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.Bold)
                    TextButton(onClick={grid=!grid}){Text(if(grid)"List" else "Grid")}
                    IconButton(onClick={load(true)},enabled=!busy){Icon(Icons.Default.Refresh,"Refresh")}
                }
                OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth().padding(bottom=10.dp),shape=RoundedCornerShape(18.dp),singleLine=true,placeholder={Text("DGN, vendor, brand or product",fontSize=14.sp)},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(query.isNotEmpty())TextButton(onClick={query=""}){Text("Clear")}})
                ModeStrip(listOf("All","Pending","Synced"),scope){scope=it}
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                    FilterChip(selected=from==today&&to==today,onClick={if(from==today&&to==today){from="";to=""}else{from=today;to=today}},label={Text("Today only")})
                    TextButton(onClick={datePicker(true)}){Text(if(from==today&&to==today)"From" else from.ifEmpty{"From"})}
                    TextButton(onClick={datePicker(false)}){Text(if(from==today&&to==today)"To" else to.ifEmpty{"To"})}
                    if(from+to!="")TextButton(onClick={from="";to=""}){Text("Reset dates")}
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick={if(picked.isEmpty())a.navigate("New Sample")else picked.clear()},modifier=Modifier.weight(1f)){Text(if(picked.isEmpty())"+ Add New Sample" else "Clear selection")}
                    Button(enabled=rows.isNotEmpty()&&!busy,onClick={exportFilter=filter;selection=picked.toSet();export.launch("Cloth-O-Fit-$today.pdf")}){Text("Photo PDF"+if(picked.isEmpty())"" else " · "+picked.size)}
                }
                InlineUploadStatus(a)
            }
            items(if(grid)(rows.size+1)/2 else rows.size){index->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    repeat(if(grid)2 else 1){j->
                        val r=rows.getOrNull(if(grid)index*2+j else index)
                        Box(Modifier.weight(1f)){
                            if(r!=null){
                                val id=r["localId"].orEmpty()
                                val checked=id in picked
                                FastListCard{
                                    Column(Modifier.fillMaxWidth().clickable{detail=r}){
                                        if(grid&& !r["Photo"].isNullOrBlank())LibraryPhoto(a,r["Photo"]!!,Modifier.fillMaxWidth().height(148.dp))
                                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                            if(!grid&&!r["Photo"].isNullOrBlank())LibraryPhoto(a,r["Photo"]!!)
                                            Column(Modifier.weight(1f)){
                                                Text(r["Design"].orEmpty(),fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                                                Text(listOf(r["Vendor"],r["Brand"],r["Category"]).filter{!it.isNullOrBlank()}.joinToString(" · "),fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                            }
                                            Checkbox(checked,{if(it)picked.add(id)else picked.remove(id)},modifier=Modifier.semantics{contentDescription="Select "+r["Design"]})
                                        }
                                        Text("₹"+r["Rate"]+" · "+r["status"]+" · "+r["date"],fontSize=12.sp,color=brass())
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if(busy)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(error.isNotBlank())item{TextButton(onClick={load(true)}){Text("$error · Retry")}}
            else if(!busy&&rows.isEmpty())item{EmptyState("No samples here","Change filters or add a new sample.")}
            else if(more&&!busy)item{LaunchedEffect(rows.size){load(false)}}
        }
    }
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
@OptIn(ExperimentalMaterial3Api::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun SampleForm(a:MainActivity,modifier:Modifier){
    val values=remember{mutableStateMapOf<String,String>().apply{putAll(a.sampleDefaults())}}
    val sizes=remember{mutableStateListOf<String>()};val colours=remember{mutableStateListOf<String>()}
    var price by remember{mutableStateOf("")};var photo by remember{mutableStateOf<Bitmap?>(null)}
    var picker by remember{mutableStateOf<Field?>(null)}
    var saving by remember{mutableStateOf(false)}
    var photoMenu by remember{mutableStateOf(false)}
    var cutting by remember{mutableStateOf(false)}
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
    var ready by remember{mutableStateOf(false)}
    var recovered by remember{mutableStateOf(false)}
    var dirty by remember{mutableStateOf(false)}
    fun draft(){
        if(!ready||saving)return
        val active=dirty||values.any{it.key !in sticky&&it.value.isNotBlank()}||price.isNotBlank()||sizes.isNotEmpty()||colours.isNotEmpty()||photo!=null
        if(!active)return
        val m=values.toMutableMap()
        m["_sizes"]=org.json.JSONArray(sizes.toList()).toString()
        m["_colours"]=org.json.JSONArray(colours.toList()).toString()
        m["_price"]=price
        a.stashForm(m,photo)
    }
    DisposableEffect(a){
        a.beginComposeSample()
        a.watchPhoto(Runnable{photo=a.currentPhoto();if(!saving)dirty=true})
        a.restoreForm{m->
            if(m.isNotEmpty()){
                values.clear();values.putAll(m.filterKeys{!it.startsWith("_")})
                fun restore(key:String,list:MutableList<String>){
                    val arr=org.json.JSONArray(m[key]?:"[]")
                    for(i in 0 until arr.length())list.add(arr.optString(i))
                }
                restore("_sizes",sizes);restore("_colours",colours)
                price=m["_price"].orEmpty();photo=a.currentPhoto();recovered=true;dirty=true
            }
            ready=true
            a.preloadEntryOptions(values["division"].orEmpty(),values["section"].orEmpty(),values["dept"].orEmpty())
            a.preloadVendorSizes(values["vendor"].orEmpty());a.preloadVendorBrands(values["vendor"].orEmpty())
        }
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE)draft()}
        a.lifecycle.addObserver(observer)
        onDispose{draft();a.lifecycle.removeObserver(observer);a.watchPhoto(null)}
    }
    if(!ready){Box(modifier,contentAlignment=Alignment.Center){CircularProgressIndicator()};return}
    LaunchedEffect(values.toMap(),sizes.toList(),colours.toList(),price,photo,dirty){
        kotlinx.coroutines.delay(240);draft()
    }
    var duplicate by remember{mutableStateOf(a.duplicateRow.also{a.duplicateRow=null})}
    var enlarge by remember{mutableStateOf(false)}
    var attempt by remember{mutableStateOf(0)}
    val required=listOf("division","section","vendor","category2","dept","category1","category4","string_desc5","rate")
    val anchors=remember{required.associateWith{BringIntoViewRequester()}}
    fun missing(k:String)=when(k){
        "category4"->sizes.isEmpty()
        "string_desc5"->colours.isEmpty()
        "rate"->price.toDoubleOrNull()?.let{it.isFinite()&&it>=0}!=true
        else->values[k].isNullOrBlank()
    }
    val invalid=if(attempt>0)required.filter{missing(it)}else emptyList()
    LaunchedEffect(attempt){
        if(attempt>0&&invalid.isNotEmpty()){
            kotlinx.coroutines.delay(140)
            anchors[invalid.first()]?.bringIntoView()
        }
    }
    if(photoMenu)SamplePhotoMenu(a,photo!=null){photoMenu=false}
    if(enlarge)photo?.let{PhotoViewer(it){enlarge=false}}
    duplicate?.let{r->
        AlertDialog(onDismissRequest={duplicate=null},title={Text("Duplicate "+r["Design"]+"?")},
            text={Text("Replace this form with the saved details and rate. Enter a new DGN and add a new photo. The saved sample stays unchanged.")},
            dismissButton={TextButton(onClick={duplicate=null}){Text("Cancel")}},
            confirmButton={Button(onClick={
                clearAll();attempt=0;recovered=false
                mapOf("division" to "Division","section" to "Section","vendor" to "Vendor","category2" to "Brand","dept" to "Dept","category5" to "category5","string_desc1" to "string_desc1","string_desc3" to "string_desc3","string_desc4" to "string_desc4").forEach{(k,v)->values[k]=r[v].orEmpty()}
                if(values["dept"].isNullOrBlank())values["dept"]=r["Category"].orEmpty()
                sizes.addAll(r["sizes"].orEmpty().split(", ").filter{it.isNotBlank()})
                colours.addAll(r["colors"].orEmpty().split(", ").filter{it.isNotBlank()})
                price=r["Rate"].orEmpty();dirty=true;duplicate=null
            }){Text("Duplicate")}})
    }
    val vendor=values["vendor"].orEmpty()
    val design=values["category1"].orEmpty().trim()
    var history by remember(vendor,design){mutableStateOf<Map<String,String>>(emptyMap())}
    LaunchedEffect(vendor,design){
        if(vendor.isNotBlank()&&design.isNotBlank()){
            kotlinx.coroutines.delay(300)
            a.history(vendor,design){history=it}
        }
    }
    fun apply(f:Field,x:String){
        if(values[f.key]!=x){dirty=true;
            values[f.key]=x
            if(f.key in listOf("division","section","vendor"))sizes.clear()
            if(f.key=="vendor"){values.remove("category2");a.preloadVendorSizes(x);a.preloadVendorBrands(x)}
            when(f.key){"division"->{values.remove("section");values.remove("vendor");values.remove("dept");values.remove("category2")};"section"->{values.remove("vendor");values.remove("dept");values.remove("category2")}}
            if(f.key in sticky){a.storeSampleDefaults(values.filterKeys{it in sticky});a.preloadEntryOptions(values["division"].orEmpty(),values["section"].orEmpty(),values["dept"].orEmpty())}
        }
    }
    fun enabled(f:Field)=!saving&&when(f.key){"division"->true;"section"->!values["division"].isNullOrEmpty();"vendor","dept"->!values["section"].isNullOrEmpty();"category2"->!values["vendor"].isNullOrEmpty();else->!values["dept"].isNullOrEmpty()}
    androidx.activity.compose.BackHandler(enabled=saving){}
    if(confirmClear)AlertDialog(onDismissRequest={confirmClear=false},title={Text("Clear sample form?")},text={Text("All current selections, entered details and the selected photo will be cleared. Saved samples will not be affected.")},confirmButton={TextButton(onClick={confirmClear=false;clearAll();attempt=0;dirty=false;recovered=false}){Text("Clear all")}},dismissButton={TextButton(onClick={confirmClear=false}){Text("Cancel")}})
    Column(modifier.fillMaxSize().imePadding()){
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        GarmentBanner()
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Required fields *",fontSize=12.sp,modifier=Modifier.weight(1f))
            TextButton(enabled=!saving&&!cutting,onClick={a.latestSample{if(it.isEmpty())ComposeWorkspace.notice(a,"No previous sample")else duplicate=it}}){Text("Duplicate previous")}
        }
        if(recovered)Row(verticalAlignment=Alignment.CenterVertically){
            Text("Draft restored",Modifier.weight(1f),fontWeight=FontWeight.Bold)
            TextButton(onClick={confirmClear=true}){Text("Discard")}
        }
        if(history.containsKey("quote"))Text("Already sampled · "+history["date"]+" · ₹"+history["quote"],color=brass(),fontWeight=FontWeight.SemiBold)

            @Composable fun SelectBox(f:Field,m:Modifier=Modifier){
                val selected=if(f.key=="category4")sizes else colours
                val shown=if(f.multi)selected.joinToString(", ") else values[f.key].orEmpty()
                val anchor=anchors[f.key]
                val issue=f.key in invalid
                Surface(modifier=(if(anchor!=null)m.bringIntoViewRequester(anchor)else m).heightIn(min=52.dp).clip(RoundedCornerShape(12.dp)),shape=RoundedCornerShape(12.dp),color=if(LocalLight.current)sampleSurface()else Color(0xFFF6EDE0),contentColor=Navy,border=if(issue)BorderStroke(2.dp,Color(0xFFB63427))else BorderStroke(1.dp,Color(0x33966636)),onClick={picker=f},enabled=enabled(f)){
                    Column(Modifier.padding(horizontal=12.dp,vertical=6.dp)){
                        Text(f.title+if(f.key in required)" *" else "",style=MaterialTheme.typography.labelSmall,color=if(issue)Color(0xFFA62519)else Color(0xFF865317))
                        Row(verticalAlignment=Alignment.CenterVertically){Text(shown.ifEmpty{"Select"},Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);TactileGlyph(Icons.Default.ArrowDropDown,size=18)}
                    }
                }
            }
        Fold("Photo",1,initial=true){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                Box{
                    Surface(onClick={if(photo!=null)enlarge=true else photoMenu=true},enabled=!saving&&!cutting,modifier=Modifier.size(if(photo==null)76.dp else 104.dp).then(if(LocalLight.current)Modifier.tabShadow(14)else Modifier.bubble(14)),shape=RoundedCornerShape(14.dp),color=if(LocalLight.current)sampleSurface()else Color.Transparent,contentColor=BubbleInk,border=sampleBorder()){
                        if(photo!=null){val image=remember(photo){photo!!.asImageBitmap()};Image(image,"Garment photo",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)}
                        else Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){Box(Modifier.semantics{contentDescription="Add garment photo"}){PhotoSourceIcon(1,BubbleInk)};Text("Photo (optional)",fontSize=9.sp)}
                    }

                }
                if(photo!=null){
                    val chosen=a.quickBackground()
                    val active=!saving&&!cutting
                    fun quick(color:Int){
                        if(saving||cutting)return
                        cutting=true
                        a.quickPhoto(color){cutting=false}
                    }
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Button(onClick={quick(0)},enabled=active,modifier=Modifier.fillMaxWidth().height(48.dp),
                            shape=RoundedCornerShape(14.dp),contentPadding=PaddingValues(horizontal=4.dp),
                            colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF865317),contentColor=Color.White)){
                            Text(if(cutting)"Processing…" else "Auto Cut",fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            for((name,value) in listOf("White" to android.graphics.Color.WHITE,"Black" to android.graphics.Color.BLACK)){
                                val picked=chosen==value
                                Surface(onClick={quick(value)},enabled=active,
                                    modifier=Modifier.weight(1f).height(48.dp).semantics{selected=picked},
                                    color=Color(value),contentColor=if(name=="White")Color.Black else Color.White,
                                    shape=RoundedCornerShape(14.dp),
                                    border=if(picked)BorderStroke(3.dp,Color(0xFFD39A46)) else sampleBorder()){
                                    Box(contentAlignment=Alignment.Center){Text(name,fontSize=13.sp,fontWeight=FontWeight.Medium)}
                                }
                            }
                        }
                    }
                }
            }
        }
        if(photo!=null)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
            TextButton(onClick={a.editComposePhoto()},enabled=!saving&&!cutting){Text("Edit photo")}
            TextButton(onClick={photoMenu=true},enabled=!saving&&!cutting){Text("Photo options")}
        }
        Fold("Basic Details",0,initial=true,expand=attempt){
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){SelectBox(fields[0],Modifier.weight(1f));SelectBox(fields[1],Modifier.weight(1f))}
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){SelectBox(fields[2],Modifier.weight(1f));SelectBox(Field("Brand","category2",custom=true),Modifier.weight(1f))}
            SelectBox(fields[3],Modifier.fillMaxWidth())
        }
        Fold("Specifications",5,initial=true,expand=attempt){
            OutlinedTextField(isError="category1" in invalid,value=values["category1"].orEmpty(),onValueChange={values["category1"]=it},label={Text("DGN No. *")},singleLine=true,enabled=!saving,modifier=Modifier.fillMaxWidth().bringIntoViewRequester(anchors.getValue("category1")))
            SelectBox(fields[4])
            SelectBox(fields[5])
            for(i in 6..8 step 2){Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){SelectBox(fields[i],Modifier.weight(1f));SelectBox(fields[i+1],Modifier.weight(1f))}}
            Text(sizes.size.toString()+" sizes × "+colours.size+" colour entries · "+sizes.size*colours.size+" rows",style=MaterialTheme.typography.labelSmall)
        }
        Fold("Pricing",3,initial=true,expand=attempt){
            if(vendor.isNotBlank()&&design.isNotBlank()){
                val paid=history["paid"]?.toDoubleOrNull()
                val amount=price.toDoubleOrNull()
                if(paid!=null){
                    Text("Comparison rate · ₹"+history["paid"]+" ("+history["source"]+")",fontWeight=FontWeight.Bold)
                    if(amount!=null)Text("Difference "+String.format(java.util.Locale.US,"%+.2f",amount-paid)+" INR"+if(paid>0)String.format(java.util.Locale.US," (%+.1f%%)",100*(amount-paid)/paid)else "")
                }
            }
            OutlinedTextField(isError="rate" in invalid,value=price,onValueChange={price=it},label={Text("Rate (INR) *")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,enabled=!saving,modifier=Modifier.fillMaxWidth().bringIntoViewRequester(anchors.getValue("rate")))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.End){
            OutlinedButton(onClick={confirmClear=true},enabled=!saving&&!cutting&&(values.isNotEmpty()||sizes.isNotEmpty()||colours.isNotEmpty()||price.isNotEmpty()||photo!=null),border=sampleBorder(),colors=ButtonDefaults.outlinedButtonColors(contentColor=if(LocalLight.current)Navy else WhiteIce),shape=RoundedCornerShape(12.dp)){Icon(Icons.Default.Refresh,contentDescription=null,modifier=Modifier.size(17.dp));Spacer(Modifier.width(6.dp));Text("Clear all")}
        }
        InlineUploadStatus(a)
    }
    Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp)){
        Button(colors=ButtonDefaults.buttonColors(containerColor=Color.Transparent,contentColor=Color.White),enabled=!saving&&!cutting,onClick={
            if(saving||cutting)return@Button
            focus.clearFocus()
            if(required.any{missing(it)}){
                attempt++
                ComposeWorkspace.notice(a,"Check the highlighted fields")
                return@Button
            }
            draft();saving=true
            a.saveEntrySample(false,values.toMap(),sizes.toSet(),colours.toSet(),price){ok->
                saving=false
                if(ok){attempt=0;scope.launch{scroll.scrollTo(0)};dirty=false;recovered=false;haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress);values.keys.toList().filter{it !in sticky}.forEach{values.remove(it)};sizes.clear();colours.clear();price="";photo=null}
            }
        },modifier=Modifier.fillMaxWidth().height(46.dp).background(Gold,RoundedCornerShape(50)),shape=RoundedCornerShape(50)){Text(if(saving)"Saving…" else "✓   Save Sample")}
    }
    }
    picker?.let{f->
        val selected=if(f.key=="category4")sizes else colours
        key(f.key){PickerSheet(a,f,values["division"].orEmpty(),values["section"].orEmpty(),values["dept"].orEmpty(),values["vendor"].orEmpty(),if(f.multi)selected.toSet() else emptySet(),onClose={picker=null},onSingle={haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove);apply(f,it);if(f.key in sticky)a.rememberChoice(f.key,it)
            val next=when(f.key){"division"->fields[1];"section"->fields[2];"vendor"->Field("Brand","category2",custom=true);"category2"->fields[3];else->null}
            picker=next?.takeIf{values[it.key].isNullOrBlank()&&enabled(it)};focus.clearFocus()},onMulti={haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove);selected.clear();selected.addAll(it);picker=null;focus.clearFocus()})}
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
            val recents=remember(f.key,options){
                val json=org.json.JSONArray(a.recentChoices(f.key))
                (0 until json.length()).map{json.getString(it)}.filter{it in options}
            }
            if(query.isBlank()&&recents.isNotEmpty())Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Text("Recent",fontSize=12.sp);recents.forEach{x->OutlinedButton(onClick={onSingle(x)}){Text(x)}}
            }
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
    SettingsSheet{
      Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Section("Private backend settings")
        Text("Connect to your Apps Script deployment. Leave the access key blank to keep the existing key.",style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(value=url,onValueChange={url=it;error=""},label={Text("Deployment URL")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(value=secret,onValueChange={secret=it;error=""},label={Text("Access key")},modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=if(reveal)VisualTransformation.None else PasswordVisualTransformation(),trailingIcon={TextButton(onClick={reveal=!reveal}){Text(if(reveal)"Hide" else "Show")}})
        if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
        Button(colors=sampleButtonColors(),border=sampleBorder(),elevation=ButtonDefaults.buttonElevation(defaultElevation=3.dp,pressedElevation=3.dp,focusedElevation=3.dp,hoveredElevation=3.dp),onClick={if(a.saveConnection(url.trim(),secret)){a.navigate("Masters")}else error="Enter a valid Apps Script URL and access key (32+ characters)."},modifier=Modifier.fillMaxWidth()){Text("Save connection")}
        TextButton(onClick={a.backPage()}){Text("Cancel")}
      }
    }
}
@Composable private fun Notifications(a:MainActivity){
    Panel{Section("What's new");Text(a.versionLabel());Text("Silk-inspired light and dark backgrounds, selectable transitions, folded-shirt artwork and refined connection settings.")}
    Panel{Section("App updates");Text(a.updateMessage());Button(colors=sampleButtonColors(),border=sampleBorder(),elevation=ButtonDefaults.buttonElevation(defaultElevation=3.dp,pressedElevation=3.dp,focusedElevation=3.dp,hoveredElevation=3.dp),onClick={a.action("update")},modifier=Modifier.fillMaxWidth()){Text("Check for updates")};if(a.hasUpdate())OutlinedButton(onClick={a.installAvailableUpdate()}){Text("Download & install")}}
}

private val scenes=listOf("Winter","Monsoon","Christmas","Diwali","Holi","Eid","Durga Puja","Saraswati Puja","Independence Day","Summer","Cloudy","Spring","Night","New Year","Pearl Atelier","Automatic")
private val cities=listOf("Howrah–Kolkata","Delhi","Mumbai","Bengaluru","Chennai","Hyderabad","Pune","Ahmedabad","Jaipur","Siliguri","Guwahati","Bhubaneswar","Season only")
private val coordinates=listOf("22.59,88.31","28.61,77.21","19.08,72.88","12.97,77.59","13.08,80.27","17.39,78.49","18.52,73.86","23.02,72.57","26.91,75.79","26.73,88.43","26.14,91.74","20.30,85.82","")
private val calendarDays=mapOf(20260123 to 7,20260321 to 5,20260304 to 4,20261108 to 3,20261017 to 6,20261018 to 6,20261019 to 6,20261020 to 6,20270211 to 7,20270310 to 5,20270322 to 4,20271028 to 3,20271005 to 6,20271006 to 6,20271007 to 6,20271008 to 6,20271009 to 6,20280131 to 7,20280227 to 5,20280311 to 4,20281017 to 3,20280924 to 6,20280925 to 6,20280926 to 6,20280927 to 6,20290119 to 7,20290215 to 5,20290301 to 4,20291105 to 3,20291012 to 6,20291013 to 6,20291014 to 6,20291015 to 6,20291016 to 6,20300207 to 7,20300205 to 5,20300320 to 4,20301026 to 3,20301002 to 6,20301003 to 6,20301004 to 6,20301005 to 6,20301006 to 6,20270323 to 4)
private val nightGlass=listOf(Color(0xFF112B43),Color(0xFF093438),Color(0xFF0B3624),Color(0xFF441328),Color(0xFF461634),Color(0xFF063A32),Color(0xFF49191B),Color(0xFF503412),Color(0xFF26352B),Color(0xFF482A14),Color(0xFF293344),Color(0xFF492035),Color(0xFF162344),Color(0xFF37261C))
private val dayGlass=listOf(Color(0xFFEAF4FF),Color(0xFFE3F3F4),Color(0xFFFFF6E7),Color(0xFFFFF0DB),Color(0xFFFFF1F6),Color(0xFFEAF7EF),Color(0xFFFFF2E8),Color(0xFFFFF6D6),Color(0xFFFFFAEC),Color(0xFFFFF3D9),Color(0xFFF1F3F7),Color(0xFFFFF1F4),Color(0xFFEBF1FF),Color(0xFFFFF1DF))
private val edgeTint=listOf(Color(0xFFC7EAFF),Color(0xFFA5EAEC),Color(0xFFFFE09B),Color(0xFFFFBA6D),Color(0xFFFFB7EA),Color(0xFFB2EBDD),Color(0xFFFFB083),Color(0xFFFFDF77),Color(0xFFF3CC91),Color(0xFFFFDA9B),Color(0xFFC9DEFA),Color(0xFFFFCDD8),Color(0xFFBED7FF),Color(0xFFFFDA85))
private class Atmosphere(a:MainActivity){
    val prefs=a.getSharedPreferences("atelier_atmosphere",0)
    var mode by mutableStateOf(prefs.getInt("mode",15).coerceIn(0,15))
    var city by mutableStateOf(prefs.getInt("city",0).coerceIn(cities.indices))
    var motion by mutableStateOf(prefs.getBoolean("motion",true))
    var automatic by mutableStateOf(season(java.time.LocalDateTime.now(),null))
    var active by mutableStateOf(true)
    var power by mutableStateOf(false)
    var forecast by mutableStateOf(false)
    val index get()=if(mode==15)automatic else mode
}
private val LocalAtmosphere=compositionLocalOf<Atmosphere>{error("Atmosphere missing")}
private fun festival(now:java.time.LocalDateTime):Int?{
    val d=now.monthValue*100+now.dayOfMonth
    return when(d){
        in 1220..1226->2
        1231,101->13
        815->8
        else->calendarDays[now.year*10000+d]
    }
}
private fun season(now:java.time.LocalDateTime,sky:String?):Int{
    festival(now)?.let{return it}
    val s=sky.orEmpty()
    return when{
        "snow" in s||"sleet" in s->0
        "rain" in s||"thunder" in s->1
        now.monthValue in listOf(12,1,2)->0
        "cloud" in s||"fog" in s->10
        now.hour !in 6..17->12
        now.monthValue==3->11
        s.isEmpty()&&now.monthValue in 6..9->1
        s.isEmpty()&&now.monthValue in 10..11->14
        else->9
    }
}
private suspend fun skyCode(state:Atmosphere,city:Int):String?{
    val coords=coordinates[city].split(",")
    if(coords.size!=2)return null
    val prefs=state.prefs
    val now=System.currentTimeMillis()
    if(!state.power&&now-prefs.getLong("try$city",0) !in 0L..3600000L){
        prefs.edit().putLong("try$city",now).apply()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
            runCatching{
                val conn=java.net.URL("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat="+coords[0]+"&lon="+coords[1]).openConnection() as java.net.HttpURLConnection
                try{
                    conn.connectTimeout=6000;conn.readTimeout=8000
                    conn.setRequestProperty("User-Agent","ClothOFit/4.2 https://musicbirth0.github.io/Garments-App/")
                    val json=org.json.JSONObject(conn.inputStream.bufferedReader().use{it.readText()})
                    val symbol=json.getJSONObject("properties").getJSONArray("timeseries").getJSONObject(0).getJSONObject("data").getJSONObject("next_1_hours").getJSONObject("summary").getString("symbol_code")
                    prefs.edit().putString("sky$city",symbol).putLong("time$city",now).apply()
                }finally{conn.disconnect()}
            }
        }
    }
    return if(now-prefs.getLong("time$city",0) in 0L..21600000L)prefs.getString("sky$city",null)else null
}
@Composable private fun rememberAtmosphere(a:MainActivity):Atmosphere{
    val state=remember(a){Atmosphere(a)}
    DisposableEffect(a){
        val observer=LifecycleEventObserver{_,_->state.active=a.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        a.lifecycle.addObserver(observer)
        onDispose{a.lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(state.mode,state.city,state.active){
        if(!state.active)return@LaunchedEffect
        while(true){
            state.power=a.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode||!android.animation.ValueAnimator.areAnimatorsEnabled()
            if(state.mode==15){
                val now=java.time.LocalDateTime.now()
                val sky=if(festival(now)==null)skyCode(state,state.city)else null
                state.forecast=sky!=null
                state.automatic=season(now,sky)
            }
            kotlinx.coroutines.delay(60000)
        }
    }
    return state
}
@Composable private fun seasonTint(fallback:Color):Color{
    val i=LocalAtmosphere.current.index
    return if(i==14)fallback else (if(LocalLight.current)dayGlass[i] else nightGlass[i]).copy(alpha=.96f)
}
@Composable private fun seasonBrush(fallback:Brush):Brush{
    val i=LocalAtmosphere.current.index
    if(i==14)return fallback
    if(!LocalLight.current&&i==0)return Brush.linearGradient(listOf(Color(0xED18334B),Color(0xE6071626),Color(0xEE10293E)))
    val c=if(LocalLight.current)dayGlass[i]else nightGlass[i]
    return Brush.linearGradient(listOf(lerp(c,Color.White,.08f).copy(alpha=.97f),c.copy(alpha=.88f),lerp(c,Color.Black,.05f).copy(alpha=.96f)))
}
@Composable private fun seasonEdge():Brush{
    val i=LocalAtmosphere.current.index
    if(i==14)return if(LocalLight.current)PearlEdge else MidnightEdge
    val edge=if(LocalLight.current)Color.White else edgeTint[i]
    return Brush.linearGradient(listOf(edge,edge.copy(alpha=.28f),edge.copy(alpha=.8f)))
}
@Composable private fun Modifier.trimSeason(width:Int=26):Modifier{
    val i=LocalAtmosphere.current.index
    if(i==0&&(width==57||width==27||width==58)){
        val frame=painterResource(R.drawable.snow_rim)
        return this.drawWithContent{
            drawContent()
            val w=size.width
            val h=size.height
            withTransform({translate(-w*.011f,-h*.13f)}){
                with(frame){draw(androidx.compose.ui.geometry.Size(w*1.022f,h*1.17f))}
            }
        }
    }
    if(i!=2||width==57)return this
    val hat=painterResource(R.drawable.santa_cap)
    return this.drawWithContent{
        drawContent()
        val w=width.dp.toPx()
        withTransform({translate(size.width-w*.98f,if(width==56)0f else -w*.19f)}){
            with(hat){draw(androidx.compose.ui.geometry.Size(w,w*.91f))}
        }
    }
}
@Composable private fun AtmosphereBackdrop(a:MainActivity,state:Atmosphere,light:Boolean,home:Boolean,scroll:androidx.compose.foundation.ScrollState){
    val i=state.index
    val resource=when(i){0->if(light)R.raw.winter_day else R.raw.winter_night;1->R.raw.monsoon;2->R.raw.christmas;3->R.raw.deepavali;in 4..8->R.raw.festivals;else->R.raw.skies}
    val cols=if(i<4)4 else 5
    val col=when(i){in 0..3->i;in 4..8->i-4;else->i-9}
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null,i,light){
        value=null
        value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
            runCatching{
                a.resources.openRawResource(resource).use{stream->
                    @Suppress("DEPRECATION")
                    val dec=android.graphics.BitmapRegionDecoder.newInstance(stream,false)!!
                    try{
                        if(i<=3){
                            val x=if(i==0||light)0 else dec.width/2
                            val w=if(i==0)dec.width else dec.width/2
                            dec.decodeRegion(android.graphics.Rect(x+3,0,x+w-3,dec.height),null)!!.asImageBitmap()
                        }else{
                        val h=dec.height/2
                        val y=if(light)0 else h
                        dec.decodeRegion(android.graphics.Rect(col*dec.width/cols+3,y+3,(col+1)*dec.width/cols-3,y+h-3),null)!!.asImageBitmap()
                        }
                    }finally{dec.recycle()}
                }
            }.getOrNull()
        }
    }
    bitmap?.let{Image(it,null,Modifier.fillMaxSize(),contentScale=if(i<=3)ContentScale.Crop else ContentScale.FillBounds)}
    val veil=if(light)Color(0xFFFFFCF6) else Color(0xFF06090F)
    val opacity=if(home).22f else .64f
    if(home&&!light&&i<=3){
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to veil.copy(alpha=.16f),.15f to veil.copy(alpha=if(i==0).29f else .55f),.25f to veil.copy(alpha=.10f),.65f to veil.copy(alpha=.36f),1f to Color.Transparent)))
    }else
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(veil.copy(alpha=.72f),veil.copy(alpha=if(home).48f else .72f),veil.copy(alpha=opacity),veil.copy(alpha=opacity)))))
    if(home&&state.motion&&state.active&&!state.power&&!scroll.isScrollInProgress){
        val phase=remember(i){mutableStateOf(0f)}
        LaunchedEffect(i){
            while(true){kotlinx.coroutines.delay(50);phase.value+=.05f}
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer{}){
            val t=phase.value
            for(n in 0 until 24){
                val x=size.width*((n*47%101)/101f)+kotlin.math.sin(t+n)*6.dp.toPx()
                val y=size.height*((n*.371f+t*(if(i==1).37f else .044f+n%5*.008f))%1f)
                val r=(1+n%3*.6f).dp.toPx()
                when(i){
                    1->drawLine(Color.White.copy(alpha=.62f),Offset(x,y),Offset(x-2.dp.toPx(),y+14.dp.toPx()),.85.dp.toPx())
                    0,2->drawCircle(Color.White.copy(alpha=.92f),r,Offset(x,y))
                    11,4->drawOval(if(n%2==0)Color(0xDDF98C9F)else Color(0xDDFFD28B),Offset(x,y),androidx.compose.ui.geometry.Size(r*3,r*1.7f))
                    else->drawCircle(Color(0xFFFFDE91).copy(alpha=.45f+.38f*kotlin.math.sin(t*1.3f+n)),r,Offset(x,size.height*(n*.371f%1f)))
                }
            }
        }
    }
}
@Composable private fun AtmosphereControls(){
    val state=LocalAtmosphere.current
    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp)){
        AtmosphereChoice("Atmosphere",scenes,state.mode){state.mode=it;state.prefs.edit().putInt("mode",it).apply()}
        if(state.mode==15){
            AtmosphereChoice("Weather area",cities,state.city){state.city=it;state.prefs.edit().putInt("city",it).apply()}
            Text(scenes[state.index]+if(state.forecast)" · Forecast from MET Norway" else " · Local calendar",fontSize=13.sp)
            if(state.city!=cities.lastIndex)Text("City forecast adapted from MET Norway · CC BY 4.0 · api.met.no",fontSize=11.sp,lineHeight=15.sp)
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("Background motion",Modifier.weight(1f),fontSize=14.sp)
            Switch(checked=state.motion,onCheckedChange={state.motion=it;state.prefs.edit().putBoolean("motion",it).apply()})
        }
    }
}
@Composable private fun AtmosphereChoice(title:String,options:List<String>,value:Int,change:(Int)->Unit){
    var open by remember{mutableStateOf(false)}
    Row(Modifier.fillMaxWidth().clickable{open=true}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
        Text(title,Modifier.weight(1f),fontSize=14.sp,fontWeight=FontWeight.SemiBold)
        Box{
            TextButton(onClick={open=true}){Text(options[value],fontSize=13.sp);Icon(Icons.Default.ArrowDropDown,null)}
            DropdownMenu(expanded=open,onDismissRequest={open=false},modifier=Modifier.heightIn(max=360.dp)){
                options.forEachIndexed{n,label->DropdownMenuItem(text={Text(label)},onClick={change(n);open=false})}
            }
        }
    }
}

@Composable private fun PhotoSourceIcon(index:Int,ink:Color){
    Canvas(Modifier.size(24.dp)){
        val u=size.width/24f
        val line=Stroke(1.65f*u,cap=androidx.compose.ui.graphics.StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round)
        val p=Path()
        when(index){
            0->{
                drawRoundRect(ink,Offset(2*u,3*u),androidx.compose.ui.geometry.Size(20*u,18*u),androidx.compose.ui.geometry.CornerRadius(4*u),style=line)
                drawCircle(ink,2*u,Offset(8*u,9*u))
                p.moveTo(3*u,18*u);p.lineTo(9*u,13*u);p.lineTo(12*u,16*u);p.lineTo(17*u,10*u);p.lineTo(22*u,16*u)
            }
            1->{
                p.moveTo(2*u,7*u);p.lineTo(7*u,7*u);p.lineTo(9*u,4*u);p.lineTo(15*u,4*u);p.lineTo(17*u,7*u);p.lineTo(22*u,7*u)
                p.lineTo(22*u,20*u);p.lineTo(2*u,20*u);p.close()
                drawCircle(ink,4*u,Offset(12*u,13*u),style=line)
            }
            else->{
                p.moveTo(2*u,5*u);p.lineTo(9*u,5*u);p.lineTo(12*u,8*u);p.lineTo(22*u,8*u);p.lineTo(22*u,20*u);p.lineTo(2*u,20*u);p.close()
                p.moveTo(2*u,11*u);p.lineTo(22*u,11*u)
            }
        }
        drawPath(p,ink,style=line)
    }
}
@Composable private fun SamplePhotoMenu(a:MainActivity,existing:Boolean,close:()->Unit){
    val reveal=remember{Animatable(0f)}
    var ending by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    fun finish(action:()->Unit={}){
        if(ending)return
        ending=true
        scope.launch{
            reveal.animateTo(0f,tween(100))
            close()
            action()
        }
    }
    LaunchedEffect(Unit){reveal.animateTo(1f,tween(120))}
    val panel=if(LocalLight.current)Color(0xFFFFFAF3)else Color(0xFF272524)
    val ink=if(LocalLight.current)BubbleInk else Color(0xFFFFFAF2)
    val accent=brass()
    androidx.compose.ui.window.Dialog(onDismissRequest={finish()},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
        Box(Modifier.fillMaxSize().clickable(interactionSource=remember{MutableInteractionSource()},indication=null){finish()}.safeDrawingPadding().padding(14.dp),contentAlignment=Alignment.BottomCenter){
            Column(Modifier.widthIn(max=460.dp).fillMaxWidth().graphicsLayer{
                alpha=reveal.value
                translationY=22.dp.toPx()*(1f-reveal.value)
            }.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Surface(color=panel,contentColor=ink,shape=RoundedCornerShape(24.dp),border=BorderStroke(1.dp,accent.copy(alpha=.24f))){
                    Column(Modifier.fillMaxWidth()){
                        Text(if(existing)"Photo options" else "Add garment photo",Modifier.align(Alignment.CenterHorizontally).padding(14.dp),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=accent)
                        val labels=listOf("Photo Library","Take Photo","Choose File","Edit photo","Remove photo")
                        labels.take(if(existing)5 else 3).forEachIndexed{i,label->
                            Box(Modifier.fillMaxWidth().padding(horizontal=18.dp).height(1.dp).background(ink.copy(alpha=.10f)))
                            Row(Modifier.fillMaxWidth().clickable{finish{
                                when(i){
                                    0->try{
                                        val pick=ActivityResultContracts.PickVisualMedia()
                                        val request=androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        a.startActivityForResult(pick.createIntent(a,request),104)
                                    }catch(_:android.content.ActivityNotFoundException){a.captureComposePhoto(true)}
                                    1->a.captureComposePhoto(false)
                                    2->a.captureComposePhoto(true)
                                    3->a.editComposePhoto()
                                    else->a.removeComposePhoto()
                                }
                            }}.heightIn(min=54.dp).padding(horizontal=20.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                                val tint=if(i==4)MaterialTheme.colorScheme.error else accent
                                Text(label,Modifier.weight(1f),fontSize=17.sp,color=if(i==4)tint else ink)
                                if(i<3)PhotoSourceIcon(i,tint)else Icon(if(i==3)Icons.Default.Edit else Icons.Default.Delete,null,tint=tint)
                            }
                        }
                    }
                }
                Surface(onClick={finish()},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),color=panel){
                    Text("Cancel",Modifier.padding(15.dp),color=accent,fontWeight=FontWeight.SemiBold,fontSize=17.sp,textAlign=TextAlign.Center)
                }
            }
        }
    }
}
