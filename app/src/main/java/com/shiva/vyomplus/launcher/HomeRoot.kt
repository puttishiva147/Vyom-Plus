@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.shiva.vyomplus.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.ui.composed
import com.shiva.vyomplus.ui.Motion
import com.shiva.vyomplus.ui.fall
import com.shiva.vyomplus.ui.arrive
import com.shiva.vyomplus.ui.trackTouch
import com.shiva.vyomplus.tr
import androidx.compose.ui.geometry.Size
import android.accessibilityservice.AccessibilityService
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    /** Asks which private place to open: hidden apps or My Space. */
    object Private : Overlay
    object Search : Overlay
    data class AppMenu(val pkg: String, val itemId: Long? = null) : Overlay
    data class WidgetMenu(val itemId: Long) : Overlay
    data class FolderMenu(val itemId: Long) : Overlay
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
    var clock = Rect.Zero
    var area = Rect.Zero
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
    val accent = LP.accentColor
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
    var clockEdit by remember { mutableStateOf(false) }
    val torch = remember { Torch(ctx) }
    DisposableEffect(Unit) { torch.start(); onDispose { torch.stop() } }

    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingWallpaper = uri.toString()
    }

    val pager = rememberPagerState(initialPage = layout.home) {
        WorkspaceStore.layout.pages + if (drag?.moved == true) 1 else 0
    }

    val scope = rememberCoroutineScope()
    fun clockOnScreen() = LP.clockStyle != 3 && (LP.clockAllPages || pager.currentPage == WorkspaceStore.layout.home)
    /** 1 on the main page, fading to 0 as it is swiped away. */
    fun clockAlpha() = if (LP.clockAllPages) 1f
        else (1f - abs(pager.currentPage + pager.currentPageOffsetFraction - WorkspaceStore.layout.home)).coerceIn(0f, 1f)

    fun reloadFolders() { folders = FolderStore.all(ctx) }
    fun close() { overlay = Overlay.None; reloadFolders() }

    fun launch(app: AppInfo) {
        if (app.pkg in LP.lockedApps) pinApp = app
        else if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}")
    }
    fun openFolder(id: String) {
        if (FolderLockStore.isLocked(ctx, id)) pinFolder = id else overlay = Overlay.Folder(id)
    }
    fun runGesture(key: String) {
        val slot = GESTURE_SLOTS.firstOrNull { it.key == key } ?: return
        when (slot.current()) {
            1 -> openShade(ctx)
            2 -> overlay = Overlay.Panel
            3 -> overlay = Overlay.Library
            4 -> overlay = Overlay.Settings
            5 -> a11y(ctx, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Lock")
            6 -> overlay = Overlay.Search
            7 -> a11y(ctx, AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents")
            8 -> a11y(ctx, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Screenshot")
            9 -> overlay = Overlay.EditSheet
            10 -> overlay = Overlay.Pages
            11 -> if (torch.available) torch.toggle() else toast(ctx, "No flashlight")
            ACTION_APP -> byPkg[LP.gestureApp(key)]?.let { launch(it) } ?: toast(ctx, "Choose an app for this gesture in Settings")
        }
    }

    /** Settings must stay reachable however the gestures are assigned. */
    fun settingsReachable() = LP.dockLibraryButton || GESTURE_SLOTS.any { it.current() in listOf(3, 4, 9) }

    /** Lets the clock be dragged anywhere, starting from where it is now. */
    fun startClockEdit() {
        if (LP.lockLayout) { toast(ctx, "Unlock the layout in Settings first"); return }
        if (LP.clockPosition != 3) {
            val room = geo.area.height - geo.clock.height
            if (room > 0) LP.putInt("clockY", ((geo.clock.top - geo.area.top) / room * 1000).roundToInt())
            LP.putInt("clockX", LP.clockAlign * 500)
            LP.putInt("clockPosition", 3)
        }
        overlay = Overlay.None
        scope.launch { pager.scrollToPage(WorkspaceStore.layout.home) }
        clockEdit = true
    }

    // Coming back from another screen (restore, settings, a picker) must show the newest folders.
    LaunchedEffect(HomeSignal.resume) { reloadFolders() }
    LaunchedEffect(HomeSignal.tick) {
        if (HomeSignal.tick > 0) {
            overlay = Overlay.None; resizing = null; clockEdit = false; reloadFolders()
            val home = WorkspaceStore.layout.home
            if (pager.currentPage != home) if (LP.transitionStyle == 2 || !LP.anim) pager.scrollToPage(home) else pager.animateScrollToPage(home)
        }
    }
    LaunchedEffect(HomeSignal.ask) {
        when (HomeSignal.ask) { "library" -> overlay = Overlay.Library; "settings" -> overlay = Overlay.Settings; "vani" -> { settingsStart = "VANI"; overlay = Overlay.Settings } }
        HomeSignal.ask = ""
    }
    LaunchedEffect(LP.cols, LP.rows) { WorkspaceStore.update(WorkspaceStore.layout.regrid(LP.cols, LP.rows)) }
    // A free-standing clock keeps its room: icons and widgets under it move aside.
    LaunchedEffect(WorkspaceStore.layout, LP.clockPosition, LP.clockStyle, LP.clockX, LP.clockY, LP.clockScale, LP.clockWidth, clockEdit, overlay) {
        if (LP.clockPosition != 3 || LP.clockStyle == 3 || clockEdit || drag != null || resizing != null || overlay != Overlay.None) return@LaunchedEffect
        delay(500) // let the clock and grid be measured
        val clock = geo.clock
        if (clock.isEmpty || geo.grid.isEmpty) return@LaunchedEffect
        val cells = buildSet {
            for (x in 0 until LP.cols) for (y in 0 until LP.rows) {
                val cell = Rect(Offset(geo.grid.left + x * geo.cellW, geo.grid.top + y * geo.cellH), Size(geo.cellW, geo.cellH))
                val shared = cell.intersect(clock)
                if (shared.width > 0 && shared.height > 0 && shared.width * shared.height > cell.width * cell.height * .3f) add(x to y)
            }
        }
        if (cells.isEmpty() || cells.size == LP.cols * LP.rows) return@LaunchedEffect
        val next = WorkspaceStore.layout.clear(WorkspaceStore.layout.home, cells)
        if (next != WorkspaceStore.layout) WorkspaceStore.update(next)
    }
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
        if (overlay != Overlay.None || resizing != null || (clockOnScreen() && geo.clock.contains(p))) return null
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
            else -> Overlay.FolderMenu(item.id)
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
            clockEdit -> clockEdit = false
            overlay != Overlay.None -> close()
            // A home screen ignores Back once nothing is open.
        }
    }

    CompositionLocalProvider(LocalAccent provides accent) {
        val latestHit by rememberUpdatedState(::hit)
        val latestClockOnScreen by rememberUpdatedState(::clockOnScreen)
        val latestDrop by rememberUpdatedState(::drop)
        val latestMenu by rememberUpdatedState(::showMenu)
        val latestGesture by rememberUpdatedState(::runGesture)
        val latestClockEdit by rememberUpdatedState(::startClockEdit)
        val latestReachable by rememberUpdatedState(::settingsReachable)
        val blurred = overlay == Overlay.Panel || (overlay == Overlay.Library && LP.libraryAlpha < 97) || overlay == Overlay.EditSheet || overlay is Overlay.Folder

        Box(
            Modifier.trackTouch().fillMaxSize().pointerInput(Unit) {
                // One controller, watching before the children, so a drag survives page turns.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (overlay != Overlay.None || resizing != null || clockEdit) return@awaitEachGesture
                    val start = down.position
                    val target = latestHit(start)
                    val inGrid = geo.grid.contains(start)
                    val onClock = latestClockOnScreen() && geo.clock.contains(start)
                    val onDock = geo.dock.contains(start)
                    val onWidget = target?.item?.type == ItemType.WIDGET // widgets scroll their own lists
                    val edgeZone = 56.dp.toPx()
                    val edgeKey = when {
                        !inGrid || onClock -> null
                        start.x < edgeZone && LP.gestureEdgeLeft != 0 -> "gestureEdgeLeft"
                        start.x > size.width - edgeZone && LP.gestureEdgeRight != 0 -> "gestureEdgeRight"
                        else -> null
                    }
                    var last = start
                    var edgeSwipe = false
                    var lifted = false
                    var multi = false

                    // null = held still long enough, false = moved, lifted or a second finger
                    val released = withTimeoutOrNull(LP.holdTime.toLong()) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } > 1) { multi = true; break }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            last = change.position
                            lifted = !change.pressed
                            if (lifted || (last - start).getDistance() > viewConfiguration.touchSlop) break
                        }
                        false
                    }

                    if (released == null) {
                        if (onClock || target == null) {
                            val menu = !onClock && inGrid && (LP.gestureLongPress != 0 || !latestReachable())
                            if (onClock || menu) {
                                buzz()
                                if (onClock) latestClockEdit()
                                else if (!latestReachable()) overlay = Overlay.EditSheet
                                else latestGesture("gestureLongPress")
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
                                    if (!moved && (pointer - start).getDistance() > viewConfiguration.touchSlop) {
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

                    val threshold = swipeDistanceDp(LP.sensitivity).dp.toPx()

                    // One finger: watch for a swipe, switching to two-finger mode if another finger lands.
                    var pressed = !lifted
                    while (pressed && !multi) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } > 1) { multi = true; break }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        last = change.position
                        pressed = change.pressed
                        val d = last - start
                        val slop = viewConfiguration.touchSlop
                        val inward = if (edgeKey == "gestureEdgeRight") -d.x else d.x
                        if (edgeKey != null && inward > slop && inward > abs(d.y)) edgeSwipe = true
                        val vertical = !onWidget && !onDock && abs(d.y) > slop && abs(d.y) > abs(d.x)
                        val alongDock = onDock && abs(d.x) > slop && abs(d.x) > abs(d.y)
                        // Consuming keeps a swipe from also tapping what it started on.
                        if (edgeSwipe || vertical || alongDock) change.consume()
                    }

                    if (multi) {
                        var begin: Offset? = null
                        var spread = 0f
                        var centre = Offset.Zero
                        var apart = 0f
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val down2 = event.changes.filter { it.pressed }
                            if (down2.size >= 2) {
                                centre = (down2[0].position + down2[1].position) / 2f
                                apart = (down2[0].position - down2[1].position).getDistance()
                                if (begin == null) { begin = centre; spread = apart }
                            }
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        val from = begin ?: return@awaitEachGesture
                        if (spread > 0f && apart < spread * .7f) latestGesture("gesturePinch")
                        else when (classifySwipe(centre.x - from.x, centre.y - from.y, threshold * .7f)) {
                            Swipe.UP -> latestGesture("gestureTwoUp")
                            Swipe.DOWN -> latestGesture("gestureTwoDown")
                            Swipe.LEFT -> latestGesture("gestureTwoLeft")
                            Swipe.RIGHT -> latestGesture("gestureTwoRight")
                            null -> {}
                        }
                        return@awaitEachGesture
                    }

                    val d = last - start
                    val swipe = classifySwipe(d.x, d.y, threshold)
                    if (edgeSwipe) {
                        if (abs(d.x) >= threshold) latestGesture(edgeKey!!)
                    } else if (onDock) {
                        if (swipe == Swipe.LEFT) latestGesture("gestureDockLeft")
                        else if (swipe == Swipe.RIGHT) latestGesture("gestureDockRight")
                    } else if (!onWidget && start.y < geo.dock.top) {
                        if (swipe == Swipe.UP) latestGesture("gestureUp")
                        else if (swipe == Swipe.DOWN) latestGesture("gestureDown")
                    }
                }
            }
        ) {
            val depth by animateFloatAsState(if (overlay != Overlay.None) 1f else 0f, Motion.page(), label = "depth")
            LaunchedEffect(HomeSignal.resume) { Motion.drop() }
            LaunchedEffect(overlay) { if (overlay is Overlay.Folder) Motion.drop() }
            Box(Modifier.fillMaxSize().graphicsLayer {
                val s = if (overlay == Overlay.Library) 1f else 1f - depth * .07f
                scaleX = s; scaleY = s
            }.then(if (blurred && LP.blur > 0) Modifier.blur(LP.blur.dp) else Modifier)) {
            Wallpaper(wallpaperVersion)

            val clockShown = LP.clockStyle != 3
            SideEffect { if (!clockShown) geo.clock = Rect.Zero }
            Column(Modifier.fillMaxSize().statusBarsPadding().graphicsLayer { alpha = if (overlay == Overlay.Library) 1f - depth else 1f }) {
                if (LP.statusBar == 1) LockHeader(Modifier.displayCutoutPadding(), ink = Vx.Ivory, showTime = true)
                val clock: @Composable () -> Unit = {
                    if (clockShown) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        // The space stays on other pages so icons do not jump while swiping.
                        Box(Modifier.fillMaxWidth(LP.clockWidth / 100f).graphicsLayer { alpha = clockAlpha() }.onGloballyPositioned { geo.clock = it.boundsInRoot() }) {
                            ClockHeader()
                            if (!clockOnScreen()) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
                        }
                    }
                }
                if (LP.clockPosition < 2) clock()
                if (LP.searchBar == 1) SearchPill { overlay = Overlay.Search }

                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
                        .onGloballyPositioned { geo.grid = it.boundsInRoot() }
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { latestGesture("gestureTap") }, onDoubleTap = { latestGesture("gestureDoubleTap") })
                        }
                ) {
                    HorizontalPager(
                        state = pager,
                        // Stiff and without bounce, so a page is where the finger sent it at once.
                        flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = androidx.compose.animation.core.spring(1f, 900f, .5f),
                            // A fifth of the way is enough to turn the page.
                            snapPositionalThreshold = .2f),
                        beyondBoundsPageCount = 4, // every page stays built, so no widget is created in the middle of a swipe
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = drag == null && resizing == null,
                    ) { page ->
                        BoxWithConstraints(Modifier.fillMaxSize().pageTransition { (pager.currentPage - page) + pager.currentPageOffsetFraction }) {
                            val cellW = maxWidth / layout.cols
                            val cellH = maxHeight / layout.rows
                            layout.onPage(page).forEach { item ->
                                key(item.id) {
                                    Box(
                                        Modifier.offset(animateDpAsState(cellW * item.x, Motion.settle(Dp.VisibilityThreshold), label = "x").value,
                                            animateDpAsState(cellH * item.y, Motion.settle(Dp.VisibilityThreshold), label = "y").value)
                                            .size(cellW * item.w, cellH * item.h)
                                            .landing(drag?.moved == true && drag?.item?.id == item.id)
                                            .fall(item.y * 2 + item.x)
                                            .padding(LP.gridSpacing.dp / 2)
                                            .alpha(if (drag?.moved == true && drag?.item?.id == item.id) .2f else 1f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (item.type) {
                                            ItemType.APP -> byPkg[item.ref]?.takeIf { it.pkg !in LP.hidden }?.let { app ->
                                                AppTile(repo, app, iconSize(cellW, cellH), LP.labels) { launch(app) }
                                            }
                                            ItemType.FOLDER -> folders.firstOrNull { it.id == item.ref }?.let { f ->
                                                if (item.w > 1 || item.h > 1) BigFolderTile(repo, f, byPkg, item.w, item.h, onLaunch = ::launch) { openFolder(f.id) }
                                                else FolderTile(repo, f, iconSize(cellW, cellH), LP.labels) { openFolder(f.id) }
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
                PageIndicator({ pager.currentPage }, { pager.pageCount }, layout.home)
                if (LP.searchBar == 2) SearchPill { overlay = Overlay.Search }
                Dock(
                    repo, byPkg, geo, dragged = drag?.takeIf { it.moved }?.dockPkg,
                    onLaunch = ::launch, onLibrary = { overlay = Overlay.Library }, onHidden = { overlay = Overlay.Private },
                )
            }

            BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().onGloballyPositioned { geo.area = it.boundsInRoot() }) {
                val areaW = maxWidth
                val areaH = maxHeight
                if (clockShown && LP.clockPosition == 3) {
                    val visible by remember { derivedStateOf { clockAlpha() > 0f } }
                    if (visible || LP.clockAllPages) Box(Modifier.fillMaxSize().graphicsLayer { alpha = clockAlpha() }) {
                        FreeClock(geo, areaW, areaH, clockEdit)
                    }
                }
            }
            } // end of the blurrable home layer

            if (clockEdit) Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(Vx.corner.dp))
                    .background(Vx.Panel).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Mono("Drag the clock. Bottom-right dot: size. Side dot: width.", Vx.Ivory, 11)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VxButton("Centre", Modifier.weight(1f)) { LP.putInt("clockX", 500); LP.putInt("clockAlign", 1) }
                    VxButton("Back to top", Modifier.weight(1f)) { LP.putInt("clockPosition", 0); LP.putInt("clockWidth", 100); clockEdit = false }
                    VxButton("Done", Modifier.weight(1f), accent = true) { clockEdit = false }
                }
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
                enter = Motion.fromLeft(),
                exit = Motion.toLeft(),
            ) {
                LeftAppLibrary(
                    repo = repo, apps = apps,
                    onClose = ::close,
                    onMenu = { overlay = Overlay.AppMenu(it.pkg) },
                    onSettings = { overlay = Overlay.Settings },
                    onHidden = { overlay = Overlay.Hidden },
                )
            }
            AnimatedVisibility(
                overlay == Overlay.Panel,
                enter = Motion.fromTop(),
                exit = Motion.toTop(),
            ) {
                QuickPanel(onClose = ::close, onSettings = { overlay = Overlay.Settings })
            }
            AnimatedVisibility(
                overlay == Overlay.Search,
                enter = Motion.rise(),
                exit = Motion.sink(),
            ) {
                SearchScreen(repo, apps, onClose = ::close, onLaunch = ::launch,
                    onMenu = { overlay = Overlay.AppMenu(it.pkg) })
            }
            AnimatedVisibility(
                overlay == Overlay.Settings,
                enter = Motion.grow(),
                exit = Motion.shrink(),
            ) {
                SettingsScreen(
                    repo, apps, onClose = ::close,
                    onPages = { overlay = Overlay.Pages },
                    onWidgets = { overlay = Overlay.Widgets },
                    onFolders = { overlay = Overlay.ManageFolders(null) },
                    onHidden = { overlay = Overlay.Hidden },
                    onAppLock = { overlay = Overlay.AppLock },
                    onFolderLock = { overlay = Overlay.FolderLock },
                    onWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                    onEditClock = { close(); startClockEdit() },
                )
            }

            when (val o = overlay) {
                Overlay.EditSheet -> EditSheet(
                    onClose = ::close,
                    onApps = { overlay = Overlay.Apps },
                    onWidgets = { overlay = Overlay.Widgets },
                    onWallpaper = { close(); wallpaperPicker.launch(arrayOf("image/*")) },
                    onPages = { overlay = Overlay.Pages },
                    onSettings = { overlay = Overlay.Settings },
                )
                Overlay.Pages -> Box(Modifier.arrive(fromBottom = false)) { PagesEditor(widgets, byPkg, onClose = ::close, onOpen = { close() }) }
                Overlay.Apps -> AppPicker(repo, apps, pager.currentPage.coerceAtMost(layout.pages - 1), onClose = ::close)
                Overlay.Widgets -> WidgetPickerScreen(widgets, onClose = ::close) { info ->
                    val (w, h) = widgets.defaultSpan(info, geo.cellW, geo.cellH)
                    val page = pager.currentPage.coerceAtMost(layout.pages - 1)
                    close()
                    onAddWidget(info, page, w, h)
                }
                Overlay.AppLock -> AppLockHub(repo = repo, apps = apps, onClose = ::close)
                Overlay.FolderLock -> FolderLockScreen(onClose = ::close)
                Overlay.Private -> Sheet("Open", ::close) {
                    SheetRow("Hidden apps") { overlay = Overlay.Hidden }
                    SheetRow("My Space") {
                        close()
                        ctx.startActivity(Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                Overlay.Hidden -> {
                    var unlocked by remember { mutableStateOf(false) }
                    HiddenAppsScreen(repo, apps, unlocked = unlocked, onUnlock = { unlocked = true }, onClose = ::close)
                }
                is Overlay.AppMenu -> byPkg[o.pkg]?.let { app ->
                    AppMenuSheet(repo, app, o.itemId, onClose = ::close,
                        onFolder = { overlay = Overlay.ManageFolders(null) }, onAppLock = { overlay = Overlay.AppLock })
                }
                is Overlay.WidgetMenu -> WidgetMenuSheet(widgets, o.itemId, onClose = ::close, onResize = { close(); resizing = o.itemId })
                is Overlay.FolderMenu -> layout.item(o.itemId)?.let { item ->
                    FolderMenuSheet(
                        item, folders.firstOrNull { it.id == item.ref }?.name ?: "Folder", onClose = ::close,
                        onResize = { close(); resizing = item.id },
                        onEdit = { if (FolderLockStore.isLocked(ctx, item.ref)) { close(); toast(ctx, "Open the folder with your PIN to edit it") } else overlay = Overlay.ManageFolders(item.ref) },
                    )
                }
                is Overlay.Folder -> folders.firstOrNull { it.id == o.folderId }?.let { f ->
                    FolderPopup(repo, f, byPkg, onClose = ::close, onLaunch = ::launch,
                        onManage = { overlay = Overlay.ManageFolders(f.id) }, onChanged = ::reloadFolders)
                }
                is Overlay.ManageFolders -> HomeFolderManager(repo, apps, o.folderId, pager.currentPage.coerceAtMost(layout.pages - 1), onClose = ::close)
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

/** After being carried, an item settles back with a bounce. */
private fun Modifier.landing(carried: Boolean): Modifier = composed {
    val scale = remember { Animatable(0f) }
    val was = remember { booleanArrayOf(false) }
    LaunchedEffect(carried) {
        if (!carried && was[0] && Motion.on) { scale.snapTo(1f); scale.animateTo(0f, Motion.settle()) }
        was[0] = carried
    }
    graphicsLayer {
        translationY = -scale.value * 34.dp.toPx()
        scaleX = 1f + scale.value * .18f; scaleY = scaleX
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

/** The clock placed anywhere on the screen; position is stored as a share of the free space, so it survives any screen size. */
@Composable
private fun FreeClock(geo: Geometry, areaW: Dp, areaH: Dp, editing: Boolean) {
    val density = LocalDensity.current
    val accent = LocalAccent.current
    val fullW = with(density) { areaW.toPx() }
    val fullH = with(density) { areaH.toPx() }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val roomX = (fullW - box.width).coerceAtLeast(0f)
    val roomY = (fullH - box.height).coerceAtLeast(0f)
    val latestRoom by rememberUpdatedState(Offset(roomX, roomY))

    Box(
        Modifier.offset { IntOffset((roomX * LP.clockX / 1000f).roundToInt(), (roomY * LP.clockY / 1000f).roundToInt()) }
            .then(if (LP.clockWidth < 100) Modifier.widthIn(min = areaW * (LP.clockWidth / 100f)) else Modifier)
            .onGloballyPositioned { box = it.size; geo.clock = it.boundsInRoot() }
    ) {
        ClockHeader(fill = false)
        if (editing) {
            Box(
                Modifier.matchParentSize().border(2.dp, accent, RoundedCornerShape(Vx.corner.dp)).pointerInput(Unit) {
                    var at = Offset.Zero
                    detectDragGestures(onDragStart = {
                        at = Offset(latestRoom.x * LP.clockX / 1000f, latestRoom.y * LP.clockY / 1000f)
                    }) { change, amount ->
                        change.consume()
                        at = Offset((at.x + amount.x).coerceIn(0f, latestRoom.x), (at.y + amount.y).coerceIn(0f, latestRoom.y))
                        if (latestRoom.x > 0) LP.putInt("clockX", (at.x / latestRoom.x * 1000).roundToInt())
                        if (latestRoom.y > 0) LP.putInt("clockY", (at.y / latestRoom.y * 1000).roundToInt())
                    }
                }
            )
            Handle(Modifier.align(Alignment.BottomEnd)) {
                var scale = 0f
                detectDragGestures(onDragStart = { scale = LP.clockScale.toFloat() }) { change, amount ->
                    change.consume()
                    scale = (scale + (amount.x + amount.y) / 5f).coerceIn(60f, 160f)
                    LP.putInt("clockScale", scale.roundToInt())
                }
            }
            Handle(Modifier.align(Alignment.CenterEnd)) {
                var width = 0f
                detectDragGestures(onDragStart = { width = box.width.toFloat() }) { change, amount ->
                    change.consume()
                    width = (width + amount.x).coerceIn(fullW * .4f, fullW)
                    LP.putInt("clockWidth", (width / fullW * 100).roundToInt())
                }
            }
        }
    }
}

@Composable
private fun Handle(modifier: Modifier, drag: suspend PointerInputScope.() -> Unit) {
    Box(modifier.size(40.dp).pointerInput(Unit, block = drag), contentAlignment = Alignment.Center) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(LocalAccent.current).border(2.dp, Vx.Graphite, CircleShape))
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
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp, start = 1.dp, end = 1.dp),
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
        Modifier.fillMaxWidth().clickable(onClick = onClick),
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
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            val shape = when (LP.folderShape) { 1 -> CircleShape; 2 -> RoundedCornerShape(8); else -> RoundedCornerShape(30) }
            val columns = LP.folderGrid
            val mini = size * (if (columns == 3) .22f else if (LP.folderShape == 1) .3f else .36f)
            val tint = folderTint(folder)
            // A locked folder does not reveal what is inside.
            if (locked || members.isEmpty() || LP.folderLook == 0 || folder.icon != "folder")
                VyomFolderArt(if (locked) "security" else folder.icon, tint, size, shape, LP.folderAlpha / 100f)
            else VyomFolderSurface(tint, Modifier.size(size), shape, LP.folderAlpha / 100f) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    members.take(columns * columns).chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { row.forEach { AppIcon(repo, it, mini) } }
                    }
                }
            }
            Badge(members.sumOf { counts[it] ?: 0 }, Modifier.align(Alignment.TopEnd))
        }
        if (label) TileLabel(folder.name)
    }
}

/** A folder stretched over several cells: its apps open straight from the home screen. */
@Composable
private fun BigFolderTile(
    repo: AppRepo, folder: VyomFolder, byPkg: Map<String, AppInfo>, w: Int, h: Int,
    onLaunch: (AppInfo) -> Unit, onOpen: () -> Unit,
) {
    val locked = FolderLockStore.isLocked(LocalContext.current, folder.id)
    val apps = folder.packages.filter { it !in LP.hidden }.mapNotNull { byPkg[it] }
    val tint = folderTint(folder)
    VyomFolderSurface(tint, Modifier.fillMaxSize().clickable(onClick = onOpen), RoundedCornerShape(26.dp), LP.folderAlpha / 100f) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
            val header = 30.dp
            val columns = (maxWidth / 52.dp).toInt().coerceIn(2, 5)
            val rows = ((maxHeight - header) / 52.dp).toInt().coerceAtLeast(1)
            val icon = minOf(maxWidth / columns - 8.dp, (maxHeight - header) / rows - 6.dp, 52.dp).coerceAtLeast(20.dp)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(header).clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
                    VIcon(folder.icon, tint, 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Mono(folder.name, Vx.Ivory, 11, 0f, Modifier.weight(1f), maxLines = 1)
                    Box(Modifier.clip(CircleShape).background(Color(0x33FFFFFF)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        val more = apps.size - columns * rows
                        Mono(if (!locked && more > 0) "+$more  ›" else "Open  ›", Vx.Ivory, 10)
                    }
                }
                if (locked || apps.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    VIcon(if (locked) "security" else folder.icon, tint, icon)
                } else Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
                    apps.take(columns * rows).chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { app ->
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Box(Modifier.clickable { onLaunch(app) }) { AppIcon(repo, app.pkg, icon) }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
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
        key(id) {
            AndroidView(
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)),
                factory = { c ->
                    try { widgets.host.createView(c, id, info) }
                    catch (e: Exception) { android.widget.TextView(c).apply { text = tr("Widget could not load"); setTextColor(android.graphics.Color.GRAY) } }
                },
                update = { view ->
                    // Tells the provider its real size so it can switch layouts.
                    if (view is android.appwidget.AppWidgetHostView && view.tag != w to h) {
                        view.tag = w to h
                        @Suppress("DEPRECATION") view.updateAppWidgetSize(null, w, h, w, h)
                    }
                },
            )
        }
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
    val lift = remember { Animatable(1f) }
    LaunchedEffect(Unit) { lift.animateTo(1.14f, Motion.settle()) }
    Box(Modifier.size(w * (item?.w ?: 1), h * (item?.h ?: 1)).graphicsLayer { scaleX = lift.value; scaleY = lift.value }, contentAlignment = Alignment.Center) {
        val pkg = d.appPkg
        when {
            pkg != null -> byPkg[pkg]?.let { AppIcon(repo, it.pkg, iconSize(w, h)) }
            item?.type == ItemType.FOLDER -> folders.firstOrNull { it.id == item.ref }?.let {
                if (item.w > 1 || item.h > 1) BigFolderTile(repo, it, byPkg, item.w, item.h, onLaunch = {}) {}
                else FolderTile(repo, it, iconSize(w, h), false) {}
            }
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
private fun PageIndicator(currentPage: () -> Int, pageCount: () -> Int, home: Int) {
    val accent = LocalAccent.current
    // Read here, so turning a page redraws only the dots and not the whole home screen.
    val current = currentPage()
    val count = pageCount()
    Row(Modifier.fillMaxWidth().height(18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        when (LP.pageIndicator) {
            0 -> repeat(count) {
                val d = if (it == current) 7.dp else 5.dp
                val wide by animateDpAsState(if (it == current) 18.dp else d, Motion.control(Dp.VisibilityThreshold), label = "dot")
                val color = if (it == current) accent else if (it == home) Vx.Dim else Vx.Edge
                Box(Modifier.padding(horizontal = 3.dp).height(d).width(wide.coerceAtLeast(0.dp)).clip(CircleShape).background(color))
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
                    Modifier.weight(1f).fall(9 + items.indexOf(app)).alpha(if (dragged == app.pkg) .2f else 1f)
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
            val system = LocalViewConfiguration.current
            val patient = remember(system, LP.dockHold) {
                object : ViewConfiguration by system { override val longPressTimeoutMillis get() = LP.dockHold.toLong() }
            }
            if (LP.dockLibraryButton) CompositionLocalProvider(LocalViewConfiguration provides patient) { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(iconDp).clip(CircleShape).background(Vx.Ghost).border(1.dp, accent, CircleShape)
                        .combinedClickable(onClick = onLibrary, onLongClick = onHidden),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(iconDp * .44f)) {
                        for (r in 0..2) for (c in 0..2) drawCircle(accent, size.width / 10f, Offset((c + .5f) * size.width / 3, (r + .5f) * size.height / 3))
                    }
                }
            } }
            items.drop(half).forEach { cell(it) }
            if (items.isEmpty() && !LP.dockLibraryButton) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Mono("Drag apps here", Vx.Dim, 10) }
        }
    }
}
