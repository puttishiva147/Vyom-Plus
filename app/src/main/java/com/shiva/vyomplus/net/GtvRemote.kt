package com.shiva.vyomplus.net

import com.shiva.vyomplus.tr
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager

/** The paired Google TV: its local address and the fingerprint of its certificate. */
class GtvStore(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("vyomplus_gtv", Context.MODE_PRIVATE)
    fun host(): String? = sp.getString("host", null)?.takeIf { Pairing.isPrivateHost(it) }
    fun certificate(): String? = sp.getString("cert", null)
    fun name(): String? = sp.getString("name", null)
    fun rename(name: String) { sp.edit().putString("name", name).apply() }
    fun save(host: String, certificate: String) { sp.edit().putString("host", host).putString("cert", certificate).apply() }
    fun clear() { sp.edit().clear().apply(); GtvRemote.close() }
}

private const val ALIAS = "vyomplus_tv_client"

/** This phone's own certificate, made once; the private key never leaves the Android Keystore. */
private fun identity(): Pair<PrivateKey, X509Certificate> {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    if (!store.containsAlias(ALIAS)) {
        val maker = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
        maker.initialize(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(2048)
                .setCertificateSubject(javax.security.auth.x500.X500Principal("CN=Vyom+ remote"))
                .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA1, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE, KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                .setRandomizedEncryptionRequired(false)
                .build(),
        )
        maker.generateKeyPair()
    }
    return (store.getKey(ALIAS, null) as PrivateKey) to (store.getCertificate(ALIAS) as X509Certificate)
}

/** A TLS connection on the home network. The TV signs its own certificate, so it is checked by fingerprint. */
private fun tls(host: String, port: Int): SSLSocket {
    require(Pairing.isPrivateHost(host)) { "Not a home network address" }
    val (key, certificate) = identity()
    val keys = object : X509KeyManager {
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
        override fun getCertificateChain(alias: String?) = arrayOf(certificate)
        override fun getPrivateKey(alias: String?) = key
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
        override fun getServerAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    }
    val trust = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?) {}
        override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
    }
    val context = SSLContext.getInstance("TLS").apply { init(arrayOf(keys), arrayOf(trust), null) }
    val plain = VyomClient.wifi?.invoke()?.socketFactory?.createSocket() ?: Socket()
    plain.connect(InetSocketAddress(host, port), 3000)
    val socket = context.socketFactory.createSocket(plain, host, port, true) as SSLSocket
    // Keystore keys work reliably with client certificates up to TLS 1.2.
    socket.enabledProtocols = arrayOf("TLSv1.2")
    socket.soTimeout = 8000
    socket.startHandshake()
    return socket
}

private fun sha256(vararg parts: ByteArray) = MessageDigest.getInstance("SHA-256").apply { parts.forEach(::update) }.digest()
private fun fingerprint(socket: SSLSocket) = sha256(socket.session.peerCertificates[0].encoded).joinToString("") { "%02x".format(it) }

private fun InputStream.message(): ByteArray? {
    var size = 0
    var shift = 0
    while (true) {
        val b = read()
        if (b < 0 || shift > 28) return null
        size = size or ((b and 0x7F) shl shift)
        if (b and 0x80 == 0) break
        shift += 7
    }
    if (size < 0 || size > 1 shl 20) return null
    val data = ByteArray(size)
    var at = 0
    while (at < size) { val n = read(data, at, size - at); if (n < 0) return null; at += n }
    return data
}

/** Pairing: [start] makes the TV show a six character code, [finish] sends back the proof of it. */
class GtvPairing(private val host: String) {
    private var socket: SSLSocket? = null

    private fun exchange(message: ByteArray) {
        val s = socket ?: error("Not connected")
        s.outputStream.write(GtvProto.frame(message))
        s.outputStream.flush()
        val reply = s.inputStream.message() ?: error("The TV closed the connection")
        check(GtvProto.parse(reply)[2] == 200L) { "The TV refused pairing" }
    }

    fun start() {
        close()
        socket = tls(host, 6467)
        exchange(GtvProto.pairingRequest("Vyom+ phone"))
        exchange(GtvProto.pairingOptions())
        exchange(GtvProto.pairingConfiguration())
    }

