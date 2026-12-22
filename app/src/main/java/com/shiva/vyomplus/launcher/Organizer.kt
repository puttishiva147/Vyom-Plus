package com.shiva.vyomplus.launcher

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*
import org.json.JSONArray
import org.json.JSONObject

/** Three isolated launcher branches. Each branch keeps its own home layout and appearance. */
object BranchProfiles {
    private const val PREF = "vyomplus_branches"
    private const val SELECTED = "selected"
    private val defaultNames = listOf("BRANCH 1", "BRANCH 2", "BRANCH 3")
    fun names(ctx: Context): List<String> {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return defaultNames.indices.map { i -> p.getString("branch_name_$i", defaultNames[i]) ?: defaultNames[i] }
    }
    fun rename(ctx: Context, branch: Int, name: String) {
        if (branch in 0..2 && name.isNotBlank()) ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("branch_name_$branch", name.trim().take(24)).apply()
    }

    fun selected(ctx: Context): Int = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt(SELECTED, 0).coerceIn(0, 2)

    fun switch(ctx: Context, target: Int) {
        if (target !in 0..2 || target == selected(ctx)) return
        save(ctx, selected(ctx))
        load(ctx, target)
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt(SELECTED, target).apply()
    }

    fun initialize(ctx: Context) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!p.getBoolean("initialized", false)) {
            save(ctx, 0)
            p.edit().putBoolean("initialized", true).apply()
        } else load(ctx, selected(ctx))
    }

    private fun save(ctx: Context, branch: Int) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
        fun k(name: String) = "b${branch}_$name"
        p.putString(k("pins"), LP.pins.joinToString("|"))
            .putString(k("dock"), LP.dock.joinToString("|"))
            .putString(k("hidden"), LP.hidden.joinToString("|"))
            .putString(k("widgets"), LP.widgetIds.joinToString("|"))
        LP.widgetIds.forEach { id -> p.putInt(k("widgetSize_$id"), LP.widgetSizes[id] ?: 1) }
        p.putInt(k("accent"), LP.accent).putInt(k("shape"), LP.shape).putInt(k("iconThemeMode"), LP.iconThemeMode)
            .putInt(k("cols"), LP.cols).putInt(k("rows"), LP.rows).putInt(k("gridSpacing"), LP.gridSpacing)
            .putInt(k("iconScale"), LP.iconScale).putInt(k("clockStyle"), LP.clockStyle).putInt(k("clockPosition"), LP.clockPosition)
            .putInt(k("wallpaper"), LP.wallpaper).putString(k("customWallpaperUri"), LP.customWallpaperUri)
            .putInt(k("drawerCols"), LP.drawerCols).putInt(k("drawerSort"), LP.drawerSort)
            .putInt(k("dockSlots"), LP.dockSlots).putInt(k("labelScale"), LP.labelScale)
            .putInt(k("folderStyle"), LP.folderStyle).putInt(k("transitionStyle"), LP.transitionStyle)
            .putInt(k("swipeDown"), LP.swipeDown)
            .putBoolean(k("labels"), LP.labels).putBoolean(k("h24"), LP.h24)
            .putBoolean(k("doubleTapLock"), LP.doubleTapLock).putBoolean(k("haptics"), LP.haptics)
            .putBoolean(k("anim"), LP.anim).apply()
    }

    private fun load(ctx: Context, branch: Int) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        fun k(name: String) = "b${branch}_$name"
        fun list(name: String) = (p.getString(k(name), "") ?: "").split("|").filter { it.isNotBlank() }
        LP.pins.clear(); LP.pins.addAll(list("pins"))
        LP.dock.clear(); LP.dock.addAll(list("dock"))
        LP.hidden.clear(); LP.hidden.addAll(list("hidden"))
        LP.widgetIds.clear(); LP.widgetIds.addAll(list("widgets").mapNotNull { it.toIntOrNull() })
        LP.widgetSizes.clear(); LP.widgetIds.forEach { id -> LP.setWidgetSize(id, p.getInt(k("widgetSize_$id"), 1)) }
        LP.putInt("accent", p.getInt(k("accent"), LP.accent))
        LP.putInt("shape", p.getInt(k("shape"), LP.shape))
        LP.putInt("iconThemeMode", p.getInt(k("iconThemeMode"), LP.iconThemeMode))
        LP.putInt("cols", p.getInt(k("cols"), LP.cols))
        LP.putInt("rows", p.getInt(k("rows"), LP.rows))
        LP.putInt("gridSpacing", p.getInt(k("gridSpacing"), LP.gridSpacing))
        LP.putInt("iconScale", p.getInt(k("iconScale"), LP.iconScale))
        LP.putInt("clockStyle", p.getInt(k("clockStyle"), LP.clockStyle))
        LP.putInt("clockPosition", p.getInt(k("clockPosition"), LP.clockPosition))
        LP.putInt("wallpaper", p.getInt(k("wallpaper"), LP.wallpaper))
        LP.putString("customWallpaperUri", p.getString(k("customWallpaperUri"), LP.customWallpaperUri) ?: "")
        LP.putInt("drawerCols", p.getInt(k("drawerCols"), LP.drawerCols))
        LP.putInt("drawerSort", p.getInt(k("drawerSort"), LP.drawerSort))
        LP.putInt("dockSlots", p.getInt(k("dockSlots"), LP.dockSlots))
        LP.putInt("labelScale", p.getInt(k("labelScale"), LP.labelScale))
        LP.putInt("folderStyle", p.getInt(k("folderStyle"), LP.folderStyle))
        LP.putInt("transitionStyle", p.getInt(k("transitionStyle"), LP.transitionStyle))
        LP.putInt("swipeDown", p.getInt(k("swipeDown"), LP.swipeDown))
        LP.putBool("labels", p.getBoolean(k("labels"), LP.labels))
        LP.putBool("h24", p.getBoolean(k("h24"), LP.h24))
        LP.putBool("doubleTapLock", p.getBoolean(k("doubleTapLock"), LP.doubleTapLock))
        LP.putBool("haptics", p.getBoolean(k("haptics"), LP.haptics))
        LP.putBool("anim", p.getBoolean(k("anim"), LP.anim))
        LP.saveLists()
    }
}

