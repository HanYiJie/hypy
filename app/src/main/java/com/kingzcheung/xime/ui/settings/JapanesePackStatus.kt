package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import com.kingzcheung.xime.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.kingzcheung.xime.settings.JapanesePack
import com.kingzcheung.xime.settings.LangPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 日语离线语言包状态：未导入时提示；已导入且就绪则不占地方。 */
@Composable
internal fun JapanesePackStatus(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var installed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val (r, i) = withContext(Dispatchers.IO) {
            JapanesePack.ready(context) to LangPack.isInstalled(context, "ja")
        }
        ready = r
        installed = i
    }
    if (ready == true) return
    Column(modifier.testTag("japanese-pack-status")) {
        Text(
            if (!installed) "日语需先导入离线包 cyime-lang-ja-….zip（上方「导入语言包」）。"
            else "正在准备日语词库…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
