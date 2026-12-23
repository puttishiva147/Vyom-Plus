package com.shiva.vyomplus.launcher

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val KEYPAD_STYLES = listOf("Circle", "Rounded square", "Glass", "Minimal")
private val LETTERS = mapOf("2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ")

/** The numeric keypad used everywhere a PIN is typed. It only collects digits; checking stays with [VyomPinVault]. */
@Composable
fun PinKeypad(
    value: String,
    onValueChange: (String) -> Unit,
    title: String,
    subtitle: String,
    error: String = "",
    compact: Boolean = false,
    maxDigits: Int = 8,
    onBiometric: (() -> Unit)? = null,
) {
    val fingerprint = rememberFingerprint(onBiometric)
    val accent = LocalAccent.current
    val keySize = if (compact) 58.dp else 70.dp
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title.lowercase().replaceFirstChar { it.uppercase() }, color = Vx.Ivory, fontSize = if (compact) 15.sp else 18.sp, fontWeight = FontWeight.Light, fontFamily = FontFamily.SansSerif)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Vx.Dim, fontSize = 11.sp, fontFamily = FontFamily.SansSerif, textAlign = TextAlign.Center)
        Spacer(Modifier.height(if (compact) 14.dp else 22.dp))
        Row(Modifier.height(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(maxDigits) { i ->
                val filled = i < value.length
                val dot by animateDpAsState(if (filled) 12.dp else 9.dp, label = "dot")
                Box(Modifier.size(dot).clip(CircleShape).background(if (filled) accent else Color.Transparent).border(1.dp, if (filled) accent else Vx.Dim, CircleShape))
            }
        }
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) { if (error.isNotBlank()) Text(error, color = Color(0xFFFF7B72), fontSize = 11.sp) }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "finger", "0", "back").chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 22.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                row.forEach { key ->
                    if (key == "finger" && fingerprint == null) Spacer(Modifier.size(keySize))
                    else Key(key, keySize) {
                        when (key) {
                            "back" -> if (value.isNotEmpty()) onValueChange(value.dropLast(1))
                            "finger" -> fingerprint?.invoke()
                            else -> if (value.length < maxDigits) onValueChange(value + key)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(key: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && LP.keypadAnim) .9f else 1f, label = "key")
    val buzz = rememberBuzz()
    val action = key == "finger" || key == "back"
    val style = LP.keypadStyle
    val shape = if (style == 1) RoundedCornerShape(size * .3f) else CircleShape
    val base = if (LP.keypadColor != 0) Color(LP.keypadColor) else Vx.Ivory
    val strength = LP.keypadAlpha / 100f
    val plain = action || style == 3
    val fill = when {
        pressed -> Modifier.background(base.copy(alpha = .28f))
        plain -> Modifier
        style == 2 -> Modifier.background(Brush.verticalGradient(listOf(base.copy(alpha = .30f * strength), base.copy(alpha = .06f * strength))))
        else -> Modifier.background(base.copy(alpha = .13f * strength))
    }
    val edge = if (!plain && LP.keypadBorder) Modifier.border(1.dp, base.copy(alpha = if (style == 2) .38f else .2f), shape) else Modifier
    Box(
        Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).then(fill).then(edge)
            .clickable(press, indication = null) { buzz(); onClick() }
            .semantics { contentDescription = when (key) { "back" -> "Delete"; "finger" -> "Use fingerprint"; else -> key } },
        contentAlignment = Alignment.Center,
    ) {
        when (key) {
            "back" -> Canvas(Modifier.size(26.dp)) {
                val w = this.size.width; val h = this.size.height; val s = w * .07f
                fun line(a: Float, b: Float, c: Float, d: Float) = drawLine(base, Offset(a * w, b * h), Offset(c * w, d * h), s, StrokeCap.Round)
                line(.05f, .5f, .3f, .24f); line(.05f, .5f, .3f, .76f); line(.3f, .24f, .95f, .24f); line(.3f, .76f, .95f, .76f); line(.95f, .24f, .95f, .76f)
                line(.48f, .38f, .72f, .62f); line(.72f, .38f, .48f, .62f)
            }
            "finger" -> Canvas(Modifier.size(28.dp)) {
                val w = this.size.width; val s = androidx.compose.ui.graphics.drawscope.Stroke(w * .06f, cap = StrokeCap.Round)
                listOf(.46f to 270f, .32f to 250f, .18f to 230f).forEach { (r, sweep) ->
                    drawArc(base, 140f, sweep, false, Offset(w * (.5f - r), w * (.5f - r)), androidx.compose.ui.geometry.Size(w * r * 2, w * r * 2), style = s)
                }
                drawLine(base, Offset(w * .5f, w * .45f), Offset(w * .5f, w * .7f), w * .06f, StrokeCap.Round)
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(key, color = base, fontSize = (size.value * .38f).sp, fontWeight = FontWeight.Light, fontFamily = FontFamily.SansSerif, lineHeight = (size.value * .42f).sp)
                if (LP.keypadLetters && style != 3) Text(LETTERS[key].orEmpty(), color = base.copy(alpha = .55f), fontSize = 8.sp, letterSpacing = 1.5.sp, lineHeight = 9.sp)
            }
        }
    }
}

