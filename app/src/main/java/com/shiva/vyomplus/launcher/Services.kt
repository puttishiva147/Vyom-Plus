package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Optional accessibility service. It performs the system "global actions" that a normal app is not allowed to
 * trigger and draws the lock screen and orb. The only screen content it looks at is the phone's own lock, just
 * after an unlock was asked for, to see whether its keypad is still open (see [watchKeypad]).
 */
class VyomPlusA11y : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        enabled.value = true
        // After a restart nothing else would lock a phone that relies on the Vyom+ passcode.
        if (android.os.SystemClock.elapsedRealtime() < 180_000 && LockStore.enabled(this) && LockStore.askPin(this) && lock == null) {
            // A failure here must not stop the screen events and the ball from being set up below.
            guarded("lock at restart") { lock = LockOverlay(this) { hideLock() }.takeIf { it.show() } }
        }
        val screen = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) }
        ContextCompat.registerReceiver(this, screenEvents, screen, ContextCompat.RECEIVER_NOT_EXPORTED)
        listening = true
        // A sidebar arranged before Vani was on it gets it once.
        guarded("orb vani") {
            if (!LP.orbVani) {
                if (LP.orbItems.isNotEmpty()) LP.putString("orbItems", LP.orbItems + ",vani,cursor")
                LP.putBool("orbVani", true)
            }
        }
        syncOrb()
        syncTide()
        syncPull()
        LockOverlay.prepare(this)
        guarded("lock cover") { readyCover() }
        buildLater()
        com.shiva.vyomplus.KeepAlive.sync(this)
    }

    private var listening = false
    private var orb: Orb? = null
    private var tide: Tide? = null
    fun tapNotch() { tide?.openPanel() }
    val lockShown get() = lock != null
    fun closePulled() { pull?.close() }

    // Both volume buttons pressed together open Vyom Vani. Other keys pass untouched.
    private val held = HashSet<Int>()
    override fun onKeyEvent(event: android.view.KeyEvent): Boolean {
        val key = event.keyCode
        if (key != android.view.KeyEvent.KEYCODE_VOLUME_UP && key != android.view.KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (event.action != android.view.KeyEvent.ACTION_DOWN) { held.remove(key); return false }
        held.add(key)
        if (held.size < 2 || !LP.vaniKeys) return false
        held.clear()
        if (LP.vaniKeysCursor && !getSystemService(KeyguardManager::class.java).isKeyguardLocked && !VaniCursor.active) VaniCursor.start(this) else Vani.show(this)
        return true
    }
    fun openPulled(left: Boolean) { (pull ?: PullPanel(this).also { pull = it }).openPanel(left) }

    private var pull: PullPanel? = null

    /** The right-hand pull for the control centre: on unless switched off, never over the lock screen. */
    /** After a change in Settings, the strips are laid out again. */
    fun redrawPull() { pull?.hide(); syncPull() }

    fun syncPull() {
        guarded("panel") {
            if (!LP.pullPanel || lock != null || getSystemService(KeyguardManager::class.java).isKeyguardLocked) { pull?.hide(); return@guarded }
            val current = pull ?: PullPanel(this).also { pull = it }
            if (!current.shown) current.show()
        }
    }

    /** Shows, hides or redraws the notch display to match the settings. */
    fun syncTide() {
        guarded("tide") {
            tide?.hide()
            tide = null
            if (LP.tide && !getSystemService(KeyguardManager::class.java).isKeyguardLocked) tide = Tide(this).also { it.show() }
        }
    }

    private fun restoreTide() {
        if (!LP.tide || lock != null || getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        guarded("tide") {
            val current = tide ?: Tide(this).also { tide = it }
            if (!current.shown) current.show()
        }
    }
    private var lock: LockOverlay? = null

    private fun hideLock() { lock?.hide(); lock = null; restoreOrb(); LockOverlay.prepare(this); buildLater() }

    /** The next lock screen, painted while the phone is in use so that nothing is left to draw on waking. */
    private var spare: LockOverlay? = null
    private var studio: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val buildSpare = Runnable {
        if (spare != null || lock != null || !LockStore.enabled(this) || LockStore.option(this, "instant", 1) != 1) return@Runnable
        if (!getSystemService(android.os.PowerManager::class.java).isInteractive || getSystemService(KeyguardManager::class.java).isKeyguardLocked) return@Runnable
        if (studio == null) studio = LockStore.watch(this) { dropSpare(); buildLater() }
        guarded("spare lock") { spare = LockOverlay(this) { hideLock() }.takeIf { it.show(unseen = true) } }
    }
    private fun buildLater() { handler.removeCallbacks(buildSpare); handler.postDelayed(buildSpare, 2500) }
    private fun dropSpare() { spare?.hide(); spare = null }

    private var waiting = false

    /** False until the permission is switched off and on again after an update that added it. */
    fun canSwipe() = (serviceInfo?.capabilities ?: 0) and android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0

    /** A swipe up on the phone's own lock screen, which opens its keypad. */
    fun swipeUp(): Boolean {
        val screen = android.util.DisplayMetrics()
        @Suppress("DEPRECATION") (getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealMetrics(screen)
        val path = android.graphics.Path().apply {
            moveTo(screen.widthPixels / 2f, screen.heightPixels * .8f); lineTo(screen.widthPixels / 2f, screen.heightPixels * .15f)
        }
        return try {
            dispatchGesture(android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 110)).build(), null, null)
        } catch (e: RuntimeException) { false }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var watch: Runnable? = null

    private fun stopWatching() { watch?.let { handler.removeCallbacks(it) }; watch = null }

    fun watchKeypad(onShown: () -> Unit) {
        var seen = false
        var goneSince = 0L
        var faceSince = 0L
        // Looked at often until the keypad appears and again once it has gone; reading the screen slows the unlock.
        watchSystemLock(every = { if (!seen) 80L else if (goneSince == 0L) 200L else 60L }) { keyguard, keypad ->
            // A correct PIN unlocks the phone before the keypad has finished leaving; that is not coming back.
            val stillLocked = !keyguard.isDeviceSecure || keyguard.isDeviceLocked
            val now = android.os.SystemClock.elapsedRealtime()
            if (keypad) { if (!seen) onShown(); seen = true; goneSince = 0 }
            else if (seen && stillLocked && keyguard.isKeyguardLocked) {
                if (goneSince == 0L) goneSince = now
                // Swiped back down: the phone's own lock screen is showing again, so there is no need to wait.
                if (lockFaceShowing()) { if (faceSince == 0L) faceSince = now } else faceSince = 0
            } else goneSince = 0
            if (goneSince == 0L) faceSince = 0
            // Some phones take well over a second to unlock after a correct PIN. Where the lock screen is not
            // recognised, the keypad therefore has to stay gone for long.
            goneSince != 0L && (now - goneSince >= KEYPAD_GONE || faceSince != 0L && now - faceSince >= 900)
        }
    }

    /** Whether the phone's lock screen itself (its clock and status) is in front. Only part names are looked at. */
    private fun lockFaceShowing(): Boolean {
        val root = try { rootInActiveWindow } catch (e: RuntimeException) { null } ?: return false
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>().apply { add(root) }
        val names = LinkedHashSet<String>()
        var looked = 0
        var face = false
        while (queue.isNotEmpty() && looked++ < 300 && !face) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val id = node.viewIdResourceName.orEmpty().substringAfter('/').lowercase()
                if (id.isNotEmpty()) names.add(id)
                face = LOCK_FACE.containsMatchIn(id)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        // Kept for the problem report, so a phone that names these differently can be added.
        if (!face) com.shiva.vyomplus.Health.lockParts(this, names)
        return face
    }

    /** After the assistant, a call or an alarm has had the screen: the lock returns once the phone's own is showing again. */
    private fun returnAfterwards() {
        var clear = 0
        watchSystemLock(every = { 300L }) { _, keypad ->
            val quiet = (getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode == AudioManager.MODE_NORMAL
            clear = if (keypad || !quiet) 0 else clear + 1
            clear >= 6
        }
    }

    /**
     * Looks at the phone's own lock while it is in front, until it is unlocked or the screen goes off. [back] says
     * when to put the Vyom+ lock over it again. Other apps in front are never looked at or covered.
     */
    private fun watchSystemLock(every: () -> Long, back: (KeyguardManager, Boolean) -> Boolean) {
        stopWatching()
        val keyguard = getSystemService(KeyguardManager::class.java)
        val power = getSystemService(android.os.PowerManager::class.java)
        val until = android.os.SystemClock.elapsedRealtime() + 180_000
        watch = object : Runnable {
            override fun run() {
                // Some phones never announce the unlock, so what was tapped is opened from here too.
                if (!keyguard.isKeyguardLocked) { LockOverlay.unlocked(this@VyomPlusA11y); return stopWatching() }
                if (!power.isInteractive || android.os.SystemClock.elapsedRealtime() > until) return stopWatching()
                val root = try { rootInActiveWindow } catch (e: RuntimeException) { null }
                val from = root?.packageName?.toString().orEmpty()
                if (root != null && (from == "com.android.systemui" || from.contains("keyguard"))) {
                    if (back(keyguard, keypadShowing(root))) {
                        // Asked once more at the last moment: never put a lock over a phone that has just opened.
                        if (keyguard.isKeyguardLocked && (!keyguard.isDeviceSecure || keyguard.isDeviceLocked)) { stopWatching(); showLock(); dropIfOpened(); return }
                    }
                }
                handler.postDelayed(this, every())
            }
        }.also { handler.postDelayed(it, 40) }
    }

    /** If the phone turns out to have unlocked after all, the lock that came back is taken away again. */
    private fun dropIfOpened() {
        for (after in longArrayOf(250, 700, 1400, 2500, 4000)) handler.postDelayed({
            val keyguard = getSystemService(KeyguardManager::class.java)
            if (lock != null && keyguard.isDeviceSecure && !keyguard.isKeyguardLocked) hideLock()
        }, after)
    }

    /** Gemini or whichever assistant the phone uses. */
    private fun isAssistant(pkg: String): Boolean =
        pkg == "com.google.android.googlequicksearchbox" || pkg == "com.google.android.apps.bard" ||
            listOf("assistant", "voice_interaction_service").any { key ->
                android.provider.Settings.Secure.getString(contentResolver, key)?.substringBefore('/') == pkg
            }

    /** A number pad, pattern grid or password box that is visible right now. */
    private fun keypadShowing(root: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>().apply { add(root) }
        val digits = HashSet<Char>()
        var looked = 0
        while (queue.isNotEmpty() && looked++ < 600) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val id = node.viewIdResourceName.orEmpty().substringAfter('/').lowercase()
                if (node.isPassword || id.contains("lockpattern") || id.contains("pinentry") || id.contains("passwordentry")) return true
                // Keys are labelled "1", or "2, ABC" and the like.
                for (label in listOf(node.text, node.contentDescription)) {
                    val text = label?.toString()?.trim().orEmpty()
                    if (text.isNotEmpty() && text[0].isDigit() && (text.length == 1 || !text[1].isLetterOrDigit() && text[1] != ':' && text[1] != '%')) digits.add(text[0])
                }
                if (digits.size >= 8) return true
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return false
    }

    /** Puts the lock screen back when the phone's PIN question was closed without unlocking. */
    fun relock() { if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) showLock() }

    private fun alwaysOn() = try {
        android.provider.Settings.Secure.getInt(contentResolver, "doze_always_on", 0) == 1 ||
            android.provider.Settings.System.getInt(contentResolver, "aod_mode", 0) == 1
    } catch (e: Exception) { false }

    private fun showLock() {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // Never over a phone or video call.
        if (lock == null && LockStore.enabled(this) && audio.mode == AudioManager.MODE_NORMAL) {
            lock = LockOverlay(this) { hideLock() }.takeIf { it.show() }
        }
    }

    /** Brings the orb back after a lock, even where the phone skips the unlock broadcast. */
    private fun restoreOrb() {
        syncPull()
        restoreTide()
        if (!LP.orb || lock != null || getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        guarded("orb") {
            val current = orb ?: Orb(this).also { orb = it }
            if (!current.shown) current.show()
        }
    }

    private inline fun guarded(where: String, work: () -> Unit) {
        try { work() } catch (e: Exception) { com.shiva.vyomplus.Health.note(this, where, e) }
    }

    /** Shows, hides or redraws the floating orb to match the settings. */
    fun syncOrb() {
        guarded("orb") {
            orb?.hide()
            orb = if (LP.orb) Orb(this).also { it.show() } else null
        }
    }

    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = guarded("screen") {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    VaniCursor.stop()
                    offAt = android.os.SystemClock.elapsedRealtime()
                    stopWatching()
                    orb?.hide()
                    tide?.hide()
                    pull?.hide()
                    // Drawn afresh every time, so a screen left over from before can never show an old design.
                    lock?.hide(); lock = null
                    // Adding a window now lights the screen again on some phones, so it is drawn when the screen next comes on.
                    waiting = true
                    handler.removeCallbacks(drawDark)
                    handler.removeCallbacks(buildSpare)
                    val made = spare
                    spare = null
                    if (made != null && getSystemService(AudioManager::class.java).mode == AudioManager.MODE_NORMAL && LockStore.enabled(context)) {
                        if (made.reveal()) { lock = made; shade(false); return }
                        made.hide()
                    } else made?.hide()
                    if (LockStore.enabled(context) && LockStore.option(context, "instant", 1) == 1 &&
                        getSystemService(AudioManager::class.java).mode == AudioManager.MODE_NORMAL
                    ) { readyCover(); shade(true) } else dropCover()
                    // The processor sleeps with the screen and timers stop with it, so it is held awake until the lock is drawn.
                    if (LockStore.option(context, "instant", 1) == 1 && !alwaysOn()) { stayAwake(); handler.postDelayed(drawDark, 900) }
                }
                Intent.ACTION_SCREEN_ON -> {
                    handler.removeCallbacks(drawDark)
                    sleepAgain.run()
                    // The dark sheet stays only until the Vyom+ lock has had time to paint itself.
                    handler.removeCallbacks(uncoverScreen)
                    handler.postDelayed(uncoverScreen, 900)
                    // In case the screen-off signal was missed.
                    val guard = getSystemService(KeyguardManager::class.java)
                    // Dark only for a moment, so the phone never locked: the lock put up at screen-off comes down again.
                    if (lock != null && waiting && !guard.isKeyguardLocked &&
                        (guard.isDeviceSecure || android.os.SystemClock.elapsedRealtime() - offAt <= 5000)
                    ) hideLock()
                    // A screen that went dark for a moment has not locked the phone, so Vyom+ does not lock it either.
                    val own = !guard.isDeviceSecure && waiting && android.os.SystemClock.elapsedRealtime() - offAt > 5000
                    if (lock == null && (guard.isKeyguardLocked || own)) showLock()
                    waiting = false
                    restoreOrb()
                }
                Intent.ACTION_USER_PRESENT -> {
                    shade(false)
                    waiting = false
                    stopWatching()
                    LockOverlay.unlocked(context)
                    // A phone with no lock of its own also reports this; it must not skip the Vyom+ passcode.
                    if (!LockStore.askPin(context) || getSystemService(KeyguardManager::class.java).isDeviceSecure) hideLock()
                    restoreOrb()
                }
            }
        }
    }

    private fun release() {
        handler.removeCallbacks(buildSpare)
        dropSpare()
        pull?.drop()
        dropCover()
        stopWatching()
        lock?.hide()
        lock = null
        orb?.hide()
        orb = null
        tide?.hide()
        tide = null
        pull?.hide()
        pull = null
        if (listening) { unregisterReceiver(screenEvents); listening = false }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = guarded("event") { handle(event) }

    private var catcher: android.view.View? = null
    private var restored = 0L
    private var offAt = 0L
    /**
     * Anything added after the screen goes dark is often not painted until it is lit again, and the phone's own lock
     * is seen in that gap. So a plain dark sheet is painted beforehand, kept invisible, and only turned up at
     * screen-off. The Vyom+ lock is drawn above it; it is turned down again as soon as the screen is on.
     */
    private var cover: android.view.View? = null
    private val uncoverScreen = Runnable { shade(false) }

    private fun readyCover() {
        if (cover != null || !LockStore.enabled(this) || LockStore.option(this, "instant", 1) != 1) return
        val view = android.view.View(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val params = android.view.WindowManager.LayoutParams(
            android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.MATCH_PARENT,
            android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply { alpha = 0f }
        if (android.os.Build.VERSION.SDK_INT >= 28) params.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (android.os.Build.VERSION.SDK_INT >= 30) params.fitInsetsTypes = 0
        try { (getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).addView(view, params); cover = view } catch (e: Exception) {}
    }

    private fun shade(on: Boolean) {
        handler.removeCallbacks(uncoverScreen)
        val view = cover ?: return
        val params = view.layoutParams as android.view.WindowManager.LayoutParams
        val wanted = if (on) 1f else 0f
        if (params.alpha == wanted) return
        params.alpha = wanted
        try { (getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).updateViewLayout(view, params) } catch (e: Exception) {}
    }

    private fun dropCover() {
        handler.removeCallbacks(uncoverScreen)
        cover?.let { try { (getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).removeView(it) } catch (e: Exception) {} }
        cover = null
    }

    private var awakeHold: android.os.PowerManager.WakeLock? = null
    private fun stayAwake() {
        try {
            val hold = awakeHold ?: getSystemService(android.os.PowerManager::class.java)
                .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "vyomplus:lock").apply { setReferenceCounted(false) }.also { awakeHold = it }
            hold.acquire(40_000)
        } catch (e: RuntimeException) {}
    }
    private val sleepAgain = Runnable { try { awakeHold?.takeIf { it.isHeld }?.release() } catch (e: RuntimeException) {} }

    /** Draws the lock while the screen is dark; a phone that locks a little later is looked at again until it has. */
    private val drawDark: Runnable = object : Runnable {
        override fun run() {
            if (getSystemService(android.os.PowerManager::class.java).isInteractive) { sleepAgain.run(); return }
            val guard = getSystemService(KeyguardManager::class.java)
            val gone = android.os.SystemClock.elapsedRealtime() - offAt
            if (guard.isKeyguardLocked || (!guard.isDeviceSecure && gone > 5000)) {
                showLock()
                // A moment for it to be laid out before the processor rests.
                handler.postDelayed(sleepAgain, 2500)
            } else if (gone < 35_000) handler.postDelayed(this, 500) else sleepAgain.run()
        }
    }
    private val guardLater = Runnable { pull?.guardShade() }

    private fun catchCopy() {
        if (catcher != null || !LP.autoClips || lock != null) return
        val windows = getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val view = android.view.View(this)
        fun drop() { if (catcher === view) { catcher = null; try { windows.removeView(view) } catch (e: Exception) {} } }
        view.viewTreeObserver.addOnWindowFocusChangeListener { if (it) handler.post { Clips.grab(this); drop() } }
        val spot = android.view.WindowManager.LayoutParams(1, 1, android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM, android.graphics.PixelFormat.TRANSLUCENT)
        guarded("clipboard") { windows.addView(view, spot); catcher = view }
        handler.postDelayed({ drop() }, 700)
    }

    private fun handle(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // Only the label of the thing pressed is looked at, to know that it was a copy.
            val label = "${event.contentDescription ?: ""} ${event.text.joinToString(" ")}".trim()
            if (label.length < 30 && COPY.containsMatchIn(label)) handler.postDelayed({ catchCopy() }, 250)
            return
        }
        val now = android.os.SystemClock.uptimeMillis()
        if (now - restored > 1200) { restored = now; restoreOrb() }
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED || event?.packageName?.toString() == "com.android.systemui") {
            pull?.guardShade()
            handler.removeCallbacks(guardLater); handler.postDelayed(guardLater, 250)
        }
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        // A call or alarm screen must never be left underneath the lock screen.
        val from = event?.packageName?.toString() ?: return
        // Quick settings and notifications stay shut while our lock screen is up.
        if (lock?.leaving == false && from == "com.android.systemui" && android.os.Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        // The assistant (power button held) and calls or alarms get the screen; the lock comes back after them.
        if (lock != null && lock?.leaving == false && from != packageName && getSystemService(android.os.PowerManager::class.java).isInteractive &&
            (URGENT.containsMatchIn(from) || isAssistant(from)) &&
            // Only when that app really is on screen: background notices from it must not take the lock screen away.
            (try { rootInActiveWindow?.packageName?.toString() } catch (e: RuntimeException) { null }) == from
        ) { hideLock(); returnAfterwards() }
    }
    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        VaniCursor.stop()
        release()
        instance = null
        enabled.value = false
        stopService(Intent(this, com.shiva.vyomplus.KeepAlive::class.java))
        return super.onUnbind(intent)
    }

    companion object {
        private val COPY = Regex("^(copy|कॉपी)", RegexOption.IGNORE_CASE)
        private const val KEYPAD_GONE = 3500L
        private val LOCK_FACE = Regex("keyguard_clock|lockscreen_clock|keyguard_status|keyguard_bottom_area")
        private val URGENT = Regex("dialer|incallui|telecom|deskclock|alarm|\\.clock")
        @Volatile var instance: VyomPlusA11y? = null
        val enabled = MutableStateFlow(false)
        fun act(action: Int): Boolean = instance?.performGlobalAction(action) ?: false
    }
}

