package com.shiva.vyomplus.net

import android.net.Network
import java.net.HttpURLConnection
import java.net.URL

/**
 * Talks to VYOM's existing RemoteServer (GET /s, POST /e, header X-Vyom-Key) and,
 * when the optional VYOM integration patch is installed, to GET /events (Server-Sent Events).
 * Blocking calls: always call from Dispatchers.IO.
 */
object VyomClient {
    data class Result(val ok: Boolean, val code: Int, val body: String?)

    /** Wi-Fi network to use when the phone's default network is something else (Wi-Fi without internet). */
    @Volatile var wifi: (() -> Network?)? = null

    private fun open(p: Pairing, path: String, method: String, readTimeout: Int): HttpURLConnection {
        val url = URL(p.base + path)
        val c = (wifi?.invoke()?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 3000
        c.readTimeout = readTimeout
        c.setRequestProperty("X-Vyom-Key", p.token)
        return c
    }

    private fun read(c: HttpURLConnection, code: Int): String? = try {
        val s = if (code in 200..299) c.inputStream else c.errorStream
        s?.bufferedReader()?.use { it.readText() }
    } catch (e: Exception) {
        null
    }

    fun get(p: Pairing, path: String): Result = try {
        val c = open(p, path, "GET", 3000)
        val code = c.responseCode
        val body = read(c, code)
        c.disconnect()
        Result(code == 200, code, body)
    } catch (e: Exception) {
        Result(false, -1, null)
    }

    fun post(p: Pairing, path: String, json: String): Result = try {
        val c = open(p, path, "POST", 4000)
        c.doOutput = true
        val bytes = json.toByteArray(Charsets.UTF_8)
        c.setRequestProperty("Content-Length", bytes.size.toString())
        c.outputStream.use { it.write(bytes) }
        val code = c.responseCode
        val body = read(c, code)
        c.disconnect()
        Result(code == 200, code, body)
    } catch (e: Exception) {
        Result(false, -1, null)
    }

    /**
     * Blocks while the event stream is open. Returns the HTTP status (404 = this VYOM build has no
     * /events yet). Throws on network errors so the caller can reconnect.
     */
    fun streamEvents(p: Pairing, onOpen: () -> Unit, isActive: () -> Boolean, onData: (String) -> Unit): Int {
        val c = open(p, "/events", "GET", 45_000)
        c.setRequestProperty("Accept", "text/event-stream")
        try {
            val code = c.responseCode
            if (code != 200) return code
            onOpen()
            c.inputStream.bufferedReader().use { r ->
                while (isActive()) {
                    val line = r.readLine() ?: break
                    if (line.startsWith("data:")) onData(line.removePrefix("data:").trim())
                }
            }
            return 200
        } finally {
            c.disconnect()
        }
    }
}
