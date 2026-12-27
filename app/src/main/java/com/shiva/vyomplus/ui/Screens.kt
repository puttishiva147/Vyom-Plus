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
private fun Pad(label: String, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.height(60.dp).clip(shape).background(if (accent) Vx.Ember else Vx.Panel).border(1.dp, Vx.Edge, shape)
            .clickable { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onClick() },
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Text(label, color = if (accent) onColor(Vx.Ember) else Vx.Ivory, fontSize = 17.sp) }
}

/** One big pad to swipe and tap, and large keys under it. */
@Composable
fun RemoteScreen(vm: VyomViewModel, onVoice: () -> Unit) {
    val ui by vm.ui.collectAsState()
    var mouse by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun arrow(k: String) {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        vm.send("key", "k" to k, label = k.replaceFirstChar { it.uppercase() })
    }
    val shape = RoundedCornerShape(30.dp)
    // The pointer needs the VYOM app; without it the pad only sends arrows.
    val pointer = mouse && ui.pairing != null
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)
                .pointerInput(pointer) {
                    detectTapGestures(
                        onTap = { vm.send(if (pointer) "tap" else "key", "k" to "ok", label = "OK") },
                        onLongPress = { vm.send("long", label = "Long press") },
                    )
                }
                .pointerInput(pointer) {
                    var x = 0f
                    var y = 0f
                    var moved = false
                    val step = 56.dp.toPx()
                    detectDragGestures(
                        onDragStart = { x = 0f; y = 0f; moved = false },
                        onDragEnd = {
                            // A short flick still counts as one press.
                            if (!pointer && !moved && maxOf(kotlin.math.abs(x), kotlin.math.abs(y)) > step / 4)
                                arrow(if (kotlin.math.abs(x) > kotlin.math.abs(y)) (if (x > 0) "right" else "left") else (if (y > 0) "down" else "up"))
                        },
                    ) { change, d ->
                        change.consume()
                        if (pointer) vm.move(d.x * 1.8f, d.y * 1.8f) else {
                            x += d.x; y += d.y
                            if (maxOf(kotlin.math.abs(x), kotlin.math.abs(y)) >= step) {
                                arrow(if (kotlin.math.abs(x) > kotlin.math.abs(y)) (if (x > 0) "right" else "left") else (if (y > 0) "down" else "up"))
                                x = 0f; y = 0f; moved = true
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Text(
                if (pointer) "Ungli ghumao = cursor\nTap = click" else "Swipe = aage peeche upar neeche\nTap = OK",
                color = Vx.Dim, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        if (ui.pairing != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("Arrows", Modifier.weight(1f), active = !mouse) { mouse = false }
            VxButton("Mouse", Modifier.weight(1f), active = mouse) { mouse = true }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pad("↩ Back", Modifier.weight(1f)) { vm.send("global", "a" to "back", label = "Back") }
            Pad("⌂ Home", Modifier.weight(1f)) { vm.send("global", "a" to "home", label = "Home") }
            Pad("🎤 Bolo", Modifier.weight(1f), accent = true, onClick = onVoice)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pad("Vol −", Modifier.weight(1f)) { vm.send("vol", "d" to "down", label = "Volume down") }
            Pad("🔇", Modifier.weight(1f)) { vm.send("vol", "d" to "mute", label = "Mute") }
            Pad("Vol +", Modifier.weight(1f)) { vm.send("vol", "d" to "up", label = "Volume up") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pad("⏮", Modifier.weight(1f)) { vm.send("media", "a" to "previous", label = "Previous") }
            Pad("⏯", Modifier.weight(1f)) { vm.send("media", "a" to "toggle", label = "Play / pause") }
            Pad("⏭", Modifier.weight(1f)) { vm.send("media", "a" to "next", label = "Next") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pad("⏻", Modifier.weight(1f)) { vm.send("off", label = "Power") }
            Pad("YouTube", Modifier.weight(1f)) { vm.send("open", "q" to "youtube", label = "YouTube") }
            Pad("Netflix", Modifier.weight(1f)) { vm.send("open", "q" to "netflix", label = "Netflix") }
        }
    }
}

// ---------------------------------------------------------------- keyboard

@Composable
fun KeysScreen(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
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
        if (ui.pairing != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    var waking by remember { mutableStateOf(WakeService.running) }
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
                        if (i > 0) delay(if (command.second[i - 1].t == "open") 2500 else 400)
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
        VxCard {
            Mono("HANDS-FREE: \"HEY TV\"", Vx.Ivory, 13)
            Mono("Phone par kahin bhi bolo: \"hey TV, volume badhao\". Mic chalu rehta hai, notification dikhti hai aur battery zyada lagti hai. Phone restart ke baad yahin se dobara on karo.", Vx.Dim, 11)
            VxButton(if (waking) "HEY TV: ON (band karo)" else "HEY TV: OFF (chalu karo)", Modifier.fillMaxWidth(), accent = !waking) {
                if (waking) { WakeService.stop(ctx); waking = false }
                else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { launcher.launch(Manifest.permission.RECORD_AUDIO); note = "Mic allow karne ke baad dobara dabao" }
                else {
                    if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    voice.stop(); listening = false; WakeService.holdUntil = 0; waking = WakeService.start(ctx); if (!waking) note = "Is phone par hands-free chalu nahi ho paya" }
            }
        }
        VxButton("USE SYSTEM VOICE WINDOW") { voice.stop(); listening = false; openWindow() }
        VxCard {
            Mono("HEARD", Vx.Dim, 10, 2f)
            Mono(heard.ifBlank { "..." }, Vx.Ivory, 15)
            note?.let { Mono(it, Vx.Ember, 12) }
        }
        Mono("COMMAND: youtube kholo, play arijit singh song, arijit ka gaana chalao, search weather, play, pause, next, volume 40, volume badhao, mute, TV band karo, home, back, up/down/left/right, ok. Join two with \"aur\".\nTYPE: whatever you say is typed into the focused field on the TV.", Vx.Dim, 11)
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
        GooglePairing(vm)
        Mono("VYOM APP (ZAROORI NAHI): mouse cursor aur Spotlight ke liye", Vx.Dim, 10, 2f)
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

/** Direct remote control, the way Google's own phone remote works: no app is needed on the TV. */
@Composable
private fun GooglePairing(vm: VyomViewModel) {
    val ui by vm.ui.collectAsState()
    val ctx = LocalContext.current
    var host by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val found = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    val shape = RoundedCornerShape(10.dp)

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

    @Composable
    fun field(v: String, hint: String, set: (String) -> Unit) {
        Box(Modifier.fillMaxWidth().clip(shape).background(Vx.Ghost).padding(14.dp)) {
            if (v.isEmpty()) Mono(hint, Vx.Dim, 13)
            BasicTextField(v, set, singleLine = true, cursorBrush = SolidColor(Vx.Ember), modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 16.sp))
        }
    }

    VxCard {
        Mono("GOOGLE TV REMOTE (sab button)", Vx.Ember, 13)
        val paired = ui.google
        if (paired != null) {
            Mono("Juda hua: $paired", Vx.Ivory, 14)
            VxButton("Ye TV hatao", Modifier.fillMaxWidth()) { vm.forgetGoogle() }
        } else if (ui.codeWanted) {
            Mono("TV screen par 6 letter/number ka code dikh raha hai. Yahan likho.", Vx.Ivory, 12)
            field(code, "code") { code = it.take(6).uppercase() }
            VxButton(if (ui.busy) "Ruko…" else "CONNECT", Modifier.fillMaxWidth(), accent = true) { if (!ui.busy) vm.finishGoogle(code) }
        } else {
            Mono("TV on rakho, same Wi-Fi par. Neeche apna TV dabao.", Vx.Dim, 12)
            if (found.isEmpty()) Mono("TV dhoond raha hai…", Vx.Dim, 11)
            found.forEach { (address, name) -> VxButton("$name ($address)", Modifier.fillMaxWidth(), accent = true) { if (!ui.busy) vm.startGoogle(address) } }
            field(host, "ya TV ka IP likho: 192.168.x.x") { host = it }
            VxButton(if (ui.busy) "Ruko…" else "IP se jodo", Modifier.fillMaxWidth()) { if (!ui.busy) vm.startGoogle(host) }
        }
        ui.error?.let { Mono(it, Vx.Ember, 12) }
    }
}
