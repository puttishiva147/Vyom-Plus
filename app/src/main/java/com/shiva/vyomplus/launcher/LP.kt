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
private val LOOK_KEYS = setOf(
    "themeMode", "accent", "fontStyle", "wallpaper", "wallId", "wallpaperDim", "shape", "iconThemeMode", "dotDensity", "iconScale",
    "labels", "labelScale", "cAccent", "cBg", "cBg2", "cPanel", "cText", "cIcon", "cClock", "cLibrary", "cQuick",
    "libraryAlpha", "quickAlpha", "corner", "blur", "gridSpacing", "pageIndicator", "transitionStyle", "motionStyle",
    "dockStyle", "dockAlpha", "dockRadius", "dockHeight", "dockIconScale", "dockLabels",
    "clockStyle", "clockPosition", "clockAlign", "clockScale", "clockColor", "clockDate", "clockBattery", "clockX", "clockY",
    "clockWidth", "clockFont", "clockWeight", "clockSpacing", "clockEffect", "clockBackdrop", "dateFormat", "datePlace",
    "tileColumns", "tileShape", "libraryGroupColumns", "libraryCorner", "statusBar", "dockHold", "holdTime", "keypadStyle", "keypadColor", "keypadAlpha", "keypadBorder", "keypadLetters", "folderShape", "folderAlpha", "folderGrid", "folderLook", "clockAllPages", "libraryIconScale", "searchBar", "spaceSpot",
)
private val PRESET_KEYS = setOf(
    "themeMode", "accent", "fontStyle", "wallpaper", "wallId", "cAccent", "cBg", "cBg2", "cPanel", "cText", "cIcon", "cClock",
    "cLibrary", "cQuick", "corner", "shape", "iconThemeMode", "clockStyle", "clockEffect",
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
        operator fun getValue(owner: Any?, p: KProperty<*>): T = value()
        fun value(): T = state ?: default()
        fun reset() { val old = value(); state = null; sp.edit().remove(key).apply(); state = default(); LP.remember(key, old, value()) }
        fun read(from: SharedPreferences, prefix: String = "") {
            @Suppress("UNCHECKED_CAST")
            val raw = from.all[prefix + key] as? T
            state = clamp(raw ?: default())
        }
        fun write(to: SharedPreferences.Editor, prefix: String = "") { put(to, prefix + key, state ?: default()) }
        fun set(value: Any) {
            val old = this.value()
            @Suppress("UNCHECKED_CAST")
            state = clamp(value as T)
            LP.remember(key, old, state!!)
            sp.edit().also { put(it, key, state!!) }.apply()
        }
        private fun put(e: SharedPreferences.Editor, k: String, v: Any) {
            when (v) { is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); is String -> e.putString(k, v) }
        }
    }

    private class Change(val key: String, val before: Any, var after: Any, var at: Long)
    private val past = mutableStateListOf<Change>()
    private val future = mutableStateListOf<Change>()
    private var replaying = false
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    /** One slide or drag is one step, however many values it passed through. */
    internal fun remember(key: String, before: Any, after: Any) {
        if (replaying || before == after || key == "tilesAdded" || key == "vaniTile" || key == "vaniPlace" || key == "orbVani" || key == "cursorTile") return
        val now = android.os.SystemClock.elapsedRealtime()
        val last = past.lastOrNull()
        if (last != null && last.key == key && now - last.at < 900) { last.after = after; last.at = now }
        else { past.add(Change(key, before, after, now)); if (past.size > 60) past.removeAt(0) }
        future.clear()
    }

    /** Settings that changed together, such as by a reset, go back together. */
    private fun replay(from: MutableList<Change>, to: MutableList<Change>, value: (Change) -> Any) {
        var step = from.removeLastOrNull() ?: return
        replaying = true
        while (true) {
            pref(step.key).set(value(step)); to.add(step)
            val next = from.lastOrNull() ?: break
            if (kotlin.math.abs(next.at - step.at) > 40) break
            step = from.removeAt(from.lastIndex)
        }
        replaying = false
    }
    fun undo() = replay(past, future) { it.before }
    fun redo() = replay(future, past) { it.after }

    private fun <T : Any> reg(p: Pref<T>) = p.also { registry += it }
    private fun int(key: String, def: Int, range: IntRange) = reg(Pref(key, { def }) { it.coerceIn(range) })
    private fun int(key: String, range: IntRange, def: () -> Int) = reg(Pref(key, def) { it.coerceIn(range) })
    private fun bool(key: String, def: Boolean) = reg(Pref(key, { def }) { it })
    private fun str(key: String) = reg(Pref(key, { "" }) { it })
    private fun color(key: String) = reg(Pref(key, { 0 }) { it })

    // appearance
    val themeMode by int("themeMode", 0, 0..2)          // graphite, black, light
    val accent by int("accent", 0, ACCENTS.indices)
    val fontStyle by int("fontStyle", 0, 0..6)          // names are in FONT_NAMES
    val wallpaper by int("wallpaper", 4, 0..4)          // dots, solid, system, custom, Vyom+
    val wallId by int("wallId", 0, 0..5)                // which Vyom+ wallpaper
    val tide by bool("tide", false)                     // the waterdrop notch display
    val tideNotes by bool("tideNotes", true)
    val tideSound by bool("tideSound", true)
    val pullPanel by bool("pullPanel", true)
    val orb by bool("orb", false)                       // floating assistive button
    val orbSize by int("orbSize", 56, 36..84)
    val orbAlpha by int("orbAlpha", 90, 20..100)
    val orbEdge by int("orbEdge", 1, 1..4)              // swipe from right, left, top, bottom
    val orbStyle by int("orbStyle", 0, 0..3)            // orbit, solid, ring, dot
    val orbColor by color("orbColor")
    val orbIdle by bool("orbIdle", true)
    val orbSnap by bool("orbSnap", true)
    val orbHaptics by int("orbHaptics", 2, 0..3)        // off, light, medium, strong
    val orbTap by int("orbTap", 0, 0..15)               // indexes into ORB_DOES
    val orbDouble by int("orbDouble", 1, 0..13)
    val orbHold by int("orbHold", 1, 0..13)
    val orbItems by str("orbItems")
    val orbPos by int("orbPos", 50, 5..95)              // where on its edge the sidebar handle sits
    val orbScale by int("orbScale", 100, 70..130)
    val sideApps by str("sideApps")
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
    val motionStyle by int("motionStyle", 1, 0..2) // calm, alive, playful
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
    val clockStyle by int("clockStyle", 0, 0..10)       // names are in CLOCK_STYLES
    val clockPosition by int("clockPosition", 0, 0..3)  // above the grid, -, below, free
    val clockAlign by int("clockAlign", 0, 0..2)
    val clockScale by int("clockScale", 100, 60..160)
    val clockColor by int("clockColor", 0, 0..6)        // theme text, accent, 5 fixed colours
    val clockDate by bool("clockDate", true)
    val clockBattery by bool("clockBattery", true)
    val h24 by bool("h24", false)
    val clockAllPages by bool("clockAllPages", false)   // off: the clock lives on the main page only
    val folderLook by int("folderLook", 0, 0..1)        // Vyom+ emblem, app previews
    // library
    val drawerCols by int("drawerCols", 2, 2..5)
    val drawerSort by int("drawerSort", 0, 0..2)
    // gestures: 0 none, 1 notifications, 2 quick panel, 3 app library, 4 settings, 5 lock screen
    val swipeDown by int("swipeDown", 0, 0..2)          // legacy, read once to seed gestureDown
    val doubleTapLock by bool("doubleTapLock", false)   // legacy, read once to seed gestureDoubleTap
    val gestureDown by int("gestureDown", 0..12) { intArrayOf(1, 2, 3)[sp.getInt("swipeDown", 0).coerceIn(0, 2)] }
    val gestureUp by int("gestureUp", 3, 0..12)
    val gestureDoubleTap by int("gestureDoubleTap", 0..12) { 5 }
    // feel
    val haptics by bool("haptics", true)
    val anim by bool("anim", true)

    var seeded by mutableStateOf(false); private set

    // custom colours as ARGB; 0 means "use the theme's own"
    val cAccent by color("cAccent")
    val cBg by color("cBg")
    val cBg2 by color("cBg2")            // second colour of the home gradient
    val cPanel by color("cPanel")
    val cText by color("cText")
    val cIcon by color("cIcon")          // monochrome icon tint
    val cClock by color("cClock")
    val cLibrary by color("cLibrary")
    val cQuick by color("cQuick")
    val libraryAlpha by int("libraryAlpha", 100, 40..100)
    val quickAlpha by int("quickAlpha", 94, 40..100)
    val corner by int("corner", 18, 4..30)
    val blur by int("blur", 12, 0..30)   // behind panels, Android 12+
    // free clock
    val clockX by int("clockX", 0, 0..1000)
    val clockY by int("clockY", 60, 0..1000)
    val clockWidth by int("clockWidth", 100, 40..100)
    val clockFont by int("clockFont", 0, 0..5)
    val clockWeight by int("clockWeight", 4, 1..9)
    val clockSpacing by int("clockSpacing", 0, -4..16)
    val clockEffect by int("clockEffect", 0, 0..3)
    val clockBackdrop by int("clockBackdrop", 0, 0..2)
    val dateFormat by int("dateFormat", 0, 0..4)
    val datePlace by int("datePlace", 0, 0..1)
    // more gestures (action numbers are listed in Gestures.kt)
    val gestureTap by int("gestureTap", 0, 0..12)
    val gestureLongPress by int("gestureLongPress", 9, 0..12)
    val gestureTwoUp by int("gestureTwoUp", 6, 0..12)
    val gestureTwoDown by int("gestureTwoDown", 2, 0..12)
    val gestureTwoLeft by int("gestureTwoLeft", 0, 0..12)
    val gestureTwoRight by int("gestureTwoRight", 0, 0..12)
    val gesturePinch by int("gesturePinch", 10, 0..12)
    val gestureDockLeft by int("gestureDockLeft", 0, 0..12)
    val gestureDockRight by int("gestureDockRight", 0, 0..12)
    val gestureEdgeLeft by int("gestureEdgeLeft", 3, 0..12)
    val gestureEdgeRight by int("gestureEdgeRight", 0, 0..12)
    val sensitivity by int("sensitivity", 3, 1..5)
    // control centre
    val tiles by str("tiles")
    val tileIcons by str("tileIcons")
    val directSwitch by bool("directSwitch", true)
    val pullBelow by bool("pullBelow", true)
    val noteAlpha by int("noteAlpha", 90, 30..100)
    val noteGroup by bool("noteGroup", true)
    val noteActions by bool("noteActions", true)
    val noteOngoing by bool("noteOngoing", true)
    val orbSections by str("orbSections")
    val tideCover by bool("tideCover", true)
    val mediaSize by int("mediaSize", 100, 80..170)
    val autoClips by bool("autoClips", true)
    val bigTiles by bool("bigTiles", false)
    val glass by int("glass", 55, 15..100)
    val heroHeight by int("heroHeight", 62, 48..110)
    val tileHeight by int("tileHeight", 56, 46..100)
    val sliderHeight by int("sliderHeight", 50, 34..80)
    val tileGap by int("tileGap", 9, 2..24)
    val quickTop by int("quickTop", 0, 0..240)
    val quickRows by int("quickRows", 2, 1..12)
    val tilesAdded by bool("tilesAdded", false)
    val vaniTile by bool("vaniTile", false)
    val vaniPlace by bool("vaniPlace", false)
    val vaniLock by bool("vaniLock", true)
    val vaniSpeak by bool("vaniSpeak", true)
    val vaniKeysCursor by bool("vaniKeysCursor", false)
    val cursorTile by bool("cursorTile", false)
    val orbVani by bool("orbVani", false)
    val vaniKeys by bool("vaniKeys", true)
    val freeQuick by bool("freeQuick", false)
    val freeItems by str("freeItems")
    val tideStay by int("tideStay", 5, 3..12)
    val replaceShade by bool("replaceShade", true)
    val keyHeight by int("keyHeight", 100, 70..150)
    val keyRound by int("keyRound", 10, 0..26)
    val keyHold by int("keyHold", 300, 150..600)
    val keySide by int("keySide", 0, 0..2)
    val keyNumbers by bool("keyNumbers", true)
    val keyBorders by bool("keyBorders", true)
    val keyPreview by bool("keyPreview", true)
    val keyVibrate by bool("keyVibrate", true)
    val keySound by bool("keySound", false)
    val keySuggest by bool("keySuggest", true)
    val keyCorrect by bool("keyCorrect", true)
    val keyCaps by bool("keyCaps", true)
    val keyPeriod by bool("keyPeriod", true)
    val quickSections by str("quickSections")
    val tileColumns by int("tileColumns", 4, 3..5)
    val tileShape by int("tileShape", 0, 0..2)
    val panelMedia by bool("panelMedia", true)
    val panelSliders by bool("panelSliders", true)
    val panelInfo by bool("panelInfo", true)
    // search, folders, library
    val searchBar by int("searchBar", 0, 0..2)        // none, top, above dock
    val folderShape by int("folderShape", 0, 0..2)    // rounded, circle, square
    val folderAlpha by int("folderAlpha", 92, 0..100)
    val folderGrid by int("folderGrid", 2, 2..3)
    val libraryIconScale by int("libraryIconScale", 100, 70..130)

    // app library, clones
    val libraryGroupColumns by int("libraryGroupColumns", 2, 2..3)
    val statusBar by int("statusBar", 0, 0..2)      // phone's own, Vyom+ style, hidden
    val spaceSpot by int("spaceSpot", 2, 0..2) // My Space spot in the App Library: off, tap, double tap
    val libraryCorner by int("libraryCorner", 32, 8..48)
    val dockHold by int("dockHold", 600, 300..3000)  // ms on the dock button before hidden apps
    val holdTime by int("holdTime", 400, 200..1200)  // ms before a touch on home counts as holding
    val clonesInLibrary by bool("clonesInLibrary", true)
    // PIN keypad
    val keypadStyle by int("keypadStyle", 0, 0..3)
    val keypadColor by color("keypadColor")
    val keypadAlpha by int("keypadAlpha", 100, 20..100)
    val keypadBorder by bool("keypadBorder", true)
    val keypadLetters by bool("keypadLetters", true)
    val keypadAnim by bool("keypadAnim", true)

    /** Action gestures that open an app remember which one, per slot. */
    fun gestureApp(slot: String): String = apps[slot].orEmpty()
    fun setGestureApp(slot: String, pkg: String) { apps[slot] = pkg; sp.edit().putString("gapp_$slot", pkg).apply() }
    private val apps = mutableStateMapOf<String, String>()

    val accentColor: Color get() = if (cAccent != 0) Color(cAccent) else ACCENTS[accent]

    /** The current look as text, for saved themes. Behaviour and gesture settings are left out. */
    fun lookSnapshot(): Map<String, Any> = registry.filter { it.key in LOOK_KEYS }.associate { it.key to it.value() }
    /** Replaces the whole look: anything the look does not name goes back to its default. */
    fun applyLook(values: Map<String, Any>) = registry.filter { it.key in LOOK_KEYS }.forEach { p ->
        val v = values[p.key]
        if (v != null && v.javaClass == p.value().javaClass) p.set(v) else p.reset()
    }
    /** A preset changes colours and style only; layout, clock position and dock stay as the user set them. */
    fun applyPreset(values: Map<String, Any>) = registry.filter { it.key in PRESET_KEYS }.forEach { p ->
        val v = values[p.key]
        if (v != null && v.javaClass == p.value().javaClass) p.set(v) else p.reset()
    }
    fun reset(vararg keys: String) = registry.filter { it.key in keys }.forEach { it.reset() }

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
        apps.clear()
        sp.all.forEach { (k, v) -> if (k.startsWith("gapp_") && v is String) apps[k.removePrefix("gapp_")] = v }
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
