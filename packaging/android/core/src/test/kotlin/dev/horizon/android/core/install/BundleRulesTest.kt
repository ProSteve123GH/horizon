package dev.horizon.android.core.install

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class BundleRulesTest {

    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun acceptsRelativePaths() {
        assertTrue(BundleRules.safe("horizon-resources.json"))
        assertTrue(BundleRules.safe("data/block-tags.json"))
        assertTrue(BundleRules.safe("a/./b"))
    }

    @Test
    fun rejectsTraversalAndAbsolutePaths() {
        assertFalse(BundleRules.safe("../horizon-resources.json"))
        assertFalse(BundleRules.safe("data/../../x"))
        assertFalse(BundleRules.safe("/data/x"))
        assertFalse(BundleRules.safe("C:\\data\\x"))
        assertFalse(BundleRules.safe("data\\..\\x"))
    }

    @Test
    fun promoteReplacesTheOldBundle() {
        val root = temporary.newFolder()
        val bundle = File(root, "26.3").apply {
            mkdirs()
            File(this, "old.txt").writeText("old")
        }
        val staging = File(root, "26.3.import").apply {
            mkdirs()
            File(this, BundleRules.MARKER).writeText("{}")
        }
        val previous = File(root, "26.3.previous")

        BundleRules.promote(staging, bundle, previous)

        assertTrue(File(bundle, BundleRules.MARKER).isFile)
        assertFalse(File(bundle, "old.txt").exists())
        assertFalse(previous.exists())
        assertFalse(staging.exists())
    }

    @Test
    fun promoteRefusesAnIncompleteStaging() {
        val root = temporary.newFolder()
        val bundle = File(root, "26.3").apply {
            mkdirs()
            File(this, BundleRules.MARKER).writeText("{}")
        }
        val staging = File(root, "26.3.import").apply { mkdirs() }
        val previous = File(root, "26.3.previous")

        assertThrows(IOException::class.java) { BundleRules.promote(staging, bundle, previous) }

        assertTrue(File(bundle, BundleRules.MARKER).isFile)
        assertTrue(staging.exists())
    }
}
