package com.shiva.vyomplus

/** A command that VYOM's RemoteServer already understands (see InputBridge / VyomInputService). */
data class TvCommand(val t: String, val args: Map<String, Any>, val label: String)

/** Turns a spoken sentence (English, Hinglish or Hindi) into a TV command. */
object VoiceCommands {
    /** Speech services spell Hindi inconsistently (आवाज़ / आवाज), so dots under letters are ignored. */
    private fun plain(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
        .replace("\u093C", "").replace('\u0901', '\u0902')

    private fun has(s: String, vararg words: String) = words.any {
        val w = plain(it)
        // Hindi words take endings, so they are matched inside the sentence; English must be whole words.
        if (w.any { c -> c.code in 0x900..0x97F }) s.contains(w) else " $s ".contains(" $w ")
    }

    private fun g(a: String, l: String) = TvCommand("global", mapOf("a" to a), l)
    private fun k(key: String, l: String) = TvCommand("key", mapOf("k" to key), l)
    private fun vol(d: String, l: String) = TvCommand("vol", mapOf("d" to d), l)
    private fun v(a: String, l: String) = TvCommand("vyom", mapOf("a" to a), l)
    private fun scroll(dy: Int, l: String) = TvCommand("scroll", mapOf("dy" to dy), l)

    /** Returns null when the sentence is not a known command (caller may type it instead). */
    fun parse(raw: String): TvCommand? {
        val s = plain(raw.lowercase()).replace(Regex("[.,!?।]"), " ").trim().replace(Regex("\\s+"), " ")
        val sound = has(s, "volume", "sound", "awaz", "aawaz", "awaaz", "aavaaz", "आवाज", "वॉल्यूम", "वोल्यूम", "वाल्यूम", "साउंड")
        val more = has(s, "up", "increase", "raise", "high", "badhao", "badha do", "badhaiye", "badhado", "tez", "बढ़ा", "तेज", "अप")
        val less = has(s, "down", "decrease", "lower", "reduce", "low", "kam", "ghatao", "dheere", "dheemi", "कम", "घटा", "धीम", "धीरे", "डाउन")
        val scrolling = has(s, "scroll", "swipe", "स्क्रॉल", "स्क्रोल")
        val up = more || has(s, "upar", "uper", "oopar", "ऊपर", "उपर")
        val down = less || has(s, "neeche", "niche", "nichay", "नीचे")
        return when {
            has(s, "mute", "unmute", "silent", "chup", "म्यूट", "चुप") -> vol("mute", "Mute")
            has(s, "louder") || (sound && more) -> vol("up", "Volume up")
            has(s, "quieter", "softer") || (sound && less) -> vol("down", "Volume down")
            scrolling && down -> scroll(500, "Scroll down")
            scrolling && up -> scroll(-500, "Scroll up")
            has(s, "back", "peeche", "piche", "pichhe", "wapas", "wapis", "vapas", "पीछे", "वापस", "बैक") -> g("back", "Back")
            has(s, "home", "ghar", "घर", "होम") -> g("home", "Home")
            has(s, "recents", "recent", "recent apps", "switch app", "रीसेंट") -> g("recents", "Recent apps")
            has(s, "notification", "notifications", "नोटिफिकेशन") -> g("notifications", "Notifications")
            has(s, "screenshot", "screen shot", "स्क्रीनशॉट") -> g("screenshot", "Screenshot")
            has(s, "lock", "लॉक") -> g("lock", "Lock")
            has(s, "power", "power menu", "पावर") -> g("power", "Power menu")
            has(s, "spotlight", "search", "khojo", "सर्च", "खोज") -> v("spotlight", "Spotlight")
            has(s, "terminal", "टर्मिनल") -> v("terminal", "Terminal")
            has(s, "long press", "hold", "लॉन्ग प्रेस") -> TvCommand("long", emptyMap(), "Long press")
            has(s, "click", "tap", "क्लिक", "टैप") -> TvCommand("tap", emptyMap(), "Click")
            has(s, "enter", "एंटर") -> k("enter", "Enter")
            has(s, "left", "baye", "baayen", "baen", "बाएं", "बायें", "बांये", "लेफ्ट") -> k("left", "Left")
            has(s, "right", "daye", "daayen", "dahine", "दाएं", "दायें", "दाहिने", "राइट") -> k("right", "Right")
            up -> k("up", "Up")
            down -> k("down", "Down")
            has(s, "ok", "okay", "select", "chuno", "ओके", "सेलेक्ट", "चुनो") -> k("ok", "OK")
            else -> null
        }
    }
}
