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
    fun safeReadsBackslashesAsSeparators() {
        assertTrue(BundleRules.safe("data\\block-tags.json"))
        assertFalse(BundleRules.safe("\\data\\x"))
        assertFalse(BundleRules.safe("C:/data/x"))
    }

    @Test
    fun completeAcceptsAFolderWithTheMarker() {
        val folder = temporary.newFolder()
        File(folder, BundleRules.MARKER).writeText("{}")

        assertTrue(BundleRules.complete(folder))
    }

    @Test
    fun completeRejectsAFolderWithoutTheMarker() {
        val folder = temporary.newFolder()

        assertFalse(BundleRules.complete(folder))

        File(folder, BundleRules.MARKER).mkdirs()
        assertFalse("a directory is not the marker file", BundleRules.complete(folder))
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
        assertFalse(previous.exists())
    }

    @Test
    fun promoteDropsAStalePreviousFolder() {
        val root = temporary.newFolder()
        val bundle = File(root, "26.3").apply {
            mkdirs()
            File(this, "old.txt").writeText("old")
        }
        val staging = File(root, "26.3.import").apply {
            mkdirs()
            File(this, BundleRules.MARKER).writeText("{}")
        }
        val previous = File(root, "26.3.previous").apply {
            mkdirs()
            File(this, "stale.txt").writeText("stale")
        }

        BundleRules.promote(staging, bundle, previous)

        assertTrue(File(bundle, BundleRules.MARKER).isFile)
        assertFalse(File(bundle, "old.txt").exists())
        assertFalse(File(bundle, "stale.txt").exists())
        assertFalse(previous.exists())
        assertFalse(staging.exists())
    }
}
