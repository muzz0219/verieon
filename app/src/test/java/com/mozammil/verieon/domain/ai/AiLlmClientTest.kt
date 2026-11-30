package com.mozammil.verieon.domain.ai

import com.mozammil.verieon.test.StubHttpInterceptor
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * AI Hub LLM client — backend-proxy edition. Test Connection and
 * translation run against an in-memory OkHttp stub, never the real
 * backend. No API key appears anywhere in these tests: the client
 * sends none, and the stub device id is a fixed fake.
 */
class AiLlmClientTest {

    private lateinit var stub: StubHttpInterceptor
    private lateinit var client: AiLlmClient

    private val config = AiConfig(model = "google/gemma-4-26b-a4b-it:free")

    @Before
    fun setUp() {
        stub = StubHttpInterceptor()
        val okHttp = OkHttpClient.Builder().addInterceptor(stub).build()
        client = AiLlmClient(okHttp) { "test-device-id" }
    }

    @Test
    fun parseBackendContent_readsContent() {
        val body = """{"content":"OK","model":"google/gemma-4-26b-a4b-it:free","usage":{"usedToday":1,"limit":50}}"""
        assertEquals("OK", AiLlmClient.parseBackendContent(body))
    }

    @Test
    fun parseBackendContent_nullOnMissingContent() {
        assertNull(AiLlmClient.parseBackendContent("""{"choices":[]}"""))
        assertNull(AiLlmClient.parseBackendContent("not json"))
    }

    @Test
    fun parseBackendUsage_readsUsage() {
        val usage = AiLlmClient.parseBackendUsage(
            """{"content":"OK","usage":{"usedToday":3,"limit":50}}""",
        )
        assertEquals(3, usage?.usedToday)
        assertEquals(50, usage?.limit)
        assertNull(AiLlmClient.parseBackendUsage("""{"content":"OK"}"""))
    }

    @Test
    fun parseErrorMessage_readsNestedError() {
        val body = """{"error":{"code":"ai_not_configured","message":"AI is not configured yet."}}"""
        assertEquals(
            "AI is not configured yet.",
            AiLlmClient.parseErrorMessage(body, "fallback"),
        )
        assertEquals(
            "ai_not_configured",
            AiLlmClient.parseErrorCode(body),
        )
    }

    @Test
    fun parseErrorMessage_fallsBackWhenNoMessage() {
        assertEquals("fallback", AiLlmClient.parseErrorMessage("{}", "fallback"))
        assertNull(AiLlmClient.parseErrorCode("{}"))
    }

    @Test
    fun chatBody_carriesBackendFields() {
        val json = JSONObject(
            client.chatBody("test-device-id", "gpt-4o-mini", "sys", "hi", 8),
        )
        assertEquals("test-device-id", json.getString("deviceId"))
        assertEquals("gpt-4o-mini", json.getString("model"))
        assertEquals("sys", json.getString("systemPrompt"))
        assertEquals("hi", json.getString("userText"))
        assertEquals(8, json.getInt("maxTokens"))
        assertFalse("chat-completions body must not carry messages", json.has("messages"))
    }

    @Test
    fun buildRequest_postsToBackendWithoutAuthorization() {
        val request = client.buildRequest("{}")
        assertEquals(AiLlmClient.CHAT_URL, request?.url.toString())
        assertEquals("https://verieon-backend.mozammilsiddiqui74.workers.dev/v1/ai/chat", request?.url.toString())
        assertNull("no key is ever sent", request?.header("Authorization"))
        assertEquals("POST", request?.method)
    }

    @Test
    fun testConnection_successOnContentReply() = runBlocking {
        stub.respond("/v1/ai/chat", 200,
            """{"content":"OK","model":"google/gemma-4-26b-a4b-it:free","usage":{"usedToday":1,"limit":50}}""")
        val result = client.testConnection(config)
        assertTrue(result.isSuccess)
        assertEquals("OK", result.getOrNull()?.content)
        assertEquals(1, result.getOrNull()?.usage?.usedToday)
        assertEquals(50, result.getOrNull()?.usage?.limit)
        assertEquals(1, stub.callsTo("/v1/ai/chat"))
    }

