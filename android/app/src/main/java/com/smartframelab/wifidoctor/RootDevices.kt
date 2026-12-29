package com.smartframelab.wifidoctor

import android.net.Network
import java.net.*
import kotlinx.coroutines.*

// One standard UPnP multicast request. Do not fetch device URLs or open advertised services.
internal fun discoverRootDevices(network:Network, update:(String,String?)->Unit) =
    CoroutineScope(Dispatchers.IO).launch {
        try {
            DatagramSocket().use { socket ->
                network.bindSocket(socket)
                socket.soTimeout=500
                val request=listOf("M-SEARCH * HTTP/1.1","HOST: 239.255.255.250:1900",
                    "MAN: \"ssdp:discover\"","MX: 2","ST: upnp:rootdevice","","").joinToString("\r\n").toByteArray()
                socket.send(DatagramPacket(request,request.size,InetAddress.getByName("239.255.255.250"),1900))
                update("Listening",null)
                val end=System.nanoTime()+4_000_000_000
                val bytes=ByteArray(2048)
                val seen=mutableSetOf<String>()
                while(isActive && System.nanoTime()<end && seen.size<64) {
                    val packet=DatagramPacket(bytes,bytes.size)
                    try { socket.receive(packet) } catch(_:SocketTimeoutException) { continue }
                    val ip=packet.address.hostAddress ?: continue
                    val lines=String(bytes,0,packet.length,Charsets.US_ASCII).lineSequence()
                    if(packet.address.isSiteLocalAddress && lines.first().startsWith("HTTP/1.1 200") &&
                        lines.any { it.substringBefore(':').equals("ST",true) && it.substringAfter(':').trim().equals("upnp:rootdevice",true) } &&
                        seen.add(ip)) update("Listening",ip)
                }
            }
        } catch(_:SecurityException) { update("Blocked",null) }
        catch(_:java.io.IOException) { update("Unavailable",null) }
    }
