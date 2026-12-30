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

    private fun clean(raw: String) = plain(raw.lowercase()).replace(Regex("[.,!?।]"), " ").trim().replace(Regex("\\s+"), " ")

    /** Several requests in one breath ("youtube kholo aur volume badhao"); empty when it is not a command. */
    fun parseAll(raw: String): List<TvCommand> {
        // "open YouTube and play ..." is one request: play it.
        youtubePlay(clean(raw))?.let { return listOf(it) }
        val parts = clean(raw).split(Regex(plain(" (aur|and|phir|then|और|फिर) ")))
        if (parts.size > 1) {
            val each = parts.map { parse(it) }
            // "search tom and jerry" is one search, so it is only split when every part is a command of its own.
            if (each.all { it != null } && each.first()?.t !in setOf("search", "text", "play")) return each.filterNotNull()
        }
        return listOfNotNull(parse(raw))
    }

    private val appNames = mapOf(
        "यूट्यूब" to "youtube", "यू ट्यूब" to "youtube", "नेटफ्लिक्स" to "netflix", "क्रोम" to "chrome", "सेटिंग" to "settings",
        "सेटिंग्स" to "settings", "प्राइम वीडियो" to "prime video", "हॉटस्टार" to "hotstar", "स्पॉटिफाई" to "spotify",
    ).mapKeys { plain(it.key) }

    private fun open(name: String): TvCommand {
        val app = appNames[name] ?: name.removeSuffix(" app").trim()
        return TvCommand("open", mapOf("q" to app), "Open $app")
    }

    private fun search(query: String, youtube: Boolean): TvCommand {
        val q = query.removeSuffix(" on youtube").trim()
        val site = if (youtube || q != query.trim()) "youtube" else "google"
        return TvCommand("search", mapOf("q" to q, "site" to site), "Search $q")
    }

    private fun media(a: String, l: String) = TvCommand("media", mapOf("a" to a), l)

    private fun youtubePlay(s: String): TvCommand? {
        fun match(pattern: String) = Regex(plain(pattern)).matchEntire(s)?.groupValues
        val youtube = "(?:youtube|यूट्यूब)"
        val join = "(?: aur| and| then| phir| fir| और| फिर)?"
        match("(?:open )?$youtube(?: kholo| khol ke| khol kar| open karo| खोलो)?$join (?:play|search(?: for)?) (.+)")?.let { return play(it[1]) }
        match("(?:open )?$youtube (?:kholo|khol ke|khol kar|open karo|खोलो)$join (?:par |pe |पर )?(.+?) (?:chalao|chala do|bajao|play karo|sunao|lagao|search karo|चलाओ|बजाओ|सुनाओ|लगाओ)")
            ?.let { return play(it[1]) }
        return null
    }

    /** Sentences that carry a name or a number: apps, searches, typing, power, playback and volume levels. */
    private fun rich(s: String): TvCommand? {
        fun match(pattern: String) = Regex(plain(pattern)).matchEntire(s)?.groupValues
        match("(?:type|likho|लिखो) (.+)")?.let { return TvCommand("text", mapOf("s" to it[1]), "Type ${it[1]}") }
        match("(.+) (?:type karo|likho|लिखो)")?.let { return TvCommand("text", mapOf("s" to it[1]), "Type ${it[1]}") }

        if (has(s, "power off", "switch off", "turn off", "shutdown", "shut down", "tv off", "tv band", "so jao", "sleep", "standby", "टीवी बंद", "टीवी ऑफ", "पावर ऑफ"))
            return TvCommand("off", emptyMap(), "Power off")

        // With a verb like "chalao" the first result is played; otherwise the list is shown.
        match("(?:youtube|यूट्यूब) (?:par|pe|पर) (.+?) (?:chalao|chala do|bajao|baja do|sunao|lagao|play karo|play|चलाओ|बजाओ|सुनाओ|लगाओ)")
            ?.let { return play(it[1]) }
        match("(?:youtube|यूट्यूब) (?:par|pe|पर) (.+?)(?: search karo| search| dikhao| सर्च करो| दिखाओ)?")
            ?.let { return search(it[1], true) }
        match("(?:search|find)(?: for)? (?!karo$)(.+)")?.let { return search(it[1], false) }
        match("(.+) (?:search karo|search kar do|search kijiye|सर्च करो|खोजो)")?.let { return search(it[1], false) }

        when (s) {
            "play", "resume", "chalu karo", "चलाओ" -> return media("play", "Play")
            "pause", "pause karo", "stop", "roko", "ruko", "रोको", "रुको" -> return media("pause", "Pause")
            "play pause" -> return media("toggle", "Play / pause")
            "next", "next video", "next song", "agla", "अगला" -> return media("next", "Next")
            "previous", "previous video", "previous song", "pichla", "पिछला" -> return media("previous", "Previous")
            "settings", "setting", plain("सेटिंग्स") -> return open("settings")
        }

        if (has(s, "volume", "sound", "awaz", "aawaz", "awaaz", "आवाज", "वॉल्यूम", "वोल्यूम", "साउंड")) {
            val number = Regex("\\d+").find(s)?.value?.toIntOrNull()
            val up = has(s, "up", "increase", "raise", "badhao", "badha do", "tez", "बढ़ा", "तेज")
            val down = has(s, "down", "decrease", "lower", "reduce", "kam", "ghatao", "कम", "घटा")
            if (number != null && (up || down)) {
                val d = if (up) "up" else "down"
                return TvCommand("vol", mapOf("d" to d, "n" to number.coerceIn(1, 30)), "Volume $d $number")
            }
            val level = number ?: when {
                has(s, "full", "max", "maximum", "poora", "पूरा", "फुल") -> 100
                has(s, "half", "aadha", "आधा") -> 50
                has(s, "zero", "जीरो") -> 0
                else -> null
            }
            if (level != null) return TvCommand("vol", mapOf("d" to "set", "n" to level.coerceIn(0, 100)), "Volume ${level.coerceIn(0, 100)}%")
        }

        match("(?:play|bajao|sunao) (.+)")?.let { return play(it[1]) }
        match("(?:open|launch|start) (.+)")?.let { return simple(it[1]) ?: open(it[1]) }
        match("(.+?) (?:kholo|khol do|kholiye|open karo|open kar do|खोलो|खोल दो|ओपन करो)")?.let { return simple(it[1]) ?: open(it[1]) }
        match("(.+?) (?:play karo|play kar do|bajao|baja do|sunao|suna do|बजाओ|सुनाओ|प्ले करो)")?.let { return simple(it[1]) ?: play(it[1]) }
        // "netflix chalao" opens the app; "arijit singh ka gaana chalao" plays it.
        match("(.+?) (?:chalao|chala do|chalu karo|lagao|laga do|चलाओ|चालू करो|लगाओ)")?.let {
            val said = it[1]
            val app = (appNames[said] ?: said).removeSuffix(" app")
            return simple(said) ?: if (app in KNOWN_APPS || ' ' !in app) open(said) else play(said)
        }
        return null
    }

    private val KNOWN_APPS = setOf("youtube", "netflix", "prime video", "amazon prime", "hotstar", "jio hotstar", "disney hotstar", "spotify", "google chrome", "youtube music", "play store", "jio cinema", "sony liv", "zee5")

    private fun play(query: String): TvCommand {
        val q = query.trim().removeSuffix(" on youtube").removeSuffix(" youtube par").removeSuffix(" youtube pe").removePrefix("youtube par ").trim()
        return TvCommand("play", mapOf("q" to q), "Play $q")
    }

    /** The words after "hey TV" or "hey Vyom"; null when the sentence does not start with the wake phrase. */
    fun afterWake(raw: String): String? {
        // The person's own name for it works beside "TV" and "Vyom".
        val own = wakeName.trim().lowercase().filter { it.isLetterOrDigit() || it == ' ' || Character.getType(it) == Character.NON_SPACING_MARK.toInt() || Character.getType(it) == Character.COMBINING_SPACING_MARK.toInt() }
        val extra = if (own.isBlank()) "" else "|$own"
        return Regex(plain("^(?:hey|hay|hi|ok|okay|हे|अरे) (?:tv|t v|teevee|vyom|viom|byom|vayom|टीवी|व्योम$extra)(?: (.*))?$"))
            .find(clean(raw))?.let { it.groupValues[1].trim() }
    }

    @Volatile var wakeName = ""

    /** For anything that is not a command: show what YouTube has for it. */
    fun lookUp(said: String) = search(clean(said), true)

    /** Returns null when the sentence is not a known command (caller may type it instead). */
    fun parse(raw: String): TvCommand? {
        val s = clean(raw)
        return youtubePlay(s) ?: rich(s) ?: simple(s)
    }

    private fun simple(s: String): TvCommand? {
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
