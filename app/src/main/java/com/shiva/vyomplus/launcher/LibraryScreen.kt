package com.shiva.vyomplus.launcher

/* The App Library and its own folders. Nothing here reads or writes home screen folders. */

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.Offset
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*

@Composable
fun LeftAppLibrary(
    repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, onMenu: (AppInfo) -> Unit,
    onSettings: () -> Unit, onHidden: () -> Unit,
) {
    val ctx = LocalContext.current
    val profile = BranchProfiles.selected(ctx)
    val state = remember(LibraryStore.revision, profile) { LibraryStore.load(ctx, profile) }
    var openId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf<List<String>?>(null) } // apps to put in the new folder
    var actions by remember { mutableStateOf<AppInfo?>(null) }
    var moving by remember { mutableStateOf<AppInfo?>(null) }
    var adding by remember { mutableStateOf(false) }
    var unlockThen by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var lockedApp by remember { mutableStateOf<AppInfo?>(null) }

    val visible = apps.filter { it.pkg !in LP.hidden && (LP.clonesInLibrary || !isCloneKey(it.pkg)) }
    val sorted = when (LP.drawerSort) { 1 -> visible.reversed(); 2 -> visible.sortedBy { it.pkg }; else -> visible }
    val auto = remember(sorted) { LinkedHashMap<String, String>().apply { sorted.forEach { put(it.pkg, appCategoryId(ctx, it)) } } }
    val byPkg = visible.associateBy { it.pkg }
    fun members(id: String) = state.members(id, auto).mapNotNull { byPkg[it] }
    fun update(change: (LibState) -> LibState) = LibraryStore.update(ctx, change)
    fun launch(app: AppInfo) {
        if (app.pkg in LP.lockedApps) lockedApp = app
        else if (repo.launch(app.pkg)) onClose() else toast(ctx, "Cannot open ${app.label}")
    }
    /** Runs [then] at once, or after the PIN if the folder is locked. */
    fun guarded(id: String, then: () -> Unit) {
        if (FolderLockStore.isLocked(ctx, id)) unlockThen = id to then else then()
    }

    val open = openId?.let { state.group(it) }
    BackHandler(enabled = open != null || query.isNotEmpty()) { if (query.isNotEmpty()) query = "" else openId = null }

    // Registered last, so Back closes whatever is on top first.
    BackHandler(enabled = actions != null || moving != null || editing != null) {
        actions = null; moving = null; editing = null
    }

    Column(
        Modifier.fillMaxSize().background((if (LP.cLibrary != 0) Color(LP.cLibrary) else Vx.Graphite).copy(alpha = LP.libraryAlpha / 100f))
            .clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (open != null) RoundButton({ Mono("‹", Vx.Ivory, 20) }) { openId = null }
            // Holding the title is the quiet way into hidden apps, which still asks for the PIN.
            Column(Modifier.weight(1f).pointerInput(Unit) { detectTapGestures(onLongPress = { onHidden() }) }) {
                Mono(open?.name ?: "App Library", Vx.Ivory, 19, 1f, maxLines = 1)
                Mono("${if (open != null) members(open.id).size else visible.count { it.pkg !in state.removed }} apps", Vx.Dim, 10)
            }
            if (open == null) RoundButton({ VIcon("folder", Vx.Ivory, 22.dp) }) { creating = emptyList() }
            else RoundButton({ VIcon("edit", Vx.Ivory, 22.dp) }) { guarded(open.id) { editing = open.id } }
            if (open == null) RoundButton({ VIcon("settings", Vx.Ivory, 24.dp) }) { onSettings() }
            RoundButton({ Mono("×", Vx.Ivory, 20) }) { onClose() }
        }
        // The keyboard's search key opens the first match.
        val q = query.trim()
        // Inside a folder the search looks in that folder; if nothing is there, in all apps.
        fun matching(list: List<AppInfo>) = list.filter { matchesQuery(repo.label(it), q) || it.pkg.contains(q, true) }
            .sortedByDescending { repo.label(it).startsWith(q, ignoreCase = true) }
        val found = if (q.isEmpty()) emptyList() else open?.let { matching(members(it.id)).ifEmpty { null } } ?: matching(visible).let { all -> val away = appsInLockedFolders(ctx, apps); all.filter { it.pkg !in away } }
        SearchBar(query, { query = it }, if (open != null) "Search ${open.name}" else "Search apps", onGo = { found.firstOrNull()?.let(::launch) })

        when {
            q.isNotEmpty() -> {
                if (found.isEmpty()) Empty("No app matches \"$q\"", Modifier.weight(1f))
                else DragGrid(found, appColumns(), { it.pkg }, Modifier.weight(1f), ::launch, { actions = it }, { _, _ -> }) { LibraryApp(repo, it) }
            }
            open != null -> {
                val list = members(open.id)
                val zones = state.groups.filter { it.folder && it.id != open.id }.take(2).map { f ->
                    DropZone<AppInfo>("→ ${f.name}") { app -> guarded(f.id) { update { s -> s.move(app.pkg, f.id) } } }
                } + DropZone<AppInfo>("Move to…") { moving = it } + DropZone<AppInfo>("Remove") { app -> update { it.remove(app.pkg) } }
                if (list.isEmpty()) Empty("This folder is empty", Modifier.weight(1f))
                else DragGrid(
                    list, appColumns(), { it.pkg }, Modifier.weight(1f), ::launch, { actions = it },
                    { from, to -> update { it.arrange(open.id, list.map { a -> a.pkg }, from, to) } }, zones,
                ) { LibraryApp(repo, it) }
                VxButton("Add apps", Modifier.fillMaxWidth(), accent = true) { adding = true }
                Mono("Hold an app for options. Hold and drag to rearrange or move.", Vx.Dim, 9)
            }
            else -> {
                val groups = state.groups.filter { it.folder || members(it.id).isNotEmpty() }
                DragGrid(
                    groups, LP.libraryGroupColumns, { it.id }, Modifier.weight(1f),
                    onTap = { g -> guarded(g.id) { openId = g.id } },
                    onHold = { g -> guarded(g.id) { editing = g.id } },
                    onMove = { from, to -> update { it.moveGroup(groups[from].id, groups[to].id) } },
                    footer = {
                        Column {
                            VxButton("Notes and clipboard", Modifier.fillMaxWidth()) { open(ctx, Intent(ctx, NotesActivity::class.java)) }
                            if (LP.spaceSpot != 0) SpaceSpot(LP.spaceSpot)
                        }
                    },
                ) { GroupTile(repo, it, members(it.id), FolderLockStore.isLocked(ctx, it.id)) }
                Mono("Hold and drag to move a folder. Hold and release to edit it.", Vx.Dim, 9)
            }
        }
    }

    actions?.let { app ->
        val here = state.groupOf(app.pkg, auto[app.pkg].orEmpty())
        Sheet(repo.label(app), { actions = null }) {
            SheetRow("Open") { actions = null; launch(app) }
            SheetRow("Move to folder or category") { actions = null; moving = app }
            SheetRow("New folder with this app") { actions = null; creating = listOf(app.pkg) }
            if (app.pkg in state.placed) SheetRow("Remove from ${state.group(here)?.name ?: "folder"}") { update { it.unplace(app.pkg) }; actions = null }
            if (app.pkg in state.removed) SheetRow("Show in App Library again") { update { it.restore(app.pkg) }; actions = null }
            else SheetRow("Remove from App Library (stays installed)") { update { it.remove(app.pkg) }; actions = null }
            SheetRow("Add to home screen") { WorkspaceStore.addApp(app.pkg); toast(ctx, "Added to home"); actions = null }
            SheetRow("More: rename, icon, hide, info, uninstall") { actions = null; onMenu(app) }
        }
    }
    moving?.let { app ->
        Sheet("Move ${repo.label(app)} to", { moving = null }) {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(state.groups, key = { it.id }) { g ->
                    SheetRow((if (g.folder) "Folder · " else "") + g.name) { moving = null; guarded(g.id) { update { it.move(app.pkg, g.id) } } }
                }
            }
        }
    }
    creating?.let { initial ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = null }, containerColor = Vx.Panel,
            title = { Text("New App Library folder", color = Vx.Ivory) },
            text = { OutlinedTextField(name, { name = it.take(30) }, placeholder = { Text("Folder name") }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                val id = LibraryStore.newId()
                update { it.create(id, name, apps = initial) }
                creating = null; openId = id
            }) { Text("CREATE") } },
            dismissButton = { TextButton(onClick = { creating = null }) { Text("CANCEL") } },
        )
    }
    editing?.let { id -> state.group(id)?.let { g -> GroupEditor(g, onClose = { editing = null }, onDeleted = { editing = null; openId = null }) } }
    if (adding && open != null) {
        val current = members(open.id).map { it.pkg }.toSet()
        AppChecklist(repo, "Add to ${open.name}", visible, current, onClose = { adding = false }, onDone = { chosen ->
            update { s ->
                var next = s
                (chosen - current).forEach { next = next.move(it, open.id) }
                (current - chosen).forEach { next = next.unplace(it) }
                next
            }
            adding = false
        })
    }
    unlockThen?.let { (_, then) -> PinPrompt("Locked folder", onDismiss = { unlockThen = null }) { unlockThen = null; then() } }
    lockedApp?.let { app -> ProtectedAppLaunchDialog(repo, app, onDismiss = { lockedApp = null }, onLaunched = { onClose() }) }
}

