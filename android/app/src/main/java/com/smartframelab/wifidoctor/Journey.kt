package com.smartframelab.wifidoctor

internal enum class Page { CHECK, DEVICES, TOOLS, REPORT, SETTINGS, HOTSPOT }
internal enum class Next { ADDRESS, DELIVERY, HOTSPOT, REPORT }
internal fun nextStep(host:Boolean, activation:Boolean, home:Int, hotspot:Int, confirmed:Boolean, delivered:Boolean?) = when {
    hotspot!=0 || home==1 || delivered==true -> Next.REPORT
    host || activation || home!=0 || delivered==false -> Next.HOTSPOT
    confirmed -> Next.DELIVERY
    else -> Next.ADDRESS
}
internal fun List<Page>.visit(page:Page):List<Page> = when {
    page==Page.CHECK -> listOf(Page.CHECK)
    page in this -> take(indexOf(page)+1)
    else -> this+page
}

internal fun usbFirst(wirelessConnected:Boolean,usbAttached:Boolean)=usbAttached && !wirelessConnected
