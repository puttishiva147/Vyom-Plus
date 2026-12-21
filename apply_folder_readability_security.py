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
    var openLibraryFolderId by remember { mutableStateOf<String?>(null) }
    var pendingLockedFolder by remember { mutableStateOf<String?>(null) }
    var folderUnlockPin by remember { mutableStateOf("") }
    var folderUnlockError by remember { mutableStateOf("") }''')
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
    'var manageLibraryFolders by remember { mutableStateOf(false) }',
    'var manageLibraryFolders by remember { mutableStateOf(false) }',
    1,
)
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


# Required Compose imports for the AppLock hub and keypad.
imports = "import androidx.compose.foundation.lazy.LazyColumn\nimport androidx.compose.foundation.lazy.items\nimport androidx.compose.ui.text.style.TextAlign\n"
if "import androidx.compose.foundation.lazy.LazyColumn" not in s:
    lines = s.splitlines(True)
    package_index = next((i for i,line in enumerate(lines) if line.startswith("package ")), -1)
    if package_index >= 0:
        lines.insert(package_index + 1, imports)
        s = "".join(lines)
        p.write_text(s)

# Dedicated AppLock hub: authenticate once before managing folder locks,
# hidden apps, and normal app locks. Keep all three controls in one native screen.
h = p.read_text()
h = h.replace('''    var lockStudio by remember { mutableStateOf(false) }
    var hiddenScreen''','''    var lockStudio by remember { mutableStateOf(false) }
    var hiddenScreen''',1)
# Route the App Library lock button into the dedicated AppLock hub.
h = h.replace('''            if (lockStudio) LockScreenStudio(onClose = { lockStudio = false })''',
'''            if (lockStudio) AppLockHub(
                repo = vm.repo, apps = apps,
                onClose = { lockStudio = false },
            )''',1)
# AppLock screen is a single managed surface; its auth gate protects every category.
h += r"""

@Composable
private fun AppLockHub(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? androidx.fragment.app.FragmentActivity
    val initialFolders = FolderStore.all(ctx)
    val folders = remember { mutableStateListOf<VyomFolder>().apply { addAll(initialFolders) } }
    var section by remember { mutableStateOf("FOLDERS") }
    var authenticated by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var selectedPinLength by remember { mutableIntStateOf(4) }
    var error by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(VyomPinVault.configured(ctx)) }
    fun folderLocks(): MutableSet<String> {
        val prefs = ctx.getSharedPreferences("vyomplus_applock", android.content.Context.MODE_PRIVATE)
        return prefs.getStringSet("locked_folders", emptySet())?.toMutableSet() ?: mutableSetOf()
    }
    var lockedFolders by remember { mutableStateOf(folderLocks()) }
    fun authenticateFingerprint() {
        if (activity == null) { error = "Fingerprint unavailable. Use your PIN."; return }
        if (androidx.biometric.BiometricManager.from(ctx).canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG) != androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) {
            error = "Set up fingerprint in Android Settings, or use your PIN."; return
        }
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val prompt = androidx.biometric.BiometricPrompt(activity, executor, object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { authenticated = true; error = "" }
            override fun onAuthenticationError(code: Int, message: CharSequence) { error = message.toString() }
            override fun onAuthenticationFailed() { error = "Fingerprint not recognised." }
        })
        prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock AppLock").setSubtitle("Authenticate to manage app and folder security")
            .setNegativeButtonText("Use PIN")
            .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG).build())
    }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("APPLOCK", Vx.Ivory, 18, 2f); Mono("VYOM+ SECURITY MANAGER", Vx.Dim, 9, 1.2f) }
            VxButton("×") { onClose() }
        }
        Spacer(Modifier.height(18.dp))
        if (!authenticated) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(24.dp)).padding(18.dp)) {
                Mono("AUTHENTICATION REQUIRED", Vx.Ivory, 13, 1.2f)
                Spacer(Modifier.height(8.dp))
                Mono(if (configured) "Enter your security PIN to manage AppLock." else "Choose a 4, 5 or 6 digit PIN to activate AppLock.", Vx.Dim, 11)
                Spacer(Modifier.height(14.dp))
                if (!configured) PinLengthSelector(selectedPinLength) { selectedPinLength = it; pin = ""; error = "" }
                PinKeypad(
                    value = pin,
                    onValueChange = { pin = it; error = "" },
                    title = if (configured) "ENTER YOUR PIN" else "CREATE YOUR PIN",
                    subtitle = if (configured) "Enter your saved security PIN" else "Select 4, 5 or 6 digits above",
                    error = error,
                    maxDigits = if (configured) 8 else selectedPinLength,
                )
                Spacer(Modifier.height(10.dp))
                VxButton(if (configured) "UNLOCK APPLOCK" else "CREATE SECURITY PIN", Modifier.fillMaxWidth(), accent = true) {
                    if (configured) { if (VyomPinVault.verify(ctx, pin)) { authenticated = true; error = "" } else error = "Incorrect PIN." }
                    else if (pin.length != selectedPinLength) error = "Enter exactly $selectedPinLength digits to continue."
                    else if (VyomPinVault.set(ctx, pin)) { configured = true; pin = ""; error = "PIN created. Enter it to unlock AppLock." } else error = "Choose a 4, 5 or 6 digit PIN."
                }
                if (configured) { Spacer(Modifier.height(8.dp)); VxButton("USE FINGERPRINT", Modifier.fillMaxWidth()) { authenticateFingerprint() } }
                if (error.isNotBlank()) { Spacer(Modifier.height(10.dp)); Mono(error, Vx.Ivory, 10) }
            }
        } else {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("FOLDERS", "HIDE APPS", "APP LOCK").forEach { tab ->
                    VxButton(tab, Modifier.weight(1f), active = section == tab) { section = tab }
                }
            }
            Spacer(Modifier.height(12.dp))
            when (section) {
                "FOLDERS" -> {
                    Mono("APP LIBRARY FOLDER LOCKS", Vx.Dim, 10, 1f)
                    Spacer(Modifier.height(8.dp))
                    if (folders.isEmpty()) Mono("Create a custom folder in App Library first.", Vx.Dim, 11)
                    else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(folders, key = { it.id }) { folder ->
                            val locked = folder.id in lockedFolders
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(folder.icon, color = LocalAccent.current, fontSize = 21.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) { Mono(folder.name, Vx.Ivory, 12); Mono("${folder.packages.size} APPS", Vx.Dim, 9) }
                                VxButton(if (locked) "UNLOCK" else "LOCK") {
                                    val next = lockedFolders.toMutableSet()
                                    if (locked) next.remove(folder.id) else next.add(folder.id)
                                    lockedFolders = next
                                    ctx.getSharedPreferences("vyomplus_applock", android.content.Context.MODE_PRIVATE).edit().putStringSet("locked_folders", next).apply()
                                }
                            }
                        }
                    }
                }
                "HIDE APPS" -> {
                    Mono("HIDDEN APPLICATIONS", Vx.Dim, 10, 1f)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(apps.filter { it.pkg in LP.hidden }, key = { it.pkg }) { app ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(repo, app.pkg, 38.dp); Spacer(Modifier.width(10.dp))
                                Mono(app.label, Vx.Ivory, 11, 0f, Modifier.weight(1f))
                                VxButton("RESTORE") { LP.toggleHidden(app.pkg) }
                            }
                        }
                    }
                    VxButton("HIDE AN APP", Modifier.fillMaxWidth()) { section = "APP LOCK"; error = "Use an app's menu in App Library to hide it." }
                }
                else -> {
                    Mono("LOCK NORMAL APPLICATIONS", Vx.Dim, 10, 1f)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(apps.filter { it.pkg !in LP.hidden }, key = { it.pkg }) { app ->
                            val locked = app.pkg in LP.lockedApps
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(repo, app.pkg, 38.dp); Spacer(Modifier.width(10.dp))
                                Mono(app.label, Vx.Ivory, 11, 0f, Modifier.weight(1f))
                                VxButton(if (locked) "UNLOCK" else "LOCK") { LP.toggleAppLock(app.pkg) }
                            }
                        }
                    }
                }
            }
        }
    }
}
"""
p.write_text(h)


# Enforce folder locks when opening a custom App Library folder.
h = p.read_text()
h = h.replace(
    'var libraryFolders by remember { mutableStateOf(FolderStore.all(LocalContext.current)) }',
    'var libraryFolders by remember { mutableStateOf(FolderStore.all(LocalContext.current)) }'
)
h = h.replace(
    'onOpen = { openLibraryFolderId = it; manageLibraryFolders = true },',
    '''onOpen = { id ->
                        val locked = ctx.getSharedPreferences("vyomplus_applock", android.content.Context.MODE_PRIVATE)
                            .getStringSet("locked_folders", emptySet()).orEmpty().contains(id)
                        if (locked) { pendingLockedFolder = id; folderUnlockPin = ""; folderUnlockError = "" }
                        else { openLibraryFolderId = id; manageLibraryFolders = true }
                    },'''
)
anchor = '''    if (manageLibraryFolders) {
        FolderManagerDialog('''
dialog = '''    if (pendingLockedFolder != null) {
        AlertDialog(
            onDismissRequest = { pendingLockedFolder = null; folderUnlockPin = ""; folderUnlockError = "" },
            containerColor = Vx.Panel,
            title = { Text("Unlock folder", color = Vx.Ivory) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your AppLock security PIN to open this folder.", color = Vx.Dim)
                    PinKeypad(
                        value = folderUnlockPin,
                        onValueChange = { folderUnlockPin = it; folderUnlockError = "" },
                        title = "FOLDER PROTECTED",
                        subtitle = "Enter AppLock PIN to open",
                        error = folderUnlockError,
                        compact = true,
                    )
                }
            },
            confirmButton = { TextButton(onClick = {
                if (VyomPinVault.verify(ctx, folderUnlockPin)) { openLibraryFolderId = pendingLockedFolder; pendingLockedFolder = null; manageLibraryFolders = true; folderUnlockPin = "" }
                else folderUnlockError = "Incorrect PIN"
            }) { Text("UNLOCK", color = LocalAccent.current) } },
            dismissButton = { TextButton(onClick = { pendingLockedFolder = null; folderUnlockPin = "" }) { Text("CANCEL", color = Vx.Dim) } },
        )
    }
    if (manageLibraryFolders) {
        FolderManagerDialog('''
if anchor not in h: raise SystemExit("Folder manager dialog anchor missing")
h=h.replace(anchor,dialog,1)
p.write_text(h)


h += r"""
@Composable
private fun PinLengthSelector(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Mono("CHOOSE PIN LENGTH", Vx.Dim, 9, 1.1f)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 5, 6).forEach { digits ->
                VxButton("$digits DIGITS", Modifier.weight(1f), active = selected == digits) { onSelect(digits) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PinKeypad(
    value: String,
    onValueChange: (String) -> Unit,
    title: String,
    subtitle: String,
    error: String = "",
    compact: Boolean = false,
    maxDigits: Int = 6,
) {
    val keys = listOf("1","2","3","4","5","6","7","8","9","finger","0","back")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(if (compact) 20.dp else 26.dp))
            .background(Color(0xFF141416))
            .border(1.dp, Vx.Edge, RoundedCornerShape(if (compact) 20.dp else 26.dp))
            .padding(if (compact) 12.dp else 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("✦", color = LocalAccent.current, fontSize = if (compact) 20.sp else 26.sp)
        Spacer(Modifier.height(5.dp))
        Text(title, color = Vx.Ivory, fontSize = if (compact) 11.sp else 13.sp,
            fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Vx.Dim, fontSize = 10.sp)
        Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(maxDigits) { i ->
                Box(
                    Modifier.size(if (compact) 9.dp else 11.dp).clip(CircleShape)
                        .background(if (i < value.length) LocalAccent.current else Color(0xFF38383D))
                )
            }
        }
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = Color(0xFFFF8C82), fontSize = 10.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
        keys.chunked(3).forEach { rowKeys ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                rowKeys.forEach { key ->
                    val isAction = key == "finger" || key == "back"
                    Box(
                        Modifier.weight(1f).height(if (compact) 43.dp else 52.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (isAction) Color(0xFF202024) else Color(0xFF242428))
                            .border(1.dp, if (isAction) Vx.Edge else Color(0xFF303035), RoundedCornerShape(15.dp))
                            .clickable {
                                when (key) {
                                    "back" -> if (value.isNotEmpty()) onValueChange(value.dropLast(1))
                                    "finger" -> Unit
                                    else -> if (value.length < maxDigits) onValueChange(value + key)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            when (key) { "finger" -> "◎"; "back" -> "⌫"; else -> key },
                            color = if (isAction) LocalAccent.current else Vx.Ivory,
                            fontSize = if (key == "finger" || key == "back") 18.sp else if (compact) 17.sp else 20.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

"""
p.write_text(h)
# Final App Library corrections: keep custom folders live, move compact global search
# to the bottom, and make folder contents comfortably readable.
h = p.read_text()
h = h.replace(
    'var libraryFolders by remember { mutableStateOf(FolderStore.all(LocalContext.current)) }',
    'var libraryFolders by remember { mutableStateOf(emptyList<VyomFolder>()) }',
    1,
)
library_start = h.index('private fun LeftAppLibrary(')
library_head, library_tail = h[:library_start], h[library_start:]
library_tail = library_tail.replace(
    'val ctx = LocalContext.current',
    'val ctx = LocalContext.current\\n    LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }',
    1,
)
h = library_head + library_tail
h = h.replace(
    'var openLibraryFolderId by remember { mutableStateOf<String?>(null) }',
    'var openLibraryFolderId by remember { mutableStateOf<String?>(null) }\n    var libraryFolders by remember { mutableStateOf(FolderStore.all(LocalContext.current)) }',
    1,
)
h = h.replace('val userFolders = FolderStore.all(ctx)', 'val userFolders = libraryFolders', 1)
h = h.replace(
    'onClose = { manageLibraryFolders = false; openLibraryFolderId = null },',
    'onClose = { libraryFolders = FolderStore.all(ctx); manageLibraryFolders = false; openLibraryFolderId = null },',
    1,
)
# The first matching search field is the oversized top search. Remove it so it
# cannot consume the vertical space intended for categories and user folders.
import re
h, removed = re.subn(
    r'        Row\(\n            Modifier\.fillMaxWidth\(\)\.height\(54\.dp\).*?        Spacer\(Modifier\.height\(12\.dp\)\)\n',
    '',
    h,
    count=1,
    flags=re.S,
)
# Global results are shown from the root, not only after opening a category.
h = h.replace('if (selectedCategory == null) {\n            val userFolders = libraryFolders',
              'if (selectedCategory == null && query.isBlank()) {\n            val userFolders = libraryFolders', 1)
h = h.replace('if (selectedCategory == null) "\\u0024{visibleApps.size} APPLICATIONS" else "\\u0024{folderApps.size} APPLICATIONS"',
              'if (query.isNotBlank()) "\\u0024{folderApps.size} SEARCH RESULTS" else if (selectedCategory == null) "\\u0024{visibleApps.size} APPLICATIONS" else "\\u0024{folderApps.size} APPLICATIONS"', 1)
# New Folder belongs immediately beneath the custom-folder strip. Folder Lock
# is a separate security/settings control beside the bottom search field.
h = h.replace(
    'VxButton("+ NEW FOLDER") { openLibraryFolderId = null; manageLibraryFolders = true }',
    'VxButton("+ NEW FOLDER", accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }',
    1,
)
# Give folder app tiles more room and use native wrapping labels.
h = h.replace('columns = GridCells.Fixed(4), modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)',
              'columns = GridCells.Fixed(3), modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)', 1)
h = h.replace('AppIcon(repo, app.pkg, 52.dp)', 'AppIcon(repo, app.pkg, 66.dp)', 1)
h = h.replace('Text(app.label, color = Vx.Ivory, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp))',
              'Text(app.label, color = Vx.Ivory, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, lineHeight = 14.sp))', 1)
# Add bottom search and independent lock/settings button before folder dialogs.
bottom = '''
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF111113)).border(1.dp, Vx.Edge, RoundedCornerShape(22.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("⌕", Vx.Dim, 17)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isBlank()) Mono("Search all installed apps", Vx.Dim, 10)
                BasicTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    cursorBrush = SolidColor(Vx.Ember),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotBlank()) VxButton("×") { query = "" }
        }
        VxButton("⚙ LOCK") { onLockStudio() }
    }
