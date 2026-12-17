package cn.qinzhikeji.fireflyfrp.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class ApiException(val statusCode: Int, message: String) : Exception(message)

class CertificateUntrustedException(val info: CertInfo) : Exception("服务器证书不受信任")

data class UserInfo(
    val id: Long = 0,
    val username: String = "",
    val trafficQuotaBytes: Long = 0,
    val trafficUsedBytes: Long = 0,
    val trafficRemainingBytes: Long = 0,
    val rateLimitMbps: Int = 0,
    val status: String = "",
    val maxTunnels: Int = 0,
    val maxActiveTunnels: Int = 0,
    val enabledTunnelTypes: List<String> = emptyList(),
    val tunnels: List<TunnelInfo> = emptyList(),
)

data class TunnelInfo(
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val localIp: String = "",
    val localPort: Int = 0,
    val remotePort: Int? = null,
    val subdomain: String? = null,
    val domain: String? = null,
    val publicAddress: String? = null,
    val status: String = "",
    val active: Boolean = false,
    val trafficInBytes: Long = 0,
    val trafficOutBytes: Long = 0,
) {
    val localTarget: String get() = "$localIp:$localPort"
}

data class AuthResponse(val accessToken: String, val expiresAt: Long, val user: UserInfo)

data class CreateTunnelResult(val tunnel: TunnelInfo, val frpcConfig: String)

data class UpdateTunnelResult(val tunnel: TunnelInfo, val frpcConfig: String?)

data class RotateTokenResult(val token: String, val frpcConfig: String)

class ApiClient(private val config: ClientConfig, private val trustStore: CertificateTrustStore) {
    private var serverUrl: String = ""
    private var token: String? = null
    private val untrustedHolder = ThreadLocal<ByteArray?>()

    fun setSession(serverUrl: String, token: String) {
        this.serverUrl = serverUrl.trim().trimEnd('/')
        this.token = token
    }

    fun clearSession() {
        token = null
    }

    suspend fun login(serverUrl: String, username: String, password: String): AuthResponse {
        val json = JSONObject()
            .put("username", username)
            .put("password", password)
        val data = request("POST", "/api/v1/auth/login", json, requireAuth = false, baseUrl = serverUrl) ?: JSONObject()
        return AuthResponse(
            accessToken = data.optString("access_token", ""),
            expiresAt = parseUtcMillis(data.optString("expires_at", "")),
            user = parseUser(data.optJSONObject("user") ?: JSONObject()),
        )
    }

    suspend fun register(serverUrl: String, username: String, password: String) {
        val json = JSONObject().put("username", username).put("password", password)
        request("POST", "/api/v1/auth/register", json, requireAuth = false, baseUrl = serverUrl)
    }

    suspend fun getUser(): UserInfo {
        val data = request("GET", "/api/v1/user", null, requireAuth = true) ?: JSONObject()
        return parseUserInfo(data)
    }

    suspend fun changePassword(oldPassword: String, newPassword: String) {
        val json = JSONObject().put("old_password", oldPassword).put("new_password", newPassword)
        request("POST", "/api/v1/auth/password", json, requireAuth = true)
    }

    suspend fun logout() {
        try {
            request("POST", "/api/v1/auth/logout", null, requireAuth = true)
        } catch (_: Exception) {
            // 尽力而为
        }
    }

    suspend fun createTunnel(type: String, name: String, localIp: String, localPort: Int): CreateTunnelResult {
        val json = JSONObject()
            .put("type", type)
            .put("name", name)
            .put("local_ip", localIp)
            .put("local_port", localPort)
        val data = request("POST", "/api/v1/tunnels", json, true) ?: JSONObject()
        return CreateTunnelResult(
            tunnel = parseTunnel(data.optJSONObject("tunnel") ?: JSONObject()),
            frpcConfig = data.optString("frpc_config", ""),
        )
    }

