from pathlib import Path
import sys

root = Path(sys.argv[1]) / "app/src/main/java/com/shiva/vyomplus/launcher"

def replace_once(name, old, new, label):
    p = root / name
    s = p.read_text()
    if new in s:
        return
    n = s.count(old)
    if n != 1:
        raise SystemExit(f"{name}: {label}: expected one anchor, found {n}")
    p.write_text(s.replace(old, new, 1))

replace_once("LP.kt",
'''    var rows by mutableIntStateOf(5); private set''',
'''    var rows by mutableIntStateOf(5); private set
    var gridSpacing by mutableIntStateOf(8); private set''',
"grid spacing state")
replace_once("LP.kt",
'''        cols = sp.getInt("cols", 4); rows = sp.getInt("rows", 5)''',
'''        cols = sp.getInt("cols", 4); rows = sp.getInt("rows", 5)
        gridSpacing = sp.getInt("gridSpacing", 8).coerceIn(0, 20)''',
"load grid spacing")
replace_once("LP.kt",
'''            "iconScale" -> iconScale = v; "clockStyle" -> clockStyle = v;''',
'''            "gridSpacing" -> gridSpacing = v.coerceIn(0, 20)
            "iconScale" -> iconScale = v; "clockStyle" -> clockStyle = v;''',
"set grid spacing")

replace_once("Organizer.kt",
'''            .putInt(k("cols"), LP.cols).putInt(k("rows"), LP.rows)''',
'''            .putInt(k("cols"), LP.cols).putInt(k("rows"), LP.rows).putInt(k("gridSpacing"), LP.gridSpacing)''',
"save profile grid spacing")
replace_once("Organizer.kt",
'''        LP.putInt("rows", p.getInt(k("rows"), LP.rows))''',
'''        LP.putInt("rows", p.getInt(k("rows"), LP.rows))
        LP.putInt("gridSpacing", p.getInt(k("gridSpacing"), LP.gridSpacing))''',
"load profile grid spacing")

replace_once("HomeScreen.kt",
'''                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {''',
'''                        Box(Modifier.weight(1f).fillMaxHeight().padding((LP.gridSpacing / 2f).dp), contentAlignment = Alignment.Center) {''',
"apply grid cell spacing")

replace_once("Panels.kt",
'''                Chips(listOf("4", "5", "6", "7"), LP.rows - 4) { LP.putInt("rows", it + 4) }''',
'''                Chips(listOf("4", "5", "6", "7"), LP.rows - 4) { LP.putInt("rows", it + 4) }
                SliderRow("GRID SPACING ${LP.gridSpacing}dp", LP.gridSpacing.toFloat(), 0f..20f) { LP.putInt("gridSpacing", it.toInt()) }''',
"grid spacing setting")

replace_once("Panels.kt",
'''if (settingsQuery.isBlank() || "home grid columns rows layout".contains(settingsQuery.trim(), ignoreCase = true)) Section("HOME GRID")''',
'''if (settingsQuery.isBlank() || "home grid columns rows layout spacing".contains(settingsQuery.trim(), ignoreCase = true)) Section("HOME GRID")''',
"search home grid spacing")
replace_once("Panels.kt",
'''"home grid columns rows layout", "clock time 24 hour"''',
'''"home grid columns rows layout spacing", "clock time 24 hour"''',
"search no-match spacing")

print("Added adjustable, branch-specific home grid spacing.")
