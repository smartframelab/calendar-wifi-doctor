package com.smartframelab.wifidoctor

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private const val exportLabel="Export APK|提取 APK|Exportar APK|APK exportieren|APK dışa aktar"
private const val installLabel="Install APK|快捷安装 APK|Instalar APK|APK installieren|APK yükle"
private fun AppChange.title()=when(this) {
    AppChange.Disable -> "Disable|停用|Desactivar|Deaktivieren|Devre dışı bırak"
    AppChange.Enable -> "Enable|启用|Activar|Aktivieren|Etkinleştir"
    AppChange.Uninstall -> "Uninstall|卸载|Desinstalar|Deinstallieren|Kaldır"
}

internal data class InstalledApp(val user:Int,val row:String,val disabled:Boolean) {
    val id=row.substringBefore(" · ")
    val manageable=runCatching { ApkPaths(user,id) }.isSuccess
}

private suspend fun RequestFiles.profile()=invoke(Profile()).trim().toInt().also { require(it>=0) }

internal suspend fun RequestFiles.changeApp(app:InstalledApp,op:AppChange) {
    val user=app.user
    check(profile()==user && app.manageable)
    check(app.row in packageRows(invoke(PackageList(user))))
    if(op!=AppChange.Enable) {
        val home=invoke(Launcher(user)).lines().last().trim()
        val keyboard=invoke(Keyboard(user)).trim()
        check('/' in home && home.substringBefore('/')!=app.id)
        check((keyboard=="null" || '/' in keyboard) && keyboard.substringBefore('/')!=app.id)
    }
    val reply=invoke(PackageChange(user,app.id,op)).trim()
    if(op==AppChange.Uninstall) {
        check(reply=="Success")
        check(packageRows(invoke(PackageList(user))).none { it.substringBefore(" · ")==app.id })
    } else {
        check(reply.startsWith("Package ${app.id} new state:"))
        check(app.row in packageRows(invoke(PackageList(user))))
        check((app.row in packageRows(invoke(PackageList(user,disabled=true))))==(op==AppChange.Disable))
    }
}

private data class Export(val app:InstalledApp,val parts:List<String>)

