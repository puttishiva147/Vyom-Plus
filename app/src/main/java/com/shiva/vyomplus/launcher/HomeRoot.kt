@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.shiva.vyomplus.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.shiva.vyomplus.ConnectActivity
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Full-screen surfaces and sheets that can sit over the home screen. Only one is open at a time. */
private sealed interface Overlay {
    object None : Overlay
    object Library : Overlay
    object Panel : Overlay
    object Settings : Overlay
    object EditSheet : Overlay
    object Pages : Overlay
    object Apps : Overlay
    object Widgets : Overlay
    object AppLock : Overlay
    object FolderLock : Overlay
    object Hidden : Overlay
    data class AppMenu(val pkg: String, val itemId: Long? = null) : Overlay
    data class WidgetMenu(val itemId: Long) : Overlay
    data class Folder(val folderId: String) : Overlay
    data class ManageFolders(val folderId: String?) : Overlay
}

/** Something being dragged: a grid item, or an app lifted out of the dock. */
private data class Drag(val item: Item?, val dockPkg: String?, val grab: Offset, val start: Offset, val moved: Boolean = false) {
    val appPkg get() = dockPkg ?: item?.takeIf { it.type == ItemType.APP }?.ref
}

/** Screen rectangles used to work out what a finger is over. */
private class Geometry {
    var grid = Rect.Zero
    var dock = Rect.Zero
    var remove = Rect.Zero
    var info = Rect.Zero
    val dockApps = mutableMapOf<String, Rect>()
    val cellW get() = grid.width / LP.cols
    val cellH get() = grid.height / LP.rows
    fun cell(p: Offset) = ((p.x - grid.left) / cellW).toInt().coerceIn(0, LP.cols - 1) to
        ((p.y - grid.top) / cellH).toInt().coerceIn(0, LP.rows - 1)
}