/** Wrong PINs are counted while the launcher is running; after five, typing pauses for 30 seconds. */
private object PinGuard {
    var wrong = 0
    var waitUntil = 0L
    fun secondsLeft() = ((waitUntil - android.os.SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)
    fun miss() { if (++wrong >= 5) { wrong = 0; waitUntil = android.os.SystemClock.elapsedRealtime() + 30_000 } }
}

/** The full-screen Vyom+ lock: time, what is being unlocked and the keypad. */
@Composable
fun PinLockScreen(title: String, onDismiss: () -> Unit, onVerified: () -> Unit, header: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val length = remember { VyomPinVault.length(ctx) }
    fun check() {
        val wait = PinGuard.secondsLeft()
        if (wait > 0) { error = "Try again in $wait seconds"; pin = ""; return }
        if (VyomPinVault.verify(ctx, pin)) { PinGuard.wrong = 0; onVerified() }
        else { PinGuard.miss(); pin = ""; error = "Incorrect PIN" }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Vx.Panel, Vx.Graphite))).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(SimpleDateFormat(if (LP.h24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now)), color = Vx.Ivory, fontSize = 56.sp, fontWeight = FontWeight.Thin, fontFamily = FontFamily.SansSerif)
            Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)), color = Vx.Dim, fontSize = 13.sp, fontFamily = FontFamily.SansSerif)
            Spacer(Modifier.height(20.dp))
            header()
            PinKeypad(
                value = pin, onValueChange = { pin = it; error = ""; if (it.length == length) check() },
                title = title, subtitle = "Enter your Vyom+ PIN", error = error, compact = true, maxDigits = length, onBiometric = onVerified,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDismiss) { Text("CANCEL", color = Vx.Dim) }
                TextButton(onClick = { check() }) { Text("UNLOCK", color = LocalAccent.current) }
            }
        }
    }
}

@Composable
fun PinPrompt(title: String, onDismiss: () -> Unit, onVerified: () -> Unit) = PinLockScreen(title, onDismiss, onVerified)

@Composable
fun ProtectedAppLaunchDialog(repo: AppRepo, app: AppInfo, onDismiss: () -> Unit, onLaunched: () -> Unit) {
    val ctx = LocalContext.current
    PinLockScreen(
        repo.label(app), onDismiss,
        onVerified = { if (repo.launch(app.pkg)) { onDismiss(); onLaunched() } else toast(ctx, "Cannot open ${app.label}") },
    ) { AppIcon(repo, app.pkg, 56.dp); Spacer(Modifier.height(8.dp)) }
}

/** Returns a function that shows the system fingerprint prompt, or null where there is none to offer. */
@Composable
private fun rememberFingerprint(onSuccess: (() -> Unit)?): (() -> Unit)? {
    val ctx = LocalContext.current
    val latest by rememberUpdatedState(onSuccess)
    val strong = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
    val activity = remember(ctx) {
        generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<androidx.fragment.app.FragmentActivity>().firstOrNull()
    }
    val available = remember {
        androidx.biometric.BiometricManager.from(ctx).canAuthenticate(strong) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
    }
    if (onSuccess == null || activity == null || !available) return null
    return {
        val prompt = androidx.biometric.BiometricPrompt(
            activity, { command -> activity.runOnUiThread(command) },
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { latest?.invoke() }
            },
        )
        prompt.authenticate(
            androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                .setTitle("Verify it's you")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(strong)
                .build()
        )
    }
}
