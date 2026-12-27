package com.shiva.vyomplus.space

import com.shiva.vyomplus.tr
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.shiva.vyomplus.launcher.PinPrompt
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A private place for notes, photos and files, behind the Vyom+ PIN or fingerprint. */
class SpaceActivity : FragmentActivity() {
    private var open by mutableStateOf(false)
    /** A system file picker is on top, which must not lock the Space. */
    var picking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Kept out of screenshots and the recent apps preview.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            VyomPlusTheme {
                Box(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().imePadding()) {
                    if (open) Space(this@SpaceActivity)
                    else PinPrompt(Signature.name(this@SpaceActivity).let { if (it.isBlank()) "My Space" else "$it's Space" }, onDismiss = { finish() }) { open = true }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!picking && !isChangingConfigurations) open = false
    }
}

private class Note(val id: String?, val title: String, val text: String)

@Composable
private fun Space(activity: SpaceActivity) {
    val ctx = LocalContext.current
    val store = remember { SpaceStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<SpaceItem>>(emptyList()) }
    var version by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("all") }
    var note by remember { mutableStateOf<Note?>(null) }
    var viewing by remember { mutableStateOf<SpaceItem?>(null) }
    var signing by remember { mutableStateOf(Signature.name(ctx).isBlank() && Signature.strokes(ctx).isEmpty()) }
    var signed by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf<SpaceItem?>(null) }

    fun work(job: () -> String?) {
        scope.launch {
            message = tr("Please wait…")
            message = withContext(Dispatchers.IO) { try { job() } catch (e: Exception) { tr("That did not work") } }
            version++
        }
    }
    LaunchedEffect(version) {
        withContext(Dispatchers.IO) { runCatching { store.items() } }
            .onSuccess { items = it }.onFailure { message = tr("Could not open the Space") }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        activity.picking = false
        if (uris.isNotEmpty()) work { uris.map { store.add(it) }.firstOrNull { it != null } }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        activity.picking = false
        val item = saving
        if (uri != null && item != null) work { store.export(item.id, uri) ?: tr("Copy saved") }
    }
    fun choose(types: Array<String>) { activity.picking = true; pick.launch(types) }

    if (signing) {
        SignPad(onClose = { signing = false; signed++ })
        BackHandler { signing = false }
        return
    }
    note?.let { n ->
        var title by remember(n) { mutableStateOf(n.title) }
        var text by remember(n) { mutableStateOf(n.text) }
        fun done() {
            if (text.isNotBlank() || title.isNotBlank()) work { store.note(n.id, title, text); null }
            note = null
        }
        BackHandler { done() }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(title, "Title", Modifier.fillMaxWidth(), 20) { title = it }
            Field(text, tr("Write here…"), Modifier.fillMaxWidth().weight(1f), 16) { text = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VxButton(tr("SAVE"), Modifier.weight(1f), accent = true) { done() }
                if (n.id != null) VxButton(tr("DELETE"), Modifier.weight(1f)) { val id = n.id; note = null; work { store.delete(id); null } }
            }
        }
        return
    }
    viewing?.let { item ->
        var sure by remember(item) { mutableStateOf(false) }
        BackHandler { viewing = null }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Say(item.name, 18, bold = true, lines = 2)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (item.kind == "photo") {
                    // Decoded in memory only; no unencrypted copy is written for viewing.
                    val picture by produceState<android.graphics.Bitmap?>(null, item) {
                        value = withContext(Dispatchers.IO) {
                            runCatching {
                                val bytes = store.read(item.id)
                                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
                                var sample = 1
                                while (maxOf(size.outWidth, size.outHeight) / sample > 2400) sample *= 2
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                            }.getOrNull()
                        }
                    }
                    picture?.let { Image(it.asImageBitmap(), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: Say(tr("Opening…"), 14, Vx.Dim)
                } else Say(tr("Save a copy to view this file."), 14, Vx.Dim, center = true)
            }
            VxButton(tr("SAVE A COPY"), Modifier.fillMaxWidth()) { saving = item; activity.picking = true; export.launch(item.name) }
            VxButton(tr(if (sure) "SURE? TAP AGAIN" else "DELETE"), Modifier.fillMaxWidth(), accent = sure) {
                if (!sure) sure = true else { viewing = null; work { store.delete(item.id); null } }
            }
            message?.let { Say(it, 13, Vx.Ember) }
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val ink = Vx.Ivory.toArgb()
        val picture = remember(signed, ink) { Signature.picture(ctx, 800, ink).asImageBitmap() }
        Image(picture, "Signature, tap to change", Modifier.fillMaxWidth().aspectRatio(Signature.SHAPE).clickable { signing = true })
        Say("${Signature.name(ctx).let { if (it.isBlank()) "My Space" else "$it's Space" }} · " + tr("%s items").format(items.size), 13, Vx.Dim, center = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton(tr("+ NOTE"), Modifier.weight(1f), accent = true) { note = Note(null, "", "") }
            VxButton(tr("+ PHOTO"), Modifier.weight(1f)) { choose(arrayOf("image/*")) }
            VxButton(tr("+ FILE"), Modifier.weight(1f)) { choose(arrayOf("*/*")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("all" to tr("ALL"), "note" to tr("NOTES"), "photo" to tr("PHOTOS"), "file" to tr("FILES")).forEach { (kind, label) ->
                VxButton(label, Modifier.weight(1f), active = filter == kind) { filter = kind }
            }
        }
        message?.let { Say(it, 13, Vx.Ember, modifier = Modifier.padding(top = 8.dp)) }
        LazyColumn(Modifier.weight(1f).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = items.filter { filter == "all" || it.kind == filter }
            if (shown.isEmpty()) item { Say(tr("Nothing here yet."), 14, Vx.Dim, center = true, modifier = Modifier.fillMaxWidth().padding(30.dp)) }
            items(shown, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).clickable {
                        message = null
                        if (item.kind == "note") scope.launch {
                            withContext(Dispatchers.IO) { runCatching { String(store.read(item.id), Charsets.UTF_8) } }
                                .onSuccess { note = Note(item.id, item.name, it) }.onFailure { message = tr("Could not open the note") }
                        } else viewing = item
                    }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Say(item.name, 15, bold = true, lines = 1)
                        Say("${item.kind.uppercase()} · " + java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(item.time)), 11, Vx.Dim)
                    }
                }
            }
        }
        Say(tr("Everything is encrypted on this phone. Uninstalling Vyom+ or clearing its data deletes it for good."), 11, Vx.Dim, center = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
    }
}

