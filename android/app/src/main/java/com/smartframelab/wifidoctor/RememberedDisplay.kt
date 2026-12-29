package com.smartframelab.wifidoctor

import android.content.Context
import android.net.Network
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.tls.HeldCertificate
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class RememberedDisplay(val ip:String,val port:Int,val model:String,val route:String,val identity:HeldCertificate)

internal fun resumeAllowed(enabled:Boolean,savedRoute:String,currentRoute:String,space:WifiSpace?,
                           ip:String,port:Int,selectedIp:String):Boolean =
    enabled && savedRoute.isNotEmpty() && savedRoute==currentRoute &&
        (selectedIp.isEmpty() || selectedIp==ip) && wirelessEndpoint(space,ip,port.toString())

internal fun Context.routeId(network:Network?,space:WifiSpace?):String {
    if(network==null || space==null) return ""
    val boot=Settings.Global.getInt(contentResolver,Settings.Global.BOOT_COUNT,-1)
    return if(boot<0) "" else "$boot/${network.networkHandle}/${space.own}/${space.gateway}"
}

// Store only the most recent authorized client identity. Never retain a pairing code.
internal class RememberedStore(context:Context) {
    private val prefs=context.getSharedPreferences("wireless-display-v1",Context.MODE_PRIVATE)
    private val alias="SmartFrameLab.Wireless.Client.v1"
    val available get()=prefs.contains("client")
    var automatic:Boolean
        get()=prefs.getBoolean("automatic",false)
        set(value) { prefs.edit().putBoolean("automatic",value).apply() }
    private fun key(create:Boolean):SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias,null) as? SecretKey)?.let { return it }
        check(create)
        val spec=KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(spec)
            generateKey()
        }
    }
    fun forget() { prefs.edit().clear().apply() }
    fun seal(peer:RememberedDisplay):String {
        val record=JSONObject().put("ip",peer.ip).put("port",peer.port).put("model",peer.model).put("route",peer.route)
            .put("pem",peer.identity.certificatePem()+peer.identity.privateKeyPkcs8Pem())
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key(true))
        check(cipher.iv.size==12)
        val bytes=cipher.iv+cipher.doFinal(record.toString().toByteArray())
        return Base64.encodeToString(bytes,Base64.NO_WRAP)
    }
    fun save(sealedRecord:String) {
        prefs.edit().putString("client",sealedRecord).putBoolean("automatic",true).apply()
    }
    fun load():RememberedDisplay? {
        val bytes=Base64.decode(prefs.getString("client",null) ?: return null,Base64.NO_WRAP)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,bytes,0,12))
        val record=JSONObject(String(cipher.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8))
        return RememberedDisplay(record.getString("ip"),record.getInt("port"),record.getString("model"),
            record.getString("route"),HeldCertificate.decode(record.getString("pem")))
    }
}
