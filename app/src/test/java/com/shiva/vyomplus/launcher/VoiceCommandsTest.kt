package com.shiva.vyomplus.launcher

import com.shiva.vyomplus.VoiceCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandsTest {
    private fun label(s: String) = VoiceCommands.parse(s)?.label

    @Test fun english() {
        assertEquals("Volume up", label("Increase the volume."))
        assertEquals("Volume down", label("turn the sound down"))
        assertEquals("Scroll down", label("scroll down"))
        assertEquals("Home", label("go home"))
        assertEquals("Up", label("up"))
        assertEquals("OK", label("okay"))
    }

    @Test fun hinglishAndHindi() {
        assertEquals("Volume up", label("awaaz badhao"))
        assertEquals("Volume down", label("volume kam karo"))
        assertEquals("Volume up", label("आवाज़ बढ़ाओ"))
        assertEquals("Volume up", label("आवाज बढाओ"))
        assertEquals("Back", label("पीछे जाओ।"))
        assertEquals("Down", label("नीचे"))
        assertEquals("Scroll up", label("upar scroll karo"))
    }

    @Test fun ordinarySentenceIsNotACommand() = assertNull(label("my name is shiva"))

    @Test fun searchMatching() {
        assertEquals(true, matchesQuery("YouTube", "yt"))
        assertEquals(true, matchesQuery("Google Maps", "gm"))
        assertEquals(true, matchesQuery("Play Store", "playstore"))
        assertEquals(false, matchesQuery("Camera", "xyz"))
    }
}
