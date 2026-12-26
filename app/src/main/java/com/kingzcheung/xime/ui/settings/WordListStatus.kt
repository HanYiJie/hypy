package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import com.kingzcheung.xime.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.kingzcheung.xime.association.WordCompletion
import com.kingzcheung.xime.settings.LetterLanguage

/** 字母外语补全词表：未导入时提示。 */
@Composable
internal fun WordListStatus(language: LetterLanguage, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val installed = remember(language) {
        mutableStateOf(WordCompletion.isInstalled(context, language))
    }
    if (installed.value) return
    Row(
        modifier.fillMaxWidth().testTag("word-list-status:${language.language.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "补全词表未导入。没有词表仍可打字。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}
