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

private class Jot(val time: Long, val text: String, val audio: String = "")

private fun store(ctx: Context) = ctx.getSharedPreferences("vyomplus_clips", Context.MODE_PRIVATE)
private fun voiceDir(ctx: Context) = File(ctx.filesDir, "voice").apply { mkdirs() }

private fun load(ctx: Context): List<Jot> = try {
    JSONArray(store(ctx).getString("list", "[]")).let { a ->
        (0 until a.length()).map { i ->
            // Notes saved by the earlier version are plain text.
            when (val v = a.get(i)) {
                is JSONObject -> Jot(v.optLong("time"), v.optString("text"), v.optString("audio"))
                else -> Jot(a.length() - i.toLong(), v.toString())
            }
        }
    }
} catch (e: Exception) { emptyList() }

private fun keep(ctx: Context, jots: List<Jot>) {
    val a = JSONArray()
    jots.forEach { a.put(JSONObject().put("time", it.time).put("text", it.text).put("audio", it.audio)) }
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
    var draft by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Long?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf("") }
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

    // Leaving keeps what was recorded and what was typed.
    val latest by rememberUpdatedState { finishRecording(); stopPlaying(); if (draft.isNotBlank()) { add(draft); draft = "" } }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) latest() }
        owner.lifecycle.addObserver(watch)
        onDispose { latest(); owner.lifecycle.removeObserver(watch) }
    }
    LaunchedEffect(Unit) { if (writing) { withFrameNanos { }; try { focus.requestFocus() } catch (e: Exception) {} } }

    val shown = when (mode) {
        "voice" -> jots.filter { it.audio.isNotEmpty() }
        "recent" -> jots.sortedByDescending { it.time }.take(5)
        else -> jots
    }
    val title = when (mode) { "quick" -> "Quick note"; "create" -> "New note"; "voice" -> "Voice notes"; "recent" -> "Recent notes"; else -> "Saved notes" }

    Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTapGestures { close() } }, contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(if (mode == "quick") .55f else .82f).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Vx.Graphite)
                .pointerInput(Unit) { detectTapGestures {} }.navigationBarsPadding().imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mono(title, Vx.Ivory, 18, 0f, Modifier.weight(1f))
                VxButton("Close", onClick = close)
            }
            if (writing || editing != null) {
                BasicTextField(
                    draft, { draft = it }, cursorBrush = SolidColor(LocalAccent.current), textStyle = TextStyle(color = Vx.Ivory, fontSize = 15.sp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).padding(14.dp)
                        .heightIn(min = if (mode == "create") 140.dp else 44.dp, max = 200.dp).focusRequester(focus),
                    decorationBox = { field -> if (draft.isEmpty()) Mono("Write a note", Vx.Dim, 13); field() },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VxButton("Save note", Modifier.weight(1f), accent = true) { add(draft); draft = "" }
                    VxButton("Save copied text", Modifier.weight(1f)) {
                        val copied = clipboard.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                        if (copied.isBlank()) toast(ctx, "Nothing is copied") else { editing = null; add(copied) }
                    }
                }
            }
            if (mode == "voice") VxButton(if (recording == null) "●  Record" else "■  Stop and save", Modifier.fillMaxWidth(), accent = true) {
                stopPlaying()
                if (recording != null) finishRecording()
                else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
                else ask.launch(Manifest.permission.RECORD_AUDIO)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shown.isEmpty()) Mono("Nothing saved yet.", Vx.Dim, 12)
                shown.forEach { jot ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).clickable {
                            if (jot.audio.isEmpty()) { clipboard.setPrimaryClip(ClipData.newPlainText("Vyom+", jot.text)); toast(ctx, "Copied") }
                            else if (playing == jot.audio) stopPlaying()
                            else {
                                stopPlaying()
                                try {
                                    player = MediaPlayer().apply { setDataSource(File(voiceDir(ctx), jot.audio).absolutePath); prepare(); setOnCompletionListener { stopPlaying() }; start() }
                                    playing = jot.audio
                                } catch (e: Exception) { toast(ctx, "Cannot play this note") }
                            }
                        }.padding(14.dp),
                    ) {
                        Mono(if (jot.audio.isEmpty()) jot.text else (if (playing == jot.audio) "■  Playing, tap to stop" else "▶  Voice note"), Vx.Ivory, 13, 0f, maxLines = 5)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val date = if (jot.time < 1_000_000) "" else java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(jot.time))
                            Mono(date, Vx.Dim, 10, 0f, Modifier.weight(1f))
                            if (jot.audio.isEmpty()) Mono("Edit", Vx.Ivory, 11, 0f, Modifier.clickable { editing = jot.time; draft = jot.text }.padding(12.dp))
                            Mono("Delete", Vx.Dim, 11, 0f, Modifier.clickable {
                                if (jot.audio.isNotEmpty()) { stopPlaying(); File(voiceDir(ctx), jot.audio).delete() }
                                save(jots.filter { it !== jot })
                            }.padding(12.dp))
                        }
                    }
                }
            }
            VxButton("Private notes in My Space", Modifier.fillMaxWidth()) {
                open(ctx, Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java)); close()
            }
        }
    }
}
