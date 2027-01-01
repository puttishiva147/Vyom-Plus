package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Apps may not switch the radios themselves. With Vyom+ Navigation on, the phone's own tile is pressed behind the
 * Vyom+ panel and the phone's shade is closed again, so only the Vyom+ panel is seen.
 */
object ShadeSwitch {
    private val main = Handler(Looper.getMainLooper())
    var busy = false
        private set

    /** Set by the panel window, so that it stops hiding the shade from the service while a tile is pressed. */
    var letThrough: ((Boolean) -> Unit)? = null

    private val WORDS = mapOf(
        "wifi" to listOf("wi-fi", "wifi", "wlan", "internet", "वाई-फ़ाई"), "bluetooth" to listOf("bluetooth", "ब्लूटूथ"),
        "data" to listOf("mobile data", "cellular data", "मोबाइल डेटा"), "airplane" to listOf("airplane", "aeroplane", "flight mode", "हवाई"),
        "location" to listOf("location", "gps", "जगह"), "saver" to listOf("battery saver", "power saving", "बैटरी सेवर"),
    )

    /**
     * Presses the tile and watches [isOn]. Some phones answer a tile with a small dialog of their own; [uncover] then
     * takes the Vyom+ panel out of its way. [fallback] opens the phone's own switch when nothing happened.
     */
    fun press(id: String, isOn: () -> Boolean, changed: () -> Unit, uncover: () -> Unit, fallback: () -> Unit) {
        val service = VyomPlusA11y.instance
        val words = WORDS[id]
        if (!LP.directSwitch || service == null || words == null || service.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return fallback()
        if (busy) return
        busy = true
        val before = isOn()
        letThrough?.invoke(true)
        fun finish(pressed: Boolean) {
            if (Build.VERSION.SDK_INT >= 31) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            else service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            var waited = 0
            fun check() {
                if (isOn() != before) { busy = false; letThrough?.invoke(false); changed() }
                else if (pressed && waited++ < 18) main.postDelayed({ check() }, 120)
                else {
                    val dialog = pressed && service.rootInActiveWindow?.packageName?.toString() == "com.android.systemui"
                    busy = false
                    letThrough?.invoke(false)
                    if (dialog) uncover() else fallback()
                }
            }
            main.postDelayed({ check() }, 100)
        }
        main.postDelayed({
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            var tries = 0
            fun look() {
                val tile = find(service, words)
                if (tile != null) { val ok = tile.performAction(AccessibilityNodeInfo.ACTION_CLICK); main.postDelayed({ finish(ok) }, 130) }
                else if (tries++ < 34) main.postDelayed({ look() }, 60)
                else finish(false)
            }
            main.postDelayed({ look() }, 110)
        }, 20)
    }

    /** For phone tiles whose state apps cannot read: press it behind the screen, or open [fallback] when it is not there. */
    fun tap(words: List<String>, fallback: () -> Unit) {
        val service = VyomPlusA11y.instance
        if (service == null || busy || service.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return fallback()
        busy = true
        main.postDelayed({
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            var tries = 0
            fun look() {
                val tile = find(service, words)
                if (tile == null && tries++ < 34) { main.postDelayed({ look() }, 60); return }
                val ok = tile?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                main.postDelayed({
                    if (Build.VERSION.SDK_INT >= 31) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                    else service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    busy = false
                    if (!ok) main.postDelayed(fallback, 200)
                }, if (ok) 450L else 0L)
            }
            main.postDelayed({ look() }, 110)
        }, 250)
    }

    /** The tile in the system's shade whose name matches, or the clickable thing around it. */
    private fun find(service: AccessibilityService, words: List<String>): AccessibilityNodeInfo? {
        val roots = try { service.windows.mapNotNull { it.root } } catch (e: RuntimeException) { emptyList() }
        for (root in roots) {
            if (root.packageName?.toString() != "com.android.systemui") continue
            val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
            var looked = 0
            while (queue.isNotEmpty() && looked++ < 600) {
                val node = queue.removeFirst()
                val name = "${node.contentDescription ?: ""} ${node.text ?: ""}".trim().lowercase()
                if (node.isVisibleToUser && words.any { name.startsWith(it) }) {
                    var at: AccessibilityNodeInfo? = node
                    repeat(4) { if (at?.isClickable == false) at = at?.parent }
                    at?.takeIf { it.isClickable }?.let { return it }
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }
}
