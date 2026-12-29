package com.smartframelab.wifidoctor

// Only local, fixed diagnostics on a display authorized by its owner.
internal enum class DisplayQuery(val command:String) {
    System("for p in ro.product.manufacturer ro.product.brand ro.product.model ro.product.device ro.build.version.release ro.build.version.sdk ro.build.version.security_patch ro.board.platform ro.product.cpu.abi; do echo \"\$p=$(getprop \$p)\"; done; getconf _NPROCESSORS_ONLN"),
    Screen("wm size; wm density"),
    Memory("head -3 /proc/meminfo"),
    Storage("df -k /data | tail -1 | awk '{print \$2,\$4}'"),
    Battery("dumpsys battery | grep -E 'level:|scale:|present:|powered:'"),
    Features("pm list features | grep '^feature:android.hardware.'"),
    Sensors("dumpsys sensorservice | grep -oE 'android[.]sensor[.][a-z_]+' | sort -u"),
    Wifi("cmd wifi status | grep -oE 'Wifi is (enabled|disabled|not connected|connected to)|Supplicant state: [A-Z_]+|RSSI: -?[0-9]+|Frequency: [0-9]+|((Tx|Rx) )?Link speed: [0-9]+|Wi-Fi standard: [0-9]+'"),
    Internet("dumpsys connectivity | grep 'NetworkAgentInfo.*WIFI.*state: CONNECTED/' | grep -oE 'Capabilities: [A-Z0-9_&]+'"),
    Automatic("settings get global auto_time"),
    Clock("date +%s"),
    Uptime("cat /proc/uptime"),
    UserApps("cmd package list packages -3 --show-versioncode"),
    SystemApps("cmd package list packages -s --show-versioncode"),
    Model("getprop ro.product.model"),
    Brand("getprop ro.product.brand"),
    Maker("getprop ro.product.manufacturer"),
    Api("getprop ro.build.version.sdk"),
    Version("getprop ro.build.version.release"),
    Patch("getprop ro.build.version.security_patch"),
    Platform("getprop ro.board.platform"),
    Size("wm size"),
    Density("wm density"),
    Date("date"),
    Load("uptime"),
    Disk("df -h /data"),
    Ram("free -m"),
    OpenPortal("am start -W -n com.smartframelab.displayagent/.PortalActivity"),
    ExitDisplay("am start -n com.smartframelab.displayagent/.ExitActivity"),
    Overview("");

    val script:String get() = if(this==Overview)
        entries.takeWhile { it!=UserApps }.joinToString("; ") { "echo __SFL_${it.name}; "+it.command }+"; echo __SFL_DONE"
        else command
    val limit get()=if(this==UserApps || this==SystemApps) 256*1024 else 32768
}

