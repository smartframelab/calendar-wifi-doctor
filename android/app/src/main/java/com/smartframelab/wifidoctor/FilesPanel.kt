package com.smartframelab.wifidoctor

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File

internal const val filesTitle="Files|文件管理|Archivos|Dateien|Dosyalar"
private const val sendTitle="Send file|发送文件|Enviar archivo|Datei senden|Dosya gönder"
private const val installTitle="Install APK|安装 APK|Instalar APK|APK installieren|APK yükle"
private data class Selected(val file:File,val name:String,val pkg:String?=null)

@Composable internal fun FilesPanel(model:String,request:RequestFiles,picking:(Boolean)->Unit) {
    val ctx=LocalContext.current
    val resolver=ctx.contentResolver
    val scope=rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<SharedItem>?>(null) }
    var path by remember { mutableStateOf(listOf<Pair<String,String>>("root" to "/")) }
    var selected by remember { mutableStateOf<Selected?>(null) }
    var downloading by remember { mutableStateOf<SharedItem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var limit by remember { mutableIntStateOf(25) }
    var search by remember { mutableStateOf("") }
    val lang=reportLanguage()
    val failure="Check the connection, folder access and free space. Refresh before retrying.|请检查连接、文件夹授权和剩余空间，刷新后再试。|Comprueba la conexión, permisos y espacio.|Verbindung, Zugriff und Speicher prüfen.|Bağlantıyı, izni ve alanı kontrol edin.".localized(lang)
    val folder=path.last().first
    DisposableEffect(Unit) { onDispose { selected?.file?.delete();picking(false) } }
    fun run(block:suspend ()->Unit) {
        if(busy) return
        busy=true
        status=""
        scope.launch {
            try { withTimeout(300000) { block() } }
            catch(e:Exception) { ensureActive();status=failure }
            finally { busy=false }
        }
    }
    suspend fun list(id:String)=fileList(request(FileRequest.ListDir(id)))
    fun navigate(next:List<Pair<String,String>>) = run {
        val items=list(next.last().first)
        path=next;rows=items;search="";limit=25
    }
    fun prepare(uri:Uri?,apk:Boolean) {
        picking(false)
        if(uri?.scheme!="content") return
        run {
            val file=File.createTempFile("chosen-",if(apk) ".apk" else ".tmp",ctx.cacheDir)
            try {
                val item=withContext(Dispatchers.IO) {
                    val name=resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                        if(it.moveToFirst()) it.getString(0) else null
                    } ?: "file.bin"
                    fileName(fileToken(name))
                    require(apk || rows?.none { it.name==name }==true)
                    requireNotNull(resolver.openInputStream(uri)).use { input ->
                        file.outputStream().use { sink ->
                            val bytes=ByteArray(65536)
                            var count=0L
                            while(true) {
                                ensureActive()
                                val n=input.read(bytes)
                                if(n<0) break
                                count+=n
                                require(count<=transferMax)
                                sink.write(bytes,0,n)
                            }
                            require(count>0)
                        }
                    }
                    val pkg=if(apk) {
                        @Suppress("DEPRECATION")
                        val info=requireNotNull(ctx.packageManager.getPackageArchiveInfo(file.path,android.content.pm.PackageManager.GET_SIGNATURES))
                        @Suppress("DEPRECATION")
                        require(!info.signatures.isNullOrEmpty() && info.packageName!="com.smartframelab.displayagent")
                        info.packageName+" · "+info.versionName.orEmpty()
                    } else null
                    Selected(file,name,pkg)
                }
                selected=item
            } finally { if(selected==null) file.delete() }
        }
    }
    val choose=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { prepare(it,false) }
    val apk=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { prepare(it,true) }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        picking(false)
        val item=downloading
        downloading=null
        if(uri?.scheme=="content" && item!=null) run {
            val cache=File.createTempFile("receive-",".tmp",ctx.cacheDir)
            try {
                check(request(FileRequest.Get(item,cache))=="OK")
                check(cache.length()==item.size)
                withContext(Dispatchers.IO) {
                    requireNotNull(resolver.openOutputStream(uri,"wt")).use { sink -> cache.inputStream().use { it.copyTo(sink) } }
                }
                status="✓ "+item.name
            } finally { cache.delete() }
        }
    }
    fun launch(start:()->Unit) {
        picking(true)
        try { start() } catch(_:Exception) { picking(false);status=failure }
    }
    selected?.let { item ->
        fun discard() { item.file.delete();selected=null }
        val install=item.pkg!=null
        AlertDialog(onDismissRequest={discard()},title={Text(uiText(if(install) installTitle else sendTitle))},text={
            Text(listOfNotNull(model,item.name,item.pkg,"${item.file.length()} B",
                if(install) uiText("Only install trusted apps. This may update an existing app.|请仅安装可信来源的应用，可能会更新已安装的版本。|Instala solo apps de confianza. Puede actualizar la existente.|Nur vertrauenswürdige Apps installieren. Update möglich.|Yalnızca güvenilir uygulamalar yükleyin. Güncelleme yapılabilir.")
                else path.joinToString(" › ") { it.second }).joinToString("\n"))
        },dismissButton={TextButton({discard()}) { Text(tr("Cancel")) }},confirmButton={
            Button({
                selected=null
                run {
                    try {
                        if(install) {
                            val result=request(FileRequest.Install(item.file))
                            status=if(result=="Success") "✓ "+item.pkg else result.take(200).ifBlank { failure }
                        } else {
                            check(request(FileRequest.Put(folder,item.name,item.file)).lineSequence().last()=="SFL_WRITTEN")
                            repeat(3) {
                                delay(500)
                                val fresh=list(folder)
                                rows=fresh
                                if(fresh.any { it.name==item.name && it.size==item.file.length() }) {
                                    status="✓ "+item.name
                                    return@run
                                }
                            }
                            status=failure
                        }
                    } finally { item.file.delete() }
                }
            }) { Text(uiText(if(install) installTitle else sendTitle)) }
        })
    }
    Text(uiText("Choose a folder on the display, keep sharing open, then refresh here. Up to 512 MiB per file.|在日历端选择文件夹，保持共享页面打开，然后在此刷新。单文件上限 512 MiB。|Comparte la carpeta y actualiza. Máximo 512 MiB.|Ordnerfreigabe offen lassen und aktualisieren. Max. 512 MiB.|Klasörü paylaşın ve yenileyin. En fazla 512 MiB."))
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        OutlinedButton({ run {
            check("Status: ok" in request(FileRequest.Open()))
            rows=null;path=listOf("root" to "/")
        } },enabled=!busy) { Text(uiText("Share folder on display|在设备上选择文件夹|Compartir carpeta|Ordner freigeben|Klasör paylaş")) }
        TextButton({navigate(listOf("root" to "/"))},enabled=!busy) { Text(uiText("Refresh root|刷新根目录|Actualizar raíz|Neu laden|Yenile")) }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Button({launch { choose.launch(arrayOf("*/*")) }},enabled=!busy && rows!=null) { Text(uiText(sendTitle)) }
        OutlinedButton({launch { apk.launch(arrayOf("application/vnd.android.package-archive","application/octet-stream")) }},enabled=!busy) { Text(uiText(installTitle)) }
    }
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(status.isNotBlank()) Text(status)
    rows?.let { all ->
        Text(path.joinToString(" › ") { it.second })
        if(path.size>1) TextButton({navigate(path.dropLast(1))},enabled=!busy) { Text("↑ "+path[path.lastIndex-1].second) }
        val categories=listOf("All|全部|Todo|Alle|Tümü","Images|图片|Fotos|Bilder|Resimler","Videos|视频|Vídeos|Videos|Videolar")
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            categories.forEachIndexed { i,label ->
                FilterChip(i==tab,{tab=i;limit=25},label={ Text(uiText(label)) })
            }
        }
        val visible=all.filter { it.name.contains(search,true) && (tab==0 || it.kind=="folder" || it.kind==if(tab==1) "image" else "video") }
        OutlinedTextField(search,{search=it;limit=25},Modifier.fillMaxWidth(),singleLine=true,label={ Text(uiText("Search|搜索|Buscar|Suche|Ara")+" · "+visible.size) })
        visible.take(limit).forEach { item ->
            val dir=item.kind=="folder"
            TextButton({
                if(dir) navigate(path+(item.id to item.name))
                else { downloading=item;launch { save.launch(item.name) } }
            },enabled=!busy && (dir || item.size in 1..transferMax),modifier=Modifier.fillMaxWidth()) {
                Text(item.name,Modifier.weight(1f))
                Text(if(dir) " ›" else "  ${item.size} B ↓")
            }
        }
        if(visible.size>limit) TextButton({limit+=25}) {Text(uiText("More|更多|Más|Mehr|Daha fazla"))}
    }
}
