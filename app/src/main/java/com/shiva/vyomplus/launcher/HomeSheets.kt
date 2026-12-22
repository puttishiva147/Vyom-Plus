package com.shiva.vyomplus.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bottom sheet used by every home screen menu. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x99000000)).clickable(onClick = onClose), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 560.dp).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)
                .clickable(enabled = false) {}.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Mono(title, Vx.Ivory, 15, 1.5f, Modifier.padding(bottom = 8.dp))
            content()
        }
    }
}

@Composable
fun SheetRow(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp)) {
        Mono(label, Vx.Ivory, 13)
    }
}

@Composable
fun FullScreen(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Vx.Graphite).clickable(enabled = false) {}
            .statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Mono(title, Vx.Ivory, 17, 2f, Modifier.weight(1f))
            VxButton("Done") { onClose() }
        }
        content()
    }
}

@Composable
fun PinPrompt(title: String, onDismiss: () -> Unit, onVerified: () -> Unit) {
    val ctx = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Vx.Panel,
        title = { Text(title, color = Vx.Ivory) },
        text = { PinKeypad(value = pin, onValueChange = { pin = it; error = "" }, title = "PROTECTED", subtitle = "Enter your security PIN", error = error, compact = true, maxDigits = VyomPinVault.length(ctx), onBiometric = onVerified) },
        confirmButton = { TextButton(onClick = { if (VyomPinVault.verify(ctx, pin)) onVerified() else error = "Incorrect PIN" }) { Text("UNLOCK", color = LocalAccent.current) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = Vx.Dim) } },
    )
}

@Composable
fun EditSheet(onClose: () -> Unit, onApps: () -> Unit, onWidgets: () -> Unit, onWallpaper: () -> Unit, onPages: () -> Unit, onSettings: () -> Unit) {
    Sheet("Home screen", onClose) {
        SheetRow("Add apps", onApps)
        SheetRow("Add widgets", onWidgets)
        SheetRow("Wallpaper", onWallpaper)
        SheetRow("Manage pages", onPages)
        SheetRow(if (LP.lockLayout) "Unlock layout" else "Lock layout") { LP.putBool("lockLayout", !LP.lockLayout); onClose() }
        SheetRow("Settings", onSettings)
    }
}

/** App shortcuts are only readable while Vyom+ is the default home app. */
private fun shortcuts(ctx: Context, pkg: String): List<ShortcutInfo> {
    if (Build.VERSION.SDK_INT < 25) return emptyList()
    return try {
        val la = ctx.getSystemService(LauncherApps::class.java)
        if (la == null || !la.hasShortcutHostPermission()) return emptyList()
        val q = LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
        )
        la.getShortcuts(q, Process.myUserHandle()).orEmpty().filter { it.isEnabled }.sortedBy { it.rank }.take(4)
    } catch (e: Exception) { emptyList() }
}

