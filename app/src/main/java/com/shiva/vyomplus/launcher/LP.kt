package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

val ACCENTS = listOf(
    Color(0xFFD27661), Color(0xFFFFB020), Color(0xFF9BE564),
    Color(0xFF4DD4FF), Color(0xFFB388FF), Color(0xFFEDEDEA),
)
val ACCENT_NAMES = listOf("EMBER", "AMBER", "LIME", "CYAN", "VIOLET", "IVORY")

/** Every launcher setting. Compose-observable and saved to SharedPreferences immediately. */
object LP {
    private lateinit var sp: SharedPreferences

    var accent by mutableIntStateOf(0); private set
    var shape by mutableIntStateOf(1); private set          // 0 circle, 1 squircle, 2 square
    var iconThemeMode by mutableIntStateOf(0); private set // 0 Vyom+ Dot, 1 original app icons
    var cols by mutableIntStateOf(4); private set
    var rows by mutableIntStateOf(5); private set
    var gridSpacing by mutableIntStateOf(8); private set
    var iconScale by mutableIntStateOf(100); private set    // percent
    var clockStyle by mutableIntStateOf(0); private set
    var clockPosition by mutableIntStateOf(0); private set // 0 top, 1 middle, 2 bottom     // 0 dots, 1 big, 2 small, 3 off
    var wallpaper by mutableIntStateOf(0); private set      // 0 dots, 1 solid, 2 system, 3 custom image
    var customWallpaperUri by mutableStateOf("") ; private set
    var swipeDown by mutableIntStateOf(0); private set      // 0 notifications, 1 quick panel, 2 search
    var drawerCols by mutableIntStateOf(4); private set
    var drawerSort by mutableIntStateOf(0); private set
    var dockSlots by mutableIntStateOf(4); private set
    var labelScale by mutableIntStateOf(100); private set
    var folderStyle by mutableIntStateOf(0); private set
    var transitionStyle by mutableIntStateOf(0); private set
    var labels by mutableStateOf(true); private set
    var h24 by mutableStateOf(false); private set
    var doubleTapLock by mutableStateOf(false); private set
    var haptics by mutableStateOf(true); private set
    var anim by mutableStateOf(true); private set
    var seeded by mutableStateOf(false); private set

