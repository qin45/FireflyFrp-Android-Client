package cn.qinzhikeji.fireflyfrp.frpc

import java.net.InetAddress
import java.util.Locale

object FrpcConfig {
    private val SERVER_ADDR = Regex("(?m)^(\\s*serverAddr\\s*=\\s*)\"([^\"]*)\"\\s*$")
    private val LOCAL_IP = Regex("(?m)^(\\s*localIP\\s*=\\s*)\"([^\"]*)\"\\s*$")
    private val TLS_SERVER_NAME = Regex("(?m)^\\s*transport\\.tls\\.serverName\\s*=")

    /** 让 frpc 在登录失败时直接退出，UI 可立即展示流量不足/令牌失效等错误。 */
    fun ensureLoginFailExit(config: String): String {
        if (config.contains("loginFailExit")) return config
        return insertTopLevelLine(config, "loginFailExit = true")
    }

    /**
     * Android 内置的 frpc 是 CGO_ENABLED=0 的静态 Linux 二进制，Go 的纯 Go DNS 解析器
     * 读不到 Android netd 的 DNS 配置，会去连接 127.0.0.1:53 导致域名解析失败。
     * 启动前用 Android 系统解析器把 serverAddr / localIP 中的域名替换成 IP，
     * 并将原始域名写入 transport.tls.serverName，保证 TLS 证书校验仍按域名进行。
     */
    fun prepareForAndroid(
        config: String,
        resolver: (String) -> List<String> = ::resolveWithSystem,
    ): String {
        var result = ensureLoginFailExit(config)
        var replacedServerHost: String? = null

        result = SERVER_ADDR.replace(result) { match ->
            val prefix = match.groupValues[1]
            val host = match.groupValues[2].trim()
            if (host.isEmpty() || isIpLiteral(host)) {
                match.value
            } else {
                val ip = resolveHost(host, resolver)
                if (ip == null) {
                    match.value
                } else {
                    replacedServerHost = host
                    "$prefix\"$ip\""
                }
            }
        }

        val serverHost = replacedServerHost
        if (serverHost != null && !TLS_SERVER_NAME.containsMatchIn(result)) {
            result = insertTopLevelLine(result, "transport.tls.serverName = \"${escapeToml(serverHost)}\"")
        }

        result = LOCAL_IP.replace(result) { match ->
            val prefix = match.groupValues[1]
            val value = match.groupValues[2].trim()
            if (value.isEmpty() || isIpLiteral(value)) {
                match.value
            } else {
                val ip = resolveHost(value, resolver)
                if (ip == null) match.value else "$prefix\"$ip\""
            }
        }
        return result
    }

    private fun resolveWithSystem(host: String): List<String> =
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }

    private fun resolveHost(host: String, resolver: (String) -> List<String>): String? {
        val addresses = try {
            resolver(host)
        } catch (_: Exception) {
            return null
        }
        if (addresses.isEmpty()) return null
        // 优先 IPv4，避免目标只监听 IPv4 或 IPv6 路由不可达
        return addresses.firstOrNull { !it.contains(':') } ?: addresses.first()
    }

    private fun isIpLiteral(value: String): Boolean {
        val v = value.trim()
        if (v.contains(':')) return true
        val parts = v.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } && part.toInt() in 0..255
        }
    }

    private fun escapeToml(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    /** 在第一个表头（[xxx] / [[proxies]]）之前插入顶层配置项。 */
    private fun insertTopLevelLine(config: String, line: String): String {
        val lines = config.lines().toMutableList()
        val index = lines.indexOfFirst { it.trimStart().startsWith("[") }
        if (index >= 0) {
            lines.add(index, line)
        } else {
            if (lines.isNotEmpty() && lines.last().isEmpty()) lines.add(lines.size - 1, line) else lines.add(line)
        }
        return lines.joinToString("\n")
    }

    /**
     * 将 frpc 的服务端登录拒绝日志转为中文提示。
     * 返回 null 表示不是登录拒绝；返回空字符串表示令牌失效（通常已被其他客户端接管），按正常断开处理。
     */
    fun friendlyExitNotice(logText: String): String? {
        if (logText.isEmpty()) return null
        val marker = "login to the server failed:"
        val index = logText.lowercase(Locale.ROOT).lastIndexOf(marker)
        if (index < 0) return null
        var reason = logText.substring(index + marker.length).lineSequence().firstOrNull()?.trim().orEmpty()
        val suffixIndex = reason.lowercase(Locale.ROOT).indexOf(". with loginfailexit enabled")
        if (suffixIndex >= 0) reason = reason.substring(0, suffixIndex).trim()
        val lower = reason.lowercase(Locale.ROOT)
        if (lower.contains("invalid tunnel token") || lower.contains("unknown tunnel")) return ""
        if (lower.contains("traffic exhausted")) return "流量已耗尽，隧道已自动关闭，请联系管理员充值。"
        if (lower.contains("user is disabled")) return "账号已被禁用，请联系管理员。"
        if (lower.startsWith("at most ")) return "同时开启的隧道数量已达上限。"
        // 以下其实是网络/DNS 错误，被 frpc 归入了 login failed，不应提示为“服务器拒绝”
        if (lower.contains("lookup ") || lower.contains("no such host") || lower.contains("server misbehaving")) {
            return "无法解析服务器地址，请检查网络或服务端配置。"
        }
        if (
            lower.contains("connection refused") || lower.contains("i/o timeout") ||
            lower.contains("no route to host") || lower.contains("network is unreachable") ||
            lower.contains("connection reset") || lower.contains("broken pipe") ||
            lower.contains("dial tcp") || lower.contains("dial udp")
        ) {
            return "无法连接服务器，请检查网络或服务端地址。"
        }
        return if (reason.isNotEmpty()) "隧道登录被服务器拒绝：$reason" else "隧道登录被服务器拒绝。"
    }
}