@Composable
fun HomeRoot(vm: HomeViewModel, widgets: WidgetController, onAddWidget: (AppWidgetProviderInfo, Int, Int, Int) -> Unit) {
    val ctx = LocalContext.current
    val repo = vm.repo
    val apps by repo.apps.collectAsState()
    val byPkg = remember(apps) { apps.associateBy { it.pkg } }
    val layout = WorkspaceStore.layout
    val accent = ACCENTS[LP.accent]
    val buzz = rememberBuzz()
    val density = LocalDensity.current
    val geo = remember { Geometry() }

    var overlay by remember { mutableStateOf<Overlay>(Overlay.None) }
    var drag by remember { mutableStateOf<Drag?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var resizing by remember { mutableStateOf<Long?>(null) }
    var pinApp by remember { mutableStateOf<AppInfo?>(null) }
    var pinFolder by remember { mutableStateOf<String?>(null) }
    var folders by remember { mutableStateOf(FolderStore.all(ctx)) }
    var pendingWallpaper by remember { mutableStateOf<String?>(null) }
    var wallpaperVersion by remember { mutableIntStateOf(0) }

    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingWallpaper = uri.toString()
    }

    val pager = rememberPagerState(initialPage = layout.home) {
        WorkspaceStore.layout.pages + if (drag?.moved == true) 1 else 0
    }

    fun reloadFolders() { folders = FolderStore.all(ctx) }
    fun close() { overlay = Overlay.None; reloadFolders() }

    fun launch(app: AppInfo) {
        if (app.pkg in LP.lockedApps) pinApp = app
        else if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}")
    }
    fun openFolder(id: String) {
        if (FolderLockStore.isLocked(ctx, id)) pinFolder = id else overlay = Overlay.Folder(id)
    }
    fun runGesture(action: Int) {
        when (action) {
            1 -> openShade(ctx)
            2 -> overlay = Overlay.Panel
            3 -> overlay = Overlay.Library
            4 -> overlay = Overlay.Settings
            5 -> a11y(ctx, android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Lock")
        }
    }

    LaunchedEffect(HomeSignal.tick) {
        if (HomeSignal.tick > 0) {
            overlay = Overlay.None; resizing = null; reloadFolders()
            val home = WorkspaceStore.layout.home
            if (pager.currentPage != home) if (LP.transitionStyle == 2 || !LP.anim) pager.scrollToPage(home) else pager.animateScrollToPage(home)
        }
    }
    LaunchedEffect(LP.cols, LP.rows) { WorkspaceStore.update(WorkspaceStore.layout.regrid(LP.cols, LP.rows)) }
    // Folders deleted elsewhere must not leave dead tiles behind.
    LaunchedEffect(folders) {
        val alive = FolderStore.all(ctx).map { it.id }.toSet()
        val l = WorkspaceStore.layout
        val dead = l.items.filter { it.type == ItemType.FOLDER && it.ref !in alive }
        if (dead.isNotEmpty()) WorkspaceStore.update(dead.fold(l) { acc, item -> acc.remove(item.id) })
    }

    // Holding a dragged item at a screen edge turns the page.
    val edge = drag?.let { d ->
        val zone = with(density) { 32.dp.toPx() }
        when {
            !d.moved || !geo.grid.contains(pointer) -> 0
            pointer.x < geo.grid.left + zone -> -1
            pointer.x > geo.grid.right - zone -> 1
            else -> 0
        }
    } ?: 0
    LaunchedEffect(edge) {
        while (edge != 0) {
            delay(550)
            val next = pager.currentPage + edge
            if (next !in 0 until pager.pageCount) break
            pager.animateScrollToPage(next)
        }
    }

    /** What the finger went down on, if the home screen is in front. */
    fun hit(p: Offset): Drag? {
        if (overlay != Overlay.None || resizing != null) return null
        if (geo.grid.contains(p)) {
            val (cx, cy) = geo.cell(p)
            val item = WorkspaceStore.layout.itemAt(pager.currentPage, cx, cy) ?: return null
            val topLeft = geo.grid.topLeft + Offset(item.x * geo.cellW, item.y * geo.cellH)
            return Drag(item, null, p - topLeft, p)
        }
        val dockPkg = geo.dockApps.entries.firstOrNull { it.key in LP.dock && it.value.contains(p) } ?: return null
        return Drag(null, dockPkg.key, p - dockPkg.value.topLeft, p)
    }

    fun showMenu(d: Drag) {
        val item = d.item
        overlay = when {
            d.dockPkg != null -> Overlay.AppMenu(d.dockPkg)
            item == null -> Overlay.None
            item.type == ItemType.APP -> Overlay.AppMenu(item.ref, item.id)
            item.type == ItemType.WIDGET -> Overlay.WidgetMenu(item.id)
            else -> Overlay.ManageFolders(item.ref).takeIf { !FolderLockStore.isLocked(ctx, item.ref) } ?: Overlay.None
        }
    }

    fun drop(d: Drag, p: Offset) {
        val l = WorkspaceStore.layout
        val item = d.item
        val pkg = d.appPkg

        if (geo.remove.contains(p)) {
            if (item == null) { LP.removeFromDock(d.dockPkg!!); return }
            if (item.type == ItemType.WIDGET) widgets.release(item.ref)
            if (item.type == ItemType.FOLDER) toast(ctx, "Removed from home. The folder is still in the App Library.")
            WorkspaceStore.update(l.remove(item.id))
            return
        }
        if (geo.info.contains(p) && pkg != null) { appInfo(ctx, pkg); return }
        if (geo.dock.contains(p)) {
            if (pkg == null) { toast(ctx, "Only apps can go in the dock"); return }
            val at = LP.dock.count { other -> other != pkg && (geo.dockApps[other]?.center?.x ?: 0f) < p.x }
            if (!LP.addToDock(pkg, at)) toast(ctx, "Dock is full (${LP.dockCapacity} apps)")
            else if (item != null) WorkspaceStore.update(l.remove(item.id))
            return
        }
        if (!geo.grid.contains(p)) return

        val page = pager.currentPage
        val (px, py) = geo.cell(p)
        val occupant = l.itemAt(page, px, py)?.takeIf { it.id != item?.id }
        val inCentre = abs((p.x - geo.grid.left) / geo.cellW - px - .5f) < .3f && abs((p.y - geo.grid.top) / geo.cellH - py - .5f) < .3f

        // App dropped onto the middle of an app or folder: group them.
        if (pkg != null && occupant != null && inCentre && occupant.type != ItemType.WIDGET) {
            var next = l
            if (occupant.type == ItemType.FOLDER) {
                if (FolderLockStore.isLocked(ctx, occupant.ref)) { toast(ctx, "Unlock the folder to add apps"); return }
                if (FolderStore.all(ctx).firstOrNull { it.id == occupant.ref }?.packages?.contains(pkg) == false) FolderStore.toggleApp(ctx, occupant.ref, pkg)
            } else {
                if (occupant.ref == pkg) return
                val id = FolderStore.create(ctx, "Folder", listOf(occupant.ref, pkg))
                next = next.toFolder(occupant.id, id)
            }
            if (item != null) next = next.remove(item.id) else LP.removeFromDock(pkg)
            WorkspaceStore.update(next)
            reloadFolders()
            return
        }

        val w = item?.w ?: 1
        val h = item?.h ?: 1
        val x = ((p.x - d.grab.x - geo.grid.left) / geo.cellW).roundToInt().coerceIn(0, l.cols - w)
        val y = ((p.y - d.grab.y - geo.grid.top) / geo.cellH).roundToInt().coerceIn(0, l.rows - h)
        val next = if (item != null) l.move(item.id, page, if (w == 1) px else x, if (h == 1) py else y)
        else l.insert(ItemType.APP, d.dockPkg!!, page, px, py)
        if (next == null) { toast(ctx, "No room there"); return }
        WorkspaceStore.update(next)
        if (item == null) LP.removeFromDock(d.dockPkg!!)
    }

    BackHandler(enabled = true) {
        when {
            resizing != null -> resizing = null
            overlay != Overlay.None -> close()
            // A home screen ignores Back once nothing is open.
        }
    }

    CompositionLocalProvider(LocalAccent provides accent) {
        val latestHit by rememberUpdatedState(::hit)
        val latestDrop by rememberUpdatedState(::drop)
        val latestMenu by rememberUpdatedState(::showMenu)
        val latestGesture by rememberUpdatedState(::runGesture)

        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                // One controller, watching before the children, so a drag survives page turns.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (overlay != Overlay.None || resizing != null) return@awaitEachGesture
                    val target = latestHit(down.position)
                    val inGrid = geo.grid.contains(down.position)
                    val fromEdge = down.position.x < 56.dp.toPx() && inGrid
                    var last = down.position
                    var edgeSwipe = false
                    var lifted = false

                    // null = held still long enough, false = moved or lifted
                    val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            last = change.position
                            lifted = !change.pressed
                            if (lifted || (last - down.position).getDistance() > viewConfiguration.touchSlop) break
                        }
                        false
                    }

                    if (released == null) {
                        if (target == null) {
                            if (inGrid) {
                                buzz(); overlay = Overlay.EditSheet
                                do { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
                            }
                            return@awaitEachGesture
                        }
                        buzz()
                        pointer = last
                        if (!LP.lockLayout) drag = target
                        var moved = false
                        try {
                            while (!lifted) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change != null) {
                                    pointer = change.position
                                    if (!moved && (pointer - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        moved = true
                                        drag = drag?.copy(moved = true)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                                lifted = change == null || !change.pressed
                            }
                            val d = drag
                            if (d != null && moved) latestDrop(d, pointer) else if (!moved) latestMenu(target)
                        } finally {
                            drag = null
                        }
                        return@awaitEachGesture
                    }

                    // A swipe, not a hold.
                    var pressed = !lifted
                    while (pressed) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        last = change.position
                        pressed = change.pressed
                        val d = last - down.position
                        if (fromEdge && d.x > viewConfiguration.touchSlop && d.x > abs(d.y)) edgeSwipe = true
                        if (edgeSwipe) change.consume()
                    }
                    val d = last - down.position
                    val onWidget = target?.item?.type == ItemType.WIDGET // widgets scroll their own lists
                    if (edgeSwipe && d.x > 76.dp.toPx()) overlay = Overlay.Library
                    else if (inGrid && !onWidget && abs(d.y) > 72.dp.toPx() && abs(d.y) > abs(d.x) * 2)
                        latestGesture(if (d.y > 0) LP.gestureDown else LP.gestureUp)
                }
            }
        ) {
            Wallpaper(wallpaperVersion)

            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                val clock: @Composable () -> Unit = {
                    if (LP.clockStyle != 3) ClockHeader { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
                }
                if (LP.clockPosition != 2) clock()

                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
                        .onGloballyPositioned { geo.grid = it.boundsInRoot() }
                        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { latestGesture(LP.gestureDoubleTap) }) }
                ) {
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = drag == null && resizing == null,
                    ) { page ->
                        BoxWithConstraints(Modifier.fillMaxSize().pageTransition { (pager.currentPage - page) + pager.currentPageOffsetFraction }) {
                            val cellW = maxWidth / layout.cols
                            val cellH = maxHeight / layout.rows
                            layout.onPage(page).forEach { item ->
                                key(item.id) {
                                    Box(
                                        Modifier.offset(cellW * item.x, cellH * item.y).size(cellW * item.w, cellH * item.h)
                                            .padding(LP.gridSpacing.dp / 2)
                                            .alpha(if (drag?.moved == true && drag?.item?.id == item.id) .2f else 1f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (item.type) {
                                            ItemType.APP -> byPkg[item.ref]?.takeIf { it.pkg !in LP.hidden }?.let { app ->
                                                AppTile(repo, app, iconSize(cellW, cellH), LP.labels) { launch(app) }
                                            }
                                            ItemType.FOLDER -> folders.firstOrNull { it.id == item.ref }?.let { f ->
                                                FolderTile(repo, f, iconSize(cellW, cellH), LP.labels) { openFolder(f.id) }
                                            }
                                            ItemType.WIDGET -> HostedWidget(widgets, item) {
                                                widgets.release(item.ref); WorkspaceStore.update(WorkspaceStore.layout.remove(item.id))
                                            }
                                        }
                                    }
                                }
                            }
                            resizing?.let { id -> layout.item(id)?.takeIf { it.page == page }?.let { ResizeFrame(widgets, it, cellW, cellH) } }
                            drag?.takeIf { it.moved && geo.grid.contains(pointer) }?.let { d ->
                                val w = d.item?.w ?: 1
                                val h = d.item?.h ?: 1
                                val (px, py) = geo.cell(pointer)
                                val x = if (w == 1) px else ((pointer.x - d.grab.x - geo.grid.left) / geo.cellW).roundToInt().coerceIn(0, layout.cols - w)
                                val y = if (h == 1) py else ((pointer.y - d.grab.y - geo.grid.top) / geo.cellH).roundToInt().coerceIn(0, layout.rows - h)
                                Box(
                                    Modifier.offset(cellW * x, cellH * y).size(cellW * w, cellH * h).padding(3.dp)
                                        .border(2.dp, accent.copy(alpha = .8f), RoundedCornerShape(16.dp))
                                )
                            }
                        }
                    }
                }

                if (LP.clockPosition == 2) clock()
                PageIndicator(pager.currentPage, pager.pageCount, layout.home)
                Dock(
                    repo, byPkg, geo, dragged = drag?.takeIf { it.moved }?.dockPkg,
                    onLaunch = ::launch, onLibrary = { overlay = Overlay.Library }, onHidden = { overlay = Overlay.Hidden },
                )
            }

            if (resizing != null) Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)) {
                VxButton("Done resizing", accent = true) { resizing = null }
            }

            drag?.takeIf { it.moved }?.let { d ->
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DropTarget("Remove", geo.remove.contains(pointer), Modifier.weight(1f).onGloballyPositioned { geo.remove = it.boundsInRoot() })
                    if (d.appPkg != null) DropTarget("App info", geo.info.contains(pointer), Modifier.weight(1f).onGloballyPositioned { geo.info = it.boundsInRoot() })
                }
                DisposableEffect(Unit) { onDispose { geo.remove = Rect.Zero; geo.info = Rect.Zero } }
                Box(Modifier.offset { IntOffset((pointer.x - d.grab.x).roundToInt(), (pointer.y - d.grab.y).roundToInt()) }.zIndex(10f)) {
                    DragPreview(repo, d, byPkg, folders, geo, widgets)
                }
            }

            // ---- overlays
            // Stops touches on blank parts of an open screen from reaching the icons behind it.
            if (overlay != Overlay.None) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })
            AnimatedVisibility(
                overlay == Overlay.Library,
                enter = slideInHorizontally { -it } + fadeIn(), exit = slideOutHorizontally { -it } + fadeOut(),
            ) {
                LeftAppLibrary(
                    repo = repo, apps = apps,
                    onClose = ::close,
                    onMenu = { overlay = Overlay.AppMenu(it.pkg) },
                    onSettings = { overlay = Overlay.Settings },
                    onHidden = { overlay = Overlay.Hidden },
                    onFolderLock = { overlay = Overlay.FolderLock },
                )
            }
            AnimatedVisibility(overlay == Overlay.Panel, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                QuickPanel(onClose = ::close, onSettings = { overlay = Overlay.Settings })
            }

            when (val o = overlay) {
                Overlay.Settings -> SettingsScreen(
                    repo, apps, onClose = ::close,
                    onPages = { overlay = Overlay.Pages },
                    onWidgets = { overlay = Overlay.Widgets },
                    onFolders = { overlay = Overlay.ManageFolders(null) },
                    onHidden = { overlay = Overlay.Hidden },
                    onAppLock = { overlay = Overlay.AppLock },
                    onFolderLock = { overlay = Overlay.FolderLock },
                    onWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                )
                Overlay.EditSheet -> EditSheet(
                    onClose = ::close,
                    onApps = { overlay = Overlay.Apps },
                    onWidgets = { overlay = Overlay.Widgets },
                    onWallpaper = { close(); wallpaperPicker.launch(arrayOf("image/*")) },
                    onPages = { overlay = Overlay.Pages },
                    onSettings = { overlay = Overlay.Settings },
                )
                Overlay.Pages -> PagesEditor(widgets, byPkg, onClose = ::close, onOpen = { close() })
                Overlay.Apps -> AppPicker(repo, apps, pager.currentPage.coerceAtMost(layout.pages - 1), onClose = ::close)
                Overlay.Widgets -> WidgetPickerScreen(widgets, onClose = ::close) { info ->
                    val (w, h) = widgets.defaultSpan(info, geo.cellW, geo.cellH)
                    val page = pager.currentPage.coerceAtMost(layout.pages - 1)
                    close()
                    onAddWidget(info, page, w, h)
                }
                Overlay.AppLock -> AppLockHub(repo = repo, apps = apps, onClose = ::close)
                Overlay.FolderLock -> FolderLockScreen(onClose = ::close)
                Overlay.Hidden -> {
                    var unlocked by remember { mutableStateOf(false) }
                    HiddenAppsScreen(repo, apps, unlocked = unlocked, onUnlock = { unlocked = true }, onClose = ::close)
                }
                is Overlay.AppMenu -> byPkg[o.pkg]?.let { app ->
                    AppMenuSheet(repo, app, o.itemId, onClose = ::close,
                        onFolder = { overlay = Overlay.ManageFolders(null) }, onAppLock = { overlay = Overlay.AppLock })
                }
                is Overlay.WidgetMenu -> WidgetMenuSheet(widgets, o.itemId, onClose = ::close, onResize = { close(); resizing = o.itemId })
                is Overlay.Folder -> folders.firstOrNull { it.id == o.folderId }?.let { f ->
                    FolderPopup(repo, f, byPkg, onClose = ::close, onLaunch = ::launch,
                        onManage = { overlay = Overlay.ManageFolders(f.id) }, onChanged = ::reloadFolders)
                }
                is Overlay.ManageFolders -> FolderManagerDialog(
                    repo, apps.filter { it.pkg !in LP.hidden }, onClose = {
                        close()
                        // New folders appear on the current home page.
                        FolderStore.all(ctx).filter { !WorkspaceStore.layout.contains(ItemType.FOLDER, it.id) }.forEach {
                            if (o.folderId == null) WorkspaceStore.update(WorkspaceStore.layout.add(ItemType.FOLDER, it.id, from = pager.currentPage.coerceAtMost(layout.pages - 1)))
                        }
                    },
                    initialFolderId = o.folderId, onFoldersChanged = { folders = it },
                )
                else -> {}
            }

            pendingWallpaper?.let { uri ->
                WallpaperPreviewDialog(uri,
                    onApply = {
                        try {
                            ctx.contentResolver.takePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            LP.putString("customWallpaperUri", uri); LP.putInt("wallpaper", 3); wallpaperVersion++
                        } catch (_: Exception) { toast(ctx, "Unable to save this wallpaper.") }
                        pendingWallpaper = null
                    },
                    onCancel = { pendingWallpaper = null },
                )
            }
            pinApp?.let { app -> ProtectedAppLaunchDialog(repo, app, onDismiss = { pinApp = null }, onLaunched = {}) }
            pinFolder?.let { id -> PinPrompt("Unlock folder", onDismiss = { pinFolder = null }) { pinFolder = null; overlay = Overlay.Folder(id) } }
        }
    }
}

