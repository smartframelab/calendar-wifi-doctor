package com.smartframelab.wifidoctor

import java.util.Base64

// The SFL2 wire order is fixed. Only these fields can cross devices.
enum class Fact(val labels: String) {
    Maker("Manufacturer|制造商|Fabricante|Hersteller|Üretici"),
    Brand("Brand|品牌|Marca|Marke|Marka"),
    Model("Model|型号|Modelo|Modell|Model"),
    Device("Device code|设备代号|Código de dispositivo|Gerätecode|Cihaz kodu"),
    OS("Android / API|Android / API|Android / API|Android / API|Android / API"),
    Patch("Security patch|安全补丁|Parche de seguridad|Sicherheitspatch|Güvenlik yaması"),
    App("App version|应用版本|Versión de la app|App-Version|Uygulama sürümü"),
    Chip("Chipset|芯片平台|Chip|Chipsatz|Yonga seti"),
    CPU("CPU / ABI|处理器核心数 / 架构|CPU / ABI|CPU / ABI|CPU / ABI"),
    Screen("Display mode|屏幕模式|Modo de pantalla|Anzeigemodus|Ekran modu"),
    Density("Density|显示密度|Densidad|Dichte|Yoğunluk"),
    Memory("RAM available / total|可用 / 总内存|RAM disponible / total|RAM frei / gesamt|Boş / toplam RAM"),
    Disk("Storage free / total|可用 / 总存储|Espacio libre / total|Speicher frei / gesamt|Boş / toplam alan"),
    Power("Battery|电量|Batería|Akku|Pil"),
    Frequency("Frequency|频率|Frecuencia|Frequenz|Frekans"),
    Channel("Channel|信道|Canal|Kanal|Kanal"),
    Standard("Wi-Fi standard|无线标准|Estándar Wi-Fi|WLAN-Standard|Wi-Fi standardı"),
    Rate("Link speed|连接速率|Velocidad de enlace|Verbindungsrate|Bağlantı hızı"),
    Tx("TX|发送速率|TX|TX|TX"),
    Rx("RX|接收速率|RX|RX|RX"),
    MTU("MTU|MTU|MTU|MTU|MTU"),
    Validated("Android internet check|系统联网验证|Validación de Android|Android-Internetprüfung|Android ağ doğrulaması"),
    Metered("Metered|按流量计费|Con tarifa medida|Getaktet|Tarifeli"),
    Portal("Sign-in required|需网页登录|Requiere inicio de sesión|Anmeldung nötig|Oturum gerekli"),
    Security("Wi-Fi security|无线安全协议|Seguridad Wi-Fi|WLAN-Sicherheit|Wi-Fi güvenliği"),
    Supply("Power source|供电方式|Alimentación|Stromversorgung|Güç kaynağı"),
    Samples("Three requests (ms)|三次请求（毫秒）|Tres solicitudes (ms)|Drei Anfragen (ms)|Üç istek (ms)")
}

fun String.localized(lang: String) = split('|').let { options ->
    options.getOrNull(listOf("en","zh","es","de","tr").indexOf(lang)) ?: options.first()
}

fun Map<Fact,String>.reportRows(lang: String) = entries.map { (key, raw) ->
    key.labels.localized(lang) to when {
        key == Fact.Power && raw=="none" -> "No battery|无电池|Sin batería|Kein Akku|Pil yok".localized(lang)
        key == Fact.Supply && raw=="Battery" -> Fact.Power.labels.localized(lang)
        key == Fact.Supply && raw=="Wireless" -> "Wireless|无线充电|Inalámbrica|Kabellos|Kablosuz".localized(lang)
        key !in listOf(Fact.Validated,Fact.Metered,Fact.Portal) -> raw
        raw == "1" -> "Yes|是|Sí|Ja|Evet".localized(lang)
        raw == "0" -> "No|否|No|Nein|Hayır".localized(lang)
        else -> "—"
    }
}

internal object DetailCode {
    const val MAX = 768
    private val safe = Regex("""[\p{L}\p{N} .,+_()/×%:-]{1,48}""")
    fun encode(base:String, facts:Map<Fact,String>):String? {
        if (!base.startsWith("SFL1:A:") || facts.isEmpty()) return null
        val data = Fact.entries.joinToString("|") { facts[it]?.takeIf(safe::matches).orEmpty() }
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString(data.toByteArray())
        return ("SFL2"+base.drop(4)+":"+payload).takeIf { it.length<=MAX }
    }
    fun decode(payload:String):Map<Fact,String>? {
        if (payload.length>MAX) return null
        val bytes = runCatching { Base64.getUrlDecoder().decode(payload) }.getOrNull() ?: return null
        val parts = bytes.toString(Charsets.UTF_8).split('|')
        if (parts.size!=Fact.entries.size || parts.none(String::isNotEmpty)) return null
        val result = linkedMapOf<Fact,String>()
        for ((key,value) in Fact.entries.zip(parts)) {
            if (value.isEmpty()) continue
            if (!safe.matches(value)) return null
            result[key]=value
        }
        return result
    }
}

internal fun batteryReading(present:Boolean, level:Int, scale:Int):String? = when {
    !present -> "none"
    scale<=0 || level !in 0..scale -> null
    else -> "${level*100L/scale}%"
}
