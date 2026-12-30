package com.shiva.vyomplus.launcher

import android.app.PendingIntent
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

/** The notifications, Vyom+'s way: tap to open, swipe sideways to clear. */
@Composable
fun NotePanel(onClose: () -> Unit, top: Dp = 0.dp) {
    val ctx = LocalContext.current
    val all by NotifCounts.notes.collectAsState()
    val notes = all.filter { it.pkg !in LP.hidden }
    fun send(intent: PendingIntent?) {
        try { intent?.send() } catch (e: PendingIntent.CanceledException) {}
        onClose()
    }
    Box(Modifier.fillMaxSize().background(Vx.Graphite.copy(alpha = .97f)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = top).heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mono("Notifications", Vx.Ivory, 18, 0f, Modifier.weight(1f))
                if (notes.any { !it.ongoing }) VxButton("Clear all") { notes.filter { !it.ongoing }.forEach { NotifListener.dismiss(it.key) } }
                VxButton("Close", onClick = onClose)
            }
            if (notes.isEmpty()) {
                Mono("Nothing new. If this is always empty, allow notification access.", Vx.Dim, 12)
                VxButton("Notification access") { open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); onClose() }
            }
            notes.forEach { n ->
                key(n.key) {
                    var moved by remember { mutableFloatStateOf(0f) }
                    val secret = n.pkg in LP.lockedApps
                    Column(
                        Modifier.fillMaxWidth().graphicsLayer { translationX = moved; alpha = (1f - kotlin.math.abs(moved) / size.width).coerceIn(0f, 1f) }
                            .clip(RoundedCornerShape(22.dp)).background(Vx.Panel)
                            .pointerInput(n.ongoing) {
                                if (!n.ongoing) detectHorizontalDragGestures(
                                    onDragEnd = { if (kotlin.math.abs(moved) > size.width / 3f) NotifListener.dismiss(n.key) else moved = 0f },
                                    onDragCancel = { moved = 0f },
                                ) { change, amount -> change.consume(); moved += amount }
                            }
                            .clickable { send(n.open) }.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Mono(n.app, Vx.Dim, 10)
                        if (!secret && n.title.isNotBlank()) Mono(n.title, Vx.Ivory, 14, 0f, maxLines = 1)
                        Mono(if (secret) "New notification" else n.text, Vx.Dim, 12, 0f, maxLines = 3)
                        if (!secret && (n.canReply || n.buttons.isNotEmpty())) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (n.canReply) VxButton("Reply", accent = true) {
                                VyomPlusA11y.instance?.let { ReplyBox.show(it, n.key, n.title.ifBlank { n.app }, n.text); onClose() }
                            }
                            n.buttons.take(2).forEach { b -> VxButton(b.label) { send(b.intent) } }
                        }
                    }
                }
            }
        }
    }
}
