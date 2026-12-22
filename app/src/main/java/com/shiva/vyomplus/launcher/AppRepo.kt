package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.net.Uri
import android.graphics.drawable.Drawable
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow

data class AppInfo(val pkg: String, val label: String)

/** Installed launchable apps, icons (re-masked so the chosen icon shape applies to all) and first-run defaults. */
class AppRepo(private val ctx: Context) {
    val apps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val icons = LruCache<String, ImageBitmap>(400)
    private val pm: PackageManager get() = ctx.packageManager

    fun reload() {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps.value = pm.queryIntentActivities(i, 0)
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    fun evict(pkg: String) { icons.remove(pkg) }
    fun cached(pkg: String): ImageBitmap? = icons.get(pkg)

    fun iconFor(pkg: String): ImageBitmap? {
        icons.get(pkg)?.let { return it }
        val customUri = ctx.getSharedPreferences("vyomplus_icons_${BranchProfiles.selected(ctx)}", Context.MODE_PRIVATE).getString("icon_$pkg", null)
        if (!customUri.isNullOrBlank()) {
            try {
                val custom = ctx.contentResolver.openInputStream(Uri.parse(customUri))?.use { BitmapFactory.decodeStream(it) }
                if (custom != null) {
                    val image = custom.asImageBitmap()
                    icons.put(pkg, image)
                    return image
                }
            } catch (_: Exception) { }
        }
        val d = try { pm.getApplicationIcon(pkg) } catch (e: Exception) { return null }
        val bmp = render(d)
        icons.put(pkg, bmp)
        return bmp
    }

    private fun render(d: Drawable): ImageBitmap {
        // Use Android's own adaptive icon renderer and mask; do not enlarge layers manually.
        val side = 256
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        d.setBounds(0, 0, side, side)
        d.draw(canvas)
        return bitmap.asImageBitmap()
    }

    private fun resolvePkg(i: Intent): String? =
        pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY).firstOrNull()?.activityInfo?.packageName

    /** Dock: phone, messages, browser, camera (whatever this phone has). */
    fun defaultDock(): List<String> = listOfNotNull(
        resolvePkg(Intent(Intent.ACTION_DIAL)),
        resolvePkg(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)),
        resolvePkg(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))),
        resolvePkg(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
    ).distinct().filter { p -> apps.value.any { it.pkg == p } }

    fun launch(pkg: String): Boolean {
        val i = pm.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { ctx.startActivity(i); true } catch (e: Exception) { false }
    }
}
