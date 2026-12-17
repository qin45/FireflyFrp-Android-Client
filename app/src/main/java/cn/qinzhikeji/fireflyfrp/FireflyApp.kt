package cn.qinzhikeji.fireflyfrp

import android.app.Application
import cn.qinzhikeji.fireflyfrp.engine.TunnelEngine
import cn.qinzhikeji.fireflyfrp.notify.TunnelNotifications

class FireflyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TunnelNotifications.ensureChannel(this)
        TunnelEngine.init(this)
    }
}
