package com.shiva.vyomplus.launcher

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        val shake = remember { Animatable(0f) }
        LaunchedEffect(error) {
            if (error.isNotBlank() && LP.keypadAnim) { shake.snapTo(26f); shake.animateTo(0f, spring(.2f, 900f)) }
        }
        val enter = remember { Animatable(if (LP.keypadAnim) 0f else 1f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        Row(Modifier.height(14.dp).graphicsLayer { translationX = shake.value }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(maxDigits) { i ->
                val filled = i < value.length
                val dot by animateDpAsState(if (filled) 13.dp else 9.dp, if (LP.keypadAnim) spring(.35f, 500f) else snap(), label = "dot")
                Box(Modifier.size(dot).clip(CircleShape).background(if (filled) accent else Color.Transparent).border(1.dp, if (filled) accent else Vx.Dim, CircleShape))
            }
        }
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) { if (error.isNotBlank()) Text(error, color = Color(0xFFFF7B72), fontSize = 11.sp) }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "finger", "0", "back").chunked(3).forEachIndexed { line, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 22.dp), modifier = Modifier.padding(vertical = 5.dp).graphicsLayer {
                // The rows rise one after another.
                val seen = ((enter.value - line * .13f) / .6f).coerceIn(0f, 1f)
                alpha = seen
                translationY = (1f - seen) * 40.dp.toPx()
            }) {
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
    val scale by animateFloatAsState(if (pressed && LP.keypadAnim) .84f else 1f, spring(.4f, 600f), label = "key")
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

/**
 * Wrong PINs are counted on the phone, so closing or restarting the launcher does not reset them. The pause is
 * measured with the time since boot, which changing the clock cannot shorten.
 */
private object PinGuard {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("vyomplus_security", android.content.Context.MODE_PRIVATE)

    fun secondsLeft(ctx: android.content.Context): Long {
        val p = prefs(ctx)
        val length = p.getLong("pause_ms", 0)
        if (length <= 0) return 0
        val now = android.os.SystemClock.elapsedRealtime()
        var from = p.getLong("pause_from", now)
        // After a restart the clock starts again, and so does the pause.
        if (now < from) { from = now; p.edit().putLong("pause_from", now).apply() }
        return ((from + length - now + 999) / 1000).coerceAtLeast(0)
    }
    fun miss(ctx: android.content.Context) {
        val wrong = prefs(ctx).getInt("wrong", 0) + 1
        prefs(ctx).edit().putInt("wrong", wrong).putLong("pause_ms", pinPauseMs(wrong))
            .putLong("pause_from", android.os.SystemClock.elapsedRealtime()).commit()
    }
    fun clear(ctx: android.content.Context) { prefs(ctx).edit().remove("wrong").remove("pause_ms").remove("pause_from").apply() }
}

/** The passcode pad shown on the Vyom+ lock screen itself. It lives in a service window, so no dialog. */
@Composable
fun LockPinPad(onCancel: () -> Unit, onVerified: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val length = remember { LockPinVault.length(ctx) }
    val legacy = remember { !LockPinVault.lengthKnown(ctx) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var signing by remember { mutableStateOf(SignatureVault.configured(ctx)) }
    fun submitSignature(tried: SignatureMatch.Trace?) {
        val wait = PinGuard.secondsLeft(ctx)
        if (wait > 0) error = "Try again in $wait seconds"
        else if (tried != null && SignatureVault.verify(ctx, tried)) { PinGuard.clear(ctx); onVerified() }
        else { PinGuard.miss(ctx); error = "That did not match" }
    }
    fun submit(typed: String) {
        if (busy) return
        val wait = PinGuard.secondsLeft(ctx)
        if (wait > 0) { error = "Try again in $wait seconds"; pin = ""; return }
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { LockPinVault.verify(ctx, typed) }
            busy = false
            if (ok) { PinGuard.clear(ctx); onVerified() } else { PinGuard.miss(ctx); pin = ""; error = "Incorrect PIN" }
        }
    }
    Box(Modifier.fillMaxSize().background(Vx.Graphite), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (signing) {
                SignatureUnlock("Unlock", error, onStart = { error = "" }, onTry = ::submitSignature)
                Spacer(Modifier.height(10.dp))
                SmallButton("Use passcode") { signing = false; error = "" }
            } else PinKeypad(
                value = pin,
                onValueChange = { if (!busy) { pin = it; error = ""; if (it.length == length && !legacy) submit(it) } },
                title = "Unlock",
                subtitle = if (busy) "Checking…" else "Enter your lock screen passcode",
                error = error, maxDigits = length,
            )
            if (legacy && !signing) SmallButton("Unlock") { submit(pin) }
            Spacer(Modifier.height(14.dp))
            Text("Back", color = Vx.Dim, fontSize = 13.sp, fontFamily = Vx.font, modifier = Modifier.clickable(onClick = onCancel).padding(12.dp))
        }
    }
}

