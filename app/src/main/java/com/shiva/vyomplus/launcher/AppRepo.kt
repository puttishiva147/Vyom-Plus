package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.drawable.BitmapDrawable
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.flow.MutableStateFlow
import org.xmlpull.v1.XmlPullParser

data class AppInfo(val pkg: String, val label: String)
data class IconPack(val pkg: String, val label: String)

/** Installed apps and the icon engine: custom image, then icon pack, then the app's own icon. */
class AppRepo(private val ctx: Context) {
    val apps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val icons = LruCache<String, ImageBitmap>(600)
    private val pm: PackageManager get() = ctx.packageManager

    /** Bumped when a custom icon or an installed package changes, so visible icons redraw. */
    var revision by mutableIntStateOf(0); private set

    fun iconPrefs() = ctx.getSharedPreferences("vyomplus_icons_${BranchProfiles.selected(ctx)}", Context.MODE_PRIVATE)

    fun reload() {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps.value = pm.queryIntentActivities(i, 0)
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .plus(Cloning.otherProfileApps(ctx))
            .sortedBy { it.label.lowercase() }
    }

    fun label(app: AppInfo): String = revision.let { _ -> iconPrefs() }.getString("label_${app.pkg}", null) ?: app.label
    fun rename(pkg: String, label: String) {
        iconPrefs().edit().apply { if (label.isBlank()) remove("label_$pkg") else putString("label_$pkg", label.trim()) }.apply()
        revision++
    }
    fun setCustomIcon(pkg: String, uri: String?) {
        iconPrefs().edit().apply { if (uri == null) remove("icon_$pkg") else putString("icon_$pkg", uri) }.apply()
        refreshIcons()
    }

    fun refreshIcons() { icons.evictAll(); synchronized(packMaps) { packMaps.clear() }; revision++ }

    private val updates = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    /** An updated app gets its new icon; everyone else's stays ready. */
    fun evict(pkg: String) { updates[pkg] = (updates[pkg] ?: 0) + 1 }

    /** Draws icons before anyone asks, [first] ones soonest, so screens open with them already there. */
    fun warm(first: List<String> = emptyList()) {
        (first + apps.value.map { it.pkg }).distinct().forEach { try { icon(it, false) } catch (e: Exception) {} }
    }

    fun key(pkg: String, original: Boolean): String {
        val mode = if (original) 1 else LP.iconThemeMode
        return "$pkg|$mode|${LP.shape}|${LP.dotDensity}|${LP.iconPack}|${LP.accentColor.toArgb()}|${LP.cIcon}|${LP.themeMode}|${BranchProfiles.selected(ctx)}|$revision|${updates[pkg] ?: 0}"
    }
    fun cached(key: String): ImageBitmap? = icons.get(key)

    /** A finished, shaped icon. Every surface uses this, so they always match. */
    fun icon(pkg: String, original: Boolean): ImageBitmap? {
        val key = key(pkg, original)
        icons.get(key)?.let { return it }
        val mode = if (original) 1 else LP.iconThemeMode
        val clone = if (isCloneKey(pkg)) activityOfKey(ctx, pkg) ?: return null else null
        val plain = custom(pkg) ?: run {
            val fromPack = packDrawable(LP.iconPack, realPackage(pkg))
            val d = fromPack ?: try { clone?.getIcon(0) ?: pm.getApplicationIcon(pkg) } catch (e: Exception) { return null }
            // Pack artwork is already shaped by its designer; only app icons get the chosen mask.
            var b = if (fromPack != null && d !is AdaptiveIconDrawable) draw(d) else shaped(d, mode)
            if (mode == 0) b = dotted(b, LP.dotDensity)
            if (mode == 2 && !(Build.VERSION.SDK_INT >= 33 && (d as? AdaptiveIconDrawable)?.monochrome != null)) b = tinted(b)
            b
        }
        // Android's own badge marks the clone; the original app's icon is left as it is.
        val bitmap = if (clone == null) plain else draw(pm.getUserBadgedIcon(BitmapDrawable(ctx.resources, plain), clone.user))
        return bitmap.asImageBitmap().also { icons.put(key, it) }
    }

    private fun iconTint() = if (LP.cIcon != 0) LP.cIcon else LP.accentColor.toArgb()

