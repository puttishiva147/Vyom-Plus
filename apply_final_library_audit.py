from pathlib import Path

root = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher")
org, home = root / "Organizer.kt", root / "HomeScreen.kt"
s = org.read_text()
if "fun allAcrossBranches(ctx: Context)" not in s:
    old = '''object FolderStore {
    private fun prefs(ctx: Context) = "vyomplus_folders_${BranchProfiles.selected(ctx)}"
    private const val KEY = "items"
    fun all(ctx: Context): List<VyomFolder> {
        val raw = ctx.getSharedPreferences(prefs(ctx), Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val apps = o.optJSONArray("apps") ?: JSONArray()
                VyomFolder(o.optString("id"), o.optString("name", "Folder"), (0 until apps.length()).map { apps.optString(it) }, o.optString("icon", "▦"))
            }
        } catch (_: Exception) { emptyList() }
    }
'''
    new = '''object FolderStore {
    private fun prefs(branch: Int) = "vyomplus_folders_${branch.coerceIn(0, 2)}"
    private const val KEY = "items"
    fun all(ctx: Context): List<VyomFolder> = all(ctx, BranchProfiles.selected(ctx))
    fun all(ctx: Context, branch: Int): List<VyomFolder> {
        val raw = ctx.getSharedPreferences(prefs(branch), Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val apps = o.optJSONArray("apps") ?: JSONArray()
                val savedIcon = o.optString("icon", "◈")
                VyomFolder(o.optString("id"), o.optString("name", "Folder"), (0 until apps.length()).map { apps.optString(it) }, if (savedIcon == "▦") "◈" else savedIcon)
            }
        } catch (_: Exception) { emptyList() }
    }
    fun allAcrossBranches(ctx: Context): List<Pair<String, VyomFolder>> {
        val names = BranchProfiles.names(ctx)
        return (0..2).flatMap { branch -> all(ctx, branch).map { names[branch] to it } }
    }
'''
    if s.count(old) != 1: raise SystemExit(f"FolderStore anchor mismatch: {s.count(old)}")
    s = s.replace(old, new, 1)
s = s.replace('ctx.getSharedPreferences(prefs(ctx), Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()', 'ctx.getSharedPreferences(prefs(BranchProfiles.selected(ctx)), Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()')
s = s.replace('data class VyomFolder(val id: String, val name: String, val packages: List<String>, val icon: String = "▦")', 'data class VyomFolder(val id: String, val name: String, val packages: List<String>, val icon: String = "◈")')
s = s.replace('fun create(ctx: Context, name: String, packages: List<String>, icon: String = "▦")', 'fun create(ctx: Context, name: String, packages: List<String>, icon: String = "◈")')
s = s.replace('var newIcon by remember { mutableStateOf("▦") }', 'var newIcon by remember { mutableStateOf("◈") }')
old_icons = """                val folderIcons = listOf("▦", "▤", "▣", "◈", "✦", "★", "♥", "●", "◆", "◉", "♫", "☼")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    folderIcons.forEach { symbol ->
                        Box(Modifier.size(39.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (newIcon == symbol) LocalAccent.current.copy(alpha = .22f) else Color(0xFF202024))
                            .border(1.dp, if (newIcon == symbol) LocalAccent.current else Vx.Edge, RoundedCornerShape(12.dp))
                            .clickable { newIcon = symbol }, contentAlignment = Alignment.Center) {
                            Text(symbol, color = Vx.Ivory, style = androidx.compose.ui.text.TextStyle(fontSize = 20.sp))
                        }
                    }
                }"""
new_icons = """                val folderIcons = listOf(
                    "◉" to "COMMUNICATION", "♧" to "SOCIAL", "▤" to "WORK",
                    "▣" to "EDUCATION", "▶" to "VIDEO", "♫" to "MEDIA",
                    "⚒" to "TOOLS", "⌘" to "UTILITY", "◇" to "SECURITY",
                    "✧" to "GAMES", "⚙" to "SYSTEM", "◈" to "OTHER",
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    folderIcons.forEach { (symbol, label) ->
                        Column(
                            Modifier.width(66.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (newIcon == symbol) LocalAccent.current.copy(alpha = .16f) else Color(0xFF202024))
                                .border(1.dp, if (newIcon == symbol) LocalAccent.current else Vx.Edge, RoundedCornerShape(12.dp))
                                .clickable { newIcon = symbol }.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(symbol, color = if (newIcon == symbol) LocalAccent.current else Vx.Ivory, style = androidx.compose.ui.text.TextStyle(fontSize = 20.sp))
                            Text(label, color = Vx.Dim, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontSize = 7.sp, letterSpacing = .2.sp))
                        }
                    }
                }"""
