package com.shiva.vyomplus.launcher

/* Vani laid over whatever is open: a sheet at the bottom, the app stays where it is and is seen above it. */

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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

    private var text by mutableStateOf("")
    private var status by mutableStateOf("")
    private var listening by mutableStateOf(false)
    private var level by mutableStateOf(0f)
    private var working by mutableStateOf<VaniMood?>(null)
    private var here by mutableStateOf(false)

    val showing get() = view != null && here

    fun open(on: AccessibilityService) {
        drop()
        service = on
        text = ""; status = "Tap the mic and speak"; listening = false; level = 0f; working = null
        val windows = on.getSystemService(Context.WINDOW_SERVICE) as WindowManager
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
        // Clear all round the sheet; it fits between the system bars and rides up above the keyboard.
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, 0, PixelFormat.TRANSLUCENT,
        )
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        if (Build.VERSION.SDK_INT >= 30) params.fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.ime()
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
        here = false
    }

    private fun listen() {
        val on = service ?: return
        val v = voice ?: VoiceController(
            on,
            onPartial = { text = it },
            onFinal = { heard -> text = heard.first(); go(heard) },
            onLevel = { level = it },
            onState = { active, problem -> listening = active; status = problem ?: if (active) "Listening…" else "Tap the mic and speak" },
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
        val rise by animateFloatAsState(if (shown && here) 1f else 0f, tween(if (here) 380 else 240, easing = FastOutSlowInEasing), label = "rise")
        val mood = working ?: if (listening) VaniMood.LISTENING else VaniMood.IDLE
        val plain = TextStyle(fontFamily = VANI_FONT, color = Color.White, textAlign = TextAlign.Center)
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }, contentAlignment = Alignment.BottomCenter) {
            val shape = RoundedCornerShape(34.dp)
            var pulled by remember { mutableStateOf(0f) }
            Box(
                Modifier.padding(6.dp).widthIn(max = 520.dp).fillMaxWidth()
                    .graphicsLayer { translationY = (1f - rise) * (size.height + 20.dp.toPx()) + pulled; alpha = (rise * 2f).coerceAtMost(1f) }
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(Color(0xF22B1C16), Color(0xF2161618), Color(0xF2141416))))
                    .border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x14FFFFFF))), shape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    // Pulled down by the hand, it goes away.
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (pulled > 60.dp.toPx()) close() else pulled = 0f },
                            onDragCancel = { pulled = 0f },
                        ) { change, by -> change.consume(); pulled = (pulled + by).coerceAtLeast(0f) }
                    },
            ) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(34.dp, 4.dp).clip(CircleShape).background(Color(0x80FFFFFF)))
                Box(
                    Modifier.align(Alignment.TopEnd).padding(16.dp).size(34.dp).clip(CircleShape).background(Color(0x24FFFFFF)).clickable { close() },
                    contentAlignment = Alignment.Center,
                ) { VIcon("close", Color.White, 14.dp) }
                Column(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = if (typing) 16.dp else 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    VaniCore(
                        mood, level,
                        Modifier.size(if (typing) 72.dp else 136.dp).pointerInput(Unit) { detectTapGestures { if (listening) quiet() else listen() } },
                    )
                    Text(text.ifBlank { "What should I do?" }, maxLines = 3, style = plain.copy(fontSize = if (typing) 18.sp else 23.sp, lineHeight = 30.sp))
                    if (typing) {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { withFrameNanos { }; try { focus.requestFocus() } catch (e: Exception) {} }
                        Row(
                            Modifier.padding(top = 14.dp).fillMaxWidth().clip(CircleShape).background(Color(0x14FFFFFF))
                                .border(1.dp, Color(0x40FFFFFF), CircleShape).padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicTextField(
                                text, { text = it; if (listening) quiet() }, modifier = Modifier.weight(1f).focusRequester(focus),
                                textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = VANI_FONT), cursorBrush = SolidColor(VANI_ORANGE), singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go(listOf(text)) }),
                                decorationBox = { field -> if (text.isEmpty()) Text("Type a message…", color = Color(0x80FFFFFF), fontSize = 15.sp, fontFamily = VANI_FONT); field() },
                            )
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(VANI_ORANGE.copy(alpha = if (text.isBlank()) .18f else 1f)).clickable { go(listOf(text)) },
                                contentAlignment = Alignment.Center,
                            ) { VIcon("send", if (text.isBlank()) VANI_ORANGE else Color.White, 20.dp) }
                        }
                    } else {
                        Text(status, maxLines = 2, style = plain.copy(fontSize = 13.sp, color = Color(0x99FFFFFF)))
                        VaniWave(mood, level, Modifier.padding(vertical = 10.dp).width(180.dp).height(36.dp))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            @Composable fun side(icon: String, act: () -> Unit) = Box(
                                Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x14FFFFFF))
                                    .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(15.dp)).clickable(onClick = act),
                                contentAlignment = Alignment.Center,
                            ) { VIcon(icon, Color.White, 22.dp) }
                            side("keyboard") { quiet(); typing = true }
                            Box(
                                Modifier.size(64.dp).clip(CircleShape).background(VANI_ORANGE.copy(alpha = if (listening) .2f else .08f))
                                    .border(2.dp, VANI_ORANGE, CircleShape).clickable { if (listening) quiet() else listen() },
                                contentAlignment = Alignment.Center,
                            ) { VIcon("mic", VANI_PEACH, 27.dp) }
                            side("sliders") { settings() }
                        }
                    }
                }
            }
        }
    }
}
