package dev.horizon.android.core.worlds

import org.junit.Assert.assertEquals
import org.junit.Test

class WorldListingTest {

    private fun world(name: String, modified: Long, size: Long = 0L) =
        WorldSummary(name = name, sizeBytes = size, lastModified = modified)

    @Test
    fun newestWorldComesFirst() {
        val sorted = listOf(world("Old", 100), world("New", 300), world("Middle", 200)).sortedForDisplay()
        assertEquals(listOf("New", "Middle", "Old"), sorted.map { it.name })
    }

    @Test
    fun equalTimesFallBackToTheName() {
        val sorted = listOf(world("b", 100), world("A", 100)).sortedForDisplay()
        assertEquals(listOf("A", "b"), sorted.map { it.name })
    }

    @Test
    fun theOrderDoesNotChangeTheInput() {
        val worlds = mutableListOf(world("Old", 100), world("New", 300))
        worlds.sortedForDisplay()
        assertEquals(listOf("Old", "New"), worlds.map { it.name })
    }
}