/**
 * The Vyom+ lock. It opens with the thing being unlocked and the fingerprint; the number pad only appears
 * when asked for. With no PIN yet, it creates one.
 */
@Composable
fun PinLockScreen(title: String, onDismiss: () -> Unit, onVerified: () -> Unit, allowSignature: Boolean = true, header: (@Composable () -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val configured = remember { VyomPinVault.configured(ctx) }
    var pad by remember { mutableStateOf(!configured) }
    var pin by remember { mutableStateOf("") }
    var first by remember { mutableStateOf<String?>(null) } // creating: the PIN waiting to be repeated
    var newLength by remember { mutableIntStateOf(4) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val length = if (configured) remember { VyomPinVault.length(ctx) } else newLength
    val legacy = configured && remember { !VyomPinVault.lengthKnown(ctx) }
    val fingerprint = rememberFingerprint(if (configured) onVerified else null) { pad = true }
    LaunchedEffect(Unit) { withFrameNanos { }; fingerprint?.invoke() }
    var signing by remember { mutableStateOf(allowSignature && SignatureVault.configured(ctx)) }

    fun submitSignature(tried: SignatureMatch.Trace?) {
        val wait = PinGuard.secondsLeft(ctx)
        if (wait > 0) error = "Try again in $wait seconds"
        else if (tried != null && SignatureVault.verify(ctx, tried)) { PinGuard.clear(ctx); onVerified() }
        else { PinGuard.miss(ctx); error = "That did not match" }
    }

    fun submit(typed: String) {
        if (busy) return
        if (!configured) {
            when (first) {
                null -> { first = typed; pin = "" }
                typed -> {
                    busy = true
                    scope.launch {
                        val same = withContext(Dispatchers.Default) { LockPinVault.verify(ctx, typed) }
                        val saved = !same && withContext(Dispatchers.Default) { VyomPinVault.set(ctx, typed) }
                        busy = false
                        if (saved) onVerified() else { error = if (same) "Use a different one from your lock screen passcode" else "Could not save the PIN"; first = null; pin = "" }
                    }
                }
                else -> { first = null; pin = ""; error = "PINs did not match. Start again." }
            }
            return
        }
        val wait = PinGuard.secondsLeft(ctx)
        if (wait > 0) { error = "Try again in $wait seconds"; pin = ""; return }
        busy = true
        // Hashing is deliberately slow, so it runs off the screen's thread and the last dot fills at once.
        scope.launch {
            val ok = withContext(Dispatchers.Default) { VyomPinVault.verify(ctx, typed) }
            busy = false
            if (ok) { PinGuard.clear(ctx); onVerified() } else { PinGuard.miss(ctx); pin = ""; error = "Incorrect PIN" }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
    ) {
        val accent = LocalAccent.current
        val glow = accent.copy(alpha = .18f)
        val dots = Vx.Ivory.copy(alpha = .05f)
        Box(
            Modifier.fillMaxSize().background(Vx.Graphite).drawBehind {
                drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(size.width / 2, size.height * .3f), size.width * .95f))
                val pitch = 26.dp.toPx()
                var y = pitch / 2
                while (y < size.height) {
                    var x = pitch / 2
                    while (x < size.width) { drawCircle(dots, 2.dp.toPx(), Offset(x, y)); x += pitch }
                    y += pitch
                }
            }
        ) {
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (header != null) header()
                else VyomFolderArt("security", accent, if (pad || signing) 64.dp else 112.dp, RoundedCornerShape(30.dp))
                Spacer(Modifier.height(14.dp))
                if (signing) {
                    SignatureUnlock(title, error, onStart = { error = "" }, onTry = ::submitSignature)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (fingerprint != null) SmallButton("Fingerprint") { fingerprint() }
                        SmallButton("Use passcode") { signing = false; pad = true; error = "" }
                    }
                } else if (!pad) {
                    Text(title, color = Vx.Ivory, fontSize = 20.sp, fontWeight = FontWeight.Light, fontFamily = Vx.font, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text("Locked", color = Vx.Dim, fontSize = 12.sp, fontFamily = Vx.font)
                    if (fingerprint != null) {
                        Spacer(Modifier.height(72.dp))
                        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                            if (LP.keypadAnim) {
                                val ring = LocalAccent.current
                                val wave by rememberInfiniteTransition(label = "finger").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearOutSlowInEasing)), label = "wave")
                                Canvas(Modifier.fillMaxSize()) {
                                    for (k in 0..1) {
                                        val at = (wave + k * .5f) % 1f
                                        drawCircle(ring.copy(alpha = (1f - at) * .55f), size.minDimension * (.3f + at * .2f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                                    }
                                }
                            }
                            Key("finger", 84.dp) { fingerprint() }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Touch to use fingerprint", color = Vx.Dim, fontSize = 11.sp, fontFamily = Vx.font)
                    }
                    Spacer(Modifier.height(48.dp))
                    SmallButton("Use passcode") { pad = true }
                } else {
                    if (!configured && first == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(4, 6).forEach { n -> VxButton("$n digits", accent = newLength == n) { newLength = n; pin = "" } }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    PinKeypad(
                        value = pin,
                        onValueChange = { if (!busy) { pin = it; error = ""; if (it.length == length && !legacy) submit(it) } },
                        title = title,
                        subtitle = when { busy -> "Checking…"; configured -> "Enter your passcode"; first == null -> "Create a passcode"; else -> "Enter it again" },
                        error = error, compact = false, maxDigits = length, onBiometric = if (configured) onVerified else null,
                    )
                    // A PIN saved by an early version has no recorded length, so it needs a button.
                    if (legacy) SmallButton("Unlock") { submit(pin) }
                }
                Spacer(Modifier.height(14.dp))
                Text("Cancel", color = Vx.Dim, fontSize = 13.sp, fontFamily = Vx.font, modifier = Modifier.clickable(onClick = onDismiss).padding(12.dp))
            }
        }
    }
}