/** The blank place after the last folder that quietly opens My Space, which then asks for the PIN. */
@Composable
private fun SpaceSpot(mode: Int) {
    val ctx = LocalContext.current
    val buzz = rememberBuzz()
    Box(
        Modifier.fillMaxWidth().height(150.dp)
            .semantics { contentDescription = "Open My Space" }
            .pointerInput(mode) {
                val go = { _: Offset ->
                    buzz()
                    open(ctx, Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java))
                }
                if (mode == 1) detectTapGestures(onTap = go) else detectTapGestures(onDoubleTap = go)
            },
    )
}

private fun appColumns() = LP.drawerCols.coerceAtLeast(3)

@Composable
private fun RoundButton(content: @Composable () -> Unit, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Vx.Panel).border(1.dp, Vx.Edge, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Empty(text: String, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        VIcon("folder", Vx.Dim, 44.dp)
        Spacer(Modifier.height(8.dp))
        Mono(text, Vx.Dim, 12)
    }
}

@Composable
private fun LibraryApp(repo: AppRepo, app: AppInfo) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AppIcon(repo, app.pkg, (56 * LP.libraryIconScale / 100).dp)
        Text(
            repo.label(app), color = Vx.Ivory, fontSize = 10.sp, fontFamily = Vx.font, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp),
        )
    }
}

