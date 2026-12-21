from pathlib import Path
import sys

root = Path(sys.argv[1])
p = root / "app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt"
s = p.read_text()

# Make app artwork substantially larger and give it enough room to render clearly.
s = s.replace(
    "columns = GridCells.Fixed(4),\n                    modifier = Modifier.weight(1f).fillMaxWidth(),\n                    verticalArrangement = Arrangement.spacedBy(15.dp),\n                    horizontalArrangement = Arrangement.spacedBy(5.dp),",
    "columns = GridCells.Fixed(3),\n                    modifier = Modifier.weight(1f).fillMaxWidth(),\n                    verticalArrangement = Arrangement.spacedBy(18.dp),\n                    horizontalArrangement = Arrangement.spacedBy(10.dp),"
)
s = s.replace(
    ".padding(horizontal = 3.dp, vertical = 7.dp),\n                            horizontalAlignment = Alignment.CenterHorizontally,\n                        ) {\n                            // Real installed app artwork is shown only after entering its category folder.\n                            AppIcon(repo, app.pkg, 50.dp, original = true)\n                            Spacer(Modifier.height(7.dp))\n                            Mono(app.label, Vx.Ivory, 9, 0f, Modifier.fillMaxWidth(), maxLines = 2)",
    ".padding(horizontal = 7.dp, vertical = 11.dp)\n                                .clip(RoundedCornerShape(20.dp))\n                                .background(Vx.Panel.copy(alpha = .62f))\n                                .border(1.dp, Vx.Edge.copy(alpha = .65f), RoundedCornerShape(20.dp)),\n                            horizontalAlignment = Alignment.CenterHorizontally,\n                        ) {\n                            // Keep the original app artwork clear and add a subtle tile surface.\n                            AppIcon(repo, app.pkg, 68.dp)\n                            Spacer(Modifier.height(9.dp))\n                            Mono(app.label, Vx.Ivory, 11, 0f, Modifier.fillMaxWidth(), maxLines = 2)"
)

# Give the Private Space unlock flow a centered, uncluttered surface with clear hierarchy.
s = s.replace(
    'Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(18.dp)) {\n        Row(verticalAlignment = Alignment.CenterVertically) { Mono("PRIVATE SPACE", Vx.Ivory, 15, 2f); Spacer(Modifier.weight(1f)); VxButton("CLOSE") { onClose() } }\n        Spacer(Modifier.height(16.dp))\n        if (!unlocked) {\n            Mono(if (configured) "Enter your PIN to continue." else "Create a 4–8 digit PIN for Private Space.", Vx.Dim, 12)\n            Spacer(Modifier.height(10.dp))',
    'Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {\n        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Mono("PRIVATE SPACE", Vx.Ivory, 15, 2f); Spacer(Modifier.weight(1f)); VxButton("CLOSE") { onClose() } }\n        Spacer(Modifier.height(28.dp))\n        if (!unlocked) {\n            Column(Modifier.fillMaxWidth().widthIn(max = 420.dp).clip(RoundedCornerShape(28.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(28.dp)).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {\n            Mono("PRIVATE SPACE", Vx.Ivory, 16, 1.8f)\n            Spacer(Modifier.height(10.dp))\n            Mono(if (configured) "Enter your PIN to continue." else "Create a 4–8 digit PIN for Private Space.", Vx.Dim, 12)\n            Spacer(Modifier.height(18.dp))'
)
s = s.replace(
    'if (error.isNotBlank()) { Spacer(Modifier.height(8.dp)); Mono(error, Vx.Ivory, 11) }\n        } else {',
    'if (error.isNotBlank()) { Spacer(Modifier.height(12.dp)); Mono(error, Vx.Ivory, 11) }\n            }\n        } else {'
)
p.write_text(s)


# App Library: make search global even while a category is open, expose user folders,
# and reduce oversized category artwork without changing the dock button.
s = s.replace(
    'grouped[selectedCategory.orEmpty()].orEmpty().filter { query.isBlank() ||\n            it.label.contains(query.trim(), true) || it.pkg.contains(query.trim(), true) }',
    '(if (query.isNotBlank()) visibleApps else grouped[selectedCategory.orEmpty()].orEmpty()).filter { query.isBlank() ||\n            it.label.contains(query.trim(), true) || it.pkg.contains(query.trim(), true) }'
)
s = s.replace('Modifier.size(76.dp).clip(RoundedCornerShape(22.dp))', 'Modifier.size(62.dp).clip(RoundedCornerShape(19.dp))')
s = s.replace('DottedCategoryMark(group.name, Modifier.size(49.dp))', 'DottedCategoryMark(group.name, Modifier.size(38.dp))')
s = s.replace('Spacer(Modifier.height(12.dp))\n            Mono(group.name', 'Spacer(Modifier.height(8.dp))\n            Mono(group.name')
s = s.replace('Mono(group.name, Vx.Ivory, 13, .1f', 'Mono(group.name, Vx.Ivory, 12, .1f')
s = s.replace('    var selectedCategory by remember { mutableStateOf<String?>(null) }',
'''    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var manageLibraryFolders by remember { mutableStateOf(false) }
    var openLibraryFolderId by remember { mutableStateOf<String?>(null) }''')
