package com.mozammil.verieon.ui.avatar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Avatar system — Style B (3D), 30 Nov 2026: ten image-backed
 * avatars, 5 male / 5 female, with a deterministic default and a
 * resolve that never returns null — an unknown stored id falls back
 * to the default instead of crashing the nav icon. Avatars are
 * nameless by the user's rule: no name field exists at all, and the
 * user's own name lives separately in PreferencesStore.userName.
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
    fun `every avatar has a unique id and a distinct drawable`() {
        val ids = Avatar.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        val resIds = Avatar.all.map { it.resId }
        assertEquals(resIds.size, resIds.toSet().size)
        assertTrue(Avatar.all.all { it.resId != 0 })
    }

    @Test
    fun `stored ids are stable across the art change`() {
        // Old cartoon set used the same ids — an existing choice
        // keeps resolving after the Style B swap.
        assertTrue(Avatar.all.map { it.id }.containsAll(
            listOf("m1", "m2", "m3", "m4", "m5", "f1", "f2", "f3", "f4", "f5"),
        ))
    }

    @Test
    fun `default avatar is the first male avatar`() {
        assertEquals(Avatar.all.first(), Avatar.DEFAULT)
        assertEquals("m1", Avatar.DEFAULT.id)
    }

    @Test
    fun `resolve returns the avatar for a known id`() {
        assertEquals("f3", Avatar.resolve("f3").id)
        assertEquals("m5", Avatar.resolve("m5").id)
    }

    @Test
    fun `resolve falls back to the default for unknown or blank ids`() {
        assertEquals(Avatar.DEFAULT, Avatar.resolve("nope"))
        assertEquals(Avatar.DEFAULT, Avatar.resolve(""))
        assertEquals(Avatar.DEFAULT, Avatar.resolve(null))
    }
}
