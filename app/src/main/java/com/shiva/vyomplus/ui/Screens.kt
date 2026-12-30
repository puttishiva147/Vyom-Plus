package com.shiva.vyomplus.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.shiva.vyomplus.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- shared pieces
// The remote screens use an ordinary, rounded look so that they read at a glance.

@Composable
fun Say(text: String, size: Int = 14, color: Color = Vx.Ivory, bold: Boolean = false, modifier: Modifier = Modifier, center: Boolean = false, lines: Int = Int.MAX_VALUE) {
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = if (center) TextAlign.Center else null, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** The few line icons these screens need, drawn on a 24 x 24 grid. */
@Composable
fun Ico(kind: String, color: Color = Vx.Ivory, size: Dp = 24.dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.width / 24f
        val line = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        fun stroke(vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u) }, color, style = line)
        fun fill(vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u); close() }, color)
        fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
            drawRoundRect(color, o(x, y), Size(w * u, h * u), androidx.compose.ui.geometry.CornerRadius(r * u), style = line)
        fun speaker() { fill(3f, 9f, 7f, 9f, 12f, 5f, 12f, 19f, 7f, 15f, 3f, 15f) }
        fun arc(r: Float, cx: Float, cy: Float, from: Float, sweep: Float) =
            drawArc(color, from, sweep, false, o(cx - r, cy - r), Size(r * 2 * u, r * 2 * u), style = line)
        when (kind) {
            "back" -> { stroke(10f, 6f, 4f, 12f, 10f, 18f); stroke(4f, 12f, 20f, 12f) }
            "close" -> { stroke(6f, 6f, 18f, 18f); stroke(18f, 6f, 6f, 18f) }
            "home" -> { stroke(3f, 11f, 12f, 4f, 21f, 11f); stroke(6f, 10f, 6f, 20f, 18f, 20f, 18f, 10f) }
            "mic" -> { box(9f, 3f, 6f, 11f, 3f); arc(7f, 12f, 11f, 0f, 180f); stroke(12f, 18f, 12f, 21f) }
            "power" -> { arc(8f, 12f, 13f, -55f, 290f); stroke(12f, 3f, 12f, 11f) }
            "up" -> stroke(6f, 15f, 12f, 9f, 18f, 15f)
            "down" -> stroke(6f, 9f, 12f, 15f, 18f, 9f)
            "left" -> stroke(15f, 6f, 9f, 12f, 15f, 18f)
            "right" -> stroke(9f, 6f, 15f, 12f, 9f, 18f)
            "plus" -> { stroke(5f, 12f, 19f, 12f); stroke(12f, 5f, 12f, 19f) }
            "minus" -> stroke(5f, 12f, 19f, 12f)
            "mute" -> { speaker(); stroke(16f, 9f, 22f, 15f); stroke(22f, 9f, 16f, 15f) }
            "playpause" -> { fill(3f, 5f, 13f, 12f, 3f, 19f); stroke(17f, 6f, 17f, 18f); stroke(21f, 6f, 21f, 18f) }
            "previous" -> { fill(19f, 5f, 8f, 12f, 19f, 19f); stroke(5f, 5f, 5f, 19f) }
            "next" -> { fill(5f, 5f, 16f, 12f, 5f, 19f); stroke(19f, 5f, 19f, 19f) }
            "remote" -> { box(7f, 2f, 10f, 20f, 4f); drawCircle(color, 2.4f * u, o(12f, 8f)); drawCircle(color, 1.1f * u, o(12f, 14f)); drawCircle(color, 1.1f * u, o(12f, 18f)) }
            "keys" -> { box(2f, 6f, 20f, 12f, 3f); for (x in listOf(6f, 10f, 14f, 18f)) drawCircle(color, 1f * u, o(x, 10f)); stroke(8f, 14f, 16f, 14f) }
            "tv" -> { box(2f, 4f, 20f, 13f, 2f); stroke(8f, 21f, 16f, 21f) }
        }
    }
}

/** A round key. Holding it repeats when [repeat] is set. */
@Composable
private fun Key(icon: String, label: String, size: Dp = 60.dp, fill: Color = Vx.Panel, ink: Color = Vx.Ivory, repeat: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(fill).semantics { contentDescription = label }.press(repeat, onClick), contentAlignment = Alignment.Center) {
        Ico(icon, ink, if (size < 56.dp) 22.dp else 26.dp)
    }
}

