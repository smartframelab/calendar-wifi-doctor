package com.smartframelab.wifidoctor

import android.net.ConnectivityManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.compose.ui.platform.LocalView

@Composable
internal fun PathPanel(lang:String, host:Boolean=false) {
    val manager=LocalContext.current.getSystemService(ConnectivityManager::class.java)
    val scope=rememberCoroutineScope()
    var work by remember { mutableStateOf<Job?>(null) }
    val busy=work!=null
    var rows by remember { mutableStateOf(emptyList<PathResult>()) }
    var error by remember { mutableStateOf(false) }
    val owner=LocalView.current.findViewTreeLifecycleOwner()
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_STOP) {
                work?.cancel()
                work=null
                rows=emptyList()
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    val type=MaterialTheme.typography
    val colors=MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Internet paths|多节点联网诊断|Rutas de Internet|Internetverbindungen|İnternet yolları".localized(lang),style=type.titleMedium)
            if(host) Text("Phone uplink only. Run this on the display to test its Wi-Fi.|仅检测手机上行网络。请在日历端检测其 Wi-Fi。|Solo el teléfono. Prueba el Wi-Fi en la pantalla.|Nur Telefon. WLAN am Display prüfen.|Yalnızca telefon. Wi-Fi için ekranda deneyin.".localized(lang),style=type.bodyMedium)
            Text("HTTPS HEAD · "+destinations.keys.joinToString(", "),style=type.bodySmall,color=colors.onSurfaceVariant)
            if(rows.isNotEmpty()) {
                Text("${rows.count { it.status!=null }}/${rows.size}  ·  "+coverage(rows).label.localized(lang),fontWeight=FontWeight.SemiBold)
                SelectionContainer {
                    Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
                        for(i in -1 until rows.size) {
                            val row=rows.getOrNull(i)
                            Row(Modifier.fillMaxWidth()) {
                                Text(row?.name ?: "ms",Modifier.weight(2.45f),style=type.labelMedium)
                                listOf("DNS","TCP","TLS","HTTP").forEachIndexed { n,label ->
                                    val cell=row?.cell(n) ?: label
                                    Text(cell,Modifier.weight(1f),style=type.labelMedium,textAlign=TextAlign.End,
                                        color=if(cell=="×") colors.error else colors.onSurface)
                                }
                            }
                            row?.error?.let { reason ->
                                val text = when(reason) {
                                    "Connection reset" -> "Connection reset|连接被重置|Conexión reiniciada|Verbindung zurückgesetzt|Bağlantı sıfırlandı"
                                    "Timeout" -> "Timeout|请求超时|Tiempo agotado|Zeitüberschreitung|Zaman aşımı"
                                    "DNS lookup failed" -> "DNS lookup failed|域名解析失败|Error DNS|DNS-Fehler|DNS hatası"
                                    "TLS handshake failed" -> "TLS handshake failed|TLS 握手失败|Error TLS|TLS-Fehler|TLS hatası"
                                    "Certificate mismatch" -> "Certificate mismatch|证书不匹配|Certificado incorrecto|Zertifikatsfehler|Sertifika uyuşmuyor"
                                    else -> reason
                                }
                                Text(text.localized(lang),style=type.bodySmall,color=colors.error) }
                        }
                    }
                }
                Text("× failed · — no timing. HTTP codes show reachability only.|× 失败 · — 无计时。HTTP 状态码仅表示收到响应。|× error · — sin tiempo. HTTP solo indica respuesta.|× Fehler · — keine Messung. HTTP zeigt nur Erreichbarkeit.|× hata · — süre yok. HTTP yalnızca erişimi gösterir.".localized(lang),style=type.bodySmall)
            }
            if(error) Text("Check your connection and retry.|网络不可用或已切换，请重试。|Revisa la conexión.|Verbindung prüfen.|Bağlantıyı kontrol edin.".localized(lang))
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(onClick={
                val route=manager.activeNetwork
                rows=emptyList()
                error=route==null
                if(route!=null) {
                    work=scope.launch {
                        try {
                            val data=checkPaths(route)
                            if(manager.activeNetwork==route) rows=data else error=true
                        } finally { if(work==coroutineContext[Job]) work=null }
                    }
                }
            },enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                Text("Check five sites|检测五个站点|Probar cinco sitios|Fünf Ziele prüfen|Beş siteyi denetle".localized(lang))
            }
        }
    }
}