@Composable
private fun Field(value: String, hint: String, modifier: Modifier, size: Int, set: (String) -> Unit) {
    BasicTextField(
        value, set, modifier = modifier.clip(RoundedCornerShape(16.dp)).background(Vx.Panel).padding(16.dp),
        textStyle = TextStyle(color = Vx.Ivory, fontSize = size.sp), cursorBrush = SolidColor(Vx.Ember),
        decorationBox = { inner -> Box { if (value.isEmpty()) Say(hint, size, Vx.Dim); inner() } },
    )
}

/** Type a name, and sign with a finger if wanted. */
@Composable
private fun SignPad(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Signature.name(ctx)) }
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>().apply { addAll(Signature.strokes(ctx)) } }
    var current by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Say(tr("Your name and signature"), 20, bold = true)
        Field(name, tr("Your name"), Modifier.fillMaxWidth(), 18) { name = it.take(30) }
        Say(tr("Sign below with your finger. Leave it empty to show your name in handwriting."), 13, Vx.Dim)
        val ink = Vx.Ivory
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(Signature.SHAPE).clip(RoundedCornerShape(18.dp)).background(Vx.Panel)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        fun at(p: Offset) = (p.x / size.width).coerceIn(0f, 1f) to (p.y / size.height).coerceIn(0f, 1f)
                        val down = awaitFirstDown()
                        down.consume()
                        current = listOf(at(down.position))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            current = current + at(change.position)
                        }
                        strokes.add(current)
                        current = emptyList()
                    }
                },
        ) {
            (strokes + listOf(current)).forEach { s ->
                for (i in 0 until s.size) {
                    val a = s[i]
                    val b = s.getOrElse(i + 1) { a }
                    drawLine(ink, Offset(a.first * size.width, a.second * size.height), Offset(b.first * size.width, b.second * size.height), size.height * .035f, StrokeCap.Round)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VxButton(tr("CLEAR"), Modifier.weight(1f)) { strokes.clear() }
            VxButton(tr("SAVE"), Modifier.weight(1f), accent = true) { Signature.save(ctx, name, strokes.toList()); onClose() }
        }
    }
}
