package com.smartframelab.displayagent

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.smartframelab.wifidoctor.localized
import kotlinx.coroutines.*
import java.io.File
import java.util.Locale

internal data class Usage(val total:Long,val free:Long) {
    val used=total-free
    val fraction=used.toDouble()/total
    companion object {
        fun of(total:Long,free:Long)=if(total>0 && free in 0..total) Usage(total,free) else null
    }
}

internal fun loadValues(line:String):List<Double>? {
    val values=line.trim().split(Regex("\\s+")).take(3)
    if(values.size!=3) return null
    return values.map { it.toDoubleOrNull()?.takeIf { n -> n.isFinite() && n>=0 } ?: return null }
}

private data class ResourcesNow(val ram:Usage?,val disk:Usage?,val load:List<Double>?,val low:Boolean)
private fun Context.readResources():ResourcesNow {
    val memory=runCatching {
        ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    }.getOrNull()
    val disk=runCatching { StatFs(filesDir.path).run { Usage.of(totalBytes,freeBytes) } }.getOrNull()
    val load=runCatching { File("/proc/loadavg").bufferedReader().use { loadValues(it.readLine().orEmpty()) } }.getOrNull()
    return ResourcesNow(memory?.let { Usage.of(it.totalMem,it.availMem) },disk,load,memory?.lowMemory==true)
}

@Composable internal fun PortalResources(lang:String,revision:Int) {
    val ctx=LocalContext.current
    val owner=LocalView.current.findViewTreeLifecycleOwner()
    var state by remember { mutableStateOf<ResourcesNow?>(null) }
    LaunchedEffect(owner,revision) {
        owner?.lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(isActive) {
                state=withContext(Dispatchers.IO) { ctx.readResources() }
                delay(5000)
            }
        }
    }
    val now=state ?: return
    val locale=Locale.forLanguageTag(lang)
    val unknown="Unavailable|无法读取|No disponible|Nicht verfügbar|Kullanılamıyor".localized(lang)
    val ram="RAM|运行内存|RAM|Arbeitsspeicher|RAM".localized(lang)
    val storage="Data storage|内部存储（数据分区）|Almacenamiento|Datenspeicher|Dahili depolama".localized(lang)
    val average="System load|系统平均负载|Carga del sistema|Systemlast|Sistem yükü".localized(lang)
    val colors=MaterialTheme.colorScheme
    val type=MaterialTheme.typography
    @Composable fun Meter(title:String,value:Usage?,low:Boolean=false) {
        Text(title,style=type.labelLarge)
        if(value==null) { Text(unknown);return }
        Text("%.1f%%".format(locale,value.fraction*100),style=type.headlineMedium,fontWeight=FontWeight.Bold)
        LinearProgressIndicator(progress={value.fraction.toFloat()},modifier=Modifier.fillMaxWidth().height(6.dp),
            color=if(low) colors.error else colors.primary)
        Text("Used / total|已用 / 总量|Usado / total|Belegt / gesamt|Kullanılan / toplam".localized(lang)+" · "+
            "%.2f / %.2f GiB".format(locale,value.used/1073741824.0,value.total/1073741824.0),style=type.bodySmall)
        if(low) Text("Low memory|内存紧张|Memoria baja|Wenig Speicher|Bellek az".localized(lang),color=colors.error)
    }
    @Composable fun Load() {
        Text(average,style=type.labelLarge)
        Text(now.load?.joinToString("  ·  ") { "%.2f".format(locale,it) } ?: unknown,
            style=type.titleLarge,fontWeight=FontWeight.SemiBold)
        Text("1 / 5 / 15 min|近 1 / 5 / 15 分钟|1 / 5 / 15 min|1 / 5 / 15 Min.|1 / 5 / 15 dk".localized(lang)+
            " · "+Runtime.getRuntime().availableProcessors()+" "+"cores|核|núcleos|Kerne|çekirdek".localized(lang),style=type.bodySmall)
    }
    Surface(shape=RoundedCornerShape(22.dp),color=colors.surfaceContainerLow) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
            if(maxWidth>=740.dp) Row(horizontalArrangement=Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) { Meter(ram,now.ram,now.low) }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) { Meter(storage,now.disk) }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) { Load() }
            } else Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Meter(ram,now.ram,now.low)
                Meter(storage,now.disk)
                Load()
            }
        }
    }
}
