package com.smartframelab.wifidoctor

internal data class DisplayFields(val ip: String = "", val gateway: String = "", val dns: String = "") {
    fun values() = listOf(ip, gateway, dns)
    fun valid() = values().any { it.isNotEmpty() } && values().all { it.isEmpty() || validAddress(it) }

    fun advice() = when {
        ip.isEmpty() -> "Check the display’s IPv4 address before diagnosing its connection."
        ip == "0.0.0.0" || ip.startsWith("169.254.") -> "Check automatic IP assignment (DHCP) on the router, then reconnect the display."
        ip == gateway -> "The display and gateway have the same address. Check both fields on the display."
        gateway == "0.0.0.0" -> "Check the default gateway or switch the display to automatic IP settings."
        dns == "0.0.0.0" -> "Check for another DNS server or try automatic DNS on the display."
        else -> "An address alone cannot confirm internet access. Send a new photo or event and check the display."
    }
}

private fun validAddress(s: String) = s.split('.').let { parts ->
    parts.size == 4 && parts.all { it.length in 1..3 && it.toIntOrNull() in 0..255 && it.toInt().toString() == it }
}

private val labels = listOf(
    Regex("ip(v4)?([ -]?(address|adresse|adresi|地址))?|dirección ip|地址"),
    Regex("(default )?gateway|standardgateway|puerta de enlace( predeterminada)?|(默认)?网关|(varsayılan )?ağ geçidi"),
    Regex("(primary |servidor )?dns([ -]?(server|sunucusu|服务器|1))?|主dns|域名服务器")
)
private val entry = Regex("""^(.{1,36}?)[:：\s]+([0-9]{1,3}(?:\s*\.\s*[0-9]{1,3}){3})$""")

internal fun readDisplayFields(lines: List<String>): DisplayFields {
    val fields = List(3) { mutableSetOf<String>() }
    for (line in lines) {
        val (label, address) = entry.matchEntire(line.trim())?.destructured ?: continue
        val index = labels.indexOfFirst { it.matches(label.lowercase().replace("i\u0307","i")) }
        val value = address.filterNot { it.isWhitespace() }
        if (index >= 0 && validAddress(value)) fields[index].add(value)
    }
    val values = fields.map { it.singleOrNull().orEmpty() }
    return DisplayFields(values[0], values[1], values[2])
}
