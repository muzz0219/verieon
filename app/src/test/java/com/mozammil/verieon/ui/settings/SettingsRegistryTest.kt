package com.mozammil.verieon.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 1, fix #1 — the typed Settings registry
 * (ARCHITECTURE.md §9): registry-backed search + the Simple /
 * Advanced split. Pure JVM tests.
 */
class SettingsRegistryTest {

    @Test
    fun `every entry has a unique key`() {
        val keys = SettingsRegistry.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `every entry names a real section`() {
        for (entry in SettingsRegistry.all) {
            assertTrue(
                "unknown group ${entry.group} for ${entry.key}",
                entry.group in SettingsRegistry.groupOrder,
            )
        }
    }

    @Test
    fun `every entry has a title and a one-line description`() {
        for (entry in SettingsRegistry.all) {
            assertTrue(entry.title.isNotBlank())
            assertTrue(entry.description.isNotBlank())
        }
    }

    @Test
    fun `simple plus advanced covers the whole registry`() {
        assertEquals(
            SettingsRegistry.all.size,
            SettingsRegistry.simpleEntries.size + SettingsRegistry.advancedEntries.size,
        )
        assertTrue(SettingsRegistry.simpleEntries.isNotEmpty())
        assertTrue(SettingsRegistry.advancedEntries.isNotEmpty())
    }

    @Test
    fun `the skin setting is in Appearance and Simple`() {
        val skin = SettingsRegistry.all.first { it.key == "skin" }
        assertEquals(SettingsRegistry.GROUP_APPEARANCE, skin.group)
        assertTrue(skin.simple)
    }

    @Test
    fun `advanced playback settings are Advanced only`() {
        for (key in listOf("eq_enabled", "night_mode", "skip_silence", "persistent_queue")) {
            val entry = SettingsRegistry.all.first { it.key == key }
            assertFalse("$key must be Advanced", entry.simple)
            assertEquals(SettingsRegistry.GROUP_PLAYBACK, entry.group)
        }
    }

    @Test
    fun `network settings are Advanced only`() {
        for (key in listOf("proxy", "ip_version", "remote_client_config")) {
            val entry = SettingsRegistry.all.first { it.key == key }
            assertFalse("$key must be Advanced", entry.simple)
            assertEquals(SettingsRegistry.GROUP_NETWORK, entry.group)
        }
    }

    @Test
    fun `blank query searches nothing`() {
        assertTrue(SettingsRegistry.search("").isEmpty())
        assertTrue(SettingsRegistry.search("   ").isEmpty())
    }

    @Test
    fun `title match finds the setting`() {
        val results = SettingsRegistry.search("Liquid Glass")
        assertEquals(listOf("liquid_glass"), results.map { it.key })
    }

    @Test
    fun `keyword match finds the setting`() {
        val results = SettingsRegistry.search("equalizer")
        assertEquals(listOf("eq_enabled"), results.map { it.key })
    }

    @Test
    fun `description match finds the setting`() {
        assertTrue(SettingsRegistry.search("sleep timer").map { it.key }
            .contains("fade_out_seconds"))
    }

    @Test
    fun `search is case-insensitive`() {
        assertEquals(
            SettingsRegistry.search("liquid glass").map { it.key },
            SettingsRegistry.search("LIQUID GLASS").map { it.key },
        )
    }

    @Test
    fun `title matches rank before description matches`() {
        // "Skin" is a title hit; "theme" only appears in its
        // keywords/description, so the title hit comes first.
        val results = SettingsRegistry.search("skin")
        assertEquals("skin", results.first().key)
    }

    @Test
    fun `unknown query returns nothing`() {
        assertTrue(SettingsRegistry.search("zzzz-no-such-setting").isEmpty())
    }
}
