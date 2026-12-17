package cn.qinzhikeji.fireflyfrp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.qinzhikeji.fireflyfrp.R
import cn.qinzhikeji.fireflyfrp.data.CertInfo
import cn.qinzhikeji.fireflyfrp.data.CertificateTrustStore
import cn.qinzhikeji.fireflyfrp.engine.AppState
import cn.qinzhikeji.fireflyfrp.engine.TunnelEngine
import cn.qinzhikeji.fireflyfrp.ui.theme.FireflyFrpTheme
import cn.qinzhikeji.fireflyfrp.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch

@Composable
fun AppRoot() {
    val state by TunnelEngine.state.collectAsStateWithLifecycle()
    FireflyFrpTheme(state.theme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val context = LocalContext.current
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { }
            LaunchedEffect(Unit) {
                val missing = mutableListOf<String>()
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    missing.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                // Android 17 起访问局域网/回环地址（含 10.0.2.2 等内网服务端）需要本地网络权限
                if (Build.VERSION.SDK_INT >= 37 &&
                    ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED
                ) {
                    missing.add(LOCAL_NETWORK_PERMISSION)
                }
                if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
            }
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    !state.initialized -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    !state.authenticated -> LoginScreen(state)
                    else -> MainScaffold(state)
                }
                state.certPrompt?.let { info -> CertPromptDialog(info) }
            }
        }
    }
}

@Composable
private fun CertPromptDialog(info: CertInfo) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    AlertDialog(
        onDismissRequest = { TunnelEngine.rejectCertificate() },
        title = {
            Text("服务器证书不受信任", style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CertLine("主机", info.host)
                if (info.subject.isNotEmpty()) CertLine("主题", info.subject)
                if (info.issuer.isNotEmpty()) CertLine("颁发者", info.issuer)
                if (info.notBefore.isNotEmpty() || info.notAfter.isNotEmpty()) {
                    CertLine("有效期", "${info.notBefore} 至 ${info.notAfter}")
                }
                CertLine("SHA-256", CertificateTrustStore.formatFingerprint(info.sha256))
                if (info.error.isNotEmpty()) CertLine("问题", info.error)
                Text(
                    "信任后会记住此证书，后续连接将自动信任。请仅在确认服务器身份时继续。",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { scope.launch { TunnelEngine.confirmCertificate() } }) {
                Text("信任并继续")
            }
        },
        dismissButton = {
            TextButton(onClick = { TunnelEngine.rejectCertificate() }) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun CertLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalExtraColors.current.secondaryText)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PasswordInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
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
        keyboardActions = KeyboardActions(onDone = { onImeAction() }, onGo = { onImeAction() }, onNext = { onImeAction() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun LoginScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var registerMode by rememberSaveable { mutableStateOf(false) }
    var serverUrl by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var rememberLogin by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.lastServerUrl, state.lastUsername) {
        if (serverUrl.isEmpty()) serverUrl = state.lastServerUrl
        if (username.isEmpty()) username = state.lastUsername
    }
    LaunchedEffect(state.event?.id) {
        val event = state.event
        if (event != null) {
            errorMessage = event.message
            TunnelEngine.clearEvent(event.id)
        }
    }
    LaunchedEffect(state.configError) {
        state.configError?.let { errorMessage = it }
    }

    fun submit() {
        if (busy) return
        errorMessage = null
        val server = if (state.serverUrlVisible) serverUrl.trim() else ""
        val user = username.trim()
        if (state.serverUrlVisible && server.isEmpty()) {
            errorMessage = "请输入有效的服务端地址（http:// 或 https://）。"
            return
        }
        if (user.isEmpty()) { errorMessage = "请输入用户名。"; return }
        if (password.isEmpty()) { errorMessage = "请输入密码。"; return }
        if (registerMode && password != confirmPassword) {
            errorMessage = "两次输入的密码不一致。"
            return
        }
        busy = true
        statusText = if (registerMode) "正在注册…" else "正在登录…"
        scope.launch {
            try {
                if (registerMode) TunnelEngine.register(server, user, password, rememberLogin)
                else TunnelEngine.login(server, user, password, rememberLogin)
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 56.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("FireflyFrp", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(20.dp))
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, extra.border),
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.serverUrlVisible) {
                    FieldLabel("服务端地址")
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        placeholder = { Text("https://api.example.com", style = MaterialTheme.typography.bodyLarge) },
                        singleLine = true,
                        enabled = !busy,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                FieldLabel("用户名")
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    singleLine = true,
                    enabled = !busy,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(2.dp))
                PasswordInput(
                    value = password,
                    onValueChange = { password = it },
                    label = "密码",
                    enabled = !busy,
                    imeAction = if (registerMode) ImeAction.Next else ImeAction.Go,
                    onImeAction = { if (!registerMode) submit() },
                )
                if (registerMode) {
                    Spacer(Modifier.height(2.dp))
                    PasswordInput(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = "确认密码",
                        enabled = !busy,
                        imeAction = ImeAction.Go,
                        onImeAction = { submit() },
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !busy) { rememberLogin = !rememberLogin },
                ) {
                    Checkbox(checked = rememberLogin, onCheckedChange = { rememberLogin = it }, enabled = !busy)
                    Text("保存登录状态", style = MaterialTheme.typography.bodyMedium)
                }
                errorMessage?.let { ErrorText(it) }
                if (statusText.isNotEmpty()) {
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = extra.secondaryText)
                }
                Button(
                    onClick = { submit() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(if (registerMode) "注册并登录" else "登录", style = MaterialTheme.typography.labelLarge)
                    }
                }
                TextButton(
                    onClick = {
                        registerMode = !registerMode
                        errorMessage = null
                        confirmPassword = ""
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp),
                    enabled = !busy,
                ) {
                    Text(
                        if (registerMode) "已有账号？返回登录" else "没有账号？立即注册",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MainScaffold(state: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showBatteryTip by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // 首次登录后提醒一次后台耗电设置
        if (TunnelEngine.consumeBatteryTip()) showBatteryTip = true
    }
    if (showBatteryTip) {
        AlertDialog(
            onDismissRequest = { showBatteryTip = false },
            title = { Text("后台运行设置", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "为避免系统清理后台导致隧道断开，建议在电池管理中将 FireflyFrp 设置为“允许后台耗电”。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBatteryTip = false
                    openBatteryOptimizationSettings(context)
                }) { Text("前往") }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryTip = false }) { Text("取消") }
            },
        )
    }
    LaunchedEffect(state.event?.id) {
        val event = state.event
        if (event != null) {
            snackbarHostState.showSnackbar(event.message)
            TunnelEngine.clearEvent(event.id)
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (fadeIn(tween(durationMillis = 200)) +
                            slideInHorizontally(tween(durationMillis = 260)) { width ->
                                if (forward) width / 12 else -width / 12
                            }) togetherWith fadeOut(tween(durationMillis = 140))
                    },
                    label = "tabContent",
                ) { target ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (target == 0) {
                            TunnelsTab(state, snackbarHostState)
                        } else {
                            ProfileTab(state, snackbarHostState)
                        }
                    }
                }
            }
        }
        // 悬浮液态玻璃标签栏：位于内容之上，内容可从其下方滚过
        FloatingGlassTabBar(
            selectedIndex = tab,
            onSelect = { index -> if (index != tab) tab = index },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 10.dp)
                .fillMaxWidth(),
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
        )
    }
}
