package dev.horizon.android.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionInfoTest {

    @Test
    fun isTargetMatchesOnlyTheTargetVersion() {
        val target = MinecraftVersion(id = MinecraftVersion.TARGET, url = "https://example.com/26.3.json")
        val other = MinecraftVersion(id = "1.21.4", url = "https://example.com/1.21.4.json")

        assertTrue(target.isTarget())
        assertFalse(other.isTarget())
    }
}
