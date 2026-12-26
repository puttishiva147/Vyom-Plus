package com.shiva.vyomplus.net

import android.content.Context
import android.net.Uri

/** Where the TV's VYOM RemoteServer lives and the code that authorises us. */
data class Pairing(val host: String, val port: Int, val token: String) {
    val base: String get() = "http://$host:$port"

    companion object {
        /** VYOM shows a QR with http://<tv-ip>:<port>/?k=<token>. */
        fun fromUrl(raw: String): Pairing? {
            val u = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return null
            if (u.scheme != "http") return null
            val host = u.host ?: return null
            val token = u.getQueryParameter("k") ?: return null
            val port = if (u.port > 0) u.port else 80
            return build(host, port, token)
        }

        fun build(host: String, port: Int, token: String): Pairing? {
            val h = host.trim()
            val t = token.trim()
            if (h.isEmpty() || t.length < 4 || port !in 1..65535) return null
            if (!isPrivateHost(h)) return null
            return Pairing(h, port, t)
        }

        /** Never talk to anything outside the home network: VYOM's server is plain HTTP. */
        fun isPrivateHost(h: String): Boolean {
            // Exactly four numbers: "192.168.1.1.example.com" is a public host name, not an address.
            val parts = h.split(".")
            if (parts.size != 4 || parts.any { s -> s.isEmpty() || s.length > 3 || !s.all { it in '0'..'9' } }) return false
            val p = parts.map { it.toInt() }
            if (p.any { it > 255 }) return false
            return p[0] == 10 || (p[0] == 172 && p[1] in 16..31) ||
                (p[0] == 192 && p[1] == 168) || (p[0] == 169 && p[1] == 254)
        }
    }
}

class PairingStore(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("vyomplus", Context.MODE_PRIVATE)

    fun load(): Pairing? {
        val h = sp.getString("host", null) ?: return null
        val stored = sp.getString("token", null) ?: return null
        val t = SecretBox.open(stored) ?: return null
        // A code saved by an earlier version was plain text; store it encrypted from now on.
        if (!SecretBox.sealed(stored)) sp.edit().putString("token", SecretBox.seal(t)).apply()
        return Pairing.build(h, sp.getInt("port", 8765), t)
    }

    fun save(p: Pairing) {
        sp.edit().putString("host", p.host).putInt("port", p.port).putString("token", SecretBox.seal(p.token)).apply()
    }

    fun clear() {
        sp.edit().clear().apply()
    }
}
