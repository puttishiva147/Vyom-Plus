package com.shiva.vyomplus.launcher

/*
 * The Vyom Vani live cursor: a pointer that stays over any app, listens, travels to what was asked for and
 * touches it there. It runs only while it is on screen and stops when the screen goes off.
 */

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.graphics.toArgb
import com.shiva.vyomplus.VoiceController

private val WAYS = setOf("up", "down", "left", "right", "upar", "niche", "neeche", "baaye", "baen", "daaye", "daen", "top", "bottom", "center", "centre", "beech", "ऊपर", "नीचे")
private val MOVE_FILL = setOf("go", "move", "cursor", "sorry", "no", "nahi", "now", "ab", "the", "to", "a", "little", "bit", "lot", "more", "thoda", "zyada", "side", "me", "mein", "jao", "aur", "and", "then")

object VaniCursor {
    private val main = Handler(Looper.getMainLooper())
    private var service: AccessibilityService? = null
    private var sky: Sky? = null
    private var dock: Dock? = null
    private var dockSpot: WindowManager.LayoutParams? = null
    private var grip: View? = null
    private var gripSpot: WindowManager.LayoutParams? = null
    private var voice: VoiceController? = null
    private var tts: TextToSpeech? = null
    private var numbers: List<Rect> = emptyList()

    val active get() = sky != null

    private val idle = Runnable { stop() }

    /** Closing by choice: the pointer breaks into sparks first. */
    private fun leave() {
        val pointer = sky ?: return stop()
        voice?.stop()
        pointer.burst(46)
        pointer.leaving = SystemClock.uptimeMillis()
        dock?.animate()?.alpha(0f)?.translationY(60f)?.setDuration(300)?.start()
        main.postDelayed({ if (sky === pointer) stop() }, 480)
    }

