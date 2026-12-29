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

@Composable internal fun FilesPanel(model:String,request:RequestFiles,picking:(Boolean)->Unit,installOnly:Boolean=false) {
    val ctx=LocalContext.current
    val resolver=ctx.contentResolver
    val scope=rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<SharedItem>?>(null) }
    var path by remember { mutableStateOf(listOf<Pair<String,String>>("root" to "/")) }
    var selected by remember { mutableStateOf<Selected?>(null) }
    var downloading by remember { mutableStateOf<SharedItem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(if(installOnly) 2 else 0) }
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
    val modes=listOf("Browse|浏览|Explorar|Durchsuchen|Göz at",sendTitle,installTitle)
    if(!installOnly) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        modes.forEachIndexed { i,title ->
            FilterChip(mode==i,{mode=i;status=""},enabled=!busy,label={Text(uiText(title))})
        }
    }
    if(mode==2) {
        Text(uiText("Phone → Display · APK · 512 MiB max|手机 → 日历 · APK · 上限 512 MiB|Teléfono → Pantalla · APK · 512 MiB|Telefon → Display · APK · 512 MiB|Telefon → Ekran · APK · 512 MiB"))
        Button({launch { apk.launch(arrayOf("application/vnd.android.package-archive","application/octet-stream")) }},
            Modifier.fillMaxWidth(),enabled=!busy) { Text(uiText("Choose APK|选择 APK|Elegir APK|APK wählen|APK seç")) }
    } else if(rows==null) {
        Text(uiText("Keep the folder open on the display, then refresh.|在日历上选好文件夹并保持共享，再回到这里刷新。|Comparte la carpeta y actualiza.|Ordner freigeben und aktualisieren.|Klasörü paylaşın ve yenileyin."))
        FilledTonalButton({ run {
            check("Status: ok" in request(FileRequest.Open()))
            rows=null;path=listOf("root" to "/")
        } },Modifier.fillMaxWidth(),enabled=!busy) { Text(uiText("1 · Choose on display|1 · 在日历上选择文件夹|1 · Elegir en pantalla|1 · Am Display wählen|1 · Ekranda seç")) }
        Button({navigate(listOf("root" to "/"))},Modifier.fillMaxWidth(),enabled=!busy) {
            Text(uiText("2 · Load folder|2 · 刷新文件夹|2 · Cargar carpeta|2 · Ordner laden|2 · Klasörü aç"))
        }
    }
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(status.isNotBlank()) Text(status)
    if(mode==2) return
    rows?.let { all ->
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text(path.joinToString(" › ") { it.second },Modifier.weight(1f))
            TextButton({navigate(path)},enabled=!busy) {Text(uiText("Refresh|刷新|Actualizar|Aktualisieren|Yenile"))}
            TextButton({rows=null;status="";tab=0},enabled=!busy) {Text(uiText("Change|更换|Cambiar|Ändern|Değiştir"))}
        }
        if(mode==1) {
            Text(uiText("Phone → Display · 512 MiB max|手机 → 日历 · 单文件上限 512 MiB|Teléfono → Pantalla · 512 MiB|Telefon → Display · 512 MiB|Telefon → Ekran · 512 MiB"))
            Button({launch { choose.launch(arrayOf("*/*")) }},Modifier.fillMaxWidth(),enabled=!busy) {
                Text(uiText("Choose local file|选择手机文件|Elegir archivo|Datei wählen|Dosya seç"))
            }
        }
        if(path.size>1) TextButton({navigate(path.dropLast(1))},enabled=!busy) { Text("↑ "+path[path.lastIndex-1].second) }
        val categories=listOf("All|全部|Todo|Alle|Tümü","Images|图片|Fotos|Bilder|Resimler","Videos|视频|Vídeos|Videos|Videolar")
        if(mode==0) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            categories.forEachIndexed { i,label ->
                FilterChip(i==tab,{tab=i;limit=25},label={ Text(uiText(label)) })
            }
        }
        val visible=all.filter { (mode==0 || it.kind=="folder") && it.name.contains(search,true) && (tab==0 || it.kind=="folder" || it.kind==if(tab==1) "image" else "video") }
        OutlinedTextField(search,{search=it;limit=25},Modifier.fillMaxWidth(),singleLine=true,label={ Text(uiText("Search|搜索|Buscar|Suche|Ara")+" · "+visible.size) })
        if(visible.isEmpty() && mode==0) Text(uiText("No files|暂无文件|Sin archivos|Keine Dateien|Dosya yok"))
        visible.take(limit).forEach { item ->
            val dir=item.kind=="folder"
            TextButton({
                if(dir) navigate(path+(item.id to item.name))
                else { downloading=item;launch { save.launch(item.name) } }
            },enabled=!busy && (dir || item.size in 1..transferMax),modifier=Modifier.fillMaxWidth()) {
                if(dir) Icon(androidx.compose.ui.res.painterResource(R.drawable.tool_files),null,Modifier.padding(end=8.dp).size(20.dp))
                Text(item.name,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurface)
                Text(if(dir) " ›" else "  "+android.text.format.Formatter.formatShortFileSize(ctx,item.size)+" ↓")
            }
        }
        if(visible.size>limit) TextButton({limit+=25}) {Text(uiText("More|更多|Más|Mehr|Daha fazla"))}
    }
}
