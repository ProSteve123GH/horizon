package dev.horizon.android.core.install

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportRulesTest {

    @Test
    fun keepsTheVersionFilesTheIndexAndObjects() {
        assertTrue(ImportRules.keep("versions/26.3/26.3.json"))
        assertTrue(ImportRules.keep("versions/26.3/26.3.jar"))
        assertTrue(ImportRules.keep("assets/indexes/34.json"))
        assertTrue(ImportRules.keep("assets/objects/ab/abcdef0123456789abcdef0123456789abcdef01"))
    }

    @Test
    fun skipsEverythingElseInAMinecraftFolder() {
        assertFalse(ImportRules.keep("options.txt"))
        assertFalse(ImportRules.keep("saves/world/level.dat"))
        assertFalse(ImportRules.keep("logs/latest.log"))
        assertFalse(ImportRules.keep("mods/example.jar"))
        assertFalse(ImportRules.keep("libraries/com/mojang/logging/1.0/logging-1.0.jar"))
        assertFalse(ImportRules.keep("resourcepacks/pack.zip"))
        assertFalse(ImportRules.keep("screenshots/shot.png"))
        assertFalse(ImportRules.keep("versions/26.3/26.3.json.bak"))
        assertFalse(ImportRules.keep("assets/indexes/33.json"))
        assertFalse(ImportRules.keep("assets/objects/"))
    }

    @Test
    fun rejectsTraversalAndAbsolutePaths() {
        assertFalse(ImportRules.keep("../26.3.jar"))
        assertFalse(ImportRules.keep("versions/../../options.txt"))
        assertFalse(ImportRules.keep("assets/objects/../../options.txt"))
        assertFalse(ImportRules.keep("/assets/objects/ab/abcdef0123456789abcdef0123456789abcdef01"))
    }

    @Test
    fun followsTheGivenVersionAndIndex() {
        assertTrue(ImportRules.keep("versions/1.21.4/1.21.4.jar", version = "1.21.4", index = "17"))
        assertTrue(ImportRules.keep("assets/indexes/17.json", version = "1.21.4", index = "17"))
        assertFalse(ImportRules.keep("versions/26.3/26.3.jar", version = "1.21.4"))
    }
}
