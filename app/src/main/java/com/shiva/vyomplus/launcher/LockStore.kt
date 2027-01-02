package com.shiva.vyomplus.launcher

/* Settings and pictures of the Vyom+ lock screen. */

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.mutableStateOf
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

val LOCK_CLOCKS = listOf(
    "Thin", "Tall", "Stacked", "Serif", "Dot matrix", "Bold", "Outline",
    "Dots stacked", "Square dots", "Ring dots", "Neon", "Gradient", "Two tone", "Vertical", "Words",
    "Analog", "Analog dots", "Flip cards", "Digital", "Pill",
    "Giant", "Side", "Ring", "Underline", "Split", "Echo",
)

/** One thing on the lock screen. [x] and [y] are its centre as fractions of the screen. */
data class LockItem(
    val id: Int, val type: String, val x: Float, val y: Float, val scale: Float = 1f,
    val style: Int = 0, val color: Int = 0, val value: String = "", val behind: Boolean = false,
 val font: Int = 0,
)

data class LockConfig(
    val enabled: Boolean, val wall: Int, val photo: Boolean, val depth: Boolean, val dim: Int,
    val zoom: Float, val panX: Float, val panY: Float, val items: List<LockItem>,
) {
    fun nextId() = (items.maxOfOrNull { it.id } ?: 0) + 1
    fun change(id: Int, edit: (LockItem) -> LockItem) = copy(items = items.map { if (it.id == id) edit(it) else it })
}

private fun clockItem(style: Int, color: Int = 0, y: Float = .23f, scale: Float = 1f) = LockItem(1, "clock", .5f, y, scale, style, color, behind = true)
private fun extras(date: Int = 0) = listOf(
    LockItem(2, "date", .5f, .12f, color = date, behind = true),
    LockItem(3, "shortcut", .15f, .91f, value = "torch"),
    LockItem(4, "shortcut", .85f, .91f, value = "camera"),
)

/** Ready designs: wallpaper, clock and colours that belong together. */
val LOCK_THEMES: List<Pair<String, (LockConfig) -> LockConfig>> = listOf<Pair<String, (LockConfig) -> LockConfig>>(
    "Depth peaks" to { c -> c.copy(wall = 1, items = listOf(clockItem(1)) + extras()) },
    "Dot night" to { c -> c.copy(wall = 5, items = listOf(clockItem(4, y = .2f)) + extras()) },
    "Neon orbit" to { c -> c.copy(wall = 0, items = listOf(clockItem(10, 0xFFFF9E80.toInt())) + extras()) },
    "Stone arch" to { c -> c.copy(wall = 4, items = listOf(clockItem(3, y = .26f)) + extras()) },
    "Sunset" to { c -> c.copy(wall = 2, items = listOf(clockItem(2, 0xFFFFF1DC.toInt(), .24f)) + extras()) },
    "Aurora glass" to { c -> c.copy(wall = 3, items = listOf(clockItem(11, 0xFF7CF5D0.toInt())) + extras()) },
).map { (name, make) -> name to { c: LockConfig -> make(c).copy(photo = false, depth = true, zoom = 1f, panX = 0f, panY = 0f, dim = 0) } }

object LockStore {
    var revision by mutableIntStateOf(0); private set
    /** What happened to the last picture chosen, shown in the editor. */
    var message by mutableStateOf("")

    /** Makes the chosen picture the lock wallpaper, then looks for its subject if depth is on. */
    suspend fun usePhoto(ctx: Context, uri: Uri) {
        message = "Adding your photo…"
        if (!withContext(Dispatchers.IO) { importPhoto(ctx, uri) }) { message = "Could not read that picture. Try another one."; return }
        val next = load(ctx).copy(photo = true, zoom = 1f, panX = 0f, panY = 0f)
        save(ctx, next)
        message = "Photo added"
        if (next.depth) cutOut(ctx) { message = it }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vyomplus_lockstudio", Context.MODE_PRIVATE)

    /** Told when anything about the lock screen is changed, so one built earlier is not shown stale. */
    fun watch(ctx: Context, changed: () -> Unit): android.content.SharedPreferences.OnSharedPreferenceChangeListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> changed() }.also { prefs(ctx).registerOnSharedPreferenceChangeListener(it) }

    fun enabled(ctx: Context) = prefs(ctx).getBoolean("enabled", false)

    /** Small numbered choices of the lock screen (0 off, 1 on unless noted). */
    fun option(ctx: Context, key: String, default: Int): Int {
        revision
        return prefs(ctx).getInt("opt_$key", default)
    }

    fun setOption(ctx: Context, key: String, value: Int) {
        prefs(ctx).edit().putInt("opt_$key", value).apply()
        revision++
    }

    /** Whether the Vyom+ lock screen asks the Vyom+ passcode when the phone itself has nothing locked. */
    fun askPin(ctx: Context): Boolean {
        revision
        return prefs(ctx).getBoolean("askPin", false) && LockPinVault.configured(ctx)
    }

