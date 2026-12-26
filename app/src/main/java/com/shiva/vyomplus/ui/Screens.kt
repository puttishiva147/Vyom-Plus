package com.shiva.vyomplus.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.shiva.vyomplus.*

// ---------------------------------------------------------------- TV Connect

@Composable
fun RemoteScreen(vm: VyomViewModel) {
    var dragMode by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(230.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)
                    .pointerInput(Unit) { detectTapGestures(onTap = { vm.send("tap", label = "Click") }, onLongPress = { vm.send("long", label = "Long press") }) }
                    .pointerInput(dragMode) {
                        detectDragGestures(
                            onDragStart = { if (dragMode) vm.send("dragStart", label = "Drag start") },
                            onDragEnd = { if (dragMode) vm.send("dragEnd", label = "Drag end") },
                            onDragCancel = { if (dragMode) vm.send("dragEnd", label = "Drag end") },
                        ) { change, d ->
                            change.consume()
                            vm.move(d.x * 1.8f, d.y * 1.8f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Mono("TOUCHPAD", Vx.Dim, 11, 3f) }
            Box(
                Modifier.width(44.dp).fillMaxHeight().clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)
                    .pointerInput(Unit) { detectVerticalDragGestures { change, d -> change.consume(); vm.scroll(-d * 3f) } },
                contentAlignment = Alignment.Center,
            ) { Mono("SCROLL", Vx.Dim, 9, 2f, Modifier.padding(0.dp)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("CLICK", Modifier.weight(1f)) { vm.send("tap", label = "Click") }
            VxButton("LONG", Modifier.weight(1f)) { vm.send("long", label = "Long press") }
            VxButton(if (dragMode) "DRAG ON" else "DRAG", Modifier.weight(1f), active = dragMode) { dragMode = !dragMode }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            VxButton("UP", Modifier.weight(1f)) { vm.send("key", "k" to "up", label = "Up") }
            Spacer(Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("LEFT", Modifier.weight(1f)) { vm.send("key", "k" to "left", label = "Left") }
            VxButton("OK", Modifier.weight(1f), accent = true) { vm.send("key", "k" to "ok", label = "OK") }
            VxButton("RIGHT", Modifier.weight(1f)) { vm.send("key", "k" to "right", label = "Right") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            VxButton("DOWN", Modifier.weight(1f)) { vm.send("key", "k" to "down", label = "Down") }
            Spacer(Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("BACK", Modifier.weight(1f)) { vm.send("global", "a" to "back", label = "Back") }
            VxButton("HOME", Modifier.weight(1f)) { vm.send("global", "a" to "home", label = "Home") }
            VxButton("RECENTS", Modifier.weight(1f)) { vm.send("global", "a" to "recents", label = "Recents") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("VOL -", Modifier.weight(1f)) { vm.send("vol", "d" to "down", label = "Volume down") }
            VxButton("MUTE", Modifier.weight(1f)) { vm.send("vol", "d" to "mute", label = "Mute") }
            VxButton("VOL +", Modifier.weight(1f)) { vm.send("vol", "d" to "up", label = "Volume up") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("SPOTLIGHT", Modifier.weight(1f)) { vm.send("vyom", "a" to "spotlight", label = "Spotlight") }
            VxButton("TERMINAL", Modifier.weight(1f)) { vm.send("vyom", "a" to "terminal", label = "Terminal") }
            VxButton("TV OFF", Modifier.weight(1f)) { vm.send(TvCommand("off", emptyMap(), "Power off")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("TV ALERTS", Modifier.weight(1f)) { vm.send("global", "a" to "notifications", label = "TV notifications") }
            VxButton("POWER", Modifier.weight(1f)) { vm.send("global", "a" to "power", label = "Power menu") }
            VxButton("SHOT", Modifier.weight(1f)) { vm.send("global", "a" to "screenshot", label = "Screenshot") }
        }
    }
}

// ---------------------------------------------------------------- keyboard

@Composable
fun KeysScreen(vm: VyomViewModel) {
    var text by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Mono("Type here: every character goes straight into the focused field on the TV.", Vx.Dim, 12)
        BasicTextField(
            value = text,
            onValueChange = { n ->
                if (n.length > text.length) vm.typeText(n.substring(text.length))
                else if (n.length < text.length) vm.backspace(text.length - n.length)
                text = n
            },
            textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 16.sp),
            cursorBrush = SolidColor(Vx.Ember),
            modifier = Modifier.fillMaxWidth().height(140.dp).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape).padding(14.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("ENTER", Modifier.weight(1f), accent = true) { vm.send("key", "k" to "enter", label = "Enter"); text = "" }
            VxButton("BKSP", Modifier.weight(1f)) { vm.send("key", "k" to "backspace", label = "Backspace") }
            VxButton("CLEAR", Modifier.weight(1f)) { text = "" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("COPY", Modifier.weight(1f)) { vm.send("combo", "c" to "copy", label = "Copy") }
            VxButton("PASTE", Modifier.weight(1f)) { vm.send("combo", "c" to "paste", label = "Paste") }
            VxButton("CUT", Modifier.weight(1f)) { vm.send("combo", "c" to "cut", label = "Cut") }
            VxButton("ALL", Modifier.weight(1f)) { vm.send("combo", "c" to "all", label = "Select all") }
        }
    }
}

// ---------------------------------------------------------------- voice

@Composable
fun VoiceScreen(vm: VyomViewModel, listenNow: Boolean = false) {
    val ctx = LocalContext.current
    var commandMode by remember { mutableStateOf(true) }
    var lang by remember { mutableStateOf("en-IN") }
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun handle(alternatives: List<String>) {
        // Any of the recogniser's guesses may be the one that is a command.
        val command = if (commandMode) alternatives.firstNotNullOfOrNull { t -> VoiceCommands.parseAll(t).takeIf { it.isNotEmpty() }?.let { t to it } } else null
        heard = command?.first ?: alternatives.first()
        when {
            !commandMode -> {
                note = "Typing on TV…"
                vm.send(TvCommand("text", mapOf("s" to heard), "Typed text")) { note = it ?: "Typed on TV" }
            }
            command != null -> {
                note = "Sending: " + command.second.joinToString { it.label }
                scope.launch {
                    command.second.forEachIndexed { i, c ->
                        // An app that was just opened gets a moment before the next request.
                        if (i > 0) delay(if (command.second[i - 1].t == "open") 2000 else 400)
                        vm.send(c) { note = it?.let { why -> "${c.label} failed: $why" } ?: "Done: ${c.label}" }
                    }
                }
            }
            else -> note = "Not a command. Switch to TYPE to dictate."
        }
    }

    // The system's own voice window works where the in-app microphone does not.
    val window = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
        if (said.isNotEmpty()) handle(said) else note = "Nothing heard"
    }
    fun openWindow() {
        try {
            window.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            )
        } catch (e: Exception) { note = "This phone has no voice typing. Install or enable the Google app." }
    }

    val latestHandle by rememberUpdatedState(::handle)
    val latestWindow by rememberUpdatedState(::openWindow)
    val voice = remember {
        VoiceController(
            ctx,
            onPartial = { heard = it },
            onFinal = { latestHandle(it) },
            onState = { l, e -> listening = l; if (e != null) note = e },
            onBroken = { listening = false; latestWindow() },
        )
    }
    DisposableEffect(Unit) { onDispose { voice.stop() } }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voice.start(lang) else openWindow()
    }
    fun toggle() {
        if (listening) { voice.finish(); listening = false; return }
        note = null
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) voice.start(lang)
        else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Opened from the home screen's microphone: start listening without another tap.
    LaunchedEffect(Unit) { if (listenNow) toggle() }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("COMMAND", active = commandMode) { commandMode = true }
            VxButton("TYPE", active = !commandMode) { commandMode = false }
            VxButton("EN", active = lang == "en-IN") { lang = "en-IN" }
            VxButton("HI", active = lang == "hi-IN") { lang = "hi-IN" }
        }
        Box(
            Modifier.size(150.dp).clip(RoundedCornerShape(75.dp))
                .background(if (listening) Vx.Ember else Vx.Panel)
                .border(2.dp, if (listening) Vx.Ivory else Vx.Edge, RoundedCornerShape(75.dp))
                .clickable { toggle() },
            contentAlignment = Alignment.Center,
        ) { Mono(if (listening) "LISTENING" else "TAP TO SPEAK", if (listening) Vx.Graphite else Vx.Ivory, 12, 2f) }
        VxButton("USE SYSTEM VOICE WINDOW") { voice.stop(); listening = false; openWindow() }
        VxCard {
            Mono("HEARD", Vx.Dim, 10, 2f)
            Mono(heard.ifBlank { "..." }, Vx.Ivory, 15)
            note?.let { Mono(it, Vx.Ember, 12) }
        }
        Mono("COMMAND: youtube kholo, youtube par arijit songs, search weather, play, pause, next, volume 40, volume badhao, mute, TV band karo, home, back, up/down/left/right, ok. Join two with \"aur\".\nTYPE: whatever you say is typed into the focused field on the TV.", Vx.Dim, 11)
    }
}

// ---------------------------------------------------------------- activity

@Composable
fun ActivityScreen(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
    val log by vm.log.collectAsState()
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VxCard {
            Mono("CONNECTION", Vx.Dim, 10, 2f)
            Mono(connLabel(ui.conn), if (ui.conn == Conn.Connected) Vx.Ivory else Vx.Ember, 15)
            ui.pairing?.let { Mono("${it.host}:${it.port}", Vx.Dim, 12) }
            Mono("Vyom Input on TV: " + if (ui.tvInput) "ON" else "OFF (enable it on the TV, needed for remote control)", if (ui.tvInput) Vx.Ivory else Vx.Ember, 12)
            if (ui.tvApi > 0) Mono("TV Android API ${ui.tvApi}", Vx.Dim, 12)
            Mono(
                when (ui.events) {
                    Events.Live -> "Live event stream: connected"
                    Events.Unsupported -> "Live events: this VYOM build has no /events yet (apply the VYOM integration patch). Status updates every 2.5 s."
                    Events.Unknown -> "Live event stream: waiting"
                },
                Vx.Dim, 11,
            )
            ui.error?.let { Mono(it, Vx.Ember, 12) }
        }
        Mono("ACTIVITY", Vx.Dim, 10, 2f)
        if (log.isEmpty()) Mono("Nothing yet.", Vx.Dim, 12)
        log.forEach { e ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Mono(e.time, Vx.Dim, 11)
                Mono(e.text, Vx.Ivory, 12)
            }
        }
    }
}