@Composable
fun AppMenuSheet(repo: AppRepo, app: AppInfo, itemId: Long?, onClose: () -> Unit, onFolder: () -> Unit, onAppLock: () -> Unit) {
    val ctx = LocalContext.current
    var renaming by remember { mutableStateOf(false) }
    val locked = app.pkg in LP.lockedApps
    // A locked app's shortcuts would be a way around its lock.
    val actions = remember(app.pkg) { if (locked) emptyList() else shortcuts(ctx, app.pkg) }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            repo.setCustomIcon(app.pkg, uri.toString()); onClose()
        } catch (_: Exception) { toast(ctx, "Unable to use that image.") }
    }
    Sheet(repo.label(app), onClose) {
        actions.forEach { s ->
            SheetRow("›  " + (s.shortLabel ?: s.id)) {
                try { ctx.getSystemService(LauncherApps::class.java).startShortcut(s, null, null) } catch (e: Exception) { toast(ctx, "Shortcut not available") }
                onClose()
            }
        }
        if (itemId != null) SheetRow("Remove from this spot") { WorkspaceStore.update(WorkspaceStore.layout.remove(itemId)); onClose() }
        else SheetRow(if (WorkspaceStore.layout.contains(ItemType.APP, app.pkg)) "Remove from home" else "Add to home") {
            if (WorkspaceStore.layout.contains(ItemType.APP, app.pkg)) WorkspaceStore.removeApp(app.pkg) else WorkspaceStore.addApp(app.pkg)
            onClose()
        }
        SheetRow(if (app.pkg in LP.dock) "Remove from dock" else "Add to dock") {
            if (app.pkg in LP.dock) LP.removeFromDock(app.pkg)
            else if (!LP.addToDock(app.pkg)) toast(ctx, "Dock is full (${LP.dockCapacity} apps)")
            onClose()
        }
        SheetRow("Rename") { renaming = true }
        SheetRow("Change icon") { iconPicker.launch(arrayOf("image/*")) }
        SheetRow("Reset icon and name") { repo.rename(app.pkg, ""); repo.setCustomIcon(app.pkg, null); onClose() }
        SheetRow("Folders", onFolder)
        SheetRow(if (locked) "App lock (locked)" else "App lock", onAppLock)
        SheetRow("Hide app") {
            LP.setHidden(app.pkg, true)
            WorkspaceStore.removeApp(app.pkg)
            toast(ctx, "Hidden. Long-press the dock library button to see hidden apps.")
            onClose()
        }
        SheetRow("App info") { appInfo(ctx, app.pkg); onClose() }
        SheetRow("Uninstall") { uninstall(ctx, app.pkg); onClose() }
    }
    if (renaming) {
        var name by remember { mutableStateOf(repo.label(app)) }
        AlertDialog(
            onDismissRequest = { renaming = false }, containerColor = Vx.Panel,
            title = { Text("Rename", color = Vx.Ivory) },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { repo.rename(app.pkg, name); renaming = false; onClose() }) { Text("SAVE") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("CANCEL") } },
        )
    }
}

@Composable
fun WidgetMenuSheet(widgets: WidgetController, itemId: Long, onClose: () -> Unit, onResize: () -> Unit) {
    val ctx = LocalContext.current
    val item = WorkspaceStore.layout.item(itemId) ?: return
    val id = item.ref.toIntOrNull() ?: return
    val info = widgets.manager.getAppWidgetInfo(id)
    Sheet(info?.let { widgets.label(it) } ?: "Widget", onClose) {
        SheetRow("Resize", onResize)
        if (info?.configure != null) SheetRow("Configure") {
            val activity = ctx as? android.app.Activity
            try { if (activity != null) widgets.host.startAppWidgetConfigureActivityForResult(activity, id, 0, 0, null) }
            catch (e: Exception) { toast(ctx, "This widget cannot be reconfigured") }
            onClose()
        }
        SheetRow("Remove") { widgets.release(item.ref); WorkspaceStore.update(WorkspaceStore.layout.remove(itemId)); onClose() }
    }
}

