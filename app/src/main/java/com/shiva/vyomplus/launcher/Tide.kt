package com.shiva.vyomplus.launcher

/*
 * Tide: the waterdrop notch treated as a drop. Music shows as a small pill around it; news, notifications
 * and calls drop out of it as a card; a touch just below the camera pours it into a panel that
 * hangs from the top edge. Drawn by the accessibility service. Nothing is stored or sent.
 */

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.Network
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.sin

class Tide(private val service: AccessibilityService) {
    private val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = service.resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    private val torch = Torch(service)
    private var rim: RimView? = null
    private var touch: View? = null
    private var sheet: SheetView? = null
    private var scope = MainScope()

    /** The camera cutout, in screen pixels. */
    private var notch = RectF()

    private var level = 0
    private var charging = false
    private var music: MediaController? = null
    private var playingNow = false
    private var cover: android.graphics.Bitmap? = null
    private var players: List<MediaController> = emptyList()
    private var timerEnd = 0L
    private var timerLength = 0L
    private var timerAwake: PowerManager.WakeLock? = null

    private class News(
        val title: String, val text: String, val icon: Drawable?, val open: PendingIntent?,
        val app: String = "", val key: String = "", val big: Boolean = false, val reply: Boolean = false,
        val actions: List<NoteButton> = emptyList(), val call: IncomingCall? = null,
        val face: Drawable? = null,
    )
    private var card: CardView? = null
    private val answered = HashSet<String>()
    private val seenNotes = HashSet<String>()

    val shown get() = rim != null

    private fun dp(v: Float) = v * density

    private fun findNotch() {
        val screen = service.resources.displayMetrics
        val bar = service.resources.getIdentifier("status_bar_height", "dimen", "android")
            .let { if (it > 0) service.resources.getDimensionPixelSize(it) else dp(28f).toInt() }
        var found: android.graphics.Rect? = null
        if (Build.VERSION.SDK_INT >= 30) found = windows.currentWindowMetrics.windowInsets.displayCutout?.boundingRectTop
        else if (Build.VERSION.SDK_INT >= 29) @Suppress("DEPRECATION") { found = windows.defaultDisplay.cutout?.boundingRectTop }
        val r = found
        // A phone that reports no cutout gets the usual place of a waterdrop: the middle of the status bar.
        notch = if (r != null && r.width() > 0) RectF(r) else RectF(screen.widthPixels / 2f - dp(18f), 0f, screen.widthPixels / 2f + dp(18f), bar.toFloat())
    }