class LockNote(
    val key: String, val pkg: String, val app: String, val title: String, val text: String, val open: PendingIntent?, val private: Boolean,
    val ongoing: Boolean = false, val buttons: List<NoteButton> = emptyList(), val progress: Float? = null,
    /** Important enough for Android to pop it up. */
    val loud: Boolean = false, val canReply: Boolean = false, val call: IncomingCall? = null,
    /** The sender's picture, when the notification carries one. */
    val face: android.graphics.drawable.Drawable? = null,
)

/** The two buttons of a ringing call, taken from its own notification. */
class IncomingCall(val answer: PendingIntent, val decline: PendingIntent)

@Suppress("DEPRECATION")
private fun incomingCall(n: Notification): IncomingCall? {
    // Some apps do not mark a call as one; "Answer" beside "Decline" says it just as clearly.
    val titles = n.actions.orEmpty().map { it.title?.toString()?.trim()?.lowercase().orEmpty() }
    if (n.category != Notification.CATEGORY_CALL && !("answer" in titles && "decline" in titles)) return null
    // 2 and 3 are Android's "ongoing" and "screening" call styles: already answered.
    if (n.extras.getInt("android.callType") >= 2) return null
    fun action(words: String) = n.actions.orEmpty().firstOrNull { Regex(words, RegexOption.IGNORE_CASE).containsMatchIn(it.title ?: "") }?.actionIntent
    val answer = n.extras.getParcelable<PendingIntent>("android.answerIntent") ?: action("answer|accept|जवाब|उठा") ?: return null
    val decline = n.extras.getParcelable<PendingIntent>("android.declineIntent") ?: action("declin|reject|dismiss|अस्वीकार|काट") ?: return null
    return IncomingCall(answer, decline)
}

