@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.hypy.godseye

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Ink = Color(0xFF1F2328)
private val Muted = Color(0xFF656D76)
private val Line = Color(0xFFE8EAED)
private val Soft = Color(0xFFF6F8FA)
private val Accent = Color(0xFF1F6FEB)

class MainActivity : ComponentActivity() {
    private val vm: ViewerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Accent,
                    onPrimary = Color.White,
                    background = Color.White,
                    surface = Color.White,
                    onSurface = Ink,
                )
            ) {
                ViewerScreen(vm)
            }
        }
    }
}

@Composable
private fun ViewerScreen(vm: ViewerViewModel) {
    val context = LocalContext.current
    var aliasOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("上帝之眼", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        if (vm.hasData || vm.busy) {
                            Text(
                                vm.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                actions = {
                    if (vm.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 14.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp,
                            color = Accent,
                        )
                    } else {
                        TextButton(onClick = { vm.pull() }) {
                            Text("拉取", color = Accent, fontWeight = FontWeight.Medium)
                        }
                    }
                },
            )
        },
        containerColor = Color.White,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val progress = vm.pullProgress
            if (vm.busy && progress != null && progress.second > 0) {
                LinearProgressIndicator(
                    progress = { progress.first.toFloat() / progress.second },
                    modifier = Modifier.fillMaxWidth(),
                    color = Accent,
                    trackColor = Line,
                )
            }

            FilterBar(
                vm = vm,
                aliasOpen = aliasOpen,
                onToggleAlias = {
                    if (vm.filterDeviceId.isBlank()) {
                        Toast.makeText(context, "先选一台设备再改名", Toast.LENGTH_SHORT).show()
                    } else {
                        aliasOpen = !aliasOpen
                    }
                },
                onCloseAlias = { aliasOpen = false },
            )

            HorizontalDivider(color = Line)

            when {
                !vm.hasData && !vm.busy -> EmptyState(onPull = { vm.pull() })
                vm.items.isEmpty() && vm.hasData -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("该范围内没有记录", color = Muted, fontSize = 14.sp)
                    }
                }
                else -> {
                    val sections = remember(vm.items) { groupByDay(vm.items) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 20.dp),
                    ) {
                        sections.forEach { section ->
                            stickyHeader(key = "day-${section.dayKey}") {
                                DayHeader(section.label)
                            }
                            items(
                                section.items,
                                key = { "${it.deviceId}-${it.ts}-${it.text.hashCode()}" },
                            ) { item ->
                                TimelineRow(
                                    item = item,
                                    aliases = vm.aliases,
                                    showWho = vm.filterDeviceId.isBlank(),
                                    onCopy = { copyText(context, formatLine(item, vm.aliases)) },
                                )
                                HorizontalDivider(
                                    color = Line.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterBar(
    vm: ViewerViewModel,
    aliasOpen: Boolean,
    onToggleAlias: () -> Unit,
    onCloseAlias: () -> Unit,
) {
    var picking by remember { mutableStateOf<RangeField?>(null) }
    val canFilter = !vm.busy && vm.hasData

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 一行：从 – 到 · 快捷
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CompactChip(
                text = formatRangeStamp(vm.fromTs),
                enabled = !vm.busy,
                modifier = Modifier.weight(1f),
                onClick = { picking = RangeField.From },
            )
            Text("–", color = Muted, fontSize = 12.sp)
            CompactChip(
                text = formatRangeStamp(vm.toTs),
                enabled = !vm.busy,
                modifier = Modifier.weight(1f),
                onClick = { picking = RangeField.To },
            )
            listOf(1, 3, 7).forEach { days ->
                Text(
                    "${days}d",
                    color = if (vm.busy) Muted else Accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(enabled = !vm.busy) { vm.presetDays(days) }
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                )
            }
        }

        // 一行：设备 · 应用 · 改名
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            CompactMenu(
                value = when {
                    vm.filterDeviceId.isBlank() -> "全部设备"
                    else -> {
                        val d = vm.devices.find { it.id == vm.filterDeviceId }
                        if (d == null) vm.filterDeviceId else deviceTitle(d, vm.aliases)
                    }
                },
                enabled = canFilter,
                modifier = Modifier.weight(1f),
            ) { dismiss ->
                DropdownMenuItem(
                    text = { Text("全部设备", fontSize = 13.sp) },
                    onClick = {
                        vm.onFilterDevice("")
                        onCloseAlias()
                        dismiss()
                    },
                )
                vm.devices.forEach { d ->
                    val alias = vm.aliases[d.id] ?: vm.aliases[d.label]
                    DropdownMenuItem(
                        text = {
                            Text(alias?.takeIf { it.isNotBlank() } ?: d.label, fontSize = 13.sp)
                        },
                        onClick = {
                            vm.onFilterDevice(d.id)
                            dismiss()
                        },
                    )
                }
            }

            CompactMenu(
                value = when {
                    vm.filterPkg.isBlank() -> "全部应用"
                    else -> vm.packages.find { it.id == vm.filterPkg }?.label
                        ?: PkgNames.label(vm.filterPkg)
                },
                enabled = canFilter,
                modifier = Modifier.weight(1f),
            ) { dismiss ->
                DropdownMenuItem(
                    text = { Text("全部应用", fontSize = 13.sp) },
                    onClick = {
                        vm.onFilterPkg("")
                        dismiss()
                    },
                )
                vm.packages.forEach { p ->
                    DropdownMenuItem(
                        text = { Text(p.label, fontSize = 13.sp) },
                        onClick = {
                            vm.onFilterPkg(p.id)
                            dismiss()
                        },
                    )
                }
            }

            Text(
                if (aliasOpen) "收起" else "改名",
                color = when {
                    !canFilter || vm.filterDeviceId.isBlank() -> Muted
                    else -> Accent
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(enabled = canFilter, onClick = onToggleAlias)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }

        if (aliasOpen && vm.filterDeviceId.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicTextField(
                    value = vm.aliasDraft,
                    onValueChange = { vm.aliasDraft = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 13.sp, lineHeight = 18.sp),
                    cursorBrush = SolidColor(Accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Row(
                            Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, Line, RoundedCornerShape(6.dp))
                                .background(Color.White)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) {
                                if (vm.aliasDraft.isEmpty()) {
                                    Text("显示为，例如：王", color = Muted, fontSize = 12.sp)
                                }
                                inner()
                            }
                        }
                    },
                )
                Button(
                    onClick = {
                        vm.saveAlias(vm.aliasDraft)
                        onCloseAlias()
                    },
                    enabled = !vm.busy && vm.aliasDraft.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent),
                ) { Text("保存", fontSize = 12.sp) }
            }
        }
    }

    picking?.let { field ->
        DateTimePickerFlow(
            initialTs = if (field == RangeField.From) vm.fromTs else vm.toTs,
            onDismiss = { picking = null },
            onConfirm = { ts ->
                when (field) {
                    RangeField.From -> vm.setRange(ts, vm.toTs)
                    RangeField.To -> vm.setRange(vm.fromTs, ts)
                }
                picking = null
            },
        )
    }
}

