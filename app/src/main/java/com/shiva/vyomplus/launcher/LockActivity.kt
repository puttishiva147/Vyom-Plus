package com.shiva.vyomplus.launcher

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The Vyom+ lock screen, shown above Android's own lock. It never replaces the phone's security:
 * swiping up hands over to the system PIN or fingerprint.
 */
class LockActivity : ComponentActivity() {
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { finish() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        enableEdgeToEdge()
        ContextCompat.registerReceiver(this, unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            VyomPlusTheme {
                val torch = remember { Torch(this) }
                DisposableEffect(Unit) { torch.start(); onDispose { torch.stop() } }
                val config = LockStore.load(this)
                val screen = resources.displayMetrics
                val layers = remember(LockStore.revision) { LockStore.layers(this, config, screen.widthPixels, screen.heightPixels) }
                BackHandler { unlock {} }
                var pulled by remember { mutableFloatStateOf(0f) }
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { pulled = 0f },
                            onDragEnd = { if (pulled < -90.dp.toPx()) unlock {}; pulled = 0f },
                            onDragCancel = { pulled = 0f },
                        ) { change, amount -> change.consume(); pulled += amount }
                    }.graphicsLayer { translationY = (pulled * .35f).coerceAtMost(0f) }
                ) {
                    LockFace(config, layers.first.asImageBitmap(), layers.second?.asImageBitmap(), torchOn = torch.on) { shortcut ->
                        when (shortcut) {
                            "torch" -> if (torch.available) torch.toggle()
                            "camera" -> start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE))
                            else -> unlock { packageManager.getLaunchIntentForPackage(shortcut)?.let(::start) }
                        }
                    }
                }
            }
        }
    }

    private fun start(intent: Intent) {
        try { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast(this, "Cannot open that") }
    }

    private fun unlock(then: () -> Unit) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) { then(); finish(); return }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { then(); finish() }
        })
    }

    override fun onDestroy() { unregisterReceiver(unlocked); super.onDestroy() }
}

/** One drawing of the lock screen, used both on the phone and as the preview in Settings. */
@Composable
fun LockFace(
    config: LockConfig, back: androidx.compose.ui.graphics.ImageBitmap, front: androidx.compose.ui.graphics.ImageBitmap?,
    torchOn: Boolean = false, preview: Boolean = false, onShortcut: (String) -> Unit = {},
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val width = maxWidth
        val height = maxHeight
        val ink = if (config.color == 0) Color.White else Color(config.color)
        Image(back, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Column(
            Modifier.fillMaxWidth().padding(top = height * (config.top / 100f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)),
                color = ink.copy(alpha = .9f), fontSize = fontOf(width * .046f), fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(height * .008f))
            LockClock(config, Date(now), width, ink)
        }
        // The foreground is drawn over the clock: that is the depth effect.
        if (front != null) Image(front, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (config.dim > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = config.dim / 100f)))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = width * .09f, vertical = height * .04f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (config.text.isNotBlank()) Text(config.text, color = Color.White, fontSize = fontOf(width * .04f), textAlign = TextAlign.Center)
            Spacer(Modifier.height(height * .015f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Shortcut(config.left, width * .14f, torchOn, preview, onShortcut)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Swipe up to unlock", color = Color.White.copy(alpha = .8f), fontSize = fontOf(width * .03f))
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.width(width * .25f).height(4.dp).clip(CircleShape).background(Color.White))
                }
                Shortcut(config.right, width * .14f, torchOn, preview, onShortcut)
            }
        }
    }
}

@Composable
private fun fontOf(size: Dp) = with(LocalDensity.current) { size.toSp() }

@Composable
private fun LockClock(config: LockConfig, time: Date, width: Dp, ink: Color) {
    fun part(pattern: String) = SimpleDateFormat(pattern, Locale.getDefault()).format(time)
    val hours = part(if (LP.h24) "HH" else "h")
    val minutes = part("mm")
    val line = "$hours:$minutes"
    val unit = width * (config.size / 100f)
    val condensed = FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD))
    @Composable
    fun digits(text: String, size: Float, weight: FontWeight, family: FontFamily, modifier: Modifier = Modifier, style: TextStyle = TextStyle.Default) {
        val font = fontOf(unit * size)
        Text(text, modifier, color = ink, fontSize = font, lineHeight = font, fontWeight = weight, fontFamily = family, style = style, maxLines = 1, softWrap = false)
    }
    when (config.clock) {
        0 -> digits(line, .29f, FontWeight.Thin, FontFamily.SansSerif)
        1 -> Box(Modifier.height(unit * .46f), contentAlignment = Alignment.TopCenter) {
            digits(line, .27f, FontWeight.Bold, condensed, Modifier.graphicsLayer { scaleY = 1.55f; transformOrigin = TransformOrigin(.5f, 0f) })
        }
        2 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            digits(part(if (LP.h24) "HH" else "hh"), .28f, FontWeight.Black, FontFamily.SansSerif)
            digits(minutes, .28f, FontWeight.Light, FontFamily.SansSerif)
        }
        3 -> digits(line, .28f, FontWeight.Normal, FontFamily.Serif)
        4 -> DotText(line, unit * .03f, ink, ink, true)
        5 -> digits(line, .28f, FontWeight.Black, FontFamily.SansSerif)
        else -> digits(line, .29f, FontWeight.Bold, FontFamily.SansSerif,
            style = TextStyle(drawStyle = Stroke(width = with(LocalDensity.current) { (unit * .006f).toPx() })))
    }
}

@Composable
private fun Shortcut(key: String, size: Dp, torchOn: Boolean, preview: Boolean, onShortcut: (String) -> Unit) {
    if (key.isEmpty()) { Spacer(Modifier.size(size)); return }
    val ctx = LocalContext.current
    val on = key == "torch" && torchOn
    Box(
        Modifier.size(size).clip(CircleShape).background(if (on) Color.White else Color(0x73000000))
            .border(1.dp, Color.White.copy(alpha = .25f), CircleShape).clickable(enabled = !preview) { onShortcut(key) },
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (on) Color.Black else Color.White
        when (key) {
            "torch" -> VIcon("torch", ink, size * .48f)
            "camera" -> VIcon("camera", ink, size * .5f)
            else -> {
                val icon = remember(key) {
                    try {
                        val d = ctx.packageManager.getApplicationIcon(key)
                        val b = android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
                        d.setBounds(0, 0, 144, 144); d.draw(android.graphics.Canvas(b)); b.asImageBitmap()
                    } catch (e: Exception) { null }
                }
                if (icon != null) Image(icon, null, Modifier.size(size * .66f).clip(CircleShape)) else VIcon("apps", ink, size * .45f)
            }
        }
    }
}