    suspend fun updateTunnel(
        tunnelId: String,
        name: String? = null,
        localIp: String? = null,
        localPort: Int? = null,
    ): UpdateTunnelResult {
        val json = JSONObject()
        if (name != null) json.put("name", name)
        if (localIp != null) json.put("local_ip", localIp)
        if (localPort != null) json.put("local_port", localPort)
        val data = request("PATCH", "/api/v1/tunnels/$tunnelId", json, true) ?: JSONObject()
        val config = if (data.isNull("frpc_config")) null else data.optString("frpc_config", "").ifEmpty { null }
        return UpdateTunnelResult(
            tunnel = parseTunnel(data.optJSONObject("tunnel") ?: JSONObject()),
            frpcConfig = config,
        )
    }

    suspend fun deleteTunnel(tunnelId: String) {
        request("DELETE", "/api/v1/tunnels/$tunnelId", null, true)
    }

    suspend fun rotateTunnelToken(tunnelId: String): RotateTokenResult {
        val data = request("POST", "/api/v1/tunnels/$tunnelId/token", null, true) ?: JSONObject()
        return RotateTokenResult(
            token = data.optString("token", ""),
            frpcConfig = data.optString("frpc_config", ""),
        )
    }

    private fun clientFor(trustManager: X509TrustManager): OkHttpClient {
        val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
        val timeout = config.requestTimeoutSeconds.toLong().coerceAtLeast(1)
        return OkHttpClient.Builder()
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .writeTimeout(timeout, TimeUnit.SECONDS)
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .build()
    }