    val pins = mutableStateListOf<String>()
    val dock = mutableStateListOf<String>()
    val hidden = mutableStateListOf<String>()
    val lockedApps = mutableStateListOf<String>()
    val widgetIds = mutableStateListOf<Int>()
    val widgetSizes = mutableStateMapOf<Int, Int>() // 0 small, 1 medium, 2 large, 3 extra-large

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("vyomplus_launcher", Context.MODE_PRIVATE)
        accent = sp.getInt("accent", 0); shape = sp.getInt("shape", 1)
        iconThemeMode = sp.getInt("iconThemeMode", 0).coerceIn(0, 1)
        cols = sp.getInt("cols", 4); rows = sp.getInt("rows", 5)
        gridSpacing = sp.getInt("gridSpacing", 8).coerceIn(0, 20)
        iconScale = sp.getInt("iconScale", 100); clockStyle = sp.getInt("clockStyle", 0); clockPosition = sp.getInt("clockPosition", 0).coerceIn(0, 2)
        wallpaper = sp.getInt("wallpaper", 0); customWallpaperUri = sp.getString("customWallpaperUri", "") ?: ""; swipeDown = sp.getInt("swipeDown", 0)
        drawerCols = sp.getInt("drawerCols", 4).coerceIn(3, 6)
        drawerSort = sp.getInt("drawerSort", 0).coerceIn(0, 2)
        dockSlots = sp.getInt("dockSlots", 4).coerceIn(3, 6)
        labelScale = sp.getInt("labelScale", 100).coerceIn(80, 130)
        folderStyle = sp.getInt("folderStyle", 0).coerceIn(0, 2)
        transitionStyle = sp.getInt("transitionStyle", 0).coerceIn(0, 2)
        labels = sp.getBoolean("labels", true); h24 = sp.getBoolean("h24", false)
        doubleTapLock = sp.getBoolean("doubleTapLock", false); haptics = sp.getBoolean("haptics", true)
        anim = sp.getBoolean("anim", true); seeded = sp.getBoolean("seeded", false)
        pins.clear(); dock.clear(); hidden.clear(); lockedApps.clear(); widgetIds.clear()
        pins.addAll(strings("pins")); dock.addAll(strings("dock")); hidden.addAll(strings("hidden")); lockedApps.addAll(strings("lockedApps"))
        widgetIds.addAll(strings("widgets").mapNotNull { it.toIntOrNull() })
        widgetSizes.clear(); widgetIds.forEach { id -> widgetSizes[id] = sp.getInt("widgetSize_$id", 1).coerceIn(0, 3) }
    }

    private fun strings(k: String) = (sp.getString(k, "") ?: "").split("|").filter { it.isNotEmpty() }

    fun putInt(key: String, v: Int) {
        when (key) {
            "accent" -> accent = v; "shape" -> shape = v; "iconThemeMode" -> iconThemeMode = v.coerceIn(0, 1); "cols" -> cols = v; "rows" -> rows = v
            "gridSpacing" -> gridSpacing = v.coerceIn(0, 20)
            "iconScale" -> iconScale = v; "clockStyle" -> clockStyle = v; "clockPosition" -> clockPosition = v.coerceIn(0, 2); "wallpaper" -> wallpaper = v
            "swipeDown" -> swipeDown = v
            "drawerCols" -> drawerCols = v.coerceIn(3, 6)
            "drawerSort" -> drawerSort = v.coerceIn(0, 2)
            "dockSlots" -> dockSlots = v.coerceIn(3, 6)
            "labelScale" -> labelScale = v.coerceIn(80, 130)
            "folderStyle" -> folderStyle = v.coerceIn(0, 2)
            "transitionStyle" -> transitionStyle = v.coerceIn(0, 2)
        }
        sp.edit().putInt(key, v).apply()
    }

    fun putString(key: String, v: String) { if (key == "customWallpaperUri") customWallpaperUri = v; sp.edit().putString(key, v).apply() }

    fun putBool(key: String, v: Boolean) {
        when (key) {
            "labels" -> labels = v; "h24" -> h24 = v; "doubleTapLock" -> doubleTapLock = v
            "haptics" -> haptics = v; "anim" -> anim = v; "seeded" -> seeded = v
        }
        sp.edit().putBoolean(key, v).apply()
    }

    fun saveLists() {
        sp.edit().putString("pins", pins.joinToString("|")).putString("dock", dock.joinToString("|"))
            .putString("hidden", hidden.joinToString("|")).putString("lockedApps", lockedApps.joinToString("|")).putString("widgets", widgetIds.joinToString("|")).apply()
    }

    fun togglePin(pkg: String) { if (!pins.remove(pkg)) pins.add(pkg); saveLists() }
    fun toggleDock(pkg: String): Boolean {
        if (dock.remove(pkg)) { saveLists(); return true }
        if (dock.size >= (dockSlots - 1).coerceAtLeast(2)) return false
        dock.add(pkg); saveLists(); return true
    }
    fun toggleHidden(pkg: String) { if (!hidden.remove(pkg)) { hidden.add(pkg); pins.remove(pkg); dock.remove(pkg) }; saveLists() }
    fun toggleAppLock(pkg: String) { if (!lockedApps.remove(pkg)) lockedApps.add(pkg); saveLists() }
    fun addWidget(id: Int) { widgetIds.add(id); widgetSizes[id] = 1; sp.edit().putInt("widgetSize_$id", 1).apply(); saveLists() }
    fun setWidgetSize(id: Int, size: Int) { val safe = size.coerceIn(0, 3); widgetSizes[id] = safe; sp.edit().putInt("widgetSize_$id", safe).apply() }
    fun removeWidget(id: Int) { widgetIds.remove(id); widgetSizes.remove(id); sp.edit().remove("widgetSize_$id").apply(); saveLists() }
    fun forgetPackage(pkg: String) { pins.remove(pkg); dock.remove(pkg); hidden.remove(pkg); lockedApps.remove(pkg); saveLists() }
}
