package cn.qinzhikeji.fireflyfrp

import cn.qinzhikeji.fireflyfrp.data.ApiClient
import cn.qinzhikeji.fireflyfrp.data.ApiException
import cn.qinzhikeji.fireflyfrp.data.CertificateTrustStore
import cn.qinzhikeji.fireflyfrp.data.ClientConfig
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var api: ApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val config = ClientConfig(requestTimeoutSeconds = 5)
        api = ApiClient(config, CertificateTrustStore(null, config))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun baseUrl() = server.url("/").toString().trimEnd('/')

    @Test
    fun loginAndGetUser() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"access_token":"tok","expires_at":"2026-12-31T10:00:00","user":{"id":1,"username":"alice"}}"""
            )
        )
        val auth = api.login(baseUrl(), "alice", "password123")
        assertEquals("tok", auth.accessToken)
        assertEquals("alice", auth.user.username)
        val loginReq = server.takeRequest()
        assertEquals("/api/v1/auth/login", loginReq.path)
        assertTrue(loginReq.body.readUtf8().contains("\"username\":\"alice\""))

        server.enqueue(
            MockResponse().setBody(
                """{"id":1,"username":"alice","traffic_quota_bytes":1000,"traffic_used_bytes":100,"traffic_remaining_bytes":900,"rate_limit_mbps":10,"max_tunnels":5,"max_active_tunnels":2,"enabled_tunnel_types":["TCP","UDP"],"tunnels":[{"id":"t1","name":"ssh","type":"tcp","local_ip":"127.0.0.1","local_port":22,"remote_port":6000,"public_address":"example.com:6000","active":true,"traffic_in_bytes":10,"traffic_out_bytes":20}]}"""
            )
        )
        api.setSession(baseUrl(), "tok")
        val user = api.getUser()
        assertEquals(900L, user.trafficRemainingBytes)
        assertEquals(listOf("tcp", "udp"), user.enabledTunnelTypes)
        assertEquals(1, user.tunnels.size)
        assertEquals("example.com:6000", user.tunnels[0].publicAddress)
        assertEquals(30L, user.tunnels[0].trafficInBytes + user.tunnels[0].trafficOutBytes)
        assertEquals("Bearer tok", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun errorDetailIsLocalized() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"detail":"invalid username or password"}"""))
        val error = runCatching { api.login(baseUrl(), "a", "b") }.exceptionOrNull()
        assertTrue(error is ApiException)
        assertEquals(401, (error as ApiException).statusCode)
        assertEquals("用户名或密码错误", error.message)
    }

    @Test
    fun tunnelCrudRequests() = runTest {
        api.setSession(baseUrl(), "tok")
        server.enqueue(MockResponse().setBody("""{"tunnel":{"id":"t1","name":"web","type":"http","local_ip":"127.0.0.1","local_port":8080},"frpc_config":"x"}"""))
        val created = api.createTunnel("http", "web", "127.0.0.1", 8080)
        assertEquals("t1", created.tunnel.id)
        val createReq = server.takeRequest()
        assertEquals("POST", createReq.method)
        assertEquals("/api/v1/tunnels", createReq.path)

        server.enqueue(MockResponse().setBody("""{"tunnel":{"id":"t1","name":"web2","type":"http","local_ip":"127.0.0.1","local_port":8081},"frpc_config":null}"""))
        val updated = api.updateTunnel("t1", name = "web2", localPort = 8081)
        assertEquals("web2", updated.tunnel.name)
        assertEquals(null, updated.frpcConfig)
        val updateReq = server.takeRequest()
        assertEquals("PATCH", updateReq.method)
        assertEquals("/api/v1/tunnels/t1", updateReq.path)

        server.enqueue(MockResponse().setBody("""{"token":"newtok","frpc_config":"y"}"""))
        val rotated = api.rotateTunnelToken("t1")
        assertEquals("newtok", rotated.token)
        assertEquals("/api/v1/tunnels/t1/token", server.takeRequest().path)

        server.enqueue(MockResponse().setResponseCode(204))
        api.deleteTunnel("t1")
        val deleteReq = server.takeRequest()
        assertEquals("DELETE", deleteReq.method)
        assertEquals("/api/v1/tunnels/t1", deleteReq.path)
    }
}
