package cn.qinzhikeji.fireflyfrp.engine

import android.content.Context
import cn.qinzhikeji.fireflyfrp.data.ApiClient
import cn.qinzhikeji.fireflyfrp.data.ApiException
import cn.qinzhikeji.fireflyfrp.data.CertInfo
import cn.qinzhikeji.fireflyfrp.data.CertificateTrustStore
import cn.qinzhikeji.fireflyfrp.data.CertificateUntrustedException
import cn.qinzhikeji.fireflyfrp.data.ClientConfig
import cn.qinzhikeji.fireflyfrp.data.SecureStore
import cn.qinzhikeji.fireflyfrp.data.SettingsStore
import cn.qinzhikeji.fireflyfrp.data.TunnelInfo
import cn.qinzhikeji.fireflyfrp.data.UserInfo
import cn.qinzhikeji.fireflyfrp.frpc.FrpcConfig
import cn.qinzhikeji.fireflyfrp.frpc.FrpcExitInfo
import cn.qinzhikeji.fireflyfrp.frpc.FrpcManager
import cn.qinzhikeji.fireflyfrp.metrics.MetricsTracker
import cn.qinzhikeji.fireflyfrp.notify.TunnelNotifications
import cn.qinzhikeji.fireflyfrp.service.TunnelService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

data class TunnelUi(
    val id: String,
    val name: String,
    val type: String,
    val localIp: String,
    val localPort: Int,
    val active: Boolean,
    val publicAddress: String?,
    val trafficBytes: Long,
    val localRunning: Boolean,
    val statusKind: String,
    val statusLabel: String,
    val error: String,
) {
    val localTarget: String get() = "$localIp:$localPort"
}

data class UiEvent(val id: Long, val message: String)

data class AppState(
    val initialized: Boolean = false,
    val authenticated: Boolean = false,
    val username: String = "",
    val serverUrl: String = "",
    val user: UserInfo? = null,
    val tunnels: List<TunnelUi> = emptyList(),
    val connectionError: String = "",
    val event: UiEvent? = null,
    val certPrompt: CertInfo? = null,
    val theme: String = "system",
    val dynamicIslandEnabled: Boolean = true,
    val liveUpdatesSupported: Boolean = false,
    val configError: String? = null,
    val serverUrlVisible: Boolean = true,
    val lockedServerUrl: String = "",
    val lastServerUrl: String = "",
    val lastUsername: String = "",
    val enabledTunnelTypes: List<String> = emptyList(),
    val anyRunning: Boolean = false,
    val sessionUsedBytes: Long = 0,
    val bandwidthBps: Long = 0,
    val remainingBytes: Long = 0,
    val quotaBytes: Long = 0,
    val usedBytes: Long = 0,
    val rateLimitMbps: Int = 0,
    val maxActiveTunnels: Int = 0,
)

private data class AuthSession(
    val serverUrl: String,
    val username: String,
    val token: String,
    val expiresAt: Long,
)

private data class LocalState(
    val exhausted: Boolean = false,
    val error: String = "",
    val starting: Boolean = false,
)

/** 应用级单例：持有会话、轮询后端、管理 frpc 子进程，对应桌面端 Linux 守护进程。 */
object TunnelEngine {
    private lateinit var appContext: Context
    private var config: ClientConfig = ClientConfig()
    private lateinit var settings: SettingsStore
    private lateinit var secure: SecureStore
    private lateinit var trust: CertificateTrustStore
    private lateinit var api: ApiClient
    private lateinit var frpc: FrpcManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state

