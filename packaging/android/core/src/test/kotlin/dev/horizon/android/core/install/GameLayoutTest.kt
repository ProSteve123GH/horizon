package dev.horizon.android.core.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameLayoutTest {

    @Test
    fun officialLayoutUsesTheVersionAndIndexNames() {
        assertEquals("versions/26.3/26.3.json", GameLayout.versionJson)
        assertEquals("versions/26.3/26.3.jar", GameLayout.clientJar)
        assertEquals("assets/indexes/34.json", GameLayout.assetIndex)
    }

    @Test
    fun objectPathFilesUnderTheFirstTwoDigits() {
        assertEquals(
            "assets/objects/01/0123456789abcdef0123456789abcdef01234567",
            GameLayout.objectPath("0123456789abcdef0123456789abcdef01234567"),
        )
    }

    @Test
    fun objectPathTakesThePrefixFromTheHashItself() {
        assertEquals(
            "assets/objects/ff/ff00aabbccddeeff00112233445566778899aabb",
            GameLayout.objectPath("ff00aabbccddeeff00112233445566778899aabb"),
        )
    }

    @Test
    fun objectPathKeepsAShortHashBelowItsOwnPrefix() {
        assertEquals("assets/objects/ab/abc", GameLayout.objectPath("abc"))
        assertEquals("assets/objects/a/a", GameLayout.objectPath("a"))
    }

    @Test
    fun sha1HexAcceptsFortyLowercaseHexDigits() {
        assertTrue(GameLayout.isSha1Hex("0123456789abcdef0123456789abcdef01234567"))
        assertTrue(GameLayout.isSha1Hex("ffffffffffffffffffffffffffffffffffffffff"))
    }

    @Test
    fun sha1HexRejectsAnythingElse() {
        assertFalse("empty", GameLayout.isSha1Hex(""))
        assertFalse("too short", GameLayout.isSha1Hex("0123456789abcdef0123456789abcdef0123456"))
        assertFalse("too long", GameLayout.isSha1Hex("0123456789abcdef0123456789abcdef012345678"))
        assertFalse("uppercase", GameLayout.isSha1Hex("0123456789ABCDEF0123456789abcdef01234567"))
        assertFalse("not hex", GameLayout.isSha1Hex("g123456789abcdef0123456789abcdef01234567"))
    }
}
