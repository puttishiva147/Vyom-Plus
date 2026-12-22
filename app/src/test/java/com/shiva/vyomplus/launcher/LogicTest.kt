package com.shiva.vyomplus.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogicTest {
    @Test fun swipesNeedDistanceAndDirection() {
        assertEquals(Swipe.UP, classifySwipe(5f, -90f, 60f))
        assertEquals(Swipe.RIGHT, classifySwipe(90f, 10f, 60f))
        assertNull(classifySwipe(0f, 40f, 60f))
        assertNull(classifySwipe(80f, 80f, 60f))
    }

    @Test fun tilesRoundTripAndDropUnknownOrRepeated() {
        val known = setOf("wifi", "bt")
        val defaults = listOf(TileSpec("wifi", true))
        assertEquals(defaults, decodeTiles("", known, defaults))
        assertEquals(emptyList<TileSpec>(), decodeTiles("-", known, defaults))
        val tiles = listOf(TileSpec("bt", false), TileSpec("wifi", true))
        assertEquals(tiles, decodeTiles(encodeTiles(tiles) + ",old:1,bt:2", known, defaults))
    }

    @Test fun tileRowsNeverOverflow() {
        val rows = tileRows(listOf(TileSpec("a", true), TileSpec("b", false), TileSpec("c", true), TileSpec("d", false)), 4)
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), rows.map { r -> r.map { it.id } })
    }

    @Test fun clockWords() {
        assertEquals("twelve" to "o'clock", timeInWords(0, 0))
        assertEquals("four" to "oh five", timeInWords(16, 5))
        assertEquals("one" to "forty five", timeInWords(13, 45))
    }
}