@Composable
fun FolderPopup(
    repo: AppRepo, folder: VyomFolder, byPkg: Map<String, AppInfo>,
    onClose: () -> Unit, onLaunch: (AppInfo) -> Unit, onManage: () -> Unit, onChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    val members = folder.packages.mapNotNull { byPkg[it] }.filter { it.pkg !in LP.hidden }
    Sheet("Folder", onClose) {
        OutlinedTextField(
            name, { name = it.take(30); FolderStore.rename(ctx, folder.id, name); onChanged() },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        if (members.isEmpty()) Mono("This folder is empty.", Vx.Dim, 11)
        members.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                row.forEach { app ->
                    Column(Modifier.weight(1f).clickable { onClose(); onLaunch(app) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(repo, app.pkg, 52.dp)
                        Text(repo.label(app), color = Vx.Ivory, fontSize = 10.sp, fontFamily = Vx.font, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        SheetRow("Add, remove or reorder apps", onManage)
    }
}

@Composable
fun AppPicker(repo: AppRepo, apps: List<AppInfo>, page: Int, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val visible = apps.filter { it.pkg !in LP.hidden && (query.isBlank() || repo.label(it).contains(query, true)) }
    FullScreen("Add apps", onClose) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search apps") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(visible, key = { it.pkg }) { app ->
                val added = WorkspaceStore.layout.contains(ItemType.APP, app.pkg)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(repo, app.pkg, 40.dp); Spacer(Modifier.width(12.dp))
                    Mono(repo.label(app), Vx.Ivory, 12, 0f, Modifier.weight(1f))
                    VxButton(if (added) "Remove" else "Add", accent = !added) {
                        if (added) WorkspaceStore.removeApp(app.pkg) else WorkspaceStore.addApp(app.pkg, page)
                    }
                }
            }
        }
    }
}

@Composable
fun WidgetPickerScreen(widgets: WidgetController, onClose: () -> Unit, onPick: (AppWidgetProviderInfo) -> Unit) {
    val groups = remember { widgets.providers().groupBy { widgets.appLabel(it) }.toSortedMap(String.CASE_INSENSITIVE_ORDER).toList() }
    var open by remember { mutableStateOf<String?>(null) }
    FullScreen("Widgets", onClose) {
        if (groups.isEmpty()) Mono("No installed app offers widgets.", Vx.Dim, 12)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(groups, key = { it.first }) { (app, list) ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Vx.Panel).padding(6.dp)) {
                    SheetRow("$app  (${list.size})") { open = if (open == app) null else app }
                    if (open == app) list.forEach { info -> WidgetOption(widgets, info) { onPick(info) } }
                }
            }
        }
    }
}

@Composable
private fun WidgetOption(widgets: WidgetController, info: AppWidgetProviderInfo, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val preview by produceState<ImageBitmap?>(null, info.provider) {
        value = withContext(Dispatchers.IO) {
            try {
                val d = info.loadPreviewImage(ctx, 0) ?: info.loadIcon(ctx, 0) ?: return@withContext null
                val w = d.intrinsicWidth.coerceIn(1, 600)
                val h = d.intrinsicHeight.coerceIn(1, 600)
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                d.setBounds(0, 0, w, h); d.draw(android.graphics.Canvas(b))
                b.asImageBitmap()
            } catch (e: Exception) { null }
        }
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        preview?.let { Image(it, null, Modifier.heightIn(max = 130.dp)) }
        Mono(widgets.label(info), Vx.Ivory, 12)
    }
}

/** Every page as a miniature: reorder, choose the home page, add and delete. */
@Composable
fun PagesEditor(widgets: WidgetController, byPkg: Map<String, AppInfo>, onClose: () -> Unit, onOpen: (Int) -> Unit) {
    val layout = WorkspaceStore.layout
    FullScreen("Pages", onClose) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items((0 until layout.pages).toList()) { page ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(84.dp, 120.dp).clickable { onOpen(page) }) {
                        val cw = size.width / layout.cols
                        val ch = size.height / layout.rows
                        layout.onPage(page).forEach {
                            drawRoundRect(
                                if (it.type == ItemType.WIDGET) Vx.Dim else Vx.Ivory,
                                androidx.compose.ui.geometry.Offset(it.x * cw + 2, it.y * ch + 2),
                                androidx.compose.ui.geometry.Size(it.w * cw - 4, it.h * ch - 4),
                                androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Mono("Page ${page + 1} · ${layout.onPage(page).size} items", Vx.Ivory, 12)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VxButton("↑") { WorkspaceStore.update(WorkspaceStore.layout.movePage(page, page - 1)) }
                            VxButton("↓") { WorkspaceStore.update(WorkspaceStore.layout.movePage(page, page + 1)) }
                            VxButton(if (layout.home == page) "★" else "☆", active = layout.home == page) { WorkspaceStore.update(WorkspaceStore.layout.setHome(page)) }
                            if (layout.pages > 1) VxButton("Delete") { WorkspaceStore.update(WorkspaceStore.layout.removePage(page)) }
                        }
                    }
                }
            }
        }
        Mono("★ marks the home page. Deleting a page moves its items to other pages.", Vx.Dim, 10, 0f, Modifier.padding(vertical = 8.dp))
        VxButton("Add page", Modifier.fillMaxWidth(), accent = true) { WorkspaceStore.update(WorkspaceStore.layout.addPage()) }
    }
}