/** Tap with a small buzz; with [repeat], keeps going while held. */
@Composable
private fun Modifier.press(repeat: Boolean, onClick: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val latest by rememberUpdatedState(onClick)
    val scope = rememberCoroutineScope()
    return pointerInput(repeat) {
        detectTapGestures(onPress = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            latest()
            if (repeat) {
                val job = scope.launch { delay(450); while (true) { latest(); delay(160) } }
                tryAwaitRelease()
                job.cancel()
            }
        })
    }
}

@Composable
private fun Segments(options: List<String>, selected: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    Row(modifier.clip(CircleShape).background(Vx.Panel).padding(4.dp)) {
        options.forEachIndexed { i, label ->
            Box(Modifier.weight(1f).clip(CircleShape).background(if (i == selected) Vx.Ember else Color.Transparent).clickable { pick(i) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Say(tr(label), 13, if (i == selected) onColor(Vx.Ember) else Vx.Dim, bold = i == selected, lines = 1)
            }
        }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Vx.Panel).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
private fun Wide(label: String, modifier: Modifier = Modifier, accent: Boolean = false, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(if (accent) Vx.Ember else Vx.Ghost).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Say(label, 15, if (accent) onColor(Vx.Ember) else Vx.Ivory, bold = true, lines = 1)
    }
}

@Composable
private fun Field(value: String, hint: String, modifier: Modifier = Modifier.fillMaxWidth(), set: (String) -> Unit) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Vx.Ghost).padding(16.dp)) {
        if (value.isEmpty()) Say(hint, 15, Vx.Dim, lines = 1)
        BasicTextField(value, set, singleLine = true, cursorBrush = SolidColor(Vx.Ember), modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(color = Vx.Ivory, fontSize = 17.sp))
    }
}

// ---------------------------------------------------------------- remote

@Composable
fun RemoteScreen(vm: VyomViewModel, onVoice: () -> Unit) {
    val ui by vm.ui.collectAsState()
    var mode by remember { mutableStateOf(0) } // 0 buttons, 1 swipe, 2 mouse
    // The pointer needs the VYOM app on the TV; without it the tab says so.
    val modes = listOf("Buttons", "Swipe", "Mouse")
    if (mode >= modes.size) mode = 0
    fun key(k: String) = vm.send("key", "k" to k, label = k.replaceFirstChar { it.uppercase() })

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Key("power", "Power", 48.dp, ink = Color(0xFFFF6B5E)) { vm.send("off", label = "Power") }
            Spacer(Modifier.width(14.dp))
            Segments(modes, mode, Modifier.weight(1f)) { mode = it }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (mode == 0) DPad(minOf(maxWidth, maxHeight), ::key)
            else if (mode == 2 && ui.pairing == null) Say(tr("The mouse needs the Vyom app on the TV. Pair it in the TV tab under \"Vyom TV app\"."), 15, Vx.Dim, center = true)
            else TouchPad(vm, pointer = mode == 2, ::key)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Key("back", "Back") { vm.send("global", "a" to "back", label = "Back") }
            Key("mic", "Voice", 72.dp, Vx.Ember, onColor(Vx.Ember), onClick = onVoice)
            Key("home", "Home") { vm.send("global", "a" to "home", label = "Home") }
        }
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Vx.Panel).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Key("minus", "Volume down", 54.dp, repeat = true) { vm.send("vol", "d" to "down", label = "Volume down") }
            Say("VOL", 12, Vx.Dim, bold = true)
            Key("mute", "Mute", 54.dp) { vm.send("vol", "d" to "mute", label = "Mute") }
            Say("     ", 12)
            Key("plus", "Volume up", 54.dp, repeat = true) { vm.send("vol", "d" to "up", label = "Volume up") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Key("previous", "Previous", 52.dp) { vm.send("media", "a" to "previous", label = "Previous") }
            Key("playpause", "Play / pause", 52.dp) { vm.send("media", "a" to "toggle", label = "Play / pause") }
            Key("next", "Next", 52.dp) { vm.send("media", "a" to "next", label = "Next") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("YouTube" to "youtube", "Netflix" to "netflix", "Prime" to "prime video", "Hotstar" to "hotstar").forEach { (name, app) ->
                Box(Modifier.weight(1f).clip(CircleShape).background(Vx.Panel).clickable { vm.send("open", "q" to app, label = name) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Say(name, 12, bold = true, lines = 1)
                }
            }
        }
    }
}

