package com.smartframelab.wifidoctor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

@Suppress("DEPRECATION","MissingPermission")
@Composable internal fun PortalHotspot(d:Doctor) {
    val context=LocalContext.current
    var open by remember { mutableStateOf(false) }
    val title=uiText("Portal test hotspot|认证页测试热点|Punto de prueba|Portal-Testhotspot|Portal test noktası")
    OutlinedButton({open=true},Modifier.fillMaxWidth()) { Text(title) }
    if(!open) return
    val wifi=context.applicationContext.getSystemService(WifiManager::class.java)
    var active by remember { mutableStateOf<WifiManager.LocalOnlyHotspotReservation?>(null) }
    var waiting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val permission=if(Build.VERSION.SDK_INT>=33) Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION
    val callback=remember {
        object:WifiManager.LocalOnlyHotspotCallback() {
            var disposed=false
            override fun onStarted(reservation:WifiManager.LocalOnlyHotspotReservation) {
                if(disposed) { reservation.close();return }
                active=reservation
                waiting=false
            }
            override fun onStopped() { active=null; waiting=false }
            override fun onFailed(reason:Int) { waiting=false;error=true }
        }
    }
    DisposableEffect(callback) {
        onDispose { callback.disposed=true;active?.close() }
    }
    fun start() {
        if(callback.disposed || waiting || active!=null) return
        error=false
        waiting=true
        try { wifi.startLocalOnlyHotspot(callback,android.os.Handler(android.os.Looper.getMainLooper())) }
        catch(_:Exception) { waiting=false;error=true }
    }
    val grant=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if(it[permission]==true) start() else error=true
    }
    AlertDialog(onDismissRequest={open=false},properties=DialogProperties(securePolicy=SecureFlagPolicy.SecureOn),
        title={ Text(title) },text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(uiText("Offline Wi-Fi only. Open the diagnostic page on the display first. Changing networks can disconnect wireless debugging. Android controls sign-in prompts.|这是无互联网的本地热点。请先在日历端打开认证页诊断。切换网络可能断开无线调试。系统登录弹窗由 Android 控制。|Red local sin Internet. Abre el diagnóstico antes de cambiar de red. Android controla el inicio de sesión.|Lokales WLAN ohne Internet. Diagnose vor dem Netzwechsel öffnen. Android steuert die Anmeldung.|İnternetsiz yerel ağ. Ağı değiştirmeden önce tanıyı açın. Oturum açmayı Android yönetir."))
                d.linked?.let { device ->
                    if(!waiting && active==null) TextButton({open=false;d.sheet="Wireless"}) { Text(device.model+" · "+uiText(diagnosticTitle)) }
                }
                if(waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(error) Text(uiText("Check permissions and stop any other hotspot.|请检查权限和定位服务，并关闭其他热点。|Revisa permisos y otros puntos de acceso.|Berechtigungen und andere Hotspots prüfen.|İzinleri ve diğer erişim noktalarını kontrol edin."))
                active?.let { reservation ->
                    val ssid=if(Build.VERSION.SDK_INT>=30) reservation.softApConfiguration.ssid else reservation.wifiConfiguration?.SSID
                    val pass=if(Build.VERSION.SDK_INT>=30) reservation.softApConfiguration.passphrase else reservation.wifiConfiguration?.preSharedKey
                    Text("Wi-Fi · "+(ssid ?: "—"),style=MaterialTheme.typography.titleMedium)
                    Text(uiText("Password|密码|Contraseña|Passwort|Parola")+" · "+(pass ?: "—"))
                    Text(uiText("Join on the display, refresh diagnostics, then close this panel to stop sharing.|日历连接后刷新诊断。关闭本窗口即可停止共享。|Conecta la pantalla y actualiza. Cierra para detener.|Display verbinden und aktualisieren. Zum Beenden schließen.|Ekranı bağlayıp yenileyin. Durdurmak için kapatın."))
                }
            }
        },dismissButton={ TextButton({open=false}) { Text(if(active==null) tr("Cancel") else uiText("Stop hotspot|停止热点|Detener|Beenden|Durdur")) } },
        confirmButton={ if(active==null && !waiting) Button({
            if(context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED) start()
            else grant.launch(if(Build.VERSION.SDK_INT>=33) arrayOf(permission) else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,permission))
        }) { Text(uiText("Start hotspot|启动热点|Iniciar|Starten|Başlat")) } })
}
