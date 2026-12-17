package cn.qinzhikeji.fireflyfrp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qinzhikeji.fireflyfrp.engine.AppState
import cn.qinzhikeji.fireflyfrp.engine.TunnelEngine
import cn.qinzhikeji.fireflyfrp.engine.TunnelUi
import cn.qinzhikeji.fireflyfrp.metrics.MetricsTracker
import cn.qinzhikeji.fireflyfrp.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch
import java.util.Locale

private data class PendingConfirm(
    val title: String,
    val message: String,
    val confirmText: String,
    val onConfirm: suspend () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TunnelsTab(state: AppState, snackbarHostState: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val extra = LocalExtraColors.current

    var refreshing by remember { mutableStateOf(false) }
    var workingId by remember { mutableStateOf<String?>(null) }
    var sheetTunnel by remember { mutableStateOf<TunnelUi?>(null) }
    var editTunnel by remember { mutableStateOf<TunnelUi?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingConfirm by remember { mutableStateOf<PendingConfirm?>(null) }
    var confirmBusy by remember { mutableStateOf(false) }

    fun copyAddress(address: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("address", address))
        scope.launch { snackbarHostState.showSnackbar("已复制到剪贴板") }
    }

    fun requestStart(tunnel: TunnelUi) {
        if (workingId != null) return
        if (TunnelEngine.needsConfirmation(tunnel.id)) {
            pendingConfirm = PendingConfirm(
                title = "接管并启动隧道",
                message = TunnelEngine.confirmationMessage(tunnel.id),
                confirmText = "继续",
                onConfirm = {
                    workingId = tunnel.id
                    TunnelEngine.takeoverTunnel(tunnel.id)
                    workingId = null
                },
            )
            return
        }
        workingId = tunnel.id
        scope.launch {
            TunnelEngine.startTunnel(tunnel.id, force = false)
            workingId = null
        }
    }

    fun requestStop(tunnel: TunnelUi) {
        if (workingId != null) return
        workingId = tunnel.id
        scope.launch {
            TunnelEngine.stopTunnel(tunnel.id)
            workingId = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (!refreshing) {
                    refreshing = true
                    scope.launch {
                        TunnelEngine.refreshNow()
                        refreshing = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 116.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "header") {
                    Column(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                        Text("隧道", style = MaterialTheme.typography.headlineSmall)
                        if (state.username.isNotEmpty()) {
                            Text(
                                state.username,
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.secondaryText,
                            )
                        }
                    }
                }
                if (state.connectionError.isNotEmpty()) {
                    item(key = "conn") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                state.connectionError,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
                item(key = "stats") {
                    StatsCard(state)
                }
                if (state.tunnels.isEmpty()) {
                    item(key = "empty") {
                        AppCard(modifier = Modifier.fillMaxWidth(), padding = 24.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("暂无隧道", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "创建一个隧道以开始内网穿透",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.secondaryText,
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { creating = true }) {
                                    Text("新建隧道", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                } else {
                    items(state.tunnels, key = { it.id }) { tunnel ->
                        TunnelCard(
                            tunnel = tunnel,
                            busy = workingId == tunnel.id,
                            onToggle = { checked ->
                                if (checked) requestStart(tunnel) else requestStop(tunnel)
                            },
                            onMore = { sheetTunnel = tunnel },
                            onCopy = { address -> copyAddress(address) },
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { creating = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 92.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("新建隧道", style = MaterialTheme.typography.labelLarge) },
        )
    }

    sheetTunnel?.let { tunnel ->
        ModalBottomSheet(
            onDismissRequest = { sheetTunnel = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
                Text(
                    tunnel.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                SheetAction("接管隧道", enabled = workingId == null) {
                    sheetTunnel = null
                    pendingConfirm = PendingConfirm(
                        title = "接管隧道",
                        message = TunnelEngine.confirmationMessage(tunnel.id),
                        confirmText = "接管",
                        onConfirm = {
                            workingId = tunnel.id
                            TunnelEngine.takeoverTunnel(tunnel.id)
                            workingId = null
                        },
                    )
                }
                SheetAction("编辑隧道", enabled = workingId == null) {
                    sheetTunnel = null
                    editTunnel = tunnel
                }
                SheetAction(
                    "删除隧道",
                    enabled = workingId == null,
                    color = extra.danger,
                ) {
                    sheetTunnel = null
                    pendingConfirm = PendingConfirm(
                        title = "删除隧道",
                        message = "删除后隧道 ${tunnel.name} 及其配置将无法恢复，是否继续？",
                        confirmText = "删除",
                        onConfirm = {
                            workingId = tunnel.id
                            TunnelEngine.deleteTunnel(tunnel.id)
                            workingId = null
                        },
                    )
                }
                SheetAction("取消", enabled = true, color = extra.secondaryText) {
                    sheetTunnel = null
                }
            }
        }
    }

    if (creating) {
        TunnelFormSheet(
            title = "新建隧道",
            initial = null,
            enabledTypes = state.enabledTunnelTypes.ifEmpty { listOf("tcp", "udp", "http", "https") },
            onSubmit = { type, name, ip, port ->
                TunnelEngine.createTunnel(type, name, ip, port)
            },
            onDismiss = { creating = false },
        )
    }

    editTunnel?.let { tunnel ->
        TunnelFormSheet(
            title = "编辑隧道",
            initial = tunnel,
            enabledTypes = emptyList(),
            onSubmit = { _, name, ip, port ->
                TunnelEngine.editTunnel(tunnel.id, name, ip, port)
            },
            onDismiss = { editTunnel = null },
        )
    }

    pendingConfirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = { if (!confirmBusy) pendingConfirm = null },
            title = { Text(confirm.title, style = MaterialTheme.typography.titleMedium) },
            text = { Text(confirm.message, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    enabled = !confirmBusy,
                    onClick = {
                        confirmBusy = true
                        scope.launch {
                            try {
                                confirm.onConfirm()
                            } finally {
                                confirmBusy = false
                                pendingConfirm = null
                            }
                        }
                    },
                ) {
                    if (confirmBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(confirm.confirmText)
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !confirmBusy, onClick = { pendingConfirm = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun SheetAction(
    text: String,
    enabled: Boolean,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) color else color.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun StatsCard(state: AppState) {
    val extra = LocalExtraColors.current
    val quota = state.quotaBytes
    val used = state.usedBytes
    val remaining = state.remainingBytes.coerceAtLeast(0)
    val fraction = if (quota > 0) (used.toFloat() / quota.toFloat()).coerceIn(0f, 1f) else 0f
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text("剩余流量", style = MaterialTheme.typography.bodySmall, color = extra.secondaryText)
        Spacer(Modifier.height(2.dp))
        Text(
            MetricsTracker.formatBytes(remaining),
            style = MaterialTheme.typography.titleLarge.tabular(),
            color = if (remaining <= 0 && quota > 0) extra.danger else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = if (remaining <= 0 && quota > 0) extra.danger else MaterialTheme.colorScheme.primary,
            trackColor = extra.chipBg,
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "已用 ${MetricsTracker.formatBytes(used)} / 总配额 ${MetricsTracker.formatBytes(quota)}",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = extra.secondaryText,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                if (state.rateLimitMbps > 0) "限速 ${state.rateLimitMbps} Mbps" else "不限速",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
            )
            Text(
                if (state.maxActiveTunnels > 0) "并发上限 ${state.maxActiveTunnels}" else "不限并发",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
            )
        }
        if (state.anyRunning) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    "本次 ${MetricsTracker.formatBytes(state.sessionUsedBytes)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = extra.secondaryText,
                )
                Text(
                    "实时 ${MetricsTracker.formatRate(state.bandwidthBps)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = extra.secondaryText,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TunnelCard(
    tunnel: TunnelUi,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onMore: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val extra = LocalExtraColors.current
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onMore),
        padding = 0.dp,
    ) {
        // end/top 与开关视觉边距保持一致（开关 52x32，外框高 48，上 6+8=14，右 14）
        Column(modifier = Modifier.padding(start = 16.dp, end = 14.dp, top = 6.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tunnel.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onMore) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "更多操作", tint = extra.secondaryText)
                }
                Box(modifier = Modifier.size(width = 52.dp, height = 48.dp), contentAlignment = Alignment.Center) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Switch(checked = tunnel.localRunning, onCheckedChange = onToggle)
                    }
                }
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = extra.chipBg,
                    ) {
                        Text(
                            tunnel.type.uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.secondaryText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    StatusText(tunnel.statusKind, tunnel.statusLabel)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "本地 ${tunnel.localTarget}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                )
                Spacer(Modifier.height(4.dp))
                val address = tunnel.publicAddress
                val showAddress = (tunnel.statusKind == "online" || tunnel.statusKind == "other") && !address.isNullOrEmpty()
                if (showAddress) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onCopy(address) },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            address,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            "启动隧道以开放映射地址",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = extra.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    "流量 ${MetricsTracker.formatBytes(tunnel.trafficBytes)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = extra.secondaryText,
                )
                if (tunnel.error.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tunnel.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tunnel.statusKind == "error" || tunnel.statusKind == "exhausted") extra.danger else extra.secondaryText,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TunnelFormSheet(
    title: String,
    initial: TunnelUi?,
    enabledTypes: List<String>,
    onSubmit: suspend (type: String, name: String, ip: String, port: Int) -> String?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var type by remember { mutableStateOf(initial?.type?.lowercase(Locale.ROOT) ?: enabledTypes.firstOrNull() ?: "tcp") }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var ip by remember { mutableStateOf(initial?.localIp ?: "127.0.0.1") }
    var port by remember { mutableStateOf(initial?.localPort?.toString() ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        error = null
        val portNum = port.trim().toIntOrNull()
        if (name.isBlank()) { error = "请输入隧道名称（1-64 个字符）。"; return }
        if (portNum == null || portNum !in 1..65535) { error = "请输入有效的本地端口（1-65535）。"; return }
        busy = true
        scope.launch {
            val result = onSubmit(type, name.trim(), ip.trim().ifEmpty { "127.0.0.1" }, portNum)
            busy = false
            if (result == null) onDismiss() else error = result
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
            if (initial == null) {
                FieldLabel("类型")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                    enabledTypes.forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            enabled = !busy,
                            label = { Text(option.uppercase(Locale.ROOT), style = MaterialTheme.typography.bodySmall) },
                        )
                    }
                }
            }
            FieldLabel("名称")
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                enabled = !busy,
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            FieldLabel("本地 IP")
            OutlinedTextField(
                value = ip,
                onValueChange = { ip = it },
                singleLine = true,
                enabled = !busy,
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            FieldLabel("本地端口")
            OutlinedTextField(
                value = port,
                onValueChange = { value -> port = value.filter { it.isDigit() }.take(5) },
                singleLine = true,
                enabled = !busy,
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (initial != null) {
                Text(
                    "修改本地 IP 或端口会重置隧道令牌，运行中的隧道会先停止再用新配置重启",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            error?.let {
                Spacer(Modifier.height(2.dp))
                ErrorText(it)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = { onDismiss() },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text("取消")
                }
                Button(
                    onClick = { submit() },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(if (initial == null) "创建" else "保存", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