@Composable
private fun DPad(size: Dp, key: (String) -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(Vx.Panel)) {
        @Composable
        fun BoxScope.arrow(k: String, at: Alignment) {
            val across = k == "up" || k == "down"
            Box(Modifier.align(at).size(if (across) size * .46f else size * .29f, if (across) size * .29f else size * .46f).press(true) { key(k) }, contentAlignment = Alignment.Center) {
                Ico(k, Vx.Ivory, 34.dp)
            }
        }
        arrow("up", Alignment.TopCenter)
        arrow("down", Alignment.BottomCenter)
        arrow("left", Alignment.CenterStart)
        arrow("right", Alignment.CenterEnd)
        Box(Modifier.align(Alignment.Center).size(size * .38f).clip(CircleShape).background(Vx.Ghost).border(2.dp, Vx.Ember, CircleShape).press(false) { key("ok") }, contentAlignment = Alignment.Center) {
            Say("OK", 22, bold = true)
        }
    }
}

@Composable
private fun TouchPad(vm: VyomViewModel, pointer: Boolean, key: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(Vx.Panel)
            .pointerInput(pointer) {
                detectTapGestures(
                    onTap = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.send(if (pointer) "tap" else "key", "k" to "ok", label = "OK") },
                    onLongPress = { vm.send("long", label = "Long press") },
                )
            }
            .pointerInput(pointer) {
                var x = 0f
                var y = 0f
                var moved = false
                val step = 56.dp.toPx()
                fun arrow() {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    key(if (kotlin.math.abs(x) > kotlin.math.abs(y)) (if (x > 0) "right" else "left") else (if (y > 0) "down" else "up"))
                }
                detectDragGestures(
                    onDragStart = { x = 0f; y = 0f; moved = false },
                    // A short flick still counts as one press.
                    onDragEnd = { if (!pointer && !moved && maxOf(kotlin.math.abs(x), kotlin.math.abs(y)) > step / 4) arrow() },
                ) { change, d ->
                    change.consume()
                    if (pointer) vm.move(d.x * 1.8f, d.y * 1.8f) else {
                        x += d.x; y += d.y
                        if (maxOf(kotlin.math.abs(x), kotlin.math.abs(y)) >= step) { arrow(); x = 0f; y = 0f; moved = true }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Say(tr(if (pointer) "Move your finger: cursor\nTap: click" else "Swipe: up, down, left, right\nTap: OK"), 14, Vx.Dim, center = true)
    }
}

// ---------------------------------------------------------------- keyboard

@Composable
fun KeysScreen(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
    var text by remember { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Say(tr("Type on the TV"), 18, bold = true)
            Say(tr("Open a search box on the TV, then type here."), 13, Vx.Dim)
            BasicTextField(
                value = text,
                onValueChange = { n ->
                    if (n.length > text.length) vm.typeText(n.substring(text.length))
                    else if (n.length < text.length) vm.backspace(text.length - n.length)
                    text = n
                },
                textStyle = TextStyle(color = Vx.Ivory, fontSize = 20.sp),
                cursorBrush = SolidColor(Vx.Ember),
                modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp)).background(Vx.Ghost).padding(16.dp),
            )
            Wide(tr("Enter / Search"), accent = true) { vm.send("key", "k" to "enter", label = "Enter"); text = "" }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Wide(tr("Delete"), Modifier.weight(1f)) { vm.send("key", "k" to "backspace", label = "Backspace"); text = text.dropLast(1) }
                Wide(tr("Clear"), Modifier.weight(1f)) { text = "" }
            }
        }
        if (ui.pairing != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Copy" to "copy", "Paste" to "paste", "Cut" to "cut", "All" to "all").forEach { (name, c) ->
                Wide(name, Modifier.weight(1f)) { vm.send("combo", "c" to c, label = name) }
            }
        }
    }
}

// ---------------------------------------------------------------- voice

