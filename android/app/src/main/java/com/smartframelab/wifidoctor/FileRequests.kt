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

internal enum class AppChange { Disable, Enable, Uninstall }

private fun appId(id:String):String {
    require(id.length<=255 && id.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(?:[.][a-zA-Z][a-zA-Z0-9_]*)+")))
    require(id !in setOf("com.smartframelab.displayagent","com.smartframelab.wifidoctor"))
    return id
}

internal class Profile:FileRequest("am get-current-user")
internal class PackageList(user:Int,system:Boolean=false,disabled:Boolean=false):FileRequest(
    "cmd package list packages --user $user "+(if(system) "-s" else "-3")+
        (if(disabled) " -d" else "")+" --show-versioncode && echo SFL_DONE",max=1048576
) { init { require(user>=0) } }

internal fun packageRows(raw:String):List<String> {
    check(raw.lineSequence().last()=="SFL_DONE")
    return installedPackages(raw.removeSuffix("SFL_DONE").trim())
}

internal class PackageChange(user:Int,id:String,op:AppChange):FileRequest(
    "cmd package "+when(op) {
        AppChange.Disable -> "disable-user"
        AppChange.Enable -> "enable"
        AppChange.Uninstall -> "uninstall"
    }+" --user $user "+appId(id)
) { init { require(user>=0) } }
internal class Launcher(user:Int):FileRequest("cmd package resolve-activity --brief --user $user -a android.intent.action.MAIN -c android.intent.category.HOME")
internal class Keyboard(user:Int):FileRequest("settings --user $user get secure default_input_method")
internal class ApkPaths(user:Int,id:String):FileRequest("cmd package path --user $user "+appId(id)+" && echo SFL_DONE",max=65536)
private fun apkPath(path:String):String {
    require(path.matches(Regex("/data/app/(?:[a-zA-Z0-9._~=+-]+/)+[a-zA-Z0-9._+-]+[.]apk")))
    require(path.split('/').none { it==".." || it=="." })
    return path
}
internal fun parseApks(raw:String):List<String> {
    check(raw.lineSequence().last()=="SFL_DONE")
    val paths=raw.lines().dropLast(1).map { line ->
        require(line.startsWith("package:"))
        apkPath(line.removePrefix("package:"))
    }
    check(paths.size in 1..128 && paths.count { it.endsWith("/base.apk") }==1)
    check(paths.distinctBy { it.substringAfterLast('/') }.size==paths.size)
    check(paths.distinctBy { it.substringBeforeLast('/') }.size==1)
    return paths
}
internal class ApkSize(path:String):FileRequest("stat -c %s "+apkPath(path))
internal class ReadApk(path:String,file:File,size:Long):FileRequest("cat "+apkPath(path),output=file,max=size) {
    init { require(size in 1..transferMax) }
}