internal data class DisplaySnapshot(val facts:Map<Fact,String>,val health:DisplayHealth)
internal fun parseSnapshot(output:String,now:Long=System.currentTimeMillis()/1000):DisplaySnapshot {
    check(output.trimEnd().endsWith("__SFL_DONE"))
    val chunks=output.split("__SFL_").associate { it.substringBefore('\n').trim() to it.substringAfter('\n',"").trim() }
    fun read(q:DisplayQuery)=chunks[q.name].orEmpty()
    val props=read(DisplayQuery.System).lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim().take(90) }
    val wifi=read(DisplayQuery.Wifi)
    val health=displayHealth(wifi,read(DisplayQuery.Internet),read(DisplayQuery.Clock),read(DisplayQuery.Automatic),now)
    val facts=buildMap<Fact,String> {
        fun set(f:Fact,s:String?) { if(!s.isNullOrBlank() && s.none { it.isISOControl() }) put(f,s) }
        set(Fact.Maker,props["ro.product.manufacturer"])
        set(Fact.Brand,props["ro.product.brand"])
        set(Fact.Model,props["ro.product.model"])
        set(Fact.Device,props["ro.product.device"])
        set(Fact.OS,listOfNotNull(props["ro.build.version.release"],props["ro.build.version.sdk"]).joinToString(" / "))
        set(Fact.Patch,props["ro.build.version.security_patch"])
        set(Fact.Chip,props["ro.board.platform"])
        val cores=read(DisplayQuery.System).lines().last().toIntOrNull()
        set(Fact.CPU,listOfNotNull(cores,props["ro.product.cpu.abi"]).joinToString(" / "))
        val screen=read(DisplayQuery.Screen)
        set(Fact.Screen,Regex("""size: (\d+x\d+)""").findAll(screen).lastOrNull()?.groupValues?.get(1))
        set(Fact.Density,Regex("""density: (\d+)""").findAll(screen).lastOrNull()?.groupValues?.get(1)?.plus(" dpi"))
        fun capacity(key:Fact,free:Long?,total:Long?) {
            if(total!=null && total>0 && free!=null && free in 0..total)
                put(key,"%.2f / %.2f GiB".format(java.util.Locale.ROOT,free/1048576.0,total/1048576.0))
        }
        fun mem(name:String)=Regex(name+""":\s+(\d+) kB""").find(read(DisplayQuery.Memory))?.groupValues?.get(1)?.toLongOrNull()
        capacity(Fact.Memory,mem("MemAvailable"),mem("MemTotal"))
        val disk=read(DisplayQuery.Storage).split(' ').map { it.toLongOrNull() }
        capacity(Fact.Disk,disk.getOrNull(1),disk.firstOrNull())
        val battery=read(DisplayQuery.Battery)
        if("present: false" in battery) put(Fact.Power,"none")
        else if("present: true" in battery && "scale: 100" in battery)
            set(Fact.Power,Regex("""level: (\d+)""").find(battery)?.groupValues?.get(1)?.plus("%"))
        val features=read(DisplayQuery.Features).lines().filter { it.startsWith("feature:android.hardware.") }
            .map { it.substringAfter("android.hardware.").substringBefore('=') }.toSet()
        val sensors=read(DisplayQuery.Sensors).lines().filter { it.startsWith("android.sensor.") }.map { it.removePrefix("android.") }.toSet()
        for((k,name) in mapOf(Fact.Bluetooth to "bluetooth",Fact.BLE to "bluetooth_le",Fact.Location to "location",
            Fact.GPS to "location.gps",Fact.NetworkLocation to "location.network",Fact.Mic to "microphone",
            Fact.Cameras to "camera.any",Fact.Front to "camera.front",Fact.Rear to "camera",
            Fact.Light to "sensor.light",Fact.Acceleration to "sensor.accelerometer",Fact.Proximity to "sensor.proximity",
            Fact.Compass to "sensor.compass",Fact.Pressure to "sensor.barometer",Fact.Gyro to "sensor.gyroscope",
            Fact.Gravity to "sensor.gravity",Fact.Linear to "sensor.linear_acceleration",Fact.Rotation to "sensor.rotation_vector",
            Fact.Steps to "sensor.stepcounter",Fact.Temperature to "sensor.ambient_temperature",Fact.Humidity to "sensor.relative_humidity"))
            put(k,when {
                name.replace("sensor.compass","sensor.magnetic_field").replace("sensor.barometer","sensor.pressure").replace("sensor.stepcounter","sensor.step_counter") in sensors -> "detected"
                name in features -> "declared"
                else -> "unreadable"
            })
        set(Fact.Standard,Regex("""Wi-Fi standard: ([4-8])""").find(wifi)?.groupValues?.get(1)?.let { "Wi-Fi $it" })
        health.frequency?.let { f ->
            val ch=when(f) {
                2484 -> 14
                in 2412..2472 -> (f-2407)/5
                in 5005..5895 -> (f-5000)/5
                5935 -> 2
                in 5955..7115 -> (f-5950)/5
                else -> null
            }
            set(Fact.Channel,ch?.toString())
        }
    }
    return DisplaySnapshot(facts,health)
}

internal fun installedPackages(raw:String):List<String> {
    val pattern=Regex("""package:([A-Za-z0-9_.]+)(?:\s+versionCode:(\d+))?""")
    return raw.lineSequence().filter(String::isNotBlank).map {
        val m=requireNotNull(pattern.matchEntire(it.trim()))
        m.groupValues[1]+m.groups[2]?.value?.let { version -> " · #$version" }.orEmpty()
    }.distinct().sorted().toList()
}

// User input selects a compiled operation. The optional package filter runs on the phone.
internal data class TypedCheck(val query:DisplayQuery,val filter:String="")
internal fun typedCheck(text:String):TypedCheck? {
    if(text.length>128 || text.any(Char::isISOControl)) return null
    val input=text.trim().replace(Regex(" +")," ")
    val cmd=input.removePrefix("adb shell ")
    val packages=Regex("""(?:pm|cmd package) list packages (-3|-s)(?: ([a-zA-Z0-9_.]+))?""").matchEntire(cmd)
    if(packages!=null) return TypedCheck(if(packages.groupValues[1]=="-3") DisplayQuery.UserApps else DisplayQuery.SystemApps,
        packages.groupValues[2])
    val selected=when(cmd) {
        "cmd wifi status" -> DisplayQuery.Wifi
        "dumpsys battery" -> DisplayQuery.Battery
        "pm list features" -> DisplayQuery.Features
        "dumpsys sensorservice" -> DisplayQuery.Sensors
        "dumpsys connectivity" -> DisplayQuery.Internet
        else -> DisplayQuery.entries.firstOrNull {
            it.ordinal<DisplayQuery.OpenPortal.ordinal && it.command==cmd
        }
    }
    return selected?.let { TypedCheck(it) }
}
