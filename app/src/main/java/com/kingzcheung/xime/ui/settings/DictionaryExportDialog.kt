package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kingzcheung.xime.settings.DictionaryExport

/**
 * 「导出」：导出当前方案学到的词，再选写成哪家输入法的格式；点「导出」后选存到哪。
 */
@Composable
internal fun DictionaryExportDialog(
    onDismiss: () -> Unit,
    onExport: (name: String, format: DictionaryExport.Format) -> Unit,
) {
    var format by rememberSaveable { mutableStateOf(DictionaryExport.Format.CYIME) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("导出词库") }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).testTag("dictionary-export-dialog"),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("导出哪些词", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            ExportChoice("我学到的词", "当前输入方案打字时记下的词", true, "dictionary-export-source:user") {}
            Text("导出成", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp))
            DictionaryExport.Format.entries.forEach { option ->
                ExportChoice("${option.label} (.${option.extension})", option.note, format == option,
                    "dictionary-export-format:${option.name}") { format = option }
            }
            Text("只导出两个字以上、带拼音的词；英文词只在「文本」和「Rime 词典」里。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp))
        }
    }, confirmButton = {
        TextButton(onClick = { onExport("我学到的词", format) }) { Text("导出") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
private fun ExportChoice(title: String, note: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(tag).selectable(selected, role = Role.RadioButton, onClick = onClick)
        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
