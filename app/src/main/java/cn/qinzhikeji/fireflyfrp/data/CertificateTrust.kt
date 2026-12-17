package cn.qinzhikeji.fireflyfrp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CertInfo(
    val host: String,
    val subject: String,
    val issuer: String,
    val sha256: String,
    val notBefore: String,
    val notAfter: String,
    val error: String,
    val der: ByteArray,
)

/** 证书信任存储：预置（assets 配置）+ 用户确认信任后持久化。context 为 null 时仅内存信任（用于单元测试）。 */
class CertificateTrustStore(private val context: Context?, config: ClientConfig) {
    private val prefs = context?.getSharedPreferences("fireflyfrp_trust", Context.MODE_PRIVATE)
    private val trusted = mutableSetOf<String>()

    init {
        loadConfigured(config)
        loadPersisted()
    }

    private fun loadConfigured(config: ClientConfig) {
        for (value in config.trustedCertificates) {
            val fingerprint = normalizeFingerprint(value)
            if (fingerprint != null) {
                trusted.add(fingerprint)
                continue
            }
            try {
                val ctx = context ?: continue
                val bytes = ctx.assets.open(value).use { it.readBytes() }
                val cert = parseCertificate(bytes)
                if (cert != null) trusted.add(sha256Hex(cert.encoded))
            } catch (_: Exception) {
                // 忽略无效的预置证书
            }
        }
    }

    private fun loadPersisted() {
        try {
            val raw = prefs?.getString(KEY, null) ?: return
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val fingerprint = normalizeFingerprint(item.optString("sha256", "")) ?: continue
                trusted.add(fingerprint)
            }
        } catch (_: Exception) {
            // 损坏的数据忽略
        }
    }

    fun isTrusted(sha256: String): Boolean = trusted.contains(sha256.uppercase(Locale.US))

    fun trust(info: CertInfo) {
        val fingerprint = info.sha256.uppercase(Locale.US)
        trusted.add(fingerprint)
        val prefs = prefs ?: return
        try {
            val array = JSONArray()
            val existing = prefs.getString(KEY, null)
            if (existing != null) {
                val old = JSONArray(existing)
                for (i in 0 until old.length()) {
                    val item = old.optJSONObject(i) ?: continue
                    if (item.optString("sha256", "").uppercase(Locale.US) != fingerprint) {
                        array.put(item)
                    }
                }
            }
            array.put(
                JSONObject()
                    .put("host", info.host)
                    .put("subject", info.subject)
                    .put("issuer", info.issuer)
                    .put("sha256", fingerprint)
                    .put("notBefore", info.notBefore)
                    .put("notAfter", info.notAfter)
                    .put("trustedAt", System.currentTimeMillis())
            )
            prefs.edit().putString(KEY, array.toString()).apply()
        } catch (_: Exception) {
            // 保存失败时本次进程内仍然信任
        }
    }

    companion object {
        private const val KEY = "entries"

        fun normalizeFingerprint(value: String): String? {
            var compact = value.trim().replace(":", "").replace(" ", "").replace("-", "")
            if (compact.startsWith("sha256", ignoreCase = true)) compact = compact.substring(6)
            if (compact.length != 64 || compact.any { it.digitToIntOrNull() == null && it.lowercaseChar() !in 'a'..'f' }) {
                return null
            }
            return compact.uppercase(Locale.US)
        }

        fun sha256Hex(der: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02X".format(it) }

        fun formatFingerprint(value: String): String {
            val upper = value.uppercase(Locale.US)
            return upper.chunked(2).joinToString(":")
        }

        fun parseCertificate(der: ByteArray): X509Certificate? = try {
            CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(der)) as? X509Certificate
        } catch (_: Exception) {
            null
        }

        fun infoFromDer(der: ByteArray, host: String, error: String): CertInfo {
            val cert = parseCertificate(der)
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            return CertInfo(
                host = host,
                subject = cert?.subjectX500Principal?.name ?: "",
                issuer = cert?.issuerX500Principal?.name ?: "",
                sha256 = sha256Hex(der),
                notBefore = cert?.notBefore?.let { format.format(Date(it.time)) } ?: "",
                notAfter = cert?.notAfter?.let { format.format(Date(it.time)) } ?: "",
                error = error,
                der = der,
            )
        }
    }
}
