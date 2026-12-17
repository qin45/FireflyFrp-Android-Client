package cn.qinzhikeji.fireflyfrp.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 基于 AndroidKeyStore（AES/GCM）的本地加密存储：登录令牌与隧道 frpc 配置。 */
class SecureStore(context: Context) {
    private val prefs = context.getSharedPreferences("fireflyfrp_secure", Context.MODE_PRIVATE)

    private fun masterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            if (bytes.size <= IV_SIZE) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_SIZE))
            String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun put(key: String, value: String) {
        runCatching { prefs.edit().putString(key, encrypt(value)).apply() }
    }

    private fun get(key: String): String? {
        val encoded = prefs.getString(key, null) ?: return null
        return decrypt(encoded)
    }

    fun saveAuth(accountKey: String, json: String) = put("auth:$accountKey", json)

    fun loadAuth(accountKey: String): String? = get("auth:$accountKey")

    fun clearAuth(accountKey: String) {
        prefs.edit().remove("auth:$accountKey").apply()
    }

    fun saveTunnelConfig(tunnelId: String, config: String) = put("tunnel:$tunnelId", config)

    fun loadTunnelConfig(tunnelId: String): String? = get("tunnel:$tunnelId")

    fun deleteTunnelConfig(tunnelId: String) {
        prefs.edit().remove("tunnel:$tunnelId").apply()
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "fireflyfrp_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
        private const val TAG_BITS = 128

        fun accountKey(serverUrl: String, username: String): String {
            val normalized = "${serverUrl.trim().trimEnd('/')}\n${username.trim().lowercase()}"
            val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(32)
        }
    }
}
