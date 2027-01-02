package com.shiva.vyomplus.launcher

/* Vani laid over whatever is open: no screen of her own, the app stays where it is and shows through the glass. */

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.shiva.vyomplus.R
import com.shiva.vyomplus.VoiceController
import com.shiva.vyomplus.ui.VyomPlusTheme

/** Poppins carries both English and Hindi. */
val VANI_FONT = FontFamily(
    Font(R.font.poppins_light, FontWeight.Light),
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
)

object VaniOverlay {
    private val main = Handler(Looper.getMainLooper())
    private var service: AccessibilityService? = null
    private var view: FrameLayout? = null
    private var owner: PanelOwner? = null
    private var leaving: BroadcastReceiver? = null
    private var voice: VoiceController? = null
    private var opening = false

    private var text by mutableStateOf("")
    private var status by mutableStateOf("")
    private var listening by mutableStateOf(false)
    private var level by mutableStateOf(0f)
    private var working by mutableStateOf<VaniMood?>(null)
    private var here by mutableStateOf(false)
    private var picture by mutableStateOf<Bitmap?>(null)

    val showing get() = (view != null && here) || opening

    fun open(on: AccessibilityService) {
        if (opening) return
        drop()
        service = on
        text = ""; status = "Tap Vani and speak"; listening = false; level = 0f; working = null; picture = null
        val windows = on.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        // Where the phone can blur behind a window the app stays live under her; otherwise a light picture of it is used.
        val live = Build.VERSION.SDK_INT >= 31 && windows.isCrossWindowBlurEnabled
        if (live || Build.VERSION.SDK_INT < 30) { add(on, windows, live); return }
        opening = true
        // Whatever called her gets a moment to get out of the picture.
        main.postDelayed({
            fun rise(shot: Bitmap?) {
                if (!opening) return
                opening = false
                picture = shot
                add(on, windows, false)
            }
            Frost.shot(on, { rise(it) }, { rise(null) }, fine = 7)
            main.postDelayed({ rise(null) }, 700)
        }, 140)
    }

