package com.smartframelab.displayagent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartframelab.wifidoctor.localized

@Composable internal fun PortalTop(title:String,summary:String,lang:String,refresh:()->Unit,close:()->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Text(summary,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(refresh) { Icon(Icons.Default.Refresh,"Refresh|刷新|Actualizar|Aktualisieren|Yenile".localized(lang)) }
        IconButton(close) { Icon(Icons.Default.Close,"Close|关闭|Cerrar|Schließen|Kapat".localized(lang)) }
    }
}

@Composable internal fun Shortcut(index:Int,title:String,subtitle:String,onClick:()->Unit) {
    val colors=MaterialTheme.colorScheme
    val accent=colors.primary
    Surface(onClick,Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),color=colors.surfaceContainerLow) {
        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            when(index) {
                2 -> Icon(Icons.Default.LocationOn,null,tint=accent)
                else -> Canvas(Modifier.size(24.dp)) {
                    val unit=size.width/24f
                    fun point(x:Int,y:Int)=Offset(x*unit,y*unit)
                    fun line(a:Int,b:Int,c:Int,d:Int)=drawLine(accent,point(a,b),point(c,d),2*unit,StrokeCap.Round)
                    when(index) {
                        0 -> {
                            for(r in listOf(13,8)) drawArc(accent,225f,90f,false,point(12-r,19-r),Size(2*r*unit,2*r*unit),style=Stroke(2.5f*unit,cap=StrokeCap.Round))
                            drawCircle(accent,2*unit,point(12,18))
                        }
                        1 -> {
                            line(6,6,17,17);line(17,17,12,22);line(12,22,12,2)
                            line(12,2,17,7);line(17,7,6,18)
                        }
                        else -> {
                            drawRect(accent,point(2,4),Size(20*unit,13*unit),style=Stroke(2*unit))
                            line(12,17,12,20);line(8,20,16,20)
                        }
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title,style=MaterialTheme.typography.titleSmall)
                if(subtitle.isNotEmpty()) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            }
        }
    }
}

@Composable internal fun Tiles(count:Int,minWidth:Int,content:@Composable (Int)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns=((maxWidth.value+10)/(minWidth+10)).toInt().coerceIn(1,4)
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            for(start in 0 until count step columns) {
                Row(Modifier.height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    repeat(columns) { offset ->
                        Box(Modifier.weight(1f).fillMaxHeight(),propagateMinConstraints=true) {
                            if(start+offset<count) content(start+offset)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun DetailRows(rows:Details) {
    SelectionContainer {
        Tiles(rows.size,205) { index ->
            val (title,value)=rows[index]
            Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow,RoundedCornerShape(18.dp)).padding(14.dp),
                verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(title,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            }
        }
    }
}

@Composable internal fun PortalTabs(lang:String,content:@Composable (Int)->Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val colors=MaterialTheme.colorScheme
    val names=listOf("Network|网络|Red|Netzwerk|Ağ","System|系统|Sistema|System|Sistem","Hardware|硬件|Hardware|Hardware|Donanım")
    Row(Modifier.fillMaxWidth().background(colors.surfaceContainer,RoundedCornerShape(18.dp)).padding(4.dp)) {
        names.forEachIndexed { i,label ->
            val selected=tab==i
            Surface(Modifier.weight(1f).selectable(selected,role=Role.Tab) { tab=i },
                shape=RoundedCornerShape(14.dp),color=if(selected) colors.surface else colors.surfaceContainer) {
                Box(Modifier.heightIn(min=44.dp).padding(6.dp),contentAlignment=Alignment.Center) {
                    Text(label.localized(lang),style=MaterialTheme.typography.titleSmall,
                        color=if(selected) colors.primary else colors.onSurfaceVariant)
                }
            }
        }
    }
    content(tab)
}
