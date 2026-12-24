package com.shiva.vyomplus.launcher

/* Settings and pictures of the Vyom+ lock screen. */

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

val LOCK_CLOCKS = listOf("Thin", "Tall", "Stacked", "Serif", "Dot matrix", "Bold", "Outline")

data class LockConfig(
    val enabled: Boolean, val wall: Int, val photo: Boolean, val clock: Int, val color: Int,
    val size: Int, val top: Int, val depth: Boolean, val dim: Int, val text: String,
    val left: String, val right: String,
)

object LockStore {
    var revision by mutableIntStateOf(0); private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vyomplus_lockstudio", Context.MODE_PRIVATE)

    fun load(ctx: Context): LockConfig {
        revision
        val p = prefs(ctx)
        return LockConfig(
            p.getBoolean("enabled", false), p.getInt("wall", 1), p.getBoolean("photo", false) && photoFile(ctx).exists(),
            p.getInt("clock", 1), p.getInt("clockColor", 0), p.getInt("clockSize", 100), p.getInt("clockTop", 12),
            p.getBoolean("depth", true), p.getInt("lockDim", 0), p.getString("lockText", "").orEmpty(),
            p.getString("left", "torch").orEmpty(), p.getString("right", "camera").orEmpty(),
        )
    }

    fun save(ctx: Context, c: LockConfig) {
        prefs(ctx).edit()
            .putBoolean("enabled", c.enabled).putInt("wall", c.wall).putBoolean("photo", c.photo).putInt("clock", c.clock)
            .putInt("clockColor", c.color).putInt("clockSize", c.size).putInt("clockTop", c.top).putBoolean("depth", c.depth)
            .putInt("lockDim", c.dim).putString("lockText", c.text).putString("left", c.left).putString("right", c.right)
            .apply()
        revision++
    }

    fun photoFile(ctx: Context) = File(ctx.filesDir, "lock_photo.jpg")
    private fun frontFile(ctx: Context) = File(ctx.filesDir, "lock_front.png")
    fun hasCutout(ctx: Context) = frontFile(ctx).exists()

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
    } catch (e: Exception) { false }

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
    fun layers(ctx: Context, c: LockConfig, width: Int, height: Int): Pair<Bitmap, Bitmap?> =
        if (c.photo) {
            val back = BitmapFactory.decodeFile(photoFile(ctx).path) ?: renderWall(c.wall, width, height)
            back to if (c.depth && hasCutout(ctx)) BitmapFactory.decodeFile(frontFile(ctx).path) else null
        } else if (c.depth) renderWall(c.wall, width, height, 1) to renderWall(c.wall, width, height, 2)
        else renderWall(c.wall, width, height) to null
}
