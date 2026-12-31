package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
        val ctx = LocalContext.current
        val icon = remember {
            val pkg = NotifCounts.notes.value.firstOrNull { it.key == key }?.pkg
            try {
                val d = ctx.packageManager.getApplicationIcon(pkg!!)
                android.graphics.Bitmap.createBitmap(72, 72, android.graphics.Bitmap.Config.ARGB_8888).also {
                    val old = d.copyBounds(); d.setBounds(0, 0, 72, 72); d.draw(android.graphics.Canvas(it)); d.bounds = old
                }.asImageBitmap()
            } catch (e: Exception) { null }
        }
        fun send() { if (text.isNotBlank()) { if (NotifListener.reply(key, text)) close() else failed = true } }
        LaunchedEffect(Unit) { withFrameNanos { }; try { focus.requestFocus() } catch (e: Exception) {} }
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Color(0xB3000000)).pointerInput(Unit) { detectTapGestures { close() } }) {
            Column(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 44.dp).clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFF1A1A1F)).pointerInput(Unit) { detectTapGestures {} }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    icon?.let { Image(it, null, Modifier.size(28.dp)); Spacer(Modifier.width(10.dp)) }
                    Text(who, Modifier.weight(1f), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("✕", Modifier.clickable { close() }.padding(8.dp), color = Color(0xFF9A9AA3), fontSize = 16.sp)
                }
                if (message.isNotBlank()) Text(
                    message, Modifier.clip(RoundedCornerShape(4.dp, 20.dp, 20.dp, 20.dp)).background(Color(0xFF2B2B32)).padding(horizontal = 14.dp, vertical = 10.dp),
                    color = Color.White, fontSize = 14.sp, maxLines = 5,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicTextField(
                        text, { text = it; failed = false }, cursorBrush = SolidColor(LocalAccent.current), textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }), maxLines = 4,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(Color(0xFF0C0C0F)).padding(horizontal = 18.dp, vertical = 15.dp).focusRequester(focus),
                        decorationBox = { field -> if (text.isEmpty()) Text("Reply", color = Color(0xFF77777F), fontSize = 16.sp); field() },
                    )
                    Spacer(Modifier.width(8.dp))
                    val accent = LocalAccent.current
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(52.dp).clip(CircleShape).background(if (text.isBlank()) Color(0xFF2B2B32) else accent).clickable { send() }
                            .semantics { contentDescription = "Send" },
                        contentAlignment = Alignment.Center,
                    ) { Text("➤", color = if (text.isBlank()) Color(0xFF77777F) else onColor(accent), fontSize = 20.sp) }
                }
                if (failed) Text("Could not send. The message may be gone; open the app instead.", color = Color(0xFFFF7B72), fontSize = 12.sp)
            }
        }
    }
}
