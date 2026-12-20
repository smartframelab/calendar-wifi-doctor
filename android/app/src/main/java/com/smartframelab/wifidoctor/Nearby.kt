package com.smartframelab.wifidoctor

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*

// Browse advertised services only. No resolution, connections or persistence.
class Nearby(context: Context) {
    private val manager=context.getSystemService(NsdManager::class.java)
    private val main=Handler(Looper.getMainLooper())
    private val listeners=mutableListOf<NsdManager.DiscoveryListener>()
    val services=mutableStateListOf<String>()
    var running by mutableStateOf(false)
        private set
    var note by mutableStateOf("")
        private set
    private val finish=Runnable { stop() }

    fun clear() {
        stop()
        services.clear()
        note=""
    }

    fun stop() {
        main.removeCallbacks(finish)
        running=false
        listeners.forEach { listener -> runCatching { manager.stopServiceDiscovery(listener) } }
        listeners.clear()
        if(services.isEmpty() && note.isEmpty()) note="No services found. Your display could still be online."
    }

    fun start() {
        clear()
        running=true
        for((label,type) in listOf("AirPlay" to "_airplay._tcp","Google Cast" to "_googlecast._tcp")) {
            val listener=object:NsdManager.DiscoveryListener {
                private fun update(block:()->Unit) {
                    main.post { if(this in listeners) block() }
                }
                override fun onDiscoveryStarted(type:String) {}
                override fun onDiscoveryStopped(type:String) {}
                override fun onStopDiscoveryFailed(type:String,error:Int) {}
                override fun onStartDiscoveryFailed(type:String,error:Int) = update {
                    listeners.remove(this)
                    note="Discovery limited. Check network access."
                }
                override fun onServiceFound(info:NsdServiceInfo) = update {
                    val name=info.serviceName+" · "+label
                    if(name !in services) services.add(name)
                }
                override fun onServiceLost(info:NsdServiceInfo) = update {
                    services.remove(info.serviceName+" · "+label)
                }
            }
            listeners.add(listener)
            try { manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,listener) }
            catch(e:RuntimeException) {
                listeners.remove(listener)
                note="Discovery unavailable. Check network access."
            }
        }
        main.postDelayed(finish,15000L)
    }
}
