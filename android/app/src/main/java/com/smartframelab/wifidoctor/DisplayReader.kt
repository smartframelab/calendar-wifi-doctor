package com.smartframelab.wifidoctor

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private fun decodePhoto(context: Context, uri: Uri): InputImage {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 28) {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = maxOf(info.size.width, info.size.height)
            decoder.setTargetSampleSize(maxOf(1, (size + 2047) / 2048))
        }
        return InputImage.fromBitmap(bitmap, 0)
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    require(maxOf(options.outHeight, options.outWidth) in 1..4096)
    return InputImage.fromFilePath(context, uri)
}

private suspend fun recognize(photo: InputImage): DisplayFields {
    val reader = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    try {
        return suspendCancellableCoroutine { continuation ->
            reader.process(photo).addOnSuccessListener { result ->
                continuation.resume(readDisplayFields(result.text.lines()))
            }.addOnFailureListener { continuation.resumeWithException(it) }
                .addOnCanceledListener { continuation.cancel() }
        }
    } finally {
        reader.close()
    }
}

private fun sampleScreen(): InputImage {
    val bitmap = Bitmap.createBitmap(960, 480, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 48f }
    listOf("IP address: 169.254.42.8", "Gateway: 0.0.0.0", "DNS: 0.0.0.0", "SSID: Example").forEachIndexed { i, text ->
        canvas.drawText(text, 48f, 90f + i * 100, paint)
    }
    return InputImage.fromBitmap(bitmap, 0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DisplayReader(d:Doctor, initialIp:String?=null, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fields by remember { mutableStateOf(initialIp?.let { DisplayFields(ip=it) } ?: d.evidence?.fields ?: DisplayFields()) }
    val space = if(d.hosting) null else context.space(d.activeWifi())
    val lang = reportLanguage()
    var busy by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var sample by remember { mutableStateOf(false) }
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    val dir = File(context.cacheDir, "ocr")
    fun read(uri: Uri?, file: File? = null) {
        d.evidence=null
        sample = uri == null
        confirmed = false
        fields = DisplayFields()
        message = ""
        busy = true
        scope.launch {
            try {
                val image = withContext(Dispatchers.IO) {
                    if (uri == null) sampleScreen() else decodePhoto(context, uri)
                }
                fields = recognize(image)
                if (!fields.valid()) message = "No labeled addresses found. Enter them below or try a closer photo."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Could not read the image. Try another photo or enter the addresses."
            } finally {
                file?.delete()
                busy = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(GetContent()) { it?.let { uri -> read(uri) } }
    val camera = rememberLauncherForActivityResult(TakePicture()) { ok ->
        capture?.let { name ->
            val file = File(dir, name)
            if (ok) read(Uri.fromFile(file), file) else file.delete()
        }
        capture = null
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Read display settings"), style = MaterialTheme.typography.headlineSmall)
            Text(tr("Show only IP, gateway and DNS. Hide passwords and QR codes. Images stay on device. ML Kit may send usage and diagnostic data."), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    runCatching {
                        dir.mkdirs()
                        dir.listFiles()?.forEach { it.delete() }
                        val file = File.createTempFile("screen", ".jpg", dir)
                        capture = file.name
                        camera.launch(FileProvider.getUriForFile(context, context.packageName + ".images", file))
                    }.onFailure {
                        capture?.let { File(dir, it).delete() }
                        capture = null
                        message = "Camera unavailable. Choose an image instead."
                    }
                }, Modifier.weight(1f), enabled = !busy) { Text(tr("Take photo")) }
                FilledTonalButton({
                    runCatching { picker.launch("image/*") }.onFailure { message = "Could not read the image. Try another photo or enter the addresses." }
                }, Modifier.weight(1f), enabled = !busy) { Text(tr("Choose image")) }
            }
            if (BuildConfig.DEBUG) TextButton({ read(null) }, enabled = !busy) { Text(tr("Try sample image")) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (sample) Text(tr("Sample data"), color = MaterialTheme.colorScheme.primary)
            if (message.isNotEmpty()) Text(tr(message))
            if (space!=null && !d.hosting) Text(tr("Phone")+" · "+space.own+"/"+space.prefix+" · "+tr("Gateway")+" "+space.gateway+" · DNS "+space.dns.joinToString())
            if (space==null) Text(uiText("Wi-Fi subnet unavailable. Check the active network or VPN.|无法获取 Wi-Fi 网段，请检查当前网络或 VPN。|Comprueba la red o VPN.|Netzwerk oder VPN prüfen.|Ağ veya VPN’i kontrol edin."))
            Text(tr("Check each value against the display. Leave missing fields blank."))
            fields.values().forEachIndexed { i, value ->
                OutlinedTextField(value, { input ->
                    if (input.length <= 15 && input.all { it in '0'..'9' || it == '.' }) {
                        d.evidence=null
                        fields = when (i) {
                            0 -> fields.copy(ip = input)
                            1 -> fields.copy(gateway = input)
                            else -> fields.copy(dns = input)
                        }
                        message = ""
                        confirmed = false
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                    label = { Text(listOf("IPv4", tr("Gateway"), "DNS")[i]) })
            }
            if (confirmed) {
                if(!fields.advice().startsWith("An address")) Text(tr(fields.advice()), style = MaterialTheme.typography.titleMedium)
                d.evidence?.takeIf { it.fields==fields && it.space==space }?.let { item ->
                    item.observations(lang).forEach { Text(it) }
                    Text(uiText("Send a new event or photo from another network. Did it arrive on this display?|从另一个网络发送新日程或照片，日历收到了吗？|Envía un evento o foto desde otra red. ¿Llegó?|Neues Foto oder Termin aus anderem Netz angekommen?|Başka ağdan yeni fotoğraf veya etkinlik geldi mi?"))
                    Row {
                        listOf(true,false).forEach { arrived ->
                            TextButton({ d.evidence=item.copy(delivered=arrived) },enabled=!busy) {
                                Text(if(arrived) uiText("Received|已收到|Recibido|Erhalten|Alındı") else uiText("Still waiting|还没收到|En espera|Noch offen|Bekliyorum"))
                            }
                        }
                    }
                    if(space?.local(fields.ip)==true && !d.hosting) {
                        Button({
                            busy=true
                            val route=d.activeWifi()
                            scope.launch {
                                try {
                                    val ok=echoDisplay(space,item.fields.ip)
                                    if(d.activeWifi()==route && d.evidence==item && context.space(route)==space)
                                        d.evidence=item.copy(reply=ok.first,latency=ok.second)
                                } catch (cancel:CancellationException) { throw cancel }
                                catch (_:Exception) { message="Network access denied." }
                                finally { busy=false }
                            }
                        },enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                            Text(uiText("Ping this IP once|向该 IP 发送一次 Ping|Ping a esta IP|IP einmal anpingen|Bu IP’ye ping gönder"))
                        }
                    }
                }
                d.compatibility().takeIf { it.isNotBlank() }?.let { Text(it) }
            }
            Button({ confirmed = true; if(!sample) d.evidence=ScreenEvidence(fields,space) }, Modifier.fillMaxWidth(), enabled = !busy && fields.valid() && !confirmed) {
                Text(tr("Confirm and check"))
            }
            TextButton(close, Modifier.fillMaxWidth()) { Text(tr("Done")) }
        }
    }
}
