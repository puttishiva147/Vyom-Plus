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

class VoiceRequestTest {
    private fun one(s: String) = com.shiva.vyomplus.VoiceCommands.parse(s)
    private fun check(s: String, t: String, vararg args: Pair<String, Any>) {
        org.junit.Assert.assertEquals(s, t, one(s)?.t)
        args.forEach { org.junit.Assert.assertEquals(s, it.second, one(s)?.args?.get(it.first)) }
    }

    @org.junit.Test fun appsSearchPowerAndVolume() {
        check("open YouTube", "open", "q" to "youtube")
        check("netflix kholo", "open", "q" to "netflix")
        check("यूट्यूब खोलो", "open", "q" to "youtube")
        check("home kholo", "global", "a" to "home")
        check("youtube par arijit songs chalao", "play", "q" to "arijit songs")
        check("youtube par arijit songs", "search", "q" to "arijit songs", "site" to "youtube")
        check("play arjit sing song", "play", "q" to "arjit sing song")
        check("open youtube and play arijit singh song", "play", "q" to "arijit singh song")
        check("youtube kholo aur kesariya chalao", "play", "q" to "kesariya")
        check("youtube play kesariya", "play", "q" to "kesariya")
        check("arijit singh ka gaana chalao", "play", "q" to "arijit singh ka gaana")
        check("kesariya bajao", "play", "q" to "kesariya")
        check("netflix chalao", "open", "q" to "netflix")
        check("prime video chalao", "open", "q" to "prime video")
        check("play", "media", "a" to "play")
        check("search weather today", "search", "q" to "weather today", "site" to "google")
        check("search", "vyom", "a" to "spotlight")
        check("TV band karo", "off")
        check("power off", "off")
        check("volume 40", "vol", "d" to "set", "n" to 40)
        check("volume full karo", "vol", "d" to "set", "n" to 100)
        check("volume 5 badhao", "vol", "d" to "up", "n" to 5)
        check("volume kam karo", "vol", "d" to "down")
        check("pause karo", "media", "a" to "pause")
        check("type hello", "text", "s" to "hello")
    }

    @org.junit.Test fun twoRequestsInOneSentence() {
        val both = com.shiva.vyomplus.VoiceCommands.parseAll("youtube kholo aur volume badhao")
        org.junit.Assert.assertEquals(listOf("open", "vol"), both.map { it.t })
        org.junit.Assert.assertEquals(1, com.shiva.vyomplus.VoiceCommands.parseAll("search tom and jerry").size)
    }

    @org.junit.Test fun wakePhrase() {
        val w = com.shiva.vyomplus.VoiceCommands::afterWake
        org.junit.Assert.assertEquals("volume badhao", w("Hey TV volume badhao"))
        org.junit.Assert.assertEquals("", w("ok vyom"))
        org.junit.Assert.assertNull(w("turn on the tv"))
    }
}
