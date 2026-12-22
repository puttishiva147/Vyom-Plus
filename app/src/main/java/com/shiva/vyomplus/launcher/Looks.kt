package com.shiva.vyomplus.launcher

import android.content.Context
import org.json.JSONObject

/** Ready-made looks, plus the user's own saved ones. A look holds appearance only, never gestures or layout. */
object Looks {
    private fun c(argb: Long) = argb.toInt()
    private fun palette(bg: Long, bg2: Long, panel: Long, text: Long, accent: Long, vararg extra: Pair<String, Any>) =
        mapOf<String, Any>("cBg" to c(bg), "cBg2" to c(bg2), "cPanel" to c(panel), "cText" to c(text), "cAccent" to c(accent), "wallpaper" to 1) + extra

    val PRESETS: List<Pair<String, Map<String, Any>>> = listOf(
        "Vyom" to emptyMap(),
        "Midnight" to palette(0xFF0A1024, 0xFF03050C, 0xFF121A33, 0xFFE6ECFF, 0xFF6C8CFF, "corner" to 22),
        "Aurora" to palette(0xFF06231F, 0xFF120A2A, 0xFF10262B, 0xFFE9FFF7, 0xFF3FE0B0, "corner" to 26, "clockEffect" to 3),
        "Sunset" to palette(0xFF3A1430, 0xFF0F0710, 0xFF2A1524, 0xFFFFEDE3, 0xFFFF8A5B, "clockStyle" to 4),
        "Forest" to palette(0xFF112018, 0xFF070D09, 0xFF18291F, 0xFFE8F2E6, 0xFF8FD16A, "shape" to 2),
        "Rose" to palette(0xFFFFF0F3, 0xFFFFDDE5, 0xFFFFFFFF, 0xFF3A1822, 0xFFD8456B, "themeMode" to 2),
        "Sky" to palette(0xFFEAF5FF, 0xFFCFE6FF, 0xFFFFFFFF, 0xFF0D2238, 0xFF1877D8, "themeMode" to 2),
        "Gold" to palette(0xFF0E0B05, 0xFF000000, 0xFF1A150A, 0xFFF7EBCB, 0xFFE0B24A, "fontStyle" to 2, "clockStyle" to 6),
        "Neon" to palette(0xFF05010D, 0xFF12002B, 0xFF140A24, 0xFFF4EDFF, 0xFFFF2BD6, "clockStyle" to 8, "clockEffect" to 2),
        "Mono Ink" to palette(0xFF000000, 0xFF000000, 0xFF0D0D0D, 0xFFFFFFFF, 0xFFFFFFFF, "iconThemeMode" to 2, "corner" to 6, "shape" to 0),
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vyomplus_looks", Context.MODE_PRIVATE)

    fun saved(ctx: Context): List<String> = prefs(ctx).all.keys.sorted()

    fun save(ctx: Context, name: String) =
        prefs(ctx).edit().putString(name, JSONObject(LP.lookSnapshot()).toString()).apply()

    fun load(ctx: Context, name: String): Map<String, Any> = try {
        val json = JSONObject(prefs(ctx).getString(name, "{}") ?: "{}")
        json.keys().asSequence().associateWith { json.get(it) }
    } catch (_: Exception) { emptyMap() }

    fun delete(ctx: Context, name: String) = prefs(ctx).edit().remove(name).apply()
}
