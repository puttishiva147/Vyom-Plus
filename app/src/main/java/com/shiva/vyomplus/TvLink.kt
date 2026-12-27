package com.shiva.vyomplus

import android.content.Context
import android.net.Uri
import com.shiva.vyomplus.net.Finder
import com.shiva.vyomplus.net.GtvProto
import com.shiva.vyomplus.net.GtvRemote
import com.shiva.vyomplus.net.GtvStore
import com.shiva.vyomplus.net.Pairing
import com.shiva.vyomplus.net.PairingStore
import com.shiva.vyomplus.net.VyomClient
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * One place that carries a command to the TV. A paired Google TV takes it over Google's own remote protocol;
 * what only the VYOM app can do (mouse pointer, Spotlight, apps by name) goes to VYOM.
 */
object TvLink {
    fun paired(context: Context) = GtvStore(context).host() != null || PairingStore(context).load() != null

    /** Blocking: call off the main thread. Returns what went wrong, or null. */
    fun run(context: Context, c: TvCommand): String? {
        val google = GtvStore(context).host() != null
        val vyom = PairingStore(context).load()
        VyomClient.useWifi(context)
        if (!google) {
            if (vyom == null) return tr("Connect your TV in the TV tab first")
            // The VYOM app can show results for "play" but cannot start them.
            if (c.t != "play") return http(context, vyom, c)
            val query = c.args.getValue("q").toString()
            // A newer VYOM app can open the video itself.
            val version = runCatching { JSONObject(VyomClient.get(vyom, "/s").body ?: "{}").optInt("voice") }.getOrDefault(0)
            if (version >= 2) firstVideo(query)?.let { return http(context, vyom, TvCommand("url", mapOf("u" to "https://www.youtube.com/watch?v=$it"), c.label)) }
            return http(context, vyom, TvCommand("search", mapOf("q" to query, "site" to "youtube"), c.label))
                ?: tr("Only showed the search. Connect Google TV in the TV tab to start videos.")
        }
        fun arg(name: String) = c.args[name]?.toString().orEmpty()
        fun press(code: Int, times: Int = 1): String? {
            repeat(times) { i -> if (i > 0) Thread.sleep(60); GtvRemote.send(context, GtvProto.key(code))?.let { return it } }
            return null
        }
        fun link(url: String) = GtvRemote.send(context, GtvProto.appLink(url))
        fun viaVyom(otherwise: String) = if (vyom != null) http(context, vyom, c) else otherwise
        return when (c.t) {
            "key" -> press(mapOf("up" to 19, "down" to 20, "left" to 21, "right" to 22, "ok" to 23, "enter" to 66, "backspace" to 67)[arg("k")] ?: 23)
            "tap" -> press(23)
            "long" -> GtvRemote.send(context, GtvProto.key(23, GtvProto.START_LONG))
                ?: run { Thread.sleep(700); GtvRemote.send(context, GtvProto.key(23, GtvProto.END_LONG)) }
            "global" -> when (arg("a")) {
                "back" -> press(4); "home" -> press(3); "recents" -> press(187); "notifications" -> press(83)
                "power", "lock" -> press(26); "screenshot" -> press(120); else -> null
            }
            "vol" -> {
                val times = arg("n").toIntOrNull() ?: 1
                when (arg("d")) {
                    "up" -> press(24, times)
                    "down" -> press(25, times)
                    "set" -> {
                        // The TV reports its level once connected; the difference is pressed out.
                        GtvRemote.send(context, GtvProto.pong(0))
                        val max = GtvRemote.volumeMax
                        if (max <= 0 || GtvRemote.volume < 0) tr("The TV did not report its volume. Say volume up or down.")
                        else {
                            val steps = (max * times.coerceIn(0, 100) + 50) / 100 - GtvRemote.volume
                            press(if (steps > 0) 24 else 25, kotlin.math.abs(steps))
                        }
                    }
                    else -> press(164)
                }
            }
            "media" -> press(mapOf("play" to 126, "pause" to 127, "next" to 87, "previous" to 88)[arg("a")] ?: 85)
            "off" -> press(223)
            "text" -> {
                val codes = arg("s").map { GtvProto.keyFor(it) }
                if (codes.any { it == null }) tr("Only English letters and numbers can be typed")
                else { codes.forEach { code -> press(code!!)?.let { return it } }; null }
            }
            "open" -> {
                val name = arg("q").lowercase().replace(" ", "")
                when (name) {
                    "youtube" -> link("https://www.youtube.com")
                    "netflix" -> link("https://www.netflix.com/title")
                    "primevideo", "amazonprime", "prime" -> link("https://app.primevideo.com")
                    "hotstar", "jiohotstar", "disneyhotstar" -> link("https://www.hotstar.com")
                    "spotify" -> link("spotify://")
                    "settings", "setting" -> press(176)
                    else -> viaVyom(tr("This app cannot be opened by name. Try YouTube, Netflix, Prime, Hotstar or Spotify."))
                }
            }
            "search" -> link((if (arg("site") == "youtube") "https://www.youtube.com/results?search_query=" else "https://www.google.com/search?q=") + Uri.encode(arg("q")))
            "play" -> {
                val id = firstVideo(arg("q"))
                if (id != null) link("https://www.youtube.com/watch?v=$id")
                else link("https://www.youtube.com/results?search_query=" + Uri.encode(arg("q")))
                    ?: tr("No video found, showing the list on YouTube")
            }
            else -> viaVyom(tr("This needs the Vyom TV app paired"))
        }
    }

    /** The top YouTube result for [query], so "play ..." can start it rather than only show a list. */
    private fun firstVideo(query: String): String? = try {
        val c = URL("https://www.youtube.com/results?search_query=" + Uri.encode(query)).openConnection() as HttpURLConnection
        c.connectTimeout = 3000
        c.readTimeout = 4000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) Chrome/120 Safari/537.36")
        c.setRequestProperty("Accept-Language", "en-IN,en")
        // Without this some regions get a consent page in place of the results.
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        val page = c.inputStream.bufferedReader().use { r ->
            val text = StringBuilder()
            val chunk = CharArray(16_384)
            while (text.length < 2_000_000) { val n = r.read(chunk); if (n < 0) break; text.append(chunk, 0, n) }
            text.toString()
        }
        c.disconnect()
        firstVideoId(page)
    } catch (e: Exception) { null }

    /** The first normal result; the looser patterns cover the other shapes the page comes in. */
    fun firstVideoId(page: String): String? = listOf(
        "\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\"",
        "videoId(?:\"|\\\\x22):(?:\"|\\\\x22)([A-Za-z0-9_-]{11})",
        "/watch\\?v=([A-Za-z0-9_-]{11})",
    ).firstNotNullOfOrNull { Regex(it).find(page)?.groupValues?.get(1) }

    private fun http(context: Context, p: Pairing, c: TvCommand): String? {
        val body = JSONObject().put("t", c.t)
        c.args.forEach { (k, v) -> body.put(k, v) }
        var r = VyomClient.post(p, "/e", body.toString())
        // Nothing answered at the old address: the TV may have a new one.
        if (r.code == -1) Finder.vyom(context, p)?.let { r = VyomClient.post(it, "/e", body.toString()) }
        if (!r.ok) return if (r.code == 404) tr("The pairing code has expired, scan the QR again") else tr("The TV is not answering")
        val said = runCatching { JSONObject(r.body ?: "{}") }.getOrNull()
        return if (said != null && !said.optBoolean("ok", true)) said.optString("msg", "TV ne mana kar diya") else null
    }
}
