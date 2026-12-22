package com.shiva.vyomplus

/** A command that VYOM's RemoteServer already understands (see InputBridge / VyomInputService). */
data class TvCommand(val t: String, val args: Map<String, Any>, val label: String)

object VoiceCommands {
    private fun has(s: String, vararg words: String) = words.any { w ->
        Regex("(^|\\s)" + Regex.escape(w) + "(\\s|$)").containsMatchIn(s) || (w.any { it.code > 0x900 } && s.contains(w))
    }

    private fun g(a: String, l: String) = TvCommand("global", mapOf("a" to a), l)
    private fun k(key: String, l: String) = TvCommand("key", mapOf("k" to key), l)
    private fun vol(d: String, l: String) = TvCommand("vol", mapOf("d" to d), l)
    private fun v(a: String, l: String) = TvCommand("vyom", mapOf("a" to a), l)

    /** Returns null when the sentence is not a known command (caller may type it instead). */
    fun parse(raw: String): TvCommand? {
        val s = raw.lowercase().trim().replace(Regex("[.,!?]"), "")
        return when {
            has(s, "volume up", "louder", "आवाज़ बढ़ाओ", "awaz badhao") -> vol("up", "Volume up")
            has(s, "volume down", "quieter", "softer", "आवाज़ कम", "awaz kam") -> vol("down", "Volume down")
            has(s, "mute", "unmute", "silent", "चुप") -> vol("mute", "Mute")
            has(s, "scroll down") -> TvCommand("scroll", mapOf("dy" to 500), "Scroll down")
            has(s, "scroll up") -> TvCommand("scroll", mapOf("dy" to -500), "Scroll up")
            has(s, "go back", "back", "वापस", "peeche", "wapas") -> g("back", "Back")
            has(s, "go home", "home", "घर", "होम") -> g("home", "Home")
            has(s, "recents", "recent apps", "switch app") -> g("recents", "Recent apps")
            has(s, "notifications", "notification") -> g("notifications", "Notifications")
            has(s, "screenshot") -> g("screenshot", "Screenshot")
            has(s, "lock") -> g("lock", "Lock")
            has(s, "power menu", "power") -> g("power", "Power menu")
            has(s, "spotlight", "search") -> v("spotlight", "Spotlight")
            has(s, "terminal") -> v("terminal", "Terminal")
            has(s, "long press") -> TvCommand("long", emptyMap(), "Long press")
            has(s, "click", "tap") -> TvCommand("tap", emptyMap(), "Click")
            has(s, "up") -> k("up", "Up")
            has(s, "down") -> k("down", "Down")
            has(s, "left") -> k("left", "Left")
            has(s, "right") -> k("right", "Right")
            has(s, "ok", "select") -> k("ok", "OK")
            has(s, "enter") -> k("enter", "Enter")
            else -> null
        }
    }
}
