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
    "onSettings: () -> Unit, onHidden: () -> Unit, onLockStudio: () -> Unit,\n)",
    "onSettings: () -> Unit, onHidden: () -> Unit, onLockStudio: () -> Unit, onManageFolders: () -> Unit,\n)",
    "folder manager callback",
)
once(
    "onLockStudio = { appLibrary = false; lockStudio = true },\n                    )",
    "onLockStudio = { appLibrary = false; lockStudio = true },\n                        onManageFolders = { openFolderId = null; folders = FolderStore.all(ctx); folderManager = true },\n                    )",
    "folder manager wiring",
)
once(
    ".statusBarsPadding().navigationBarsPadding()\n            .padding(horizontal = 18.dp, vertical = 12.dp),",
    ".statusBarsPadding().navigationBarsPadding().imePadding()\n            .padding(horizontal = 18.dp, vertical = 12.dp),",
    "system and keyboard insets",
)

fn = s.index("private fun LeftAppLibrary(")
header_start = s.index("        Row(\n            Modifier.fillMaxWidth().padding(bottom = 12.dp),", fn)
search_start = s.index("        Row(\n            Modifier.fillMaxWidth().height(54.dp)", header_start)
search_end = s.index("        Spacer(Modifier.height(12.dp))", search_start)
header = s[header_start:search_start]
search = s[search_start:search_end]
search = search.replace('"Search apps"', '"Search all installed apps"')
s = s[:header_start] + search + "        Spacer(Modifier.height(14.dp))\n" + header + s[search_end + len("        Spacer(Modifier.height(12.dp))\n"):]

once(
    "                items(visibleGroups, key = { it.name }) { group ->\n"
    "                    CategoryFolderCard(group, grouped[group.name].orEmpty().size) {\n"
    "                        selectedCategory = group.name\n"
    "                        query = \"\"\n"
    "                    }\n"
    "                }\n            }",
    "                items(visibleGroups, key = { it.name }) { group ->\n"
    "                    CategoryFolderCard(group, grouped[group.name].orEmpty().size) {\n"
    "                        selectedCategory = group.name\n"
    "                        query = \"\"\n"
    "                    }\n"
    "                }\n"
    "                item(span = { GridItemSpan(maxLineSpan) }) {\n"
    "                    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {\n"
    "                        VxButton(\"FOLDER LOCK\", Modifier.weight(1f)) { onSettings() }\n"
    "                        VxButton(\"+ NEW FOLDER\", Modifier.weight(1f), accent = true) { onManageFolders() }\n"
    "                    }\n"
    "                }\n            }",
    "bottom folder actions",
)
p.write_text(s)