private enum class RangeField { From, To }

@Composable
private fun CompactChip(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, Line, RoundedCornerShape(6.dp))
            .background(Soft)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = if (enabled) Ink else Muted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CompactMenu(
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    menuContent: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, Line, RoundedCornerShape(6.dp))
                .background(if (enabled) Soft else Soft.copy(alpha = 0.5f))
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                value,
                color = if (enabled) Ink else Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("▾", color = Muted, fontSize = 10.sp)
        }
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 160.dp),
        ) {
            menuContent { expanded = false }
        }
    }
}

@Composable
private fun DateTimePickerFlow(
    initialTs: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val cal = remember(initialTs) {
        Calendar.getInstance().apply { timeInMillis = initialTs }
    }
    // DatePicker 用 UTC 午夜毫秒
    val initialUtcDay = remember(initialTs) {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        c.clear()
        c.set(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        )
        c.timeInMillis
    }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = initialUtcDay)
    val timeState = rememberTimePickerState(
        initialHour = cal.get(Calendar.HOUR_OF_DAY),
        initialMinute = cal.get(Calendar.MINUTE),
        is24Hour = true,
    )
    var step by remember { mutableStateOf(0) } // 0=date 1=time

    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    onClick = {
                        if (dateState.selectedDateMillis != null) step = 1
                    },
                ) { Text("下一步") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("取消") }
            },
        ) {
            DatePicker(state = dateState, showModeToggle = false)
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("选择时间") },
            text = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timeState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val dayUtc = dateState.selectedDateMillis ?: return@TextButton
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                            timeInMillis = dayUtc
                        }
                        val local = Calendar.getInstance().apply {
                            set(
                                utc.get(Calendar.YEAR),
                                utc.get(Calendar.MONTH),
                                utc.get(Calendar.DAY_OF_MONTH),
                                timeState.hour,
                                timeState.minute,
                                0,
                            )
                            set(Calendar.MILLISECOND, 0)
                        }
                        onConfirm(local.timeInMillis)
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { step = 0 }) { Text("返回") }
            },
        )
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        label,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = Muted,
    )
}