    private fun defaultTrustManager(holder: ThreadLocal<ByteArray?>): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        val delegate = factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                delegate.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                try {
                    delegate.checkServerTrusted(chain, authType)
                } catch (e: CertificateException) {
                    chain?.firstOrNull()?.encoded?.let { holder.set(it) }
                    throw e
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers
        }
    }

    private fun pinnedTrustManager(pinnedDer: ByteArray): X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            throw CertificateException("client certificate not used")
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val leaf = chain?.firstOrNull() ?: throw CertificateException("empty chain")
            if (!leaf.encoded.contentEquals(pinnedDer)) {
                throw CertificateException("certificate does not match trusted fingerprint")
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private fun execute(
        client: OkHttpClient,
        request: Request,
        holder: ThreadLocal<ByteArray?>,
        baseUrl: String,
    ): Pair<Int, String> {
        holder.remove()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            val der = holder.get()
            if (der != null && isTlsFailure(e)) {
                val host = try { java.net.URL(baseUrl).host ?: "" } catch (_: Exception) { "" }
                val sha = CertificateTrustStore.sha256Hex(der)
                if (trustStore.isTrusted(sha)) {
                    // 已知信任的证书（指纹锁定）重试
                    val pinnedClient = clientFor(pinnedTrustManager(der))
                    try {
                        val retryRequest = request.newBuilder().build()
                        pinnedClient.newCall(retryRequest).execute().use { return it.code to (it.body?.string() ?: "") }
                    } catch (_: IOException) {
                        throw ApiException(0, "无法连接服务器，请检查网络或服务端地址。")
                    }
                }
                val message = e.message ?: "证书校验失败"
                throw CertificateUntrustedException(CertificateTrustStore.infoFromDer(der, host, message))
            }
            try {
                android.util.Log.w("FireflyFrp", "request to $baseUrl failed", e)
            } catch (_: Throwable) {
            }
            throw ApiException(0, "无法连接服务器，请检查网络或服务端地址。")
        }
        response.use { return it.code to (it.body?.string() ?: "") }
    }

    private fun isTlsFailure(e: IOException): Boolean {
        var current: Throwable? = e
        while (current != null) {
            if (current is SSLException || current is CertificateException) return true
            current = current.cause
        }
        return false
    }

    @Suppress("UNUSED_PARAMETER")
    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject?,
        requireAuth: Boolean,
        baseUrl: String? = null,
    ): JSONObject? {
        val base = (baseUrl ?: serverUrl).trim().trimEnd('/')
        if (base.isEmpty()) throw ApiException(0, "服务端地址未配置")
        val authToken = if (requireAuth) {
            token ?: throw ApiException(0, "登录状态未配置，请重新登录")
        } else null
        val payload = body?.toString()?.toRequestBody(JSON_MEDIA_TYPE)
        val builder = Request.Builder()
            .url(base + path)
            .header("Accept", "application/json")
        if (authToken != null) builder.header("Authorization", "Bearer $authToken")
        when (method) {
            "GET" -> builder.get()
            "DELETE" -> builder.delete()
            else -> builder.method(method, payload ?: "".toRequestBody(JSON_MEDIA_TYPE))
        }
        val request = builder.build()
        val trustManager = defaultTrustManager(untrustedHolder)
        val client = clientFor(trustManager)
        val (code, content) = execute(client, request, untrustedHolder, base)
        if (code >= 400) {
            var message: String? = null
            try {
                val json = JSONObject(content)
                message = detailToText(json.opt("detail"))
            } catch (_: Exception) {
                // 非 JSON 响应
            }
            throw ApiException(code, ApiErrorMessages.localize(message, code))
        }
        if (code == 204 || content.isBlank()) return null
        return try {
            JSONObject(content)
        } catch (_: Exception) {
            null
        }
    }

    private fun detailToText(detail: Any?): String? = when (detail) {
        is String -> detail
        is JSONArray -> {
            val parts = mutableListOf<String>()
            for (i in 0 until detail.length()) {
                when (val item = detail.opt(i)) {
                    is JSONObject -> item.optString("msg", "").takeIf { it.isNotEmpty() }?.let(parts::add)
                    is String -> if (item.isNotEmpty()) parts.add(item)
                }
            }
            parts.distinct().joinToString("；").ifEmpty { null }
        }
        else -> null
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun parseUtcMillis(value: String): Long {
            val text = value.trim()
            if (text.isEmpty()) return System.currentTimeMillis() + 3600_000L
            return try {
                LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .toInstant(ZoneOffset.UTC).toEpochMilli()
            } catch (_: Exception) {
                try {
                    Instant.parse(text).toEpochMilli()
                } catch (_: Exception) {
                    System.currentTimeMillis() + 3600_000L
                }
            }
        }

        private fun optStringOrNull(json: JSONObject, key: String): String? {
            if (!json.has(key) || json.isNull(key)) return null
            return json.optString(key, "").ifEmpty { null }
        }

        fun parseTunnel(json: JSONObject): TunnelInfo = TunnelInfo(
            id = json.optString("id", ""),
            name = json.optString("name", ""),
            type = json.optString("type", ""),
            localIp = json.optString("local_ip", ""),
            localPort = json.optInt("local_port", 0),
            remotePort = if (json.has("remote_port") && !json.isNull("remote_port")) json.optInt("remote_port") else null,
            subdomain = optStringOrNull(json, "subdomain"),
            domain = optStringOrNull(json, "domain"),
            publicAddress = optStringOrNull(json, "public_address"),
            status = json.optString("status", ""),
            active = json.optBoolean("active", false),
            trafficInBytes = json.optLong("traffic_in_bytes", 0),
            trafficOutBytes = json.optLong("traffic_out_bytes", 0),
        )

        fun parseUser(json: JSONObject): UserInfo = UserInfo(
            id = json.optLong("id", 0),
            username = json.optString("username", ""),
            trafficQuotaBytes = json.optLong("traffic_quota_bytes", 0),
            trafficUsedBytes = json.optLong("traffic_used_bytes", 0),
            trafficRemainingBytes = json.optLong("traffic_remaining_bytes", 0),
            rateLimitMbps = json.optInt("rate_limit_mbps", 0),
            status = json.optString("status", ""),
        )

        fun parseUserInfo(json: JSONObject): UserInfo {
            val base = parseUser(json)
            val types = mutableListOf<String>()
            json.optJSONArray("enabled_tunnel_types")?.let { array ->
                for (i in 0 until array.length()) types.add(array.optString(i, "").lowercase())
            }
            val tunnels = mutableListOf<TunnelInfo>()
            json.optJSONArray("tunnels")?.let { array ->
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    tunnels.add(parseTunnel(item))
                }
            }
            return base.copy(
                maxTunnels = json.optInt("max_tunnels", 0),
                maxActiveTunnels = json.optInt("max_active_tunnels", 0),
                enabledTunnelTypes = types,
                tunnels = tunnels,
            )
        }
    }
}
