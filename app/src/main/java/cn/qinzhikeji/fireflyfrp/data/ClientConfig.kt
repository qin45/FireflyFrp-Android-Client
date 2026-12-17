package cn.qinzhikeji.fireflyfrp.data

import android.content.Context
import org.json.JSONObject
import java.net.URL

data class ClientConfig(
    val serverUrl: String = "",
    val lockServerUrl: Boolean = false,
    val pollIntervalSeconds: Int = 3,
    val requestTimeoutSeconds: Int = 10,
    val trustedCertificates: List<String> = emptyList(),
    val loadError: String? = null,
) {
    val isServerUrlVisible: Boolean
        get() = !(lockServerUrl && serverUrl.isNotEmpty())

    fun effectiveServerUrl(entered: String): String =
        if (lockServerUrl && serverUrl.isNotEmpty()) serverUrl else entered.trim().trimEnd('/')

    companion object {
        fun load(context: Context): ClientConfig {
            return try {
                val text = context.assets.open("client.config.json")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                parse(text)
            } catch (e: Exception) {
                ClientConfig(loadError = "读取 client.config.json 失败：${e.message}")
            }
        }

        fun parse(text: String): ClientConfig {
            return try {
                val json = JSONObject(text)
                val serverUrl = json.optString("serverUrl", "").trim().trimEnd('/')
                val lock = json.optBoolean("lockServerUrl", false)
                val trusted = mutableListOf<String>()
                json.optJSONArray("trustedCertificates")?.let { array ->
                    for (i in 0 until array.length()) {
                        val value = array.optString(i, "").trim()
                        if (value.isNotEmpty()) trusted.add(value)
                    }
                }
                val poll = json.optInt("pollIntervalSeconds", 3).let { if (it < 1) 3 else it }
                val timeout = json.optInt("requestTimeoutSeconds", 10).let { if (it < 1) 10 else it }
                var error: String? = null
                if (lock) {
                    if (serverUrl.isEmpty()) {
                        error = "配置了 lockServerUrl，但 serverUrl 为空。"
                    } else if (!isValidServerUrl(serverUrl)) {
                        error = "serverUrl 必须是 http:// 或 https:// 地址。"
                    }
                }
                ClientConfig(serverUrl, lock, poll, timeout, trusted, error)
            } catch (e: Exception) {
                ClientConfig(loadError = "读取 client.config.json 失败：${e.message}")
            }
        }

        fun isValidServerUrl(value: String): Boolean {
            return try {
                val url = URL(value.trim())
                (url.protocol == "http" || url.protocol == "https") && url.host.isNotEmpty()
            } catch (_: Exception) {
                false
            }
        }
    }
}
