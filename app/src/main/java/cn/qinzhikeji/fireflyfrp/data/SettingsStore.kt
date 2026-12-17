package cn.qinzhikeji.fireflyfrp.data

import android.content.Context

/** 非敏感本地设置。 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("fireflyfrp_settings", Context.MODE_PRIVATE)

    var lastServerUrl: String
        get() = prefs.getString("lastServerUrl", "") ?: ""
        set(value) = prefs.edit().putString("lastServerUrl", value).apply()

    var lastUsername: String
        get() = prefs.getString("lastUsername", "") ?: ""
        set(value) = prefs.edit().putString("lastUsername", value).apply()

    var theme: String
        get() {
            val value = prefs.getString("theme", "system") ?: "system"
            return if (value == "light" || value == "dark") value else "system"
        }
        set(value) = prefs.edit().putString("theme", if (value == "light" || value == "dark") value else "system").apply()

    var dynamicIslandEnabled: Boolean
        get() = prefs.getBoolean("dynamicIslandEnabled", true)
        set(value) = prefs.edit().putBoolean("dynamicIslandEnabled", value).apply()

    var autoStartTunnelIds: Set<String>
        get() = prefs.getStringSet("autoStartTunnelIds", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("autoStartTunnelIds", value.toSet()).apply()

    /** 首次登录后的电池管理提示是否已展示过。 */
    var batteryTipShown: Boolean
        get() = prefs.getBoolean("batteryTipShown", false)
        set(value) = prefs.edit().putBoolean("batteryTipShown", value).apply()
}
