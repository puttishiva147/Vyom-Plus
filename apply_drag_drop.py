from pathlib import Path
import sys

root = Path(sys.argv[1]) / "app/src/main/java/com/shiva/vyomplus/launcher"
home = root / "HomeScreen.kt"
s = home.read_text()

# Give each app cell its absolute index so a drag can cross page boundaries.
call = "AppGridPage(vm.repo, slice, onMenu = { menu = it }, modifier = Modifier.weight(1f), editMode = editHome)"
if call not in s:
    raise SystemExit("AppGridPage pager call not found")
s = s.replace(call, call[:-1] + ", globalStartIndex = appPage * per, pageCapacity = per, onMoved = { target -> pagerScope.launch { pager.animateScrollToPage((widgetPageCount + target / per).coerceIn(widgetPageCount, totalPages - 1)) } })", 1)

if "val pagerScope = rememberCoroutineScope()" not in s:
    anchor = "val pager = rememberPagerState(initialPage = widgetPageCount) { totalPages }"
    if anchor not in s:
        raise SystemExit("Pager state anchor not found")
    s = s.replace(anchor, anchor + "\n    val pagerScope = rememberCoroutineScope()", 1)

# The widget UX patch already renders only occupied rows.
if "val visibleRows = " not in s:
    old_rows = """            for (r in 0 until LP.rows) {
                Row(Modifier.weight(1f).fillMaxWidth()) {"""
    new_rows = """            val visibleRows = kotlin.math.ceil(items.size / LP.cols.toFloat()).toInt().coerceIn(1, LP.rows)
            for (r in 0 until visibleRows) {
                Row(Modifier.fillMaxWidth().height(112.dp)) {"""
    if old_rows not in s:
        raise SystemExit("App grid row anchor not found")
    s = s.replace(old_rows, new_rows, 1)

gesture_import = "import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress"
if gesture_import not in s:
    s = s.replace("import androidx.compose.foundation.gestures.detectDragGestures", "import androidx.compose.foundation.gestures.detectDragGestures\n" + gesture_import, 1)

old_cell_sig = "private fun AppCell(repo: AppRepo, app: AppInfo, showLabel: Boolean, onMenu: (AppInfo) -> Unit) {"
new_cell_sig = "private fun AppCell(repo: AppRepo, app: AppInfo, showLabel: Boolean, onMenu: (AppInfo) -> Unit, allowLongPressMenu: Boolean = true) {"
if old_cell_sig not in s:
    raise SystemExit("AppCell signature anchor not found")
s = s.replace(old_cell_sig, new_cell_sig, 1)
old_click = ".combinedClickable(onClick = { buzz(); launchApp() }, onLongClick = { buzz(); onMenu(app) })"
new_click = ".combinedClickable(onClick = { buzz(); launchApp() }, onLongClick = { if (allowLongPressMenu) { buzz(); onMenu(app) } })"
if old_click not in s:
    raise SystemExit("AppCell long-press anchor not found")
s = s.replace(old_click, new_click, 1)

old_grid_sig = "private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier, editMode: Boolean = false) {"
new_grid_sig = "private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier, editMode: Boolean = false, globalStartIndex: Int = 0, pageCapacity: Int = LP.cols * LP.rows, onMoved: (Int) -> Unit = {}) {"
if old_grid_sig not in s:
    raise SystemExit("AppGridPage signature anchor not found")
s = s.replace(old_grid_sig, new_grid_sig, 1)

start = s.index("                            items.getOrNull(r * LP.cols + c)?.let { app ->", s.index("private fun AppGridPage"))
end = s.index("\n                            }\n                        }", start) + len("\n                            }")
block = """                            items.getOrNull(r * LP.cols + c)?.let { app ->
                                val localIndex = r * LP.cols + c
                                var dragOffset by remember(app.pkg) { mutableStateOf(Offset.Zero) }
                                Box(
                                    Modifier.offset { androidx.compose.ui.unit.IntOffset(dragOffset.x.toInt(), dragOffset.y.toInt()) }
                                        .pointerInput(editMode, app.pkg, globalStartIndex, pageCapacity, items.size) {
                                            if (editMode) detectDragGesturesAfterLongPress(
                                                onDragStart = { dragOffset = Offset.Zero },
                                                onDragEnd = {
                                                    val cellW = size.width.toFloat().coerceAtLeast(1f)
                                                    val cellH = size.height.toFloat().coerceAtLeast(1f)
                                                    val pageDelta = when {
                                                        dragOffset.x > cellW * LP.cols * .45f -> pageCapacity
                                                        dragOffset.x < -cellW * LP.cols * .45f -> -pageCapacity
                                                        else -> 0
                                                    }
                                                    val dx = if (pageDelta == 0) (dragOffset.x / cellW).toInt() else 0
                                                    val dy = (dragOffset.y / cellH).toInt()
                                                    val from = LP.pins.indexOf(app.pkg)
                                                    val target = (globalStartIndex + localIndex + pageDelta + dy * LP.cols + dx).coerceIn(0, (LP.pins.size - 1).coerceAtLeast(0))
                                                    if (from >= 0 && target != from && LP.pins.isNotEmpty()) {
                                                        val moved = LP.pins.removeAt(from)
                                                        LP.pins.add(target.coerceIn(0, LP.pins.size), moved)
                                                        LP.saveLists()
                                                        onMoved(target)
                                                    }
                                                    dragOffset = Offset.Zero
                                                },
                                                onDragCancel = { dragOffset = Offset.Zero },
                                            ) { change, amount ->
                                                change.consume()
                                                dragOffset += amount
                                            }
                                        },
                                ) {
                                    AppCell(repo, app, true, onMenu, allowLongPressMenu = !editMode)
                                }
                            }"""
s = s[:start] + block + s[end:]

left = "left.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }"
left_new = "left.forEach { app -> val index = LP.dock.indexOf(app.pkg); Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { DockAppCell(repo, app, index, onMenu) } }"
right = "right.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }"
right_new = "right.forEach { app -> val index = LP.dock.indexOf(app.pkg); Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { DockAppCell(repo, app, index, onMenu) } }"
if left not in s or right not in s:
    raise SystemExit("Dock app cell anchors not found")
s = s.replace(left, left_new, 1).replace(right, right_new, 1)

insert = s.index("// ------------------------------------------------------------------------ widgets page")
dock = """@Composable
private fun DockAppCell(repo: AppRepo, app: AppInfo, originalIndex: Int, onMenu: (AppInfo) -> Unit) {
    var offset by remember(app.pkg) { mutableStateOf(Offset.Zero) }
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(offset.x.toInt(), offset.y.toInt()) }
        .pointerInput(app.pkg, originalIndex) {
            detectDragGesturesAfterLongPress(
                onDragEnd = {
                    val direction = when {
                        offset.x > size.width * .35f -> 1
                        offset.x < -size.width * .35f -> -1
                        else -> 0
                    }
                    val from = LP.dock.indexOf(app.pkg)
                    val to = (from + direction).coerceIn(0, LP.dock.lastIndex)
                    if (from >= 0 && to in LP.dock.indices && from != to) {
                        val moved = LP.dock.removeAt(from)
                        LP.dock.add(to, moved)
                        LP.saveLists()
                    }
                    offset = Offset.Zero
                },
                onDragCancel = { offset = Offset.Zero },
            ) { change, amount -> change.consume(); offset += amount }
        }) {
        AppCell(repo, app, false, onMenu, allowLongPressMenu = false)
    }
}

"""
s = s[:insert] + dock + s[insert:]
home.write_text(s)
print("Added cross-page home-app drag and dock reordering.")
