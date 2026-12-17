package cn.qinzhikeji.fireflyfrp.data

/** 将服务端英文错误详情翻译为中文（与桌面端保持一致）。 */
object ApiErrorMessages {
    private val exact = mapOf(
        "invalid username or password" to "用户名或密码错误",
        "user is disabled" to "账号已被禁用，请联系管理员",
        "username already exists" to "用户名已存在",
        "old password is incorrect" to "原密码不正确",
        "invalid session" to "登录已失效，请重新登录",
        "session expired" to "登录已失效，请重新登录",
        "missing bearer token" to "登录已失效，请重新登录",
        "tunnel not found" to "隧道不存在",
        "user not found" to "用户不存在",
        "not found" to "请求的资源不存在",
        "http tunnels are disabled on this node" to "当前节点已禁用 HTTP 隧道",
        "https tunnels are disabled on this node" to "当前节点已禁用 HTTPS 隧道",
        "invalid tunnel type" to "无效的隧道类型",
        "no free remote port in configured range" to "没有可用的远程端口，请稍后重试",
        "source ip is not trusted" to "来源地址不受信任",
        "invalid json" to "请求格式错误",
        "invalid admin token" to "管理员令牌无效",
        "server url is not configured" to "服务端地址未配置",
        "access token is not configured" to "登录状态未配置，请重新登录",
    )

    private val atMostTunnels = Regex("^at most (\\d+) tunnels per user$", RegexOption.IGNORE_CASE)
    private val atLeastChars = Regex("String should have at least (\\d+) characters", RegexOption.IGNORE_CASE)
    private val atMostChars = Regex("String should have at most (\\d+) characters", RegexOption.IGNORE_CASE)
    private val hasCjk = Regex("[\\u4e00-\\u9fff]")

    fun fallback(statusCode: Int): String = when (statusCode) {
        400 -> "请求参数有误，请检查输入"
        401 -> "登录已失效，请重新登录"
        403 -> "没有权限执行此操作"
        404 -> "请求的资源不存在"
        409 -> "操作冲突，请检查当前状态"
        422 -> "请求参数有误，请检查输入"
        429 -> "请求过于频繁，请稍后重试"
        500 -> "服务器内部错误，请稍后重试或联系管理员"
        502 -> "网关错误，请稍后重试"
        503 -> "服务暂时不可用，请稍后重试"
        else -> "请求失败（$statusCode）"
    }

    fun localize(message: String?, statusCode: Int): String {
        val text = message?.trim().orEmpty()
        if (text.isEmpty()) return fallback(statusCode)
        if (hasCjk.containsMatchIn(text)) return text
        exact[text.lowercase()]?.let { return it }
        atMostTunnels.find(text)?.let { return "每个用户最多创建 ${it.groupValues[1]} 条隧道" }
        atLeastChars.find(text)?.let { return "长度不能少于 ${it.groupValues[1]} 个字符" }
        atMostChars.find(text)?.let { return "长度不能超过 ${it.groupValues[1]} 个字符" }
        val lower = text.lowercase()
        if (lower.startsWith("could not allocate tunnel resource")) return "无法分配隧道资源，请稍后重试"
        if (lower.startsWith("frps admin api unavailable")) return "frps 管理接口不可用，请稍后重试"
        if (text.contains("String should match pattern")) return "用户名格式不正确，需为 3-32 位字母、数字、下划线或短横线"
        if (text.contains("Input should be a valid integer")) return "请输入有效的整数"
        if (text.contains("Field required")) return "请填写必填项"
        if (text.contains("Input should be 'tcp'")) return "无效的隧道类型"
        return fallback(statusCode)
    }
}