private fun Modifier.pageTransition(offset: () -> Float) = graphicsLayer {
    val o = offset().coerceIn(-1f, 1f)
    when (LP.transitionStyle) {
        1 -> alpha = 1f - abs(o) * .8f
        3 -> { rotationY = o * -35f; cameraDistance = 16f * density }
        4 -> { val s = 1f - abs(o) * .2f; scaleX = s; scaleY = s; alpha = 1f - abs(o) * .5f }
    }
}

/** The largest icon that leaves room for its label, so nothing is ever clipped. */
private fun iconSize(cellW: Dp, cellH: Dp): Dp {
    val label = if (LP.labels) (16 * LP.labelScale / 100).dp else 0.dp
    val fit = minOf(cellW - 8.dp, cellH - label - 8.dp).coerceAtLeast(20.dp)
    return minOf(58.dp * (LP.iconScale / 100f), fit)
}

@Composable
private fun TileLabel(text: String) {
    Text(
        text, color = Vx.Ivory, fontFamily = Vx.font, fontSize = (10 * LP.labelScale / 100f).sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 3.dp),
    )
}

@Composable
private fun Badge(count: Int, modifier: Modifier) {
    if (count > 0) Box(modifier.size(11.dp).clip(CircleShape).background(LocalAccent.current).border(1.5.dp, Vx.Graphite, CircleShape))
}

