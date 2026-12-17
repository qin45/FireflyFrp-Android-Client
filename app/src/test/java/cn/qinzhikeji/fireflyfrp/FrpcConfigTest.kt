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
}
