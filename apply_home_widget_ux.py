from pathlib import Path
import sys
root = Path(sys.argv[1]) / 'app/src/main/java/com/shiva/vyomplus'
home = root / 'launcher/HomeScreen.kt'
clock = root / 'launcher/Clock.kt'
lp = root / 'launcher/LP.kt'
theme = root / 'ui/Theme.kt'
s = home.read_text()

# Compact home grid: render occupied rows at a consistent touch-friendly height.
old = '''    Column(modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        if (items.isEmpty()) {'''
new = '''    Column(modifier.fillMaxSize().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (items.isEmpty()) {'''
assert old in s
s = s.replace(old, new, 1)
old = '''            for (r in 0 until LP.rows) {
                Row(Modifier.weight(1f).fillMaxWidth()) {'''
new = '''            val visibleRows = ceil(items.size / LP.cols.toFloat()).toInt().coerceIn(1, LP.rows)
            for (r in 0 until visibleRows) {
                Row(Modifier.fillMaxWidth().height(112.dp)) {'''
assert old in s
s = s.replace(old, new, 1)

# Responsive, capped widget sizes; measure the actual host width before telling
# Android's AppWidgetHostView what dimensions its provider must render for.
if 'import androidx.compose.ui.layout.onSizeChanged' not in s:
    s = s.replace('import androidx.compose.ui.layout.ContentScale', 'import androidx.compose.ui.layout.ContentScale\nimport androidx.compose.ui.layout.onSizeChanged', 1)
old = '''private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit, editMode: Boolean = false) {
    val ids = LP.widgetIds.toList()'''
new = '''private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit, editMode: Boolean = false) {
    val ids = LP.widgetIds.toList()
    fun moveWidget(id: Int, direction: Int) {
        val from = LP.widgetIds.indexOf(id)
        val to = (from + direction).coerceIn(0, LP.widgetIds.lastIndex)
        if (from >= 0 && to in LP.widgetIds.indices && from != to) {
            val moved = LP.widgetIds.removeAt(from)
            LP.widgetIds.add(to, moved)
            LP.saveLists()
        }
    }'''
assert old in s
s = s.replace(old, new, 1)
old = '''            ids.forEach { id ->
                var drag by remember(id) { mutableStateOf(Offset.Zero) }'''
new = '''            ids.forEachIndexed { index, id ->
                var drag by remember(id) { mutableStateOf(Offset.Zero) }'''
assert old in s
s = s.replace(old, new, 1)
old = '''                            HostedWidget(widgets, id, editable = editMode)
                            if (editMode) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Mono("SIZE", Vx.Dim, 9, 1f)
                                    listOf("S", "M", "L", "XL").forEachIndexed { index, label ->
                                        VxButton(if ((LP.widgetSizes[id] ?: 1) == index) "• $label" else label, Modifier.weight(1f)) { LP.setWidgetSize(id, index) }
                                    }
                                    VxButton("REMOVE") { widgets.host.deleteAppWidgetId(id); LP.removeWidget(id) }
                                }
                            }'''
new = '''                            HostedWidget(widgets, id)
                            if (editMode) WidgetEditControls(widgets, id, index, ids.size, ::moveWidget)'''