object FolderLockStore {
    private const val PREF = "vyomplus_folder_lock"
    private const val KEY = "locked_folder_ids"
    private fun ids(ctx: Context): MutableSet<String> {
        val prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY)) {
            val legacy = ctx.getSharedPreferences("vyomplus_applock", Context.MODE_PRIVATE).getStringSet("locked_folders", emptySet())?.toMutableSet() ?: mutableSetOf()
            prefs.edit().putStringSet(KEY, legacy).apply()
            return legacy
        }
        return prefs.getStringSet(KEY, emptySet())?.toMutableSet() ?: mutableSetOf()
    }
    fun isLocked(ctx: Context, id: String): Boolean = id in ids(ctx)
    fun setLocked(ctx: Context, id: String, locked: Boolean) {
        val next = ids(ctx)
        if (locked) next.add(id) else next.remove(id)
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putStringSet(KEY, next).apply()
    }
}

data class VyomFolder(val id: String, val name: String, val packages: List<String>, val icon: String = "◈")

object FolderStore {
    private fun prefs(branch: Int) = "vyomplus_folders_${branch.coerceIn(0, 2)}"
    private const val KEY = "items"
    fun all(ctx: Context): List<VyomFolder> = all(ctx, BranchProfiles.selected(ctx))
    fun all(ctx: Context, branch: Int): List<VyomFolder> {
        val raw = ctx.getSharedPreferences(prefs(branch), Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val apps = o.optJSONArray("apps") ?: JSONArray()
                val savedIcon = o.optString("icon", "◈")
                VyomFolder(o.optString("id"), o.optString("name", "Folder"), (0 until apps.length()).map { apps.optString(it) }, if (savedIcon == "▦") "◈" else savedIcon)
            }
        } catch (_: Exception) { emptyList() }
    }
    fun allAcrossBranches(ctx: Context): List<Pair<String, VyomFolder>> {
        val names = BranchProfiles.names(ctx)
        return (0..2).flatMap { branch -> all(ctx, branch).map { names[branch] to it } }
    }
    private fun save(ctx: Context, folders: List<VyomFolder>) {
        val arr = JSONArray()
        folders.forEach { f ->
            val apps = JSONArray(); f.packages.distinct().forEach { apps.put(it) }
            arr.put(JSONObject().put("id", f.id).put("name", f.name).put("apps", apps).put("icon", f.icon))
        }
        ctx.getSharedPreferences(prefs(BranchProfiles.selected(ctx)), Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
    fun create(ctx: Context, name: String, packages: List<String>, icon: String = "◈") {
        val current = all(ctx).toMutableList()
        current.add(VyomFolder(java.util.UUID.randomUUID().toString(), name.ifBlank { "New Folder" }, packages.distinct(), icon))
        save(ctx, current)
    }
    fun rename(ctx: Context, id: String, name: String) = save(ctx, all(ctx).map { if (it.id == id) it.copy(name = name) else it })
    fun delete(ctx: Context, id: String) {
        save(ctx, all(ctx).filterNot { it.id == id })
        FolderLockStore.setLocked(ctx, id, false)
    }
    fun toggleApp(ctx: Context, id: String, pkg: String) = save(ctx, all(ctx).map { f ->
        if (f.id != id) f else f.copy(packages = if (pkg in f.packages) f.packages - pkg else f.packages + pkg)
    })
    fun reorder(ctx: Context, id: String, from: Int, to: Int) {
        val current = all(ctx).toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return
        val packages = current[index].packages.toMutableList()
        if (from !in packages.indices || to !in packages.indices || from == to) return
        val item = packages.removeAt(from); packages.add(to, item)
        current[index] = current[index].copy(packages = packages); save(ctx, current)
    }
    fun reorderFolders(ctx: Context, from: Int, to: Int) {
        val current = all(ctx).toMutableList()
        if (from !in current.indices || to !in current.indices || from == to) return
        val item = current.removeAt(from); current.add(to, item); save(ctx, current)
    }
}

@Composable
fun BranchBar(onFolders: () -> Unit, onManageBranches: () -> Unit) {
    val ctx = LocalContext.current
    var selected by remember { mutableIntStateOf(BranchProfiles.selected(ctx)) }
    var labels by remember { mutableStateOf(BranchProfiles.names(ctx)) }
    LaunchedEffect(HomeSignal.tick) { BranchProfiles.initialize(ctx); selected = BranchProfiles.selected(ctx); labels = BranchProfiles.names(ctx) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        labels.forEachIndexed { index, label ->
            VxButton(label, Modifier.weight(1f), active = selected == index) {
                if (selected != index) {
                    BranchProfiles.switch(ctx, index); selected = index; HomeSignal.tick++
                }
            }
        }
        VxButton("GROUPS", accent = true, onClick = onFolders)
        VxButton("EDIT", onClick = onManageBranches)
    }
}


@Composable
fun FolderShortcuts(repo: AppRepo, apps: List<AppInfo>, folders: List<VyomFolder>, onOpen: (String) -> Unit, onManage: () -> Unit, editMode: Boolean = false, onReorder: (List<VyomFolder>) -> Unit = {}) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        folders.forEachIndexed { index, folder ->
            var drag by remember(folder.id) { mutableStateOf(Offset.Zero) }
            val members = folder.packages.mapNotNull { pkg -> apps.firstOrNull { it.pkg == pkg && pkg !in LP.hidden } }.take(4)
            Column(
                Modifier.width(96.dp).offset { androidx.compose.ui.unit.IntOffset(drag.x.toInt(), drag.y.toInt()) }
                    .pointerInput(editMode, folder.id, folders) {
                        if (editMode) detectDragGestures(onDragEnd = { drag = Offset.Zero }, onDragCancel = { drag = Offset.Zero }) { change, amount ->
                            change.consume(); drag += amount
                            if (kotlin.math.abs(drag.x) > size.width * .55f) {
                                val target = (index + if (drag.x > 0) 1 else -1).coerceIn(0, folders.lastIndex)
                                FolderStore.reorderFolders(ctx, index, target); onReorder(FolderStore.all(ctx)); drag = Offset.Zero
                            }
                        }
                    }
                    .clip(RoundedCornerShape(20.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(20.dp))
                    .clickable { if (!editMode) onOpen(folder.id) }.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                    if (members.isEmpty()) Text(folder.icon, color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 34.sp))
                    else Column(verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        members.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { AppIcon(repo, it.pkg, 25.dp) } } }
                        Text(folder.icon, color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 12.sp))
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(folder.name, color = Vx.Ivory, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("${members.size} APPS", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp))
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FolderManagerDialog(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, initialFolderId: String? = null, onFoldersChanged: (List<VyomFolder>) -> Unit = {}) {
    val ctx = LocalContext.current
    var folders by remember { mutableStateOf(FolderStore.all(ctx)) }
    var newName by remember { mutableStateOf("") }
    var newIcon by remember { mutableStateOf("◈") }
    var selectedApps by remember { mutableStateOf(setOf<String>()) }
    var editing by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    var pendingLockedApp by remember { mutableStateOf<AppInfo?>(null) }
    var openFolder by remember { mutableStateOf(initialFolderId) }
    var query by remember { mutableStateOf("") }
    var pendingLockedFolder by remember { mutableStateOf<String?>(null) }
    var folderPin by remember { mutableStateOf("") }
    var folderPinError by remember { mutableStateOf("") }
    val folder = folders.firstOrNull { it.id == openFolder }
    fun requestOpenFolder(id: String) {
        if (FolderLockStore.isLocked(ctx, id)) { pendingLockedFolder = id; folderPin = ""; folderPinError = "" }
        else openFolder = id
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(.94f).heightIn(min = 420.dp, max = 690.dp).clip(RoundedCornerShape(28.dp))
                .background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(28.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (folder != null) TextButton(onClick = { openFolder = null; query = "" }) { Text("‹", color = Vx.Ivory, style = androidx.compose.ui.text.TextStyle(fontSize = 26.sp)) }
                Column(Modifier.weight(1f)) {
                    Text(folder?.name ?: "FOLDERS", color = Vx.Ivory, style = androidx.compose.ui.text.TextStyle(fontSize = 19.sp))
                    Text(if (folder != null) "${folder.packages.size} APPS · DRAG TO REORDER" else "YOUR APP GROUPS", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp, letterSpacing = 1.2.sp))
                }
                TextButton(onClick = onClose) { Text("DONE", color = LocalAccent.current) }
            }
            if (folder != null) {
                val members = folder.packages.mapNotNull { pkg -> apps.firstOrNull { it.pkg == pkg && pkg !in LP.hidden } }
                if (members.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("This folder is empty", color = Vx.Dim) }
                else LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(members, key = { it.pkg }) { app ->
                        val index = members.indexOfFirst { it.pkg == app.pkg }
                        var drag by remember(app.pkg) { mutableStateOf(Offset.Zero) }
                        Column(Modifier.fillMaxWidth().offset { androidx.compose.ui.unit.IntOffset(drag.x.toInt(), drag.y.toInt()) }
                            .pointerInput(folder.id, members) {
                                detectDragGestures(onDragEnd = { drag = Offset.Zero }, onDragCancel = { drag = Offset.Zero }) { change, amount ->
                                    change.consume(); drag += amount
                                    val cellW = size.width.toFloat().coerceAtLeast(1f); val cellH = size.height.toFloat().coerceAtLeast(1f)
                                    if (drag.y > cellH * 1.15f) {
                                        FolderStore.toggleApp(ctx, folder.id, app.pkg)
                                        folders = FolderStore.all(ctx); onFoldersChanged(folders); drag = Offset.Zero
                                    } else if (kotlin.math.abs(drag.x) > cellW * .65f || kotlin.math.abs(drag.y) > cellH * .65f) {
                                        val delta = (drag.x / cellW).toInt() + (drag.y / cellH).toInt() * 4
                                        FolderStore.reorder(ctx, folder.id, index, (index + delta).coerceIn(0, members.lastIndex))
                                        folders = FolderStore.all(ctx); drag = Offset.Zero
                                    }
                                }
                            }.clickable {
                                if (app.pkg in LP.lockedApps) pendingLockedApp = app
                                else if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}")
                            },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box { AppIcon(repo, app.pkg, 52.dp); Text("−", Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(8.dp)).background(Vx.Panel).clickable { FolderStore.toggleApp(ctx, folder.id, app.pkg); folders = FolderStore.all(ctx); onFoldersChanged(folders) }.padding(horizontal = 5.dp), color = LocalAccent.current) }
                            Text(app.label, color = Vx.Ivory, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp))
                        }
                    }
                }
                Text("Tap to open · Drag down to remove · Drag to rearrange", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp))
                var showAddApps by remember(folder.id) { mutableStateOf(false) }
                var addQuery by remember(folder.id) { mutableStateOf("") }
                TextButton(onClick = { showAddApps = !showAddApps; addQuery = "" }) {
                    Text(if (showAddApps) "CLOSE APP PICKER" else "ADD APPS TO THIS FOLDER", color = LocalAccent.current)
                }
                if (showAddApps) {
                    androidx.compose.material3.OutlinedTextField(
                        value = addQuery, onValueChange = { addQuery = it }, modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search apps to add") }, singleLine = true,
                    )
                    Text("Tap an app or drag it upward into this folder", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4), modifier = Modifier.heightIn(max = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        items(apps.filter { it.pkg !in LP.hidden && it.pkg !in folder.packages && (addQuery.isBlank() || it.label.contains(addQuery, true)) }, key = { it.pkg }) { app ->
                            var addDrag by remember(app.pkg) { mutableStateOf(Offset.Zero) }
                            Column(
                                Modifier.offset { androidx.compose.ui.unit.IntOffset(addDrag.x.toInt(), addDrag.y.toInt()) }
                                    .pointerInput(folder.id, app.pkg) {
                                        detectDragGesturesAfterLongPress(
                                            onDragEnd = {
                                                if (addDrag.y < -24f) {
                                                    FolderStore.toggleApp(ctx, folder.id, app.pkg)
                                                    folders = FolderStore.all(ctx); onFoldersChanged(folders)
                                                }
                                                addDrag = Offset.Zero
                                            },
                                            onDragCancel = { addDrag = Offset.Zero },
                                        ) { change, amount -> change.consume(); addDrag += amount }
                                    }
                                    .clickable {
                                        FolderStore.toggleApp(ctx, folder.id, app.pkg)
                                        folders = FolderStore.all(ctx); onFoldersChanged(folders)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIcon(repo, app.pkg, 36.dp)
                                Text(app.label, color = Vx.Ivory, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp))
                            }
                        }
                    }
                }
            } else {
                androidx.compose.material3.OutlinedTextField(value = newName, onValueChange = { newName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("New folder name") }, singleLine = true)
                Text("CHOOSE FOLDER ICON", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, letterSpacing = 1.sp))
                val folderIcons = listOf(
                    "◉" to "COMMUNICATION", "♧" to "SOCIAL", "▤" to "WORK",
                    "▣" to "EDUCATION", "▶" to "VIDEO", "♫" to "MEDIA",
                    "⚒" to "TOOLS", "⌘" to "UTILITY", "◇" to "SECURITY",
                    "✧" to "GAMES", "⚙" to "SYSTEM", "◈" to "OTHER",
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    folderIcons.forEach { (symbol, label) ->
                        Column(
                            Modifier.width(66.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (newIcon == symbol) LocalAccent.current.copy(alpha = .16f) else Color(0xFF202024))
                                .border(1.dp, if (newIcon == symbol) LocalAccent.current else Vx.Edge, RoundedCornerShape(12.dp))
                                .clickable { newIcon = symbol }.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(symbol, color = if (newIcon == symbol) LocalAccent.current else Vx.Ivory, style = androidx.compose.ui.text.TextStyle(fontSize = 20.sp))
                            Text(label, color = Vx.Dim, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontSize = 7.sp, letterSpacing = .2.sp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("EXISTING FOLDERS", color = Vx.Dim, modifier = Modifier.weight(1f), style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, letterSpacing = 1.sp))
                    TextButton(onClick = { if (newName.isNotBlank()) { FolderStore.create(ctx, newName.trim(), selectedApps.toList(), newIcon); folders = FolderStore.all(ctx); onFoldersChanged(folders); newName = ""; newIcon = "◈"; selectedApps = emptySet() } }) { Text("CREATE", color = LocalAccent.current) }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(folders, key = { it.id }) { f ->
                        var folderDrag by remember(f.id) { mutableStateOf(Offset.Zero) }
                        val folderIndex = folders.indexOfFirst { it.id == f.id }
                        Row(
                            Modifier.fillMaxWidth()
                                .offset { androidx.compose.ui.unit.IntOffset(folderDrag.x.toInt(), folderDrag.y.toInt()) }
                                .pointerInput(f.id, folders) {
                                    detectDragGesturesAfterLongPress(
                                        onDragEnd = {
                                            val direction = when {
                                                folderDrag.y > size.height * .4f -> 1
                                                folderDrag.y < -size.height * .4f -> -1
                                                else -> 0
                                            }
                                            val target = (folderIndex + direction).coerceIn(0, folders.lastIndex)
                                            if (folderIndex >= 0 && target != folderIndex) {
                                                FolderStore.reorderFolders(ctx, folderIndex, target)
                                                folders = FolderStore.all(ctx); onFoldersChanged(folders)
                                            }
                                            folderDrag = Offset.Zero
                                        },
                                        onDragCancel = { folderDrag = Offset.Zero },
                                    ) { change, amount -> change.consume(); folderDrag += amount }
                                }
                                .clip(RoundedCornerShape(14.dp)).background(Color(0xFF202024))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).clickable { requestOpenFolder(f.id) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(f.icon, color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 19.sp))
                                    Spacer(Modifier.width(8.dp)); Text(f.name, color = Vx.Ivory)
                                }
                                Text("${f.packages.size} apps", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp))
                            }
                            TextButton(onClick = { val i = folders.indexOfFirst { it.id == f.id }; if (i > 0) { FolderStore.reorderFolders(ctx, i, i - 1); folders = FolderStore.all(ctx); onFoldersChanged(folders) } }) { Text("↑", color = Vx.Ivory) }
                            TextButton(onClick = { val i = folders.indexOfFirst { it.id == f.id }; if (i >= 0 && i < folders.lastIndex) { FolderStore.reorderFolders(ctx, i, i + 1); folders = FolderStore.all(ctx); onFoldersChanged(folders) } }) { Text("↓", color = Vx.Ivory) }
                            TextButton(onClick = { editing = f.id; editName = f.name }) { Text("RENAME") }
                            TextButton(onClick = { FolderStore.delete(ctx, f.id); folders = FolderStore.all(ctx); onFoldersChanged(folders) }) { Text("DELETE") }
                        }
                    }
                }
                Text("ADD APPS TO A NEW FOLDER", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, letterSpacing = 1.sp))
                androidx.compose.material3.OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Search installed apps") }, singleLine = true)
                LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.heightIn(max = 160.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(apps.filter { it.pkg !in LP.hidden && (query.isBlank() || it.label.contains(query, true)) }, key = { it.pkg }) { app ->
                        Column(Modifier.clickable { selectedApps = if (app.pkg in selectedApps) selectedApps - app.pkg else selectedApps + app.pkg }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box { AppIcon(repo, app.pkg, 36.dp); if (app.pkg in selectedApps) Text("✓", color = LocalAccent.current) }
                            Text(app.label, color = Vx.Ivory, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp))
                        }
                    }
                }
            }
        }
    }
    pendingLockedApp?.let { app -> ProtectedAppLaunchDialog(repo, app, onDismiss = { pendingLockedApp = null }, onLaunched = {}) }
    if (pendingLockedFolder != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = { pendingLockedFolder = null; folderPin = ""; folderPinError = "" },
        containerColor = Vx.Panel,
        title = { Text("Unlock folder", color = Vx.Ivory) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Enter your existing VYOM security PIN to view this folder.", color = Vx.Dim)
            PinKeypad(value = folderPin, onValueChange = { folderPin = it; folderPinError = "" }, title = "FOLDER PROTECTED", subtitle = "Folder Lock only", error = folderPinError, compact = true)
        } },
        confirmButton = { TextButton(onClick = { if (VyomPinVault.verify(ctx, folderPin)) { openFolder = pendingLockedFolder; pendingLockedFolder = null; folderPin = "" } else folderPinError = "Incorrect PIN" }) { Text("UNLOCK", color = LocalAccent.current) } },
        dismissButton = { TextButton(onClick = { pendingLockedFolder = null; folderPin = "" }) { Text("CANCEL", color = Vx.Dim) } },
    )
    if (editing != null) androidx.compose.material3.AlertDialog(onDismissRequest = { editing = null }, title = { Text("Rename folder") }, text = { androidx.compose.material3.OutlinedTextField(editName, { editName = it }, singleLine = true) }, confirmButton = { TextButton(onClick = { editing?.let { FolderStore.rename(ctx, it, editName.trim()) }; folders = FolderStore.all(ctx); onFoldersChanged(folders); editing = null }) { Text("SAVE") } }, dismissButton = { TextButton(onClick = { editing = null }) { Text("CANCEL") } })
}

@Composable
fun BranchManagerDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var names by remember { mutableStateOf(BranchProfiles.names(ctx)) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Vx.Panel,
        title = { Text("MANAGE BRANCHES", color = Vx.Ivory) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                names.forEachIndexed { index, name ->
                    OutlinedTextField(
                        value = name,
                        onValueChange = { value -> names = names.toMutableList().also { it[index] = value } },
                        label = { Text("Branch ${index + 1}") },
                        singleLine = true,
                    )
                }
                Text("Each branch keeps its own apps, dock, widgets, folders, wallpaper and appearance.", color = Vx.Dim)
            }
        },
        confirmButton = {
            TextButton(onClick = { names.forEachIndexed { i, name -> BranchProfiles.rename(ctx, i, name) }; onClose() }) { Text("SAVE") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("CANCEL") } },
    )
}
