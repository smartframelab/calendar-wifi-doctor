package com.smartframelab.wifidoctor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun ModelPicker(devices: JSONArray, close: () -> Unit, pick: (JSONObject?) -> Unit) {
    val models = remember(devices) {
        List(devices.length()) { devices.getJSONObject(it) }.sortedBy { it.getString("name").lowercase() }
    }
    var query by remember { mutableStateOf("") }
    val words = query.trim().split(" ")
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().padding(16.dp).imePadding()) {
                Text(tr("Compare a display"), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    singleLine = true, label = { Text(tr("Brand or model")) })
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp).weight(1f, fill = false)) {
                    val filtered = models.filter { model -> words.all { model.getString("name").contains(it, true) } }
                    if (filtered.isEmpty()) item { Text(tr("No match. Try the brand name.")) }
                    items(filtered) { model ->
                        ListItem(headlineContent = { Text(model.getString("name")) },
                            supportingContent = { Text(model.bands()) },
                            modifier = Modifier.clickable { pick(model) })
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ pick(null) }) { Text(tr("Clear model")) }
                    TextButton(close) { Text(tr("Cancel")) }
                }
            }
        }
    }
}