if old_icons in s: s = s.replace(old_icons, new_icons, 1)
elif "COMMUNICATION" not in s: raise SystemExit("Folder icon chooser anchor missing")
s = s.replace('newName = ""; newIcon = "▦"; selectedApps = emptySet()', 'newName = ""; newIcon = "◈"; selectedApps = emptySet()')
org.write_text(s)

h = home.read_text()
old = 'LaunchedEffect(Unit) { libraryFolders = FolderStore.all(ctx) }'
new = 'LaunchedEffect(BranchProfiles.selected(ctx)) { libraryFolders = FolderStore.all(ctx) }'
if old in h: h = h.replace(old, new, 1)
elif new not in h: raise SystemExit("Library folder refresh anchor missing")
old = '            VxButton("⚙") { onSettings() }'
new = '''            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(Vx.Panel)
                    .border(1.dp, Vx.Edge, CircleShape)
                    .clickable { onSettings() },
                contentAlignment = Alignment.Center,
            ) {
                Text("⚙", color = Vx.Ivory, fontSize = 21.sp)
            }'''
if old in h: h = h.replace(old, new, 1)
elif "Modifier.size(44.dp).clip(CircleShape)" not in h: raise SystemExit("Settings gear anchor missing")
start = h.index("private fun FolderLockScreen(")
end = h.find("\n@Composable\n", start + 1)
if end < 0: raise SystemExit("FolderLockScreen end anchor missing")
section = h[start:end]
section = section.replace('var folders by remember { mutableStateOf(FolderStore.all(ctx)) }', 'var folders by remember { mutableStateOf(FolderStore.allAcrossBranches(ctx)) }')
section = section.replace('LaunchedEffect(HomeSignal.tick) { folders = FolderStore.all(ctx) }', 'LaunchedEffect(HomeSignal.tick) { folders = FolderStore.allAcrossBranches(ctx) }')
section = section.replace('folders = FolderStore.all(ctx)', 'folders = FolderStore.allAcrossBranches(ctx)')
old_list = '''            items(folders, key = { it.id }) { folder ->
                val locked = remember(lockRefresh, folder.id) { FolderLockStore.isLocked(ctx, folder.id) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).border(1.dp, Vx.Edge.copy(alpha = .6f), RoundedCornerShape(18.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(folder.icon, color = LocalAccent.current, fontSize = 23.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(folder.name, color = Vx.Ivory, style = TextStyle(fontSize = 13.sp)); Mono("${folder.packages.size} APPS · ${if (locked) "PIN REQUIRED" else "OPEN ACCESS"}", Vx.Dim, 9) }
                    VxButton(if (locked) "UNLOCK" else "LOCK") {
                        FolderLockStore.setLocked(ctx, folder.id, !locked)
                        lockRefresh++
                    }
                }
            }'''
new_list = '''            items(folders, key = { it.second.id }) { entry ->
                val branchName = entry.first
                val folder = entry.second
                val locked = remember(lockRefresh, folder.id) { FolderLockStore.isLocked(ctx, folder.id) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).border(1.dp, Vx.Edge.copy(alpha = .6f), RoundedCornerShape(18.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(folder.icon, color = LocalAccent.current, fontSize = 23.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(folder.name, color = Vx.Ivory, style = TextStyle(fontSize = 13.sp))
                        Mono("$branchName · ${folder.packages.size} APPS", Vx.Dim, 8)
                        Mono(if (locked) "PIN REQUIRED" else "OPEN ACCESS", Vx.Dim, 9)
                    }
                    VxButton(if (locked) "UNLOCK" else "LOCK") {
                        FolderLockStore.setLocked(ctx, folder.id, !locked)
                        lockRefresh++
                    }
                }
            }'''
if old_list in section: section = section.replace(old_list, new_list, 1)
elif "items(folders, key = { it.second.id })" not in section: raise SystemExit("FolderLock list anchor missing")
h = h[:start] + section + h[end:]
home.write_text(h)
print("Applied final App Library, Folder Lock, and category folder icon corrections.")