s = s.replace(
'''        if (selectedCategory == null) {
            if (visibleGroups.isEmpty()) {''',
'''        if (selectedCategory == null) {
            val userFolders = FolderStore.all(ctx)
            if (userFolders.isNotEmpty()) {
                FolderShortcuts(
                    repo, visibleApps, userFolders,
                    onOpen = { openLibraryFolderId = it; manageLibraryFolders = true },
                    onManage = { manageLibraryFolders = true },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                VxButton("+ NEW FOLDER") { openLibraryFolderId = null; manageLibraryFolders = true }
            }
            if (visibleGroups.isEmpty()) {''')
s = s.replace(
'''        } else {
            if (folderApps.isEmpty()) {''',
'''        } else {
            if (query.isNotBlank()) {
                Mono("SEARCH RESULTS · ALL APPS", Vx.Dim, 9, 1f)
                Spacer(Modifier.height(5.dp))
            }
            if (folderApps.isEmpty()) {''')
# Existing branch-aware folder manager supplies rename, delete, app membership and persistence.
s = s.replace(
'''    }
}

''',
'''    }
    if (manageLibraryFolders) {
        FolderManagerDialog(
            repo, visibleApps,
            onClose = { manageLibraryFolders = false; openLibraryFolderId = null },
            initialFolderId = openLibraryFolderId,
        )
    }
}

''', 1 if False else 0
)
# Insert dialog at the end of LeftAppLibrary only.
marker = '''            }
        }
    }
}
'''
pos = s.rfind(marker)
if pos < 0:
    raise SystemExit("LeftAppLibrary closing anchor not found")
s = s[:pos] + '''            }
        }
    }
    if (manageLibraryFolders) {
        FolderManagerDialog(
            repo, visibleApps,
            onClose = { manageLibraryFolders = false; openLibraryFolderId = null },
            initialFolderId = openLibraryFolderId,
        )
    }
}
''' + s[pos + len(marker):]
p.write_text(s)


