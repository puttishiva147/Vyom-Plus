package com.shiva.vyomplus.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Compared with byte sequences published by people who captured Google's own remote. */
class GtvProtoTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun pairingMessages() {
        assertArrayEquals(bytes(8, 2, 16, 200, 1, 162, 1, 8, 10, 4, 8, 3, 16, 6, 24, 1), GtvProto.pairingOptions())
        assertArrayEquals(bytes(8, 2, 16, 200, 1, 242, 1, 8, 10, 4, 8, 3, 16, 6, 16, 1), GtvProto.pairingConfiguration())
        assertArrayEquals(bytes(8, 2, 16, 200, 1, 194, 2, 34, 10, 32), GtvProto.pairingSecret(ByteArray(32)).copyOf(10))
    }

    @Test fun remoteMessages() {
        assertArrayEquals(bytes(18, 3, 8, 238, 4), GtvProto.setActive())
        assertArrayEquals(bytes(74, 2, 8, 25), GtvProto.pong(25))
        assertArrayEquals(bytes(82, 4, 8, 24, 16, 3), GtvProto.key(24))
        assertArrayEquals(bytes(210, 5), GtvProto.appLink("https://www.youtube.com").copyOf(2))
        assertEquals(200L, GtvProto.parse(GtvProto.pairingOptions())[2])
    }

    @Test fun typing() = assertEquals(listOf(29, 7, 62), "a0 ".map { GtvProto.keyFor(it) })
}
