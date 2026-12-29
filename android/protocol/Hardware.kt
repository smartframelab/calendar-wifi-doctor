package com.smartframelab.wifidoctor

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.*
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.*
import java.util.Locale

private val probes = mapOf(
    Fact.Light to Sensor.TYPE_LIGHT,
    Fact.Acceleration to Sensor.TYPE_ACCELEROMETER,
    Fact.Gravity to Sensor.TYPE_GRAVITY,
    Fact.Proximity to Sensor.TYPE_PROXIMITY,
    Fact.Gyro to Sensor.TYPE_GYROSCOPE,
    Fact.Compass to Sensor.TYPE_MAGNETIC_FIELD,
    Fact.Pressure to Sensor.TYPE_PRESSURE,
    Fact.Linear to Sensor.TYPE_LINEAR_ACCELERATION,
    Fact.Rotation to Sensor.TYPE_ROTATION_VECTOR,
    Fact.Steps to Sensor.TYPE_STEP_COUNTER,
    Fact.Temperature to Sensor.TYPE_AMBIENT_TEMPERATURE,
    Fact.Humidity to Sensor.TYPE_RELATIVE_HUMIDITY
)

internal fun Context.hardware(): AndroidSnapshot {
    val manager = getSystemService(SensorManager::class.java)
    val location = getSystemService(LocationManager::class.java)
    val facts = linkedMapOf<Fact,String>()
    val local = mutableListOf<Pair<String,String>>()
    fun has(feature:String) = packageManager.hasSystemFeature(feature)
    fun state(present:Boolean, read:()->Boolean?) = when {
        !present -> "missing"
        else -> when(runCatching(read).getOrNull()) {
            true -> "on"
            false -> "off"
            null -> "unknown-state"
        }
    }
    facts[Fact.Bluetooth] = state(has(PackageManager.FEATURE_BLUETOOTH) || has(PackageManager.FEATURE_BLUETOOTH_LE)) {
        getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled
    }
    fun supported(feature:String) = if(has(feature)) "present" else "missing"
    facts[Fact.BLE] = supported(PackageManager.FEATURE_BLUETOOTH_LE)
    facts[Fact.Location] = state(has(PackageManager.FEATURE_LOCATION)) {
        if(Build.VERSION.SDK_INT>=28) location?.isLocationEnabled
        else Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE) != 0
    }
    facts[Fact.GPS] = supported(PackageManager.FEATURE_LOCATION_GPS)
    facts[Fact.NetworkLocation] = supported(PackageManager.FEATURE_LOCATION_NETWORK)
    for ((key,type) in probes) {
        val sensor = manager?.getDefaultSensor(type)
        facts[key] = when {
            sensor != null -> "present"
            type == Sensor.TYPE_PROXIMITY && has(PackageManager.FEATURE_SENSOR_PROXIMITY) -> "declared"
            else -> "missing"
        }
        if(sensor!=null) local.add(key.labels to sensor.name.replace('|','/'))
    }
    facts.putAll(mediaInventory())
    return AndroidSnapshot(facts,local)
}

// One short foreground sample. No location fixes, pairing, scans or persistent listeners.
internal suspend fun Context.readSensors(): Map<Fact,String> = withContext(Dispatchers.Main.immediate) {
    val manager = getSystemService(SensorManager::class.java) ?: return@withContext emptyMap()
    val readings = linkedMapOf<Fact,String>()
    val ready = CompletableDeferred<Unit>()
    val listener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor:Sensor?, accuracy:Int) = Unit
        override fun onSensorChanged(e:SensorEvent) {
            val key = probes.entries.firstOrNull { it.value==e.sensor.type }?.key ?: return
            if(readings[key]!="pending") return
            val unit = when(key) {
                Fact.Temperature -> "°C"
                Fact.Humidity -> "%"
                Fact.Light -> "lx"
                Fact.Proximity -> "cm"
                Fact.Pressure -> "hPa"
                Fact.Gyro -> "rad/s"
                Fact.Compass -> "uT"
                else -> "m/s²"
            }
            val size = if(key in listOf(Fact.Light,Fact.Proximity,Fact.Pressure,Fact.Temperature,Fact.Humidity)) 1 else 3
            val values = e.values.take(size)
            if(values.size!=size || !values.all { it.isFinite() }) return
            readings[key] = values.joinToString(", ",postfix=" $unit") { String.format(Locale.ROOT,"%.2f",it) }
            if("pending" !in readings.values) ready.complete(Unit)
        }
    }
    try {
        for((key,type) in probes) {
            // Never request activity recognition or read a personal step count.
            if(key==Fact.Steps || key==Fact.Rotation) continue
            val sensor = manager.getDefaultSensor(type) ?: continue
            readings[key] = if(runCatching {
                manager.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_NORMAL)
            }.getOrDefault(false)) "pending" else "unreadable"
        }
        if("pending" in readings.values) withTimeoutOrNull(1800) { ready.await() }
        readings.mapValues { if(it.value=="pending") "no-data" else it.value }
    } finally {
        manager.unregisterListener(listener)
    }
}

// Inventory only. Never open a camera or a recording session.
private fun Context.mediaInventory(): Map<Fact,String> {
    fun has(feature:String) = packageManager.hasSystemFeature(feature)
    val audio = getSystemService(android.media.AudioManager::class.java)
    val mic = runCatching {
        audio?.getDevices(android.media.AudioManager.GET_DEVICES_INPUTS)?.any {
            it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_MIC
        }
    }.getOrNull()
    val camera = getSystemService(android.hardware.camera2.CameraManager::class.java)
    val ids = runCatching { camera?.cameraIdList }.getOrNull()
    val facing = ids?.map { id ->
        runCatching {
            camera?.getCameraCharacteristics(id)?.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING)
        }.getOrNull()
    }
    fun direction(value:Int):Boolean? = when {
        facing == null -> null
        value in facing -> true
        null in facing -> null
        else -> false
    }
    return mapOf(
        Fact.Mic to mediaState(mic,has(PackageManager.FEATURE_MICROPHONE)),
        Fact.Cameras to mediaState(ids?.isNotEmpty(),has(PackageManager.FEATURE_CAMERA_ANY)),
        Fact.Front to mediaState(direction(android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT),has(PackageManager.FEATURE_CAMERA_FRONT)),
        Fact.Rear to mediaState(direction(android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK),has(PackageManager.FEATURE_CAMERA))
    )
}