@Composable
private fun AppTile(repo: AppRepo, app: AppInfo, size: Dp, label: Boolean, onClick: () -> Unit) {
    val count = NotifCounts.counts.collectAsState().value[app.pkg] ?: 0
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            AppIcon(repo, app.pkg, size)
            Badge(count, Modifier.align(Alignment.TopEnd))
        }
        if (label) TileLabel(repo.label(app))
    }
}

@Composable
private fun FolderTile(repo: AppRepo, folder: VyomFolder, size: Dp, label: Boolean, onClick: () -> Unit) {
    val counts by NotifCounts.counts.collectAsState()
    val locked = FolderLockStore.isLocked(LocalContext.current, folder.id)
    val members = folder.packages.filter { it !in LP.hidden }
    Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(
                Modifier.size(size).clip(RoundedCornerShape(30)).background(Vx.Ghost.copy(alpha = .92f)).border(1.dp, Vx.Edge, RoundedCornerShape(30)),
                contentAlignment = Alignment.Center,
            ) {
                // A locked folder does not reveal what is inside.
                if (locked || members.isEmpty()) Text(if (locked) "🔒" else folder.icon, color = LocalAccent.current, fontSize = (size.value * .42f).sp)
                else Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    members.take(4).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { row.forEach { AppIcon(repo, it, size * .38f) } }
                    }
                }
            }
            Badge(members.sumOf { counts[it] ?: 0 }, Modifier.align(Alignment.TopEnd))
        }
        if (label) TileLabel(folder.name)
    }
}

