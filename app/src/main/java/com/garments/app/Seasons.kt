package com.garments.app

import android.content.ComponentName
import android.content.pm.PackageManager

// Retired aliases have no launcher filter. Repair old explicit shortcuts only,
// without ever changing the launchability of MainActivity.
internal fun MainActivity.repairOldShortcuts(){
    val pm=packageManager
    for(suffix in listOf("Gold","Moon","Rain","Snow","Sunny","Cloudy","Festival")){
        val id=ComponentName(packageName,"com.garments.app.Studio"+suffix)
        if(pm.getComponentEnabledSetting(id)==PackageManager.COMPONENT_ENABLED_STATE_DISABLED){
            pm.setComponentEnabledSetting(id,PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,PackageManager.DONT_KILL_APP)
        }
    }
}