    fun start(s: AccessibilityService) {
        if (active) return
        if (s.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { toast(s, "Allow the microphone for Vani first"); return }
        val windows = s.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val d = s.resources.displayMetrics.density
        val pointer = Sky(s)
        val bar = Dock(s)
        val full = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        val spot = WindowManager.LayoutParams(
            (s.resources.displayMetrics.widthPixels * .92f).toInt(), (72 * d).toInt(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = (s.resources.displayMetrics.widthPixels * .04f).toInt(); y = (s.resources.displayMetrics.heightPixels * .84f).toInt() }
        if (android.os.Build.VERSION.SDK_INT >= 28) { full.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        try { windows.addView(pointer, full); windows.addView(bar, spot) } catch (e: RuntimeException) {
            try { windows.removeView(pointer) } catch (x: RuntimeException) {}
            return toast(s, "The cursor could not be shown")
        }
        service = s; sky = pointer; dock = bar; dockSpot = spot
        val hold = Grip(s)
        val at = WindowManager.LayoutParams(
            (60 * d).toInt(), (60 * d).toInt(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = pointer.toX.toInt() - (8 * d).toInt(); y = pointer.toY.toInt() - (8 * d).toInt() }
        if (android.os.Build.VERSION.SDK_INT >= 28) at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        try { windows.addView(hold, at); grip = hold; gripSpot = at } catch (e: RuntimeException) {}
        bar.alpha = 0f; bar.translationY = 90 * d; bar.scaleX = .6f; bar.scaleY = .6f
        bar.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(650).setDuration(520)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.3f)).start()
        Vani.hand = ::reach
        Vani.tell = { say(it) }
        voice = VoiceController(
            s,
            onPartial = { bar.line = it; bar.invalidate(); pointer.settle() },
            onFinal = { heard(it) },
            onLevel = { pointer.level = it; bar.level = it; bar.invalidate() },
            onState = { on, problem -> pointer.listening = on; bar.listening = on; bar.line = problem ?: if (on) "Listening…" else "Tap the mic to speak"; bar.invalidate() },
        ).also { it.start("en-IN") }
        orbBuzz(s, 2)
        touch()
        main.postDelayed({ suggest() }, 900)
    }

    fun stop() {
        val s = service ?: return
        main.removeCallbacks(idle)
        voice?.stop(); voice = null
        tts?.shutdown(); tts = null
        val windows = s.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        listOfNotNull<View>(sky, dock, grip).forEach { try { windows.removeView(it) } catch (e: RuntimeException) {} }
        sky = null; dock = null; dockSpot = null; grip = null; gripSpot = null; service = null; numbers = emptyList()
        Vani.hand = null; Vani.tell = null
    }

    /** Left alone for five minutes, it puts itself away so the microphone is not held. */
    private fun touch() { main.removeCallbacks(idle); main.postDelayed(idle, 5 * 60_000L) }

    /** Keeps the finger's grip under the arrow, or lets touches through it for a moment. */
    private fun grip(x: Float? = null, y: Float? = null, through: Boolean? = null) {
        val s = service ?: return
        val spot = gripSpot ?: return
        val view = grip ?: return
        val d = s.resources.displayMetrics.density
        if (x != null) spot.x = x.toInt() - (8 * d).toInt()
        if (y != null) spot.y = y.toInt() - (8 * d).toInt()
        if (through != null) spot.flags = if (through) spot.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else spot.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        try { (s.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(view, spot) } catch (e: RuntimeException) {}
    }

    /** A few things that can be said about the screen now in front. */
    private fun suggest() {
        val s = service ?: return
        val names = nodes(s).filter { it.isClickable }.mapNotNull { (it.text ?: it.contentDescription)?.toString()?.trim() }
            .filter { it.length in 2..16 }.distinct().take(3)
        dock?.let { it.hint = if (names.isEmpty()) "show numbers · type hi · send · stop" else "Say: " + names.joinToString(" · "); it.invalidate() }
    }

    private fun say(text: String) { dock?.let { it.line = text; it.invalidate() } }

    /** Travels to [box], then does [then] there. */
    private fun reach(box: Rect, label: String, then: () -> Unit) {
        val pointer = sky ?: return then()
        clearOf(box.exactCenterX(), box.exactCenterY())
        pointer.glide(box.exactCenterX(), box.exactCenterY(), label)
        main.postDelayed({ if (sky === pointer) { pointer.ripple(); then() } }, 520)
    }

    /** The dock steps aside when the thing to be touched is under it. */
    private fun clearOf(x: Float, y: Float) {
        val s = service ?: return
        val spot = dockSpot ?: return
        val bar = dock ?: return
        if (x < spot.x || x > spot.x + spot.width || y < spot.y || y > spot.y + spot.height) return
        val h = s.resources.displayMetrics.heightPixels
        spot.y = if (y > h / 2) (h * .08f).toInt() else (h * .84f).toInt()
        try { (s.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(bar, spot) } catch (e: RuntimeException) {}
    }

    // ---- what was said

    private fun heard(all: List<String>) {
        val s = service ?: return
        touch()
        val said = all.first().trim()
        say(said)
        main.postDelayed({ suggest() }, 2500)
        if (said.lowercase().startsWith("type ")) { numbers(emptyList()); Vani.run(s, all); return }
        val q = said.lowercase().trimEnd('.', '?', '!').replace(Regex("\\b(please|plz|bhai|vyom|vani|zara|karo|kar|do)\\b"), " ").replace(Regex("\\s+"), " ").trim()
        val pointer = sky ?: return
        val number = Regex("^(?:tap |click |number |open )?(\\d{1,3})(?: pe| par)?(?: tap| click| dabao)?$").find(q)?.groupValues?.get(1)?.toIntOrNull()
        // "go up", "sorry go down", "thoda left", "top right", "no, right more" all move the pointer.
        val words = q.replace(",", " ").split(' ').filter { it.isNotEmpty() && it !in MOVE_FILL }
        val moveAsked = words.isNotEmpty() && words.size <= 3 && words.all { it in WAYS }
        val toward = Regex("^(?:go to|move to|point to|take me to)\\s+(.+)$").find(q)?.groupValues?.get(1)?.takeIf { w -> w.split(' ').any { it !in WAYS && it !in MOVE_FILL } }
        when {
            q in listOf("stop", "close", "exit", "stop listening", "close cursor", "cursor off", "cursor band", "band", "bas", "ruk jao") -> leave()
            number != null && number in 1..numbers.size -> { val box = numbers[number - 1]; numbers(emptyList()); reach(box, "Tap $number") { gesture(box.exactCenterX(), box.exactCenterY(), 60) } }
            toward != null -> {
                val found = nodes(s).firstOrNull { "${it.text ?: ""} ${it.contentDescription ?: ""}".contains(toward, true) }
                if (found == null) say("\"$toward\" is not on the screen")
                else Rect().also { found.getBoundsInScreen(it) }.let { box -> clearOf(box.exactCenterX(), box.exactCenterY()); pointer.glide(box.exactCenterX(), box.exactCenterY(), "Say tap") }
            }
            moveAsked -> {
                val w = s.resources.displayMetrics.widthPixels.toFloat()
                val h = s.resources.displayMetrics.heightPixels.toFloat()
                val far = if (q.contains("zyada") || q.contains("more") || q.contains("lot")) 2f else if (q.contains("thoda") || q.contains("little") || q.contains("bit")) .45f else 1f
                var x = pointer.toX
                var y = pointer.toY
                words.forEach { way ->
                    when (way) {
                        "up", "upar", "ऊपर" -> y -= h * .13f * far
                        "down", "niche", "neeche", "नीचे" -> y += h * .13f * far
                        "left", "baaye", "baen" -> x -= w * .2f * far
                        "right", "daaye", "daen" -> x += w * .2f * far
                        "top" -> y = h * .07f
                        "bottom" -> y = h * .92f
                        else -> { x = w / 2; y = h / 2 }
                    }
                }
                x = x.coerceIn(8f, w - 8f); y = y.coerceIn(8f, h - 8f)
                clearOf(x, y)
                pointer.glide(x, y, words.joinToString(" "))
            }
            q in listOf("tap this", "tap this button", "click this", "click this button", "press this", "isko tap", "isko dabao", "ye wala", "this one", "tap", "click", "tap here", "click here", "here", "yahan", "yahi", "yahan tap", "yaha dabao", "touch") -> here(pointer, "Tap", 60)
            q in listOf("double tap", "double click", "do baar tap") -> { here(pointer, "Double tap", 50); main.postDelayed({ gesture(pointer.toX, pointer.toY, 50) }, 220) }
            q in listOf("long press", "hold", "hold here", "daba ke rakho", "press and hold") -> here(pointer, "Hold", 750)
            q in listOf("show numbers", "numbers", "number dikhao", "show number") -> { numbers(clickable(s)); say(if (numbers.isEmpty()) "Nothing to tap here" else "Say a number to tap it") }
            q in listOf("hide numbers", "numbers off", "hatao") -> numbers(emptyList())
            q in listOf("read screen", "read the screen", "what is on screen", "what is on the screen", "screen padho", "screen read", "screen dekho", "look at the screen") -> read(s)
            else -> { numbers(emptyList()); Vani.run(s, all) }
        }
    }

    private fun here(pointer: Sky, label: String, ms: Long) {
        clearOf(pointer.toX, pointer.toY)
        pointer.glide(pointer.toX, pointer.toY, label)
        pointer.ripple()
        // A short wait lets the dock get out of the way first.
        main.postDelayed({ gesture(pointer.toX, pointer.toY, ms) }, 120)
    }

    private fun gesture(x: Float, y: Float, ms: Long) {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        grip(through = true)
        main.postDelayed({
            try { service?.dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build(), null, null) }
            catch (e: RuntimeException) {}
        }, 70)
        main.postDelayed({ grip(through = false) }, ms + 260)
    }

    private fun nodes(s: AccessibilityService): List<AccessibilityNodeInfo> {
        val root = try { s.rootInActiveWindow } catch (e: RuntimeException) { null } ?: return emptyList()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        val seen = ArrayList<AccessibilityNodeInfo>()
        while (queue.isNotEmpty() && seen.size < 900) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) seen.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return seen
    }

    private fun clickable(s: AccessibilityService): List<Rect> {
        val out = ArrayList<Rect>()
        for (node in nodes(s)) {
            if (!node.isClickable && !node.isEditable) continue
            val box = Rect().also { node.getBoundsInScreen(it) }
            if (box.width() < 8 || box.height() < 8) continue
            if (out.none { kotlin.math.abs(it.centerX() - box.centerX()) < 30 && kotlin.math.abs(it.centerY() - box.centerY()) < 30 }) out.add(box)
            if (out.size >= 60) break
        }
        return out.sortedWith(compareBy({ it.centerY() / 60 }, { it.centerX() }))
    }

    private fun numbers(list: List<Rect>) { numbers = list; sky?.let { it.badges = list; it.invalidate() } }

    /** Reads the words on screen aloud. The microphone rests meanwhile so it does not hear itself. */
    private fun read(s: AccessibilityService) {
        val words = nodes(s).filter { !it.isPassword }.mapNotNull { (it.text ?: it.contentDescription)?.toString()?.trim()?.takeIf { t -> t.isNotEmpty() } }
            .distinct().joinToString(". ").take(900)
        if (words.isEmpty()) return say("There are no words on this screen")
        voice?.stop()
        say("Reading the screen…")
        fun resume() { main.post { if (active) voice?.start("en-IN") } }
        fun speak(engine: TextToSpeech) {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) = resume()
                @Deprecated("Deprecated in Java") override fun onError(id: String?) = resume()
            })
            engine.speak(words, TextToSpeech.QUEUE_FLUSH, null, "screen")
        }
        val old = tts
        if (old != null) return speak(old)
        tts = TextToSpeech(s) { status -> val engine = tts; if (status == TextToSpeech.SUCCESS && engine != null) speak(engine) else { say("This phone has no voice to read with"); resume() } }
    }

    // ---- what is seen

    private class Sky(context: Context) : View(context) {
        private val d = resources.displayMetrics.density
        private val accent = 0xFFFF7A3D.toInt()
        private val violet = 0xFFFFB38A.toInt()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val trail = ArrayDeque<PointF>()
        private var x0 = resources.displayMetrics.widthPixels / 2f
        private var y0 = resources.displayMetrics.heightPixels / 2f
        var toX = x0
        var toY = y0
        private var label = ""
        private var labelUntil = 0L
        private var tapped = 0L
        private var last = 0L
        private var checked = 0L
        var level = 0f
        var listening = false
        var badges: List<Rect> = emptyList()
        private val origin = IntArray(2)
        private val born = SystemClock.uptimeMillis()
        private var busy = born
        private var roam = 0f
        /** It comes back to its exact point whenever it is spoken to or touched. */
        fun settle() { busy = SystemClock.uptimeMillis() }
        var leaving = 0L

        private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, val size: Float, val white: Boolean, var life: Float = 1f)
        private val sparks = ArrayList<Spark>()
        private val random = java.util.Random()
        // The dust that gathers into the pointer when it arrives: angle, distance, delay, size.
        private val dust = Array(110) { floatArrayOf(random.nextFloat() * 6.283f, (90 + random.nextFloat() * 330) * d, random.nextFloat() * .3f, (1f + random.nextFloat() * 2.6f) * d) }

        fun burst(count: Int) {
            repeat(count) {
                if (sparks.size > 160) return
                val a = random.nextFloat() * 6.283f
                val speed = (1.5f + random.nextFloat() * 5f) * d
                sparks.add(Spark(x0, y0, kotlin.math.cos(a) * speed, kotlin.math.sin(a) * speed, (1.2f + random.nextFloat() * 2.2f) * d, random.nextInt(3) == 0))
            }
            invalidate()
        }

        private fun arrive(c: Canvas, age: Long) {
            val all = age / 900f
            if (all < 1.25f) {
                paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
                dust.forEachIndexed { i, p ->
                    val t = ((all - p[2]) / .7f).coerceIn(0f, 1f)
                    if (t <= 0f || t >= 1f) return@forEachIndexed
                    fun at(u: Float): PointF {
                        val left = (1 - u) * (1 - u) * (1 - u)
                        val a = p[0] + (1 - left) * 2.6f
                        return PointF(x0 + kotlin.math.cos(a) * p[1] * left, y0 + kotlin.math.sin(a) * p[1] * left)
                    }
                    val head = at(t)
                    val tail = at((t - .07f).coerceAtLeast(0f))
                    paint.strokeWidth = p[3]
                    paint.color = shade(if (i % 4 == 0) Color.WHITE else accent, (255 * (t * 3).coerceAtMost(1f)).toInt())
                    c.drawLine(tail.x, tail.y, head.x, head.y, paint)
                }
                paint.strokeCap = Paint.Cap.BUTT
            }
            val wave = (age - 780) / 700f
            if (wave in 0f..1f) {
                val out = 1 - (1 - wave) * (1 - wave)
                paint.style = Paint.Style.STROKE
                for (i in 0..2) {
                    val w = (out - i * .14f).coerceAtLeast(0f)
                    paint.strokeWidth = (3.5f - i) * d * (1 - wave)
                    paint.color = shade(if (i == 0) Color.WHITE else accent, (230 * (1 - wave)).toInt())
                    c.drawCircle(x0, y0, w * 170 * d, paint)
                }
            }
        }

        fun glide(x: Float, y: Float, what: String) {
            toX = x; toY = y; label = what; labelUntil = SystemClock.uptimeMillis() + 1800; settle(); invalidate()
            grip(x, y)
        }
        fun ripple() { tapped = SystemClock.uptimeMillis(); burst(16) }

        private fun shade(color: Int, alpha: Int) = (color and 0xFFFFFF) or (alpha.coerceIn(0, 255) shl 24)

        override fun onDraw(c: Canvas) {
            val now = SystemClock.uptimeMillis()
            if (now - checked > 1500) {
                checked = now
                val locked = context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
                if (locked || !context.getSystemService(PowerManager::class.java).isInteractive) { post { stop() }; return }
            }
            getLocationOnScreen(origin)
            c.translate(-origin[0].toFloat(), -origin[1].toFloat())
            val step = 1f - Math.pow(.86, ((now - last).coerceIn(1, 50)) / 16.0).toFloat()
            last = now
            x0 += (toX - x0) * step
            y0 += (toY - y0) * step
            val moving = kotlin.math.hypot(toX - x0, toY - y0) > 2 * d
            val age = now - born
            if (age < 1500) arrive(c, age)
            if (age in 800L..860L && sparks.size < 20) burst(40)
            if (moving && sparks.size < 90) sparks.add(Spark(x0, y0, (random.nextFloat() - .5f) * 2 * d, (random.nextFloat() - .2f) * 2 * d, (1f + random.nextFloat() * 2f) * d, random.nextInt(4) == 0, .8f))
            val pace = (step / .14f).coerceIn(.2f, 3f)
            paint.style = Paint.Style.FILL
            val it = sparks.iterator()
            while (it.hasNext()) {
                val p = it.next()
                p.life -= .025f * pace
                if (p.life <= 0f) { it.remove(); continue }
                p.x += p.vx * pace; p.y += p.vy * pace; p.vx *= .94f; p.vy = p.vy * .94f + .06f * d
                paint.color = shade(if (p.white) Color.WHITE else accent, (255 * p.life).toInt())
                c.drawCircle(p.x, p.y, p.size * (.4f + .6f * p.life), paint)
            }
            if (moving) trail.addLast(PointF(x0, y0))
            if (!moving || trail.size > 16) trail.removeFirstOrNull()

            badges.forEachIndexed { i, box ->
                val bx = (box.left + 12 * d).coerceAtMost(box.exactCenterX())
                val by = (box.top + 10 * d).coerceAtMost(box.exactCenterY())
                paint.style = Paint.Style.FILL; paint.color = 0xE6101014.toInt(); c.drawCircle(bx, by, 11 * d, paint)
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f * d; paint.color = accent; c.drawCircle(bx, by, 11 * d, paint)
                paint.style = Paint.Style.FILL; paint.color = Color.WHITE; paint.textSize = 11 * d; paint.textAlign = Paint.Align.CENTER
                c.drawText("${i + 1}", bx, by + 4 * d, paint)
            }

            paint.style = Paint.Style.FILL
            trail.forEachIndexed { i, p -> paint.color = shade(accent, 110 * (i + 1) / trail.size); c.drawCircle(p.x, p.y, d * (2 + 7f * (i + 1) / trail.size), paint) }

            // It floats a little while it waits, and its light swells with the voice.
            val bob = if (moving) 0f else kotlin.math.sin(now / 420.0).toFloat() * 3 * d
            // Left alone it strolls around its point, and returns before it touches anything.
            roam += ((if (now - busy > 2600 && leaving == 0L) 1f else 0f) - roam) * .05f
            val x = x0 + roam * (kotlin.math.sin(now / 1100.0) * 46 * d + kotlin.math.sin(now / 430.0) * 8 * d).toFloat()
            val y = y0 + bob + roam * (kotlin.math.sin(now / 1550.0 + 1.3) * 60 * d).toFloat()
            // It pops in with a little overshoot once the dust has gathered, and shrinks away when closed.
            val grown = ((age - 620) / 480f).coerceIn(0f, 1f) - 1f
            var size = 1f + grown * grown * (2.7f * grown + 1.7f)
            if (leaving > 0) size *= (1f - (now - leaving) / 220f).coerceIn(0f, 1f)
            if (size <= .01f) { postInvalidateOnAnimation(); return }
            c.save()
            c.scale(size, size, x, y)
            val glow = (26 + level * 22) * d
            paint.shader = RadialGradient(x, y, glow, intArrayOf(shade(accent, 150), shade(accent, 0)), null, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, glow, paint)
            paint.shader = null
            if (listening) {
                paint.style = Paint.Style.FILL
                for (i in 0..2) {
                    val a = now / 480.0 + i * 2.094
                    paint.color = if (i == 0) Color.WHITE else accent
                    c.drawCircle(x + (kotlin.math.cos(a) * (19 + level * 10) * d).toFloat(), y + (kotlin.math.sin(a) * (19 + level * 10) * d).toFloat(), 2.4f * d, paint)
                }
            }
            val since = now - tapped
            if (since < 450) {
                val t = since / 450f
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 3 * d * (1 - t); paint.color = shade(Color.WHITE, (255 * (1 - t)).toInt())
                c.drawCircle(x, y, (8 + 40 * t) * d, paint)
                paint.color = shade(accent, (255 * (1 - t)).toInt()); c.drawCircle(x, y, (4 + 26 * t) * d, paint)
            }
            // The arrow's tip is the exact point that gets touched; it dips when it taps.
            val k = d * (if (since < 180) 1.05f else 1.3f)
            val arrow = Path().apply { moveTo(x, y); lineTo(x + 5 * k, y + 27 * k); lineTo(x + 12 * k, y + 19 * k); lineTo(x + 24 * k, y + 20 * k); close() }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(x, y, x + 20 * k, y + 26 * k, accent, violet, Shader.TileMode.CLAMP)
            paint.pathEffect = CornerPathEffect(3 * d)
            c.drawPath(arrow, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.2f * d; paint.color = Color.WHITE
            c.drawPath(arrow, paint)
            paint.pathEffect = null
            c.restore()

            if (label.isNotEmpty() && now < labelUntil) {
                paint.style = Paint.Style.FILL; paint.textSize = 12 * d; paint.textAlign = Paint.Align.LEFT
                val text = label.take(28)
                val w = paint.measureText(text) + 18 * d
                val left = (x + 22 * d).coerceAtMost(origin[0] + width - w - 4 * d)
                paint.color = 0xF0121218.toInt(); c.drawRoundRect(left, y + 26 * d, left + w, y + 50 * d, 12 * d, 12 * d, paint)
                paint.color = Color.WHITE; c.drawText(text, left + 9 * d, y + 42 * d, paint)
            }
            // Full speed only while something is happening; half as often otherwise, which is much lighter.
            if (moving || sparks.isNotEmpty() || age < 1500 || now - tapped < 500 || leaving > 0) postInvalidateOnAnimation() else postInvalidateDelayed(42)
        }
    }

    /** Invisible, under the arrow: drag it to carry the cursor, tap it to touch what the tip points at. */
    @SuppressLint("ClickableViewAccessibility")
    private class Grip(context: Context) : View(context) {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0f
        private var startY = 0f
        private var dragged = false
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val pointer = sky ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = pointer.toX; startY = pointer.toY; dragged = false; touch() }
                MotionEvent.ACTION_MOVE -> {
                    if (kotlin.math.hypot(e.rawX - downX, e.rawY - downY) > 8 * resources.displayMetrics.density) dragged = true
                    if (dragged) pointer.glide(
                        (startX + e.rawX - downX).coerceIn(4f, resources.displayMetrics.widthPixels - 4f),
                        (startY + e.rawY - downY).coerceIn(4f, resources.displayMetrics.heightPixels - 4f), "",
                    )
                }
                MotionEvent.ACTION_UP -> if (!dragged) here(pointer, "Tap", 60)
            }
            return true
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private class Dock(context: Context) : View(context) {
        private val d = resources.displayMetrics.density
        private val accent = 0xFFFF7A3D.toInt()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var line = "Listening…"
        var hint = "show numbers · tap · type hi · send · stop"
        var level = 0f
        var listening = false
        var glass: Bitmap? = null
        private val corners = IntArray(2)
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragged = false

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            paint.style = Paint.Style.FILL
            val behind = glass
            if (behind != null) {
                // Frosted glass: the part of the blurred screen that lies under the bar, then a light tint.
                getLocationOnScreen(corners)
                val sx = behind.width / resources.displayMetrics.widthPixels.toFloat()
                val sy = behind.height / resources.displayMetrics.heightPixels.toFloat()
                val from = android.graphics.Rect((corners[0] * sx).toInt(), (corners[1] * sy).toInt(), ((corners[0] + w) * sx).toInt(), ((corners[1] + h) * sy).toInt())
                c.save()
                c.clipPath(Path().apply { addRoundRect(0f, 0f, w, h, h / 2, h / 2, Path.Direction.CW) })
                paint.color = Color.BLACK; c.drawBitmap(behind, from, RectF(0f, 0f, w, h), paint)
                c.restore()
            }
            paint.color = if (behind != null) 0x99141419.toInt() else 0xE6141419.toInt(); c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, paint)
            paint.shader = LinearGradient(0f, 0f, 0f, h, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, paint); paint.shader = null
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d
            paint.shader = LinearGradient(0f, 0f, w, h, 0xFFFF7A3D.toInt(), 0xFFFFB38A.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(d, d, w - d, h - d, h / 2, h / 2, paint); paint.shader = null
            paint.style = Paint.Style.FILL
            val cx = h / 2
            paint.color = (accent and 0xFFFFFF) or 0x55000000; c.drawCircle(cx, h / 2, (22 + level * 10) * d, paint)
            paint.color = if (listening) accent else 0xFF55555F.toInt(); c.drawCircle(cx, h / 2, 20 * d, paint)
            paint.color = Color.WHITE
            c.drawRoundRect(cx - 4 * d, h / 2 - 11 * d, cx + 4 * d, h / 2 + 3 * d, 4 * d, 4 * d, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.strokeCap = Paint.Cap.ROUND
            c.drawArc(cx - 8 * d, h / 2 - 9 * d, cx + 8 * d, h / 2 + 7 * d, 0f, 180f, false, paint)
            c.drawLine(cx, h / 2 + 7 * d, cx, h / 2 + 11 * d, paint)
            val xx = w - h / 2
            c.drawLine(xx - 6 * d, h / 2 - 6 * d, xx + 6 * d, h / 2 + 6 * d, paint)
            c.drawLine(xx - 6 * d, h / 2 + 6 * d, xx + 6 * d, h / 2 - 6 * d, paint)
            paint.style = Paint.Style.FILL; paint.textAlign = Paint.Align.LEFT
            val room = w - h * 2
            paint.textSize = 14 * d; paint.color = Color.WHITE
            val text = android.text.TextUtils.ellipsize(line, android.text.TextPaint(paint), room, android.text.TextUtils.TruncateAt.START).toString()
            c.drawText(text, h, h / 2 - 3 * d, paint)
            paint.textSize = 10 * d; paint.color = 0xFF9A9AA6.toInt()
            c.drawText(android.text.TextUtils.ellipsize(hint, android.text.TextPaint(paint), room, android.text.TextUtils.TruncateAt.END).toString(), h, h / 2 + 15 * d, paint)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val spot = dockSpot ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = spot.x; startY = spot.y; dragged = false }
                MotionEvent.ACTION_MOVE -> {
                    if (kotlin.math.hypot(e.rawX - downX, e.rawY - downY) > 10 * d) dragged = true
                    if (dragged) {
                        spot.x = startX + (e.rawX - downX).toInt(); spot.y = startY + (e.rawY - downY).toInt()
                        try { (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(this, spot) } catch (x: RuntimeException) {}
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragged) {
                    if (e.x > width - height) leave()
                    else if (listening) { voice?.stop(); listening = false; level = 0f; line = "Tap the mic to speak"; sky?.listening = false; invalidate() }
                    else { touch(); voice?.start("en-IN") }
                }
            }
            return true
        }
    }
}
