package com.smartframelab.wifidoctor

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import okhttp3.tls.HeldCertificate
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

internal fun wirelessEndpoint(space:WifiSpace?, ip:String, port:String, pairedPort:Int?=null):Boolean {
    val number=port.toIntOrNull() ?: return false
    return number.toString()==port && number in 1024..65535 && number!=5555 &&
        number!=pairedPort && space?.local(ip)==true
}

internal fun agentCode(line:String):Long? {
    if(line.isBlank()) return null
    return Regex("""package:com\.smartframelab\.displayagent\s+versionCode:(\d+)""")
        .matchEntire(line.trim())?.groupValues?.get(1)?.toLong() ?: error("Unexpected package response")
}

internal data class WirelessInfo(val model:String,val android:String,val installed:Long?,
                                 val bundled:Long?,val version:String?,val health:DisplayHealth?=null) {
    val current get()=bundled!=null && installed==bundled
    val canInstall get() = bundled!=null && (installed==null || installed<bundled)
}

// The private key exists only for the foreground session.
internal class WirelessSession : AbsAdbConnectionManager() {
    private val identity=HeldCertificate.Builder().rsa2048().commonName("SmartFrameLab Wi-Fi Doctor").build()
    override fun getPrivateKey()=identity.keyPair.private
    override fun getCertificate()=identity.certificate
    override fun getDeviceName()="SmartFrameLab Wi-Fi Doctor"
    init {
        setApi(30)
        setTimeout(10,TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
    }

    private fun response(request:String, apk:File?=null):String = openStream("exec:$request").use { stream ->
        val buffer=ByteArray(16384)
        apk?.inputStream()?.use { input ->
            while(true) {
                val n=input.read(buffer)
                if(n<0) break
                stream.write(buffer,0,n)
            }
            stream.flush()
        }
        readWirelessReply({ stream.isClosed && isConnected }) { stream.read(it,0,it.size) }
    }

    private fun installed()=parseAgentReply(response("cmd package list packages --show-versioncode com.smartframelab.displayagent && echo SFL_DONE"))
    private fun diagnose():DisplayHealth {
        fun optional(command:String)=try { response(command) } catch(e:java.io.IOException) {
            if(!isConnected || Thread.currentThread().isInterrupted) throw e
            ""
        }
        val wifi=optional("cmd wifi status | grep -oE 'Wifi is (enabled|disabled|not connected|connected to)|Supplicant state: [A-Z_]+|RSSI: -?[0-9]+|Frequency: [0-9]+|Link speed: [0-9]+'")
        val caps=optional("dumpsys connectivity | grep 'NetworkAgentInfo.*WIFI.*state: CONNECTED/' | grep -oE 'Capabilities: [A-Z0-9_&]+'")
        val auto=optional("settings get global auto_time")
        val time=optional("date +%s")
        return displayHealth(wifi,caps,time,auto,System.currentTimeMillis()/1000)
    }

    @Suppress("DEPRECATION")
    fun inspect(context:Context):WirelessInfo {
        val model=response("getprop ro.product.model")
        val release=response("getprop ro.build.version.release")
        check(model.length in 1..80 && model.none { it.isISOControl() } && release.matches(Regex("[0-9.]{1,12}")))
        val code=installed()
        val file=File.createTempFile("agent",".apk",context.cacheDir)
        return try {
            val version=runCatching { context.bundledAgent(file) }.getOrNull()
            val info=version?.let { context.packageManager.getPackageArchiveInfo(file.path,0) }
            val bundled=info?.let { if(Build.VERSION.SDK_INT>=28) it.longVersionCode else it.versionCode.toLong() }
            WirelessInfo(model,release,code,bundled,version,diagnose())
        } finally { file.delete() }
    }

    fun installConfirmed(context:Context, prior:WirelessInfo):WirelessInfo {
        check((prior.canInstall || prior.current) && installed()==prior.installed)
        val file=File.createTempFile("agent",".apk",context.cacheDir)
        try {
            check(context.bundledAgent(file)==prior.version)
            check(response("cmd package install -r -S "+file.length(),file)=="Success")
        } finally { file.delete() }
        return inspect(context).also { check(it.installed==prior.bundled) }
    }
}

// libadb 3.1.1 reports a remote close either as EOF or an IOException after data.
internal fun readWirelessReply(remoteClosed:()->Boolean,read:(ByteArray)->Int):String {
    val buffer=ByteArray(4096)
    val out=ByteArrayOutputStream()
    while(true) {
        val n=try { read(buffer) } catch(e:java.io.IOException) {
            if(e.message=="Stream closed." && out.size()>0 && remoteClosed()) break
            throw e
        }
        if(n<=0) break
        check(n<=buffer.size-out.size())
        out.write(buffer,0,n)
    }
    return out.toString("UTF-8").trim()
}

internal fun parseAgentReply(value:String):Long? {
    check(value.lineSequence().last()=="SFL_DONE")
    return agentCode(value.removeSuffix("SFL_DONE").trim())
}