/** Opens listening and keeps listening: say one thing after another without touching the phone. */
@Composable
fun VoiceScreen(vm: VyomViewModel) {
    val ctx = LocalContext.current
    var typing by remember { mutableStateOf(false) }
    var lang by remember { mutableStateOf("en-IN") }
    var listening by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(0f) }
    var waking by remember { mutableStateOf(WakeService.running) }
    var heard by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun handle(alternatives: List<String>) {
        val said = alternatives.map { VoiceCommands.afterWake(it)?.takeIf { rest -> rest.isNotEmpty() } ?: it }
        if (typing) {
            heard = said.first()
            vm.send(TvCommand("text", mapOf("s" to heard), "Typed text")) { note = it ?: tr("Typed on the TV") }
            return
        }
        // Any of the recogniser's guesses may be the one that is a command.
        val command = said.firstNotNullOfOrNull { t -> VoiceCommands.parseAll(t).takeIf { it.isNotEmpty() }?.let { t to it } }
            ?: (said.first() to listOf(VoiceCommands.lookUp(said.first())))
        heard = command.first
        note = command.second.joinToString { it.label } + "…"
        scope.launch {
            command.second.forEachIndexed { i, c ->
                // An app that was just opened gets a moment before the next request.
                if (i > 0) delay(if (command.second[i - 1].t == "open") 2500 else 400)
                vm.send(c) { note = it ?: "✓ ${c.label}" }
            }
        }
    }

    val latestHandle by rememberUpdatedState(::handle)
    val voice = remember {
        VoiceController(ctx, onPartial = { heard = it }, onFinal = { latestHandle(it) }, onLevel = { level = it },
            onState = { on, problem -> listening = on; if (problem != null) note = problem })
    }
    fun allowed(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voice.start(lang) else note = tr("Allow the microphone so I can hear you")
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun listen() {
        note = null
        if (allowed(Manifest.permission.RECORD_AUDIO)) voice.start(lang) else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun stop() { voice.stop(); listening = false; level = 0f }

    // Listening starts by itself, pauses when the app is left and carries on when it comes back.
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var wanted by remember { mutableStateOf(true) }
    DisposableEffect(owner) {
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && wanted && !listening && allowed(Manifest.permission.RECORD_AUDIO)) voice.start(lang)
            if (event == Lifecycle.Event.ON_STOP) stop()
        }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher); voice.stop() }
    }
    LaunchedEffect(Unit) { if (!allowed(Manifest.permission.RECORD_AUDIO)) permission.launch(Manifest.permission.RECORD_AUDIO) }

    val pulse by animateFloatAsState(if (listening) level else 0f, label = "level")
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Segments(listOf(tr("Command"), tr("Type")), if (typing) 1 else 0, Modifier.fillMaxWidth()) { typing = it == 1 }
        Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
            if (listening) Box(Modifier.size((140 + 50 * pulse).dp).clip(CircleShape).background(Vx.Ember.copy(alpha = .25f)))
            Box(
                Modifier.size(132.dp).clip(CircleShape).background(if (listening) Vx.Ember else Vx.Panel)
                    .clickable { if (listening) { wanted = false; stop() } else { wanted = true; listen() } },
                contentAlignment = Alignment.Center,
            ) { Ico("mic", if (listening) onColor(Vx.Ember) else Vx.Ivory, 52.dp) }
        }
        Say(tr(if (listening) "Listening… keep speaking" else "Off. Tap the mic."), 17, bold = true)
        if (heard.isNotBlank() || note != null) Card {
            if (heard.isNotBlank()) Say("“$heard”", 18, center = true, modifier = Modifier.fillMaxWidth())
            note?.let { Say(it, 14, Vx.Ember, center = true, modifier = Modifier.fillMaxWidth()) }
        }
        var wakeName by remember { mutableStateOf(WakeService.name(ctx)) }
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Say("Hey ${wakeName.ifBlank { "TV" }}", 17, bold = true)
                    Say(tr("Listens even with the screen off or locked. Uses more battery."), 12, Vx.Dim)
                }
                Switch(
                    checked = waking,
                    colors = SwitchDefaults.colors(checkedTrackColor = Vx.Ember),
                    onCheckedChange = { on ->
                        if (!on) { WakeService.stop(ctx); waking = false }
                        else if (!allowed(Manifest.permission.RECORD_AUDIO)) permission.launch(Manifest.permission.RECORD_AUDIO)
                        else {
                            if (Build.VERSION.SDK_INT >= 33 && !allowed(Manifest.permission.POST_NOTIFICATIONS)) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            waking = WakeService.start(ctx)
                            if (!waking) note = tr("Hands-free could not start on this phone")
                        }
                    },
                )
            }
            Say(tr("Your own wake name (one or two simple words)"), 12, Vx.Dim)
            Field(wakeName, "TV") { wakeName = it.take(20); WakeService.setName(ctx, wakeName) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Say(tr("Voice language"), 14, Vx.Dim, modifier = Modifier.weight(1f))
            Segments(listOf("English", "हिन्दी"), if (lang == "hi-IN") 1 else 0, Modifier.width(200.dp)) {
                lang = if (it == 1) "hi-IN" else "en-IN"
                if (listening) voice.start(lang)
            }
        }
        Card {
            Say(tr("Try saying"), 15, bold = true)
            Say(tr("“play Arijit Singh song”\n“open Netflix”\n“volume up” · “volume 40”\n“pause” · “next” · “home” · “back”\n“turn off the TV”"), 14, Vx.Dim)
        }
    }
}

