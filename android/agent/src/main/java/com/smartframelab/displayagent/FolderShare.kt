package com.smartframelab.displayagent

import android.content.*
import android.net.Uri
import android.os.*
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smartframelab.wifidoctor.*
import java.util.UUID
import java.io.FileNotFoundException

// The grant lives only while the display owner keeps this screen open.
private class Share(val tree:Uri) {
    val root=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
    private val entries=mutableMapOf<String,Uri>()
    @Synchronized fun find(id:String)=if(id=="root") root else requireNotNull(entries[id])
    @Synchronized fun list(resolver:ContentResolver,id:String):String {
        val children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(find(id)))
        val columns=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_SIZE,Document.COLUMN_MIME_TYPE)
        val rows=mutableListOf("SFL-FILES")
        requireNotNull(resolver.query(children,columns,null,null,null)).use { cursor ->
            while(cursor.moveToNext()) {
                val uri=DocumentsContract.buildDocumentUriUsingTree(tree,cursor.getString(0))
                val key=entries.entries.firstOrNull { it.value==uri }?.key ?: UUID.randomUUID().toString()
                val mime=cursor.getString(3).orEmpty()
                val kind=when {
                    mime==Document.MIME_TYPE_DIR -> "folder"
                    mime.startsWith("image/") -> "image"
                    mime.startsWith("video/") -> "video"
                    else -> "file"
                }
                val item=runCatching { SharedItem(key,cursor.getString(1),if(cursor.isNull(2)) -1 else cursor.getLong(2),kind) }.getOrNull() ?: continue
                require(rows.size<=3000 && entries.size<20000)
                entries[key]=uri
                rows.add(item.row())
            }
        }
        return (rows+"SFL-END").joinToString("\n")
    }
}
@Volatile private var sharing:Share?=null

class FolderActivity:ComponentActivity() {
    private var shared by mutableStateOf(false)
    override fun onStop() {
        sharing=null
        shared=false
        super.onStop()
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        setContent {
            val choice=getSharedPreferences("display-agent",MODE_PRIVATE).getString("language","").orEmpty()
            val lang=choice.ifBlank { resources.configuration.locales[0].language }
            val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                if(uri!=null && uri.authority=="com.android.externalstorage.documents") {
                    sharing=Share(uri)
                    shared=true
                }
            }
            MaterialTheme { ExitHeader(this@FolderActivity) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(28.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                        Text("SmartFrameLab · "+ "Files|文件管理|Archivos|Dateien|Dosyalar".localized(lang),style=MaterialTheme.typography.headlineMedium)
                        Text("Choose a local folder. Authorized Android debugging hosts can read files and add new files here until you leave this screen. Only allow trusted hosts.|选择本地文件夹。已授权的调试主机可读取此目录和子目录并新增文件。离开页面即停止共享。请仅授权可信设备。|Los equipos de depuración autorizados pueden leer y añadir archivos en la carpeta local hasta salir.|Autorisierte Debugging-Geräte können bis zum Verlassen der Seite Dateien im lokalen Ordner lesen und hinzufügen.|Yetkili hata ayıklama cihazları bu sayfadan çıkana kadar yerel klasörde dosya okuyup ekleyebilir.".localized(lang))
                        if(!shared) Button({picker.launch(null)}) { Text("Choose local folder|选择本地文件夹|Elegir carpeta|Ordner auswählen|Klasör seç".localized(lang)) }
                        else Text("Sharing · Refresh on your phone|共享中，请在手机上刷新|Compartiendo|Freigabe aktiv|Paylaşım açık".localized(lang))
                        OutlinedButton({sharing=null;finish()}) { Text("Close|关闭|Cerrar|Schließen|Kapat".localized(lang)) }
                    }
                }
            }
        }
        }
    }
}

class FolderProvider:ContentProvider() {
    override fun onCreate()=true
    override fun query(uri:Uri,cols:Array<out String>?,selection:String?,args:Array<out String>?,order:String?):android.database.Cursor?=null
    override fun getType(uri:Uri):String?=null
    override fun insert(uri:Uri,v:ContentValues?):Uri?=null
    override fun delete(uri:Uri,s:String?,args:Array<out String>?)=0
    override fun update(uri:Uri,v:ContentValues?,s:String?,args:Array<out String>?)=0
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
        if(Binder.getCallingUid() !in setOf(2000,0)) throw SecurityException()
        val share=sharing ?: throw FileNotFoundException()
        val resolver=requireNotNull(context).contentResolver
        val path=uri.pathSegments
        val identity=Binder.clearCallingIdentity()
        try {
            return when {
                mode=="r" && path.size==2 && path[0]=="list" -> {
                    val text=share.list(resolver,path[1])
                    openPipeHelper(uri,"text/plain",null,text) { fd,_,_,_,data ->
                        runCatching { ParcelFileDescriptor.AutoCloseOutputStream(fd).use { it.write(requireNotNull(data).toByteArray()) } }
                    }
                }
                mode=="r" && path.size==2 && path[0]=="get" ->
                    requireNotNull(resolver.openFileDescriptor(share.find(path[1]),"r"))
                mode=="w" && path.size==3 && path[0]=="put" -> {
                    val name=fileName(path[2])
                    val parent=share.find(path[1])
                    val mime=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.').lowercase()) ?: "application/octet-stream"
                    val doc=requireNotNull(DocumentsContract.createDocument(resolver,parent,mime,name))
                    requireNotNull(resolver.openFileDescriptor(doc,"w"))
                }
                else -> throw FileNotFoundException()
            }
        } finally { Binder.restoreCallingIdentity(identity) }
    }
}
