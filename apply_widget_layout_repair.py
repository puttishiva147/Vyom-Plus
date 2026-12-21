from pathlib import Path

root = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher")
home = root / "HomeScreen.kt"
s = home.read_text()

old = """    val baseHeight = with(density) { info.minHeight.toDp() }.coerceAtLeast(96.dp)
    val sizeClass = LP.widgetSizes[id] ?: 1
    val h = when (sizeClass) { 0 -> baseHeight.coerceAtMost(120.dp); 1 -> baseHeight.coerceAtLeast(150.dp); 2 -> baseHeight.coerceAtLeast(230.dp); else -> baseHeight.coerceAtLeast(320.dp) }
    val widthFraction = when (sizeClass) { 0 -> .48f; 1 -> .72f; else -> 1f }
"""
new = """    // Keep hosted widgets close to the provider's requested height. The old
    // fixed 150/230/320dp minimums created large empty cards around compact
    // music, search and control widgets on phone-sized screens.
    val providerHeight = with(density) { info.minHeight.toDp() }
    val baseHeight = providerHeight.coerceIn(88.dp, 220.dp)
    val sizeClass = (LP.widgetSizes[id] ?: 0).coerceIn(0, 3)
    val h = when (sizeClass) {
        0 -> baseHeight
        1 -> baseHeight + 20.dp
        2 -> baseHeight + 44.dp
        else -> baseHeight + 72.dp
    }
    // Preserve enough width for providers' minimum layouts; only use modest
    // width steps so compact media controls do not become horizontally clipped.
    val widthFraction = when (sizeClass) { 0 -> .88f; 1 -> .94f; else -> 1f }
"""
if old not in s:
    raise SystemExit("HostedWidget sizing block not found; refusing partial patch")
s = s.replace(old, new, 1)

# The widget page is a separate home page. Prevent edit-mode drag gestures from
# accidentally paging away while a widget is being resized/reordered.
old_pager = "HorizontalPager(pager, Modifier.fillMaxSize()) { page ->"
new_pager = "HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !editHome) { page ->"
if old_pager not in s:
    raise SystemExit("Home pager anchor not found")
s = s.replace(old_pager, new_pager, 1)
home.write_text(s)

lp = root / "LP.kt"
s = lp.read_text()
old_load = 'widgetSizes.clear(); widgetIds.forEach { id -> widgetSizes[id] = sp.getInt("widgetSize_$id", 1).coerceIn(0, 3) }'
new_load = '''widgetSizes.clear()
        val widgetLayoutVersion = sp.getInt("widget_layout_version", 0)
        widgetIds.forEach { id ->
            val stored = sp.getInt("widgetSize_$id", 0).coerceIn(0, 3)
            // One-time repair: old L/XL widgets used oversized fixed heights.
            val repaired = if (widgetLayoutVersion < 2 && stored >= 2) 1 else stored
            widgetSizes[id] = repaired
            if (repaired != stored) sp.edit().putInt("widgetSize_$id", repaired).apply()
        }
        if (widgetLayoutVersion < 2) sp.edit().putInt("widget_layout_version", 2).apply()'''
if old_load not in s:
    raise SystemExit("LP widget-size load anchor not found")
s = s.replace(old_load, new_load, 1)
old_add = 'fun addWidget(id: Int) { widgetIds.add(id); widgetSizes[id] = 1; sp.edit().putInt("widgetSize_$id", 1).apply(); saveLists() }'
new_add = 'fun addWidget(id: Int) { widgetIds.add(id); widgetSizes[id] = 0; sp.edit().putInt("widgetSize_$id", 0).apply(); saveLists() }'
if old_add not in s:
    raise SystemExit("LP addWidget anchor not found")
s = s.replace(old_add, new_add, 1)
lp.write_text(s)
print("Applied responsive widget sizing, one-time oversized-widget repair, and edit-mode pager lock.")
