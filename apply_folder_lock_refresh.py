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

# Apply a consistent four-digit PIN policy to AppLock and Hidden Apps.
s = s.replace('    var selectedPinLength by remember { mutableIntStateOf(4) }\\n', '')
s = s.replace('if (!configured) PinLengthSelector(selectedPinLength) { selectedPinLength = it; pin = ""; error = "" }', '')
s = s.replace('maxDigits = if (configured) 8 else selectedPinLength', 'maxDigits = 4')
s = s.replace('if (pin.length != selectedPinLength)', 'if (pin.length != 4)')
s = s.replace('Enter exactly $selectedPinLength digits to continue.', 'Enter exactly 4 digits to continue.')
s = s.replace('Choose a 4, 5 or 6 digit PIN', 'Choose a 4-digit PIN')
s = s.replace('4, 5 or 6 digit PIN', '4-digit PIN')
s = s.replace('Select 4, 5 or 6 digits above', 'Enter exactly four digits')


# Hidden Apps uses the same fixed four-digit PIN policy as App Lock.
hidden_start = s.index("private fun HiddenAppsScreen(")
hidden_end = s.index("private fun LockScreenStudio(", hidden_start)
hidden = s[hidden_start:hidden_end]
pin_state = '    var pin by remember { mutableStateOf("") }'
if hidden.count(pin_state) != 1:
    raise SystemExit("Hidden Apps PIN state anchor mismatch")
hidden = hidden.replace(pin_state, pin_state + '\n    // Fixed four-digit PIN; no variable-length selector.', 1)
s = s[:hidden_start] + hidden + s[hidden_end:]

p.write_text(s)
print("Folder Lock refreshes from the active App Library branch; Hidden Apps PIN setup state is repaired.")
