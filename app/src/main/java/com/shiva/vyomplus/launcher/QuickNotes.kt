package com.shiva.vyomplus.launcher

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Text and voice notes and saved clipboard text, kept on the phone. Private notes stay separately in My Space. */
class NotesActivity : ComponentActivity() {
    private var mode by mutableStateOf("saved")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        mode = intent.getStringExtra("mode") ?: "saved"
        Log.i("VyomWheel", "notes mode=$mode")
        setContent { VyomPlusTheme { key(mode) { QuickNotes(mode, ::finish) } } }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        mode = intent.getStringExtra("mode") ?: "saved"
        Log.i("VyomWheel", "notes mode=$mode")
    }
}

private class Jot(val time: Long, val text: String, val audio: String = "", val clip: Boolean = false)

/** How long text picked up from the clipboard is kept. Notes you write or record stay. */
private const val CLIP_LIFE = 29L * 60 * 60 * 1000

/** Keeps what was just copied. Android lets an app read the clipboard only while one of its windows has focus. */
object Clips {
    /** The latest copied texts, newest first. */
    fun recent(ctx: Context): List<String> = load(ctx).filter { it.audio.isEmpty() && it.clip }.take(20).map { it.text }

    fun grab(ctx: Context) {
        if (!LP.autoClips || ctx.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        try {
            val data = ctx.getSystemService(ClipboardManager::class.java).primaryClip ?: return
            // Password managers mark what they copy as sensitive; that is left alone.
            if (data.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return
            val text = data.getItemAt(0)?.text?.toString()?.trim().orEmpty()
            if (text.isEmpty() || text.length > 5000) return
            // The clipboard keeps its last text; it must not come back after it was deleted or has expired.
            val mark = "${text.length}:${text.hashCode()}"
            if (store(ctx).getString("seen", "") == mark) return
            store(ctx).edit().putString("seen", mark).apply()
            val jots = load(ctx).filter { !(it.clip && it.text == text) }
            keep(ctx, (listOf(Jot(System.currentTimeMillis(), text, clip = true)) + jots).take(100))
        } catch (e: Exception) { com.shiva.vyomplus.Health.note(ctx, "clipboard", e) }
    }
}

private fun store(ctx: Context) = ctx.getSharedPreferences("vyomplus_clips", Context.MODE_PRIVATE)
private fun voiceDir(ctx: Context) = File(ctx.filesDir, "voice").apply { mkdirs() }

private fun load(ctx: Context): List<Jot> = try {
    JSONArray(store(ctx).getString("list", "[]")).let { a ->
        (0 until a.length()).map { i ->
            // Notes saved by the earlier version are plain text.
            when (val v = a.get(i)) {
                is JSONObject -> Jot(v.optLong("time"), v.optString("text"), v.optString("audio"), v.optBoolean("clip"))
                else -> Jot(a.length() - i.toLong(), v.toString())
            }
        }
    }
        .filter { !it.clip || System.currentTimeMillis() - it.time < CLIP_LIFE }
} catch (e: Exception) { emptyList() }

private fun keep(ctx: Context, jots: List<Jot>) {
    val a = JSONArray()
    jots.forEach { a.put(JSONObject().put("time", it.time).put("text", it.text).put("audio", it.audio).put("clip", it.clip)) }
    store(ctx).edit().putString("list", a.toString()).apply()
}

/** One voice note being recorded. */
private class Recording(val file: File, private val recorder: MediaRecorder) {
    /** False when nothing usable was recorded. */
    fun stop(): Boolean = try { recorder.stop(); true } catch (e: RuntimeException) { file.delete(); false } finally { recorder.release() }
}

private fun record(ctx: Context): Recording? {
    val file = File(voiceDir(ctx), "${System.currentTimeMillis()}.m4a")
    @Suppress("DEPRECATION") val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
    return try {
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setOutputFile(file.absolutePath)
        r.prepare()
        r.start()
        Recording(file, r)
    } catch (e: Exception) { r.release(); file.delete(); null }
}

@Composable
private fun QuickNotes(mode: String, close: () -> Unit) {
    val ctx = LocalContext.current
    var jots by remember { mutableStateOf(load(ctx)) }
    val window = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(window) {
        val focused = android.view.ViewTreeObserver.OnWindowFocusChangeListener { if (it) { Clips.grab(ctx); jots = load(ctx) } }
        window.viewTreeObserver.addOnWindowFocusChangeListener(focused)
        onDispose { window.viewTreeObserver.removeOnWindowFocusChangeListener(focused) }
    }
    var draft by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Long?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(if (mode == "voice") "Voice" else "All") }
    var search by remember { mutableStateOf("") }
    var removed by remember { mutableStateOf<Jot?>(null) }
    val focus = remember { FocusRequester() }
    val clipboard = remember { ctx.getSystemService(ClipboardManager::class.java) }
    val writing = mode == "quick" || mode == "create"

    fun save(next: List<Jot>) { jots = next.take(100); keep(ctx, jots) }
    fun add(text: String) {
        if (text.isBlank()) return
        val old = editing
        save(if (old != null) jots.map { if (it.time == old) Jot(old, text.trim(), it.audio) else it }  
        else listOf(Jot(System.currentTimeMillis(), text.trim())) + jots)
        editing = null
    }
    fun finishRecording() {
        val r = recording ?: return
        recording = null
        if (r.stop()) save(listOf(Jot(System.currentTimeMillis(), "Voice note", r.file.name)) + jots)
    }
    fun begin() { recording = record(ctx); if (recording == null) toast(ctx, "The microphone is busy. Turn off the wake name and try again.") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else toast(ctx, "Voice notes need the microphone") }
    fun stopPlaying() { player?.release(); player = null; playing = "" }

    // A deleted voice note's sound is thrown away only once it can no longer be brought back.
    fun forget() { removed?.let { if (it.audio.isNotEmpty()) File(voiceDir(ctx), it.audio).delete() }; removed = null }
    // Leaving keeps what was recorded and what was typed.
    val latest by rememberUpdatedState { finishRecording(); stopPlaying(); forget(); if (draft.isNotBlank()) { add(draft); draft = "" } }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) latest() }
        owner.lifecycle.addObserver(watch)
        onDispose { latest(); owner.lifecycle.removeObserver(watch) }
    }
    LaunchedEffect(Unit) { if (writing) { withFrameNanos { }; try { focus.requestFocus() } catch (e: Exception) {} } }

    val shown = jots.filter {
        when (tab) { "Notes" -> !it.clip && it.audio.isEmpty(); "Copied" -> it.clip; "Voice" -> it.audio.isNotEmpty(); else -> true }
    }.filter { search.isBlank() || it.text.contains(search.trim(), true) }.sortedByDescending { it.time }
    val accent = LocalAccent.current
    val card = Vx.Ivory.copy(alpha = .07f)
    fun copy(jot: Jot) { clipboard.setPrimaryClip(ClipData.newPlainText("Vyom+", jot.text)); toast(ctx, "Copied") }
    fun play(jot: Jot) {
        if (playing == jot.audio) return stopPlaying()
        stopPlaying()
        try {
            player = MediaPlayer().apply { setDataSource(File(voiceDir(ctx), jot.audio).absolutePath); prepare(); setOnCompletionListener { stopPlaying() }; start() }
            playing = jot.audio
        } catch (e: Exception) { toast(ctx, "Cannot play this note") }
    }

    Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTapGestures { close() } }, contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(if (mode == "quick") .62f else .9f).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Vx.Graphite)
                .pointerInput(Unit) { detectTapGestures {} }.navigationBarsPadding().imePadding().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono("Notes", Vx.Ivory, 24, 0f, Modifier.weight(1f))
                Mono("My Space", accent, 12, 0f, Modifier.clip(CircleShape).background(card).clickable {
                    open(ctx, Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java)); close()
                }.padding(horizontal = 14.dp, vertical = 9.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(36.dp).clip(CircleShape).background(card).clickable { close() }, contentAlignment = Alignment.Center) { VIcon("close", Vx.Ivory, 16.dp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Notes", "Copied", "Voice").forEach { name ->
                    Box(Modifier.weight(1f).clip(CircleShape).background(if (tab == name) accent else card).clickable { tab = name }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Mono(name, if (tab == name) onColor(accent) else Vx.Dim, 12)
                    }
                }
            }
            if (jots.size > 4) BasicTextField(
                search, { search = it }, singleLine = true, cursorBrush = SolidColor(accent), textStyle = TextStyle(color = Vx.Ivory, fontSize = 14.sp),
                modifier = Modifier.fillMaxWidth().clip(CircleShape).background(card).padding(horizontal = 16.dp, vertical = 11.dp),
                decorationBox = { field -> Row(verticalAlignment = Alignment.CenterVertically) { VIcon("search", Vx.Dim, 14.dp); Spacer(Modifier.width(10.dp)); Box { if (search.isEmpty()) Mono("Search", Vx.Dim, 13); field() } } },
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (shown.isEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VIcon("edit", Vx.Dim, 34.dp)
                    Mono(if (search.isNotBlank()) "Nothing matches" else when (tab) { "Copied" -> "Nothing copied yet"; "Voice" -> "No voice notes yet"; else -> "No notes yet" }, Vx.Dim, 13)
                }
                shown.forEach { jot ->
                    val voice = jot.audio.isNotEmpty()
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card)
                            .clickable { if (voice) play(jot) else copy(jot) }.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
                    ) {
                        if (voice) Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) { VIcon(if (playing == jot.audio) "pause" else "playSolid", onColor(accent), 16.dp) }
                            Spacer(Modifier.width(12.dp))
                            Mono(if (playing == jot.audio) "Playing…" else "Voice note", Vx.Ivory, 14)
                        } else Mono(jot.text, Vx.Ivory, 14, 0f, maxLines = 6)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val date = if (jot.time < 1_000_000) "" else java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(jot.time))
                            Mono(if (jot.clip) "Copied  ·  $date" else date, Vx.Dim, 10, 0f, Modifier.weight(1f))
                            if (!voice) Mono("Copy", accent, 12, 0f, Modifier.clickable { copy(jot) }.padding(10.dp))
                            if (!voice) Mono("Edit", Vx.Ivory, 12, 0f, Modifier.clickable { editing = jot.time; draft = jot.text; try { focus.requestFocus() } catch (e: Exception) {} }.padding(10.dp))
                            Mono("Delete", Vx.Dim, 12, 0f, Modifier.clickable {
                                stopPlaying(); forget(); removed = jot
                                save(jots.filter { it !== jot })
                            }.padding(10.dp))
                        }
                    }
                }
            }
            removed?.let { gone ->
                Row(Modifier.fillMaxWidth().clip(CircleShape).background(card).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mono("Deleted", Vx.Dim, 12, 0f, Modifier.weight(1f))
                    Mono("Undo", accent, 13, 0f, Modifier.clickable { removed = null; save((jots + gone).sortedByDescending { it.time }) }.padding(12.dp))
                }
            }
            if (tab == "Copied") Mono("Copied text is added by itself and removed after 29 hours.", Vx.Dim, 10, 0f)
            if (tab == "Voice") VxButton(if (recording == null) "●  Record a voice note" else "■  Stop and save", Modifier.fillMaxWidth(), accent = true) {
                stopPlaying()
                if (recording != null) finishRecording()
                else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
                else ask.launch(Manifest.permission.RECORD_AUDIO)
            }
            // One box to write in, always at the bottom where the thumb is.
            if (tab != "Voice" || editing != null) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    draft, { draft = it }, cursorBrush = SolidColor(accent), textStyle = TextStyle(color = Vx.Ivory, fontSize = 15.sp),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(card).padding(horizontal = 16.dp, vertical = 13.dp)
                        .heightIn(min = if (mode == "create") 96.dp else 22.dp, max = 160.dp).focusRequester(focus),
                    decorationBox = { field -> if (draft.isEmpty()) Mono("Write a note", Vx.Dim, 14); field() },
                )
                if (draft.isBlank()) Mono("Paste", accent, 13, 0f, Modifier.clip(CircleShape).background(card).clickable {
                    val copied = clipboard.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                    if (copied.isBlank()) toast(ctx, "Nothing is copied") else draft = copied
                }.padding(horizontal = 16.dp, vertical = 15.dp))
                else Mono(if (editing != null) "Update" else "Save", onColor(accent), 13, 0f, Modifier.clip(CircleShape).background(accent).clickable { add(draft); draft = "" }.padding(horizontal = 18.dp, vertical = 15.dp))
            }
        }
    }
}

/** Asks for the permission Android wants before it tells an app the name of the Wi-Fi network. */
class NamesActivity : androidx.activity.ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("mic", false)) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) finish() else ask.launch(Manifest.permission.RECORD_AUDIO)
        }
        else if (namesAllowed(this)) { toast(this, "Already allowed. Keep Location on to see the Wi-Fi name."); finish() }
        else ask.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }
}

fun namesAllowed(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Which network or device a connection tile is using, when the phone will say. */
fun networkName(ctx: Context, id: String): String? = try {
    when (id) {
        "wifi" -> @Suppress("DEPRECATION") (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager)
            .connectionInfo?.ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != "0x" }
        "data" -> {
            var phone = ctx.getSystemService(android.telephony.TelephonyManager::class.java)
            val sim = android.telephony.SubscriptionManager.getDefaultDataSubscriptionId()
            if (sim >= 0) phone = phone.createForSubscriptionId(sim)
            phone.networkOperatorName.takeIf { it.isNotBlank() }
        }
        "bluetooth" -> ctx.getSystemService(android.media.AudioManager::class.java).getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.productName?.toString()
        else -> null
    }
} catch (e: Exception) { null }
