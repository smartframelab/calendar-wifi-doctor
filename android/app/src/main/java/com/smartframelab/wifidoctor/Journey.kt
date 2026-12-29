package com.smartframelab.wifidoctor

internal enum class Page { CHECK, DEVICES, TOOLS, REPORT, SETTINGS, HOTSPOT }
internal enum class Next { ADDRESS, HOTSPOT, REPORT }
internal fun nextStep(host:Boolean, home:Int, hotspot:Int, confirmed:Boolean) = when {
    hotspot!=0 || home==1 || confirmed -> Next.REPORT
    host || home!=0 -> Next.HOTSPOT
    else -> Next.ADDRESS
}
internal fun List<Page>.visit(page:Page):List<Page> = when {
    page==Page.CHECK -> listOf(Page.CHECK)
    page in this -> take(indexOf(page)+1)
    else -> this+page
}

internal fun usbFirst(wirelessConnected:Boolean,usbAttached:Boolean)=usbAttached && !wirelessConnected

internal fun toolIndex(route:String)=route.substringAfter(':',"").toIntOrNull()?.takeIf { it in 0..6 } ?: 0
internal fun toolRoute(index:Int,wireless:Boolean,usb:Boolean):String? {
    require(index in 0..6)
    return when {
        wireless -> "Wireless:$index"
        usb -> "USB:$index"
        else -> null
    }
}