/** Unread counts for icon badges, and the latest notifications for the lock screen. Nothing is stored or sent anywhere. */
object NotifCounts {
    val counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** Newest first; only used by the lock screen. */
    val notes = MutableStateFlow<List<LockNote>>(emptyList())

    /** Playing on this phone or on a TV, from the notifications that control it. */
    val media = MutableStateFlow<List<LockMedia>>(emptyList())

    /** An ongoing notification is shown when there is something to see or press, not for mere background work. */
    private fun worthShowing(n: Notification) = !n.actions.isNullOrEmpty() ||
        n.extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0 || n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) ||
        n.category == Notification.CATEGORY_NAVIGATION || n.category == Notification.CATEGORY_CALL

    private fun loud(ctx: Context, key: String): Boolean {
        val ranking = NotificationListenerService.Ranking()
        return (ctx as? NotificationListenerService)?.currentRanking?.getRanking(key, ranking) == true &&
            ranking.importance >= android.app.NotificationManager.IMPORTANCE_HIGH
    }

    private fun read(ctx: Context, active: Array<StatusBarNotification>?): List<LockNote> =
        active.orEmpty().filter {
            (!it.isOngoing || worthShowing(it.notification)) && !isMedia(it.notification) && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
                it.notification.visibility != Notification.VISIBILITY_SECRET
        }.sortedByDescending { it.postTime }.take(20).map {
            val n = it.notification
            LockNote(
                it.key, it.packageName,
                try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(it.packageName, 0)).toString() } catch (e: Exception) { it.packageName },
                n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
                n.contentIntent, false, it.isOngoing, noteButtons(ctx, n, 3),
                n.extras.getInt(Notification.EXTRA_PROGRESS_MAX).takeIf { max -> max > 0 }
                    ?.let { max -> (n.extras.getInt(Notification.EXTRA_PROGRESS).toFloat() / max).coerceIn(0f, 1f) },
                loud(ctx, it.key), n.actions.orEmpty().any { a -> !a.remoteInputs.isNullOrEmpty() }, incomingCall(n),
                try { n.getLargeIcon()?.loadDrawable(ctx) } catch (e: Exception) { null },
            )
        }

    internal fun publishNotes(ctx: Context, active: Array<StatusBarNotification>?) {
        notes.value = try { read(ctx, active) } catch (e: RuntimeException) { return }
        media.value = try { readMedia(ctx, active) } catch (e: RuntimeException) { emptyList() }
    }

    internal fun aggregate(active: Array<StatusBarNotification>?): Map<String, Int> {
        val result = HashMap<String, Int>()
        active.orEmpty().forEach { sbn ->
            val pkg = sbn.packageName
            if (pkg.isNullOrBlank() || sbn.isOngoing) return@forEach
            result[pkg] = (result[pkg] ?: 0) + 1
        }
        return result
    }

    internal fun publish(active: Array<StatusBarNotification>?) {
        val next = try {
            aggregate(active)
        } catch (_: RuntimeException) {
            // Android can invalidate the active-notification snapshot while the listener is reconnecting.
            return
        }
        if (counts.value != next) counts.value = next
    }
}

