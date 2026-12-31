package com.shiva.vyomplus.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.shiva.vyomplus.ui.*

private val PICTURES = listOf(
    "wifi", "bluetooth", "data", "airplane", "torch", "sun", "bell", "theme", "dnd", "music", "camera", "lock", "power",
    "location", "tv", "people", "work", "games", "health", "food", "travel", "security", "finance", "chat", "search",
)

/** The picture chosen for each control; anything not listed keeps its own. */
fun tileIcons(): Map<String, String> = LP.tileIcons.split(';').mapNotNull { it.split('=').takeIf { p -> p.size == 2 }?.let { p -> p[0] to p[1] } }.toMap()

private val PANELS = listOf(0, 0xFF000000.toInt(), 0xFF0E1A2B.toInt(), 0xFF1B1030.toInt(), 0xFF0F241C.toInt(), 0xFF2A1215.toInt(), 0xFF2B2117.toInt())

private val SECTIONS = listOf("settings" to "Settings buttons", "connect" to "Connections and music", "sliders" to "Sliders", "tiles" to "Tiles")

/** Section ids in their saved order; false means hidden. */
fun quickSections(): List<Pair<String, Boolean>> {
    val saved = LP.quickSections.split(',').filter { it.isNotBlank() }.map { it.removePrefix("-") to !it.startsWith("-") }
        .filter { s -> SECTIONS.any { it.first == s.first } }
    return saved + SECTIONS.filter { s -> saved.none { it.first == s.first } }.map { it.first to true }
}

private fun keepSections(list: List<Pair<String, Boolean>>) = LP.putString("quickSections", list.joinToString(",") { (if (it.second) "" else "-") + it.first })

/** Everything about the look of the control centre, changed where it is seen. Hold a tile and drag it. */
@Composable
fun QuickEditor(tiles: List<TileSpec>, labels: Map<String, String>, save: (List<TileSpec>) -> Unit, done: () -> Unit) {
    val latest by rememberUpdatedState(tiles)
    var selected by remember { mutableStateOf<String?>(null) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val places = remember { HashMap<String, Rect>() }
    val icons = tileIcons()

    Mono("Sections: move up, or hide", Vx.Dim, 11)
    val sections = quickSections()
    sections.forEachIndexed { i, (id, on) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Mono(SECTIONS.first { it.first == id }.second, if (on) Vx.Ivory else Vx.Dim, 12, 0f, Modifier.weight(1f))
            VxButton("↑") { if (i > 0) keepSections(sections.toMutableList().apply { add(i - 1, removeAt(i)) }) }
            VxButton(if (on) "Hide" else "Show") { keepSections(sections.map { if (it.first == id) id to !on else it }) }
        }
    }
    Mono("Tiles in a row", Vx.Dim, 11)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(4, 5).forEach { n -> VxButton("$n", Modifier.weight(1f), accent = LP.tileColumns.coerceAtLeast(4) == n) { LP.putInt("tileColumns", n) } }
    }
    Mono("Theme colour", Vx.Dim, 11)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ACCENTS.forEachIndexed { i, c -> Dot(c, LP.cAccent == 0 && i == LP.accent) { LP.putInt("cAccent", 0); LP.putInt("accent", i) } }
    }
    Mono("Panel colour", Vx.Dim, 11)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PANELS.forEach { c -> Dot(if (c == 0) Vx.Graphite else Color(c), LP.cQuick == c) { LP.putInt("cQuick", c) } }
    }
    Mono("Tile shape", Vx.Dim, 11)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Circle", "Rounded", "Square").forEachIndexed { i, name -> VxButton(name, Modifier.weight(1f), accent = LP.tileShape == i) { LP.putInt("tileShape", i) } }
    }

    Mono("Hold and drag to move. Tap a tile to change it.", Vx.Dim, 11)
    Column(
        Modifier.fillMaxWidth().onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { at -> finger = at + origin; dragged = places.entries.firstOrNull { it.value.contains(finger) }?.key },
                    onDragEnd = { dragged = null },
                    onDragCancel = { dragged = null },
                ) { change, amount ->
                    change.consume()
                    finger += amount
                    val moving = latest.firstOrNull { it.id == dragged } ?: return@detectDragGesturesAfterLongPress
                    val over = places.entries.firstOrNull { it.key != moving.id && it.value.contains(finger) }?.key
                    val to = latest.indexOfFirst { it.id == over }
                    if (to >= 0) save(latest.toMutableList().apply { remove(moving); add(to, moving) })
                }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { spec ->
                    key(spec.id) {
                        val held = dragged == spec.id
                        val shape = RoundedCornerShape(18.dp)
                        Column(
                            Modifier.weight(1f).zIndex(if (held) 1f else 0f)
                                .onGloballyPositioned { places[spec.id] = it.boundsInRoot() }
                                .graphicsLayer { val s = if (held) 1.12f else 1f; scaleX = s; scaleY = s }
                                .clip(shape).background(Vx.Ghost)
                                .border(1.5.dp, if (held || selected == spec.id) LocalAccent.current else Color.Transparent, shape)
                                .clickable { selected = spec.id }.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            VIcon(icons[spec.id] ?: spec.id, Vx.Ivory, 24.dp)
                            Spacer(Modifier.height(4.dp))
                            Mono(labels[spec.id].orEmpty(), Vx.Dim, 9, maxLines = 1)
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    tiles.firstOrNull { it.id == selected }?.let { spec ->
        Mono("Icon for ${labels[spec.id]}", Vx.Dim, 11)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(spec.id) + PICTURES.filter { it != spec.id }).forEach { picture ->
                val on = (icons[spec.id] ?: spec.id) == picture
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(if (on) LocalAccent.current else Vx.Ghost).clickable {
                        val next = if (picture == spec.id) icons - spec.id else icons + (spec.id to picture)
                        LP.putString("tileIcons", next.entries.joinToString(";") { "${it.key}=${it.value}" })
                    },
                    contentAlignment = Alignment.Center,
                ) { VIcon(picture, if (on) onColor(LocalAccent.current) else Vx.Ivory, 20.dp) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("Remove", Modifier.weight(1f)) { save(tiles - spec); selected = null }
            VxButton(if (spec.wide) "Make small" else "Make wide", Modifier.weight(1f)) { save(tiles.map { if (it.id == spec.id) it.copy(wide = !it.wide) else it }) }
        }
    }

    val missing = labels.keys.filter { id -> tiles.none { it.id == id } }
    missing.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { id -> VxButton("+ ${labels[id]}", Modifier.weight(1f)) { save(tiles + TileSpec(id, false)) } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VxButton("Reset", Modifier.weight(1f)) { LP.reset("tiles", "tileIcons", "tileShape", "cQuick", "quickSections", "tileColumns") }
        VxButton("Done", Modifier.weight(1f), accent = true, onClick = done)
    }
}

@Composable
private fun Dot(color: Color, on: Boolean, pick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(color).border(if (on) 3.dp else 1.dp, if (on) Vx.Ivory else Vx.Edge, CircleShape).clickable(onClick = pick))
}
