package com.mozammil.verieon.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Multi-select state tests (Library slice, after 2.6). */
class MultiSelectTest {

    @Test
    fun toggleAddsThenRemoves() {
        val one = MultiSelect().toggle("a")
        assertTrue(one.isSelected("a"))
        assertEquals(1, one.count)
        assertTrue(one.toggle("a").isEmpty)
    }

    @Test
    fun toggleIsImmutable() {
        val empty = MultiSelect()
        val one = empty.toggle("a")
        assertTrue(empty.isEmpty)
        assertEquals(1, one.count)
    }

    @Test
    fun selectAllAndClear() {
        val all = MultiSelect().selectAll(listOf("a", "b", "c"))
        assertEquals(3, all.count)
        assertTrue(all.isSelected("b"))
        assertTrue(all.clear().isEmpty)
    }

    @Test
    fun selectAllKeepsExisting() {
        val state = MultiSelect(setOf("a")).selectAll(listOf("b"))
        assertEquals(setOf("a", "b"), state.selected)
    }

    @Test
    fun isEmptyAndCount() {
        assertTrue(MultiSelect().isEmpty)
        assertFalse(MultiSelect(setOf("x")).isEmpty)
    }
}
