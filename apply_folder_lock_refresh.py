from pathlib import Path

p = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt")
s = p.read_text()

start = s.index("private fun AppLockHub(")
next_fn = s.find("\n@Composable\n", start + 1)
if next_fn < 0:
    raise SystemExit("AppLockHub end anchor missing")
section = s[start:next_fn]

def once(old, new, label):
    global section
    n = section.count(old)
    if n != 1:
        raise SystemExit(f"Folder Lock UI patch {label}: expected 1 anchor, found {n}")
    section = section.replace(old, new, 1)

once(
    '    var section by remember { mutableStateOf("FOLDERS") }',
    '    var section by remember { mutableStateOf("FOLDERS") }\n    var manageFolders by remember { mutableStateOf(false) }',
    "folder manager state",
)
once(
    '                    Mono("APP LIBRARY FOLDER LOCKS", Vx.Dim, 10, 1f)\n                    Spacer(Modifier.height(8.dp))',
    '''                    Mono("APP LIBRARY FOLDER LOCKS", Vx.Dim, 10, 1f)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VxButton("↻ REFRESH", Modifier.weight(1f)) {
                            folders.clear()
                            folders.addAll(FolderStore.all(ctx))
                        }
                        VxButton("+ MANAGE FOLDERS", Modifier.weight(1f), accent = true) {
                            manageFolders = true
                        }
                    }
                    Spacer(Modifier.height(8.dp))''',
    "refresh and manage controls",
)
# Attach the same native folder manager used by App Library. Its change callback
# keeps the security list in sync immediately after create, rename, move or delete.
closing = "\n}\n"
section = section.rstrip()
if not section.endswith("}"):
    raise SystemExit("AppLockHub closing brace missing")
section = section[:-1] + '''
    if (manageFolders) {
        FolderManagerDialog(
            repo = repo,
            apps = apps,
            onClose = {
                folders.clear()
                folders.addAll(FolderStore.all(ctx))
                manageFolders = false
            },
            onFoldersChanged = { updated ->
                folders.clear()
                folders.addAll(updated)
            },
        )
    }
}
'''
s = s[:start] + section + s[next_fn:]
p.write_text(s)
print("Folder Lock now refreshes live and can manage App Library folders without leaving security settings.")
