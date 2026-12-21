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

# Hidden Apps shares the same 4/5/6-digit PIN creation policy as App Lock.
hidden_start = s.index("private fun HiddenAppsScreen(")
hidden_end = s.index("private fun LockScreenStudio(", hidden_start)
hidden = s[hidden_start:hidden_end]
pin_state = '    var pin by remember { mutableStateOf("") }'
if hidden.count(pin_state) != 1:
    raise SystemExit("Hidden Apps PIN state anchor mismatch")
hidden = hidden.replace(pin_state, pin_state + '\n    var selectedPinLength by remember { mutableIntStateOf(4) }', 1)
s = s[:hidden_start] + hidden + s[hidden_end:]

# Shared selector used by both Hidden Apps and App Lock PIN setup.
if "private fun PinLengthSelector(" not in s:
    marker = "@Composable\\nprivate fun AppLockHub("
    marker_at = s.index(marker)
    selector = """@Composable
private fun PinLengthSelector(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Mono("CHOOSE PIN LENGTH", Vx.Dim, 9, 1.1f)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 5, 6).forEach { digits ->
                VxButton("$digits DIGITS", Modifier.weight(1f), active = selected == digits) {
                    onSelect(digits)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

"""
    s = s[:marker_at] + selector + s[marker_at:]

p.write_text(s)
print("Folder Lock refreshes from the active App Library branch; Hidden Apps PIN setup state is repaired.")
