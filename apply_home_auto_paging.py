from pathlib import Path
import re

root = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher")
home = root / "HomeScreen.kt"
s = home.read_text()

old = """    val pinned = LP.pins.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }
    val per = LP.cols * LP.rows
    val homePages = max(1, ceil(pinned.size / per.toFloat()).toInt())
    val pager = rememberPagerState(initialPage = 1) { homePages + 1 }
"""
new = """    val pinned = LP.pins.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }
    val screenHeightDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp

    // Respect the physical screen height: a user may select 6–7 rows in
    // settings, but a compact phone must paginate before icons get crushed.
    val appCellHeight = 120
    val rowsThatFit = ((screenHeightDp - 300).coerceAtLeast(appCellHeight * 2) / appCellHeight).coerceAtLeast(1)
    val rowsPerPage = minOf(LP.rows, rowsThatFit)
    val per = (LP.cols * rowsPerPage).coerceAtLeast(1)
    val homePages = max(1, ceil(pinned.size / per.toFloat()).toInt())

    // Pack widgets by their real provider minimum height and selected size.
    // When the next widget cannot fit, start another horizontally swipeable
    // widget page instead of extending the current page below the dock.
    val widgetSizeSnapshot = LP.widgetSizes.toMap()
    val widgetIdSnapshot = LP.widgetIds.toList()
    val widgetPageGroups = remember(widgetIdSnapshot, widgetSizeSnapshot, screenHeightDp) {
        val usableHeight = (screenHeightDp - 300).coerceAtLeast(120)
        val result = mutableListOf<MutableList<Int>>()
        var usedHeight = 0
        widgetIdSnapshot.forEach { id ->
            val providerHeight = widgets.manager.getAppWidgetInfo(id)?.minHeight?.dp?.coerceAtLeast(88.dp) ?: 120.dp
            val sizeClass = widgetSizeSnapshot[id] ?: 1
            val estimatedHeight = when (sizeClass) {
                0 -> providerHeight.coerceIn(88.dp, 116.dp)
                1 -> providerHeight.coerceIn(120.dp, 150.dp)
                2 -> providerHeight.coerceIn(156.dp, 190.dp)
                else -> providerHeight.coerceIn(196.dp, 230.dp)
            }.value.toInt()
            if (result.isEmpty() || (result.last().isNotEmpty() && usedHeight + estimatedHeight + 10 > usableHeight)) {
                result.add(mutableListOf())
                usedHeight = 0
            }
            result.last().add(id)
            usedHeight += estimatedHeight + 10
        }
        if (result.isEmpty()) result.add(mutableListOf())
        result.map { it.toList() }
    }
    val widgetPageCount = widgetPageGroups.size
    val totalPages = widgetPageCount + homePages
    val pager = rememberPagerState(initialPage = widgetPageCount) { totalPages }
    var previousWidgetPageCount by remember { mutableIntStateOf(widgetPageCount) }

    // Preserve the currently selected app page when widget insertion creates
    // another widget page before it.
    LaunchedEffect(widgetPageCount) {
        val delta = widgetPageCount - previousWidgetPageCount
        if (delta != 0 && pager.currentPage >= previousWidgetPageCount) {
            pager.scrollToPage((pager.currentPage + delta).coerceIn(0, totalPages - 1))
        }
        previousWidgetPageCount = widgetPageCount
    }
    LaunchedEffect(totalPages) {
        if (pager.currentPage >= totalPages) pager.scrollToPage((totalPages - 1).coerceAtLeast(0))
    }
"""
if old not in s:
    raise SystemExit("HomeRoot paging state anchor not found")
s = s.replace(old, new, 1)

s = s.replace("""        if (pager.currentPage != 1) {
            if (LP.transitionStyle == 2) pager.scrollToPage(1) else pager.animateScrollToPage(1)
        }""",
"""        if (pager.currentPage != widgetPageCount) {
            if (LP.transitionStyle == 2) pager.scrollToPage(widgetPageCount) else pager.animateScrollToPage(widgetPageCount)
        }""", 1)

