from pathlib import Path

p = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt")
s = p.read_text()
start = s.index("private fun FolderLockScreen(")
end = s.find("\n@Composable\n", start + 1)
if end < 0:
    raise SystemExit("FolderLockScreen end anchor missing")
section = s[start:end]

old = '    var folders by remember { mutableStateOf(FolderStore.all(ctx)) }'
new = old + '\n    LaunchedEffect(HomeSignal.tick) { folders = FolderStore.all(ctx) }'
if section.count(old) != 1:
    raise SystemExit("Folder Lock folder state anchor mismatch")
section = section.replace(old, new, 1)

old = '''        Mono("Protect folders independently. Locking a folder never locks the apps inside it, and unlocking a folder never changes App Lock.", Vx.Dim, 11)
        Spacer(Modifier.height(12.dp))'''
new = '''        Mono("Protect folders independently. Locking a folder never locks the apps inside it, and unlocking a folder never changes App Lock.", Vx.Dim, 11)
        Spacer(Modifier.height(10.dp))
        VxButton("↻ REFRESH FOLDERS", Modifier.fillMaxWidth()) {
            folders = FolderStore.all(ctx)
        }
        Spacer(Modifier.height(10.dp))'''
if section.count(old) != 1:
    raise SystemExit("Folder Lock refresh button anchor mismatch")
section = section.replace(old, new, 1)
s = s[:start] + section + s[end:]
p.write_text(s)
print("Folder Lock refreshes from the active App Library branch and provides a manual refresh action.")