assert old in s
s = s.replace(old, new, 1)
start = s.index('private fun HostedWidget(')
end = s.index('private fun WidgetPicker', start)
new_block = '''private fun HostedWidget(widgets: WidgetController, id: Int) {
    val info = remember(id) { widgets.manager.getAppWidgetInfo(id) } ?: return
    val density = androidx.compose.ui.platform.LocalDensity.current
    val baseHeight = with(density) { info.minHeight.toDp() }.coerceAtLeast(88.dp)
    val sizeClass = LP.widgetSizes[id] ?: 1
    val h = when (sizeClass) {
        0 -> baseHeight.coerceIn(88.dp, 116.dp)
        1 -> baseHeight.coerceIn(120.dp, 150.dp)
        2 -> baseHeight.coerceIn(156.dp, 190.dp)
        else -> baseHeight.coerceIn(196.dp, 230.dp)
    }
    val widthFraction = when (sizeClass) { 0 -> .64f; 1 -> .82f; else -> 1f }
    var measuredWidthPx by remember(id) { mutableIntStateOf(0) }
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth(widthFraction).height(h).onSizeChanged { measuredWidthPx = it.width }
        .clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c -> widgets.host.createView(c, id, info) },
            update = { v ->
                val wd = if (measuredWidthPx > 0) with(density) { measuredWidthPx.toDp().value.toInt() } else info.minWidth.coerceAtLeast(120)
                val hd = h.value.toInt().coerceAtLeast(88)
                v.updateAppWidgetSize(null, wd, hd, wd, hd)
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun WidgetEditControls(widgets: WidgetController, id: Int, index: Int, total: Int, move: (Int, Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Mono("SIZE", Vx.Dim, 9, 1f)
            listOf("S", "M", "L", "XL").forEachIndexed { size, label ->
                VxButton(if ((LP.widgetSizes[id] ?: 1) == size) "• $label" else label, Modifier.weight(1f)) { LP.setWidgetSize(id, size) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            VxButton("MOVE UP", Modifier.weight(1f)) { if (index > 0) move(id, -1) }
            VxButton("MOVE DOWN", Modifier.weight(1f)) { if (index < total - 1) move(id, 1) }
            VxButton("REMOVE", Modifier.weight(1f)) { widgets.host.deleteAppWidgetId(id); LP.removeWidget(id) }
        }
    }
}
'''
s = s[:start] + new_block + '\n@Composable\n' + s[end:]
old = '''                ids.forEach { id -> HostedWidget(widgets, id, editable = true) }'''
new = '''                ids.forEachIndexed { index, id ->
                    HostedWidget(widgets, id)
                    WidgetEditControls(widgets, id, index, ids.size) { widgetId, direction ->
                        val from = LP.widgetIds.indexOf(widgetId)
                        val to = (from + direction).coerceIn(0, LP.widgetIds.lastIndex)
                        if (from >= 0 && to in LP.widgetIds.indices && from != to) {
                            val moved = LP.widgetIds.removeAt(from)
                            LP.widgetIds.add(to, moved)
                            LP.saveLists()
                        }
                    }
                }'''
assert old in s
s = s.replace(old, new, 1)
home.write_text(s)

c = clock.read_text()
for imp in ['import androidx.compose.foundation.background', 'import androidx.compose.foundation.border', 'import androidx.compose.ui.draw.clip']:
    if imp not in c:
        c = c.replace('import androidx.compose.foundation.Canvas', 'import androidx.compose.foundation.Canvas\n' + imp, 1)
old = '''        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Mono(date, Vx.Dim, 12, 2f)
            if (battery >= 0) Mono("BAT $battery%", if (battery <= 15) accent else Vx.Dim, 12, 1f)
            Spacer(Modifier.weight(1f))

        }'''
new = '''        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mono(date, Vx.Dim, 11, 1.5f, Modifier.weight(1f), maxLines = 1)
            if (battery >= 0) {
                Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .background(Vx.Panel).border(1.dp, Vx.Edge, androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Mono("$battery% BATTERY", if (battery <= 15) accent else Vx.Dim, 9, .5f, maxLines = 1)
                }
            }
        }'''
assert old in c
clock.write_text(c.replace(old, new, 1))

l = lp.read_text(); assert 'Color(0xFFFF4D2E)' in l
lp.write_text(l.replace('Color(0xFFFF4D2E)', 'Color(0xFFD27661)', 1))
t = theme.read_text(); assert 'val Ember = Color(0xFFFF4D2E)' in t
theme.write_text(t.replace('val Ember = Color(0xFFFF4D2E)', 'val Ember = Color(0xFFD27661)', 1))
print('Applied compact home grid, responsive widget sizing, clean widget edit controls, clock metadata chip and softer default accent.')
