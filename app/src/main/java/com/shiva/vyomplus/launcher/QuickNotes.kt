package com.shiva.vyomplus.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*
import org.json.JSONArray

/** Quick notes and saved clipboard text, kept on the phone. Private notes stay separately in My Space. */
class NotesActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent { VyomPlusTheme { QuickNotes(::finish) } }
    }
}

private fun store(ctx: Context) = ctx.getSharedPreferences("vyomplus_clips", Context.MODE_PRIVATE)
private fun load(ctx: Context): List<String> = try {
    JSONArray(store(ctx).getString("list", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } }
} catch (e: Exception) { emptyList() }

@Composable
private fun QuickNotes(close: () -> Unit) {
    val ctx = LocalContext.current
    var notes by remember { mutableStateOf(load(ctx)) }
    var draft by remember { mutableStateOf("") }
    fun save(next: List<String>) { notes = next.take(60); store(ctx).edit().putString("list", JSONArray(notes).toString()).apply() }
    fun add(text: String) { if (text.isNotBlank()) save(listOf(text.trim()) + (notes - text.trim())) }
    val clipboard = remember { ctx.getSystemService(ClipboardManager::class.java) }
    Box(Modifier.fillMaxSize().background(Color(0x88000000)).pointerInput(Unit) { detectTapGestures { close() } }, contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(.7f).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Vx.Graphite)
                .pointerInput(Unit) { detectTapGestures {} }.navigationBarsPadding().imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mono("Notes and clipboard", Vx.Ivory, 17, 0f, Modifier.weight(1f))
                VxButton("Close", onClick = close)
            }
            BasicTextField(
                draft, { draft = it }, cursorBrush = SolidColor(LocalAccent.current), textStyle = TextStyle(color = Vx.Ivory, fontSize = 15.sp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).padding(14.dp).heightIn(min = 40.dp, max = 100.dp),
                decorationBox = { field -> if (draft.isEmpty()) Mono("Write a note", Vx.Dim, 13); field() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VxButton("Save note", Modifier.weight(1f), accent = true) { add(draft); draft = "" }
                VxButton("Save copied text", Modifier.weight(1f)) {
                    val copied = clipboard.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                    if (copied.isBlank()) toast(ctx, "Nothing is copied") else add(copied)
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (notes.isEmpty()) Mono("Nothing saved yet. Tap a saved item to copy it again.", Vx.Dim, 12)
                notes.forEach { note ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).clickable {
                            clipboard.setPrimaryClip(ClipData.newPlainText("Vyom+", note)); toast(ctx, "Copied"); close()
                        }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Mono(note, Vx.Ivory, 13, 0f, Modifier.weight(1f), maxLines = 4)
                        Mono("Delete", Vx.Dim, 11, 0f, Modifier.clickable { save(notes - note) }.padding(8.dp))
                    }
                }
            }
            VxButton("Private notes in My Space", Modifier.fillMaxWidth()) {
                open(ctx, Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java)); close()
            }
        }
    }
}