@Composable
private fun EmptyState(onPull: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(36.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("还没有数据", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Ink)
        Spacer(Modifier.height(8.dp))
        Text(
            "拉取后可按时间、设备、应用筛选。",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onPull) { Text("拉取") }
    }
}

@Composable
private fun TimelineRow(
    item: TimelineItem,
    aliases: Map<String, String>,
    showWho: Boolean,
    onCopy: () -> Unit,
) {
    val who = resolveLabel(item, aliases)
    val meta = buildList {
        if (showWho) add(who)
        if (item.pkg.isNotBlank()) add(PkgNames.label(item.pkg))
        addAll(metaTags(item))
    }.joinToString(" · ")

    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onCopy)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            item.text,
            color = Ink,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Normal,
        )
        Spacer(Modifier.height(5.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                meta.ifBlank { " " },
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                formatShortStamp(item.ts),
                color = Muted,
                fontSize = 11.sp,
            )
        }
    }
}

private data class DaySection(val dayKey: String, val label: String, val items: List<TimelineItem>)

private fun groupByDay(items: List<TimelineItem>): List<DaySection> {
    if (items.isEmpty()) return emptyList()
    val cal = Calendar.getInstance()
    val today = dayKeyOf(System.currentTimeMillis(), cal)
    val yesterday = dayKeyOf(System.currentTimeMillis() - 24L * 60 * 60 * 1000, cal)
    val labelFmt = SimpleDateFormat("M月d日 EEEE", Locale.CHINA)
    val ordered = LinkedHashMap<String, MutableList<TimelineItem>>()
    for (item in items) {
        val key = dayKeyOf(item.ts, cal)
        ordered.getOrPut(key) { ArrayList() }.add(item)
    }
    return ordered.map { (key, list) ->
        val label = when (key) {
            today -> "今天"
            yesterday -> "昨天"
            else -> labelFmt.format(Date(list.first().ts))
        }
        DaySection(key, label, list)
    }
}

private fun dayKeyOf(ts: Long, cal: Calendar = Calendar.getInstance()): String {
    cal.timeInMillis = ts
    return "%04d-%02d-%02d".format(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH),
    )
}

private fun deviceTitle(d: DeviceInfo, aliases: Map<String, String>): String {
    val alias = aliases[d.id] ?: aliases[d.label]
    return if (alias.isNullOrBlank()) d.label else alias
}

private fun formatShortStamp(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))

private fun formatRangeStamp(ts: Long): String =
    SimpleDateFormat("M/d HH:mm", Locale.CHINA).format(Date(ts))

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("上帝之眼", text))
    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
}
