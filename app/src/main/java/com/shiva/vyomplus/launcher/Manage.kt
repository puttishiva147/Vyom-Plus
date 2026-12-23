package com.shiva.vyomplus.launcher

/* Pieces shared by the two folder systems' screens: a draggable grid, icon choice and app selection. They hold no folder data. */

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.delay

/** Somewhere a dragged item can be dropped, shown along the bottom while dragging. */
class DropZone<T>(val label: String, val accept: (T) -> Unit)

/**
 * A grid where a tap opens, a hold without moving asks for options, and a hold-and-drag rearranges or
 * drops onto a [DropZone].
 */
@Composable
fun <T> DragGrid(
    items: List<T>, columns: Int, key: (T) -> String, modifier: Modifier,
    onTap: (T) -> Unit, onHold: (T) -> Unit, onMove: (Int, Int) -> Unit,
    zones: List<DropZone<T>> = emptyList(), cell: @Composable (T) -> Unit,
) {
    val grid = rememberLazyGridState()
    val buzz = rememberBuzz()
    var dragged by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var travelled by remember { mutableFloatStateOf(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // The gesture handlers outlive recompositions, so they read the newest values through these.
    val latestItems by rememberUpdatedState(items)
    val latestZones by rememberUpdatedState(zones)
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val move by rememberUpdatedState(onMove)
    val barPx = with(LocalDensity.current) { 64.dp.toPx() }
    val edgePx = with(LocalDensity.current) { 56.dp.toPx() }
    fun infoAt(p: Offset) = grid.layoutInfo.visibleItemsInfo.firstOrNull {
        p.x >= it.offset.x && p.x < it.offset.x + it.size.width && p.y >= it.offset.y && p.y < it.offset.y + it.size.height
    }
    val inZone = dragged != null && zones.isNotEmpty() && finger.y > size.height - barPx
    val zoneIndex = if (size.width == 0 || zones.isEmpty()) 0 else (finger.x / size.width * zones.size).toInt().coerceIn(0, zones.lastIndex)

    LaunchedEffect(dragged) {
        while (dragged != null) {
            val step = when {
                zones.isEmpty() && finger.y > size.height - edgePx -> 14f
                zones.isNotEmpty() && finger.y > size.height - barPx - edgePx && finger.y <= size.height - barPx -> 14f
                finger.y < edgePx -> -14f
                else -> 0f
            }
            if (step != 0f && travelled > 30f) grid.scrollBy(step)
            delay(16)
        }
    }

    Box(modifier.onSizeChanged { size = it }) {
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { p -> infoAt(p)?.let { latestItems.getOrNull(it.index) }?.let { tap(it) } } }
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = start@{ p ->
                            val info = infoAt(p) ?: return@start
                            val item = latestItems.getOrNull(info.index) ?: return@start
                            buzz()
                            dragged = key(item); finger = p; travelled = 0f
                            grab = p - Offset(info.offset.x.toFloat(), info.offset.y.toFloat())
                        },
                        onDrag = { change, amount -> change.consume(); finger += amount; travelled += amount.getDistance() },
                        onDragEnd = {
                            val from = latestItems.indexOfFirst { key(it) == dragged }
                            val item = latestItems.getOrNull(from)
                            val zones = latestZones
                            if (item != null) {
                                if (travelled < viewConfiguration.touchSlop * 1.5f) hold(item)
                                else if (zones.isNotEmpty() && finger.y > size.height - barPx) {
                                    zones[(finger.x / size.width * zones.size).toInt().coerceIn(0, zones.lastIndex)].accept(item)
                                } else infoAt(finger)?.let { move(from, it.index) }
                            }
                            dragged = null
                        },
                        onDragCancel = { dragged = null },
                    )
                },
            state = grid,
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
                val lifted = dragged == key(item)
                Box(
                    Modifier.zIndex(if (lifted) 1f else 0f).semantics { onClick { onTap(item); true } }.graphicsLayer {
                        if (lifted) {
                            val info = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                            if (info != null) {
                                translationX = finger.x - grab.x - info.offset.x
                                translationY = finger.y - grab.y - info.offset.y
                            }
                            scaleX = 1.06f; scaleY = 1.06f; alpha = .92f
                        }
                    }
                ) { cell(item) }
            }
        }
        if (dragged != null && zones.isNotEmpty()) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            zones.forEachIndexed { i, zone ->
                val over = inZone && i == zoneIndex
                val fill = if (over) LocalAccent.current else Vx.Panel
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(fill).border(1.dp, Vx.Edge, RoundedCornerShape(16.dp)).padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) { Mono(zone.label, if (over) onColor(fill) else Vx.Ivory, 10, maxLines = 2) }
            }
        }
    }
}

@Composable
fun IconChoice(selected: String, tint: Color, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ICON_KEYS.forEach { key ->
            val on = vectorIconKey(selected) == key
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Vx.Ghost else Vx.Panel)
                    .border(1.5.dp, if (on) tint else Vx.Edge, RoundedCornerShape(14.dp)).clickable { onPick(key) },
                contentAlignment = Alignment.Center,
            ) { VIcon(key, if (on) tint else Vx.Dim, 26.dp) }
        }
    }
}

/** Full-screen multi-select of apps. */
@Composable
fun AppChecklist(repo: AppRepo, title: String, apps: List<AppInfo>, initial: Set<String>, onDone: (Set<String>) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(initial) }
    val shown = apps.filter { query.isBlank() || repo.label(it).contains(query.trim(), ignoreCase = true) }
    androidx.activity.compose.BackHandler { onClose() }
    FullScreen(title, onClose) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search apps") }, singleLine = true)
        LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown, key = { it.pkg }) { app ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel)
                        .clickable { chosen = if (app.pkg in chosen) chosen - app.pkg else chosen + app.pkg }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(repo, app.pkg, 40.dp); Spacer(Modifier.width(12.dp))
                    Mono(repo.label(app), Vx.Ivory, 12, 0f, Modifier.weight(1f))
                    Checkbox(app.pkg in chosen, null)
                }
            }
        }
        VxButton("Save", Modifier.fillMaxWidth(), accent = true) { onDone(chosen) }
    }
}
