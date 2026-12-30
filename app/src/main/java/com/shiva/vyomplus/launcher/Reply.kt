package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.shiva.vyomplus.ui.*

/** A small box to answer a message from where it arrived. It takes the keyboard, so it is its own window. */
object ReplyBox {
    private var view: ComposeView? = null
    private var owner: PanelOwner? = null

    fun close() {
        val v = view ?: return
        view = null
        v.post { try { v.context.getSystemService(WindowManager::class.java).removeView(v) } catch (e: Exception) {} }
        owner?.end()
        owner = null
    }

    fun show(service: AccessibilityService, key: String, who: String, message: String) {
        close()
        val life = PanelOwner()
        val v = ComposeView(service).apply {
            setViewTreeLifecycleOwner(life)
            setViewTreeSavedStateRegistryOwner(life)
            setContent { VyomPlusTheme { Box(key, who, message) } }
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP; softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE }
        try { service.getSystemService(Context.WINDOW_SERVICE).let { (it as WindowManager).addView(v, p) } }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "reply", e); life.end(); return }
        view = v
        owner = life
    }

    @Composable
    private fun Box(key: String, who: String, message: String) {
        var text by remember { mutableStateOf("") }
        var failed by remember { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { withFrameNanos { }; try { focus.requestFocus() } catch (e: Exception) {} }
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Color(0x66000000)).pointerInput(Unit) { detectTapGestures { close() } }) {
            Column(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 44.dp).clip(RoundedCornerShape(26.dp))
                    .background(Vx.Panel).pointerInput(Unit) { detectTapGestures {} }.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Mono(who, Vx.Ivory, 14, 0f, maxLines = 1)
                Mono(message, Vx.Dim, 12, 0f, maxLines = 3)
                BasicTextField(
                    text, { text = it; failed = false }, cursorBrush = SolidColor(LocalAccent.current),
                    textStyle = TextStyle(color = Vx.Ivory, fontSize = 15.sp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Vx.Ghost).padding(12.dp).heightIn(min = 22.dp).focusRequester(focus),
                )
                if (failed) Mono("Could not send. The message may be gone; open the app instead.", Color(0xFFFF7B72), 11)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VxButton("Cancel", Modifier.weight(1f)) { close() }
                    VxButton("Send", Modifier.weight(1f), accent = true) {
                        if (text.isNotBlank()) { if (NotifListener.reply(key, text)) close() else failed = true }
                    }
                }
            }
        }
    }
}
