package com.smartframelab.wifidoctor

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import org.json.JSONObject

internal object Languages {
    val options = linkedMapOf("auto" to "", "en" to "English", "es" to "Español",
        "zh" to "简体中文", "de" to "Deutsch", "tr" to "Türkçe")
    var choice by mutableStateOf("auto")
        private set
    private var dictionary by mutableStateOf<JSONObject?>(null)
    private var catalog: JSONObject? = null

    fun load(context: Context) {
        val stored = context.getSharedPreferences("doctor", Context.MODE_PRIVATE).getString("language", "auto")
        choice = stored?.takeIf { it in options } ?: "auto"
        val system = context.resources.configuration.locales[0].language
        val code = if (choice == "auto") system else choice
        if (catalog == null) catalog = context.assets.open("translations.json").bufferedReader().use { JSONObject(it.readText()) }
        dictionary = catalog?.optJSONObject(code)
    }

    val english get() = dictionary == null
    fun lookup(key: String): String = dictionary?.optString(key, key) ?: key
}

internal fun tr(key: String) = Languages.lookup(key)

@Composable
internal fun LanguagePicker(d: Doctor) {
    var expanded by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun title(code: String) = if (code == "auto") tr("Follow device") else Languages.options.getValue(code)
    Box {
        TextButton({ expanded = true }, Modifier.fillMaxWidth()) {
            Text(tr("Language"), Modifier.weight(1f))
            Text(title(Languages.choice) + "  ▾")
        }
        DropdownMenu(expanded, { expanded = false }) {
            Languages.options.keys.forEach { code ->
                DropdownMenuItem(text = { Text(title(code)) }, onClick = {
                    d.prefs.edit().putString("language", code).apply()
                    Languages.load(context)
                    d.refresh()
                    expanded = false
                }, trailingIcon = { if (code == Languages.choice) Text("✓") })
            }
        }
    }
}
