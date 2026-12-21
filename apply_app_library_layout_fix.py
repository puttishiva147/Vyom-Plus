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
once(column_anchor, "    ) {\n" + search_block + "        Row(\n            Modifier.fillMaxWidth().padding(bottom = 12.dp),", "move search above heading")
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
p.write_text(s)
