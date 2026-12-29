package com.smartframelab.wifidoctor

internal data class DisplayHealth(
    val associated:Boolean?, val rssi:Int?, val frequency:Int?, val linkMbps:Int?,
    val validated:Boolean?, val clockOffset:Long?, val autoTime:Boolean?
) {
    fun lines(lang:String)=buildList {
        fun label(s:String)=s.localized(lang)
        val unknown=label("Unavailable|无法读取|No disponible|Nicht verfügbar|Kullanılamıyor")
        add("Wi-Fi · "+when(associated) {
            true -> label("Connected|已连接|Conectada|Verbunden|Bağlı")
            false -> label("Disconnected|未连接|Desconectada|Getrennt|Bağlı değil")
            null -> unknown
        })
        val radio=listOfNotNull(frequency?.let { "$it MHz" },rssi?.let { "$it dBm" },linkMbps?.let { "$it Mbps" })
        if(radio.isNotEmpty()) add(radio.joinToString(" · "))
        add(when(validated) {
            true -> label("Android validated Wi-Fi internet access.|Android 已验证日历 Wi-Fi 可上网。|Android validó el acceso a Internet por Wi-Fi.|Android hat den Internetzugang bestätigt.|Android internet erişimini doğruladı.")
            false -> label("Android has not validated internet access. Check for a sign-in page.|Android 尚未确认可上网，请检查是否需要网页登录。|Acceso sin validar. Revisa el portal de acceso.|Zugang unbestätigt. Anmeldeseite prüfen.|İnternet doğrulanmadı. Giriş sayfasını kontrol edin.")
            null -> label("Internet status unavailable. Check on the display.|无法读取联网状态，请在日历端自检。|Verifica Internet en la pantalla.|Internet am Display prüfen.|İnterneti ekranda kontrol edin.")
        })
        if(rssi!=null && rssi < -75) add(label("Weak signal. Retest closer to the router.|信号偏弱，请靠近路由器复测。|Señal débil. Acércate al router.|Schwaches Signal. Näher am Router testen.|Sinyal zayıf. Yönlendiriciye yaklaşın."))
        if(clockOffset!=null) add(label("Clock vs phone|日历与手机时差|Diferencia con el móvil|Zeitdifferenz zum Telefon|Telefonla saat farkı")+" · $clockOffset s")
        if(autoTime!=null) add(label("Automatic time|自动设置时间|Hora automática|Automatische Uhrzeit|Otomatik saat")+" · "+
            label(if(autoTime) "On|开启|Sí|An|Açık" else "Off|关闭|No|Aus|Kapalı"))
        if(clockOffset!=null && kotlin.math.abs(clockOffset)>120)
            add(label("Check the date and time before retrying sync.|请先校准日期和时间，再重试同步。|Ajusta fecha y hora antes de sincronizar.|Vor dem Abgleich Datum und Uhrzeit prüfen.|Eşitlemeden önce tarihi ve saati kontrol edin."))
    }
}

internal fun displayHealth(wifi:String,capabilities:String,epoch:String,automatic:String,phoneEpoch:Long):DisplayHealth {
    fun value(name:String,range:IntRange)=Regex("""\b$name:\s*(-?\d+)\b""").find(wifi)
        ?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in range }
    val connected=when {
        wifi.contains("Wifi is disabled") || wifi.contains("Wifi is not connected") -> false
        wifi.contains("Supplicant state: COMPLETED") || wifi.contains("Wifi is connected to") -> true
        else -> null
    }
    val caps=capabilities.lineSequence().filter { it.startsWith("Capabilities: ") }.singleOrNull()
        ?.removePrefix("Capabilities: ")?.split('&')
    return DisplayHealth(connected,value("RSSI",-126..-1),value("Frequency",2400..7125),
        value("Link speed",1..100000),caps?.takeIf { "INTERNET" in it && connected==true }?.contains("VALIDATED"),
        epoch.toLongOrNull()?.takeIf { it in 0..32503680000L }?.minus(phoneEpoch),
        when(automatic) { "1" -> true; "0" -> false; else -> null })
}
