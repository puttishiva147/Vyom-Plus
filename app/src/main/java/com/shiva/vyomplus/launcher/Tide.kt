package com.shiva.vyomplus.launcher

/*
 * Tide: the waterdrop notch treated as a drop of liquid. What is happening shows as a fine rim around the
 * notch; news makes the liquid sag into a basin; a touch just below the camera pours it into a panel that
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
import android.graphics.PathMeasure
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
import kotlin.math.PI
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
    private var timerEnd = 0L
    private var timerLength = 0L
    private var timerAwake: PowerManager.WakeLock? = null

    private class News(val title: String, val text: String, val icon: Drawable?, val open: PendingIntent?)
    private var news: News? = null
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
                val fresh = notes.firstOrNull { !it.ongoing && it.pkg !in LP.hidden && seenNotes.add(it.key + it.text) }
                if (fresh != null && LP.tideNotes) say(fresh.app, if (fresh.private || fresh.pkg in LP.lockedApps) "New notification" else fresh.title.ifBlank { fresh.text }, icon(fresh.pkg), fresh.open)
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
            main.postDelayed(this, if (music != null || timerEnd != 0L || sheet != null) 250L else 2000L)
        }
    }

    private fun sessions(): List<MediaController> = try {
        service.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(service, NotifListener::class.java))
            .filter { it.packageName !in LP.hidden }
    } catch (e: SecurityException) { emptyList() }

    private fun refresh() {
        val all = sessions()
        // A paused player stays in the open panel so it can be resumed; the rim only shows what is playing.
        music = all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: if (sheet != null) all.firstOrNull { it.metadata != null } else null
        rim?.invalidate()
        sheet?.invalidate()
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

    private val forget = Runnable { news = null; rim?.pour(false) }

    private fun say(title: String, text: String, icon: Drawable?, open: PendingIntent?) {
        if (rim == null || sheet != null) return
        news = News(title, text, icon, open)
        rim?.pour(true)
        main.removeCallbacks(forget)
        main.postDelayed(forget, 3200)
    }

    // ---- drawing

    private fun accent(): Int {
        val c = LP.accentColor
        return android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
    }

    /** The liquid: it leaves the top edge in two curved shoulders and ends in a belly that sags while moving. */
    private fun liquid(cx: Float, w: Float, h: Float, sag: Float): Path {
        val shoulder = minOf(dp(18f), h / 2)
        val r = minOf(dp(30f), h / 2, w / 2)
        val l = cx - w / 2
        val right = cx + w / 2
        return Path().apply {
            moveTo(l - shoulder, 0f)
            quadTo(l, 0f, l, shoulder)
            lineTo(l, h - r)
            quadTo(l, h, l + r, h)
            cubicTo(cx - w / 5, h + sag, cx + w / 5, h + sag, right - r, h)
            quadTo(right, h, right, h - r)
            lineTo(right, shoulder)
            quadTo(right, 0f, right + shoulder, 0f)
            close()
        }
    }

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
        private var poured = 0f
        private var animator: android.animation.ValueAnimator? = null

        fun pour(on: Boolean) {
            animator?.cancel()
            animator = android.animation.ValueAnimator.ofFloat(poured, if (on) 1f else 0f).apply {
                duration = 340
                interpolator = DecelerateInterpolator(1.8f)
                addUpdateListener { poured = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onConfigurationChanged(newConfig: Configuration) { main.post { this@Tide.show() } }

        override fun onDraw(canvas: Canvas) {
            if (sheet != null) return
            val n = news
            if (n != null && poured > 0f) {
                val w = notch.width() + (minOf(width - dp(48f), dp(300f)) - notch.width()) * poured
                val h = notch.bottom + dp(52f) * poured
                paint.style = Paint.Style.FILL
                paint.color = 0xFF050506.toInt()
                val basin = liquid(notch.centerX(), w, h, dp(16f) * sin(PI * poured).toFloat())
                canvas.drawPath(basin, paint)
                paint.style = Paint.Style.STROKE // a fine edge, so it reads on a dark wallpaper
                paint.strokeWidth = dp(1f)
                paint.color = 0x40FFFFFF
                canvas.drawPath(basin, paint)
                if (poured > .8f) {
                    val left = notch.centerX() - w / 2 + dp(18f)
                    var x = left
                    val top = notch.bottom + dp(8f)
                    if (n.icon != null) { n.icon.setBounds(left.toInt(), top.toInt(), (left + dp(32f)).toInt(), (top + dp(32f)).toInt()); n.icon.draw(canvas); x += dp(42f) }
                    else { paint.color = accent(); canvas.drawCircle(left + dp(6f), top + dp(16f), dp(5f), paint); x += dp(22f) }
                    val room = notch.centerX() + w / 2 - dp(18f) - x
                    canvas.words(paint, n.title, x, top + if (n.text.isBlank()) dp(21f) else dp(13f), 13f, -1, room, bold = true)
                    if (n.text.isNotBlank()) canvas.words(paint, n.text, x, top + dp(31f), 12f, 0xB3FFFFFF.toInt(), room)
                }
                return
            }
            // The rim: one fine line that follows the under side of the notch.
            val gap = dp(4f)
            val around = Path().apply {
                val l = notch.left - gap
                val r = notch.right + gap
                val b = notch.bottom + gap
                val c = minOf(dp(14f), notch.width() / 2)
                moveTo(l - dp(6f), dp(2f))
                quadTo(l, dp(2f), l, dp(10f))
                lineTo(l, b - c)
                quadTo(l, b, l + c, b)
                lineTo(r - c, b)
                quadTo(r, b, r, b - c)
                lineTo(r, dp(10f))
                quadTo(r, dp(2f), r + dp(6f), dp(2f))
            }
            fun part(fraction: Float, color: Int) {
                val measure = PathMeasure(around, false)
                val some = Path()
                measure.getSegment(0f, measure.length * fraction.coerceIn(0f, 1f), some, true)
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = dp(2.5f)
                paint.color = color and 0x00FFFFFF or 0x33000000 // whole outline, faint, so a part arc does not look like a stray line
                canvas.drawPath(around, paint)
                paint.color = color
                canvas.drawPath(some, paint)
            }
            when {
                timerEnd != 0L -> part((timerEnd - SystemClock.elapsedRealtime()).toFloat() / timerLength, accent())
                charging -> part(level / 100f, 0xFF4ADE80.toInt())
                level in 1..15 -> part(level / 100f, 0xFFFF6B6B.toInt())
                music != null -> part(1f, accent() and 0x00FFFFFF or 0x66000000)
            }
            if (music != null) {
                // Three beads that rise and fall beside the drop while sound plays.
                paint.style = Paint.Style.FILL
                paint.color = accent()
                val t = SystemClock.elapsedRealtime() / 180.0
                for (i in 0..2) {
                    val up = dp(3f) * sin(t + i * 2.1).toFloat()
                    canvas.drawCircle(notch.right + dp(14f) + i * dp(7f), notch.centerY() + up, dp(2.2f), paint)
                }
            }
            if (timerEnd != 0L) canvas.words(paint, left(), notch.left - dp(12f), notch.centerY() + dp(4f), 11f, accent(), dp(60f), Paint.Align.RIGHT, true)
        }
    }

    /** A small place just below the camera, never under it: touch or pull it to open. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class TouchView(context: Context) : View(context) {
        init { contentDescription = "Open Tide" }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                val tapped = news?.open
                if (tapped != null) { news = null; rim?.pour(false); send(tapped) } else open()
            }
            return true
        }
    }

    private fun send(intent: PendingIntent) {
        try { intent.send() } catch (e: PendingIntent.CanceledException) {}
    }

    private fun open() {
        if (sheet != null) return
        orbBuzz(service, 1)
        news = null
        main.removeCallbacks(forget)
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

        private fun notes() = NotifCounts.notes.value.filter { it.pkg !in LP.hidden && !it.ongoing }.take(3)
        private fun running() = NotifCounts.notes.value.filter { it.pkg !in LP.hidden && it.ongoing }.take(2)

        private fun chip(canvas: Canvas, box: RectF, label: String, on: Boolean, action: () -> Unit) {
            paint.style = Paint.Style.FILL
            paint.color = if (on) accent() else 0x1FFFFFFF
            canvas.drawRoundRect(box, dp(14f), dp(14f), paint)
            canvas.words(paint, label, box.centerX(), box.centerY() + dp(4.5f), 13f, if (on) 0xFF0B0B0D.toInt() else -1, box.width() - dp(8f), Paint.Align.CENTER, true)
            buttons.add(box to action)
        }

        private fun transport(canvas: Canvas, x: Float, y: Float, kind: Int, action: () -> Unit) {
            paint.style = Paint.Style.FILL
            paint.color = if (kind == 1 || kind == 2) -1 else 0x1FFFFFFF
            canvas.drawCircle(x, y, dp(22f), paint)
            paint.color = if (kind == 1 || kind == 2) 0xFF0B0B0D.toInt() else -1
            fun triangle(from: Float, to: Float) = canvas.drawPath(Path().apply { moveTo(x + dp(from), y - dp(7f)); lineTo(x + dp(to), y); lineTo(x + dp(from), y + dp(7f)); close() }, paint)
            fun bar(at: Float) = canvas.drawRect(x + dp(at), y - dp(7f), x + dp(at) + dp(3.5f), y + dp(7f), paint)
            when (kind) {
                0 -> { bar(-8f); triangle(7f, -4f) }
                1 -> triangle(-5f, 8f)
                2 -> { bar(-6f); bar(2.5f) }
                else -> { triangle(-7f, 4f); bar(4.5f) }
            }
            buttons.add(RectF(x - dp(24f), y - dp(24f), x + dp(24f), y + dp(24f)) to action)
        }

        override fun onDraw(canvas: Canvas) {
            buttons.clear()
            canvas.drawColor(((0x8C * poured).toInt() shl 24))
            val full = minOf(width - dp(44f), dp(370f))
            val cx = notch.centerX().coerceIn(full / 2 + dp(20f), width - full / 2 - dp(20f))
            val x = cx - full / 2 + dp(18f)
            val wide = full - dp(36f)
            val c = music
            val extra = running()
            val list = notes()
            val height = notch.bottom + dp(14f) + (if (c != null) dp(116f) else 0f) + dp(52f) + dp(52f) +
                extra.size * dp(44f) + list.size * dp(50f) + dp(10f)
            bottom = height
            val w = notch.width() + (full - notch.width()) * poured
            val h = notch.bottom + (height - notch.bottom) * poured
            paint.style = Paint.Style.FILL
            paint.color = 0xFA070708.toInt()
            val panel = liquid(notch.centerX() + (cx - notch.centerX()) * poured, w, h, dp(26f) * sin(PI * poured).toFloat())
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
            if (c != null) {
                val data = c.metadata
                val art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                var tx = x
                if (art != null) { canvas.drawBitmap(art, null, RectF(x, y, x + dp(46f), y + dp(46f)), paint); tx += dp(58f) }
                canvas.words(paint, data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Playing", tx, y + dp(19f), 15f, -1, x + wide - tx, bold = true)
                canvas.words(paint, data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), tx, y + dp(39f), 12f, 0x99FFFFFF.toInt(), x + wide - tx)
                val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
                transport(canvas, cx - dp(68f), y + dp(80f), 0) { c.transportControls.skipToPrevious() }
                transport(canvas, cx, y + dp(80f), if (playing) 2 else 1) { if (playing) c.transportControls.pause() else c.transportControls.play() }
                transport(canvas, cx + dp(68f), y + dp(80f), 3) { c.transportControls.skipToNext() }
                y += dp(116f)
            }
            // Countdown.
            if (timerEnd != 0L) {
                canvas.words(paint, left(), x, y + dp(29f), 26f, accent(), wide / 2, bold = true)
                chip(canvas, RectF(x + wide - dp(110f), y + dp(2f), x + wide, y + dp(40f)), "Stop timer", false) { stopTimer(); refresh() }
            } else {
                val each = (wide - dp(24f)) / 4
                listOf(1, 5, 10, 25).forEachIndexed { i, m ->
                    val l = x + i * (each + dp(8f))
                    chip(canvas, RectF(l, y + dp(2f), l + each, y + dp(40f)), "$m min", false) { startTimer(m); refresh() }
                }
            }
            y += dp(52f)
            val third = (wide - dp(16f)) / 3
            chip(canvas, RectF(x, y, x + third, y + dp(40f)), "Torch", torch.on) { torch.toggle(); main.postDelayed({ invalidate() }, 200) }
            chip(canvas, RectF(x + third + dp(8f), y, x + 2 * third + dp(8f), y + dp(40f)), "Controls", false) {
                close(); service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            }
            chip(canvas, RectF(x + 2 * third + dp(16f), y, x + wide, y + dp(40f)), "Alerts", false) {
                close(); service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            }
            y += dp(52f)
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
