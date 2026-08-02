package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RedactionTest {
    @Test
    fun jsonQuotedSecretsAreRedactedFromErrorMessages() =
        runTest {
            val error =
                requestError(
                    status = 500,
                    body = """{"error":"invalid key","token":"sk-super-secret","apiKey": "ak-999"}""",
                )

            assertFalse("sk-super-secret" in error.message.orEmpty())
            assertFalse("ak-999" in error.message.orEmpty())
        }

    @Test
    fun singleQuotedAndEqualsFormSecretsAreRedacted() =
        runTest {
            val error =
                requestError(
                    status = 500,
                    body = "password='p@ss' token=tok-123 authorization: Basic abc124Zg password: pw",
                )

            val message = error.message.orEmpty()
            assertFalse("p@ss" in message)
            assertFalse("tok-123" in message)
            assertFalse("abc124Zg" in message)
        }

    @Test
    fun bearerAndBasicHeaderValuesAreRedacted() =
        runTest {
            val error =
                requestError(
                    status = 500,
                    body = "upstream said: Authorization: Bearer eya.secret-value and Basic b3BlbmNvZGU6cGFzcw==",
                )

            val message = error.message.orEmpty()
            assertFalse("eya.secret-value" in message)
            assertFalse("b3BlbmNvZGU6cGFzcw==" in message)
        }

    @Test
    fun authAndProviderAuthAndOAuthBodiesAreFullySuppressed() =
        runTest {
            val sensitivePaths =
                listOf("auth/custom", "provider/auth", "provider/openai/oauth/callback", "provider/custom%2Fprovider/oauth/authorize")
            sensitivePaths.forEach { path ->
                val error = requestError(status = 400, body = """{"error":"invalid key sk-super-secret"}""", path = path)
                assertFalse("sk-super-secret" in error.message.orEmpty(), "path $path leaked")
                assertFalse("invalid key" in error.message.orEmpty(), "path $path leaked")
            }
        }

    @Test
    fun unauthorizedAndForbiddenBodiesAreSuppressedOnAnyPath() =
        runTest {
            listOf(401, 403).forEach { status ->
                val error = requestError(status = status, body = "token=super-secret")
                assertFalse("super-secret" in error.message.orEmpty(), "status $status leaked")
            }
        }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    @Test
    fun literalBasicCredentialNeverReachesErrorsOrDiagnostics() =
        runTest {
            val password = "hunter2secret"
            val credential = "opencode:$password"
            val encoded = kotlin.io.encoding.Base64.encode(credential.encodeToByteArray())
            val engine =
                MockEngine {
                    respond(
                        "rejected for $credential (header Basic $encoded)",
                        HttpStatusCode.InternalServerError,
                    )
                }
            val transport =
                KtorOpenCodeTransport(
                    engine,
                    TransportConfig(
                        baseUrl = "https://example.test/",
                        auth = AuthMaterial.Basic("opencode", password),
                    ),
                )

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()
            val message = (error as TransportError).message.orEmpty()

            assertFalse(password in message)
            assertFalse(credential in message)
            assertFalse(encoded in message)
            val diagnostics = transport.diagnostics.toString()
            assertFalse(password in diagnostics)
            assertFalse(encoded in diagnostics)
            assertEquals("basic", transport.diagnostics.authScheme)
        }

    @Test
    fun nonSensitiveSnippetsStayBoundedTo240CharsAfterRedaction() =
        runTest {
            val body = "x".repeat(500) + " token=leak-me " + "y".repeat(500)
            val error = requestError(status = 500, body = body)

            val snippet = error.message.orEmpty().substringAfter(": ")
            assertTrue(snippet.length <= 240, "snippet was ${snippet.length} chars")
            assertFalse("leak-me" in error.message.orEmpty())
        }

    @Test
    fun serverErrorKeepsRedactedSnippetLikeLegacy() =
        runTest {
            val error = requestError(status = 500, body = """{"error":"boom","token":"secret-token-value"}""")

            val message = error.message.orEmpty()
            assertTrue("boom" in message, "legacy parity keeps a safe snippet on server errors")
            assertFalse("secret-token-value" in message)
        }

    @Test
    fun redactorKeepsNonSecretContentReadable() {
        val redacted = TransportRedactor.redact("OpenCode error: session ses_1 not found (code=404)")
        assertEquals("OpenCode error: session ses_1 not found (code=404)", redacted)
    }

    private suspend fun requestError(
        status: Int,
        body: String,
        path: String = "global/health",
    ): TransportError {
        val engine = MockEngine { respond(body, HttpStatusCode.fromValue(status)) }
        val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))
        return runCatching { transport.get(path) }.exceptionOrNull() as TransportError
    }
}
