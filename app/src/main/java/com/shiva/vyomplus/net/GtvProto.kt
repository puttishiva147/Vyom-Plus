package com.shiva.vyomplus.net

import java.io.ByteArrayOutputStream

/*
 * The few protobuf messages of the "Android TV Remote" protocol (version 2), the one Google's own phone remote
 * uses. Pairing is on port 6467, commands on port 6466. No Android imports, so it is unit-tested.
 */
object GtvProto {
    private fun varint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) { out.write(((v and 0x7F) or 0x80).toInt()); v = v ushr 7 }
        out.write(v.toInt())
    }

    private fun num(field: Int, value: Int): ByteArray = ByteArrayOutputStream().also { varint(it, (field shl 3).toLong()); varint(it, value.toLong()) }.toByteArray()

    private fun sub(field: Int, body: ByteArray): ByteArray =
        ByteArrayOutputStream().also { varint(it, ((field shl 3) or 2).toLong()); varint(it, body.size.toLong()); it.write(body) }.toByteArray()

    private fun text(field: Int, value: String) = sub(field, value.toByteArray(Charsets.UTF_8))

    /** Every message travels with its length in front. */
    fun frame(body: ByteArray): ByteArray = ByteArrayOutputStream().also { varint(it, body.size.toLong()); it.write(body) }.toByteArray()

    /** Field number to value (Long, or ByteArray for text and nested messages). */
    fun parse(data: ByteArray): Map<Int, Any> {
        val out = LinkedHashMap<Int, Any>()
        var i = 0
        fun read(): Long {
            var shift = 0
            var result = 0L
            while (i < data.size && shift < 64) {
                val b = data[i++].toInt()
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) break
                shift += 7
            }
            return result
        }
        while (i < data.size) {
            val key = read()
            val field = (key ushr 3).toInt()
            when ((key and 7).toInt()) {
                0 -> out[field] = read()
                2 -> { val n = read().toInt(); if (n < 0 || n > data.size - i) return out; out[field] = data.copyOfRange(i, i + n); i += n }
                1 -> i += 8
                5 -> i += 4
                else -> return out
            }
        }
        return out
    }

    // ---------------------------------------------------------------- pairing

    private fun pairing(field: Int, body: ByteArray) = num(1, 2) + num(2, 200) + sub(field, body)
    private fun hexSixDigits() = num(1, 3) + num(2, 6)
    fun pairingRequest(name: String) = pairing(10, text(1, "atvremote") + text(2, name))
    fun pairingOptions() = pairing(20, sub(1, hexSixDigits()) + num(3, 1))
    fun pairingConfiguration() = pairing(30, sub(1, hexSixDigits()) + num(2, 1))
    fun pairingSecret(secret: ByteArray) = pairing(40, sub(1, secret))

    // ---------------------------------------------------------------- remote

    private const val FEATURES = 622
    fun configureReply() = sub(1, num(1, FEATURES) + sub(2, num(3, 1) + text(4, "1") + text(5, "atvremote") + text(6, "1.0.0")))
    fun setActive() = sub(2, num(1, FEATURES))
    fun pong(value: Int) = sub(9, num(1, value))
    const val SHORT = 3
    const val START_LONG = 1
    const val END_LONG = 2
    fun key(code: Int, direction: Int = SHORT) = sub(10, num(1, code) + num(2, direction))
    fun appLink(url: String) = sub(90, text(1, url))

    // ---------------------------------------------------------------- key codes

    /** The Android key that types [c], or null for characters a remote cannot type. */
    fun keyFor(c: Char): Int? = when (val x = c.lowercaseChar()) {
        in 'a'..'z' -> 29 + (x - 'a')
        in '0'..'9' -> 7 + (x - '0')
        ' ' -> 62
        '.' -> 56
        ',' -> 55
        '@' -> 77
        '-' -> 69
        '/' -> 76
        '\n' -> 66
        else -> null
    }
}
