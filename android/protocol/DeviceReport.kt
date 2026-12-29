package com.smartframelab.wifidoctor

import java.util.Base64

// The SFL2 prefix through Samples and SFL3 wire order is fixed. Only these fields can cross devices.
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
    Samples("Three requests (ms)|三次请求（毫秒）|Tres solicitudes (ms)|Drei Anfragen (ms)|Üç istek (ms)"),
    Bluetooth("Bluetooth|蓝牙|Bluetooth|Bluetooth|Bluetooth"),
    BLE("Bluetooth LE|低功耗蓝牙|Bluetooth LE|Bluetooth LE|Bluetooth LE"),
    Location("Location switch|定位开关|Ubicación|Standort|Konum"),
    GPS("GPS|卫星定位 GPS|GPS|GPS|GPS"),
    NetworkLocation("Network positioning|网络定位|Ubicación por red|Netzwerkortung|Ağ konumu"),
    Light("Ambient light|环境光|Luz ambiental|Umgebungslicht|Ortam ışığı"),
    Acceleration("Accelerometer XYZ|加速度 XYZ|Acelerómetro XYZ|Beschleunigung XYZ|İvme XYZ"),
    Gravity("Gravity XYZ|重力 XYZ|Gravedad XYZ|Schwerkraft XYZ|Yerçekimi XYZ"),
    Proximity("Proximity|接近感应|Proximidad|Näherung|Yakınlık"),
    Gyro("Gyroscope XYZ|陀螺仪 XYZ|Giroscopio XYZ|Gyroskop XYZ|Jiroskop XYZ"),
    Compass("Magnetic field XYZ|磁场 XYZ|Campo magnético XYZ|Magnetfeld XYZ|Manyetik alan XYZ"),
    Pressure("Pressure|气压|Presión|Luftdruck|Basınç"),
    Linear("Linear acceleration|线性加速度|Aceleración lineal|Lineare Beschleunigung|Doğrusal ivme"),
    Rotation("Rotation vector|旋转矢量|Vector de rotación|Rotationsvektor|Dönüş vektörü"),
    Steps("Step counter|计步器|Podómetro|Schrittzähler|Adım sayacı"),
    Temperature("Ambient temperature|环境温度|Temperatura ambiente|Umgebungstemperatur|Ortam sıcaklığı"),
    Humidity("Humidity|相对湿度|Humedad|Luftfeuchtigkeit|Nem"),
    Mic("Built-in microphone|内置麦克风|Micrófono integrado|Internes Mikrofon|Dahili mikrofon"),
    Cameras("Camera devices|摄像头设备|Cámaras|Kameras|Kameralar"),
    Front("Front camera|前置摄像头|Cámara frontal|Frontkamera|Ön kamera"),
    Rear("Rear camera|后置摄像头|Cámara trasera|Rückkamera|Arka kamera")

}

fun String.localized(lang: String) = split('|').let { options ->
    options.getOrNull(listOf("en","zh","es","de","tr").indexOf(lang)) ?: options.first()
}

fun Map<Fact,String>.reportRows(lang: String) = entries.map { (key, raw) ->
    key.labels.localized(lang) to when {
        key >= Fact.Bluetooth -> when(raw) {
            "on" -> "On|已开启|Activado|An|Açık"
            "off" -> "Off|已关闭|Desactivado|Aus|Kapalı"
            "detected" -> "Detected|已识别|Detectado|Erkannt|Algılandı"
            "present" -> "Available|可用|Disponible|Verfügbar|Mevcut"
            "missing" -> "Missing|缺失|Ausente|Fehlend|Eksik"
            "declared" -> "Declared only|仅声明，无法访问|Declarado sin acceso|Nur deklariert|Yalnızca bildirildi"
            "unknown-state" -> "Switch status unavailable|开关状态不可读|Estado desconocido|Status unbekannt|Durum bilinmiyor"
            "no-data" -> "No sample received|未收到读数|Sin muestra|Kein Messwert|Örnek yok"
            "unreadable" -> "Cannot read|无法读取|Sin acceso|Kein Zugriff|Okunamıyor"
            else -> raw
        }.localized(lang)
        key == Fact.Power && raw=="none" -> "No battery|无电池|Sin batería|Kein Akku|Pil yok".localized(lang)
        key == Fact.Supply && raw=="Battery" -> Fact.Power.labels.localized(lang)
        key == Fact.Supply && raw=="Wireless" -> "Wireless|无线充电|Inalámbrica|Kabellos|Kablosuz".localized(lang)
        key !in listOf(Fact.Validated,Fact.Metered,Fact.Portal) -> raw
        raw == "1" -> "Yes|是|Sí|Ja|Evet".localized(lang)
        raw == "0" -> "No|否|No|Nein|Hayır".localized(lang)
        else -> "—"
    }
}

internal fun hardwareStatus(raw:String) = when(raw) {
    "missing" -> 1
    "declared","no-data","unreadable","unknown-state" -> 2
    else -> 0
}

internal fun mediaState(detected:Boolean?, declared:Boolean) = when {
    detected==true -> "detected"
    detected==null -> "unreadable"
    declared -> "declared"
    else -> "missing"
}

internal object DetailCode {
    private fun lastField(version:Int) = when(version) {
        2 -> Fact.Samples
        3 -> Fact.Humidity
        4 -> Fact.Rear
        else -> error("Unsupported detail version")
    }
    const val MAX = 768
    private val safe = Regex("""[\p{L}\p{N} .,+_()/×°%:-]{1,48}""")
    fun encode(base:String, facts:Map<Fact,String>):String? {
        if (!base.startsWith("SFL1:A:") || facts.isEmpty()) return null
        val version = when {
            facts.keys.any { it >= Fact.Mic } -> 4
            facts.keys.any { it >= Fact.Bluetooth } -> 3
            else -> 2
        }
        val keys = Fact.entries.take(lastField(version).ordinal+1)
        val data = keys.joinToString("|") { facts[it]?.takeIf(safe::matches).orEmpty() }
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString(data.toByteArray())
        return ("SFL$version"+base.drop(4)+":"+payload).takeIf { it.length<=MAX }
    }
    fun decode(payload:String, version:Int):Map<Fact,String>? {
        if (version !in 2..4 || payload.length>MAX) return null
        val bytes = runCatching { Base64.getUrlDecoder().decode(payload) }.getOrNull() ?: return null
        val parts = bytes.toString(Charsets.UTF_8).split('|')
        if (parts.size!=lastField(version).ordinal+1 || parts.none(String::isNotEmpty)) return null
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