@Composable
private fun HostedWidget(widgets: WidgetController, item: Item, onRemove: () -> Unit) {
    val id = item.ref.toIntOrNull() ?: return
    val info = remember(id, HomeSignal.resume) { widgets.manager.getAppWidgetInfo(id) }
    if (info == null) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
            Mono("Widget unavailable · tap to remove", Vx.Dim, 10)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth.value.roundToInt()
        val h = maxHeight.value.roundToInt()
        AndroidView(
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)),
            factory = { c -> widgets.host.createView(c, id, info) },
            update = { view ->
                // Tells the provider its real size so it can switch layouts.
                if (view.tag != w to h) {
                    view.tag = w to h
                    @Suppress("DEPRECATION") view.updateAppWidgetSize(null, w, h, w, h)
                }
            },
        )
    }
}

/** Outline with four edge handles; each drag step snaps to whole cells. */
@Composable
private fun ResizeFrame(widgets: WidgetController, item: Item, cellW: Dp, cellH: Dp) {
    val accent = LocalAccent.current
    val density = LocalDensity.current
    val pxW = with(density) { cellW.toPx() }
    val pxH = with(density) { cellH.toPx() }
    val min = item.ref.toIntOrNull()?.let { widgets.manager.getAppWidgetInfo(it) }?.let { widgets.minSpan(it, pxW, pxH) } ?: (1 to 1)
    val latest by rememberUpdatedState(item)

    fun apply(left: Int, top: Int, right: Int, bottom: Int) {
        val i = latest
        val w = i.w - left + right
        val h = i.h - top + bottom
        if (w < min.first.coerceAtMost(i.w) || h < min.second.coerceAtMost(i.h)) return
        WorkspaceStore.update(WorkspaceStore.layout.resize(i.id, i.x + left, i.y + top, w, h))
    }

    Box(Modifier.offset(cellW * item.x, cellH * item.y).size(cellW * item.w, cellH * item.h)) {
        Box(Modifier.fillMaxSize().padding(2.dp).border(2.dp, accent, RoundedCornerShape(18.dp)).pointerInput(Unit) { detectTapGestures {} })
        // 0 left, 1 top, 2 right, 3 bottom
        listOf(Alignment.CenterStart, Alignment.TopCenter, Alignment.CenterEnd, Alignment.BottomCenter).forEachIndexed { side, align ->
            Box(
                Modifier.align(align).size(36.dp).pointerInput(side, pxW, pxH) {
                    var total = 0f
                    detectDragGestures(onDragStart = { total = 0f }) { change, amount ->
                        change.consume()
                        total += if (side % 2 == 0) amount.x else amount.y
                        val cell = if (side % 2 == 0) pxW else pxH
                        if (abs(total) >= cell * .6f) {
                            val step = if (total > 0) 1 else -1
                            total -= step * cell
                            when (side) { 0 -> apply(step, 0, 0, 0); 1 -> apply(0, step, 0, 0); 2 -> apply(0, 0, step, 0); else -> apply(0, 0, 0, step) }
                        }
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(16.dp).clip(CircleShape).background(accent).border(2.dp, Vx.Graphite, CircleShape)) }
        }
    }
}

@Composable
private fun DragPreview(repo: AppRepo, d: Drag, byPkg: Map<String, AppInfo>, folders: List<VyomFolder>, geo: Geometry, widgets: WidgetController) {
    val density = LocalDensity.current
    val w = with(density) { geo.cellW.toDp() }
    val h = with(density) { geo.cellH.toDp() }
    val item = d.item
    Box(Modifier.size(w * (item?.w ?: 1), h * (item?.h ?: 1)).graphicsLayer { scaleX = 1.08f; scaleY = 1.08f }, contentAlignment = Alignment.Center) {
        val pkg = d.appPkg
        when {
            pkg != null -> byPkg[pkg]?.let { AppIcon(repo, it.pkg, iconSize(w, h)) }
            item?.type == ItemType.FOLDER -> folders.firstOrNull { it.id == item.ref }?.let { FolderTile(repo, it, iconSize(w, h), false) {} }
            item != null -> Box(
                Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(18.dp)).background(Vx.Ghost.copy(alpha = .85f)),
                contentAlignment = Alignment.Center,
            ) { Mono(item.ref.toIntOrNull()?.let { widgets.manager.getAppWidgetInfo(it) }?.let { widgets.label(it) } ?: "Widget", Vx.Ivory, 11) }
        }
    }
}