    private fun custom(pkg: String): Bitmap? {
        val uri = iconPrefs().getString("icon_$pkg", null)?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val src = ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) } ?: return null
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            mask(Bitmap.createScaledBitmap(square, SIDE, SIDE, true))
        } catch (_: Exception) { null }
    }

    private fun draw(d: Drawable): Bitmap {
        val b = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, SIDE, SIDE)
        d.draw(Canvas(b))
        return b
    }

    private fun shaped(d: Drawable, mode: Int): Bitmap {
        if (LP.shape == SHAPE_SYSTEM && mode != 2) return draw(d)
        val full = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        // Adaptive layers are 108dp with a 72dp visible centre, so they are drawn 1.5x and cropped.
        fun layer(l: Drawable?) {
            val o = SIDE / 4
            l?.setBounds(-o, -o, SIDE + o, SIDE + o); l?.draw(canvas)
        }
        if (d is AdaptiveIconDrawable) {
            val mono = if (mode == 2 && Build.VERSION.SDK_INT >= 33) d.monochrome else null
            if (mono != null) {
                canvas.drawColor(com.shiva.vyomplus.ui.Vx.Ghost.toArgb())
                mono.mutate().setTint(iconTint())
                layer(mono)
            } else { layer(d.background); layer(d.foreground) }
        } else {
            // Legacy icon: sit it on a plate so it matches the chosen shape.
            canvas.drawColor(Color.WHITE)
            val inset = SIDE / 8
            d.setBounds(inset, inset, SIDE - inset, SIDE - inset); d.draw(canvas)
        }
        return mask(full)
    }

    private fun mask(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawPath(shapePath(if (LP.shape == SHAPE_SYSTEM) 1 else LP.shape, SIDE.toFloat()), paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun dotted(src: Bitmap, density: Int): Bitmap {
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cell = SIDE / density.toFloat()
        for (row in 0 until density) for (col in 0 until density) {
            val color = src.getPixel(((col + .5f) * cell).toInt().coerceAtMost(SIDE - 1), ((row + .5f) * cell).toInt().coerceAtMost(SIDE - 1))
            if (Color.alpha(color) > 30) {
                paint.color = color
                canvas.drawCircle((col + .5f) * cell, (row + .5f) * cell, cell * .43f, paint)
            }
        }
        return out
    }

    private fun tinted(src: Bitmap): Bitmap {
        val accent = iconTint()
        val r = Color.red(accent) / 255f; val g = Color.green(accent) / 255f; val b = Color.blue(accent) / 255f
        val m = ColorMatrix(floatArrayOf(
            .30f * r, .59f * r, .11f * r, 0f, 40f * r,
            .30f * g, .59f * g, .11f * g, 0f, 40f * g,
            .30f * b, .59f * b, .11f * b, 0f, 40f * b,
            0f, 0f, 0f, 1f, 0f,
        ))
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
        return out
    }

    // ---- icon packs (the ADW / Nova "appfilter.xml" convention)

    private val packMaps = HashMap<String, Map<String, String>>()

    fun iconPacks(): List<IconPack> = PACK_ACTIONS.flatMap { action ->
        pm.queryIntentActivities(Intent(action), 0).map { IconPack(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
    }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }

    private fun packDrawable(pack: String, pkg: String): Drawable? {
        if (pack.isBlank()) return null
        return try {
            val res = pm.getResourcesForApplication(pack)
            val map = synchronized(packMaps) { packMaps.getOrPut(pack) { readAppFilter(res, pack) } }
            val component = pm.getLaunchIntentForPackage(pkg)?.component ?: return null
            val name = map["${component.packageName}/${component.className}"] ?: map[component.packageName] ?: return null
            val id = res.getIdentifier(name, "drawable", pack)
            if (id == 0) null else res.getDrawable(id, null)
        } catch (_: Exception) { null }
    }

    /** Maps "package/activity" (and bare package) to drawable names. */
    private fun readAppFilter(res: Resources, pack: String): Map<String, String> {
        val out = HashMap<String, String>()
        fun parse(p: XmlPullParser) {
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType != XmlPullParser.START_TAG || p.name != "item") continue
                val component = p.getAttributeValue(null, "component") ?: continue
                val drawable = p.getAttributeValue(null, "drawable") ?: continue
                val inner = component.substringAfter('{', "").substringBefore('}')
                if ('/' !in inner) continue
                val owner = inner.substringBefore('/')
                val cls = inner.substringAfter('/').let { if (it.startsWith(".")) owner + it else it }
                out["$owner/$cls"] = drawable
                out.putIfAbsent(owner, drawable)
            }
        }
        val xml = res.getIdentifier("appfilter", "xml", pack)
        if (xml != 0) res.getXml(xml).use { parse(it) }
        else res.assets.open("appfilter.xml").use { stream ->
            parse(android.util.Xml.newPullParser().apply { setInput(stream, null) })
        }
        return out
    }

    private fun resolvePkg(i: Intent): String? =
        pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY).firstOrNull()?.activityInfo?.packageName

    /** Dock: phone, messages, browser, camera (whatever this phone has). */
    fun defaultDock(): List<String> = listOfNotNull(
        resolvePkg(Intent(Intent.ACTION_DIAL)),
        resolvePkg(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)),
        resolvePkg(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
        resolvePkg(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
    ).distinct().filter { p -> apps.value.any { it.pkg == p } }

    fun launch(pkg: String): Boolean {
        if (isCloneKey(pkg)) {
            val app = activityOfKey(ctx, pkg) ?: return false
            return try { ctx.getSystemService(LauncherApps::class.java).startMainActivity(app.componentName, app.user, null, com.shiva.vyomplus.ui.Motion.launchOptions()); true }
            catch (e: Exception) { false }
        }
        val i = pm.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { ctx.startActivity(i, com.shiva.vyomplus.ui.Motion.launchOptions()); true } catch (e: Exception) { false }
    }

    companion object {
        private const val SIDE = 192
        const val SHAPE_SYSTEM = 5
        val SHAPE_NAMES = listOf("Circle", "Squircle", "Square", "Rounded", "Teardrop", "System")
        private val PACK_ACTIONS = listOf("org.adw.launcher.THEMES", "com.gau.go.launcherex.theme", "com.novalauncher.THEME")

        fun shapePath(shape: Int, s: Float): Path = Path().apply {
            val all = RectF(0f, 0f, s, s)
            fun round(f: Float) = addRoundRect(all, s * f, s * f, Path.Direction.CW)
            when (shape) {
                0 -> addOval(all, Path.Direction.CW)
                2 -> round(.08f)
                3 -> round(.22f)
                4 -> addRoundRect(all, floatArrayOf(s / 2, s / 2, s / 2, s / 2, s * .12f, s * .12f, s / 2, s / 2), Path.Direction.CW)
                else -> round(.34f)
            }
        }
    }
}
