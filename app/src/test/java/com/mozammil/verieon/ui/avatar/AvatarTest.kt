package com.mozammil.verieon.ui.avatar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Avatar system (organisation pass, 30 Nov 2026): ten Compose-drawn
 * avatars, 5 male / 5 female, with a deterministic default and a
 * resolve that never returns null — an unknown stored id falls back
 * to the default instead of crashing the nav icon.
 */
class AvatarTest {

    @Test
    fun `ten avatars, five male and five female`() {
        assertEquals(10, Avatar.all.size)
        assertEquals(
            5,
            Avatar.all.count { it.gender == AvatarGender.MALE },
        )
        assertEquals(
            5,
            Avatar.all.count { it.gender == AvatarGender.FEMALE },
        )
    }

    @Test
    fun `every avatar has a unique id and a name`() {
        val ids = Avatar.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(Avatar.all.all { it.name.isNotBlank() })
    }

    @Test
    fun `every avatar has a distinct hair style`() {
        // Ten avatars, ten looks — no two share a hair style.
        val styles = Avatar.all.map { it.hairStyle }
        assertEquals(styles.size, styles.toSet().size)
    }

    @Test
    fun `default avatar is the first male avatar`() {
        assertEquals(Avatar.all.first(), Avatar.DEFAULT)
        assertEquals("m1", Avatar.DEFAULT.id)
    }

    @Test
    fun `resolve returns the avatar for a known id`() {
        assertEquals("f3", Avatar.resolve("f3").id)
        assertEquals("Zara", Avatar.resolve("f3").name)
        assertEquals("m5", Avatar.resolve("m5").id)
    }

    @Test
    fun `resolve falls back to the default for unknown or blank ids`() {
        assertEquals(Avatar.DEFAULT, Avatar.resolve("nope"))
        assertEquals(Avatar.DEFAULT, Avatar.resolve(""))
        assertEquals(Avatar.DEFAULT, Avatar.resolve(null))
    }
}
