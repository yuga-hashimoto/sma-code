package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
class BasicAuthEncodingTest {
    @Test
    fun basicAuthEncodesCredentialWhoseLengthIsDivisibleByThree() =
        assertBasicAuth("alice", "secret", "YWxpY2U6c2VjcmV0")

    @Test
    fun basicAuthEncodesCredentialWithOnePaddingByte() =
        assertBasicAuth("opencode", "password", "b3BlbmNvZGU6cGFzc3dvcmQ=")

    @Test
    fun basicAuthEncodesCredentialWithTwoPaddingBytes() =
        assertBasicAuth("opencode", "pass", "b3BlbmNvZGU6cGFzcw==")

    @Test
    fun basicAuthEncodesShortAndSpecialCredentials() {
        assertBasicAuth("bob", "x", "Ym9iOng=")
        assertBasicAuth("opencode", "s3cret!", "b3BlbmNvZGU6czNjcmV0IQ==")
    }

    @Test
    fun basicAuthEncodesUtf8Passwords() = assertBasicAuth("user", "пароль", "dXNlcjrQv9Cw0YDQvtC70Yw=")

    @Test
    fun blankUsernameFallsBackToOpencode() = assertBasicAuth("", "pass", "b3BlbmNvZGU6cGFzcw==", expectedUsername = "opencode")

    private fun assertBasicAuth(
        username: String,
        password: String,
        expectedBase64: String,
        expectedUsername: String = username,
    ) = runTest {
        var authorization = ""
        val engine =
            MockEngine { request ->
                authorization = request.headers[HttpHeaders.Authorization].orEmpty()
                respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        val transport =
            KtorOpenCodeTransport(
                engine,
                TransportConfig(
                    baseUrl = "https://example.test/",
                    auth = AuthMaterial.Basic(username, password),
                ),
            )

        transport.get("global/health")

        assertEquals("Basic $expectedBase64", authorization)
        assertEquals(expectedUsername, decodeUsername(authorization))
    }

    private fun decodeUsername(authorization: String): String {
        val encoded = authorization.removePrefix("Basic ")
        val decoded = kotlin.io.encoding.Base64.decode(encoded).decodeToString()
        return decoded.substringBefore(':')
    }
}