old_pager = """                        if (page == 0) {
                            WidgetsPage(widgets, onAdd = { picker = true }, editMode = editHome)
                        } else {
                            val slice = pinned.drop((page - 1) * per).take(per)
                            Column(Modifier.fillMaxSize()) {
                                if (page == 1 && LP.clockStyle != 3 && LP.clockPosition == 1) ClockHeader(tvConnected = false) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
                                if (page == 1 && folders.isNotEmpty()) {
                                    FolderShortcuts(vm.repo, apps, folders, onOpen = { openFolderId = it; folderManager = true }, onManage = { openFolderId = null; folderManager = true }, editMode = editHome, onReorder = { folders = it })
                                }
                                AppGridPage(vm.repo, slice, onMenu = { menu = it }, modifier = Modifier.weight(1f), editMode = editHome)
                            }
                        }"""
new_pager = """                        if (page < widgetPageCount) {
                            WidgetsPage(widgets, widgetPageGroups[page], onAdd = { picker = true }, editMode = editHome)
                        } else {
                            val appPage = page - widgetPageCount
                            val slice = pinned.drop(appPage * per).take(per)
                            Column(Modifier.fillMaxSize()) {
                                if (appPage == 0 && LP.clockStyle != 3 && LP.clockPosition == 1) ClockHeader(tvConnected = false) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
                                if (appPage == 0 && folders.isNotEmpty()) {
                                    FolderShortcuts(vm.repo, apps, folders, onOpen = { openFolderId = it; folderManager = true }, onManage = { openFolderId = null; folderManager = true }, editMode = editHome, onReorder = { folders = it })
                                }
                                AppGridPage(vm.repo, slice, onMenu = { menu = it }, modifier = Modifier.weight(1f), editMode = editHome, rows = rowsPerPage)
                            }
                        }"""
if old_pager not in s:
    raise SystemExit("HorizontalPager page-content anchor not found")
s = s.replace(old_pager, new_pager, 1)
s = s.replace("PageDots(pager.currentPage, homePages + 1)", "PageDots(pager.currentPage, totalPages)", 1)

# App grid uses the fitted row count, not the configured maximum, so each
# page is a real screen-sized grid and overflow automatically becomes a page.
old_grid_sig = "private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier, editMode: Boolean = false, rows: Int = LP.rows) {"
new_grid_sig = "private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier, editMode: Boolean = false, rows: Int = LP.rows) {"
if old_grid_sig not in s:
    raise SystemExit("AppGridPage signature anchor not found")
s = s.replace(old_grid_sig, new_grid_sig, 1)
grid_start = s.index(new_grid_sig)
grid_end = s.index("@OptIn(ExperimentalFoundationApi::class)\n@Composable\nprivate fun Dock", grid_start)
grid_block = s[grid_start:grid_end]
grid_block = grid_block.replace("val visibleRows = ceil(items.size / LP.cols.toFloat()).toInt().coerceIn(1, LP.rows)", "val visibleRows = ceil(items.size / LP.cols.toFloat()).toInt().coerceIn(1, rows)", 1)
s = s[:grid_start] + grid_block + s[grid_end:]

# Each widget page receives only the widgets packed into that page. Keep the
# vertical scroll as a safety fallback for a single provider larger than the
# available display height, but normal placement is split horizontally.
old_widget_sig = "private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit, editMode: Boolean = false) {\n    val ids = LP.widgetIds.toList()"
new_widget_sig = "private fun WidgetsPage(widgets: WidgetController, ids: List<Int>, onAdd: () -> Unit, editMode: Boolean = false) {"
if old_widget_sig not in s:
    raise SystemExit("WidgetsPage signature anchor not found")
s = s.replace(old_widget_sig, new_widget_sig, 1)

home.write_text(s)
print("Added automatic screen-fit app pages and height-aware horizontal widget pages.")
