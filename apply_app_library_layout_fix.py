from pathlib import Path

p = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt")
s = p.read_text()

def once(old, new, label):
    global s
    n = s.count(old)
    if n != 1:
        raise SystemExit(f"App Library layout patch: {label}: expected 1 anchor, found {n}")
    s = s.replace(old, new, 1)

once(
    ".statusBarsPadding().navigationBarsPadding()\n            .padding(horizontal = 18.dp, vertical = 12.dp),",
    ".statusBarsPadding().navigationBarsPadding().imePadding()\n            .padding(horizontal = 18.dp, vertical = 12.dp),",
    "safe-area and keyboard insets",
)

# The search field was rendered after the full-screen library Column. Move it
# inside the Column, before the independent title/count row.
search_start = s.index("    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {", s.index("private fun LeftAppLibrary("))
search_end = s.index("    if (pendingLockedFolder != null) {", search_start)
search_block = s[search_start:search_end]
s = s[:search_start] + s[search_end:]
column_anchor = "    ) {\n        Row(\n            Modifier.fillMaxWidth().padding(bottom = 12.dp),"
once(column_anchor, "    ) {\n        Row(\n            Modifier.fillMaxWidth().padding(bottom = 12.dp),", "keep App Library title first")
# Place the search field immediately after the title row, never above its heading.
import re
library_start = s.index("private fun LeftAppLibrary(")
title_match = re.search(r'        Row\(\s*Modifier\.fillMaxWidth\(\)\.padding\(bottom = 12\.dp\),', s[library_start:])
if not title_match:
    raise SystemExit("App Library title row anchor missing")
title_start = library_start + title_match.start()
title_end = s.index("        Spacer(Modifier.height(12.dp))", title_start)
spacer_end = title_end + len("        Spacer(Modifier.height(12.dp))")
s = s[:spacer_end] + "\n" + search_block + s[spacer_end:]
# Keep the required placeholder and make the label independent from the heading.
s = s.replace('"Search all installed apps"', '"Search all installed apps"')

# Remove the two folder actions from the top and attach them as a full-width
# footer item in the same scrollable two-column category grid.
controls = """            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                VxButton("⚙ FOLDER LOCK") { onLockStudio() }
                Spacer(Modifier.width(8.dp))
                VxButton("+ NEW FOLDER", accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }
            }
"""
once(controls, "", "remove top folder actions")
grid_anchor = """                    items(visibleGroups, key = { it.name }) { group ->
                        CategoryFolderCard(group, grouped[group.name].orEmpty().size) {
                            selectedCategory = group.name
                            query = ""
                        }
                    }
"""
footer = controls.replace("            Row(", "                    Row(").replace("\n                VxButton", "\n                        VxButton").replace("\n                Spacer", "\n                        Spacer").replace("\n            }", "\n                    }")
once(grid_anchor, grid_anchor + """                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp)
                                .clip(RoundedCornerShape(22.dp)).background(Color(0xFF111113))
                                .border(1.dp, Vx.Edge, RoundedCornerShape(22.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            VxButton("⚙ FOLDER LOCK", Modifier.fillMaxWidth()) { onLockStudio() }
                            VxButton("+ NEW FOLDER", Modifier.fillMaxWidth(), accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }
                        }
                    }
""", "append folder actions to grid")
# Relocate the existing 9-dot App Library launcher control to the far-right
# end of the dock, keeping its tap and long-press actions unchanged.
dock_button = """        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(Vx.Ghost).border(1.dp, accent, CircleShape)
                .combinedClickable(onClick = { onLibrary() }, onLongClick = { onHidden() }), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    for (r in 0..2) for (c in 0..2) drawCircle(accent, 2.2.dp.toPx(), Offset((c + 0.5f) * size.width / 3, (r + 0.5f) * size.height / 3))
                }
            }
        }
"""
once(dock_button, "", "remove central dock launcher control")
once(
    "        repeat((rightCount - right.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }\n",
    "        repeat((rightCount - right.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }\n" + dock_button,
    "append dock launcher at right edge",
)
p.write_text(s)
