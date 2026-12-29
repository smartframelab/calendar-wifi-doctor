package com.smartframelab.wifidoctor

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import kotlinx.coroutines.*

internal fun decodeReceipt(pixels:IntArray, width:Int, height:Int):String {
    val source=RGBLuminanceSource(width, height, pixels)
    return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)),mapOf(DecodeHintType.TRY_HARDER to true)).text
}

private fun readCode(context:Context, uri:Uri):String {
    val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true; inSampleSize=1 }
    fun load()=context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) }
    load()
    require(opts.outWidth in 1..25000 && opts.outHeight in 1..25000)
    opts.inJustDecodeBounds=false
    while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>2048) opts.inSampleSize*=2
    val bmp=requireNotNull(load())
    try {
        val pixels=IntArray(bmp.width*bmp.height)
        bmp.getPixels(pixels,0,bmp.width,0,0,bmp.width,bmp.height)
        return decodeReceipt(pixels,bmp.width,bmp.height)
    } finally { bmp.recycle() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReceiptReader(d:Doctor, close:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val epoch=d.diagnosticEpoch
    var busy by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    var preview by remember(epoch) { mutableStateOf<DisplayReceipt?>(null) }
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    val dir=File(context.cacheDir,"ocr")
    fun review(value:String) {
        preview=DisplayReceipt.parse(value)
        invalid=preview==null
    }
    fun read(uri:Uri,file:File?=null) {
        if(uri.scheme !in listOf("content","file")) { invalid=true; return }
        busy=true
        preview=null
        text=""
        scope.launch {
            try {
                val code=withContext(Dispatchers.IO) { readCode(context,uri) }
                if(d.diagnosticEpoch==epoch) review(code)
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { invalid=true }
            finally { file?.delete();busy=false }
        }
    }
    val camera=rememberLauncherForActivityResult(TakePicture()) { ok ->
        capture?.let {
            val file=File(dir,it)
            if(ok) read(Uri.fromFile(file), file) else file.delete()
        }
        capture=null
    }
    val photo=rememberLauncherForActivityResult(GetContent()) { uri ->
        if(uri?.scheme=="content") read(uri) else if(uri!=null) invalid=true
    }
    val importFile=rememberLauncherForActivityResult(GetContent()) { uri ->
        if(uri?.scheme=="content") {
            preview=null
            busy=true
            scope.launch {
                val value=withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val buffer=CharArray(DetailCode.MAX+1)
                        var count=0
                        while(count<buffer.size) {
                            val n=reader.read(buffer,count,buffer.size-count)
                            if(n<=0) break
                            count+=n
                        }
                        String(buffer,0,count)
                    } }.getOrNull()
                }
                if(d.diagnosticEpoch==epoch) review(value.orEmpty())
                busy=false
            }
        }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).imePadding(),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(tr("Import display result"),style=MaterialTheme.typography.headlineSmall)
            Text(tr("Run Display Check in the display browser or Android agent. Only use a code you just made on this display."))
            SelectionContainer { Text("smartframelab.com/tools/display-check/") }
            TextButton({runCatching { importFile.launch("text/plain") }.onFailure {invalid=true}},enabled=!busy) {
                Text(uiText("Import result file|导入结果文件|Importar archivo|Datei importieren|Dosya içe aktar"))
            }
            ToolRow {
                Button({
                    runCatching {
                        dir.mkdirs()
                        val file=File.createTempFile("receipt",".jpg",dir)
                        capture=file.name
                        camera.launch(FileProvider.getUriForFile(context,context.packageName+".images",file))
                    }.onFailure {
                        capture?.let { File(dir,it).delete() }
                        capture=null
                        invalid=true
                    }
                },Modifier.weight(1f),enabled=!busy) { Text(tr("Take photo")) }
                FilledTonalButton({runCatching { photo.launch("image/*") }.onFailure { invalid=true }},
                    Modifier.weight(1f),enabled=!busy) { Text(tr("Choose image")) }
            }
            OutlinedTextField(text,{ text=it.take(DetailCode.MAX+1);preview=null;invalid=false },Modifier.fillMaxWidth(),
                label={Text(tr("Paste result code"))},singleLine=true,enabled=!busy)
            if(busy) LinearProgressIndicator()
            if(text.isNotBlank()) TextButton({review(text)},enabled=!busy) { Text(tr("Preview report")) }
            if(invalid) Text(tr("Use a new, readable result from the last ten minutes."),color=MaterialTheme.colorScheme.error)
            preview?.let { item ->
                Panel {
                    Text(item.description(showRadio=true))
                    item.details[Fact.Model]?.let { Text("Android · $it") }
                    Text(tr("The QR code is read locally. A code cannot prove which display sent it."),style=MaterialTheme.typography.bodySmall)
                    Button({
                        if(d.diagnosticEpoch==epoch && d.recentReceipts.accept(item)) {
                            d.receipt=item
                            close()
                            d.go(Page.REPORT)
                        } else {invalid=true;preview=null}
                    }) { Text(tr("Use this result")) }
                }
            }
            d.receipt?.let { TextButton({d.receipt=null}) { Text(tr("Remove display result")) } }
            TextButton(close) { Text(tr("Done")) }
        }
    }
}
