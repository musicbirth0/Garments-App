package com.garments.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.*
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

object ComposeWorkspace {
    @JvmStatic fun mount(activity: MainActivity, page: String, light: Boolean) {
        activity.setContent {
            MaterialTheme(colorScheme = if(light) lightColorScheme(
                primary=Color(0xFF087EA0), onPrimary=Color.White, background=Color(0xFFF1F6FA), surface=Color(0xFFF8FCFF), onSurface=Color(0xFF12283D), surfaceVariant=Color(0xFFE0EDF5)
            ) else darkColorScheme(
                primary=Color(0xFF66E3D5), onPrimary=Color(0xFF062C40), background=Color(0xFF06283E), surface=Color(0xFF163D56), onSurface=Color(0xFFF4FAFF), surfaceVariant=Color(0xFF24526A)
            )) {
                Workspace(activity,page,light)
            }
        }
    }
}

private data class Nav(val page:String,val title:String,val icon:ImageVector)
private val navs=listOf(Nav("Home","Home",Icons.Default.Home),Nav("Barcode","Scan",Icons.Default.Search),Nav("Samples","Samples",Icons.Default.List),Nav("Masters","Masters",Icons.Default.Refresh),Nav("More","More",Icons.Default.Settings))

private val WhiteIce=Color(0xFFF2FAFF)
private val Mint=Color(0xFF66E3D5)
private val Navy=Color(0xFF071C35)
private val LocalLight=compositionLocalOf{false}

