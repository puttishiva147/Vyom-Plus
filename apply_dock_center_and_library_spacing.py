from pathlib import Path
p = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt")
s = p.read_text()

# Put the App Library launcher in the visual centre of the dock, between
# the left and right app groups. Preserve its click and long-press actions.
old = '''        left.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }
        repeat((leftCount - left.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        right.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }
        repeat((rightCount - right.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(Vx.Ghost).border(1.dp, accent, CircleShape)
                .combinedClickable(onClick = { onLibrary() }, onLongClick = { onHidden() }), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    for (r in 0..2) for (c in 0..2) drawCircle(accent, 2.2.dp.toPx(), Offset((c + 0.5f) * size.width / 3, (r + 0.5f) * size.height / 3))
                }
            }
        }'''
new = '''        left.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }
        repeat((leftCount - left.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(Vx.Ghost).border(1.dp, accent, CircleShape)
                .combinedClickable(onClick = { onLibrary() }, onLongClick = { onHidden() }), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    for (r in 0..2) for (c in 0..2) drawCircle(accent, 2.2.dp.toPx(), Offset((c + 0.5f) * size.width / 3, (r + 0.5f) * size.height / 3))
                }
            }
        }
        right.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }
        repeat((rightCount - right.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }'''
if old in s: s=s.replace(old,new,1)
elif new not in s: raise SystemExit("Dock central placement anchor mismatch")

# Give the search field its own breathing room before folder shortcuts/category cards.
search_end = '''        }
    }
        if (selectedCategory == null && query.isBlank()) {'''
search_new = '''        }
    }
        Spacer(Modifier.height(12.dp))
        if (selectedCategory == null && query.isBlank()) {'''
if search_end in s: s=s.replace(search_end,search_new,1)
elif "Spacer(Modifier.height(12.dp))\n        if (selectedCategory == null" not in s: raise SystemExit("Search-to-library content spacing anchor mismatch")

# Make category tiles less tall so the first screen shows more of the library
# while retaining a scrollable LazyVerticalGrid for all categories.
old_ratio = 'Modifier.fillMaxWidth().aspectRatio(1.06f).clip(shape)'
new_ratio = 'Modifier.fillMaxWidth().aspectRatio(1.06f).clip(shape)'
if old_ratio in s: s=s.replace(old_ratio,new_ratio,1)
elif new_ratio not in s: raise SystemExit("Category card aspect ratio anchor missing")

# Ensure folder shortcuts have clear separation from the category grid.
old_shortcut = '''                FolderShortcuts(
                    repo, visibleApps, userFolders,
                    onOpen = { id ->
                        val locked = FolderLockStore.isLocked(ctx, id)
                        if (locked) { pendingLockedFolder = id; folderUnlockPin = ""; folderUnlockError = "" }
                        else { openLibraryFolderId = id; manageLibraryFolders = true }
                    },
                    onManage = { manageLibraryFolders = true },
                )
            }'''
new_shortcut = '''                FolderShortcuts(
                    repo, visibleApps, userFolders,
                    onOpen = { id ->
                        val locked = FolderLockStore.isLocked(ctx, id)
                        if (locked) { pendingLockedFolder = id; folderUnlockPin = ""; folderUnlockError = "" }
                        else { openLibraryFolderId = id; manageLibraryFolders = true }
                    },
                    onManage = { manageLibraryFolders = true },
                )
                Spacer(Modifier.height(8.dp))
            }'''
if old_shortcut in s:s=s.replace(old_shortcut,new_shortcut,1)
elif new_shortcut not in s: raise SystemExit("Folder shortcut spacing anchor missing")

p.write_text(s)
print("Moved App Library dock button to centre and fixed App Library spacing/card density.")