@Composable
private fun DropTarget(label: String, over: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.height(44.dp).clip(shape).background(if (over) LocalAccent.current else Vx.Panel).border(1.dp, Vx.Edge, shape),
        contentAlignment = Alignment.Center,
    ) { Mono(label, if (over) Vx.Graphite else Vx.Ivory, 12, 1f) }
}

@Composable
private fun PageIndicator(current: Int, count: Int, home: Int) {
    val accent = LocalAccent.current
    Row(Modifier.fillMaxWidth().height(18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        when (LP.pageIndicator) {
            0 -> repeat(count) {
                val d = if (it == current) 7.dp else 5.dp
                val color = if (it == current) accent else if (it == home) Vx.Dim else Vx.Edge
                Box(Modifier.padding(horizontal = 3.dp).size(d).clip(CircleShape).background(color))
            }
            1 -> Mono("${current + 1} / $count", Vx.Dim, 10, 1f)
        }
    }
}

@Composable
private fun Dock(
    repo: AppRepo, byPkg: Map<String, AppInfo>, geo: Geometry, dragged: String?,
    onLaunch: (AppInfo) -> Unit, onLibrary: () -> Unit, onHidden: () -> Unit,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(LP.dockRadius.dp)
    val alpha = LP.dockAlpha / 100f
    val floating = LP.dockStyle == 2
    val counts by NotifCounts.counts.collectAsState()
    val items = LP.dock.mapNotNull { byPkg[it] }.take(LP.dockCapacity)
    val half = (items.size + 1) / 2
    val iconDp = minOf(50.dp * (LP.dockIconScale / 100f), (LP.dockHeight - if (LP.dockLabels) 26 else 12).dp)

    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = if (floating) 26.dp else 10.dp).padding(bottom = if (floating) 10.dp else 2.dp)) {
        Row(
            Modifier.fillMaxWidth().height(LP.dockHeight.dp).clip(shape)
                .then(
                    when (LP.dockStyle) {
                        0 -> Modifier
                        3 -> Modifier.border(1.5.dp, accent.copy(alpha = alpha), shape)
                        else -> Modifier.background(Vx.Panel.copy(alpha = alpha)).border(1.dp, Vx.Edge.copy(alpha = alpha), shape)
                    }
                )
                .onGloballyPositioned { geo.dock = it.boundsInRoot() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            @Composable
            fun RowScope.cell(app: AppInfo) = key(app.pkg) {
                Column(
                    Modifier.weight(1f).alpha(if (dragged == app.pkg) .2f else 1f)
                        .onGloballyPositioned { geo.dockApps[app.pkg] = it.boundsInRoot() }
                        .clickable { onLaunch(app) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        AppIcon(repo, app.pkg, iconDp)
                        Badge(counts[app.pkg] ?: 0, Modifier.align(Alignment.TopEnd))
                    }
                    if (LP.dockLabels) TileLabel(repo.label(app))
                }
            }
            items.take(half).forEach { cell(it) }
            if (LP.dockLibraryButton) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(iconDp).clip(CircleShape).background(Vx.Ghost).border(1.dp, accent, CircleShape)
                        .combinedClickable(onClick = onLibrary, onLongClick = onHidden),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(iconDp * .44f)) {
                        for (r in 0..2) for (c in 0..2) drawCircle(accent, size.width / 10f, Offset((c + .5f) * size.width / 3, (r + .5f) * size.height / 3))
                    }
                }
            }
            items.drop(half).forEach { cell(it) }
            if (items.isEmpty() && !LP.dockLibraryButton) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Mono("Drag apps here", Vx.Dim, 10) }
        }
    }
}
