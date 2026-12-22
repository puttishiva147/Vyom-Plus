package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import kotlin.reflect.KProperty

val ACCENTS = listOf(
    Color(0xFFD27661), Color(0xFFFFB020), Color(0xFF9BE564),
    Color(0xFF4DD4FF), Color(0xFFB388FF), Color(0xFFEDEDEA),
)
val ACCENT_NAMES = listOf("Ember", "Amber", "Lime", "Cyan", "Violet", "Ivory")

/**
 * Every launcher setting. Compose-observable and saved immediately. Each setting registers itself,
 * so profiles and reloads cover new settings without a hand-kept list.
 */
object LP {
    private lateinit var sp: SharedPreferences
    private val registry = mutableListOf<Pref<*>>()

    class Pref<T : Any>(val key: String, private val default: () -> T, private val clamp: (T) -> T) {
        private var state by mutableStateOf<T?>(null)
        operator fun getValue(owner: Any?, p: KProperty<*>): T = state ?: default()
        fun read(from: SharedPreferences, prefix: String = "") {
            @Suppress("UNCHECKED_CAST")
            val raw = from.all[prefix + key] as? T
            state = clamp(raw ?: default())
        }
        fun write(to: SharedPreferences.Editor, prefix: String = "") { put(to, prefix + key, state ?: default()) }
        fun set(value: Any) {
            @Suppress("UNCHECKED_CAST")
            state = clamp(value as T)
            sp.edit().also { put(it, key, state!!) }.apply()
        }
        private fun put(e: SharedPreferences.Editor, k: String, v: Any) {
            when (v) { is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); is String -> e.putString(k, v) }
        }
    }

    private fun <T : Any> reg(p: Pref<T>) = p.also { registry += it }
    private fun int(key: String, def: Int, range: IntRange) = reg(Pref(key, { def }) { it.coerceIn(range) })
    private fun int(key: String, range: IntRange, def: () -> Int) = reg(Pref(key, def) { it.coerceIn(range) })
    private fun bool(key: String, def: Boolean) = reg(Pref(key, { def }) { it })
    private fun str(key: String) = reg(Pref(key, { "" }) { it })

    // appearance
    val themeMode by int("themeMode", 0, 0..2)          // graphite, black, light
    val accent by int("accent", 0, ACCENTS.indices)
    val fontStyle by int("fontStyle", 0, 0..2)          // mono, sans, serif
    val wallpaper by int("wallpaper", 0, 0..3)          // dots, solid, system, custom
    val wallpaperDim by int("wallpaperDim", 25, 0..80)
    val customWallpaperUri by str("customWallpaperUri")
    // icons
    val shape by int("shape", 1, 0..5)
    val iconThemeMode by int("iconThemeMode", 0, 0..2)  // dot matrix, original, monochrome
    val dotDensity by int("dotDensity", 9, 7..24)
    val iconPack by str("iconPack")
    val iconScale by int("iconScale", 100, 60..130)
    val labels by bool("labels", true)
    val labelScale by int("labelScale", 100, 80..140)
    // home
    val cols by int("cols", 4, 3..8)
    val rows by int("rows", 5, 3..9)
    val gridSpacing by int("gridSpacing", 8, 0..20)
    val autoAddApps by bool("autoAddApps", false)
    val lockLayout by bool("lockLayout", false)
    val pageIndicator by int("pageIndicator", 0, 0..2)  // dots, numbers, hidden
    val transitionStyle by int("transitionStyle", 0, 0..4) // slide, fade, instant, cube, depth
    // dock
    val dockSlots by int("dockSlots", 4, 3..7)          // app slots + 1 for the library button
    val dockStyle by int("dockStyle", 1, 0..3)          // clear, panel, floating, outline
    val dockAlpha by int("dockAlpha", 90, 0..100)
    val dockRadius by int("dockRadius", 26, 0..40)
    val dockHeight by int("dockHeight", 84, 64..128)
    val dockIconScale by int("dockIconScale", 100, 60..130)
    val dockLabels by bool("dockLabels", false)
    val dockLibraryButton by bool("dockLibraryButton", true)
    // clock
    val clockStyle by int("clockStyle", 0, 0..6)        // dots, large, small, off, stacked, analog, thin
    val clockPosition by int("clockPosition", 0, 0..2)  // above the grid, -, below the grid
    val clockAlign by int("clockAlign", 0, 0..2)
    val clockScale by int("clockScale", 100, 60..160)
    val clockColor by int("clockColor", 0, 0..6)        // theme text, accent, 5 fixed colours
    val clockDate by bool("clockDate", true)
    val clockBattery by bool("clockBattery", true)
    val h24 by bool("h24", false)
    // library
    val drawerCols by int("drawerCols", 2, 2..5)
    val drawerSort by int("drawerSort", 0, 0..2)
    // gestures: 0 none, 1 notifications, 2 quick panel, 3 app library, 4 settings, 5 lock screen
    val swipeDown by int("swipeDown", 0, 0..2)          // legacy, read once to seed gestureDown
    val doubleTapLock by bool("doubleTapLock", false)   // legacy, read once to seed gestureDoubleTap
    val gestureDown by int("gestureDown", 0..5) { intArrayOf(1, 2, 3)[sp.getInt("swipeDown", 0).coerceIn(0, 2)] }
    val gestureUp by int("gestureUp", 3, 0..5)
    val gestureDoubleTap by int("gestureDoubleTap", 0..5) { if (sp.getBoolean("doubleTapLock", false)) 5 else 0 }
    // feel
    val haptics by bool("haptics", true)
    val anim by bool("anim", true)

    var seeded by mutableStateOf(false); private set

    val dock = mutableStateListOf<String>()
    val hidden = mutableStateListOf<String>()
    val lockedApps = mutableStateListOf<String>()

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("vyomplus_launcher", Context.MODE_PRIVATE)
        registry.forEach { it.read(sp) }
        seeded = sp.getBoolean("seeded", false)
        fun load(list: MutableList<String>, key: String) {
            list.clear(); list.addAll((sp.getString(key, "") ?: "").split("|").filter { it.isNotEmpty() })
        }
        load(dock, "dock"); load(hidden, "hidden"); load(lockedApps, "lockedApps")
    }

    private fun pref(key: String) = registry.first { it.key == key }
    fun putInt(key: String, v: Int) = pref(key).set(v)
    fun putBool(key: String, v: Boolean) {
        if (key == "seeded") { seeded = v; sp.edit().putBoolean(key, v).apply() } else pref(key).set(v)
    }
    fun putString(key: String, v: String) = pref(key).set(v)

    /** Copies the live settings into a profile's namespace. */
    fun saveProfile(to: SharedPreferences.Editor, prefix: String) {
        registry.forEach { it.write(to, prefix) }
        to.putString(prefix + "dock", dock.joinToString("|")).putString(prefix + "hidden", hidden.joinToString("|"))
    }

    /** Makes a profile's saved settings live. A profile never saved before inherits the current ones. */
    fun loadProfile(from: SharedPreferences, prefix: String) {
        registry.forEach { if (from.contains(prefix + it.key)) { it.read(from, prefix) } }
        val e = sp.edit()
        registry.forEach { it.write(e) }
        e.apply()
        listOf(dock to "dock", hidden to "hidden").forEach { (list, key) ->
            val raw = from.getString(prefix + key, null) ?: return@forEach
            list.clear(); list.addAll(raw.split("|").filter { it.isNotEmpty() })
        }
        saveLists()
    }

    fun saveLists() {
        sp.edit().putString("dock", dock.joinToString("|")).putString("hidden", hidden.joinToString("|"))
            .putString("lockedApps", lockedApps.joinToString("|")).apply()
    }

    val dockCapacity get() = dockSlots - 1
    fun addToDock(pkg: String, at: Int = dock.size): Boolean {
        val from = dock.indexOf(pkg)
        if (from < 0 && dock.size >= dockCapacity) return false
        if (from >= 0) dock.removeAt(from)
        dock.add(at.coerceIn(0, dock.size), pkg); saveLists(); return true
    }
    fun removeFromDock(pkg: String) { if (dock.remove(pkg)) saveLists() }
    fun setHidden(pkg: String, hide: Boolean) {
        if (hide) { if (pkg !in hidden) hidden.add(pkg); dock.remove(pkg) } else hidden.remove(pkg)
        saveLists()
    }
    fun toggleAppLock(pkg: String) { if (!lockedApps.remove(pkg)) lockedApps.add(pkg); saveLists() }
    fun forgetPackage(pkg: String) { dock.remove(pkg); hidden.remove(pkg); lockedApps.remove(pkg); saveLists() }
}
