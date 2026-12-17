package cn.qinzhikeji.fireflyfrp.frpc

import java.util.Locale

object FrpcConfig {
    /** 让 frpc 在登录失败时直接退出，UI 可立即展示流量不足/令牌失效等错误。 */
    fun ensureLoginFailExit(config: String): String {
        if (config.contains("loginFailExit")) return config
        val index = config.indexOf("[[proxies]]")
        return if (index < 0) {
            "loginFailExit = true\n$config"
        } else {
            config.substring(0, index) + "loginFailExit = true\n\n" + config.substring(index)
        }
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
        return if (reason.isNotEmpty()) "隧道登录被服务器拒绝：$reason" else "隧道登录被服务器拒绝。"
    }
}
