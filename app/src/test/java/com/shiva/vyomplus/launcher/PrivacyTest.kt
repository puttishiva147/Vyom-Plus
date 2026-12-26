package com.shiva.vyomplus.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyTest {
    @Test fun pinPauseGrowsEveryFiveWrongTries() {
        assertEquals(listOf(0L, 0L, 30_000L), listOf(1, 4, 5).map(::pinPauseMs))
        assertEquals(listOf(0L, 60_000L, 300_000L, 300_000L), listOf(9, 10, 15, 40).map(::pinPauseMs))
    }

    @Test fun everyDocumentHasText() {
        listOf(PRIVACY_POLICY, TERMS, DATA_USED, THIRD_PARTIES, PERMISSIONS, SECURITY).forEach { doc ->
            assertTrue(doc.title, doc.sections.isNotEmpty() && doc.sections.all { it.first.isNotBlank() && it.second.isNotBlank() })
        }
    }
}
