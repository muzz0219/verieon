package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.domain.ai.AiProvider
import com.mozammil.verieon.model.Track
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AI playlist tools (fix/features-discovery): prompt parsing, Brain scoring, LLM list parsing. */
class AiPlaylistsTest {

    private fun track(id: String, artist: String, title: String, album: String? = null) =
        Track(id, title, artist, album, 200L, null)

    @Test
    fun `parsePrompt strips stop-words and spots time and energy`() {
        val parsed = parsePrompt("Make me a playlist for workout tonight please")
        assertTrue(parsed.words.contains("workout"))
        assertTrue(parsed.words.contains("tonight").not() || parsed.timeOfDay == "night")
        assertEquals("night", parsed.timeOfDay)
        assertTrue(parsed.highEnergy)
        assertFalse(parsed.calm)
        assertFalse(parsed.words.contains("playlist"))
        assertFalse(parsed.words.contains("make"))
    }

    @Test
    fun `parsePrompt spots calm`() {
        val parsed = parsePrompt("rainy evening lofi focus")
        assertTrue(parsed.calm)
        assertEquals("evening", parsed.timeOfDay)
        assertTrue(parsed.words.contains("lofi"))
    }

    @Test
    fun `scorePromptMatch ranks word hits above taste alone`() {
        val keywords = parsePrompt("lofi focus")
        val matching = track("a", "Lofi Girl", "Focus Beats")
        val other = track("b", "Metal Band", "Scream")
        assertTrue(scorePromptMatch(matching, keywords, playCount = 0, liked = false) > 0f)
        assertEquals(0f, scorePromptMatch(other, keywords, playCount = 10, liked = true), 0.001f)
    }

    @Test
    fun `scorePromptMatch with no content words falls back to taste`() {
        val keywords = parsePrompt("make me a playlist")
        assertTrue(keywords.words.isEmpty())
        assertTrue(scorePromptMatch(track("a", "A", "S"), keywords, playCount = 4, liked = true) > 0f)
        assertEquals(0f, scorePromptMatch(track("b", "B", "S"), keywords, playCount = 0, liked = false), 0.001f)
    }

    @Test
    fun `parseLlmTrackList reads a bare array`() {
        val reply = """[{"artist":"Adele","title":"Hello"},{"artist":"Queen","title":"Bohemian Rhapsody"}]"""
        val pairs = parseLlmTrackList(reply)
        assertEquals(listOf("Adele" to "Hello", "Queen" to "Bohemian Rhapsody"), pairs)
    }

    @Test
    fun `parseLlmTrackList tolerates prose around the JSON and drops blank pairs`() {
        val reply = "Here is your playlist:\n[{\"artist\":\"A\",\"title\":\"One\"},{\"artist\":\"\",\"title\":\"Two\"}]\nEnjoy!"
        assertEquals(listOf("A" to "One"), parseLlmTrackList(reply))
    }

    @Test
    fun `parseLlmTrackList returns empty when there is no array`() {
        assertTrue(parseLlmTrackList("Sorry, I cannot do that.").isEmpty())
        assertTrue(parseLlmTrackList("").isEmpty())
    }

    @Test
    fun `resolveConfig uses the provider default unless overridden`() {
        val llm = AiPlaylistLlm(OkHttpClient())
        val openRouter = llm.resolveConfig(AiProvider.OPENROUTER, "", "", "")
        assertEquals("https://openrouter.ai/api/v1/chat/completions", openRouter.endpoint)
        assertEquals("openrouter/free", openRouter.model)
        val custom = llm.resolveConfig(AiProvider.CUSTOM, "https://example.com/v1/chat", "custom", "my-model")
        assertEquals("https://example.com/v1/chat", custom.endpoint)
        assertEquals("my-model", custom.model)
        val picked = llm.resolveConfig(AiProvider.OPENAI, "", "gpt-4o", "")
        assertEquals("gpt-4o", picked.model)
    }
}