@Composable
private fun SmallButton(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(Modifier.clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp)) {
        Text(label, color = Vx.Ivory, fontSize = 12.sp, fontFamily = Vx.font)
    }
}

@Composable
fun PinPrompt(title: String, onDismiss: () -> Unit, allowSignature: Boolean = true, onVerified: () -> Unit) =
    PinLockScreen(title, onDismiss, onVerified, allowSignature = allowSignature)

@Composable
fun ProtectedAppLaunchDialog(repo: AppRepo, app: AppInfo, onDismiss: () -> Unit, onLaunched: () -> Unit) {
    val ctx = LocalContext.current
    PinLockScreen(
        repo.label(app), onDismiss,
        onVerified = { if (repo.launch(app.pkg)) { onDismiss(); onLaunched() } else toast(ctx, "Cannot open ${app.label}") },
    ) { AppIcon(repo, app.pkg, 72.dp) }
}

/** Returns a function that shows the system fingerprint prompt, or null where there is none to offer. */
@Composable
private fun rememberFingerprint(onSuccess: (() -> Unit)?, onUsePin: () -> Unit = {}): (() -> Unit)? {
    val ctx = LocalContext.current
    val latest by rememberUpdatedState(onSuccess)
    val usePin by rememberUpdatedState(onUsePin)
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
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    if (code == androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON) usePin()
                }
            },
        )
        prompt.authenticate(
            androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                .setTitle("Verify it's you")
                .setNegativeButtonText("Use passcode")
                .setAllowedAuthenticators(strong)
                .build()
        )
    }
}

/** Creates the lock screen's own passcode, typed twice. It may not be the privacy PIN. */
@Composable
fun LockPasscodeSetup(onSaved: () -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var length by remember { mutableIntStateOf(4) }
    var pin by remember { mutableStateOf("") }
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun submit(typed: String) {
        when (first) {
            null -> {
                busy = true
                scope.launch {
                    val same = withContext(Dispatchers.Default) { VyomPinVault.verify(ctx, typed) }
                    busy = false
                    pin = ""
                    if (same) error = "Choose one that is not your privacy PIN" else first = typed
                }
            }
            typed -> {
                busy = true
                scope.launch {
                    val saved = withContext(Dispatchers.Default) { LockPinVault.set(ctx, typed) }
                    busy = false
                    if (saved) onSaved() else { error = "Could not save the passcode"; first = null; pin = "" }
                }
            }
            else -> { first = null; pin = ""; error = "They did not match. Start again." }
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (first == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 6).forEach { n -> VxButton("$n digits", accent = length == n) { length = n; pin = "" } }
        }
        PinKeypad(
            value = pin,
            onValueChange = { if (!busy) { pin = it; error = ""; if (it.length == length) submit(it) } },
            title = "Lock screen passcode", subtitle = when { busy -> "Checking…"; first == null -> "Create a new one"; else -> "Enter it again" },
            error = error, compact = true, maxDigits = length,
        )
        VxButton("Cancel") { onCancel() }
    }
}