# App Library custom-folder repair: persist built-in icon choices, refresh the
# library immediately after mutations, and allow folders to be reordered there.
org = p.parent / "Organizer.kt"
o = org.read_text()
o = o.replace(
    'data class VyomFolder(val id: String, val name: String, val packages: List<String>)',
    'data class VyomFolder(val id: String, val name: String, val packages: List<String>, val icon: String = "▦")'
)
o = o.replace(
    'VyomFolder(o.optString("id"), o.optString("name", "Folder"), (0 until apps.length()).map { apps.optString(it) })',
    'VyomFolder(o.optString("id"), o.optString("name", "Folder"), (0 until apps.length()).map { apps.optString(it) }, o.optString("icon", "▦"))'
)
o = o.replace(
    'arr.put(JSONObject().put("id", f.id).put("name", f.name).put("apps", apps))',
    'arr.put(JSONObject().put("id", f.id).put("name", f.name).put("apps", apps).put("icon", f.icon))'
)
o = o.replace(
    'fun create(ctx: Context, name: String, packages: List<String>) {',
    'fun create(ctx: Context, name: String, packages: List<String>, icon: String = "▦") {'
).replace(
    'current.add(VyomFolder(java.util.UUID.randomUUID().toString(), name.ifBlank { "New Folder" }, packages.distinct()))',
    'current.add(VyomFolder(java.util.UUID.randomUUID().toString(), name.ifBlank { "New Folder" }, packages.distinct(), icon))'
)
# Show chosen built-in icon on the App Library folder shortcut.
o = o.replace(
    'if (members.isEmpty()) Text("▦", color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 34.sp))',
    'if (members.isEmpty()) Text(folder.icon, color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 34.sp))'
)
# Add a built-in icon selector and include it in folder creation.
o = o.replace(
    'var newName by remember { mutableStateOf("") }',
    'var newName by remember { mutableStateOf("") }\n    var newIcon by remember { mutableStateOf("▦") }'
)
o = o.replace(
    'androidx.compose.material3.OutlinedTextField(value = newName, onValueChange = { newName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("New folder name") }, singleLine = true)',
    '''androidx.compose.material3.OutlinedTextField(value = newName, onValueChange = { newName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("New folder name") }, singleLine = true)
                Text("CHOOSE FOLDER ICON", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, letterSpacing = 1.sp))
                val folderIcons = listOf("▦", "▤", "▣", "◈", "✦", "★", "♥", "●", "◆", "◉", "♫", "☼")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    folderIcons.forEach { symbol ->
                        Box(Modifier.size(39.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (newIcon == symbol) LocalAccent.current.copy(alpha = .22f) else Color(0xFF202024))
                            .border(1.dp, if (newIcon == symbol) LocalAccent.current else Vx.Edge, RoundedCornerShape(12.dp))
                            .clickable { newIcon = symbol }, contentAlignment = Alignment.Center) {
                            Text(symbol, color = Vx.Ivory, style = androidx.compose.ui.text.TextStyle(fontSize = 20.sp))
                        }
                    }
                }'''
)
o = o.replace(
    'FolderStore.create(ctx, newName.trim(), selectedApps.toList()); folders = FolderStore.all(ctx); newName = ""; selectedApps = emptySet()',
    'FolderStore.create(ctx, newName.trim(), selectedApps.toList(), newIcon); folders = FolderStore.all(ctx); newName = ""; newIcon = "▦"; selectedApps = emptySet()'
)
# Existing-folder list: use the saved icon and provide direct move-up/down controls.
o = o.replace(
    'Column(Modifier.weight(1f).clickable { openFolder = f.id }) { Text(f.name, color = Vx.Ivory); Text("${f.packages.size} apps", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp)) }',
    '''Column(Modifier.weight(1f).clickable { openFolder = f.id }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(f.icon, color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 19.sp))
                                    Spacer(Modifier.width(8.dp)); Text(f.name, color = Vx.Ivory)
                                }
                                Text("${f.packages.size} apps", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp))
                            }
                            TextButton(onClick = { val i = folders.indexOfFirst { it.id == f.id }; if (i > 0) { FolderStore.reorderFolders(ctx, i, i - 1); folders = FolderStore.all(ctx) } }) { Text("↑", color = Vx.Ivory) }
                            TextButton(onClick = { val i = folders.indexOfFirst { it.id == f.id }; if (i >= 0 && i < folders.lastIndex) { FolderStore.reorderFolders(ctx, i, i + 1); folders = FolderStore.all(ctx) } }) { Text("↓", color = Vx.Ivory) }'''
)
org.write_text(o)

# Keep App Library folder shortcuts in Compose state and refresh after create/edit/delete.
h = p.read_text()
h = h.replace(
    'var openLibraryFolderId by remember { mutableStateOf<String?>(null) }',
    'var openLibraryFolderId by remember { mutableStateOf<String?>(null) }\n    var libraryFolders by remember { mutableStateOf(FolderStore.all(LocalContext.current)) }'
)
h = h.replace('val userFolders = FolderStore.all(ctx)\n            if (userFolders.isNotEmpty()) {\n                FolderShortcuts(\n                    repo, visibleApps, userFolders,',
              'if (libraryFolders.isNotEmpty()) {\n                FolderShortcuts(\n                    repo, visibleApps, libraryFolders,')
h = h.replace(
    'onClose = { manageLibraryFolders = false; openLibraryFolderId = null },',
    'onClose = { libraryFolders = FolderStore.all(ctx); manageLibraryFolders = false; openLibraryFolderId = null },'
)
p.write_text(h)


# App Library layout polish: compact search at the bottom; folder actions below
# the custom-folder strip; keep the installed-app tiles readable on narrow screens.
h = p.read_text()
search_block = '''        Row(
            Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF111113))
                .border(1.dp, Color(0xFF77777A), RoundedCornerShape(28.dp))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("⌕", Vx.Dim, 21)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (query.isBlank()) Mono(if (selectedCategory == null) "Search apps" else "Search in ${selectedCategory}", Vx.Dim, 13)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    cursorBrush = SolidColor(Vx.Ember),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotBlank()) VxButton("×") { query = "" }
        }
        Spacer(Modifier.height(12.dp))
'''
if search_block not in h:
    raise SystemExit("App Library search block anchor missing")