fun connLabel(c: Conn) = when (c) {
    Conn.Unpaired -> "NOT PAIRED"
    Conn.Connecting -> "CONNECTING"
    Conn.Connected -> "CONNECTED"
    Conn.Reconnecting -> "RECONNECTING"
    Conn.Rejected -> "CODE REJECTED"
}

// ---------------------------------------------------------------- pairing

@Composable
fun PairScreen(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
    val ctx = LocalContext.current
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("8765") }
    var code by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(10.dp)

    @Composable
    fun field(v: String, hint: String, mod: Modifier, set: (String) -> Unit) {
        Box(mod.clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape).padding(12.dp)) {
            if (v.isEmpty()) Mono(hint, Vx.Dim, 13)
            BasicTextField(v, set, singleLine = true, cursorBrush = SolidColor(Vx.Ember),
                textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 14.sp))
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VxCard {
            Mono("PAIRED TV", Vx.Dim, 10, 2f)
            val p = ui.pairing
            if (p == null) Mono("None yet.", Vx.Ivory, 14) else {
                Mono("${p.host}:${p.port}", Vx.Ivory, 15)
                Mono(connLabel(ui.conn), Vx.Dim, 12)
            }
            ui.error?.let { Mono(it, Vx.Ember, 12) }
        }
        Mono("On the TV: VYOM menu > Pair phone. Put this phone on the same Wi-Fi, then scan the QR.", Vx.Dim, 12)
        VxButton("SCAN QR FROM TV", Modifier.fillMaxWidth(), accent = true) {
            val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(ctx, opts).startScan()
                .addOnSuccessListener { b -> b.rawValue?.let { vm.pairFromUrl(it) } }
                .addOnFailureListener { vm.showError("QR scanner abhi nahi khula (Google Play services download kar raha ho sakta hai). Thodi der baad try karo, ya neeche IP aur code likho.") }
        }
        Mono("OR ENTER MANUALLY", Vx.Dim, 10, 2f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            field(host, "TV IP 192.168.x.x", Modifier.weight(2f)) { host = it }
            field(port, "port", Modifier.weight(1f)) { port = it }
        }
        field(code, "code from the TV", Modifier.fillMaxWidth()) { code = it }
        VxButton("CONNECT", Modifier.fillMaxWidth()) { vm.pairManual(host, port, code) }
        if (ui.pairing != null) VxButton("FORGET THIS TV", Modifier.fillMaxWidth()) { vm.forget() }
    }
}
