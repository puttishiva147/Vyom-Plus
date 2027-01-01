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
import android.graphics.PixelFormat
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
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import androidx.compose.foundation.*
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.shiva.vyomplus.VoiceController
import com.shiva.vyomplus.ui.*

object Vani {
    private val main = Handler(Looper.getMainLooper())
    private var window: android.view.View? = null
    private var owner: PanelOwner? = null
    private var voice: VoiceController? = null

    fun show(service: AccessibilityService) {
        if (window != null || service.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val life = PanelOwner()
        val view = object : FrameLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) hide(service)
                return true
            }
        }.apply {
            setViewTreeLifecycleOwner(life)
            setViewTreeSavedStateRegistryOwner(life)
            addView(ComposeView(service).apply { setContent { VyomPlusTheme { Sheet(service) } } })
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT,
        ).apply { softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE }
        try { windows.addView(view, params) } catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "vani", e); life.end(); return }
        window = view
        owner = life
        orbBuzz(service, 2)
    }

    fun hide(service: AccessibilityService) {
        voice?.stop()
        voice = null
        val view = window ?: return
        window = null
        view.post { try { (service.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view) } catch (e: Exception) {} }
        owner?.end()
        owner = null
    }

    @Composable
    private fun Sheet(service: AccessibilityService) {
        var text by remember { mutableStateOf("") }
        var status by remember { mutableStateOf("Say it or type it") }
        var listening by remember { mutableStateOf(false) }
        fun go(command: String) {
            if (command.isBlank()) return
            hide(service)
            main.postDelayed({ run(service, command) }, 350)
        }
        fun listen() {
            if (service.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                hide(service)
                open(service, Intent(service, NamesActivity::class.java).putExtra("mic", true))
                return
            }
            val v = voice ?: VoiceController(
                service,
                onPartial = { text = it },
                onFinal = { heard -> go(heard.first()) },
                onLevel = {},
                onState = { on, problem -> listening = on; status = problem ?: if (on) "Listening…" else "Say it or type it" },
            ).also { voice = it }
            v.start("en-IN")
        }
        LaunchedEffect(Unit) { if (service.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen() }
        Box(Modifier.fillMaxSize().background(Color(0x66000000)).pointerInput(Unit) { detectTapGestures { hide(service) } }, contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(32.dp)).background(Vx.Graphite).border(1.dp, Vx.Edge, RoundedCornerShape(32.dp))
                    .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().imePadding().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Mono("Vyom Vani", Vx.Ivory, 18)
                Mono(status, if (listening) LocalAccent.current else Vx.Dim, 12)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BasicTextField(
                        text, { text = it; if (listening) { voice?.stop(); listening = false; status = "Typing" } },
                        modifier = Modifier.weight(1f).clip(CircleShape).background(Vx.Ghost).padding(horizontal = 18.dp, vertical = 15.dp),
                        textStyle = TextStyle(color = Vx.Ivory, fontSize = 15.sp), cursorBrush = SolidColor(LocalAccent.current), singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go(text) }),
                        decorationBox = { field -> if (text.isEmpty()) Mono("open youtube", Vx.Dim, 14); field() },
                    )
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(if (listening) LocalAccent.current else Vx.Ghost)
                            .clickable { if (text.isNotBlank() && !listening) go(text) else listen() },
                        contentAlignment = Alignment.Center,
                    ) { Mono(if (text.isNotBlank() && !listening) "➤" else "🎤", if (listening) onColor(LocalAccent.current) else Vx.Ivory, 18) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("open app library", "torch on", "wifi off", "scroll down", "volume 50", "screenshot", "lock phone").forEach { VxButton(it) { go(it) } }
                }
                Mono("Try: open WhatsApp · type hello and enter · tap Send · brightness 70 · timer 5 minutes", Vx.Dim, 10)
            }
        }
    }

    // ---- understanding

    private val JOIN = Regex("\\s+(?:and then|then|and|aur|phir|fir|uske baad)\\s+")
    private val FILLER = Regex("\\b(please|plz|bhai|vyom|vani|hey|zara|kar|karo|karna|kardo|kr|do|de|dena|the|my|ko|mujhe|wala|button)\\b")

    /** Runs every step of [command], one after another. */
    fun run(service: AccessibilityService, command: String) {
        val said = command.trim()
        // Words to be typed are kept exactly, including any "and" among them.
        val typing = Regex("^(?:type|likho|likh|write)\\s+(.+)$", RegexOption.IGNORE_CASE).find(said)
        val steps = if (typing != null) {
            var body = typing.groupValues[1]
            val enter = Regex("\\s+(?:and|aur|then|phir)\\s+(?:press |hit )?(enter|send)\\b.*$", RegexOption.IGNORE_CASE)
            val press = enter.containsMatchIn(body)
            body = body.replace(enter, "")
            listOfNotNull("type $body", if (press) "enter" else null)
        } else said.split(JOIN)
        fun next(i: Int) {
            val step = steps.getOrNull(i) ?: return
            val wait = one(service, step)
            if (i + 1 < steps.size) main.postDelayed({ next(i + 1) }, wait)
        }
        next(0)
    }

    /** Does one step and answers how long the screen needs before the next. */
    private fun one(s: AccessibilityService, raw: String): Long {
        val low = raw.lowercase().trim().trimEnd('.', '?', '!')
        if (low.startsWith("type ")) { type(s, raw.trim().substring(5)); return 400 }
        val q = low.replace(FILLER, " ").replace(Regex("\\s+"), " ").trim()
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

        // words first: what is on the screen
        Regex("^(?:tap|click|press|dabao)\\s+(?:on\\s+)?(.+)$|^(.+?)\\s+(?:pe |par )?(?:dabao|click|tap)$").find(q)?.let { m ->
            val label = m.groupValues[1].ifBlank { m.groupValues[2] }
            if (label != "enter") return if (press(s, label)) 700 else say("\"$label\" is not on the screen")
        }
        if (has("enter", "send", "bhejo", "bhej")) { enter(s); return 500 }
        if (has("paste")) { input(s)?.performAction(AccessibilityNodeInfo.ACTION_PASTE) ?: say("Tap a text box first"); return 400 }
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
            if (has("system", "phone")) return global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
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
        return app(s, name) ?: say("I did not understand \"$raw\"")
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
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val hint = Build.VERSION.SDK_INT >= 26 && node.isShowingHintText
        val before = if (hint) "" else node.text?.toString().orEmpty()
        setText(node, if (before.isEmpty()) text else "$before $text")
    }

    private fun press(s: AccessibilityService, label: String): Boolean {
        var node = find(s) { "${it.text ?: ""}".equals(label, true) || "${it.contentDescription ?: ""}".equals(label, true) }
            ?: find(s) { "${it.text ?: ""} ${it.contentDescription ?: ""}".contains(label, true) } ?: return false
        repeat(5) { if (!node.isClickable) node = node.parent ?: node }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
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
