package com.shiva.vyomplus.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.security.SecureRandom
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Finds a paired TV again when the router has given it a new address. */
object Finder {
    /** Blocking. Home-network addresses of the services of [type] heard within about three seconds. */
    private fun discover(context: Context, type: String): List<Pair<String, Int>> {
        val nsd = context.applicationContext.getSystemService(NsdManager::class.java)
        val seen = LinkedBlockingQueue<NsdServiceInfo>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onServiceFound(info: NsdServiceInfo) { seen.add(info) }
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onStartDiscoveryFailed(type: String, error: Int) {}
            override fun onStopDiscoveryFailed(type: String, error: Int) {}
        }
        val found = ArrayList<Pair<String, Int>>()
        try {
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            val until = System.currentTimeMillis() + 3000
            while (System.currentTimeMillis() < until) {
                val service = seen.poll(until - System.currentTimeMillis(), TimeUnit.MILLISECONDS) ?: break
                val answer = LinkedBlockingQueue<Pair<String, Int>>()
                @Suppress("DEPRECATION")
                nsd.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, error: Int) { answer.add("" to 0) }
                    override fun onServiceResolved(info: NsdServiceInfo) { answer.add((info.host?.hostAddress.orEmpty()) to info.port) }
                })
                val got = answer.poll(1500, TimeUnit.MILLISECONDS) ?: continue
                if (Pairing.isPrivateHost(got.first)) found.add(got)
            }
            nsd.stopServiceDiscovery(listener)
        } catch (e: Exception) {
            // no discovery on this network
        }
        return found
    }

    fun googleHosts(context: Context): List<String> = discover(context, "_androidtvremote2._tcp").map { it.first }.distinct()

    /** The paired VYOM TV at its new address, or null. It must prove it knows the code before the code is sent. */
    fun vyom(context: Context, old: Pairing): Pairing? {
        for ((host, port) in discover(context, "_vyom._tcp")) {
            val candidate = Pairing.build(host, port, old.token) ?: continue
            val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val reply = VyomClient.get(candidate, "/hello?n=$nonce", withKey = false)
            if (reply.ok && reply.body?.trim() == proof(old.token, nonce)) {
                PairingStore(context).save(candidate)
                return candidate
            }
        }
        return null
    }

    private fun proof(token: String, nonce: String): String {
        val spec = javax.crypto.spec.PBEKeySpec(token.toCharArray(), nonce.toByteArray(), 60_000, 256)
        return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
    }
}
