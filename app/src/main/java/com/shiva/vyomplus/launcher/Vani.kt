package com.shiva.vyomplus.launcher

/*
 * Vyom Vani: say or type what the phone should do. Commands in English and Hinglish are understood on the phone
 * itself; speech is turned into text by the phone's own speech service. Nothing else is sent anywhere.
 */

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.VoiceController
import com.shiva.vyomplus.ui.*

/** The sheet is a screen of its own, so the microphone and keyboard behave as they do in any app. */
class VaniActivity : androidx.activity.ComponentActivity() {
    private var voice: VoiceController? = null
    private var text by mutableStateOf("")
    private var status by mutableStateOf("Tap the orb and speak, or type")
    private var listening by mutableStateOf(false)
    private var level by mutableStateOf(0f)
    private val ask = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { if (it) listen() else status = "Allow the microphone to speak to Vani" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VyomPlusTheme { Sheet() } }
        orbBuzz(this, 2)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
    }

    override fun onStop() {
        voice?.stop(); voice = null
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { ask.launch(Manifest.permission.RECORD_AUDIO); return }
        val v = voice ?: VoiceController(
            this,
            onPartial = { text = it },
            onFinal = { heard -> text = heard.first(); go(heard) },
            onLevel = { level = it },
            onState = { on, problem -> listening = on; status = problem ?: if (on) "Listening…" else "Tap the orb and speak, or type" },
        ).also { voice = it }
        v.start("en-IN")
    }

    private fun quiet() { voice?.stop(); listening = false; level = 0f }

    private fun live() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { ask.launch(Manifest.permission.RECORD_AUDIO); return }
        val service = VyomPlusA11y.instance
        if (service == null) { status = "Turn on Vyom+ Navigation in Accessibility, then try again"; return }
        quiet()
        finish()
        overridePendingTransition(0, 0)
        Handler(Looper.getMainLooper()).postDelayed({ VaniCursor.start(service) }, 550)
    }

    /** [heard] holds what was probably said, best guess first. */
    private fun go(heard: List<String>) {
        if (heard.firstOrNull().isNullOrBlank()) return
        quiet()
        val service = VyomPlusA11y.instance
        if (service == null) { status = "Turn on Vyom+ Navigation in Accessibility, then try again"; return }
        finish()
        overridePendingTransition(0, 0)
        // The app underneath is in front again before anything is done to it.
        Handler(Looper.getMainLooper()).postDelayed({ Vani.run(service, heard) }, 550)
    }

    @Composable
    private fun Sheet() {
        val accent = LocalAccent.current
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        val up by animateFloatAsState(if (shown) 0f else 1f, spring(.8f, 320f), label = "up")
        var time by remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) { while (true) withFrameMillis { time = it } }
        val loud by animateFloatAsState(level, label = "loud")
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTapGestures { finish() } }, contentAlignment = Alignment.BottomCenter) {
            val shape = androidx.compose.ui.graphics.RectangleShape
            Column(
                Modifier.fillMaxSize().statusBarsPadding().graphicsLayer { translationY = size.height * up }.clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xF2202028), Color(0xFA0C0C10))))
                    .border(1.dp, Brush.verticalGradient(listOf(accent.copy(alpha = .8f), Color.Transparent)), shape).verticalScroll(rememberScrollState())
                    .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable { finish() }, contentAlignment = Alignment.Center) { VIcon("close", Color.White, 16.dp) }
                    Text("VYOM VANI", color = Color.White, fontSize = 13.sp, letterSpacing = 4.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable {
                        open(this@VaniActivity, Intent(this@VaniActivity, HomeActivity::class.java).putExtra("vani_open", "vani")); finish()
                    }, contentAlignment = Alignment.Center) { VIcon("settings", Color.White, 18.dp) }
                }
                Text("Namaste. I can open, play, type, tap and switch things for you.", color = Color(0xFFB8B8C4), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                Box(Modifier.size(132.dp).clip(CircleShape).clickable { if (listening) quiet() else listen() }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2
                        val breathe = (kotlin.math.sin(time / 500.0).toFloat() + 1f) / 2f
                        for (i in 3 downTo 1) {
                            val swell = .44f + i * .13f + (if (listening) loud * .16f + breathe * .04f else breathe * .02f) * i / 2
                            drawCircle(accent.copy(alpha = if (listening) .34f - i * .08f else .18f - i * .045f), r * swell.coerceAtMost(1f))
                        }
                        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .95f), accent, accent.copy(alpha = .75f)), center, r * .5f), r * (.42f + loud * .08f))
                        // Three lights circle the orb.
                        for (i in 0..2) {
                            val turn = time / (if (listening) 420.0 else 1300.0) + i * 2.094
                            drawCircle(Color.White.copy(alpha = .85f), r * .03f, center + Offset(kotlin.math.cos(turn).toFloat(), kotlin.math.sin(turn).toFloat()) * (r * .6f))
                        }
                    }
                }
                Text(text.ifBlank { "What should I do?" }, color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center, maxLines = 3)
                Text(status, color = if (listening) accent else Color(0xFF9A9AA6), fontSize = 12.sp, textAlign = TextAlign.Center)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BasicTextField(
                        text, { text = it; if (listening) quiet() },
                        modifier = Modifier.weight(1f).clip(CircleShape).background(Color(0x1FFFFFFF)).padding(horizontal = 18.dp, vertical = 14.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(accent), singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go(listOf(text)) }),
                        decorationBox = { field -> if (text.isEmpty()) Text("Type a command", color = Color(0xFF80808A), fontSize = 15.sp); field() },
                    )
                    Box(Modifier.size(48.dp).clip(CircleShape).background(accent).clickable { go(listOf(text)) }, contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(20.dp)) {
                            val ink = onColor(accent)
                            val w = size.width
                            drawLine(ink, Offset(w * .1f, w / 2), Offset(w * .88f, w / 2), w * .12f, StrokeCap.Round)
                            drawLine(ink, Offset(w * .55f, w * .18f), Offset(w * .88f, w / 2), w * .12f, StrokeCap.Round)
                            drawLine(ink, Offset(w * .55f, w * .82f), Offset(w * .88f, w / 2), w * .12f, StrokeCap.Round)
                        }
                    }
                }
                listOf(
                    listOf("apps" to "open app library", "torch" to "torch on"),
                    listOf("wifi" to "wifi off", "sound" to "volume 50"),
                    listOf("screenshot" to "screenshot", "lock" to "lock phone"),
                ).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { (icon, command) ->
                            Row(
                                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0x14FFFFFF)).clickable { go(listOf(command)) }.padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VIcon(icon, accent, 18.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(command, color = Color.White, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
                Box(
                    Modifier.fillMaxWidth().clip(CircleShape).background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = .7f)))).clickable { live() }.padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Start live cursor", color = onColor(accent), fontSize = 14.sp) }
                Text("Also: open WhatsApp · type hello and enter · tap Send · brightness 70 · timer 5 minutes", color = Color(0xFF80808A), fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

object Vani {
    private val main = Handler(Looper.getMainLooper())

    /** Set while the live cursor is on screen: it travels to a spot before anything is done there. */
    var hand: ((android.graphics.Rect, String, () -> Unit) -> Unit)? = null
    var tell: ((String) -> Unit)? = null

    fun show(ctx: Context) {
        if (VaniCursor.active) return VaniCursor.stop()
        if (ctx.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        open(ctx, Intent(ctx, VaniActivity::class.java))
    }

    // ---- understanding

    private val JOIN = Regex("\\s+(?:and then|then|and|aur|phir|fir|uske baad)\\s+")
    private val FILLER = Regex("\\b(please|plz|bhai|vyom|vani|hey|zara|kar|karo|karna|kardo|kr|do|de|dena|the|my|ko|mujhe|wala|button)\\b")

    /** Runs every step that was asked for, one after another. */
    fun run(service: AccessibilityService, heard: List<String>) {
        val said = heard.first().trim()
        if (play(service, said)) return
        // Words to be typed are kept exactly, including any "and" among them.
        val typing = Regex("^(?:type|likho|likh|write)\\s+(.+)$", RegexOption.IGNORE_CASE).find(said)
        // "send see you at five" writes it into the open chat and sends it.
        val sending = Regex("^(?:send|bhejo)\\s+(?!(?:it|this|karo|kar|kar do|do|message|now)$)(.+)$", RegexOption.IGNORE_CASE).find(said)
        val steps = if (sending != null) listOf("type ${sending.groupValues[1]}", "enter") else if (typing != null) {
            var body = typing.groupValues[1]
            val enter = Regex("\\s+(?:and|aur|then|phir)\\s+(?:press |hit )?(enter|send)\\b.*$", RegexOption.IGNORE_CASE)
            val press = enter.containsMatchIn(body)
            body = body.replace(enter, "")
            listOfNotNull("type $body", if (press) "enter" else null)
        } else said.split(JOIN)
        fun next(i: Int) {
            val step = steps.getOrNull(i) ?: return
            var wait = one(service, step)
            if (wait == null && steps.size == 1) for (other in heard.drop(1)) { wait = one(service, other); if (wait != null) break }
            if (wait == null) { val no = "I did not understand \"$step\""; tell?.invoke(no) ?: toast(service, no); return }
            if (i + 1 < steps.size) main.postDelayed({ next(i + 1) }, wait + if (hand != null) 600 else 0)
        }
        next(0)
    }

    private val PLAYERS = listOf(
        "youtube music" to "com.google.android.apps.youtube.music", "youtube" to "com.google.android.youtube", "you tube" to "com.google.android.youtube",
        "apple music" to "com.apple.android.music", "applemusic" to "com.apple.android.music", "spotify" to "com.spotify.music",
        "jiosaavn" to "com.jio.media.jiobeats", "saavn" to "com.jio.media.jiobeats", "gaana" to "com.gaana", "wynk" to "com.bsbportal.music",
    )

    /** "open youtube play arijit singh", "play X on spotify", "youtube pe X chalao", "play X". */
    private fun play(s: AccessibilityService, said: String): Boolean {
        val q = said.lowercase().trim().trimEnd('.', '?', '!')
        val apps = PLAYERS.joinToString("|") { it.first }
        val verb = "(?:play|chalao|bajao|sunao|search)"
        var app: String? = null
        var what: String? = null
        Regex("^(?:open\\s+|kholo\\s+)?($apps)\\s+(?:(?:and|aur|then|phir|pe|par|me|mein|kholo)\\s+)*$verb\\s+(.+)$").find(q)?.let { app = it.groupValues[1]; what = it.groupValues[2] }
        if (what == null) Regex("^$verb\\s+(.+?)\\s+(?:on|in|pe|par)\\s+($apps)$").find(q)?.let { what = it.groupValues[1]; app = it.groupValues[2] }
        if (what == null) Regex("^($apps)\\s+(?:(?:pe|par|me|mein)\\s+)?(.+?)\\s+$verb(?:\\s+(?:karo|do))?$").find(q)?.let { app = it.groupValues[1]; what = it.groupValues[2] }
        if (what == null) Regex("^(?:play|bajao|sunao)\\s+(.+)$").find(q)?.let { what = it.groupValues[1].takeIf { w -> w !in listOf("music", "song", "video", "gana", "it", "next", "previous") } }
        val wanted = what ?: return false
        val pkg = app?.let { name -> PLAYERS.first { it.first == name }.second }
        val playlist = "playlist" in wanted
        val name = wanted.replace(Regex("\\b(my|meri|mera|the|playlist|song|songs|gana|gaane)\\b"), " ").replace(Regex("\\s+"), " ").trim()
        if (pkg != null && pkg in LP.lockedApps) { toast(s, "That app is locked. Open it from Vyom+."); return true }
        fun start(intent: Intent): Boolean = try { s.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }
        val search = Intent(if (pkg == "com.google.android.youtube") Intent.ACTION_SEARCH else android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(android.app.SearchManager.QUERY, name.ifBlank { wanted })
        if (playlist) search.putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/playlist").putExtra("android.intent.extra.playlist", name)
        pkg?.let { search.setPackage(it) }
        if (!start(search)) {
            val open = pkg?.let { s.packageManager.getLaunchIntentForPackage(it) }
            if (open == null || !start(open)) toast(s, "That app is not on this phone") else toast(s, "Opened it. This app does not take a play command.")
            return true
        }
        // YouTube only lists what it found, so the first video in the list is tapped.
        if (pkg == "com.google.android.youtube") main.postDelayed({ press(s, "play video") }, 3500)
        return true
    }

    private var waitingFor: List<String>? = null

    /** Said on the lock screen: sound and light work at once, everything else after unlocking. */
    fun locked(service: AccessibilityService, heard: List<String>, unlock: () -> Unit) {
        val q = heard.first().lowercase()
        if (Regex("torch|flashlight|volume|awaaz|pause|roko|next|previous|agla|pichla|^play( music| song)?$|resume").containsMatchIn(q)) return run(service, heard)
        waitingFor = heard
        var left = 60
        val watch = object : Runnable {
            override fun run() {
                val words = waitingFor ?: return
                if (!service.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked && VyomPlusA11y.instance?.lockShown != true) {
                    waitingFor = null
                    run(service, words)
                } else if (left-- > 0) main.postDelayed(this, 500) else waitingFor = null
            }
        }
        unlock()
        main.postDelayed(watch, 900)
    }

    /** Does one step and answers how long the screen needs before the next. */
    private fun one(s: AccessibilityService, raw: String): Long? {
        val low = raw.lowercase().trim().trimEnd('.', '?', '!')
        if (low.startsWith("type ")) { type(s, raw.trim().substring(5)); return 400 }
        val q = low.replace("you tube", "youtube").replace("whats app", "whatsapp").replace(FILLER, " ").replace(Regex("\\s+"), " ").trim()
        fun has(vararg words: String) = words.any { Regex("(^|\\s)${Regex.escape(it)}($|\\s)").containsMatchIn(q) }
        val number = Regex("\\d+").find(q)?.value?.toIntOrNull()
        val on = has("on", "chalu", "enable", "jalao", "चालू", "ऑन")
        val off = has("off", "band", "bandh", "disable", "bujhao", "बंद", "ऑफ")
        val up = has("up", "upar", "increase", "badhao", "badha", "zyada", "ऊपर")
        val down = has("down", "niche", "neeche", "decrease", "kam", "ghatao", "नीचे")
        fun global(action: Int): Long { s.performGlobalAction(action); return 700 }
        fun say(text: String): Long { toast(s, text); return 300 }
        fun go(intent: Intent): Long { open(s, intent); return 1300 }
        fun home(what: String) = go(Intent(s, HomeActivity::class.java).putExtra("vani_open", what).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
        val am = s.getSystemService(AudioManager::class.java)
        fun media(code: Int): Long {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)); return 400
        }

        if (q in listOf("cursor", "live cursor", "cursor on", "live mode", "cursor chalu", "start cursor")) { VaniCursor.start(s); return 500 }

        // words first: what is on the screen
        Regex("^(?:tap|click|press|dabao)\\s+(?:on\\s+)?(.+)$|^(.+?)\\s+(?:pe |par )?(?:dabao|click|tap)$").find(q)?.let { m ->
            val label = m.groupValues[1].ifBlank { m.groupValues[2] }
            if (label != "enter") return if (press(s, label)) 700 else say("\"$label\" is not on the screen")
        }
        if (has("enter", "send", "bhejo", "bhej")) { enter(s); return 500 }
        if (has("paste")) { input(s)?.let { n -> at(n, "Paste") { n.performAction(AccessibilityNodeInfo.ACTION_PASTE) } } ?: say("Tap a text box first"); return 400 }
        if (has("copy")) { input(s)?.performAction(AccessibilityNodeInfo.ACTION_COPY) ?: say("Select the text first"); return 400 }
        if (has("select all")) {
            input(s)?.let { n -> n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply { putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0); putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, n.text?.length ?: 0) }) }
            return 400
        }
        if (has("clear text", "erase", "delete text", "mitao")) { setText(input(s), ""); return 400 }
        if (has("scroll", "swipe")) {
            val way = when { has("left", "baaye", "baen") -> "left"; has("right", "daaye", "daen") -> "right"; up -> "up"; else -> "down" }
            swipe(s, way, has("scroll")); return 700
        }

        // navigation
        if (has("unlock", "unblock")) return say("Android does not let any app unlock the phone for you")
        if (has("quick settings", "quick setting", "control center", "controls")) {
            if (has("system", "phone")) { PullPanel.wantSystem(); return global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) }
            if (off || up || has("close")) { VyomPlusA11y.instance?.closePulled(); return 500 }
            VyomPlusA11y.instance?.openPulled(false); return 900
        }
        if (has("notification", "notifications")) {
            if (off || up || has("close")) { VyomPlusA11y.instance?.closePulled(); return 500 }
            VyomPlusA11y.instance?.openPulled(true); return 900
        }
        if (has("app library", "library", "all apps", "app drawer")) return home("library")
        if (has("vyom settings", "launcher settings")) return home("settings")
        if (has("phone settings", "android settings") || q == "settings" || q == "open settings") return go(Intent(Settings.ACTION_SETTINGS))
        if (has("home", "ghar")) return global(AccessibilityService.GLOBAL_ACTION_HOME)
        if (has("back", "peeche", "piche", "wapas")) return global(AccessibilityService.GLOBAL_ACTION_BACK)
        if (has("recent", "recents", "recent apps")) return global(AccessibilityService.GLOBAL_ACTION_RECENTS)
        if (has("screenshot") && Build.VERSION.SDK_INT >= 28) return global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
        if (has("lock", "lock screen", "lock phone") && Build.VERSION.SDK_INT >= 28) return global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        if (has("power", "power menu", "switch off phone", "restart")) return global(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)

        // sound, light and playing
        if (has("volume", "awaaz", "sound", "आवाज़")) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val to = when {
                number != null -> max * number.coerceIn(0, 100) / 100
                has("full", "max") -> max
                has("mute", "zero") || off -> 0
                down -> am.getStreamVolume(AudioManager.STREAM_MUSIC) - 2
                else -> am.getStreamVolume(AudioManager.STREAM_MUSIC) + 2
            }
            am.setStreamVolume(AudioManager.STREAM_MUSIC, to.coerceIn(0, max), AudioManager.FLAG_SHOW_UI)
            return 400
        }
        if (has("brightness", "roshni")) {
            if (!Settings.System.canWrite(s)) return go(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${s.packageName}")))
            val now = Settings.System.getInt(s.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val to = when { number != null -> number.coerceIn(0, 100) * 255 / 100; has("full", "max") -> 255; down -> now - 50; else -> now + 50 }
            Settings.System.putInt(s.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(s.contentResolver, Settings.System.SCREEN_BRIGHTNESS, to.coerceIn(1, 255))
            return 300
        }
        if (has("pause", "roko", "ruko", "stop music", "music band")) return media(KeyEvent.KEYCODE_MEDIA_PAUSE)
        if (has("next song", "next", "agla")) return media(KeyEvent.KEYCODE_MEDIA_NEXT)
        if (has("previous", "pichla")) return media(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        if (q == "play" || has("play music", "play song", "gana chalao", "resume")) return media(KeyEvent.KEYCODE_MEDIA_PLAY)
        if (has("timer") && number != null) {
            val seconds = if (has("second", "seconds", "sec")) number else number * 60
            return go(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
        }
        if (has("alarm")) {
            val at = Regex("(\\d{1,2})(?:[: ](\\d{2}))?\\s*(am|pm|baje)?").find(q) ?: return go(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            var hour = at.groupValues[1].toInt()
            if (at.groupValues[3] == "pm" && hour < 12) hour += 12
            if (at.groupValues[3] == "am" && hour == 12) hour = 0
            return go(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour % 24).putExtra(AlarmClock.EXTRA_MINUTES, at.groupValues[2].toIntOrNull() ?: 0))
        }

        // switches
        if (toggle(s, q, on, off)) return 2200

        Regex("^(?:search|google|dhundo|find)\\s+(.+)$|^(.+?)\\s+(?:search|dhundo)$").find(q)?.let { m ->
            val words = m.groupValues[1].ifBlank { m.groupValues[2] }
            return go(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(words))))
        }
        Regex("^(?:call|dial)\\s+([+\\d ]{3,})$").find(q)?.let { return go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + it.groupValues[1].replace(" ", "")))) }

        val name = q.replace(Regex("\\b(open|kholo|khol|chalao|start|launch|app|खोलो)\\b"), " ").trim()
        return app(s, name)
    }

    private fun app(s: AccessibilityService, name: String): Long? {
        val want = name.replace(" ", "")
        if (want.length < 2) return null
        val pm = s.packageManager
        val found = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString().lowercase().replace(" ", "") }
            .filter { it.first !in LP.hidden }
        val hit = found.firstOrNull { it.second == want } ?: found.filter { it.second.startsWith(want) }.minByOrNull { it.second.length }
            ?: found.filter { want.length > 2 && it.second.contains(want) }.minByOrNull { it.second.length } ?: return null
        if (hit.first in LP.lockedApps) { toast(s, "That app is locked. Open it from Vyom+."); return 300 }
        pm.getLaunchIntentForPackage(hit.first)?.let { open(s, it) }
        return 1600
    }

    private fun toggle(s: AccessibilityService, q: String, on: Boolean, off: Boolean): Boolean {
        fun settings(action: String) = open(s, Intent(action))
        fun global(name: String) = Settings.Global.getInt(s.contentResolver, name, 0) == 1
        fun radio(id: String, action: String, read: () -> Boolean): Boolean {
            val safe = { try { read() } catch (e: Exception) { false } }
            if ((on && safe()) || (off && !safe())) toast(s, "Already ${if (on) "on" else "off"}")
            else ShadeSwitch.press(id, safe, {}, {}) { settings(action) }
            return true
        }
        return when {
            Regex("wi-?fi").containsMatchIn(q) -> radio("wifi", Settings.ACTION_WIFI_SETTINGS) { (s.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled }
            "bluetooth" in q -> radio("bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS) { @Suppress("DEPRECATION") (BluetoothAdapter.getDefaultAdapter()?.isEnabled == true) }
            "data saver" in q -> { ShadeSwitch.tap(listOf("data saver")) { settings(Settings.ACTION_DATA_USAGE_SETTINGS) }; true }
            "data" in q || "internet" in q -> radio("data", Settings.ACTION_WIRELESS_SETTINGS) { global("mobile_data") }
            "airplane" in q || "flight" in q -> radio("airplane", Settings.ACTION_AIRPLANE_MODE_SETTINGS) { global(Settings.Global.AIRPLANE_MODE_ON) }
            "location" in q || "gps" in q -> radio("location", Settings.ACTION_LOCATION_SOURCE_SETTINGS) { Build.VERSION.SDK_INT >= 28 && s.getSystemService(LocationManager::class.java).isLocationEnabled }
            "battery saver" in q || "power saving" in q -> radio("saver", Settings.ACTION_BATTERY_SAVER_SETTINGS) { s.getSystemService(PowerManager::class.java).isPowerSaveMode }
            "torch" in q || "flashlight" in q || "light jala" in q -> { torch(s, !off); true }
            "hotspot" in q -> { ShadeSwitch.tap(listOf("hotspot")) { settings(Settings.ACTION_WIRELESS_SETTINGS) }; true }
            "dark mode" in q || "dark theme" in q -> { ShadeSwitch.tap(listOf("dark theme", "dark mode")) { settings(Settings.ACTION_DISPLAY_SETTINGS) }; true }
            "night light" in q || "eye" in q -> { ShadeSwitch.tap(listOf("night light", "eye comfort")) { settings(Settings.ACTION_DISPLAY_SETTINGS) }; true }
            "record" in q -> { ShadeSwitch.tap(listOf("screen record", "screen recorder", "record screen")) { openShade(s) }; true }
            "rotat" in q -> {
                if (!Settings.System.canWrite(s)) settings(Settings.ACTION_DISPLAY_SETTINGS)
                else Settings.System.putInt(s.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (off) 0 else 1)
                true
            }
            "do not disturb" in q || "dnd" in q -> {
                val n = s.getSystemService(NotificationManager::class.java)
                if (!n.isNotificationPolicyAccessGranted) settings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                else n.setInterruptionFilter(if (off) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                true
            }
            "silent" in q || "mute" in q || "vibrate" in q -> {
                try { s.getSystemService(AudioManager::class.java).ringerMode = if (off) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_VIBRATE }
                catch (e: SecurityException) { settings(Settings.ACTION_SOUND_SETTINGS) }
                true
            }
            else -> false
        }
    }

    private fun torch(s: Context, on: Boolean) {
        try {
            val cameras = s.getSystemService(CameraManager::class.java)
            cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                ?.let { cameras.setTorchMode(it, on) }
        } catch (e: Exception) { toast(s, "No flashlight") }
    }

    // ---- hands on the screen

    private fun find(s: AccessibilityService, wanted: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val root = try { s.rootInActiveWindow } catch (e: RuntimeException) { null } ?: return null
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var looked = 0
        while (queue.isNotEmpty() && looked++ < 900) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser && wanted(node)) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    private fun input(s: AccessibilityService): AccessibilityNodeInfo? =
        s.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable } ?: find(s) { it.isEditable }

    private fun setText(node: AccessibilityNodeInfo?, text: String) {
        node?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
    }

    private fun type(s: AccessibilityService, text: String) {
        val node = input(s) ?: return toast(s, "Tap a text box first")
        at(node, "Typing") {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val hint = Build.VERSION.SDK_INT >= 26 && node.isShowingHintText
            val before = if (hint) "" else node.text?.toString().orEmpty()
            setText(node, if (before.isEmpty()) text else "$before $text")
        }
    }

    private fun at(node: AccessibilityNodeInfo, label: String, act: () -> Unit) {
        val show = hand ?: return act()
        show(android.graphics.Rect().also { node.getBoundsInScreen(it) }, label, act)
    }

    private fun press(s: AccessibilityService, label: String): Boolean {
        var node = find(s) { "${it.text ?: ""}".equals(label, true) || "${it.contentDescription ?: ""}".equals(label, true) }
            ?: find(s) { "${it.text ?: ""} ${it.contentDescription ?: ""}".contains(label, true) } ?: return false
        val seen = node
        repeat(5) { if (!node.isClickable) node = node.parent ?: node }
        if (hand == null) return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val target = node
        at(seen, label) { target.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
        return true
    }

    private fun enter(s: AccessibilityService) {
        // A Send button is what "send" means in a chat; the keyboard's own enter is the other case.
        if (find(s) { "${it.contentDescription ?: ""}".equals("send", true) } != null && press(s, "send")) return
        val node = input(s)
        if (Build.VERSION.SDK_INT >= 30 && node?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true) return
        if (!press(s, "search") && !press(s, "go")) toast(s, "Nothing to send here")
    }

    private fun swipe(s: AccessibilityService, way: String, scrolling: Boolean) {
        val m = s.resources.displayMetrics
        val w = m.widthPixels.toFloat()
        val h = m.heightPixels.toFloat()
        // Scrolling down moves the finger up; swiping moves it the way that was said.
        val finger = if (!scrolling) way else when (way) { "down" -> "up"; "up" -> "down"; else -> way }
        val path = Path().apply {
            when (finger) {
                "up" -> { moveTo(w / 2, h * .75f); lineTo(w / 2, h * .3f) }
                "down" -> { moveTo(w / 2, h * .3f); lineTo(w / 2, h * .75f) }
                "left" -> { moveTo(w * .85f, h / 2); lineTo(w * .15f, h / 2) }
                else -> { moveTo(w * .15f, h / 2); lineTo(w * .85f, h / 2) }
            }
        }
        try { s.dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 260)).build(), null, null) }
        catch (e: RuntimeException) {}
    }
}
