package cn.qinzhikeji.fireflyfrp

import cn.qinzhikeji.fireflyfrp.frpc.FrpcConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrpcConfigTest {
    @Test
    fun ensuresLoginFailExitBeforeProxies() {
        val input = "serverAddr = \"example.com\"\nserverPort = 7000\n\n[[proxies]]\nname = \"a\"\n"
        val result = FrpcConfig.ensureLoginFailExit(input)
        assertTrue(result.contains("loginFailExit = true"))
        assertTrue(result.indexOf("loginFailExit") < result.indexOf("[[proxies]]"))
    }

    @Test
    fun keepsExistingLoginFailExit() {
        val input = "loginFailExit = true\nserverAddr = \"x\"\n"
        assertEquals(input, FrpcConfig.ensureLoginFailExit(input))
    }

    @Test
    fun invalidTunnelTokenIsCleanDisconnect() {
        val log = "2026-01-01 INFO login to the server failed: invalid tunnel token. with loginFailExit enabled"
        assertEquals("", FrpcConfig.friendlyExitNotice(log))
    }

    @Test
    fun trafficExhaustedIsLocalized() {
        val log = "login to the server failed: traffic exhausted"
        assertEquals("流量已耗尽，隧道已自动关闭，请联系管理员充值。", FrpcConfig.friendlyExitNotice(log))
    }

    @Test
    fun disabledUserAndLimitAreLocalized() {
        assertEquals("账号已被禁用，请联系管理员。", FrpcConfig.friendlyExitNotice("login to the server failed: user is disabled"))
        assertEquals("同时开启的隧道数量已达上限。", FrpcConfig.friendlyExitNotice("login to the server failed: at most 3 tunnels are allowed"))
    }

    @Test
    fun unrelatedLogReturnsNull() {
        assertNull(FrpcConfig.friendlyExitNotice("start error: connection refused"))
    }

    @Test
    fun networkErrorsAreNotReportedAsServerRejection() {
        val dns = "login to the server failed: dial tcp: lookup frp.qinzhikeji.cn on [::1]:53: read udp [::1]:37833->[::1]:53: read: connection refused"
        assertEquals("无法解析服务器地址，请检查网络或服务端配置。", FrpcConfig.friendlyExitNotice(dns))
        val refused = "login to the server failed: dial tcp 1.2.3.4:7000: connect: connection refused"
        assertEquals("无法连接服务器，请检查网络或服务端地址。", FrpcConfig.friendlyExitNotice(refused))
    }

    @Test
    fun prepareForAndroidRewritesHostnamesAndKeepsSni() {
        val input = "serverAddr = \"frp.example.com\"\nserverPort = 7000\n\n[[proxies]]\nname = \"a\"\nlocalIP = \"nas.lan\"\nlocalPort = 80\n"
        val out = FrpcConfig.prepareForAndroid(input) { host ->
            when (host) {
                "frp.example.com" -> listOf("2001:db8::1", "1.2.3.4")
                "nas.lan" -> listOf("192.168.1.5")
                else -> emptyList()
            }
        }
        assertTrue(out.contains("serverAddr = \"1.2.3.4\""))
        assertTrue(out.contains("loginFailExit = true"))
        assertTrue(out.contains("transport.tls.serverName = \"frp.example.com\""))
        assertTrue(out.contains("localIP = \"192.168.1.5\""))
        // 顶层配置项必须在 [[proxies]] 之前
        assertTrue(out.indexOf("transport.tls.serverName") < out.indexOf("[[proxies]]"))
    }

    @Test
    fun prepareForAndroidLeavesIpAndExistingServerNameUntouched() {
        val input = "serverAddr = \"203.0.113.10\"\ntransport.tls.serverName = \"keep.example.com\"\n\n[[proxies]]\nlocalIP = \"127.0.0.1\"\nlocalPort = 80\n"
        val out = FrpcConfig.prepareForAndroid(input) { throw IllegalStateException("resolver should not be called") }
        assertTrue(out.contains("serverAddr = \"203.0.113.10\""))
        assertTrue(out.contains("transport.tls.serverName = \"keep.example.com\""))
        assertTrue(out.contains("localIP = \"127.0.0.1\""))
        assertEquals(1, Regex("transport\\.tls\\.serverName").findAll(out).count())
    }

    @Test
    fun prepareForAndroidKeepsOriginalHostWhenResolutionFails() {
        val input = "serverAddr = \"unresolvable.invalid\"\nserverPort = 7000\n[[proxies]]\nlocalIP = \"127.0.0.1\"\n"
        val out = FrpcConfig.prepareForAndroid(input) { throw java.net.UnknownHostException("x") }
        assertTrue(out.contains("serverAddr = \"unresolvable.invalid\""))
        assertTrue(out.contains("loginFailExit = true"))
        assertTrue(!out.contains("transport.tls.serverName"))
    }
}