    private var session: AuthSession? = null
    private var currentUser: UserInfo? = null
    private val local = mutableMapOf<String, LocalState>()
    private var pollJob: Job? = null
    private val metrics = MetricsTracker()
    private var eventId = 0L
    private var pendingEvent: UiEvent? = null
    private var pendingLogin: (suspend () -> Unit)? = null
    private var connectionError = ""
    private var exhaustedNotified = false
    private var serviceRunning = false
    @Volatile
    private var initialized = false
    /** 启动流程内部已消费的退出事件，异步 onFrpcExit 忽略它。 */
    private var handledExitInfo: FrpcExitInfo? = null

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        config = ClientConfig.load(appContext)
        settings = SettingsStore(appContext)
        secure = SecureStore(appContext)
        trust = CertificateTrustStore(appContext, config)
        api = ApiClient(config, trust)
        frpc = FrpcManager(appContext)
        _state.value = AppState(
            theme = settings.theme,
            dynamicIslandEnabled = settings.dynamicIslandEnabled,
            liveUpdatesSupported = TunnelNotifications.isLiveUpdatesSupported(appContext),
            configError = config.loadError,
            serverUrlVisible = config.isServerUrlVisible,
            lockedServerUrl = if (config.lockServerUrl) config.serverUrl else "",
            lastServerUrl = settings.lastServerUrl,
            lastUsername = settings.lastUsername,
        )
        scope.launch {
            mutex.withLock {
                restoreSessionLocked()
                publishLocked()
            }
            _state.update { it.copy(initialized = true) }
            if (session != null) startPolling()
        }
    }

    fun liveUpdatesSupported(): Boolean = TunnelNotifications.isLiveUpdatesSupported(appContext)

    // ---- session restore / polling ----

    private suspend fun restoreSessionLocked() {
        try {
            val server = if (config.lockServerUrl && config.serverUrl.isNotEmpty()) config.serverUrl
            else settings.lastServerUrl.trim().trimEnd('/')
            val username = settings.lastUsername.trim()
            if (server.isEmpty() || username.isEmpty()) return
            val key = SecureStore.accountKey(server, username)
            val raw = secure.loadAuth(key) ?: return
            val json = JSONObject(raw)
            val s = json.optString("serverUrl")
            val u = json.optString("username")
            val t = json.optString("token")
            val exp = json.optLong("expiresAt", 0L)
            if (!s.equals(server, ignoreCase = true) || !u.equals(username, ignoreCase = true) ||
                t.isEmpty() || exp <= System.currentTimeMillis()
            ) {
                secure.clearAuth(key)
                return
            }
            api.setSession(s, t)
            session = AuthSession(s, u, t, exp)
            try {
                refreshUserLocked()
            } catch (_: CertificateUntrustedException) {
                api.clearSession()
                session = null
            } catch (_: ApiException) {
                // 401/403 已在 refreshUserLocked 中处理；其它错误由轮询重试
            }
        } catch (_: Exception) {
            // 忽略损坏的本地会话
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val running = _state.value.anyRunning
                delay(if (running) 1000L else config.pollIntervalSeconds * 1000L)
                mutex.withLock {
                    if (session != null) {
                        try {
                            refreshUserLocked()
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    private suspend fun refreshUserLocked() {
        val s = session ?: return
        api.setSession(s.serverUrl, s.token)
        try {
            val user = api.getUser()
            currentUser = user
            connectionError = ""
            val exhausted = user.trafficRemainingBytes <= 0 || user.status.equals("exhausted", ignoreCase = true)
            if (exhausted) {
                val hadRunning = frpc.anyRunning()
                for (tunnel in user.tunnels) {
                    if (frpc.isRunning(tunnel.id)) frpc.stop(tunnel.id)
                    val st = local.getOrPut(tunnel.id) { LocalState() }
                    local[tunnel.id] = st.copy(exhausted = true, error = "", starting = false)
                }
                for (id in local.keys.toList()) {
                    if (frpc.isRunning(id)) frpc.stop(id)
                    local[id] = (local[id] ?: LocalState()).copy(exhausted = true)
                }
                if (!exhaustedNotified && hadRunning) {
                    pendingEvent = UiEvent(++eventId, "流量已耗尽，隧道已自动关闭，请联系管理员充值。")
                }
                exhaustedNotified = true
            } else {
                exhaustedNotified = false
                for (id in local.keys.toList()) {
                    local[id] = (local[id] ?: LocalState()).copy(exhausted = false)
                }
            }
            if (serviceRunning) {
                metrics.sample(user.tunnels.sumOf { it.trafficInBytes + it.trafficOutBytes })
            }
            publishLocked()
        } catch (e: ApiException) {
            when (e.statusCode) {
                401 -> handleSessionExpiredLocked()
                403 -> handleAccountDisabledLocked()
                else -> {
                    connectionError = e.message ?: "连接中断，正在重试…"
                    publishLocked()
                }
            }
            throw e
        } catch (e: CertificateUntrustedException) {
            throw e
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            connectionError = "连接中断，正在重试…"
            publishLocked()
            throw e
        }
    }

    private fun handleSessionExpiredLocked() {
        stopEverythingLocked(clearAuth = true)
        pendingEvent = UiEvent(++eventId, "登录已失效，请重新登录。")
        publishLocked()
    }

    private fun handleAccountDisabledLocked() {
        stopEverythingLocked(clearAuth = true)
        pendingEvent = UiEvent(++eventId, "账号已被禁用，请联系管理员。")
        publishLocked()
    }

    private fun stopEverythingLocked(clearAuth: Boolean) {
        frpc.stopAll()
        local.clear()
        metrics.reset()
        val s = session
        if (clearAuth && s != null) secure.clearAuth(SecureStore.accountKey(s.serverUrl, s.username))
        api.clearSession()
        session = null
        currentUser = null
        connectionError = ""
        exhaustedNotified = false
        settings.autoStartTunnelIds = emptySet()
    }

    private fun publishLocked() {
        val s = session
        val user = currentUser
        val tunnels = buildTunnels(user)
        val event = pendingEvent
        _state.update {
            it.copy(
                authenticated = s != null,
                username = s?.username ?: "",
                serverUrl = s?.serverUrl ?: "",
                user = user,
                tunnels = tunnels,
                enabledTunnelTypes = user?.enabledTunnelTypes ?: emptyList(),
                anyRunning = tunnels.any { t -> t.localRunning },
                connectionError = connectionError,
                remainingBytes = user?.trafficRemainingBytes ?: 0L,
                quotaBytes = user?.trafficQuotaBytes ?: 0L,
                usedBytes = user?.trafficUsedBytes ?: 0L,
                rateLimitMbps = user?.rateLimitMbps ?: 0,
                maxActiveTunnels = user?.maxActiveTunnels ?: 0,
                sessionUsedBytes = metrics.sessionUsedBytes,
                bandwidthBps = metrics.bandwidthBps,
                theme = settings.theme,
                dynamicIslandEnabled = settings.dynamicIslandEnabled,
                liveUpdatesSupported = TunnelNotifications.isLiveUpdatesSupported(appContext),
                event = event,
            )
        }
    }

    private fun buildTunnels(user: UserInfo?): List<TunnelUi> {
        if (user == null) return emptyList()
        return user.tunnels.map { tunnel ->
            val id = tunnel.id
            val running = frpc.isRunning(id)
            val st = local[id]
            val kind: String
            val label: String
            var error = ""
            when {
                st?.exhausted == true -> {
                    kind = "exhausted"
                    label = "流量已耗尽"
                    error = "流量已耗尽，隧道已自动关闭，请联系管理员充值。"
                }
                running && tunnel.active -> {
                    kind = "online"
                    label = "在线"
                }
                running -> {
                    kind = "starting"
                    label = "连接中"
                }
                !st?.error.isNullOrEmpty() -> {
                    kind = "error"
                    label = "连接断开"
                    error = st?.error.orEmpty()
                }
                tunnel.active -> {
                    kind = "other"
                    label = "其他客户端"
                }
                else -> {
                    kind = "closed"
                    label = "隧道已关闭"
                }
            }
            TunnelUi(
                id = id,
                name = tunnel.name,
                type = tunnel.type,
                localIp = tunnel.localIp,
                localPort = tunnel.localPort,
                active = tunnel.active,
                publicAddress = tunnel.publicAddress,
                trafficBytes = tunnel.trafficInBytes + tunnel.trafficOutBytes,
                localRunning = running,
                statusKind = kind,
                statusLabel = label,
                error = error,
            )
        }
    }

    // ---- auth ----

    suspend fun login(server: String, username: String, password: String, remember: Boolean) =
        withContext(Dispatchers.IO) { loginImpl(server, username, password, remember) }

    private suspend fun loginImpl(server: String, username: String, password: String, remember: Boolean) {
        val effective = config.effectiveServerUrl(server)
        if (effective.isEmpty() || !ClientConfig.isValidServerUrl(effective)) {
            emitEvent("请输入有效的服务端地址（http:// 或 https://）。")
            return
        }
        if (username.isBlank()) { emitEvent("请输入用户名。"); return }
        if (password.isEmpty()) { emitEvent("请输入密码。"); return }
        mutex.withLock {
            try {
                doLoginLocked(effective, username.trim(), password, remember)
            } catch (e: CertificateUntrustedException) {
                pendingLogin = {
                    mutex.withLock { doLoginLocked(effective, username.trim(), password, remember) }
                }
                _state.update { it.copy(certPrompt = e.info) }
            } catch (e: ApiException) {
                emitEvent(e.message ?: "登录失败")
            }
        }
    }

    private suspend fun doLoginLocked(server: String, username: String, password: String, remember: Boolean) {
        val resp = api.login(server, username, password)
        val auth = AuthSession(server, username, resp.accessToken, resp.expiresAt)
        val key = SecureStore.accountKey(server, username)
        if (remember) {
            val json = JSONObject()
                .put("serverUrl", server)
                .put("username", username)
                .put("token", resp.accessToken)
                .put("expiresAt", resp.expiresAt)
            secure.saveAuth(key, json.toString())
        } else {
            secure.clearAuth(key)
        }
        settings.lastServerUrl = server
        settings.lastUsername = username
        api.setSession(server, resp.accessToken)
        session = auth
        currentUser = null
        local.clear()
        connectionError = ""
        pendingEvent = null
        exhaustedNotified = false
        try {
            refreshUserLocked()
        } catch (_: ApiException) {
        }
        publishLocked()
        startPolling()
    }

    suspend fun register(server: String, username: String, password: String, remember: Boolean) =
        withContext(Dispatchers.IO) { registerImpl(server, username, password, remember) }

    private suspend fun registerImpl(server: String, username: String, password: String, remember: Boolean) {
        val effective = config.effectiveServerUrl(server)
        if (effective.isEmpty() || !ClientConfig.isValidServerUrl(effective)) {
            emitEvent("请输入有效的服务端地址（http:// 或 https://）。")
            return
        }
        val user = username.trim()
        if (!Regex("^[A-Za-z0-9_-]{3,32}$").matches(user)) {
            emitEvent("用户名需为 3-32 位字母、数字、下划线或短横线。")
            return
        }
        if (password.length !in 8..72) { emitEvent("密码长度需为 8-72 位。"); return }
        mutex.withLock {
            try {
                api.register(effective, user, password)
                doLoginLocked(effective, user, password, remember)
            } catch (e: CertificateUntrustedException) {
                pendingLogin = {
                    mutex.withLock {
                        api.register(effective, user, password)
                        doLoginLocked(effective, user, password, remember)
                    }
                }
                _state.update { it.copy(certPrompt = e.info) }
            } catch (e: ApiException) {
                emitEvent(e.message ?: "注册失败")
            }
        }
    }

    suspend fun confirmCertificate() = withContext(Dispatchers.IO) { confirmCertificateImpl() }

    private suspend fun confirmCertificateImpl() {
        val info = _state.value.certPrompt ?: return
        trust.trust(info)
        _state.update { it.copy(certPrompt = null) }
        val retry = pendingLogin
        pendingLogin = null
        if (retry != null) {
            try {
                retry()
            } catch (e: CertificateUntrustedException) {
                _state.update { it.copy(certPrompt = e.info) }
            }
        }
    }

    fun rejectCertificate() {
        pendingLogin = null
        _state.update { it.copy(certPrompt = null) }
    }

    suspend fun logout() = withContext(Dispatchers.IO) { logoutImpl() }

    private suspend fun logoutImpl() {
        mutex.withLock {
            val s = session
            if (s != null) {
                runCatching { api.logout() }
                secure.clearAuth(SecureStore.accountKey(s.serverUrl, s.username))
            }
            stopEverythingLocked(clearAuth = false)
            pendingEvent = null
            publishLocked()
        }
    }

    suspend fun changePassword(oldPassword: String, newPassword: String): String? =
        withContext(Dispatchers.IO) { changePasswordImpl(oldPassword, newPassword) }

    private suspend fun changePasswordImpl(oldPassword: String, newPassword: String): String? {
        if (oldPassword.isEmpty()) return "请输入原密码。"
        if (newPassword.length !in 8..72) return "新密码长度需为 8-72 位。"
        if (newPassword == oldPassword) return "新密码不能与原密码相同。"
        mutex.withLock {
            if (session == null) return "请先登录。"
            return try {
                api.changePassword(oldPassword, newPassword)
                stopEverythingLocked(clearAuth = true)
                pendingEvent = UiEvent(++eventId, "密码已修改，请重新登录。")
                publishLocked()
                null
            } catch (e: ApiException) {
                e.message ?: "修改密码失败"
            } catch (e: Exception) {
                e.message ?: "修改密码失败"
            }
        }
    }

    // ---- tunnels ----

    fun needsConfirmation(tunnelId: String): Boolean {
        val tunnel = currentUser?.tunnels?.find { it.id == tunnelId } ?: return true
        val stored = secure.loadTunnelConfig(tunnelId)
        return tunnel.active || stored.isNullOrEmpty()
    }

    fun confirmationMessage(tunnelId: String): String {
        val tunnel = currentUser?.tunnels?.find { it.id == tunnelId }
        return if (tunnel?.active == true) {
            "该隧道正在其他客户端运行。继续将重置令牌并断开其他客户端，是否继续？"
        } else {
            "本机没有该隧道的启动配置，将重置令牌并获取新配置，旧令牌会立即失效。是否继续？"
        }
    }

    suspend fun startTunnel(tunnelId: String, force: Boolean = false): Boolean =
        withContext(Dispatchers.IO) { mutex.withLock { startTunnelLocked(tunnelId, force) } }

    private suspend fun startTunnelLocked(tunnelId: String, force: Boolean): Boolean {
        try {
            var user = currentUser
            if (user == null) {
                try { refreshUserLocked() } catch (_: Exception) {}
                user = currentUser
            }
            val tunnel = user?.tunnels?.find { it.id == tunnelId }
            if (user == null || tunnel == null) {
                emitEvent("找不到隧道。")
                return false
            }
            if (user.trafficRemainingBytes <= 0) {
                emitEvent("流量不足，请联系管理员充值。")
                return false
            }
            if (!user.enabledTunnelTypes.contains(tunnel.type.lowercase(Locale.ROOT))) {
                emitEvent("该节点已禁用 ${tunnel.type.uppercase(Locale.ROOT)} 隧道。")
                return false
            }
            if (frpc.isRunning(tunnelId)) return true
            val stored = secure.loadTunnelConfig(tunnelId)
            val activeElsewhere = tunnel.active
            val needsRotate = force || activeElsewhere || stored.isNullOrEmpty()
            if (needsRotate && !force) {
                emitEvent(if (activeElsewhere) "该隧道正在其他客户端运行，请确认后再启动。" else "本机没有该隧道的启动配置，请确认后再启动。")
                return false
            }
            var config = if (needsRotate || stored.isNullOrEmpty()) rotateAndSaveLocked(tunnelId) else stored!!
            var attempt = 0
            while (true) {
                val previous = local[tunnelId] ?: LocalState()
                local[tunnelId] = previous.copy(exhausted = false, error = "", starting = true)
                val exitRef = AtomicReference<FrpcExitInfo?>(null)
                try {
                    frpc.start(tunnelId, config) { info ->
                        exitRef.set(info)
                        onFrpcExit(info)
                    }
                } catch (e: Exception) {
                    local[tunnelId] = LocalState(starting = false, error = e.message ?: "启动失败")
                    publishLocked()
                    return false
                }
                settings.autoStartTunnelIds = settings.autoStartTunnelIds + tunnelId
                publishLocked()
                TunnelService.start(appContext)

                var active = false
                var sessionLost = false
                for (i in 0 until 20) {
                    if (!frpc.isRunning(tunnelId)) break
                    if (local[tunnelId]?.exhausted == true) break
                    try {
                        val updated = api.getUser()
                        currentUser = updated
                        if (updated.tunnels.find { it.id == tunnelId }?.active == true) {
                            active = true
                            break
                        }
                    } catch (e: ApiException) {
                        if (e.statusCode == 401) { handleSessionExpiredLocked(); sessionLost = true; break }
                        if (e.statusCode == 403) { handleAccountDisabledLocked(); sessionLost = true; break }
                    } catch (_: Exception) {
                    }
                    delay(500)
                }
                val stateNow = local[tunnelId] ?: LocalState()
                local[tunnelId] = stateNow.copy(starting = false)
                if (stateNow.exhausted) {
                    frpc.stop(tunnelId)
                    publishLocked()
                    return false
                }
                if (active) {
                    local[tunnelId] = LocalState(exhausted = false, error = "", starting = false)
                    try { refreshUserLocked() } catch (_: Exception) {}
                    publishLocked()
                    return true
                }
                // frpc 可能刚退出，等退出回调把日志摘要写入（进程退出线程有约 150ms 延迟）
                if (!sessionLost && exitRef.get() == null && !frpc.isRunning(tunnelId)) {
                    for (j in 0 until 8) {
                        if (exitRef.get() != null) break
                        delay(100)
                    }
                }
                val exit = exitRef.get()
                if (!sessionLost && attempt == 0 && exit != null) {
                    val notice = FrpcConfig.friendlyExitNotice(exit.logTail)
                    // 返回空串表示令牌无效/隧道不存在：通常是本机保存的启动配置已过期
                    if (notice != null && notice.isEmpty()) {
                        handledExitInfo = exit
                        frpc.stop(tunnelId)
                        try {
                            currentUser = api.getUser()
                        } catch (_: Exception) {
                        }
                        val fresh = currentUser?.tunnels?.find { it.id == tunnelId }
                        if (fresh?.active == true) {
                            // 当前确实有其他客户端在运行，不能静默接管
                            local[tunnelId] = LocalState(starting = false, error = "")
                            settings.autoStartTunnelIds = settings.autoStartTunnelIds - tunnelId
                            emitEvent("该隧道正在其他客户端运行，请确认后再启动。")
                            publishLocked()
                            return false
                        }
                        // 无人在线，说明只是本机配置过期：清理旧配置并重新获取令牌后再试一次
                        secure.deleteTunnelConfig(tunnelId)
                        config = rotateAndSaveLocked(tunnelId)
                        attempt++
                        continue
                    }
                }
                if (frpc.isRunning(tunnelId)) frpc.stop(tunnelId)
                local[tunnelId] = LocalState(error = if (stateNow.error.isNotEmpty()) stateNow.error else "隧道未上线，请查看 frpc 日志。")
                settings.autoStartTunnelIds = settings.autoStartTunnelIds - tunnelId
                publishLocked()
                return false
            }
        } catch (e: ApiException) {
            emitEvent(e.message ?: "启动失败")
            publishLocked()
            return false
        } catch (e: CertificateUntrustedException) {
            emitEvent("服务器证书不受信任，请重新登录。")
            publishLocked()
            return false
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            emitEvent(e.message ?: "启动失败")
            publishLocked()
            return false
        }
    }

    private suspend fun rotateAndSaveLocked(tunnelId: String): String {
        val result = api.rotateTunnelToken(tunnelId)
        if (result.frpcConfig.isEmpty()) throw ApiException(0, "服务端没有返回 frpc 配置")
        secure.saveTunnelConfig(tunnelId, result.frpcConfig)
        return result.frpcConfig
    }

    suspend fun takeoverTunnel(tunnelId: String): Boolean = startTunnel(tunnelId, force = true)

    suspend fun stopTunnel(tunnelId: String) = withContext(Dispatchers.IO) { stopTunnelImpl(tunnelId) }

    private suspend fun stopTunnelImpl(tunnelId: String) {
        mutex.withLock {
            frpc.stop(tunnelId)
            local[tunnelId] = LocalState(starting = false, error = "")
            settings.autoStartTunnelIds = settings.autoStartTunnelIds - tunnelId
            try { refreshUserLocked() } catch (_: Exception) {}
            publishLocked()
        }
    }

    suspend fun stopAllTunnels() = withContext(Dispatchers.IO) { stopAllTunnelsImpl() }

    private suspend fun stopAllTunnelsImpl() {
        mutex.withLock {
            frpc.stopAll()
            for (id in local.keys.toList()) local[id] = LocalState(starting = false, error = "")
            settings.autoStartTunnelIds = emptySet()
            try { refreshUserLocked() } catch (_: Exception) {}
            publishLocked()
        }
    }

    suspend fun createTunnel(type: String, name: String, localIp: String, localPort: Int): String? =
        withContext(Dispatchers.IO) { createTunnelImpl(type, name, localIp, localPort) }

    private suspend fun createTunnelImpl(type: String, name: String, localIp: String, localPort: Int): String? {
        if (name.isBlank() || name.length > 64) return "请输入隧道名称（1-64 个字符）。"
        if (localPort !in 1..65535) return "请输入有效的本地端口（1-65535）。"
        val ip = localIp.trim().ifEmpty { "127.0.0.1" }
        mutex.withLock {
            return try {
                val result = api.createTunnel(type, name.trim(), ip, localPort)
                if (result.frpcConfig.isNotEmpty()) secure.saveTunnelConfig(result.tunnel.id, result.frpcConfig)
                refreshUserLocked()
                publishLocked()
                null
            } catch (e: ApiException) {
                e.message ?: "创建失败"
            } catch (e: Exception) {
                e.message ?: "创建失败"
            }
        }
    }

    suspend fun editTunnel(
        tunnelId: String,
        name: String?,
        localIp: String?,
        localPort: Int?,
    ): String? = withContext(Dispatchers.IO) {
        editTunnelImpl(tunnelId, name, localIp, localPort)
    }

    private suspend fun editTunnelImpl(
        tunnelId: String,
        name: String?,
        localIp: String?,
        localPort: Int?,
    ): String? {
        if (name != null && (name.isBlank() || name.length > 64)) return "请输入隧道名称（1-64 个字符）。"
        if (localPort != null && localPort !in 1..65535) return "请输入有效的本地端口（1-65535）。"
        mutex.withLock {
            var stoppedForEdit = false
            return try {
                val tunnel = currentUser?.tunnels?.find { it.id == tunnelId }
                val ip = localIp?.trim()?.ifEmpty { "127.0.0.1" }
                val endpointChanged = tunnel != null && (
                    (ip != null && ip != tunnel.localIp) ||
                        (localPort != null && localPort != tunnel.localPort)
                    )
                val wasRunning = frpc.isRunning(tunnelId)
                // 仅修改本地目标时才需要先停止（令牌会重置）；只改名称时保持隧道运行
                if (wasRunning && endpointChanged) {
                    frpc.stop(tunnelId)
                    stoppedForEdit = true
                }
                val result = api.updateTunnel(tunnelId, name?.trim(), ip, localPort)
                result.frpcConfig?.let { secure.saveTunnelConfig(tunnelId, it) }
                try { refreshUserLocked() } catch (_: Exception) {}
                if (stoppedForEdit && session != null) {
                    val exhausted = currentUser?.let { it.trafficRemainingBytes <= 0 || it.status.equals("exhausted", true) } == true
                    if (exhausted) {
                        publishLocked()
                    } else {
                        startTunnelLocked(tunnelId, force = false)
                    }
                } else {
                    publishLocked()
                }
                null
            } catch (e: ApiException) {
                if (stoppedForEdit && session != null && !frpc.isRunning(tunnelId)) {
                    runCatching { startTunnelLocked(tunnelId, force = false) }
                }
                e.message ?: "保存失败"
            } catch (e: Exception) {
                if (stoppedForEdit && session != null && !frpc.isRunning(tunnelId)) {
                    runCatching { startTunnelLocked(tunnelId, force = false) }
                }
                e.message ?: "保存失败"
            }
        }
    }

    suspend fun deleteTunnel(tunnelId: String): String? = withContext(Dispatchers.IO) { deleteTunnelImpl(tunnelId) }

    private suspend fun deleteTunnelImpl(tunnelId: String): String? {
        mutex.withLock {
            return try {
                frpc.stop(tunnelId)
                api.deleteTunnel(tunnelId)
                secure.deleteTunnelConfig(tunnelId)
                local.remove(tunnelId)
                settings.autoStartTunnelIds = settings.autoStartTunnelIds - tunnelId
                try { refreshUserLocked() } catch (_: Exception) {}
                publishLocked()
                null
            } catch (e: ApiException) {
                e.message ?: "删除失败"
            } catch (e: Exception) {
                e.message ?: "删除失败"
            }
        }
    }

    // ---- frpc exit ----

    private fun onFrpcExit(info: FrpcExitInfo) {
        scope.launch {
            mutex.withLock {
                if (info === handledExitInfo) {
                    handledExitInfo = null
                    return@withLock
                }
                val st = local[info.tunnelId] ?: LocalState()
                if (st.exhausted) return@withLock
                val notice = FrpcConfig.friendlyExitNotice(info.logTail)
                val error = if (notice != null) {
                    notice
                } else {
                    val tail = info.logTail.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
                    val lower = tail.lowercase(Locale.ROOT)
                    val looksError = info.exitCode != 0 || listOf("error", "fail", "panic", "fatal").any { lower.contains(it) }
                    when {
                        tail.isNotEmpty() && looksError -> "frpc 异常退出：$tail"
                        looksError -> "frpc 异常退出（代码 ${info.exitCode}）"
                        else -> ""
                    }
                }
                local[info.tunnelId] = st.copy(starting = false, error = error)
                settings.autoStartTunnelIds = settings.autoStartTunnelIds - info.tunnelId
                try { refreshUserLocked() } catch (_: Exception) {}
                publishLocked()
            }
        }
    }

    // ---- service callbacks ----

    fun onServiceStarted() {
        if (serviceRunning) return
        serviceRunning = true
        metrics.reset()
        _state.update { it.copy(sessionUsedBytes = 0L, bandwidthBps = 0L) }
    }

    fun onServiceStopped() {
        serviceRunning = false
        metrics.reset()
        _state.update { it.copy(sessionUsedBytes = 0L, bandwidthBps = 0L) }
    }

    suspend fun onServiceRestarted() = withContext(Dispatchers.IO) { onServiceRestartedImpl() }

    private suspend fun onServiceRestartedImpl() {
        while (!_state.value.initialized) delay(50)
        mutex.withLock {
            if (session == null) {
                restoreSessionLocked()
                publishLocked()
            }
            if (session != null) {
                startPolling()
                for (id in settings.autoStartTunnelIds.toList()) {
                    if (!frpc.isRunning(id)) startTunnelLocked(id, force = false)
                }
            }
        }
    }

    suspend fun refreshNow() = withContext(Dispatchers.IO) { refreshNowImpl() }

    private suspend fun refreshNowImpl() {
        mutex.withLock {
            try {
                refreshUserLocked()
            } catch (_: Exception) {
            }
        }
    }

    // ---- misc setters ----

    fun setTheme(theme: String) {
        val value = if (theme == "light" || theme == "dark") theme else "system"
        settings.theme = value
        _state.update { it.copy(theme = value) }
    }

    fun setDynamicIslandEnabled(enabled: Boolean) {
        settings.dynamicIslandEnabled = enabled
        _state.update { it.copy(dynamicIslandEnabled = enabled) }
    }

    /** 返回 true 表示需要弹出首次登录的电池管理提示（同时记住已展示）。 */
    fun consumeBatteryTip(): Boolean {
        if (settings.batteryTipShown) return false
        settings.batteryTipShown = true
        return true
    }

    private fun emitEvent(message: String) {
        pendingEvent = UiEvent(++eventId, message)
        publishLocked()
    }

    fun clearEvent(id: Long) {
        if (pendingEvent?.id == id) {
            pendingEvent = null
            _state.update { it.copy(event = null) }
        }
    }
}

