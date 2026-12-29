package com.smartframelab.wifidoctor

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun HardwarePanel(facts:Map<Fact,String>, lang:String) {
    if (facts.keys.none { it >= Fact.Bluetooth }) return
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (range in listOf(Fact.Bluetooth..Fact.NetworkLocation, Fact.Mic..Fact.Rear, Fact.Light..Fact.Humidity)) {
            val sensors = range.start == Fact.Light
            val media = range.start == Fact.Mic
            val group = Fact.entries.filter { it in range && it in facts }
            if (group.isEmpty()) continue
            val heading = if (media) "Microphone & cameras|麦克风与摄像头|Micrófono y cámaras|Mikrofon und Kameras|Mikrofon ve kameralar"
                else if (sensors) "Sensors|传感器|Sensores|Sensoren|Sensörler"
                else "Connectivity & location|连接与定位|Conexión y ubicación|Funk und Standort|Bağlantı ve konum"
            Text(heading.localized(lang), style=type.titleMedium, fontWeight=FontWeight.SemiBold)
            if (media) Text("Device inventory only. No recording or camera access.|仅识别系统设备，未录音或开启摄像头。|Solo detección, sin grabación ni captura.|Nur Geräteerkennung, keine Aufnahme.|Yalnızca algılama, kayıt yapılmaz.".localized(lang),
                style=type.bodySmall,color=colors.onSurfaceVariant)
            if (sensors) {
                val count = group.groupingBy { hardwareStatus(facts.getValue(it)) }.eachCount()
                Text(count.toSortedMap().entries.joinToString("   ·   ") { (state,n) ->
                    "$n "+listOf("Available|可用|Disponibles|Verfügbar|Mevcut",
                        "Missing|缺失|Ausentes|Fehlend|Eksik",
                        "Check|待确认|Por confirmar|Unklar|Belirsiz")[state].localized(lang)
                },style=type.labelMedium,color=colors.onSurfaceVariant)
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = when { maxWidth>=850.dp && !sensors -> 5; maxWidth>=700.dp -> 4; maxWidth>=268.dp -> 2; else -> 1 }
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    group.chunked(columns).forEach { row ->
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.height(IntrinsicSize.Min)) {
                            row.forEach { key ->
                                val raw=facts.getValue(key)
                                val (label,value)=mapOf(key to raw).reportRows(lang).single()
                                val status=hardwareStatus(raw)
                                val tone=when {
                                    status==2 -> colors.tertiary
                                    status==1 || raw=="off" -> colors.onSurfaceVariant
                                    else -> colors.primary
                                }
                                Surface(Modifier.weight(1f).fillMaxHeight(),shape=RoundedCornerShape(16.dp),
                                    color=if(status==0 && raw!="off") colors.primary.copy(alpha=.065f) else colors.surfaceContainer) {
                                    Column(Modifier.clickable(onClickLabel="Copy|复制|Copiar|Kopieren|Kopyala".localized(lang)) {
                                        val clip=ClipData.newPlainText(label,"$label · $value")
                                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                                        if(Build.VERSION.SDK_INT<33) android.widget.Toast.makeText(context,
                                            "Copied|已复制|Copiado|Kopiert|Kopyalandı".localized(lang),0).show()
                                    }.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                            Box(Modifier.size(7.dp).background(tone,CircleShape))
                                            Text(label,style=type.labelMedium,color=colors.onSurfaceVariant)
                                        }
                                        Text(value,style=type.bodyMedium,fontWeight=FontWeight.Medium,
                                            color=if(status==1) colors.onSurfaceVariant else colors.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Missing means Android exposes no matching sensor. Some readings are software-derived.|缺失表示 Android 未提供对应传感器，部分读数由软件计算。|Ausente indica que Android no ofrece ese sensor. Algunos datos se calculan por software.|Fehlend bedeutet, dass Android keinen passenden Sensor meldet. Manche Werte sind berechnet.|Eksik, Android’in sensörü sunmadığı anlamına gelir. Bazı değerler yazılımla hesaplanır.".localized(lang),
            style=type.bodySmall,color=colors.onSurfaceVariant)
    }
}