private suspend fun Export.write(ctx:Context,uri:Uri,request:RequestFiles)=withContext(Dispatchers.IO) {
    check(request.profile()==app.user && app.row in packageRows(request(PackageList(app.user))))
    check(parts==parseApks(request(ApkPaths(app.user,app.id))))
    val sizes=parts.map { request(ApkSize(it)).toLong().also { n->require(n in 1..transferMax) } }
    check(sizes.sum()<=transferMax)
    val cache=File.createTempFile("export-",".apk",ctx.cacheDir)
    try {
        suspend fun read(i:Int) {
            check(request(ReadApk(parts[i],cache,sizes[i]))=="OK")
            check(cache.length()==sizes[i])
            ZipFile(cache).use { check(it.getEntry("AndroidManifest.xml")!=null) }
        }
        requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use { out ->
            if(parts.size==1) {
                read(0)
                cache.inputStream().use { it.copyTo(out) }
            } else ZipOutputStream(out).use { zip ->
                zip.setLevel(0)
                for(i in parts.indices) {
                    read(i)
                    zip.putNextEntry(ZipEntry(parts[i].substringAfterLast('/')))
                    cache.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    } finally { cache.delete() }
}

@Composable internal fun AppManager(model:String,request:RequestFiles,picking:(Boolean)->Unit) {
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val scope=rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(20) }
    var revision by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf(emptyList<InstalledApp>()) }
    var busy by remember { mutableStateOf(false) }
    var protected by remember { mutableStateOf(emptySet<String>()) }
    var selected by remember { mutableStateOf<InstalledApp?>(null) }
    var confirm by remember { mutableStateOf<AppChange?>(null) }
    var pending by remember { mutableStateOf<Export?>(null) }
    var message by remember { mutableStateOf("") }
    val error=uiText("Could not verify the action. Check access and refresh.|操作未确认，请检查授权并刷新。|Revisa los permisos y actualiza.|Zugriff prüfen und aktualisieren.|İzni kontrol edip yenileyin.")
    fun action(block:suspend ()->Unit) {
        if(busy) return
        busy=true
        message=""
        scope.launch {
            try { withTimeout(300000) { block() } }
            catch(e:Exception) { ensureActive();picking(false);pending=null;message=error }
            finally { busy=false }
        }
    }
    fun save(uri:Uri?) {
        val export=pending
        pending=null
        picking(false)
        if(uri?.scheme=="content" && export!=null) action {
            export.write(ctx,uri,request)
            message="✓ "+export.app.id
        }
    }
    val apk=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),::save)
    val zip=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip"),::save)
    DisposableEffect(Unit) { onDispose { picking(false) } }
    val tabs=listOf("User apps|用户应用|Instaladas|Nutzer-Apps|Kullanıcı","Disabled|已停用|Desactivadas|Deaktiviert|Devre dışı","System · read only|系统 · 只读|Sistema · lectura|System · Lesen|Sistem · salt okunur")
    if(tab==3) {
        TextButton({tab=0;revision++}) { Text("‹ "+uiText(sections[2])) }
        FilesPanel(model,request,picking,installOnly=true)
        return
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Button({tab=3;message=""},enabled=!busy) {Text(uiText(installLabel))}
        TextButton({revision++;message=""},enabled=!busy) {Text(uiText("Refresh|刷新|Actualizar|Aktualisieren|Yenile"))}
    }
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        tabs.forEachIndexed { i,t ->
            FilterChip(tab==i,{tab=i;limit=20;search="";message=""},enabled=!busy,label={Text(uiText(t))})
        }
    }
    LaunchedEffect(tab,revision) {
        busy=true
        items=emptyList()
        try {
            withTimeout(55000) {
                val user=request.profile()
                val disabled=if(tab==2) emptySet() else packageRows(request(PackageList(user,disabled=true))).toSet()
                val rows=if(tab==1) disabled else packageRows(request(PackageList(user,system=tab==2)))
                protected=if(tab!=0) emptySet() else listOf(Launcher(user),Keyboard(user)).mapNotNull { check ->
                    try { request(check).lines().last().trim().substringBefore('/').takeIf { it.isNotEmpty() } }
                    catch(e:Exception) { ensureActive();null }
                }.toSet()
                items=rows.map { InstalledApp(user,it,it in disabled) }
            }
        } catch(e:Exception) { ensureActive();message=error }
        finally { busy=false }
    }
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(message.isNotEmpty()) Text(message)
    val matches=items.filter { it.id.contains(search.trim(),true) }
    OutlinedTextField(search,{search=it;limit=20},Modifier.fillMaxWidth(),singleLine=true,
        label={ Text(uiText("Package name|搜索包名|Paquete|Paketname|Paket adı")+" · "+matches.size) })
    if(!busy && message.isBlank() && matches.isEmpty()) Text(uiText("No matches|没有匹配应用|Sin resultados|Keine Treffer|Sonuç yok"))
    matches.take(limit).forEach { app ->
        if(tab==2 || !app.manageable) CopyLine(app.row)
        else Surface({selected=app},enabled=!busy,shape=RoundedCornerShape(18.dp),
            color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(app.id,style=MaterialTheme.typography.titleSmall)
                Text(listOfNotNull(app.row.substringAfter(" · ",""),if(app.disabled) uiText(tabs[1]) else null).joinToString(" · "),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if(limit<matches.size) TextButton({limit+=20}) {Text(uiText("More|更多|Más|Mehr|Daha fazla"))}
    selected?.let { app ->
        val op=confirm
        fun dismiss() { selected=null;confirm=null }
        AlertDialog(onDismissRequest={dismiss()},title={Text(uiText(op?.title() ?: sections[2]))},text={
            Column {
                Text(model+" · "+uiText("User|用户|Usuario|Nutzer|Kullanıcı")+" #${app.user}")
                CopyLine(app.row)
                if(op==null) {
                    TextButton({
                        dismiss()
                        action {
                            val parts=parseApks(request(ApkPaths(app.user,app.id)))
                            pending=Export(app,parts)
                            picking(true)
                            if(parts.size==1) apk.launch(app.id+".apk") else zip.launch(app.id+".zip")
                        }
                    }) { Text(uiText(exportLabel)) }
                    if(app.id in protected) {
                        Text(uiText("Active launcher or keyboard · export only|当前桌面或输入法，仅可导出|Inicio o teclado · solo exportar|Launcher oder Tastatur · nur Export|Başlatıcı veya klavye · yalnızca dışa aktar"))
                    } else {
                    val toggle=if(app.disabled) AppChange.Enable else AppChange.Disable
                    TextButton({confirm=toggle}) { Text(uiText(toggle.title())) }
                    TextButton({confirm=AppChange.Uninstall}) { Text(uiText(AppChange.Uninstall.title()),color=MaterialTheme.colorScheme.error) }
                    }
                } else Text(uiText(when(op) {
                    AppChange.Uninstall -> "Remove this app and its data for this user?|卸载当前用户的此应用并删除其数据？|¿Eliminar la app y sus datos?|App und Daten entfernen?|Uygulama ve verileri silinsin mi?"
                    AppChange.Disable -> "The app and its reminders will stop.|应用和相关提醒将停止运行。|La app y sus avisos se detendrán.|App und Erinnerungen stoppen.|Uygulama ve bildirimler durur."
                    AppChange.Enable -> "Allow this app to run again?|允许此应用重新运行？|¿Reactivar la app?|App wieder aktivieren?|Uygulama etkinleştirilsin mi?"
                }))
            }
        },dismissButton={TextButton({dismiss()}) {Text(tr("Cancel"))}},confirmButton={
            if(op!=null) Button({
                dismiss()
                action {
                    try { request.changeApp(app,op);message="✓ "+app.id }
                    finally { revision++ }
                }
            }) { Text(uiText(op.title())) }
        })
    }
}