    private fun params(w: Int, h: Int, touchable: Boolean) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode =
            if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    fun show() {
        hide()
        // Sideways, the notch is at the side and the screen belongs to the video or game.
        if (service.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return
        findNotch()
        torch.start()
        scope = MainScope()
        val view = RimView(service)
        windows.addView(view, params(WindowManager.LayoutParams.MATCH_PARENT, (notch.bottom + dp(96f)).toInt(), false))
        rim = view
        val pad = TouchView(service)
        val w = (notch.width() + dp(28f)).toInt()
        windows.addView(pad, params(w, dp(18f).toInt(), true).apply { x = (notch.centerX() - w / 2f).toInt(); y = notch.bottom.toInt() })
        touch = pad
        watch()
        refresh()
    }

    fun hide() {
        main.removeCallbacksAndMessages(null)
        close(false)
        dropCard()
        scope.cancel()
        unwatch()
        listOf(rim, touch).forEach { v -> v?.let { try { windows.removeView(it) } catch (e: Exception) {} } }
        rim = null
        touch = null
        torch.stop()
    }

    // ---- what is going on

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale
            val now = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            if (now && !charging) say("Charging", "$level%", null, null)
            charging = now
            rim?.invalidate()
        }
    }
    private var watching = false
    private var audioReady = false
    private val audio = object : AudioDeviceCallback() {
        private fun ears(d: AudioDeviceInfo) = d.isSink && (d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET)
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            // The first call lists what was already connected; that is not news.
            if (audioReady) added.firstOrNull(::ears)?.let { say("Sound connected", it.productName.toString(), null, null) }
            audioReady = true
        }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            removed.firstOrNull(::ears)?.let { say("Sound disconnected", it.productName.toString(), null, null) }
        }
    }
    private var offline = false
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { main.post { if (offline) { offline = false; say("Back online", "", null, null) } } }
        override fun onLost(n: Network) { main.post { offline = true; say("No internet", "", null, null) } }
    }

    private fun watch() {
        watching = true
        service.registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        audioReady = false
        service.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(audio, main)
        try { service.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network) } catch (e: RuntimeException) {}
        // What is already in the shade is old news.
        NotifCounts.notes.value.forEach { seenNotes.add(it.key + it.text) }
        scope.launch {
            NotifCounts.notes.collect { notes ->
                val visible = notes.filter { it.pkg !in LP.hidden }
                val ringing = visible.firstOrNull { it.call != null && it.key !in answered }
                answered.retainAll(notes.map { it.key }.toSet())
                val fresh = visible.firstOrNull { !it.ongoing && it.call == null && seenNotes.add(it.key + it.text) }
                if (ringing != null && LP.tideNotes) {
                    // The app's own call popup is swiped up too. That only tucks it away; the call keeps ringing.
                    if (card?.news?.key != ringing.key) sweepPopup(listOf(ringing.title).filter { it.length > 1 })
                    if (card?.news?.key != ringing.key) say(News(ringing.title.ifBlank { ringing.app }, "Incoming call", icon(ringing.pkg), ringing.open, ringing.app, ringing.key, big = true, call = ringing.call, face = ringing.face))
                } else {
                    // The call was answered, missed or ended: its card leaves at once.
                    if (card?.news?.call != null) card?.leave()
                    if (fresh != null && LP.tideNotes) {
                        if (LP.tideSound) NotifListener.ring(fresh.key)
                        val secret = fresh.private || fresh.pkg in LP.lockedApps
                        // Android's own popup is swiped up, so that only the card from the notch is seen.
                        sweepPopup(listOf(fresh.title, fresh.text).filter { it.length > 1 })
                        say(News(
                            if (secret) fresh.app else fresh.title.ifBlank { fresh.app }, if (secret) "New notification" else fresh.text,
                            icon(fresh.pkg), fresh.open, fresh.app, fresh.key, big = fresh.loud || fresh.canReply,
                            reply = !secret && fresh.canReply, actions = if (secret) emptyList() else fresh.buttons,
                            face = if (secret) null else fresh.face,
                        ))
                    }
                }
                sheet?.invalidate()
            }
        }
        tick.run()
    }

    private fun unwatch() {
        if (!watching) return
        watching = false
        try { service.unregisterReceiver(battery) } catch (e: Exception) {}
        service.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audio)
        try { service.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network) } catch (e: Exception) {}
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            refresh()
            // Quick while something moves, slow otherwise, so an idle phone is left alone.
            main.postDelayed(this, if (timerEnd != 0L || sheet != null) 250L else 1500L)
        }
    }

    private fun sessions(): List<MediaController> = try {
        service.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(service, NotifListener::class.java))
            .filter { it.packageName !in LP.hidden && it.alive() }
    } catch (e: SecurityException) { emptyList() }

    private fun refresh() {
        val all = sessions()
        // A paused player stays in the open panel so it can be resumed; the rim only shows what is playing.
        players = all.filter { it.metadata != null || it.playbackState?.state == PlaybackState.STATE_PLAYING }
            .sortedByDescending { it.playbackState?.state == PlaybackState.STATE_PLAYING }.take(2)
        // The pill around the camera is for this phone's sound; a TV has its card in the panel.
        music = all.firstOrNull { !onTv(it) && it.playbackState?.state == PlaybackState.STATE_PLAYING }
        playingNow = music?.playbackState?.state == PlaybackState.STATE_PLAYING
        val song = if (playingNow) music?.metadata else null
        cover = song?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: song?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        rim?.invalidate()
        sheet?.invalidate()
    }

    /** Finds the popup by its own words, so nothing else on the screen is ever swiped. */
    private fun sweepPopup(words: List<String>, tries: Int = 0) {
        if (words.isEmpty() || !LP.tideCover || rim == null || !awake() || (VyomPlusA11y.instance?.canSwipe() != true)) return
        main.postDelayed({
            if (!awake()) return@postDelayed
            val at = popup(words)
            if (at == null) { if (tries < 22) sweepPopup(words, tries + 1); return@postDelayed }
            fun passing(on: Boolean) {
                val view = card ?: return
                val p = view.layoutParams as? WindowManager.LayoutParams ?: return
                p.flags = if (on) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                try { windows.updateViewLayout(view, p) } catch (e: Exception) {}
            }
            passing(true)
            // Started below the strips that catch a pull from the top.
            val from = maxOf(at.exactCenterY(), notch.bottom + dp(44f))
            val path = Path().apply { moveTo(at.exactCenterX(), from); lineTo(at.exactCenterX(), dp(2f)) }
            main.postDelayed({
                try {
                    service.dispatchGesture(android.accessibilityservice.GestureDescription.Builder()
                        .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 50)).build(), null, null)
                } catch (e: RuntimeException) {}
                main.postDelayed({ passing(false) }, 220)
            }, 20)
        }, if (tries == 0) 40L else 50L)
    }

    /** Where Android is showing a popup with these words, near the top of the screen. */
    private fun popup(words: List<String>): android.graphics.Rect? {
        val low = service.resources.displayMetrics.heightPixels / 3
        val roots = try { service.windows.mapNotNull { it.root } } catch (e: RuntimeException) { emptyList() }
        for (root in roots) {
            if (root.packageName?.toString() != "com.android.systemui") continue
            for (word in words) {
                val box = android.graphics.Rect()
                root.findAccessibilityNodeInfosByText(word.take(40)).firstOrNull { it.isVisibleToUser }?.getBoundsInScreen(box)
                if (!box.isEmpty && box.centerY() < low) return box
            }
        }
        return null
    }

    private fun icon(pkg: String): Drawable? = try { service.packageManager.getApplicationIcon(pkg) } catch (e: Exception) { null }

    // ---- countdown

    private val ring = Runnable {
        stopTimer()
        orbBuzz(service, 3)
        main.postDelayed({ orbBuzz(service, 3) }, 350)
        say("Time is up", "", null, null)
    }

    private fun startTimer(minutes: Int) {
        stopTimer()
        timerLength = minutes * 60_000L
        timerEnd = SystemClock.elapsedRealtime() + timerLength
        timerAwake = service.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vyomplus:timer").apply { acquire(timerLength + 5000) }
        main.postDelayed(ring, timerLength)
    }

    private fun stopTimer() {
        main.removeCallbacks(ring)
        timerAwake?.let { if (it.isHeld) it.release() }
        timerAwake = null
        timerEnd = 0
    }

    private fun left(): String {
        val s = ((timerEnd - SystemClock.elapsedRealtime()).coerceAtLeast(0) + 999) / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    // ---- news

    private val forget = Runnable { card?.leave() }

    private fun say(title: String, text: String, icon: Drawable?, open: PendingIntent?) = say(News(title, text, icon, open))

    /** The screen is on and unlocked. Otherwise nothing is drawn, buzzed or touched, so a sleeping phone stays asleep. */
    private fun awake() = service.getSystemService(PowerManager::class.java).isInteractive &&
        !service.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked

    private fun say(n: News) {
        if (rim == null || sheet != null || !awake()) return
        // A ringing call is not pushed aside by smaller news.
        if (card?.news?.call != null && n.call == null) return
        main.removeCallbacks(forget)
        val old = card
        if (old != null && old.news.big == n.big && (old.news.call == null) == (n.call == null)) old.change(n)
        else {
            dropCard()
            val view = CardView(service, n)
            try { windows.addView(view, params(WindowManager.LayoutParams.MATCH_PARENT, view.tall.toInt() + dp(12f).toInt(), true)) }
            catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "tide card", e); return }
            card = view
            touch?.visibility = View.GONE
            view.enter()
        }
        // Longer than Android's own popup, so that one is never uncovered. A call stays while it rings.
        if (n.call == null) main.postDelayed(forget, if (n.big) LP.tideStay * 1000L else 3000L)
    }

    private fun dropCard() {
        main.removeCallbacks(forget)
        card?.let { try { windows.removeView(it) } catch (e: Exception) {} }
        card = null
        if (sheet == null) touch?.visibility = View.VISIBLE
    }

    // ---- drawing

    private fun accent(): Int {
        val c = LP.accentColor
        return android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
    }

    /** One clean shape that grows out of the top edge: square above, round below. */
    private fun drop(l: Float, r: Float, h: Float, radius: Float): Path {
        val c = minOf(radius, h / 2, (r - l) / 2)
        return Path().apply { addRoundRect(l, -dp(2f), r, h, floatArrayOf(0f, 0f, 0f, 0f, c, c, c, c), Path.Direction.CW) }
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun Canvas.words(paint: Paint, text: String, x: Float, y: Float, size: Float, color: Int, room: Float, align: Paint.Align = Paint.Align.LEFT, bold: Boolean = false) {
        paint.style = Paint.Style.FILL
        paint.textSize = dp(size)
        paint.color = color
        paint.textAlign = align
        paint.isFakeBoldText = bold
        var t = text.replace('\n', ' ')
        if (paint.measureText(t) > room) {
            val n = paint.breakText(t, true, room - paint.measureText("…"), null)
            t = t.take(n.coerceAtLeast(0)) + "…"
        }
        drawText(t, x, y, paint)
        paint.isFakeBoldText = false
    }

    @SuppressLint("ViewConstructor")
    private inner class RimView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var open = 0f
        private var aim = 0f
        private var art: android.graphics.Bitmap? = null
        private var animator: android.animation.ValueAnimator? = null

        private fun grow(to: Float) {
            if (to == aim) return
            aim = to
            animator?.cancel()
            animator = android.animation.ValueAnimator.ofFloat(open, to).apply {
                duration = 320
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener { open = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onConfigurationChanged(newConfig: Configuration) { main.post { this@Tide.show() } }

        override fun onDraw(canvas: Canvas) {
            val playing = playingNow
            grow(if (playing && card == null && sheet == null) 1f else 0f)
            if (card != null || sheet != null) return
            val side = dp(46f) * open
            if (open > 0f) {
                // A small black pill around the camera: cover art on one side, moving bars on the other.
                val l = notch.left - side
                val r = notch.right + side
                val h = notch.bottom + dp(5f) * open
                paint.style = Paint.Style.FILL
                paint.color = 0xFF000000.toInt()
                canvas.drawPath(drop(l, r, h, dp(18f)), paint)
                cover?.let { art = it }
                if (open > .8f) {
                    val size = minOf(h - dp(10f), dp(24f))
                    val box = RectF(l + dp(12f), h / 2 - size / 2, l + dp(12f) + size, h / 2 + size / 2)
                    val picture = art
                    if (picture != null) {
                        canvas.save()
                        canvas.clipPath(Path().apply { addRoundRect(box, dp(6f), dp(6f), Path.Direction.CW) })
                        canvas.drawBitmap(picture, null, box, paint)
                        canvas.restore()
                    } else { paint.color = accent(); canvas.drawCircle(box.centerX(), box.centerY(), size / 4, paint) }
                    paint.color = accent()
                    val t = SystemClock.elapsedRealtime() / 170.0
                    for (i in 0..3) {
                        val tall = if (playing) dp(4f) + dp(10f) * kotlin.math.abs(sin(t + i * 1.7)).toFloat() else dp(4f)
                        val at = r - dp(30f) + i * dp(5f)
                        canvas.drawRoundRect(at, h / 2 - tall / 2, at + dp(3f), h / 2 + tall / 2, dp(1.5f), dp(1.5f), paint)
                    }
                }
            }
            if (playing && open > .8f) postInvalidateDelayed(130)
            if (timerEnd != 0L) {
                paint.style = Paint.Style.FILL
                paint.color = 0xFF000000.toInt()
                val r = notch.left - side - dp(4f)
                canvas.drawRoundRect(r - dp(52f), notch.centerY() - dp(10f), r, notch.centerY() + dp(10f), dp(10f), dp(10f), paint)
                canvas.words(paint, left(), r - dp(26f), notch.centerY() + dp(4f), 11f, accent(), dp(48f), Paint.Align.CENTER, true)
            }
        }
    }

    /**
     * News, a notification or a ringing call. It drops out of the camera, sits over Android's own popup
     * so only one is seen, and flows back in when it leaves.
     */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class CardView(context: Context, var news: News) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var shownBy = 0f
        private var animator: android.animation.ValueAnimator? = null
        private val buttons = ArrayList<Pair<RectF, () -> Unit>>()
        private var downY = 0f
        private var leaving = false

        /** Tall enough to hide the system popup and its buttons. */
        val tall = if (news.big) (if (LP.tideCover) maxOf(notch.bottom + dp(160f), dp(194f)) else notch.bottom + dp(66f)) else maxOf(notch.bottom + dp(6f), dp(34f))

        private fun run(to: Float, time: Long, curve: android.view.animation.Interpolator, end: () -> Unit = {}) {
            animator?.cancel()
            animator = android.animation.ValueAnimator.ofFloat(shownBy, to).apply {
                duration = time
                interpolator = curve
                addUpdateListener { shownBy = it.animatedValue as Float; invalidate(); if (shownBy == to) main.post(end) }
                start()
            }
        }

        fun enter() = run(1f, 440, android.view.animation.OvershootInterpolator(.8f))

        fun leave() {
            if (leaving) return
            leaving = true
            run(0f, 300, android.view.animation.AccelerateDecelerateInterpolator()) {
                if (card === this) { dropCard(); rim?.invalidate() }
            }
        }

        fun change(next: News) {
            news = next
            if (leaving) { leaving = false; enter() }
            invalidate()
        }

        private fun chip(canvas: Canvas, box: RectF, label: String, fill: Int, ink: Int, action: () -> Unit) {
            paint.style = Paint.Style.FILL
            paint.color = fill
            canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, paint)
            canvas.words(paint, label, box.centerX(), box.centerY() + dp(4.5f), 13f, ink, box.width() - dp(12f), Paint.Align.CENTER, true)
            buttons.add(box to action)
        }

        private fun done(intent: PendingIntent) { send(intent); leave() }

        /** The small line icons of the card. */
        private fun mark(canvas: Canvas, kind: String, x: Float, y: Float, r: Float, ink: Int) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.8f)
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = ink
            fun line(a: Float, b: Float, c: Float, d: Float) = canvas.drawLine(x + a * r, y + b * r, x + c * r, y + d * r, paint)
            when (kind) {
                "close" -> { line(-1f, -1f, 1f, 1f); line(-1f, 1f, 1f, -1f) }
                "check" -> { line(-.9f, 0f, -.25f, .65f); line(-.25f, .65f, .9f, -.6f) }
                "reply" -> { line(-.9f, -.15f, -.3f, -.75f); line(-.9f, -.15f, -.3f, .45f); line(-.9f, -.15f, .3f, -.15f); line(.3f, -.15f, .85f, .2f); line(.85f, .2f, .9f, .75f) }
                "open" -> { line(-.7f, .7f, .7f, -.7f); line(-.1f, -.7f, .7f, -.7f); line(.7f, -.7f, .7f, .1f) }
                else -> {
                    // A handset, turned over to hang up.
                    canvas.save()
                    if (kind == "decline") canvas.rotate(135f, x, y)
                    paint.strokeWidth = dp(2.6f)
                    line(-.7f, -.8f, -.35f, -.3f)
                    canvas.drawPath(Path().apply { moveTo(x - .55f * r, y - .5f * r); quadTo(x - .45f * r, y + .45f * r, x + .5f * r, y + .55f * r) }, paint)
                    line(.3f, .35f, .8f, .7f)
                    canvas.restore()
                }
            }
            paint.style = Paint.Style.FILL
        }

        override fun onDraw(canvas: Canvas) {
            buttons.clear()
            val n = news
            val side = minOf(dp(104f), (width - notch.width()) / 2f - dp(8f))
            val margin = if (n.big) dp(if (LP.tideCover) 3f else 8f) else notch.left - side
            val l = mix(notch.left, margin, shownBy)
            val r = mix(notch.right, if (n.big) width - margin else notch.right + side, shownBy)
            val h = mix(notch.bottom, tall, shownBy)
            val shape = drop(l, r, h, dp(if (n.big) 26f else 18f))
            paint.style = Paint.Style.FILL
            paint.color = 0xFF000000.toInt()
            canvas.drawPath(shape, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1f)
            paint.color = 0x33FFFFFF
            canvas.drawPath(shape, paint)
            if (shownBy < .6f) return
            canvas.save()
            canvas.clipPath(shape)
            if (!n.big) {
                val middle = h / 2
                var x = margin + dp(12f)
                val icon = n.icon
                if (icon != null) { icon.setBounds(x.toInt(), (middle - dp(9f)).toInt(), (x + dp(18f)).toInt(), (middle + dp(9f)).toInt()); icon.draw(canvas); x += dp(24f) }
                else { paint.style = Paint.Style.FILL; paint.color = accent(); canvas.drawCircle(x + dp(3f), middle, dp(3f), paint); x += dp(12f) }
                canvas.words(paint, n.title, x, middle + dp(4f), 11.5f, -1, notch.left - dp(6f) - x, bold = true)
                val from = notch.right + dp(8f)
                canvas.words(paint, n.text, r - dp(12f), middle + dp(4f), 11.5f, 0xB3FFFFFF.toInt(), r - dp(12f) - from, Paint.Align.RIGHT)
            } else {
                val x = margin + dp(14f)
                val end = width - margin - dp(14f)
                // The app's name and the close mark sit beside the camera, so that band is not wasted.
                val line = maxOf(notch.centerY(), dp(14f))
                val icon = n.icon
                if (icon != null) { icon.setBounds(x.toInt(), (line - dp(8f)).toInt(), (x + dp(16f)).toInt(), (line + dp(8f)).toInt()); icon.draw(canvas) }
                canvas.words(paint, n.app, x + dp(22f), line + dp(4f), 11f, 0x99FFFFFF.toInt(), notch.left - dp(8f) - x - dp(22f))
                if (n.call == null) {
                    mark(canvas, "close", end - dp(9f), line, dp(5f), 0x99FFFFFF.toInt())
                    buttons.add(RectF(end - dp(40f), 0f, end + dp(10f), notch.bottom) to { leave() })
                }
                val top = notch.bottom
                // With the tall card, the picture and words grow to fill it and sit in the middle.
                val roomy = LP.tideCover
                val size = dp(if (roomy) 58f else 42f)
                val picture = n.face ?: icon
                val tx = if (picture != null) x + size + dp(12f) else x
                val body = n.text.replace('\n', ' ')
                fun wrapped(letters: Float, wide: Float, most: Int): List<String> {
                    paint.textSize = dp(letters)
                    var rest = body
                    val out = ArrayList<String>()
                    while (rest.isNotEmpty() && out.size < most) {
                        var cutAt = paint.breakText(rest, true, wide, null).coerceAtLeast(1)
                        if (cutAt < rest.length) rest.lastIndexOf(' ', cutAt).let { if (it > 0) cutAt = it }
                        out.add(if (out.size == most - 1) rest else rest.take(cutAt))
                        rest = rest.drop(cutAt).trim()
                    }
                    return out
                }
                val across = end - tx
                val letters = when {
                    !roomy -> 12.5f
                    wrapped(20f, across, 9).size <= 1 -> 20f
                    wrapped(17f, across, 9).size <= 2 -> 17f
                    else -> 14.5f
                }
                val lines = if (roomy) wrapped(letters, across, if (letters > 15f) 2 else 3) else emptyList()
                val step = letters * 1.32f
                val block = maxOf(if (picture != null) size else 0f, dp(26f) + lines.size * dp(step))
                val high = tall - dp(54f) - top
                val from = if (roomy) top + maxOf(dp(2f), (high - block) / 2) else top + dp(10f)
                if (picture != null) {
                    val at = if (roomy) from + (block - size) / 2 else from
                    canvas.save()
                    canvas.clipPath(Path().apply { addCircle(x + size / 2, at + size / 2, size / 2, Path.Direction.CW) })
                    picture.setBounds(x.toInt(), at.toInt(), (x + size).toInt(), (at + size).toInt())
                    picture.draw(canvas)
                    canvas.restore()
                }
                val cover = LP.tideCover
                class Act(val kind: String, val label: String, val fill: Int, val run: () -> Unit)
                val acts = ArrayList<Act>()
                val call = n.call
                if (call != null) {
                    acts.add(Act("decline", "Decline", 0xFFE5484D.toInt()) { answered.add(n.key); done(call.decline) })
                    acts.add(Act("answer", "Answer", 0xFF30A46C.toInt()) { answered.add(n.key); done(call.answer) })
                } else {
                    if (n.reply) acts.add(Act("reply", "Reply", 0x2EFFFFFF) { leave(); ReplyBox.show(service, n.key, n.title, n.text) })
                    else n.open?.let { open -> acts.add(Act("open", "Open", 0x2EFFFFFF) { done(open) }) }
                    n.actions.firstOrNull { Regex("read|seen|done|पढ़", RegexOption.IGNORE_CASE).containsMatchIn(it.label) }
                        ?.let { a -> acts.add(Act("check", "Read", 0x2EFFFFFF) { done(a.intent) }) }
                }
                var room = end - tx
                if (cover) {
                    // Big enough to hide Android's own popup, so the room goes to the message and wide buttons.
                    val wide = (end - x - dp(8f) * (acts.size - 1).coerceAtLeast(0)) / acts.size.coerceAtLeast(1)
                    val y = tall - dp(54f)
                    acts.forEachIndexed { i, a ->
                        val box = RectF(x + i * (wide + dp(8f)), y, x + i * (wide + dp(8f)) + wide, y + dp(42f))
                        paint.style = Paint.Style.FILL
                        paint.color = a.fill
                        canvas.drawRoundRect(box, dp(21f), dp(21f), paint)
                        paint.textSize = dp(13f)
                        val half = (paint.measureText(a.label) + dp(24f)) / 2
                        mark(canvas, a.kind, box.centerX() - half + dp(8f), box.centerY(), dp(7f), -1)
                        canvas.words(paint, a.label, box.centerX() - half + dp(24f), box.centerY() + dp(4.5f), 13f, -1, wide, bold = true)
                        buttons.add(box to a.run)
                    }
                } else {
                    var at = end - dp(18f)
                    val cy = top + dp(31f)
                    // Right to left, so the main button sits at the far right.
                    acts.forEach { a ->
                        val to = a.run
                        paint.style = Paint.Style.FILL
                        paint.color = a.fill
                        canvas.drawCircle(at, cy, dp(18f), paint)
                        mark(canvas, a.kind, at, cy, dp(8f), -1)
                        buttons.add(RectF(at - dp(21f), cy - dp(24f), at + dp(21f), cy + dp(24f)) to to)
                        at -= dp(44f)
                    }
                    room = at + dp(14f) - tx
                }
                if (roomy) {
                    val words = from + (block - dp(26f) - lines.size * dp(step)) / 2
                    canvas.words(paint, n.title, tx, words + dp(19f), 19f, -1, room, bold = true)
                    lines.forEachIndexed { i, line -> canvas.words(paint, line, tx, words + dp(26f) + dp(step) * i + dp(letters), letters, 0xD9FFFFFF.toInt(), room) }
                } else {
                    canvas.words(paint, n.title, tx, top + dp(24f), 14f, -1, room, bold = true)
                    wrapped(12.5f, room, 2).forEachIndexed { i, line -> canvas.words(paint, line, tx, top + dp(42f) + dp(15f) * i, 12.5f, 0xD9FFFFFF.toInt(), room) }
                }
            }
            canvas.restore()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> downY = event.y
                MotionEvent.ACTION_UP -> {
                    val hit = buttons.firstOrNull { it.first.contains(event.x, event.y) }
                    when {
                        downY - event.y > dp(28f) && news.call == null -> leave()
                        hit != null -> { orbBuzz(service, 1); hit.second() }
                        news.open != null -> done(news.open!!)
                        else -> leave()
                    }
                }
            }
            return true
        }
    }

    /** A small place just below the camera, never under it: touch or pull it to open. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class TouchView(context: Context) : View(context) {
        init { contentDescription = "Open Tide" }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP) open()
            return true
        }
    }

    private fun send(intent: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= 34) intent.send(android.app.ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle())
            else intent.send()
        } catch (e: PendingIntent.CanceledException) {}
    }

    /** A tap on the notch itself, passed on by the strip that covers the status bar. */
    fun openPanel() { if (rim != null) open() }

    private fun open() {
        if (sheet != null) return
        orbBuzz(service, 1)
        dropCard()
        val view = SheetView(service)
        try { windows.addView(view, params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, true)) }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "tide", e); return }
        sheet = view
        touch?.visibility = View.GONE
        rim?.invalidate()
        refresh()
        view.pour(true)
    }

    private fun close(animated: Boolean = true) {
        val view = sheet ?: return
        if (animated) { view.pour(false); return }
        try { windows.removeView(view) } catch (e: Exception) {}
        sheet = null
        touch?.visibility = View.VISIBLE
        rim?.invalidate()
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class SheetView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var poured = 0f
        private var animator: android.animation.ValueAnimator? = null
        private val buttons = ArrayList<Pair<RectF, () -> Unit>>()
        private var bottom = 0f
        private var downY = 0f

        fun pour(on: Boolean) {
            animator?.cancel()
            animator = android.animation.ValueAnimator.ofFloat(poured, if (on) 1f else 0f).apply {
                duration = if (on) 380L else 240L
                interpolator = DecelerateInterpolator(1.8f)
                addUpdateListener {
                    poured = it.animatedValue as Float
                    invalidate()
                    if (!on && poured == 0f) main.post { this@Tide.close(false) }
                }
                start()
            }
        }

        private fun notes() = NotifCounts.notes.value.filter { it.pkg !in LP.hidden && !it.ongoing }.take(5)
        private fun running() = NotifCounts.notes.value.filter { it.pkg !in LP.hidden && it.ongoing }.take(2)

        private fun chip(canvas: Canvas, box: RectF, label: String, on: Boolean, action: () -> Unit) {
            paint.style = Paint.Style.FILL
            paint.color = if (on) accent() else 0x1FFFFFFF
            canvas.drawRoundRect(box, dp(14f), dp(14f), paint)
            canvas.words(paint, label, box.centerX(), box.centerY() + dp(4.5f), 13f, if (on) 0xFF0B0B0D.toInt() else -1, box.width() - dp(8f), Paint.Align.CENTER, true)
            buttons.add(box to action)
        }

        private var fit = 9f
        private fun transport(canvas: Canvas, x: Float, y: Float, kind: Int, action: () -> Unit) {
            paint.style = Paint.Style.FILL
            paint.color = if (kind == 1 || kind == 2) -1 else 0x1FFFFFFF
            val grow = minOf(LP.mediaSize / 100f, fit)
            canvas.drawCircle(x, y, dp(20f) * grow, paint)
            canvas.save()
            canvas.scale(grow, grow, x, y)
            paint.color = if (kind == 1 || kind == 2) 0xFF0B0B0D.toInt() else -1
            fun triangle(from: Float, to: Float) = canvas.drawPath(Path().apply { moveTo(x + dp(from), y - dp(7f)); lineTo(x + dp(to), y); lineTo(x + dp(from), y + dp(7f)); close() }, paint)
            fun bar(at: Float) = canvas.drawRect(x + dp(at), y - dp(7f), x + dp(at) + dp(3.5f), y + dp(7f), paint)
            when (kind) {
                0 -> { bar(-8f); triangle(7f, -4f) }
                1 -> triangle(-5f, 8f)
                2 -> { bar(-6f); bar(2.5f) }
                3 -> { triangle(-7f, 4f); bar(4.5f) }
                else -> canvas.words(paint, if (kind == 4) "−10" else "+10", x, y + dp(4.5f), 12f, -1, dp(36f), Paint.Align.CENTER, true)
            }
            canvas.restore()
            buttons.add(RectF(x - dp(22f) * grow, y - dp(24f) * grow, x + dp(22f) * grow, y + dp(24f) * grow) to action)
        }

        override fun onDraw(canvas: Canvas) {
            buttons.clear()
            canvas.drawColor(((0x8C * poured).toInt() shl 24))
            val full = minOf(width - dp(44f), dp(370f))
            val cx = notch.centerX().coerceIn(full / 2 + dp(20f), width - full / 2 - dp(20f))
            val x = cx - full / 2 + dp(18f)
            val wide = full - dp(36f)
            val shownPlayers = players
            val playerHeight = dp(70f) + dp(52f) * LP.mediaSize / 100f
            val extra = running()
            val list = notes()
            val height = notch.bottom + dp(14f) + shownPlayers.size * playerHeight + (if (timerEnd != 0L) dp(48f) else 0f) + dp(52f) + dp(38f) +
                extra.size * dp(44f) + maxOf(list.size * dp(50f), if (extra.isEmpty()) dp(40f) else 0f) + dp(10f)
            bottom = height
            val w = notch.width() + (full - notch.width()) * poured
            val h = notch.bottom + (height - notch.bottom) * poured
            paint.style = Paint.Style.FILL
            paint.color = 0xFA070708.toInt()
            val middle = notch.centerX() + (cx - notch.centerX()) * poured
            val panel = drop(middle - w / 2, middle + w / 2, h, dp(30f))
            canvas.drawPath(panel, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1f)
            paint.color = 0x40FFFFFF
            canvas.drawPath(panel, paint)
            paint.style = Paint.Style.FILL
            if (poured < .85f) return
            // Time and charge sit either side of the camera.
            val time = java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", java.util.Locale.getDefault()).format(java.util.Date())
            canvas.words(paint, time, x, notch.centerY() + dp(5f), 14f, -1, dp(70f), bold = true)
            canvas.words(paint, (if (charging) "⚡ " else "") + "$level%", x + wide, notch.centerY() + dp(5f), 14f, if (charging) 0xFF4ADE80.toInt() else -1, dp(80f), Paint.Align.RIGHT, true)
            var y = notch.bottom + dp(14f)
            shownPlayers.forEach { c ->
                val data = c.metadata
                val art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: data?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                var tx = x
                if (art != null) {
                    val high = dp(52f)
                    val long = (high * art.width / art.height.coerceAtLeast(1)).coerceIn(high * .75f, high * 1.78f)
                    canvas.drawBitmap(art, null, RectF(x, y, x + long, y + high), paint)
                    tx += long + dp(12f)
                }
                val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: data?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "Playing"
                val who = data?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: data?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()
                canvas.words(paint, title, tx, y + dp(21f), 15f, -1, x + wide - tx, bold = true)
                canvas.words(paint, if (onTv(c)) "On TV" + (if (who.isBlank()) "" else " · $who") else who, tx, y + dp(42f), 12f, if (onTv(c)) accent() else 0x99FFFFFF.toInt(), x + wide - tx)
                val state = c.playbackState
                val playing = state?.state == PlaybackState.STATE_PLAYING
                fun jump(by: Long) {
                    val can = state?.actions ?: 0L
                    if (state != null && can and PlaybackState.ACTION_SEEK_TO != 0L) {
                        val since = if (playing) ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L
                        c.transportControls.seekTo((state.position + since + by).coerceAtLeast(0))
                    } else if (by < 0) c.transportControls.rewind() else c.transportControls.fastForward()
                }
                val row = y + dp(60f) + dp(24f) * LP.mediaSize / 100f
                val gap = minOf(dp(50f) * LP.mediaSize / 100f + dp(6f), wide / 5)
                fit = gap / dp(44f)
                transport(canvas, cx - gap * 2, row, 0) { c.transportControls.skipToPrevious() }
                transport(canvas, cx - gap, row, 4) { jump(-10_000) }
                transport(canvas, cx, row, if (playing) 2 else 1) { if (playing) c.transportControls.pause() else c.transportControls.play() }
                transport(canvas, cx + gap, row, 5) { jump(10_000) }
                transport(canvas, cx + gap * 2, row, 3) { c.transportControls.skipToNext() }
                y += playerHeight
            }
            if (timerEnd != 0L) {
                canvas.words(paint, left(), x, y + dp(29f), 26f, accent(), wide / 2, bold = true)
                chip(canvas, RectF(x + wide - dp(110f), y + dp(2f), x + wide, y + dp(40f)), "Stop timer", false) { stopTimer(); refresh() }
                y += dp(48f)
            }
            val audio = service.getSystemService(AudioManager::class.java)
            val quiet = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
            val each = (wide - dp(32f)) / 5
            fun at(i: Int) = RectF(x + i * (each + dp(8f)), y, x + i * (each + dp(8f)) + each, y + dp(40f))
            chip(canvas, at(0), "Torch", torch.on) { torch.toggle(); main.postDelayed({ invalidate() }, 200) }
            chip(canvas, at(1), if (quiet) "Silent" else "Sound", quiet) {
                try { audio.ringerMode = if (quiet) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_VIBRATE } catch (e: SecurityException) {}
                main.postDelayed({ invalidate() }, 200)
            }
            chip(canvas, at(2), "Notes", false) {
                close()
                try { service.startActivity(Intent(service, NotesActivity::class.java).putExtra("mode", "quick").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {}
            }
            chip(canvas, at(3), "Panel", false) { close(); VyomPlusA11y.instance?.openPulled(false) }
            chip(canvas, at(4), "", false) { close(); Vani.show(service) }
            at(4).let { box ->
                val cx = box.centerX(); val cy = box.centerY(); val u = dp(11f)
                paint.color = -1; paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(3.4f); paint.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(cx - u * .75f, cy + u * .35f, cx - u * .02f, cy - u * .8f, paint)
                canvas.drawLine(cx + u * .14f, cy + u * .78f, cx + u * .68f, cy - u * .1f, paint)
                paint.style = Paint.Style.FILL; paint.strokeCap = Paint.Cap.BUTT
            }
            y += dp(52f)
            canvas.words(paint, "Notifications", x, y + dp(18f), 14f, -1, wide / 2, bold = true)
            if (list.isNotEmpty()) {
                canvas.words(paint, "Clear all", x + wide, y + dp(18f), 13f, accent(), wide / 2, Paint.Align.RIGHT, true)
                buttons.add(RectF(x + wide - dp(90f), y - dp(6f), x + wide, y + dp(30f)) to {
                    NotifCounts.notes.value.filter { !it.ongoing && it.pkg !in LP.hidden }.forEach { NotifListener.dismiss(it.key) }
                })
            }
            y += dp(38f)
            if (list.isEmpty() && extra.isEmpty()) canvas.words(paint, "All caught up", x, y + dp(20f), 12f, 0x99FFFFFF.toInt(), wide)
            (extra + list).forEach { note ->
                val secret = note.private || note.pkg in LP.lockedApps
                icon(note.pkg)?.let { it.setBounds(x.toInt(), (y + dp(6f)).toInt(), (x + dp(30f)).toInt(), (y + dp(36f)).toInt()); it.draw(canvas) }
                val tx = x + dp(42f)
                canvas.words(paint, if (secret) note.app else note.title.ifBlank { note.app }, tx, y + dp(18f), 13f, -1, x + wide - tx, bold = true)
                canvas.words(paint, if (secret) "New notification" else note.text, tx, y + dp(35f), 12f, 0x99FFFFFF.toInt(), x + wide - tx)
                note.progress?.let { p ->
                    paint.style = Paint.Style.FILL
                    paint.color = accent()
                    canvas.drawRoundRect(tx, y + dp(40f), tx + (x + wide - tx) * p.coerceIn(0f, 1f), y + dp(42.5f), dp(2f), dp(2f), paint)
                }
                note.open?.let { open -> buttons.add(RectF(x, y, x + wide, y + dp(44f)) to { close(); send(open) }) }
                y += if (note.ongoing) dp(44f) else dp(50f)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> downY = event.y
                MotionEvent.ACTION_UP -> {
                    val hit = buttons.firstOrNull { it.first.contains(event.x, event.y) }
                    when {
                        downY - event.y > dp(40f) -> close()
                        hit != null -> { orbBuzz(service, 1); hit.second(); invalidate() }
                        event.y > bottom -> close()
                    }
                }
            }
            return true
        }
    }
}

/** True for a player that is really somewhere else, such as a TV being cast to. */
fun onTv(c: MediaController) = c.playbackInfo?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
