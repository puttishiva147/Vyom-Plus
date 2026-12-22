@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.shiva.vyomplus.launcher

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

/** The pill on the home screen that opens search. */
@Composable
fun SearchPill(onClick: () -> Unit) {
    val shape = RoundedCornerShape(Vx.corner.dp)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(shape).background(Vx.Panel.copy(alpha = .85f))
            .border(1.dp, Vx.Edge, shape).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    ) { Mono("⌕  Search apps and the web", Vx.Dim, 12) }
}

@Composable
fun SearchScreen(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, onLaunch: (AppInfo) -> Unit, onMenu: (AppInfo) -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val q = query.trim()
    // Names that start with the text come before names that merely contain it.
    val results = apps.filter { it.pkg !in LP.hidden && (q.isEmpty() || repo.label(it).contains(q, ignoreCase = true)) }
        .sortedByDescending { q.isNotEmpty() && repo.label(it).startsWith(q, ignoreCase = true) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    FullScreen("Search", onClose) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
            placeholder = { Mono("Apps or web", Vx.Dim, 13) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = {
                if (q.isNotEmpty()) { val first = results.firstOrNull(); onClose(); if (first != null) onLaunch(first) else webSearch(ctx, q) }
            }),
        )
        Spacer(Modifier.height(10.dp))
        if (q.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("Web", Modifier.weight(1f)) { webSearch(ctx, q) }
            VxButton("Play Store", Modifier.weight(1f)) { open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q)))) }
            VxButton("Maps", Modifier.weight(1f)) { open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)))) }
        }
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f)) {
            items(results, key = { it.pkg }) { app ->
                Column(
                    Modifier.combinedClickable(onClick = { onClose(); onLaunch(app) }, onLongClick = { onMenu(app) }).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIcon(repo, app.pkg, 52.dp)
                    Mono(repo.label(app), Vx.Ivory, 10, maxLines = 1)
                }
            }
        }
    }
}
