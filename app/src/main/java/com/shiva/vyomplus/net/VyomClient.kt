package com.shiva.vyomplus.net

import android.net.Network
import android.net.NetworkCapabilities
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

    /** Sends through Wi-Fi when the phone's default network is mobile data, which cannot reach the TV. */
    fun useWifi(context: android.content.Context) {
        val net = context.applicationContext.getSystemService(android.net.ConnectivityManager::class.java)
        wifi = wifi@{
            val active = net.activeNetwork?.let { net.getNetworkCapabilities(it) }
            // A VPN or Wi-Fi default is left alone.
            if (active?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) != true || active.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@wifi null
            @Suppress("DEPRECATION")
            net.allNetworks.firstOrNull { net.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        }
    }

    private fun open(p: Pairing, path: String, method: String, readTimeout: Int, withKey: Boolean = true): HttpURLConnection {
        val url = URL(p.base + path)
        val c = (wifi?.invoke()?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
        c.requestMethod = method
        // A redirect could send the request, and the pairing code, somewhere outside the home network.
        c.instanceFollowRedirects = false
        // A reused connection the TV has meanwhile closed makes a command fail now and then.
        c.setRequestProperty("Connection", "close")
        c.connectTimeout = 3000
        c.readTimeout = readTimeout
        if (withKey) c.setRequestProperty("X-Vyom-Key", p.token)
        return c
    }

    private fun read(c: HttpURLConnection, code: Int): String? = try {
        val s = if (code in 200..299) c.inputStream else c.errorStream
        s?.bufferedReader()?.use { it.readText() }
    } catch (e: Exception) {
        null
    }

    fun get(p: Pairing, path: String, withKey: Boolean = true): Result = try {
        val c = open(p, path, "GET", 3000, withKey)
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
