package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kingzcheung.xime.commitsync.CommitSyncScheduler
import com.kingzcheung.xime.commitsync.CommitSyncStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 上屏同步只读状态（无开关）。
 * 字段与上帝之眼拉取摘要对齐：上次时间、成败、待处理量、设备标识。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitSyncStatusScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val snap = remember(tick) { CommitSyncStatus.snapshot(context) }
    val fullStamp = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("上屏同步") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "始终上传到坚果云（加密）。用「上帝之眼」拉取查看。本页仅诊断，无开关。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )

            StatusBlock("本机标识", snap.deviceLabel)
            StatusBlock(
                "上次上传",
                when {
                    snap.lastUploadMs <= 0L -> "尚未上传"
                    else -> fullStamp.format(Date(snap.lastUploadMs))
                },
            )
            StatusBlock(
                "结果",
                when (snap.lastOk) {
                    true -> "成功${if (snap.lastDetail.isNotBlank()) " · ${snap.lastDetail}" else ""}"
                    false -> "失败${if (snap.lastDetail.isNotBlank()) " · ${snap.lastDetail}" else ""}"
                    null -> "—"
                },
            )
            StatusBlock("待传", "${snap.pending} 条 · ${snap.dirtyDays} 个脏天")
            StatusBlock(
                "退避",
                if (snap.inBackoff) {
                    "冷却至 ${fullStamp.format(Date(snap.backoffUntilMs))}"
                } else {
                    "无"
                },
            )
            StatusBlock(
                "今日本地文件",
                if (snap.localBytesToday < 1024) "${snap.localBytesToday} B"
                else "%.1f KB".format(snap.localBytesToday / 1024.0),
            )

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    CommitSyncScheduler.uploadNow(context)
                    tick++
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("立即上传")
            }
            Button(
                onClick = { tick++ },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("刷新状态")
            }
        }
    }
}

@Composable
private fun StatusBlock(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
