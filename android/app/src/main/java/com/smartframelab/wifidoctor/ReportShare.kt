package com.smartframelab.wifidoctor

import android.content.*
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File
import java.text.DateFormat
import java.util.Date

internal fun shareFacts(facts:Map<Fact,String>,lang:String)=facts
    .filterKeys { it!=Fact.Device }
    .reportRows(lang).joinToString("\n") { (k,v)-> "$k · $v" }

internal fun attemptLines(attempts:List<Attempt>)=attempts.mapIndexed { index,a ->
    listOfNotNull("#${index+1}",a.code?.let { "HTTP $it" },a.elapsed?.let { "$it ms" },
        a.failure?.label?.let { tr(it) }).joinToString(" · ")
}.joinToString("\n")

private fun Context.reportImages(text:String):ArrayList<android.net.Uri> {
    val folder=File(cacheDir,"reports").apply { mkdirs() }
    folder.listFiles()?.filter { System.currentTimeMillis()-it.lastModified()>86400000L }?.forEach { it.delete() }
    val ink=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(32,34,40);textSize=30f }
    val body=StaticLayout.Builder.obtain(text,0,text.length,ink,948)
        .setLineSpacing(9f,1f).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
    val pages=mutableListOf<IntRange>()
    var first=0
    while(first<body.lineCount) {
        var end=first+1
        while(end<body.lineCount && body.getLineBottom(end)-body.getLineTop(first)<=1680) end++
        pages.add(first until end)
        first=end
    }
    val result=arrayListOf<android.net.Uri>()
    pages.forEachIndexed { i,lines ->
        val top=body.getLineTop(lines.first)
        val h=body.getLineBottom(lines.last)-top
        val bitmap=Bitmap.createBitmap(1080,h+196,Bitmap.Config.ARGB_8888)
        try {
            val canvas=Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val heading=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize=34f;color=Color.rgb(185,20,40);typeface=Typeface.DEFAULT_BOLD
            }
            canvas.drawText("SmartFrameLab   /   Wi-Fi Doctor",66f,78f,heading)
            heading.textAlign=Paint.Align.RIGHT
            canvas.drawText("${i+1} / ${pages.size}",1014f,78f,heading)
            canvas.clipRect(0,128,1080,128+h)
            canvas.translate(66f,128f-top)
            body.draw(canvas)
            val file=File.createTempFile("report-${i+1}-",".png",folder)
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
            result.add(FileProvider.getUriForFile(this,"$packageName.images",file))
        } finally { bitmap.recycle() }
    }
    return result
}

@Composable internal fun ExportPreview(history:String?=null,d:Doctor?=null) {
    val context=LocalContext.current
    val lang=reportLanguage()
    val scope=rememberCoroutineScope()
    var preview by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var imported by remember { mutableStateOf("") }
    var includeImported by remember { mutableStateOf(false) }
    var extra by remember { mutableStateOf("") }
    FilledTonalButton({
        phone=false
        includeImported=false
        imported=if(history==null) d?.receipt?.let { shareFacts(it.details,lang) }.orEmpty() else ""
        failed=false
        preview=DateFormat.getDateTimeInstance().format(Date())+"\n"+(history ?: requireNotNull(d).report)
        extra=if(history!=null) "" else runCatching {
            val network=context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork
            shareFacts(context.deviceSnapshot(network).facts,lang)
        }.getOrDefault("")
    },Modifier.fillMaxWidth()) {
        Text(tr("Share report")+"   ›")
    }
    if(preview.isEmpty()) return
    val phoneLabel=uiText("Phone details|手机硬件明细|Detalles del teléfono|Telefondetails|Telefon bilgileri")
    val importedLabel=uiText("Imported display details|导入的设备明细|Datos importados|Importierte Gerätedaten|İçe aktarılan bilgiler")
    val text=buildList {
        add(preview)
        if(phone) add("$phoneLabel\n$extra")
        if(includeImported) add("$importedLabel\n$imported")
    }.joinToString("\n\n")
    AlertDialog(onDismissRequest={if(!busy) preview=""},title={Text(tr("Share report"))},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilterChip(!image,{image=false},enabled=!busy,label={Text(uiText("Text|纯文字|Texto|Text|Metin"))})
                    FilterChip(image,{image=true},enabled=!busy,label={Text(uiText("PNG images|图片 PNG|Imágenes PNG|PNG-Bilder|PNG görsel"))})
                }
                @Composable fun option(title:String,value:Boolean,change:(Boolean)->Unit) {
                    Row(Modifier.fillMaxWidth().toggleable(value,enabled=!busy,onValueChange=change).heightIn(min=48.dp),
                        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(value,null,enabled=!busy)
                        Text(title,Modifier.padding(start=12.dp))
                    }
                }
                if(extra.isNotBlank()) option(phoneLabel,phone) { phone=it }
                if(imported.isNotBlank()) option(importedLabel,includeImported) { includeImported=it }
                CopyLine(text)
            }
        },dismissButton={TextButton({preview=""},enabled=!busy){Text(tr("Cancel"))}},
        confirmButton={
            if(busy) CircularProgressIndicator()
            else Button({
                busy=true
                scope.launch {
                    try {
                        val intent=if(!image) Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text)
                        else {
                            val pages=withContext(Dispatchers.IO) { context.reportImages(text) }
                            val send=if(pages.size==1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,pages.first())
                                else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM,pages)
                            send.setType("image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent,null))
                        preview=""
                    } catch(e:CancellationException) { throw e }
                    catch(_:Exception) { failed=true }
                    finally { busy=false }
                }
            }) { Text(if(failed) tr("Try again") else tr("Share report")) }
        })
}