    private fun add(on: AccessibilityService, windows: WindowManager, live: Boolean) {
        val life = PanelOwner()
        // A focused window, so that Back and the keyboard reach it.
        val frame = object : FrameLayout(on) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) close()
                return true
            }
        }.apply {
            setViewTreeLifecycleOwner(life)
            setViewTreeSavedStateRegistryOwner(life)
            isFocusableInTouchMode = true
            addView(ComposeView(on).apply { setContent { VyomPlusTheme { Sheet() } } })
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
        )
        if (Build.VERSION.SDK_INT >= 28) params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) params.fitInsetsTypes = 0
        if (live && Build.VERSION.SDK_INT >= 31) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            params.blurBehindRadius = (14 * on.resources.displayMetrics.density).toInt()
        }
        try { windows.addView(frame, params) }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(on, "vani", e); life.end(); return }
        frame.requestFocus()
        view = frame; owner = life
        // Home, Recents and the power button put her away.
        leaving = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = close() }.also {
            val filter = IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).apply { addAction(Intent.ACTION_SCREEN_OFF) }
            ContextCompat.registerReceiver(on, it, filter, ContextCompat.RECEIVER_EXPORTED)
        }
        here = true
        orbBuzz(on, 2)
        main.postDelayed({ if (view === frame && here) listen() }, 180)
    }

    fun close() {
        opening = false
        main.removeCallbacksAndMessages(null)
        quiet()
        if (view == null) return
        here = false
        main.postDelayed({ drop() }, 260)
    }

    private fun drop() {
        main.removeCallbacksAndMessages(null)
        voice?.stop(); voice = null
        val on = service
        leaving?.let { try { on?.unregisterReceiver(it) } catch (e: Exception) {} }
        leaving = null
        view?.let { try { (on?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.removeView(it) } catch (e: Exception) {} }
        view = null
        owner?.end(); owner = null
        here = false; picture = null
    }

    private fun listen() {
        val on = service ?: return
        val v = voice ?: VoiceController(
            on,
            onPartial = { text = it },
            onFinal = { heard -> text = heard.first(); go(heard) },
            onLevel = { level = it },
            onState = { active, problem -> listening = active; status = problem ?: if (active) "Listening…" else "Tap Vani and speak" },
        ).also { voice = it }
        v.start("en-IN")
    }

    private fun quiet() { voice?.stop(); listening = false; level = 0f }

    /** [heard] holds what was probably said, best guess first. */
    private fun go(heard: List<String>) {
        val on = service ?: return
        if (heard.firstOrNull().isNullOrBlank() || working != null) return
        quiet()
        // She is seen to think, answers aloud, and only then gets to work.
        text = heard.first(); working = VaniMood.THINKING; status = "Thinking…"
        main.postDelayed({ working = VaniMood.SPEAKING; status = "Okay"; VaniVoice.say(on, "Okay") }, 420)
        main.postDelayed({ working = VaniMood.DOING; status = "Doing it" }, 1100)
        main.postDelayed({
            close()
            // The app underneath is in front again before anything is done to it.
            Handler(Looper.getMainLooper()).postDelayed({ Vani.run(on, heard) }, 550)
        }, 1700)
    }

    private fun live() {
        val on = service ?: return
        close()
        Handler(Looper.getMainLooper()).postDelayed({ VaniCursor.start(on) }, 420)
    }

    private fun settings() {
        val on = service ?: return
        close()
        com.shiva.vyomplus.launcher.open(on, Intent(on, HomeActivity::class.java).putExtra("vani_open", "vani"))
    }

    @Composable
    private fun Sheet() {
        var typing by remember { mutableStateOf(false) }
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        val rise by animateFloatAsState(if (shown && here) 1f else 0f, tween(if (here) 520 else 240, easing = FastOutSlowInEasing), label = "rise")
        val mood = working ?: if (listening) VaniMood.LISTENING else VaniMood.IDLE
        val soft = TextStyle(fontFamily = VANI_FONT, shadow = Shadow(Color(0x99000000), blurRadius = 16f))
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }) {
            picture?.let { shot ->
                Image(
                    remember(shot) { shot.asImageBitmap() }, null, Modifier.fillMaxSize().graphicsLayer { alpha = rise },
                    contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium,
                )
            }
            // Light at the top so the app can still be made out, deeper only where the words sit.
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = rise }.background(
                    Brush.verticalGradient(0f to Color(0x24060712), .45f to Color(0x4D070818), 1f to Color(0xD9090A1E)),
                ),
            )
            Column(
                // While typing she moves up, out of the keyboard's way.
                Modifier.align(if (typing) Alignment.TopCenter else Alignment.BottomCenter).fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = if (typing) 56.dp else 0.dp, bottom = if (typing) 0.dp else 56.dp)
                    .graphicsLayer { alpha = rise; translationY = (1f - rise) * 70.dp.toPx() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text.ifBlank { "What should I do?" }, color = Color.White, textAlign = TextAlign.Center, maxLines = 4,
                    style = soft.copy(fontSize = 25.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light),
                )
                Spacer(Modifier.height(2.dp))
                Text(status, color = Color(0xCCFFFFFF), textAlign = TextAlign.Center, maxLines = 2, style = soft.copy(fontSize = 13.sp, letterSpacing = .4.sp))
                // Tap her to speak or stop; hold her for her settings.
                VaniCore(
                    mood, level,
                    Modifier.fillMaxWidth().height(if (typing) 150.dp else 290.dp).pointerInput(Unit) {
                        detectTapGestures(onTap = { if (listening) quiet() else listen() }, onLongPress = { settings() })
                    },
                )
                if (typing) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { withFrameNanos { }; try { focus.requestFocus() } catch (e: Exception) {} }
                    BasicTextField(
                        text, { text = it; if (listening) quiet() },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(CircleShape).background(Color(0x33FFFFFF)).padding(horizontal = 20.dp, vertical = 14.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = VANI_FONT), cursorBrush = SolidColor(VANI_BLUE), singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go(listOf(text)) }),
                        decorationBox = { field -> if (text.isEmpty()) Text("Type a command", color = Color(0x99FFFFFF), fontSize = 15.sp, fontFamily = VANI_FONT); field() },
                    )
                } else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    @Composable fun word(label: String, act: () -> Unit) = Text(
                        label, color = Color.White, style = soft.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.clip(CircleShape).background(Color(0x1FFFFFFF)).clickable(onClick = act).padding(horizontal = 22.dp, vertical = 10.dp),
                    )
                    word("Type") { quiet(); typing = true }
                    word("Live cursor") { live() }
                }
            }
        }
    }
}