    fun setAskPin(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("askPin", on).apply()
        revision++
    }

    fun load(ctx: Context): LockConfig {
        revision
        val p = prefs(ctx)
        val items = p.getString("items", null)?.let { raw ->
            try {
                val array = JSONArray(raw)
                (0 until array.length()).map { array.getJSONObject(it) }.map {
                    LockItem(
                        it.getInt("id"), it.getString("type"), it.getDouble("x").toFloat(), it.getDouble("y").toFloat(),
                        it.optDouble("scale", 1.0).toFloat(), it.optInt("style"), it.optInt("color"), it.optString("value"), it.optBoolean("behind"), it.optInt("font"),
                    )
                }
            } catch (e: Exception) { null }
        } ?: listOf(clockItem(1)) + extras()
        return LockConfig(
            p.getBoolean("enabled", false), p.getInt("wall", 1), p.getBoolean("photo", false) && photoFile(ctx).exists(),
            p.getBoolean("depth", true), p.getInt("lockDim", 0),
            p.getFloat("zoom", 1f), p.getFloat("panX", 0f), p.getFloat("panY", 0f), items,
        )
    }

    fun save(ctx: Context, c: LockConfig) {
        val array = JSONArray()
        c.items.forEach {
            array.put(
                JSONObject().put("id", it.id).put("type", it.type).put("x", it.x.toDouble()).put("y", it.y.toDouble())
                    .put("scale", it.scale.toDouble()).put("style", it.style).put("color", it.color).put("value", it.value).put("behind", it.behind).put("font", it.font)
            )
        }
        prefs(ctx).edit()
            .putBoolean("enabled", c.enabled).putInt("wall", c.wall).putBoolean("photo", c.photo).putBoolean("depth", c.depth)
            .putInt("lockDim", c.dim).putFloat("zoom", c.zoom).putFloat("panX", c.panX).putFloat("panY", c.panY)
            .putString("items", array.toString()).apply()
        revision++
    }

    fun photoFile(ctx: Context) = File(ctx.filesDir, "lock_photo.jpg")
    private fun frontFile(ctx: Context) = File(ctx.filesDir, "lock_front.png")
    fun hasCutout(ctx: Context) = frontFile(ctx).exists()

    /** Removes Vyom+'s copy of the chosen photo and the cut-out made from it. */
    fun deletePhoto(ctx: Context) {
        photoFile(ctx).delete(); frontFile(ctx).delete()
        ready = null
        save(ctx, load(ctx).copy(photo = false))
    }

    /** Copies the chosen picture into the app, so it keeps working if the original moves. */
    fun importPhoto(ctx: Context, uri: Uri): Boolean = try {
        fun stream() = ctx.contentResolver.openInputStream(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        stream()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2200) sample *= 2
        val picture = stream()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        if (picture == null) false else {
            frontFile(ctx).delete()
            photoFile(ctx).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }
    } catch (e: Throwable) { false } // a very large picture can run out of memory

    /** Finds the subject of the photo so the clock can go behind it. Runs on the phone itself. */
    fun cutOut(ctx: Context, done: (String) -> Unit) {
        val picture = BitmapFactory.decodeFile(photoFile(ctx).path) ?: return done("Choose a photo first")
        val segmenter = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
        segmenter.process(InputImage.fromBitmap(picture, 0))
            .addOnSuccessListener { result ->
                val front = result.foregroundBitmap
                if (front == null) done("No clear subject found in this photo")
                else {
                    frontFile(ctx).outputStream().use { front.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    revision++
                    done("Depth effect ready")
                }
            }
            .addOnFailureListener { done("The depth model is still downloading. Stay online and tap again in a minute.") }
    }

    /** The picture behind the clock, and what goes in front of it (null when there is no depth). */
    @Volatile private var ready: Pair<String, Pair<Bitmap, Bitmap?>>? = null

    /** Kept after the first time, so the lock screen is drawn without waiting for the pictures. */
    fun layers(ctx: Context, c: LockConfig, width: Int, height: Int): Pair<Bitmap, Bitmap?> {
        val key = "${c.wall}|${c.photo}|${c.depth}|$width|$height|${photoFile(ctx).lastModified()}|${frontFile(ctx).lastModified()}"
        ready?.let { if (it.first == key) return it.second }
        return render(ctx, c, width, height).also { ready = key to it }
    }

    private fun render(ctx: Context, c: LockConfig, width: Int, height: Int): Pair<Bitmap, Bitmap?> =
        if (c.photo) {
            val back = BitmapFactory.decodeFile(photoFile(ctx).path) ?: renderWall(c.wall, width, height)
            back to if (c.depth && hasCutout(ctx)) BitmapFactory.decodeFile(frontFile(ctx).path) else null
        } else if (c.depth) renderWall(c.wall, width, height, 1) to renderWall(c.wall, width, height, 2)
        else renderWall(c.wall, width, height) to null
}
