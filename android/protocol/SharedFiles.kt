package com.smartframelab.wifidoctor

import java.util.Base64

const val transferMax=512L*1024*1024
fun fileToken(value:String)=Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray())
fun fileName(token:String):String {
    val name=String(Base64.getUrlDecoder().decode(token),Charsets.UTF_8)
    require(name.isNotBlank() && name.toByteArray().size<=240 && name!="." && name!=".." &&
        name.none { it=='/' || it=='\\' || it.isISOControl() || it in '\u202a'..'\u202e' })
    return name
}
data class SharedItem(val id:String,val name:String,val size:Long,val kind:String) {
    init {
        require(id.matches(Regex("[0-9a-f-]{36}")) && kind in setOf("folder","image","video","file"))
        require(fileName(fileToken(name))==name)
    }
    fun row()="$id $size $kind "+fileToken(name)
}
fun fileList(raw:String):List<SharedItem> {
    val lines=raw.trim().lines()
    require(lines.first()=="SFL-FILES" && lines.last()=="SFL-END")
    return lines.drop(1).dropLast(1).map { line ->
        val cols=line.split(' ')
        require(cols.size==4)
        SharedItem(cols[0],fileName(cols[3]),cols[1].toLong(),cols[2])
    }.sortedWith(compareBy({it.kind!="folder"},{it.name.lowercase()}))
}