    fun finish(context: Context, code: String) {
        val s = socket ?: error("Start pairing first")
        val typed = code.trim().lowercase()
        require(typed.length == 6 && typed.all { it in "0123456789abcdef" }) { tr("The code has 6 characters (0-9, A-F)") }
        fun unsigned(n: java.math.BigInteger) = n.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
        val mine = identity().second.publicKey as RSAPublicKey
        val theirs = s.session.peerCertificates[0].publicKey as RSAPublicKey
        val last = ByteArray(2) { typed.substring(2 + it * 2, 4 + it * 2).toInt(16).toByte() }
        val secret = sha256(unsigned(mine.modulus), unsigned(mine.publicExponent), unsigned(theirs.modulus), unsigned(theirs.publicExponent), last)
        require((secret[0].toInt() and 0xFF) == typed.substring(0, 2).toInt(16)) { tr("Wrong code, check the code on the TV") }
        exchange(GtvProto.pairingSecret(secret))
        GtvStore(context).save(host, fingerprint(s))
        close()
    }

    fun close() { try { socket?.close() } catch (e: Exception) {}; socket = null }
}

/** The command connection, shared by the remote screen, voice and the home screen widget. */
object GtvRemote {
    @Volatile private var socket: SSLSocket? = null
    /** When the TV was last heard from (System.nanoTime), 0 before anything arrives. It pings every few seconds. */
    @Volatile private var heard = 0L
    private fun quiet() = System.nanoTime() - heard > 12_000_000_000L
    /** The TV's volume, when it has told us. */
    @Volatile var volume = -1; private set
    @Volatile var volumeMax = 0; private set

    private fun write(s: SSLSocket, message: ByteArray) = synchronized(this.javaClass) {
        s.outputStream.write(GtvProto.frame(message))
        s.outputStream.flush()
    }

    private fun connect(context: Context): SSLSocket {
        // A connection that has gone silent is dead even though writing to it would seem to work.
        socket?.let { if (!it.isClosed && !quiet()) return it else close() }
        val store = GtvStore(context)
        val host = store.host() ?: error(tr("Google TV is not connected"))
        fun reach(address: String) = tls(address, 6466).let { if (fingerprint(it) == store.certificate()) it else { it.close(); null } }
        val s = try { reach(host) ?: error(tr("This TV has changed. Connect it again.")) }
        catch (e: java.io.IOException) {
            // The router may have given the TV a new address: look for the same certificate.
            Finder.googleHosts(context).filter { it != host }.firstNotNullOfOrNull { address ->
                try { reach(address)?.also { store.save(address, store.certificate().orEmpty()) } } catch (x: java.io.IOException) { null }
            } ?: throw e
        }
        // The TV pings every few seconds; silence means the connection is dead.
        s.soTimeout = 20_000
        val latch = CountDownLatch(1)
        heard = 0L
        socket = s
        Thread {
            try {
                while (true) {
                    val message = GtvProto.parse(s.inputStream.message() ?: break)
                    heard = System.nanoTime()
                    fun part(field: Int) = (message[field] as? ByteArray)?.let(GtvProto::parse)
                    if (message.containsKey(1)) write(s, GtvProto.configureReply())
                    if (message.containsKey(2)) write(s, GtvProto.setActive())
                    part(8)?.let { write(s, GtvProto.pong((it[1] as? Long)?.toInt() ?: 0)) }
                    part(50)?.let { volumeMax = (it[6] as? Long)?.toInt() ?: volumeMax; volume = (it[7] as? Long)?.toInt() ?: 0 }
                    if (message.containsKey(40)) latch.countDown()
                }
            } catch (e: Exception) {
                // the connection ended; the next command opens a new one
            }
            latch.countDown()
            try { s.close() } catch (e: Exception) {}
            if (socket === s) socket = null
        }.apply { isDaemon = true }.start()
        latch.await(5, TimeUnit.SECONDS)
        if (heard == 0L || s.isClosed) { s.close(); throw java.io.IOException("The TV did not get ready") }
        return s
    }

    /** Keeps the line open while the remote is on screen. Returns whether the TV is there. */
    @Synchronized
    fun ensure(context: Context): Boolean = try { !connect(context).isClosed } catch (e: Exception) { close(); false }

    /** Blocking; returns what went wrong, or null. A dropped connection is reopened once. */
    @Synchronized
    fun send(context: Context, message: ByteArray): String? {
        var problem = tr("The TV is not answering. Check it is on and on the same Wi-Fi.")
        repeat(2) {
            try {
                val s = connect(context)
                check(!s.isClosed) { "closed" }
                write(s, message)
                return null
            } catch (e: javax.net.ssl.SSLException) {
                problem = tr("The TV did not recognise the phone. Connect again."); close()
            } catch (e: IllegalStateException) {
                e.message?.takeIf { it != "closed" }?.let { problem = it }; close()
            } catch (e: Exception) { close() }
        }
        return problem
    }

    fun close() { try { socket?.close() } catch (e: Exception) {}; socket = null }
}
