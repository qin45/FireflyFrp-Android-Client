package cn.qinzhikeji.fireflyfrp

import cn.qinzhikeji.fireflyfrp.data.ApiErrorMessages
import org.junit.Assert.assertEquals
import org.junit.Test

class ApiErrorMessagesTest {
    @Test
    fun localizesExactMessages() {
        assertEquals("用户名或密码错误", ApiErrorMessages.localize("invalid username or password", 401))
        assertEquals("用户名已存在", ApiErrorMessages.localize("username already exists", 409))
    }

    @Test
    fun localizesPatternMessages() {
        assertEquals("每个用户最多创建 3 条隧道", ApiErrorMessages.localize("at most 3 tunnels per user", 400))
    }

    @Test
    fun fallsBackByStatus() {
        assertEquals("服务器内部错误，请稍后重试或联系管理员", ApiErrorMessages.localize(null, 500))
    }
}
