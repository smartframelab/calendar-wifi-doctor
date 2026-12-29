package com.smartframelab.wifidoctor

import java.io.File

private const val authority="content://com.smartframelab.displayagent.files"
private fun node(id:String):String {
    require(id=="root" || id.matches(Regex("[a-f0-9-]{36}")))
    return id
}
internal sealed class FileRequest(val command:String,val input:File?=null,val output:File?=null,val max:Long=8192) {
    class Open:FileRequest("am start -W -n com.smartframelab.displayagent/.FolderActivity")
    class ListDir(id:String):FileRequest("content read --uri $authority/list/${node(id)}",max=2_000_000)
    class Get(item:SharedItem,destination:File):FileRequest("content read --uri $authority/get/${node(item.id)}",
        output=destination,max=item.size) {
        init { require(item.kind!="folder" && item.size in 0..transferMax) }
    }
    class Put(folder:String,name:String,file:File):FileRequest(
        "head -c ${file.length()} | content write --uri $authority/put/${node(folder)}/${fileToken(name)} && echo SFL_WRITTEN",file) {
        init { require(fileName(fileToken(name))==name && file.length() in 1..transferMax) }
    }
    class Install(file:File):FileRequest("cmd package install -r -S ${file.length()}",file) {
        init { require(file.length() in 1..transferMax) }
    }
}
internal typealias RequestFiles = suspend (FileRequest)->String