'''
h = h.replace('    if (pendingLockedFolder != null) {', bottom + '    if (pendingLockedFolder != null) {', 1)
# Make the dotted category artwork calmer without changing the app-library entry button.
h = h.replace('val radius = minOf(w, h) * .035f', 'val radius = minOf(w, h) * .022f', 1)
h = h.replace('line(x1, y1, x2, y2, ember, count)', 'line(x1, y1, x2, y2, ember, (count * .62f).toInt().coerceAtLeast(2))')
p.write_text(h)

# Last-mile state and placement fixes, applied after all earlier transforms.
h = p.read_text()
library_start = h.index('private fun LeftAppLibrary(')
head, tail = h[:library_start], h[library_start:]
tail = tail.replace(
    'var libraryFolders by remember { mutableStateOf(FolderStore.all(LocalContext.current)) }',
    'var libraryFolders by remember { mutableStateOf(emptyList<VyomFolder>()) }',
    1,
)
tail = tail.replace(
    'val ctx = LocalContext.current',
    'val ctx = LocalContext.current\n    LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }',
    1,
)
# Put folder-lock settings beside New Folder, directly under custom folder shortcuts.
tail = tail.replace(
    'Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {\n                VxButton("+ NEW FOLDER", accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }\n            }',
    'Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {\n                VxButton("⚙ FOLDER LOCK") { onLockStudio() }\n                Spacer(Modifier.width(8.dp))\n                VxButton("+ NEW FOLDER", accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }\n            }',
    1,
)
# Keep the bottom search compact and uncluttered; security settings live beside New Folder.
tail = tail.replace('        VxButton("⚙ LOCK") { onLockStudio() }\n', '', 1)
h = head + tail
p.write_text(h)

# Always show the selected custom-folder icon, even when the folder contains apps.
o = org.read_text()
o = o.replace(
    'Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {',
    'Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {',
    1,
)
o = o.replace(
    'members.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { AppIcon(repo, it.pkg, 25.dp) } } }',
    'members.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { AppIcon(repo, it.pkg, 25.dp) } } }\n                        Text(folder.icon, Modifier.align(Alignment.BottomEnd).clip(CircleShape).background(Vx.Panel).padding(2.dp), color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp))',
    1,
)
org.write_text(o)

# Remove an escaped newline and duplicate effect introduced by earlier patch revisions.
h = p.read_text()
h = h.replace(
    'LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }\\\\n    LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }',
    'LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }',
    1,
)
h = h.replace(
    'LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }\\n    LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }',
    'LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }',
    1,
)
p.write_text(h)

# Keep the custom icon overlay Compose-safe inside the folder preview column.
o = org.read_text()
o = o.replace(
    'Text(folder.icon, Modifier.align(Alignment.BottomEnd).clip(CircleShape).background(Vx.Panel).padding(2.dp), color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp))',
    'Text(folder.icon, color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 12.sp))',
    1,
)
org.write_text(o)

# Functional fixes: home Add Apps picker, immediate folder sync, private Hidden Apps.
h = p.read_text()
h = h.replace('    var picker by remember { mutableStateOf(false) }','    var picker by remember { mutableStateOf(false) }\n    var addAppsScreen by remember { mutableStateOf(false) }',1)
h = h.replace('BackHandler(enabled = editHome || appLibrary || qs || settings || picker || menu != null || hiddenScreen || widgetManager || lockStudio)','BackHandler(enabled = editHome || appLibrary || qs || settings || picker || addAppsScreen || menu != null || hiddenScreen || widgetManager || lockStudio)',1)
h = h.replace('            picker -> picker = false', '            picker -> picker = false\n            addAppsScreen -> addAppsScreen = false', 1)
h = h.replace('onApps = { homeEditMenu = false; editHome = false; appLibrary = true },','onApps = { homeEditMenu = false; editHome = false; addAppsScreen = true },',1)
h = h.replace('            if (picker) WidgetPicker(widgets, onPick = { picker = false; onAddWidget(it) }, onClose = { picker = false })','            if (picker) WidgetPicker(widgets, onPick = { picker = false; onAddWidget(it) }, onClose = { picker = false })\n            if (addAppsScreen) AddAppsToHomeScreen(vm.repo, apps, onClose = { addAppsScreen = false })',1)
h = h.replace('            VxButton("HIDE APP", Modifier.fillMaxWidth()) { LP.toggleHidden(app.pkg); onClose() }','',1)
if 'private fun AddAppsToHomeScreen(' not in h:
    h += r"""
@Composable
private fun AddAppsToHomeScreen(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val visible = remember(apps, query, LP.hidden.toList()) {
        apps.filter { it.pkg !in LP.hidden && (query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true)) }.sortedBy { it.label.lowercase() }
    }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("ADD APPS", Vx.Ivory, 17, 2f); Mono("Choose apps to show on your home screen", Vx.Dim, 9) }
            VxButton("DONE") { onClose() }
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Search installed apps") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        Mono("\${LP.pins.size} APPS ON HOME", Vx.Dim, 9, 1f)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(visible, key = { it.pkg }) { app ->
                val added = app.pkg in LP.pins
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(repo, app.pkg, 42.dp); Spacer(Modifier.width(12.dp))
                    Mono(app.label, Vx.Ivory, 11, 0f, Modifier.weight(1f))
                    VxButton(if (added) "REMOVE" else "ADD", accent = !added) { LP.togglePin(app.pkg) }
                }
            }
        }
    }
}
"""
start = h.find('private fun HiddenAppsScreen(')
end = h.find('\n\n@Composable\nprivate fun LockScreenStudio', start)
if start >= 0 and end > start:
    h = h[:start] + r"""
@Composable
private fun HiddenAppsScreen(apps: List<AppInfo>, unlocked: Boolean, onUnlock: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? androidx.fragment.app.FragmentActivity
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(VyomPinVault.configured(ctx)) }
    fun fingerprint() {
        if (activity == null) { error = "Fingerprint unavailable. Use your PIN."; return }
        if (androidx.biometric.BiometricManager.from(ctx).canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG) != androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) { error = "Set up fingerprint in Android Settings, or use your PIN."; return }
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val prompt = androidx.biometric.BiometricPrompt(activity, executor, object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { onUnlock() }
            override fun onAuthenticationError(code: Int, message: CharSequence) { error = message.toString() }
            override fun onAuthenticationFailed() { error = "Fingerprint not recognised." }
        })
        prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Hidden Apps").setSubtitle("Authenticate to open your private app library").setNegativeButtonText("Use PIN").setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG).build())
    }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("HIDDEN APPS", Vx.Ivory, 17, 2f); Mono("PRIVATE APPLICATION LIBRARY", Vx.Dim, 9, 1f) }
            VxButton("CLOSE") { onClose() }
        }
        Spacer(Modifier.height(22.dp))
        if (!unlocked) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(26.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Mono("PRIVATE ACCESS", Vx.Ivory, 14, 1.5f)
                Spacer(Modifier.height(8.dp))
                Mono(if (configured) "Enter your security PIN to continue." else "Choose a 4, 5 or 6 digit PIN for Hidden Apps.", Vx.Dim, 11)
                Spacer(Modifier.height(14.dp))
                if (!configured) PinLengthSelector(selectedPinLength) { selectedPinLength = it; pin = ""; error = "" }
                PinKeypad(value = pin, onValueChange = { pin = it; error = "" }, title = if (configured) "ENTER YOUR PIN" else "CREATE YOUR PIN", subtitle = if (configured) "Enter your saved security PIN" else "Select 4, 5 or 6 digits above", error = error, maxDigits = if (configured) 8 else selectedPinLength)
                Spacer(Modifier.height(10.dp))
                VxButton(if (configured) "UNLOCK PRIVATE LIBRARY" else "CREATE SECURITY PIN", Modifier.fillMaxWidth(), accent = true) {
                    if (configured) { if (VyomPinVault.verify(ctx, pin)) onUnlock() else error = "Incorrect PIN." }
                    else if (pin.length != selectedPinLength) error = "Enter exactly $selectedPinLength digits to continue."
                    else if (VyomPinVault.set(ctx, pin)) { configured = true; pin = ""; error = "PIN saved. Enter it to unlock." }
                    else error = "Choose a 4, 5 or 6 digit PIN."
                }
                if (configured) { Spacer(Modifier.height(8.dp)); VxButton("USE FINGERPRINT", Modifier.fillMaxWidth()) { fingerprint() } }
                if (error.isNotBlank()) { Spacer(Modifier.height(8.dp)); Mono(error, Vx.Ivory, 10) }
            }
        } else {
            val hiddenApps = remember(apps, LP.hidden.toList()) { LP.hidden.mapNotNull { pkg -> apps.firstOrNull { it.pkg == pkg } }.sortedBy { it.label.lowercase() } }
            if (hiddenApps.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mono("NO PRIVATE APPS YET", Vx.Dim, 11, 1f) }
            else LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
                items(hiddenApps, key = { it.pkg }) { app ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).clickable {
                        val launch = ctx.packageManager.getLaunchIntentForPackage(app.pkg)
                        if (launch != null) ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else toast(ctx, "Cannot open \${app.label}")
                    }.padding(vertical = 12.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(AppRepoHolder.repo(ctx), app.pkg, 58.dp)
                        Spacer(Modifier.height(7.dp))
                        Text(app.label, color = Vx.Ivory, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            VxButton("LOCK PRIVATE LIBRARY", Modifier.fillMaxWidth()) { onClose() }
        }
    }
}
""" + h[end:]
p.write_text(h)

o = org.read_text()
o = o.replace('fun FolderManagerDialog(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, initialFolderId: String? = null)', 'fun FolderManagerDialog(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, initialFolderId: String? = null, onFoldersChanged: (List<VyomFolder>) -> Unit = {})', 1)
o = o.replace('FolderStore.create(ctx, newName.trim(), selectedApps.toList(), newIcon); folders = FolderStore.all(ctx); newName = ""; newIcon = "▦"; selectedApps = emptySet()', 'FolderStore.create(ctx, newName.trim(), selectedApps.toList(), newIcon); folders = FolderStore.all(ctx); onFoldersChanged(folders); newName = ""; newIcon = "▦"; selectedApps = emptySet()', 1)
o = o.replace('FolderStore.delete(ctx, f.id); folders = FolderStore.all(ctx)', 'FolderStore.delete(ctx, f.id); folders = FolderStore.all(ctx); onFoldersChanged(folders)', 1)
o = o.replace('FolderStore.reorderFolders(ctx, i, i - 1); folders = FolderStore.all(ctx)', 'FolderStore.reorderFolders(ctx, i, i - 1); folders = FolderStore.all(ctx); onFoldersChanged(folders)', 1)
o = o.replace('FolderStore.reorderFolders(ctx, i, i + 1); folders = FolderStore.all(ctx)', 'FolderStore.reorderFolders(ctx, i, i + 1); folders = FolderStore.all(ctx); onFoldersChanged(folders)', 1)
o = o.replace('FolderStore.rename(ctx, it, editName.trim()) }; folders = FolderStore.all(ctx); editing = null', 'FolderStore.rename(ctx, it, editName.trim()) }; folders = FolderStore.all(ctx); onFoldersChanged(folders); editing = null', 1)
o = o.replace('FolderStore.toggleApp(ctx, folder.id, app.pkg); folders = FolderStore.all(ctx)', 'FolderStore.toggleApp(ctx, folder.id, app.pkg); folders = FolderStore.all(ctx); onFoldersChanged(folders)', 1)
org.write_text(o)

h = p.read_text()
h = h.replace('onClose = { libraryFolders = FolderStore.all(ctx); manageLibraryFolders = false; openLibraryFolderId = null },\n            initialFolderId = openLibraryFolderId,', 'onClose = { libraryFolders = FolderStore.all(ctx); manageLibraryFolders = false; openLibraryFolderId = null },\n            initialFolderId = openLibraryFolderId,\n            onFoldersChanged = { libraryFolders = it },', 1)
h = h.replace('if (folderManager) FolderManagerDialog(vm.repo, apps, onClose = { folderManager = false; folders = FolderStore.all(ctx) }, initialFolderId = openFolderId)', 'if (folderManager) FolderManagerDialog(vm.repo, apps, onClose = { folderManager = false; folders = FolderStore.all(ctx) }, initialFolderId = openFolderId, onFoldersChanged = { folders = it })', 1)
p.write_text(h)

# Bind private library to the real repository instance.
h = p.read_text()
h = h.replace('if (hiddenScreen) HiddenAppsScreen(apps, unlocked = hiddenUnlocked,','if (hiddenScreen) HiddenAppsScreen(vm.repo, apps, unlocked = hiddenUnlocked,',1)
h = h.replace('private fun HiddenAppsScreen(apps: List<AppInfo>, unlocked: Boolean,','private fun HiddenAppsScreen(repo: AppRepo, apps: List<AppInfo>, unlocked: Boolean,',1)
h = h.replace('AppIcon(AppRepoHolder.repo(ctx), app.pkg, 58.dp)', 'AppIcon(repo, app.pkg, 58.dp)', 1)
h = h.replace(
    'val launch = ctx.packageManager.getLaunchIntentForPackage(app.pkg)\n                        if (launch != null) ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else toast(ctx, "Cannot open \${app.label}")',
    'if (!repo.launch(app.pkg)) toast(ctx, "Cannot open \${app.label}")',
    1,
)
p.write_text(h)

# AppLock is the management surface for hiding/unhiding apps.
h = p.read_text()
old = '''                "HIDE APPS" -> {
                    Mono("HIDDEN APPLICATIONS", Vx.Dim, 10, 1f)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(apps.filter { it.pkg in LP.hidden }, key = { it.pkg }) { app ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(repo, app.pkg, 38.dp); Spacer(Modifier.width(10.dp))
                                Mono(app.label, Vx.Ivory, 11, 0f, Modifier.weight(1f))
                                VxButton("RESTORE") { LP.toggleHidden(app.pkg) }
                            }
                        }
                    }
                    VxButton("HIDE AN APP", Modifier.fillMaxWidth()) { section = "APP LOCK"; error = "Use an app's menu in App Library to hide it." }
                }'''
new = '''                "HIDE APPS" -> {
                    Mono("HIDE OR UNHIDE INSTALLED APPS", Vx.Dim, 10, 1f)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(apps, key = { it.pkg }) { app ->
                            val hidden = app.pkg in LP.hidden
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Vx.Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(repo, app.pkg, 38.dp); Spacer(Modifier.width(10.dp))
                                Mono(app.label, Vx.Ivory, 11, 0f, Modifier.weight(1f))
                                VxButton(if (hidden) "UNHIDE" else "HIDE") { LP.toggleHidden(app.pkg) }
                            }
                        }
                    }
                }'''
if old not in h: raise SystemExit("AppLock HIDE APPS block not found")
h = h.replace(old,new,1)
p.write_text(h)

# Avoid duplicate @Composable annotation at the Hidden Apps replacement boundary.
h = p.read_text()
h = h.replace('@Composable\n@Composable\nprivate fun HiddenAppsScreen(', '@Composable\nprivate fun HiddenAppsScreen(', 1)
p.write_text(h)

# Normalize duplicated Hidden Apps annotation even when blank lines are present.
import re
h = p.read_text()
h = h.replace('@Composable\\n\\n@Composable\\nprivate fun HiddenAppsScreen(', '@Composable\\nprivate fun HiddenAppsScreen(', 1)
p.write_text(h)

# Keep exactly one Compose annotation on the Hidden Apps screen.
h = p.read_text()
lines = h.splitlines()
idx = next((i for i, line in enumerate(lines) if line.startswith("private fun HiddenAppsScreen(")), -1)
if idx >= 0:
    annotations = [i for i in range(max(0, idx - 6), idx) if lines[i].strip() == "@Composable"]
    while len(annotations) > 1:
        del lines[annotations[0]]
        idx -= 1
        annotations = [i for i in range(max(0, idx - 6), idx) if lines[i].strip() == "@Composable"]
p.write_text("\n".join(lines) + "\n")