h = h.replace(search_block, "", 1)
# Put the two folder actions directly after custom folders, before category tiles.
old = '''            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                VxButton("+ NEW FOLDER") { openLibraryFolderId = null; manageLibraryFolders = true }
            }
'''
new = '''            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                VxButton("FOLDER LOCK ⚙") { onLockStudio() }
                Spacer(Modifier.width(8.dp))
                VxButton("+ NEW FOLDER", accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }
            }
            Spacer(Modifier.height(8.dp))
'''
if old not in h: raise SystemExit("New folder action row anchor missing")
h = h.replace(old, new, 1)
# Compact search field at the bottom of both the category and app-list views.
needle = '''        }
    }
    if (manageLibraryFolders) {
'''
bottom = '''        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF111113))
                .border(1.dp, Color(0xFF66666A), RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("⌕", Vx.Dim, 18)
            Spacer(Modifier.width(9.dp))
            Box(Modifier.weight(1f)) {
                if (query.isBlank()) Mono(if (selectedCategory == null) "Search apps" else "Search in ${selectedCategory}", Vx.Dim, 11)
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    cursorBrush = SolidColor(Vx.Ember),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotBlank()) VxButton("×") { query = "" }
        }
    }
    if (manageLibraryFolders) {
'''
if needle not in h: raise SystemExit("App Library bottom insertion anchor missing")
h = h.replace(needle, bottom, 1)
# Render app names with native Text wrapping/ellipsis instead of the custom Mono canvas,
# which clips long labels at the 3-column tile width.
h = h.replace(
    'Mono(app.label, Vx.Ivory, 11, 0f, Modifier.fillMaxWidth(), maxLines = 2)',
    'Text(app.label, modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp), color = Vx.Ivory, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 13.sp))'
)
# Keep app art and text inside the same rounded tile surface.
h = h.replace(
    '.padding(horizontal = 7.dp, vertical = 11.dp)\n                                .clip(RoundedCornerShape(20.dp))',
    '.clip(RoundedCornerShape(20.dp))\n                                .padding(horizontal = 5.dp, vertical = 10.dp)'
)
p.write_text(h)

# Make selected folder icon visible on its shortcut, not only in the manager.
o = org.read_text().replace(
    'if (members.isEmpty()) Text("▦", color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 34.sp))',
    'if (members.isEmpty()) Text(folder.icon, color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 34.sp))'
)
org.write_text(o)


# Search must always render matching installed apps, even from the library root.
# Only show category/folder browsing when the query is empty.
h = p.read_text()
h = h.replace('if (selectedCategory == null) {\n            if (libraryFolders.isNotEmpty()) {',
              'if (selectedCategory == null && query.isBlank()) {\n            if (libraryFolders.isNotEmpty()) {', 1)
h = h.replace('''            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                VxButton("FOLDER LOCK ⚙") { onLockStudio() }
                Spacer(Modifier.width(8.dp))
                VxButton("+ NEW FOLDER", accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }
            }''',
'''            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                VxButton("+ NEW FOLDER", accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }
            }''',1)
# Root-level search now enters the same app grid as category search.
h = h.replace('''            if (query.isNotBlank()) {
                Mono("SEARCH RESULTS · ALL APPS", Vx.Dim, 9, 1f)''',
'''            if (query.isNotBlank()) {
                Mono("SEARCH RESULTS · ALL INSTALLED APPS", Vx.Dim, 9, 1f)''',1)
# Show a result count in the header whenever a global search is active.
h = h.replace('''if (selectedCategory == null) "${visibleApps.size} APPLICATIONS" else "${folderApps.size} APPLICATIONS",''',
'''if (query.isNotBlank()) "${folderApps.size} SEARCH RESULTS" else if (selectedCategory == null) "${visibleApps.size} APPLICATIONS" else "${folderApps.size} APPLICATIONS",''',1)
# Dedicated folder-lock control at the bottom, separate from the search field.
old = '''        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF111113))
                .border(1.dp, Color(0xFF66666A), RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("⌕", Vx.Dim, 18)
            Spacer(Modifier.width(9.dp))
            Box(Modifier.weight(1f)) {
                if (query.isBlank()) Mono(if (selectedCategory == null) "Search apps" else "Search in ${selectedCategory}", Vx.Dim, 11)
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    cursorBrush = SolidColor(Vx.Ember),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotBlank()) VxButton("×") { query = "" }
        }'''
new = '''        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF111113))
                    .border(1.dp, Color(0xFF66666A), RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Mono("⌕", Vx.Dim, 18)
                Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isBlank()) Mono(if (selectedCategory == null) "Search all apps" else "Search all apps", Vx.Dim, 11)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        cursorBrush = SolidColor(Vx.Ember),
                        textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotBlank()) VxButton("×") { query = "" }
            }
            VxButton("🔒") { onLockStudio() }
        }'''
if old not in h: raise SystemExit("Bottom search row anchor missing")
h = h.replace(old,new,1)
p.write_text(h)
