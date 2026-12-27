package com.shiva.vyomplus.space

import com.shiva.vyomplus.tr
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** One thing kept in the Space. [kind] is "note", "photo" or "file". */
data class SpaceItem(val id: String, val kind: String, val name: String, val type: String, val time: Long, val size: Long)

/**
 * Everything in the Space, encrypted with a key that never leaves this phone's Keystore. Uninstalling Vyom+
 * or clearing its data removes it for good. Unlike the pairing code, nothing is ever written unencrypted.
 */
class SpaceStore(private val ctx: Context) {
    private val folder = File(ctx.filesDir, "space").apply { mkdirs() }
    private val index = File(folder, "index")

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val maker = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        maker.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
        )
        return maker.generateKey()
    }

    private fun write(file: File, plain: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val part = File(folder, file.name + ".part")
        part.writeBytes(cipher.iv + cipher.doFinal(plain))
        check(part.renameTo(file)) { "Could not save" }
    }

    fun read(id: String): ByteArray {
        val bytes = File(folder, id).readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes, 12, bytes.size - 12)
    }

    /** Newest first. Throws if the list cannot be read, so it is never overwritten by an empty one. */
    fun items(): List<SpaceItem> {
        if (!index.exists()) return emptyList()
        val list = JSONArray(String(read("index"), Charsets.UTF_8))
        return (0 until list.length()).map { list.getJSONObject(it) }
            .map { SpaceItem(it.getString("id"), it.getString("kind"), it.getString("name"), it.optString("type"), it.getLong("time"), it.optLong("size")) }
            .sortedByDescending { it.time }
    }

    private fun save(items: List<SpaceItem>) {
        val list = JSONArray()
        items.forEach { list.put(JSONObject().put("id", it.id).put("kind", it.kind).put("name", it.name).put("type", it.type).put("time", it.time).put("size", it.size)) }
        write(index, list.toString().toByteArray(Charsets.UTF_8))
    }

    private fun newId() = java.util.UUID.randomUUID().toString()

    @Synchronized
    fun note(id: String?, title: String, text: String) {
        val all = items()
        val use = id ?: newId()
        val bytes = text.toByteArray(Charsets.UTF_8)
        write(File(folder, use), bytes)
        val name = title.trim().ifBlank { text.trim().lineSequence().firstOrNull().orEmpty().take(40).ifBlank { "Note" } }
        save(all.filter { it.id != use } + SpaceItem(use, "note", name, "text/plain", System.currentTimeMillis(), bytes.size.toLong()))
    }

    /** Copies a picked photo or file in. The original stays where it was. Returns what went wrong, or null. */
    @Synchronized
    fun add(uri: Uri): String? = try {
        var name = "File"
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        val type = ctx.contentResolver.getType(uri).orEmpty()
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { capped(it) }
        if (bytes == null) tr("%s is too big (limit %s MB)").format(name, LIMIT / 1024 / 1024) else {
            val all = items()
            val id = newId()
            write(File(folder, id), bytes)
            save(all + SpaceItem(id, if (type.startsWith("image/")) "photo" else "file", name, type, System.currentTimeMillis(), bytes.size.toLong()))
            null
        }
    } catch (e: Exception) { tr("Could not add it") } catch (e: OutOfMemoryError) { tr("The file is too big") }

    private fun capped(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) return out.toByteArray()
            out.write(chunk, 0, n)
            if (out.size() > LIMIT) return null
        }
    }

    /** Writes a copy to a place the person chose. */
    fun export(id: String, to: Uri): String? = try {
        ctx.contentResolver.openOutputStream(to)!!.use { it.write(read(id)) }
        null
    } catch (e: Exception) { tr("Could not save the copy") }

    @Synchronized
    fun delete(id: String) {
        save(items().filter { it.id != id })
        File(folder, id).delete()
    }

    private companion object {
        const val ALIAS = "vyomplus_space"
        const val LIMIT = 30 * 1024 * 1024
    }
}