fun connLabel(c: Conn) = when (c) {
    Conn.Unpaired -> tr("Not connected")
    Conn.Connecting -> tr("Connecting")
    Conn.Connected -> tr("Connected")
    Conn.Reconnecting -> tr("Reconnecting")
    Conn.Rejected -> tr("Wrong code")
}

// ---------------------------------------------------------------- TV (pairing)

@Composable
fun PairScreen(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        var vyom by rememberSaveable { mutableStateOf(ui.pairing != null && ui.google == null) }
        Segments(listOf("Google TV", tr("Vyom TV app")), if (vyom) 1 else 0, Modifier.fillMaxWidth()) { vyom = it == 1 }
        Say(tr(if (vyom) "Only needed for the mouse pointer. The TV must have the Vyom app." else "For almost every TV. Nothing to install on the TV."), 13, Vx.Dim)
        ui.error?.let { Card { Say(it, 14, Vx.Ember) } }
        if (vyom) VyomAppPairing(vm) else GooglePairing(vm)
        val ctx = LocalContext.current
        val log by vm.log.collectAsState()
        Wide(tr("Copy TV report")) {
            val report = "Vyom+ TV report\nButtons go to: " + (if (ui.google != null) "Google TV, online: ${ui.googleOnline}" else if (ui.pairing != null) "Vyom TV app, ${ui.conn}, TV accessibility: ${ui.tvInput}" else "nothing paired") +
                "\nVyom app paired: ${ui.pairing != null}\nLast error: ${ui.error}\n" + log.take(15).joinToString("\n") { "${it.time} ${it.text}" }
            ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("TV report", report))
            com.shiva.vyomplus.launcher.toast(ctx, "Report copied")
        }
        Card {
            Say(tr("App language"), 15, bold = true)
            Segments(listOf("English", "हिन्दी"), if (Lang.hindi) 1 else 0, Modifier.fillMaxWidth()) { Lang.choose(ctx, it == 1) }
        }
    }
}