/**
 * Optional notification listener for app-icon dots.
 *
 * The previous implementation queried activeNotifications synchronously from each binder callback.
 * On some Android/OEM builds that snapshot can be unavailable while the listener is connecting or
 * being torn down. Coalesce callbacks onto the main looper, guard the platform snapshot, and publish
 * only changed counts so badge recomposition remains small and predictable.
 */
class NotifListener : NotificationListenerService() {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var destroyed = false

    private val refreshTask = Runnable {
        if (destroyed) return@Runnable
        val snapshot = try {
            activeNotifications
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        NotifCounts.publish(snapshot)
        NotifCounts.publishNotes(this, snapshot)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        scheduleRefresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        scheduleRefresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        scheduleRefresh()
    }

    override fun onListenerDisconnected() {
        mainHandler.removeCallbacks(refreshTask)
        NotifCounts.counts.value = emptyMap()
        NotifCounts.notes.value = emptyList()
        NotifCounts.media.value = emptyList()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        destroyed = true
        if (instance === this) instance = null
        mainHandler.removeCallbacks(refreshTask)
        NotifCounts.counts.value = emptyMap()
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: NotifListener? = null

        fun reconnect(context: Context) {
            try {
                instance?.scheduleRefresh()
                    ?: NotificationListenerService.requestRebind(android.content.ComponentName(context, NotifListener::class.java))
            } catch (e: RuntimeException) {}
        }

        /** Swiped away on the lock screen: gone from the phone's list too. */
        /** Sends an answer through the message's own Reply action, without opening the app. */
        fun reply(key: String, text: String): Boolean {
            val listener = instance ?: return false
            return try {
                val n = listener.getActiveNotifications(arrayOf(key))?.firstOrNull()?.notification ?: return false
                val action = n.actions.orEmpty().firstOrNull { a -> a.remoteInputs.orEmpty().any { it.allowFreeFormInput } } ?: return false
                val results = android.os.Bundle()
                action.remoteInputs.forEach { results.putCharSequence(it.resultKey, text) }
                val intent = Intent()
                android.app.RemoteInput.addResultsToIntent(action.remoteInputs, intent, results)
                action.actionIntent.send(listener, 0, intent)
                true
            } catch (e: Exception) { false }
        }

        private var rang = 0L

        /**
         * A message whose own sound has been switched off in Android is rung by Vyom+ instead, so that it can be
         * heard while only the notch card is seen. Silent mode, vibrate and Do Not Disturb are obeyed.
         */
        fun ring(key: String) {
            val listener = instance ?: return
            try {
                val ranking = Ranking()
                if (!listener.currentRanking.getRanking(key, ranking)) return
                // Android has already sounded it.
                val silent = ranking.importance < android.app.NotificationManager.IMPORTANCE_DEFAULT ||
                    (ranking.importance == android.app.NotificationManager.IMPORTANCE_DEFAULT && ranking.channel?.sound == null)
                if (!silent) return
                val n = listener.getActiveNotifications(arrayOf(key))?.firstOrNull()?.notification ?: return
                // Only messages, not every quiet notice the phone posts.
                val message = n.category == Notification.CATEGORY_MESSAGE || n.category == Notification.CATEGORY_EMAIL ||
                    n.actions.orEmpty().any { a -> !a.remoteInputs.isNullOrEmpty() }
                if (!message) return
                if (listener.currentInterruptionFilter != NotificationListenerService.INTERRUPTION_FILTER_ALL && !ranking.matchesInterruptionFilter()) return
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - rang < 1500) return
                rang = now
                val audio = listener.getSystemService(android.media.AudioManager::class.java)
                if (audio.mode != android.media.AudioManager.MODE_NORMAL) return
                when (audio.ringerMode) {
                    android.media.AudioManager.RINGER_MODE_NORMAL -> {
                        val tone = android.media.RingtoneManager.getRingtone(listener, android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)) ?: return
                        tone.audioAttributes = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                        tone.play()
                    }
                    android.media.AudioManager.RINGER_MODE_VIBRATE -> orbBuzz(listener, 3)
                }
            } catch (e: Exception) { com.shiva.vyomplus.Health.note(listener, "ring", e) }
        }

        fun dismiss(key: String) {
            NotifCounts.notes.value = NotifCounts.notes.value.filter { it.key != key }
            val listener = instance ?: return
            try {
                gone.add(key)
                val all = listener.activeNotifications.orEmpty()
                val mine = all.firstOrNull { it.key == key }
                listener.cancelNotification(key)
                // A group leaves a summary behind, and its icon stays in the status bar until that goes too.
                if (mine != null) {
                    val group = all.filter { it.groupKey == mine.groupKey && it.key !in gone }
                    if (group.isNotEmpty() && group.all { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 }) group.forEach { listener.cancelNotification(it.key) }
                }
                if (gone.size > 200) gone.clear()
            } catch (e: RuntimeException) {}
        }
        private val gone = HashSet<String>()
    }

    private fun scheduleRefresh() {
        if (destroyed) return
        mainHandler.removeCallbacks(refreshTask)
        mainHandler.postDelayed(refreshTask, 80L)
    }
}