    @Test
    fun testConnection_sendsTestPrompts() = runBlocking {
        var seenBody = ""
        stub.respond("/v1/ai/chat") { request ->
            seenBody = request.body?.let {
                val buffer = okio.Buffer()
                it.writeTo(buffer)
                buffer.readUtf8()
            }.orEmpty()
            200 to """{"content":"OK"}"""
        }
        client.testConnection(config)
        val json = JSONObject(seenBody)
        assertEquals("Reply with exactly: OK", json.getString("systemPrompt"))
        assertEquals("OK?", json.getString("userText"))
        assertEquals(8, json.getInt("maxTokens"))
        assertEquals("test-device-id", json.getString("deviceId"))
    }

    @Test
    fun testConnection_notConfiguredOn503() = runBlocking {
        stub.respond("/v1/ai/chat", 503,
            """{"error":{"code":"ai_not_configured","message":"AI is not configured yet."}}""")
        val result = client.testConnection(config)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is AiError.NotConfigured)
        assertEquals("AI is not configured yet.", error?.message)
    }

    @Test
    fun testConnection_rateLimitedOn429() = runBlocking {
        stub.respond("/v1/ai/chat", 429,
            """{"error":{"code":"rate_limited","message":"Daily limit reached."},"limit":50,"usedToday":50}""")
        val result = client.testConnection(config)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is AiError.RateLimited)
        assertEquals(50, (error as AiError.RateLimited).usedToday)
        assertEquals(50, error.limit)
    }

    @Test
    fun testConnection_badRequestOnUnknownModel() = runBlocking {
        stub.respond("/v1/ai/chat", 400,
            """{"error":{"code":"unknown_model","message":"Unknown model."}}""")
        val result = client.testConnection(config)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AiError.BadRequest)
    }

    @Test
    fun testConnection_providerErrorOn502() = runBlocking {
        stub.respond("/v1/ai/chat", 502,
            """{"error":{"code":"provider_error","message":"Provider refused."}}""")
        val result = client.testConnection(config)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AiError.ProviderError)
    }

    @Test
    fun translateLyrics_returnsAlignedTranslation() = runBlocking {
        stub.respond("/v1/ai/chat", 200,
            """{"content":"Line one\nLine two"}""")
        val result = client.translateLyrics("Zeile eins\nZeile zwei", config)
        assertTrue(result.isSuccess)
        assertEquals("Line one\nLine two", result.getOrNull())
    }

    @Test
    fun translateLyrics_rejectsMisalignedReply() = runBlocking {
        stub.respond("/v1/ai/chat", 200,
            """{"content":"Only one line"}""")
        val result = client.translateLyrics("Zeile eins\nZeile zwei", config)
        assertTrue(result.isFailure)
    }

    @Test
    fun backendModels_allowlistIsExactlySeven() {
        val ids = BACKEND_MODELS.map { it.id }
        assertEquals(7, ids.size)
        assertTrue("google/gemma-4-26b-a4b-it:free" in ids)
        assertTrue("google/gemini-2.5-flash" in ids)
        assertTrue("x-ai/grok-4.3" in ids)
        assertTrue("deepseek/deepseek-v3.1-terminus" in ids)
        assertTrue("openai/gpt-4o-mini" in ids)
        assertTrue("google/gemini-3-flash-preview" in ids)
        assertTrue("anthropic/claude-sonnet-4.5" in ids)
        assertTrue(isBackendModel("google/gemma-4-26b-a4b-it:free"))
        assertFalse(isBackendModel("gpt-4o"))
        assertFalse(isBackendModel("custom"))
        assertEquals(DEFAULT_BACKEND_MODEL, "google/gemma-4-26b-a4b-it:free")
    }
}