/** Direct remote control, the way Google's own phone remote works: no app is needed on the TV. */
@Composable
private fun GooglePairing(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
    val ctx = LocalContext.current
    var host by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var byAddress by remember { mutableStateOf(false) }
    val found = remember { mutableStateMapOf<String, String>() }

    // Looks for TVs on the Wi-Fi, so no address has to be typed.
    DisposableEffect(Unit) {
        val nsd = ctx.getSystemService(android.net.nsd.NsdManager::class.java)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val waiting = ArrayDeque<android.net.nsd.NsdServiceInfo>()
        var resolving = false
        fun next() {
            if (resolving) return
            val service = waiting.removeFirstOrNull() ?: return
            resolving = true
            @Suppress("DEPRECATION")
            nsd.resolveService(service, object : android.net.nsd.NsdManager.ResolveListener {
                override fun onResolveFailed(info: android.net.nsd.NsdServiceInfo, error: Int) { main.post { resolving = false; next() } }
                override fun onServiceResolved(info: android.net.nsd.NsdServiceInfo) {
                    main.post {
                        info.host?.hostAddress?.takeIf { com.shiva.vyomplus.net.Pairing.isPrivateHost(it) }?.let { found[it] = info.serviceName }
                        resolving = false; next()
                    }
                }
            })
        }
        val listener = object : android.net.nsd.NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onServiceFound(info: android.net.nsd.NsdServiceInfo) { main.post { waiting.add(info); next() } }
            override fun onServiceLost(info: android.net.nsd.NsdServiceInfo) {}
            override fun onStartDiscoveryFailed(type: String, error: Int) {}
            override fun onStopDiscoveryFailed(type: String, error: Int) {}
        }
        val started = try { nsd.discoverServices("_androidtvremote2._tcp", android.net.nsd.NsdManager.PROTOCOL_DNS_SD, listener); true } catch (e: Exception) { false }
        onDispose { if (started) try { nsd.stopServiceDiscovery(listener) } catch (e: Exception) {} }
    }

    val paired = ui.google
    Card {
        when {
            paired != null -> {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(84.dp).clip(CircleShape).background(Vx.Ghost), contentAlignment = Alignment.Center) { Ico("tv", Vx.Ember, 44.dp) }
                    Say(ui.googleName ?: "Google TV", 22, bold = true)
                    Say(tr("Paired · %s").format(paired), 13, Color(0xFF3DDC84))
                }
                Wide(tr("Remove TV")) { vm.forgetGoogle() }
            }
            ui.codeWanted -> {
                Say(tr("A code is showing on the TV"), 19, bold = true)
                Say(tr("Type those 6 characters here."), 13, Vx.Dim)
                BasicTextField(
                    code, { code = it.filter(Char::isLetterOrDigit).take(6).uppercase() }, singleLine = true, cursorBrush = SolidColor(Vx.Ember),
                    textStyle = TextStyle(color = Color.Transparent),
                    decorationBox = { inner ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(6) { i ->
                                Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).background(Vx.Ghost)
                                    .border(2.dp, if (i == code.length) Vx.Ember else Color.Transparent, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                    Say(code.getOrNull(i)?.toString().orEmpty(), 24, bold = true)
                                }
                            }
                        }
                        Box(Modifier.size(1.dp)) { inner() }
                    },
                )
                Wide(tr(if (ui.busy) "Please wait…" else "Connect"), accent = true) { if (!ui.busy) vm.finishGoogle(code) }
                Wide(tr("Back")) { code = ""; vm.cancelCode() }
            }
            else -> {
                Say(tr("Connect your TV"), 20, bold = true)
                Say(tr("1. Turn the TV on; use the same Wi-Fi\n2. Tap your TV below\n3. Type the code the TV shows"), 13, Vx.Dim)
                found.forEach { (address, name) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Ghost).clickable { if (!ui.busy) vm.startGoogle(address, name) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ico("tv", Vx.Ember, 28.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) { Say(name, 16, bold = true, lines = 1); Say(address, 12, Vx.Dim) }
                        Ico("right", Vx.Dim, 20.dp)
                    }
                }
                if (found.isEmpty()) Say(tr("Looking for TVs…"), 14, Vx.Ember)
                if (ui.busy) Say(tr("Connecting…"), 14, Vx.Ember)
                if (byAddress) {
                    Field(host, tr("TV IP, like 192.168.1.5")) { host = it }
                    Wide(tr("Connect by IP"), accent = true) { if (!ui.busy) vm.startGoogle(host) }
                } else Say(tr("TV not in the list? Enter its IP"), 13, Vx.Ember, modifier = Modifier.clickable { byAddress = true }.padding(vertical = 4.dp))
            }
        }
    }
}

/** The VYOM launcher on the TV adds a mouse pointer and Spotlight. */
@Composable
private fun VyomAppPairing(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
    val ctx = LocalContext.current
    var typed by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("8765") }
    var code by remember { mutableStateOf("") }
    Card {
        val paired = ui.pairing
        if (paired != null) {
            Say(connLabel(ui.conn), 20, bold = true)
            Say(paired.host, 13, Vx.Dim)
            Wide(tr("Remove TV")) { vm.forget() }
        } else {
            Say(tr("On the TV: VYOM menu > Pair phone."), 13, Vx.Dim)
            if (!typed) Wide(tr("Scan the QR on the TV"), accent = true) {
                val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                GmsBarcodeScanning.getClient(ctx, opts).startScan()
                    .addOnSuccessListener { b -> b.rawValue?.let { vm.pairFromUrl(it) } }
                    .addOnFailureListener { vm.showError(tr("The QR scanner did not open. Type the details instead.")) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(host, "TV IP", Modifier.weight(2f)) { host = it }
                    Field(port, "port", Modifier.weight(1f)) { port = it }
                }
                Field(code, tr("Code from the TV")) { code = it }
                Wide(tr("Connect"), accent = true) { vm.pairManual(host, port, code) }
            }
            Say(tr(if (typed) "Scan the QR instead" else "Cannot scan? Type the details"), 13, Vx.Ember, modifier = Modifier.clickable { typed = !typed }.padding(vertical = 4.dp))
        }
    }
}
