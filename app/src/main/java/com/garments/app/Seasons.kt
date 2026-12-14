package com.garments.app

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.*
import java.net.URL
import java.time.LocalDate
import org.json.JSONObject

private val cities=mapOf("Off" to "","Howrah" to "22.59,88.31","Kolkata" to "22.57,88.36","Siliguri" to "26.73,88.43","Durgapur" to "23.52,87.31","Asansol" to "23.68,86.98","Delhi" to "28.61,77.21","Mumbai" to "19.08,72.88","Bengaluru" to "12.97,77.59","Chennai" to "13.08,80.27","Hyderabad" to "17.39,78.49","Ahmedabad" to "23.02,72.57","Jaipur" to "26.91,75.79","Surat" to "21.17,72.83","Pune" to "18.52,73.86")
private val days=mapOf("01-01" to "New Year","01-26" to "Republic Day","08-15" to "Independence Day","12-25" to "Christmas","2026-03-04" to "Holi","2026-11-08" to "Diwali","2027-03-22" to "Holi","2027-10-29" to "Diwali","2026-10-17" to "Durga Puja","2026-10-18" to "Durga Puja","2026-10-19" to "Durga Puja","2026-10-20" to "Durga Puja","2027-10-05" to "Durga Puja","2027-10-06" to "Durga Puja","2027-10-07" to "Durga Puja","2027-10-08" to "Durga Puja","2027-10-09" to "Durga Puja")
private val symbols=mapOf("Gold" to "", "Moon" to "☾", "Sunny" to "☀", "Cloudy" to "☁", "Rain" to "☂", "Snow" to "❄", "Festival" to "✦")
internal data class Season(val name:String="Gold",val label:String=""){
    val tint=when(name){
        "Moon"->Color(0xFF756597)
        "Sunny"->Color(0xFFE59224)
        "Cloudy"->Color(0xFF718399)
        "Rain"->Color(0xFF267BA4)
        "Snow"->Color(0xFF3A999D)
        "Festival"->Color(0xFFBC3958)
        else->Color.Transparent
    }
}
internal val LocalSeason=compositionLocalOf{Season()}
private fun MainActivity.launcher(name:String) {
    val pm=packageManager
    val changes=(listOf(name)+(symbols.keys-name)).mapNotNull{ key->
        val id=ComponentName(packageName,"com.garments.app.Studio"+key)
        val state=pm.getComponentEnabledSetting(id)
        val active=state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED||(state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&key=="Gold")
        if(active==(key==name))null else id to (if(key==name)1 else 2)
    }
    if(changes.isEmpty())return
    if(android.os.Build.VERSION.SDK_INT>=33)pm.setComponentEnabledSettings(changes.map{(id,v)->PackageManager.ComponentEnabledSetting(id,v,PackageManager.DONT_KILL_APP)})
    else changes.forEach{(id,v)->pm.setComponentEnabledSetting(id,v,PackageManager.DONT_KILL_APP)}
}
private fun weather(city:String):String {
    val (lat,lon)=cities.getValue(city).split(",")
    val c=URL("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=$lat&lon=$lon").openConnection() as java.net.HttpURLConnection
    c.connectTimeout=6000;c.readTimeout=8000
    c.setRequestProperty("User-Agent","ClothOFit/3.5.0 https://github.com/musicbirth0/Garments-App")
    try{
        val d=JSONObject(c.inputStream.bufferedReader().use{it.readText()}).getJSONObject("properties").getJSONArray("timeseries").getJSONObject(0).getJSONObject("data")
        val s=d.getJSONObject("next_1_hours").getJSONObject("summary").getString("symbol_code")
        val t=Math.round(d.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature"))
        return when {
            "snow" in s||"sleet" in s->"Snow"
            "rain" in s||"thunder" in s->"Rain"
            "cloud" in s||"fog" in s->"Cloudy"
            "night" in s->"Moon"
            else->"Sunny"
        }+"|"+t
    }finally{c.disconnect()}
}
internal class SeasonSettings(val a:MainActivity){
    val prefs=a.getSharedPreferences("studio_seasons",0)
    var mode by mutableStateOf(prefs.getString("mode","Automatic")!!)
    var city by mutableStateOf(prefs.getString("city","Off")!!)
    var scene by mutableStateOf(Season())
    var warning by mutableStateOf("")
}
internal val LocalSettings=staticCompositionLocalOf<SeasonSettings>{error("Missing seasons")}
@Composable internal fun rememberSeasons(a:MainActivity,light:Boolean):SeasonSettings{
    val settings=remember(a){SeasonSettings(a)}
    with(settings){
        LaunchedEffect(mode,city,light){
            var previous=""
            while(isActive){
                if(a.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)){
                    val day=LocalDate.now().toString()
                    val fest=days[day]?:days[day.takeLast(5)]
                    val now=System.currentTimeMillis()
                    val live=mode=="Automatic"&&city!="Off"
                    val key=city
                    suspend fun render(){
                        val age=now-prefs.getLong("time$key",0)
                        val cached=if(live&&age in 0L..86400000L)prefs.getString("sky$key",null)else null
                        val name=when{
                            mode!="Automatic"->mode
                            fest!=null->"Festival"
                            cached!=null->cached.substringBefore('|')
                            light->"Gold"
                            else->"Moon"
                        }
                        val info=listOfNotNull(if(mode=="Automatic")fest else name, cached?.let{"$key "+it.substringAfter('|')+"°C"+if(age>=3600000L)" · cached" else ""}).joinToString(" · ")
                        scene=Season(name,if(info.isBlank())"" else symbols[name]+" "+info)
                        if(previous!=name){
                            warning=withContext(Dispatchers.IO){runCatching{a.launcher(name);""}.getOrElse{"Launcher could not change the icon."}}
                            previous=name
                        }
                    }
                    render()
                    if(live && now-prefs.getLong("attempt$key",0) !in 0L..3599999L){
                        prefs.edit().putLong("attempt$key",now).apply()
                        val result=withContext(Dispatchers.IO){runCatching{weather(key)}.getOrNull()}
                        if(result!=null){prefs.edit().putLong("time$key",now).putString("sky$key",result).apply();render()}
                    }
                }
                delay(15000)
            }
        }
    }
    return settings
}
@Composable private fun Choice(label:String,value:String,options:Collection<String>,choose:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    Box{
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text("$label · $value  ▾")}
        DropdownMenu(expanded=open,onDismissRequest={open=false}){
            options.forEach{v->DropdownMenuItem(text={Text(v)},onClick={open=false;choose(v)})}
        }
    }
}
@Composable internal fun SeasonsPanel(){
    with(LocalSettings.current){
        Text("Dynamic theme & app icon")
        Choice("Scene",mode,listOf("Automatic")+symbols.keys){mode=it;prefs.edit().putString("mode",it).apply()}
        if(mode=="Automatic"){
            Text("Festivals take priority. Choosing a city sends its coordinates to MET Norway hourly while active. No GPS.",fontSize=12.sp)
            androidx.compose.material3.TextButton(onClick={a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://api.met.no/doc/TermsOfService")))} ){Text("MET Norway · CC BY 4.0 · Terms")}
            Choice("Weather",city,cities.keys){city=it;prefs.edit().putString("city",it).apply()}
            Text(scene.label.ifBlank{if(city=="Off")"Weather off" else "No forecast yet"},fontSize=12.sp)
        }
        Text("Some launchers refresh shortcuts after an icon change. Select Gold for a fixed icon.",fontSize=12.sp)
        if(warning.isNotBlank())Text(warning)
    }
}
