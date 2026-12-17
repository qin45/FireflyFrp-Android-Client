package cn.qinzhikeji.fireflyfrp.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.qinzhikeji.fireflyfrp.R
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import cn.qinzhikeji.fireflyfrp.BuildConfig
import cn.qinzhikeji.fireflyfrp.engine.AppState
import cn.qinzhikeji.fireflyfrp.engine.TunnelEngine
import cn.qinzhikeji.fireflyfrp.metrics.MetricsTracker
import cn.qinzhikeji.fireflyfrp.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch

private const val RELEASES_URL = "https://github.com/qin45/FireflyFrp-Andriod-Client/releases"
private const val LICENSE_URL = "https://github.com/qin45/FireflyFrp-Andriod-Client/blob/master/LICENSE"

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

private fun hasLocalNetworkPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 37) return true
    return ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED
}

@Composable
fun ProfileTab(state: AppState, snackbarHostState: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showThemeDialog by remember { mutableStateOf(false) }
    var showPasswordSheet by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var logoutBusy by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var localNetGranted by remember { mutableStateOf(hasLocalNetworkPermission(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = hasNotificationPermission(context)
                localNetGranted = hasLocalNetworkPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("我的", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))

        AppCard(modifier = Modifier.fillMaxWidth()) {
            Text(state.username.ifEmpty { "未登录" }, style = MaterialTheme.typography.titleMedium)
            if (state.serverUrl.isNotEmpty()) {
                Text(
                    state.serverUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(12.dp))
            InfoRow("剩余流量", MetricsTracker.formatBytes(state.remainingBytes.coerceAtLeast(0)))
            InfoRow("已用流量", MetricsTracker.formatBytes(state.usedBytes))
            InfoRow("总配额", MetricsTracker.formatBytes(state.quotaBytes))
            InfoRow("限速", if (state.rateLimitMbps > 0) "${state.rateLimitMbps} Mbps" else "不限速")
            InfoRow("并发上限", if (state.maxActiveTunnels > 0) "${state.maxActiveTunnels} 条" else "不限")
        }

        SettingsGroup("账户") {
            SettingsRow("修改密码", "修改后需要重新登录") { showPasswordSheet = true }
            SettingsRow("退出登录", "停止全部隧道并清除登录状态", danger = true) { showLogoutDialog = true }
        }

        SettingsGroup("外观") {
            SettingsRow("主题", themeLabel(state.theme)) { showThemeDialog = true }
        }

        if (state.liveUpdatesSupported) {
            SettingsGroup("通知") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("灵动岛", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "状态栏实时显示带宽，展开查看流量详情",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.secondaryText,
                        )
                    }
                    Switch(
                        checked = state.dynamicIslandEnabled,
                        onCheckedChange = { TunnelEngine.setDynamicIslandEnabled(it) },
                    )
                }
            }
        }

        SettingsGroup("后台运行") {
            if (!localNetGranted) {
                SettingsRow("本地网络权限", "未授权，无法连接局域网或本机服务端", danger = true) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
            if (!notifGranted) {
                SettingsRow("通知权限", "未授权，运行状态通知无法显示", danger = true) {
                    runCatching {
                        val intent = if (Build.VERSION.SDK_INT >= 26) {
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        } else {
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        }
                        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            SettingsRow("电池优化", "关闭限制可避免后台隧道被系统清理") {
                openBatteryOptimizationSettings(context)
            }
        }

        SettingsGroup("关于") {
            SettingsRow("检查更新", "在浏览器中打开发布页面") { openUrl(context, RELEASES_URL) }
            SettingsRow("开源软件许可证", "在浏览器中查看许可证") { openUrl(context, LICENSE_URL) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("版本", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                )
            }
        }
    }

    if (showThemeDialog) {
        val options = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色")
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("主题", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column {
                    options.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .selectable(
                                    selected = state.theme == value,
                                    onClick = {
                                        TunnelEngine.setTheme(value)
                                        showThemeDialog = false
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = state.theme == value, onClick = null)
                            Spacer(Modifier.size(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("取消") }
            },
        )
    }

    if (showPasswordSheet) {
        ChangePasswordSheet(onDismiss = { showPasswordSheet = false })
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { if (!logoutBusy) showLogoutDialog = false },
            title = { Text("退出登录", style = MaterialTheme.typography.titleMedium) },
            text = { Text("退出后将停止全部运行中的隧道并清除登录状态，是否继续？", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    enabled = !logoutBusy,
                    onClick = {
                        logoutBusy = true
                        scope.launch {
                            try {
                                TunnelEngine.logout()
                            } finally {
                                logoutBusy = false
                                showLogoutDialog = false
                            }
                        }
                    },
                ) {
                    if (logoutBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("退出登录", color = extra.danger)
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !logoutBusy, onClick = { showLogoutDialog = false }) { Text("取消") }
            },
        )
    }
}

private fun themeLabel(theme: String): String = when (theme) {
    "light" -> "浅色"
    "dark" -> "深色"
    else -> "跟随系统"
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalExtraColors.current.secondaryText,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.tabular(),
        )
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(title, modifier = Modifier.padding(start = 4.dp))
        AppCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val extra = LocalExtraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (danger) extra.danger else MaterialTheme.colorScheme.onSurface,
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extra.secondaryText)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangePasswordSheet(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        error = null
        if (oldPassword.isEmpty()) { error = "请输入原密码。"; return }
        if (newPassword.length !in 8..72) { error = "新密码长度需为 8-72 位。"; return }
        if (newPassword != confirmPassword) { error = "两次输入的新密码不一致。"; return }
        busy = true
        scope.launch {
            val result = TunnelEngine.changePassword(oldPassword, newPassword)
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
            Text("修改密码", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
            PasswordField("原密码", oldPassword, { oldPassword = it }, !busy, ImeAction.Next)
            PasswordField("新密码", newPassword, { newPassword = it }, !busy, ImeAction.Next)
            PasswordField("确认新密码", confirmPassword, { confirmPassword = it }, !busy, ImeAction.Done, onSubmit = { submit() })
            Text(
                "修改成功后将退出登录并需要重新登录",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
                modifier = Modifier.padding(top = 4.dp),
            )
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
                        Text("确认修改", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    imeAction: ImeAction,
    onSubmit: () -> Unit = {},
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodyLarge,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }, enabled = enabled) {
                Icon(
                    painter = painterResource(if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                    contentDescription = if (visible) "隐藏密码" else "显示密码",
                    tint = LocalExtraColors.current.secondaryText,
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        modifier = Modifier.fillMaxWidth(),
    )
}
