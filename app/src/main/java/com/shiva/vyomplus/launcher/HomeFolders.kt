package com.shiva.vyomplus.launcher

/* Home screen folders only. The App Library keeps its own folders in LibraryStore. */

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*

@Composable
fun HomeFolderManager(repo: AppRepo, apps: List<AppInfo>, initialFolderId: String?, page: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val folders = remember(version) { FolderStore.all(ctx) }
    var openId by remember { mutableStateOf(initialFolderId) }
    var unlocking by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val open = folders.firstOrNull { it.id == openId }
    val visible = apps.filter { it.pkg !in LP.hidden }
    fun changed(action: () -> Unit) { action(); version++ }
    fun place(id: String) {
        val l = WorkspaceStore.layout
        if (!l.contains(ItemType.FOLDER, id)) WorkspaceStore.update(l.add(ItemType.FOLDER, id, from = page.coerceIn(0, l.pages - 1)))
    }
    BackHandler(enabled = open != null && initialFolderId == null) { openId = null }

    FullScreen(open?.name ?: "Home screen folders", { if (open != null && initialFolderId == null) openId = null else onClose() }) {
        if (open == null) {
            if (folders.isEmpty()) Mono("No home screen folders yet. Create one here, or drag one app onto another on the home screen.", Vx.Dim, 12)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(folders, key = { it.id }) { f ->
                    val locked = FolderLockStore.isLocked(ctx, f.id)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Vx.corner.dp)).background(Vx.Panel)
                            .clickable { if (locked) unlocking = f.id else openId = f.id }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VIcon(f.icon, folderTint(f), 30.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Mono(f.name, Vx.Ivory, 13, maxLines = 1)
                            Mono(if (locked) "Locked" else "${f.packages.size} apps" + if (WorkspaceStore.layout.contains(ItemType.FOLDER, f.id)) "" else " · not on home", Vx.Dim, 10)
                        }
                        Mono("›", Vx.Dim, 18)
                    }
                }
            }
            VxButton("New home folder", Modifier.fillMaxWidth(), accent = true) {
                changed { val id = FolderStore.create(ctx, "Folder", emptyList()); place(id); openId = id }
            }
        } else {
            var name by remember(open.id) { mutableStateOf(open.name) }
            val members = open.packages.mapNotNull { pkg -> visible.firstOrNull { it.pkg == pkg } }
            OutlinedTextField(name, { name = it.take(30); if (name.isNotBlank()) changed { FolderStore.rename(ctx, open.id, name) } }, Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            IconChoice(open.icon, folderTint(open)) { icon -> changed { FolderStore.style(ctx, open.id, icon, open.color) } }
            ColorRow("Folder colour", open.color, Vx.Ghost) { color -> changed { FolderStore.style(ctx, open.id, open.icon, color) } }
            Mono("Drag to reorder. Hold an app to take it out.", Vx.Dim, 10)
            DragGrid(
                members, 4, { it.pkg }, Modifier.weight(1f).padding(top = 8.dp),
                onTap = {}, onHold = { app -> changed { FolderStore.toggleApp(ctx, open.id, app.pkg) } },
                onMove = { from, to ->
                    val a = open.packages.indexOf(members[from].pkg)
                    val b = open.packages.indexOf(members[to].pkg)
                    changed { FolderStore.reorder(ctx, open.id, a, b) }
                },
                zones = listOf(DropZone("Remove from folder") { app: AppInfo -> changed { FolderStore.toggleApp(ctx, open.id, app.pkg) } }),
            ) { app ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIcon(repo, app.pkg, 50.dp)
                    Text(repo.label(app), color = Vx.Ivory, fontSize = 10.sp, fontFamily = Vx.font, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VxButton("Add or remove apps", Modifier.fillMaxWidth(), accent = true) { adding = true }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val onHome = WorkspaceStore.layout.contains(ItemType.FOLDER, open.id)
                    VxButton(if (onHome) "Take off home" else "Put on home", Modifier.weight(1f)) {
                        changed { if (onHome) WorkspaceStore.update(WorkspaceStore.layout.removeRef(ItemType.FOLDER, open.id)) else place(open.id) }
                    }
                    VxButton("Delete folder", Modifier.weight(1f)) {
                        changed {
                            WorkspaceStore.update(WorkspaceStore.layout.removeRef(ItemType.FOLDER, open.id))
                            FolderStore.delete(ctx, open.id)
                        }
                        if (initialFolderId != null) onClose() else openId = null
                    }
                }
            }
        }
    }
    if (adding && open != null) AppChecklist(repo, "Apps in ${open.name}", visible, open.packages.toSet(), onClose = { adding = false }, onDone = { chosen ->
        changed { FolderStore.setApps(ctx, open.id, open.packages.filter { it in chosen } + chosen.filter { it !in open.packages }) }
        adding = false
    })
    unlocking?.let { id -> PinPrompt("Locked folder", onDismiss = { unlocking = null }) { unlocking = null; openId = id } }
}

@Composable
fun folderTint(folder: VyomFolder): Color = if (folder.color != 0) Color(folder.color) else LocalAccent.current
