package com.mozammil.octave.domain.lyrics

import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

/**
 * Slice 2.4: lyric translation (§7.4) — Google web endpoint first,
 * LibreTranslate fallback, tone post-rules. The network half runs
 * against a local HTTP server; the parse half runs on inline
 * response bodies.
 */
class TranslatorTest {

    private lateinit var server: HttpServer
    private lateinit var translator: Translator

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress(0), 0)
        server.start()
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        translator = Translator(
            okHttpClient = OkHttpClient(),
            googleBaseUrl = "$baseUrl/google",
            libreTranslateBaseUrl = "$baseUrl/libre",
        )
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun respond(path: String, status: Int, body: String) {
        server.createContext(path) { exchange ->
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    @Test
    fun parseGoogleResponseJoinsSentences() {
        val body = "[[[\"Hello world\",\"नमस्ते दुनिया\",null,null,1]],null,\"en\"]"
        assertEquals("Hello world", Translator.parseGoogleResponse(body))
    }

    @Test
    fun parseGoogleResponseRejectsMalformed() {
        assertNull(Translator.parseGoogleResponse("not json"))
        assertNull(Translator.parseGoogleResponse("[]"))
        assertNull(Translator.parseGoogleResponse("[[[]]]"))
    }

    @Test
    fun parseLibreResponseReadsField() {
        assertEquals(
            "Hello world",
            Translator.parseLibreResponse("{\"translatedText\":\"Hello world\"}"),
        )
        assertNull(Translator.parseLibreResponse("{}"))
        assertNull(Translator.parseLibreResponse("not json"))
    }

    @Test
    fun translateUsesGoogleFirst() = runBlockingTest {
        respond(
            "/google/translate_a/single",
            200,
            "[[[\"Line one\\n\",\"पंक्ति एक\",null,null,1],[\"Line two\",\"पंक्ति दो\",null,null,1]],null,\"hi\"]",
        )
        val result = translator.translate("पंक्ति एक\nपंक्ति दो", "en")
        assertTrue(result.isSuccess)
        assertEquals("Line one\nLine two", result.getOrNull())
    }

    @Test
    fun translateFallsBackToLibreWhenGoogleFails() = runBlockingTest {
        respond("/google/translate_a/single", 500, "boom")
        respond("/libre/translate", 200, "{\"translatedText\":\"Line one\\nLine two\"}")
        val result = translator.translate("पंक्ति एक\nपंक्ति दो", "en")
        assertTrue(result.isSuccess)
        assertEquals("Line one\nLine two", result.getOrNull())
    }

    @Test
    fun translateFailsWhenBothProvidersFail() = runBlockingTest {
        respond("/google/translate_a/single", 500, "boom")
        respond("/libre/translate", 500, "boom")
        val result = translator.translate("पंक्ति एक", "en")
        assertTrue(result.isFailure)
    }

    @Test
    fun toneCasualContractsEnglish() {
        val text = "I am going to see you, it is not far."
        assertEquals(
            "I'm gonna see you, it's not far.",
            ToneRules.apply(text, TranslationTone.CASUAL, "en"),
        )
    }

    @Test
    fun toneFormalExpandsEnglish() {
        val text = "I'm gonna see you, it's not far."
        assertEquals(
            "I am going to see you, it is not far.",
            ToneRules.apply(text, TranslationTone.FORMAL, "en"),
        )
    }

    @Test
    fun toneNeutralIsIdentityAndHindiUntouched() {
        val text = "I am going to see you."
        assertEquals(text, ToneRules.apply(text, TranslationTone.NEUTRAL, "en"))
        assertEquals(text, ToneRules.apply(text, TranslationTone.CASUAL, "hi"))
        assertEquals(text, ToneRules.apply(text, TranslationTone.FORMAL, "hi"))
    }

    private fun runBlockingTest(block: suspend () -> Unit) {
        kotlinx.coroutines.runBlocking { block() }
    }
}
