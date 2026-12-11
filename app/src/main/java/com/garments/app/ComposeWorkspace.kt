package com.garments.app

import android.graphics.Bitmap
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
                primary=Color(0xFF087F70), background=Color(0xFFF2F6F3), surface=Color.White,
                onSurface=Color(0xFF162C26), surfaceVariant=Color(0xFFE3EEE8)
            ) else darkColorScheme(
                primary=Color(0xFF62D9B5), onPrimary=Color(0xFF103A2D),
                background=Color(0xFF101C19), surface=Color(0xFF1C2D27),
                onSurface=Color(0xFFEAF5EF), surfaceVariant=Color(0xFF30453C)
            )) {
                Workspace(activity,page,light)
            }
        }
    }
}

private data class Nav(val page:String,val title:String,val icon:ImageVector)
private val navs=listOf(Nav("Home","Home",Icons.Default.Home),Nav("Barcode","Scan",Icons.Default.Search),Nav("Samples","Samples",Icons.Default.List),Nav("Masters","Masters",Icons.Default.Refresh),Nav("More","More",Icons.Default.Settings))

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Workspace(a:MainActivity,page:String,light:Boolean){
    Scaffold(
        topBar={TopAppBar(title={Column{Text(if(page=="Home") "Cloth ’O’ Fit" else if(page=="Masters") "Masters & sync" else if(page=="Barcode") "Barcode master" else page, fontWeight=FontWeight.SemiBold);if(page=="Home")Text("GARMENT WORKSPACE",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)}},navigationIcon={if(page!="Home")IconButton(onClick={a.navigate("Home")}){Icon(Icons.Default.ArrowBack,"Back")}},actions={IconButton(onClick={a.navigate("Masters")}){Icon(Icons.Default.Refresh,"Sync")}})},
        bottomBar={NavigationBar{navs.forEach{n->NavigationBarItem(selected=page==n.page||(page=="New Sample"&&n.page=="Samples"),onClick={a.navigate(n.page)},icon={Icon(n.icon,n.title)},label={Text(n.title,style=MaterialTheme.typography.labelSmall)})}}},
        containerColor=MaterialTheme.colorScheme.background
    ){padding->
        key(page){
            when(page){
                "New Sample"->SampleForm(a,Modifier.padding(padding))
                "Barcode","Samples"->Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())){AndroidView(factory={a.legacyContent(page)},modifier=Modifier.fillMaxWidth())}
                else->Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    when(page){"Home"->Dashboard(a);"Masters"->Masters(a);else->Settings(a,light)}
                }
            }
        }
    }
}

@Composable private fun Section(text:String){Text(text,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)}
@Composable private fun Panel(content:@Composable ColumnScope.()->Unit){
    Card(shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable private fun Action(text:String,sub:String,icon:ImageVector,onClick:()->Unit){
    Surface(onClick=onClick,shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant,modifier=Modifier.fillMaxWidth()){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Icon(icon,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(text,fontWeight=FontWeight.Medium);Text(sub,style=MaterialTheme.typography.bodySmall)};Icon(Icons.Default.KeyboardArrowRight,null)}
    }
}
@Composable private fun Tile(title:String,value:String,modifier:Modifier){
    Card(modifier=modifier,shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.padding(14.dp)){Text(title,style=MaterialTheme.typography.bodySmall);Spacer(Modifier.height(8.dp));Text(value,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)}
    }
}
@Composable private fun Dashboard(a:MainActivity){
    Text("Your workspace",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
    Text("Capture, organise and manage garment samples.",style=MaterialTheme.typography.bodyMedium)
    Button(onClick={a.navigate("New Sample")},modifier=Modifier.fillMaxWidth().height(54.dp),shape=RoundedCornerShape(16.dp)){Icon(Icons.Default.Add,null);Spacer(Modifier.width(8.dp));Text("Create new sample")}
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){Tile("Vendors",a.metric("vendors"),Modifier.weight(1f));Tile("Samples",a.metric("samples"),Modifier.weight(1f))}
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){Tile("Item master",a.metric("items"),Modifier.weight(1f));Tile("Pending sync",a.metric("pending"),Modifier.weight(1f))}
    Section("Quick access")
    Panel{
        Action("Barcode master","Scan or look up an item",Icons.Default.Search){a.navigate("Barcode")}
        Action("Sample library","Browse saved garments",Icons.Default.List){a.navigate("Samples")}
        Action("Masters & sync","Manage source data",Icons.Default.Refresh){a.navigate("Masters")}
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