@Composable private fun BackgroundPlate(light:Boolean,home:Boolean){
    Canvas(Modifier.fillMaxSize()){
        val h=if(light&&home)size.height*.46f else size.height
        drawRect(brush=Brush.linearGradient(listOf(Color(0xFF061C35),Color(0xFF094361),Color(0xFF117F87)),start=Offset.Zero,end=Offset(size.width,h)),size=androidx.compose.ui.geometry.Size(size.width,h))
        drawCircle(Color(0xFF07324F).copy(alpha=.65f),radius=size.width*.83f,center=Offset(size.width*.93f,-h*.05f))
        drawCircle(Color(0xFF24BDD1).copy(alpha=.10f),radius=size.width*.88f,center=Offset(size.width*1.1f,h*.18f))
        drawCircle(Color(0xFF20BEB3).copy(alpha=.15f),radius=size.width*.65f,center=Offset(-size.width*.17f,h*.92f))
        for(i in 0..9){
            val x=size.width*(.06f+((i*37)%89)/100f)
            val y=h*(.07f+((i*23)%77)/100f)
            drawCircle(WhiteIce.copy(alpha=.24f),radius=if(i%3==0)2.5.dp.toPx() else 1.4.dp.toPx(),center=Offset(x,y))
        }
        for(i in -2..8){drawLine(Color.White.copy(alpha=.025f),Offset(i*size.width/6f,0f),Offset(i*size.width/6f-size.width*.6f,h),strokeWidth=1.dp.toPx())}
        if(light&&home)drawRect(Color(0xFFF1F6FA),topLeft=Offset(0f,h),size=androidx.compose.ui.geometry.Size(size.width,size.height-h))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Workspace(a:MainActivity,page:String,light:Boolean){
    CompositionLocalProvider(LocalLight provides light){
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
            BackgroundPlate(light,page=="Home")
            Scaffold(
                topBar={TopAppBar(
                    colors=TopAppBarDefaults.topAppBarColors(containerColor=Color.Transparent,titleContentColor=WhiteIce,navigationIconContentColor=WhiteIce,actionIconContentColor=WhiteIce),
                    title={Row(verticalAlignment=Alignment.CenterVertically){
                        if(page=="Home"){Surface(shape=RoundedCornerShape(15.dp),color=Color.White){Image(painterResource(R.drawable.garments_launcher),null,Modifier.size(44.dp).padding(5.dp))};Spacer(Modifier.width(10.dp))}
                        Column{Text(if(page=="Home")"Cloth ’O’ Fit" else if(page=="Masters")"Masters & sync" else if(page=="Barcode")"Barcode master" else page,fontWeight=FontWeight.Bold);if(page=="Home")Text("GARMENT WORKSPACE",style=MaterialTheme.typography.labelSmall,color=WhiteIce.copy(alpha=.7f))}
                    }},
                    navigationIcon={if(page!="Home")IconButton(onClick={a.navigate("Home")}){Icon(Icons.Default.ArrowBack,"Back")}},
                    actions={IconButton(onClick={a.navigate("Masters")}){Icon(Icons.Default.Refresh,"Sync",tint=Mint)}})},
                bottomBar={Surface(modifier=Modifier.navigationBarsPadding().padding(horizontal=12.dp,vertical=8.dp).fillMaxWidth().shadow(8.dp,RoundedCornerShape(26.dp)),shape=RoundedCornerShape(26.dp),color=Navy.copy(alpha=.97f),border=BorderStroke(1.dp,WhiteIce.copy(alpha=.20f))){
                    Row(Modifier.fillMaxWidth().padding(vertical=7.dp,horizontal=4.dp),horizontalArrangement=Arrangement.SpaceEvenly){
                        navs.forEach{n->
                            val active=page==n.page||(page=="New Sample"&&n.page=="Samples")
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable{if(!active)a.navigate(n.page)}.padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){
                                Box(Modifier.width(48.dp).height(32.dp).clip(RoundedCornerShape(13.dp)).background(if(active)Brush.linearGradient(listOf(Color(0xFF1DAFCE),Color(0xFF1272A6)))else Brush.linearGradient(listOf(Color.Transparent,Color.Transparent))),contentAlignment=Alignment.Center){Icon(n.icon,n.title,tint=if(active)Color.White else Color(0xFF9EB6CC),modifier=Modifier.size(22.dp))}
                                Text(n.title,style=MaterialTheme.typography.labelSmall,color=if(active)WhiteIce else Color(0xFF9EB6CC),fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }},
                containerColor=Color.Transparent
            ){padding->
                key(page){
                    val motion=remember{Animatable(0f)}
                    LaunchedEffect(page){motion.animateTo(1f,tween(350))}
                    val frame=Modifier.padding(padding).fillMaxSize().graphicsLayer{rotationY=(1f-motion.value)*-82f;cameraDistance=14f*density;alpha=.65f+.35f*motion.value;transformOrigin=androidx.compose.ui.graphics.TransformOrigin(0f,.5f)}
                    when(page){
                        "New Sample"->SampleForm(a,frame)
                        "Barcode","Samples"->Column(frame.verticalScroll(rememberScrollState())){AndroidView(factory={a.legacyContent(page)},modifier=Modifier.fillMaxWidth())}
                        else->Column(frame.verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                            when(page){"Home"->Dashboard(a);"Masters"->Masters(a);else->Settings(a,light)}
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Section(text:String){Text(text,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}
@Composable private fun Panel(content:@Composable ColumnScope.()->Unit){
    val light=LocalLight.current
    Card(shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=if(light)Color.White.copy(alpha=.95f) else WhiteIce.copy(alpha=.105f),contentColor=if(light)Color(0xFF12283D) else WhiteIce),border=BorderStroke(1.dp,if(light)Color(0xFFDCE6EF) else WhiteIce.copy(alpha=.22f)),modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable private fun Action(text:String,sub:String,icon:ImageVector,onClick:()->Unit){
    val light=LocalLight.current
    Surface(onClick=onClick,shape=RoundedCornerShape(13.dp),color=if(light)Color(0xFFE4EEF6) else WhiteIce.copy(alpha=.085f),contentColor=if(light)Color(0xFF12283D) else WhiteIce,modifier=Modifier.fillMaxWidth()){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Icon(icon,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(text,fontWeight=FontWeight.Medium);Text(sub,style=MaterialTheme.typography.bodySmall)};Icon(Icons.Default.KeyboardArrowRight,null)}
    }
}
@Composable private fun Tile(title:String,value:String,icon:ImageVector,tint:Color,modifier:Modifier,onClick:()->Unit){
    Surface(onClick=onClick,modifier=modifier,shape=RoundedCornerShape(17.dp),color=WhiteIce.copy(alpha=.13f),contentColor=WhiteIce,border=BorderStroke(1.dp,WhiteIce.copy(alpha=.25f))){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Box(Modifier.size(39.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(tint.copy(alpha=.9f),tint.copy(alpha=.45f)))),contentAlignment=Alignment.Center){Icon(icon,null,tint=Color.White,modifier=Modifier.size(23.dp))}
            Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis);Text(value,fontSize=23.sp,fontWeight=FontWeight.Bold,color=if(title=="Pending sync")Color(0xFFFFCF67)else WhiteIce,maxLines=1)}
        }
    }
}
@Composable private fun QuickTile(text:String,icon:ImageVector,tint:Color,modifier:Modifier,onClick:()->Unit){
    val light=LocalLight.current
    Surface(onClick=onClick,modifier=modifier,shape=RoundedCornerShape(18.dp),color=if(light)Color.White.copy(alpha=.94f)else WhiteIce.copy(alpha=.12f),contentColor=if(light)Navy else WhiteIce,border=BorderStroke(1.dp,if(light)Color(0xFFD9E5EF)else WhiteIce.copy(alpha=.22f))){
        Column(Modifier.padding(10.dp).height(84.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(tint,tint.copy(alpha=.6f)))),contentAlignment=Alignment.Center){Icon(icon,null,tint=Color.White,modifier=Modifier.size(22.dp))}
            Spacer(Modifier.height(7.dp));Text(text,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=2)
        }
    }
}
@Composable private fun Dashboard(a:MainActivity){
    val light=LocalLight.current
    val now=remember{java.util.Calendar.getInstance()}
    val hour=now.get(java.util.Calendar.HOUR_OF_DAY)
    val greeting=if(hour<12)"Good morning" else if(hour<17)"Good afternoon" else "Good evening"
    Text(greeting,color=WhiteIce.copy(alpha=.75f),style=MaterialTheme.typography.bodyLarge)
    Text("Your workspace",color=WhiteIce,fontSize=30.sp,fontWeight=FontWeight.Bold)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.SpaceBetween){
        Text(java.text.SimpleDateFormat("h:mm a",java.util.Locale.getDefault()).format(now.time),color=WhiteIce,fontSize=32.sp,fontWeight=FontWeight.Bold)
        Text(java.text.SimpleDateFormat("EEEE, d MMM",java.util.Locale.getDefault()).format(now.time),color=WhiteIce.copy(alpha=.78f),style=MaterialTheme.typography.bodySmall)
    }
    Surface(shape=RoundedCornerShape(18.dp),color=WhiteIce.copy(alpha=.09f),contentColor=WhiteIce,border=BorderStroke(1.dp,WhiteIce.copy(alpha=.17f))){
        Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Refresh,null,tint=Mint,modifier=Modifier.size(19.dp));Spacer(Modifier.width(8.dp));Text("Master sync",Modifier.weight(1f),fontWeight=FontWeight.Medium);Text(if(a.configured())"Configured" else "Setup required",color=Mint,style=MaterialTheme.typography.labelMedium)}
    }
    Surface(shape=RoundedCornerShape(24.dp),color=Color(0xFF104463).copy(alpha=.93f),border=BorderStroke(1.dp,WhiteIce.copy(alpha=.25f))){
        Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                Tile("Total samples",a.metric("samples"),Icons.Default.List,Color(0xFF238BDB),Modifier.weight(1f)){a.navigate("Samples")}
                Tile("Vendors",a.metric("vendors"),Icons.Default.Person,Color(0xFF18B698),Modifier.weight(1f)){a.navigate("Masters")}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                Tile("Item master",a.metric("items"),Icons.Default.Search,Color(0xFF9479C9),Modifier.weight(1f)){a.navigate("Barcode")}
                Tile("Pending sync",a.metric("pending"),Icons.Default.Refresh,Color(0xFFB69A42),Modifier.weight(1f)){a.navigate("Masters")}
            }
        }
    }
    Surface(onClick={a.navigate("New Sample")},shape=RoundedCornerShape(24.dp),color=if(light)Color.White.copy(alpha=.95f)else WhiteIce.copy(alpha=.15f),contentColor=if(light)Navy else WhiteIce,border=BorderStroke(1.dp,if(light)Color(0xFFD9E5EF)else WhiteIce.copy(alpha=.25f))){
        Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(Color(0xFF1DB7BF),Color(0xFF276DA6)))),contentAlignment=Alignment.Center){Icon(Icons.Default.Add,null,tint=Color.White,modifier=Modifier.size(32.dp))}
            Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text("Create new sample",fontSize=19.sp,fontWeight=FontWeight.Bold);Text("Add product, size, colour and more",style=MaterialTheme.typography.bodySmall)}
            Icon(Icons.Default.ArrowForward,null,tint=if(light)Color(0xFF087EA0)else Mint)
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
        Text("Layered glass interface · Compact sample fields · Refined navigation",style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={a.action("update")}){Text("Check for updates")}
    }
}
@Composable private fun Masters(a:MainActivity){
    Panel{
        Section("Backend connection");Text(if(a.configured())"Connection configured" else "Activate this device to connect")
        Action("Scan setup QR","Activate this phone",Icons.Default.Add){a.action("setup")}
        Action("Show setup QR","Share with authorised staff",Icons.Default.Share){a.action("share")}
        Action("Connection settings","URL and access key",Icons.Default.Settings){a.action("configure")}
    }
    Panel{Section("Item master");Text(a.metric("items")+" records • "+a.masterStatus(101));OutlinedButton(onClick={a.action("item")}){Text("Import CSV")}}
    Panel{Section("Vendor master");Text(a.metric("vendors")+" records • "+a.masterStatus(102));OutlinedButton(onClick={a.action("vendor")}){Text("Import CSV")}}
    Button(onClick={a.action("refresh")},modifier=Modifier.fillMaxWidth()){Text("Refresh master data")}
    OutlinedButton(onClick={a.action("sync")},modifier=Modifier.fillMaxWidth()){Text("Sync pending samples")}
}
@Composable private fun Settings(a:MainActivity,light:Boolean){
    Panel{Section("Appearance");Row(verticalAlignment=Alignment.CenterVertically){Text("Light theme",Modifier.weight(1f));Switch(checked=light,onCheckedChange={a.action("theme")})}}
    Panel{Section("Device setup");Action("Scan setup QR","Configure another device",Icons.Default.Add){a.action("setup")};Action("Show setup QR","Share private connection",Icons.Default.Share){a.action("share")};Action("Backend settings","Manage connection",Icons.Default.Settings){a.action("configure")}}
    Panel{Section("App updates");Text(a.versionLabel());Button(onClick={a.action("update")},modifier=Modifier.fillMaxWidth()){Text("Check for updates")}}
}
private data class Field(val title:String,val key:String,val multi:Boolean=false,val custom:Boolean=true)
private val fields=listOf(Field("Vendor","vendor",false,false),Field("Brand","category2",false,false),Field("Product","dept",false,false),Field("DGN No.","category1"),Field("Size","category4",true),Field("Colour","string_desc5",true),Field("Style 1","category5"),Field("Style 2","string_desc1"),Field("Neck","string_desc4"),Field("Fabric","string_desc3"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SampleForm(a:MainActivity,modifier:Modifier){
    val values=remember{mutableStateMapOf<String,String>()}
    val sizes=remember{mutableStateListOf<String>()};val colours=remember{mutableStateListOf<String>()}
    var price by remember{mutableStateOf("")};var photo by remember{mutableStateOf<Bitmap?>(null)}
    var picker by remember{mutableStateOf<Field?>(null)}
    LaunchedEffect(Unit){a.beginComposeSample()}
    DisposableEffect(a){a.watchPhoto(Runnable{photo=a.currentPhoto()});onDispose{a.watchPhoto(null)}}
    fun clearDetails(){fields.drop(3).forEach{values.remove(it.key)};sizes.clear();colours.clear()}
    fun apply(f:Field,x:String){if(values[f.key]!=x){values[f.key]=x;when(f.key){"vendor"->{values.remove("category2");values.remove("dept");clearDetails()};"category2"->{values.remove("dept");clearDetails()};"dept"->clearDetails()}}}
    fun enabled(f:Field)=when(f.key){"vendor"->true;"category2"->!values["vendor"].isNullOrEmpty();"dept"->!values["category2"].isNullOrEmpty();else->!values["dept"].isNullOrEmpty()}
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Text("Create sample",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        Text("Product details, garment image and pricing",style=MaterialTheme.typography.bodySmall)
        Panel{
            Section("01 · Product details")
            @Composable fun SelectBox(f:Field,m:Modifier=Modifier){
                val selected=if(f.key=="category4")sizes else colours
                val shown=if(f.multi)selected.joinToString(", ") else values[f.key].orEmpty()
                Surface(modifier=m,shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant,onClick={if(enabled(f))picker=f},enabled=enabled(f)){
                    Column(Modifier.padding(12.dp)){
                        Text(f.title,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                        Row(verticalAlignment=Alignment.CenterVertically){Text(shown.ifEmpty{"Select"},Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);Icon(Icons.Default.ArrowDropDown,null)}
                    }
                }
            }
            SelectBox(fields[0])
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){SelectBox(fields[1],Modifier.weight(1f));SelectBox(fields[2],Modifier.weight(1f))}
            SelectBox(fields[3])
            for(i in 4..8 step 2){Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){SelectBox(fields[i],Modifier.weight(1f));SelectBox(fields[i+1],Modifier.weight(1f))}}
            Text(sizes.size.toString()+" sizes × "+colours.size+" colours · "+sizes.size*colours.size+" rows",style=MaterialTheme.typography.labelSmall)
        }
        Panel{
            Section("02 · Garment photo")
            if(photo!=null)Image(photo!!.asImageBitmap(),null,Modifier.fillMaxWidth().height(180.dp),contentScale=ContentScale.Fit)
            else Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().height(100.dp)){Box(contentAlignment=Alignment.Center){Text("Add a garment image")}}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={a.captureComposePhoto(false)},modifier=Modifier.weight(1f)){Text("Camera")};OutlinedButton(onClick={a.captureComposePhoto(true)},modifier=Modifier.weight(1f)){Text("Gallery")}}
            if(photo!=null)OutlinedButton(onClick={a.editComposePhoto()}){Text("Edit photo background")}
        }
        Panel{Section("03 · Pricing");OutlinedTextField(value=price,onValueChange={price=it},label={Text("Rate (INR)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth())}
        Button(onClick={a.saveComposeSample(values["vendor"].orEmpty(),values["category2"].orEmpty(),values["dept"].orEmpty(),values.filterKeys{it !in listOf("vendor","category2","dept")},sizes.toSet(),colours.toSet(),price)},modifier=Modifier.fillMaxWidth().height(54.dp),shape=RoundedCornerShape(14.dp)){Text("Save sample")}
    }
    picker?.let{f->
        val selected=if(f.key=="category4")sizes else colours
        PickerSheet(a,f,values["vendor"].orEmpty(),if(f.key=="category2")"" else values["category2"].orEmpty(),if(f.key=="category2"||f.key=="dept")"" else values["dept"].orEmpty(),if(f.multi)selected.toSet() else emptySet(),onClose={picker=null},onSingle={apply(f,it);picker=null},onMulti={selected.clear();selected.addAll(it);picker=null})
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun PickerSheet(a:MainActivity,f:Field,vendor:String,brand:String,dept:String,initial:Set<String>,onClose:()->Unit,onSingle:(String)->Unit,onMulti:(Set<String>)->Unit){
    var options by remember(f.key){mutableStateOf<List<String>>(emptyList())}
    var loading by remember(f.key){mutableStateOf(true)};var error by remember(f.key){mutableStateOf("")};var query by remember(f.key){mutableStateOf("")}
    val selected=remember(f.key){mutableStateListOf<String>().apply{addAll(initial)}}
    LaunchedEffect(f.key,vendor,brand,dept){a.loadOptions(f.key,vendor,brand,dept,{options=it;loading=false},{error=it;loading=false})}
    val filtered=options.filter{it.contains(query,true)}
    ModalBottomSheet(onDismissRequest=onClose,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().padding(horizontal=20.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Select "+f.title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
            OutlinedTextField(value=query,onValueChange={query=it},leadingIcon={Icon(Icons.Default.Search,null)},placeholder={Text("Search "+f.title.lowercase())},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp))
            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth()) else if(error.isNotEmpty())Text("Master lookup failed: "+error) else Text(if(options.isEmpty())"No matching master data. Refresh masters or check previous selections." else filtered.size.toString()+" options",style=MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max=320.dp)){
                items(filtered){x->Surface(onClick={if(f.multi){if(x in selected)selected.remove(x) else selected.add(x)}else onSingle(x)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(10.dp),color=if(x in selected)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface){
                    Row(Modifier.padding(horizontal=12.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Text(x,Modifier.weight(1f));if(f.multi)Checkbox(checked=x in selected,onCheckedChange=null)else Icon(Icons.Default.KeyboardArrowRight,null)}
                }}
            }
            if(f.custom&&query.isNotBlank()&&options.none{it.equals(query.trim(),true)})OutlinedButton(onClick={val x=query.trim();if(f.multi){if(x !in selected)selected.add(x);query=""}else onSingle(x)},modifier=Modifier.fillMaxWidth()){Text("+ Add custom value")}
            if(f.multi){Text(selected.joinToString(", "),style=MaterialTheme.typography.bodySmall);Button(onClick={onMulti(selected.toSet())},modifier=Modifier.fillMaxWidth()){Text("Apply ("+selected.size+")")}}
        }
    }
}
