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
 * AI Hub LLM client — the Test Connection and translation calls
 * run against an in-memory OkHttp stub, never the real provider.
 * The key in these tests is a fake ("test-key") and only proves
 * the header is sent; no real credential is ever used here.
 */
class AiLlmClientTest {

    private lateinit var stub: StubHttpInterceptor
    private lateinit var client: AiLlmClient

    private val config = AiConfig(
        provider = AiProvider.OPENROUTER,
        apiKey = "test-key",
        baseUrl = "http://localhost/v1/chat/completions",
        model = "openrouter/free",
    )

    @Before
    fun setUp() {
        stub = StubHttpInterceptor()
        val okHttp = OkHttpClient.Builder().addInterceptor(stub).build()
        client = AiLlmClient(okHttp)
    }

    @Test
    fun parseChatContent_readsFirstChoice() {
        val body = """{"choices":[{"message":{"role":"assistant","content":"OK"}}]}"""
        assertEquals("OK", AiLlmClient.parseChatContent(body))
    }

    @Test
    fun parseChatContent_nullOnEmptyChoices() {
        assertNull(AiLlmClient.parseChatContent("""{"choices":[]}"""))
    }

    @Test
    fun parseChatContent_nullOnMalformedBody() {
        assertNull(AiLlmClient.parseChatContent("not json"))
    }

    @Test
    fun parseErrorMessage_readsNestedError() {
        val body = """{"error":{"message":"Incorrect API key provided."}}"""
        assertEquals(
            "Incorrect API key provided.",
            AiLlmClient.parseErrorMessage(body, "fallback"),
        )
    }

    @Test
    fun parseErrorMessage_fallsBackWhenNoMessage() {
        assertEquals("fallback", AiLlmClient.parseErrorMessage("{}", "fallback"))
    }

    @Test
    fun chatBody_carriesModelAndMessages() {
        val json = JSONObject(client.chatBody("gpt-4o-mini", "sys", "hi", 8))
        assertEquals("gpt-4o-mini", json.getString("model"))
        assertEquals(8, json.getInt("max_tokens"))
        val messages = json.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
    }

    @Test
    fun buildRequest_sendsBearerKey() {
        val request = client.buildRequest(config, "{}")
        assertEquals("Bearer test-key", request?.header("Authorization"))
        assertEquals("http://localhost/v1/chat/completions", request?.url.toString())
    }

    @Test
    fun buildRequest_nullOnBadUrl() {
        assertNull(client.buildRequest(config.copy(baseUrl = "://bad"), "{}"))
    }

    @Test
    fun testConnection_successOnOkReply() = runBlocking {
        stub.respond("/v1/chat/completions", 200,
            """{"choices":[{"message":{"role":"assistant","content":"OK"}}]}""")
        val result = client.testConnection(config)
        assertTrue(result.isSuccess)
        assertEquals("OK", result.getOrNull())
    }

    @Test
    fun testConnection_failureOn401WithProviderMessage() = runBlocking {
        stub.respond("/v1/chat/completions", 401,
            """{"error":{"message":"Incorrect API key provided."}}""")
        val result = client.testConnection(config)
        assertTrue(result.isFailure)
        assertEquals(
            "Incorrect API key provided.",
            result.exceptionOrNull()?.message,
        )
    }

    @Test
    fun testConnection_failureWithoutKey() = runBlocking {
        val result = client.testConnection(config.copy(apiKey = ""))
        assertTrue(result.isFailure)
        assertEquals(0, stub.callsTo("/v1/chat/completions"))
    }

    @Test
    fun translateLyrics_returnsAlignedTranslation() = runBlocking {
        stub.respond("/v1/chat/completions", 200,
            """{"choices":[{"message":{"role":"assistant","content":"Line one\nLine two"}}]}""")
        val result = client.translateLyrics("Zeile eins\nZeile zwei", config)
        assertTrue(result.isSuccess)
        assertEquals("Line one\nLine two", result.getOrNull())
    }

    @Test
    fun translateLyrics_rejectsMisalignedReply() = runBlocking {
        stub.respond("/v1/chat/completions", 200,
            """{"choices":[{"message":{"role":"assistant","content":"Only one line"}}]}""")
        val result = client.translateLyrics("Zeile eins\nZeile zwei", config)
        assertTrue(result.isFailure)
    }

    @Test
    fun providerDefaults_openRouterIsDefault() {
        assertEquals(AiProvider.OPENROUTER, AiProvider.fromId(null))
        assertEquals(AiProvider.OPENROUTER, AiProvider.fromId("unknown"))
        assertEquals(AiProvider.GOOGLE, AiProvider.fromId("google"))
    }

    @Test
    fun modelsFor_openRouterListsEchoModels() {
        val ids = modelsFor(AiProvider.OPENROUTER).map { it.id }
        assertTrue("openrouter/free" in ids)
        assertTrue("google/gemini-2.5-flash" in ids)
        assertTrue("x-ai/grok-4.1-fast" in ids)
        assertTrue("deepseek/deepseek-v3.1-terminus:exacto" in ids)
        assertTrue("openai/gpt-4o-mini" in ids)
        assertTrue("google/gemini-3-flash-preview" in ids)
        assertTrue(CUSTOM_MODEL_ID in ids)
    }

    @Test
    fun modelsFor_eachProviderHasItsOwnList() {
        assertTrue(modelsFor(AiProvider.GOOGLE).any { it.id == "gemini-2.5-flash" })
        assertTrue(modelsFor(AiProvider.OPENAI).any { it.id == "gpt-4o-mini" })
        assertTrue(modelsFor(AiProvider.XAI).any { it.id == "grok-4.1-fast" })
        assertTrue(modelsFor(AiProvider.DEEPSEEK).any { it.id == "deepseek-chat" })
        assertFalse(modelsFor(AiProvider.GOOGLE).any { it.id == "openrouter/free" })
    }
}