@Composable
private fun GroupTile(repo: AppRepo, group: LibGroup, members: List<AppInfo>, locked: Boolean) {
    val shape = RoundedCornerShape(LP.libraryCorner.dp)
    val art = when (LP.folderShape) { 1 -> CircleShape; 2 -> RoundedCornerShape(10); else -> RoundedCornerShape(36) }
    val tint = if (group.color != 0) Color(group.color) else LocalAccent.current
    // An icon chosen by hand is shown even when folders preview their apps.
    val pickedIcon = group.icon != (LIBRARY_CATEGORIES.firstOrNull { it.id == group.id }?.icon ?: "folder")
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Vx.Panel).border(1.dp, if (group.color != 0) tint.copy(alpha = .55f) else Vx.Edge, shape).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(92.dp), contentAlignment = Alignment.Center) {
            // A locked folder does not reveal what is inside.
            if (locked || members.isEmpty() || LP.folderLook == 0 || pickedIcon) VyomFolderArt(if (locked) "security" else group.icon, tint, 88.dp, art)
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                members.take(4).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { AppIcon(repo, it.pkg, 40.dp) } }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Mono(group.name, Vx.Ivory, 12, maxLines = 1)
        Mono(if (locked) "Locked" else "${members.size} apps", Vx.Dim, 9)
    }
}

/** Name, icon, colour and lock of one App Library folder or category. */
@Composable
private fun GroupEditor(group: LibGroup, onClose: () -> Unit, onDeleted: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember(group.id) { mutableStateOf(group.name) }
    var locked by remember(group.id) { mutableStateOf(FolderLockStore.isLocked(ctx, group.id)) }
    fun change(edit: (LibGroup) -> LibGroup) = LibraryStore.update(ctx) { it.edit(group.id, edit) }
    Sheet(if (group.folder) "Folder" else "Category", onClose) {
        OutlinedTextField(name, { typed -> name = typed.take(30); if (name.isNotBlank()) change { it.copy(name = name) } }, Modifier.fillMaxWidth(), singleLine = true)
        IconChoice(group.icon, if (group.color != 0) Color(group.color) else LocalAccent.current) { icon -> change { it.copy(icon = icon) } }
        ColorRow("Colour", group.color, LocalAccent.current) { color -> change { it.copy(color = color) } }
        SheetRow(if (locked) "Remove PIN lock" else "Lock with PIN") {
            if (!VyomPinVault.configured(ctx)) toast(ctx, "Create a PIN first in Settings, Privacy and security")
            else { FolderLockStore.setLocked(ctx, group.id, !locked); locked = !locked; LibraryStore.update(ctx) { it } }
        }
        if (group.folder) SheetRow("Delete folder (apps stay installed)") {
            LibraryStore.update(ctx) { it.delete(group.id) }
            FolderLockStore.setLocked(ctx, group.id, false)
            onDeleted()
        }
    }
}
