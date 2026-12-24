package com.kingzcheung.xime.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Sms
import androidx.compose.material3.MaterialTheme
import com.kingzcheung.xime.ui.i18n.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kingzcheung.xime.settings.SettingsPreferences

@Composable
/** [inSection] false：只画本机验证码行，放进调用方自己的分组（剪贴板页的「隐私」）。 */
internal fun VerificationCodeSettings(inSection: Boolean = true) {
    val context = LocalContext.current
    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    var enabled by remember { mutableStateOf(SettingsPreferences.isSmsCodeEnabled(context) && hasPermission()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf(com.kingzcheung.xime.clipboard.SmsCodeInbox.status(context)) }
    fun setEnabled(value: Boolean) {
        SettingsPreferences.setSmsCodeEnabled(context, value)
        enabled = value
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        setEnabled(granted)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        status = com.kingzcheung.xime.clipboard.SmsCodeInbox.status(context)
        val granted = hasPermission()
        if (denied && granted) {
            denied = false
            setEnabled(true)
        } else {
            enabled = granted && SettingsPreferences.isSmsCodeEnabled(context)
        }
    }
    VerificationCodeSettingsCard(
        enabled = enabled,
        denied = denied,
        receiveStatus = verificationCodeReceiveStatus(enabled, status),
        inSection = inSection,
        onToggle = { checked ->
            denied = false
            if (checked && !hasPermission()) launcher.launch(Manifest.permission.RECEIVE_SMS)
            else setEnabled(checked)
        },
    )
}

internal fun verificationCodeReceiveStatus(
    enabled: Boolean,
    status: com.kingzcheung.xime.clipboard.SmsCodeInbox.Status,
    format: (Long) -> String = {
        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it))
    },
): List<String> {
    if (!enabled) return emptyList()
    if (status.lastSmsAt <= 0L) return listOf(SMS_NOT_RECEIVED, SMS_BLOCKED_HINT)
    val last = if (status.lastCodeAt == status.lastSmsAt) "最近收到短信：${format(status.lastSmsAt)}，认出了验证码"
    else "最近收到短信：${format(status.lastSmsAt)}，里面没认出验证码"
    return if (status.lastCodeAt > 0L && status.lastCodeAt != status.lastSmsAt) {
        listOf(last, "最近认出验证码：${format(status.lastCodeAt)}")
    } else listOf(last)
}

internal const val SMS_NOT_RECEIVED = "开启后还没收到过新短信。"
internal const val SMS_BLOCKED_HINT = "收到验证码短信后这里没有变化，就是短信没送到 HyPy：多半是系统的「验证码保护」拦下了" +
    "（小米、华为、荣耀、OPPO、vivo 等默认开着），在系统短信或隐私设置里关掉它。"

@Composable
internal fun VerificationCodeSettingsCard(
    enabled: Boolean,
    denied: Boolean,
    receiveStatus: List<String> = emptyList(),
    inSection: Boolean = true,
    onToggle: (Boolean) -> Unit,
) {
    if (inSection) SettingsSection(title = "验证码", content = {
        VerificationCodeRows(enabled, denied, receiveStatus, onToggle)
    }) else VerificationCodeRows(enabled, denied, receiveStatus, onToggle)
}

@Composable
private fun VerificationCodeRows(
    enabled: Boolean,
    denied: Boolean,
    receiveStatus: List<String>,
    onToggle: (Boolean) -> Unit,
) {
    Column {
        SettingsToggleItem(
            Icons.TwoTone.Sms,
            "新短信验证码自动复制",
            "只复制新短信里的验证码，不读历史短信、不进剪贴板历史，10 分钟后删除",
            enabled,
            onToggle,
        )
        for (line in receiveStatus) Text(
            line,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (denied) Text(
            "未获得短信权限。请在系统设置 → 应用 → HyPy → 权限里允许接收短信，再回到这里。",
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.error,
        )
    }
}
