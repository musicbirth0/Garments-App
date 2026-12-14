package com.garments.app

import android.content.ComponentName
import android.content.pm.PackageManager
// Keep the legacy aliases addressable so existing installations can switch back safely.
internal fun MainActivity.restoreHanger(){
    val name="Gold"
    val pm=packageManager
    val changes=listOf(name,"Moon","Rain","Snow","Sunny","Cloudy","Festival").mapNotNull{ key->
        val id=ComponentName(packageName,"com.garments.app.Studio"+key)
        val state=pm.getComponentEnabledSetting(id)
        val active=state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED||(state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&key=="Gold")
        if(active==(key==name))null else id to (if(key==name)1 else 2)
    }
    if(changes.isEmpty())return
    if(android.os.Build.VERSION.SDK_INT>=33)pm.setComponentEnabledSettings(changes.map{(id,v)->PackageManager.ComponentEnabledSetting(id,v,PackageManager.DONT_KILL_APP)})
    else changes.forEach{(id,v)->pm.setComponentEnabledSetting(id,v,PackageManager.DONT_KILL_APP)}
}
