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
                                 val bundled:Long?,val version:String?) {
    val canInstall get() = bundled!=null && (installed==null || installed<bundled)
}

// The private key exists only for the life of this sheet.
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
        val out=ByteArrayOutputStream()
        while(true) {
            val n=stream.read(buffer,0,buffer.size)
            if(n<=0) break
            check(out.size()+n<=4096)
            out.write(buffer,0,n)
        }
        out.toString("UTF-8").trim()
    }

    private fun installed()=agentCode(response("cmd package list packages --show-versioncode com.smartframelab.displayagent"))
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
            WirelessInfo(model,release,code,bundled,version)
        } finally { file.delete() }
    }

    fun installConfirmed(context:Context, prior:WirelessInfo):WirelessInfo {
        check(prior.canInstall && installed()==prior.installed)
        val file=File.createTempFile("agent",".apk",context.cacheDir)
        try {
            check(context.bundledAgent(file)==prior.version)
            check(response("cmd package install -r -S "+file.length(),file)=="Success")
        } finally { file.delete() }
        return inspect(context).also { check(it.installed==prior.bundled) }
    }
}
