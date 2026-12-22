from pathlib import Path

root = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher")
path = root / "Organizer.kt"
s = path.read_text()

imp = "import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress"
if imp not in s:
    s = s.replace("import androidx.compose.foundation.gestures.detectDragGestures", "import androidx.compose.foundation.gestures.detectDragGestures\n" + imp, 1)

# Existing folder members can be dragged down to remove; the minus affordance
# remains available for accessibility and precise taps.
old_member = """                                    if (kotlin.math.abs(drag.x) > cellW * .65f || kotlin.math.abs(drag.y) > cellH * .65f) {
                                        val delta = (drag.x / cellW).toInt() + (drag.y / cellH).toInt() * 4
                                        FolderStore.reorder(ctx, folder.id, index, (index + delta).coerceIn(0, members.lastIndex))
                                        folders = FolderStore.all(ctx); drag = Offset.Zero
                                    }"""
new_member = """                                    if (drag.y > cellH * 1.15f) {
                                        FolderStore.toggleApp(ctx, folder.id, app.pkg)
                                        folders = FolderStore.all(ctx); onFoldersChanged(folders); drag = Offset.Zero
                                    } else if (kotlin.math.abs(drag.x) > cellW * .65f || kotlin.math.abs(drag.y) > cellH * .65f) {
                                        val delta = (drag.x / cellW).toInt() + (drag.y / cellH).toInt() * 4
                                        FolderStore.reorder(ctx, folder.id, index, (index + delta).coerceIn(0, members.lastIndex))
                                        folders = FolderStore.all(ctx); drag = Offset.Zero
                                    }"""
if old_member not in s:
    raise SystemExit("Folder member drag anchor not found")
s = s.replace(old_member, new_member, 1)

old_add_section = '''                Text("Tap to open · Hold to remove · Drag to rearrange", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp))
'''
new_add_section = '''                Text("Tap to open · Drag down to remove · Drag to rearrange", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp))
                var showAddApps by remember(folder.id) { mutableStateOf(false) }
                var addQuery by remember(folder.id) { mutableStateOf("") }
                TextButton(onClick = { showAddApps = !showAddApps; addQuery = "" }) {
                    Text(if (showAddApps) "CLOSE APP PICKER" else "ADD APPS TO THIS FOLDER", color = LocalAccent.current)
                }
                if (showAddApps) {
                    androidx.compose.material3.OutlinedTextField(
                        value = addQuery, onValueChange = { addQuery = it }, modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search apps to add") }, singleLine = true,
                    )
                    Text("Tap an app or drag it upward into this folder", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4), modifier = Modifier.heightIn(max = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        items(apps.filter { it.pkg !in LP.hidden && it.pkg !in folder.packages && (addQuery.isBlank() || it.label.contains(addQuery, true)) }, key = { it.pkg }) { app ->
                            var addDrag by remember(app.pkg) { mutableStateOf(Offset.Zero) }
                            Column(
                                Modifier.offset { androidx.compose.ui.unit.IntOffset(addDrag.x.toInt(), addDrag.y.toInt()) }
                                    .pointerInput(folder.id, app.pkg) {
                                        detectDragGesturesAfterLongPress(
                                            onDragEnd = {
                                                if (addDrag.y < -24f) {
                                                    FolderStore.toggleApp(ctx, folder.id, app.pkg)
                                                    folders = FolderStore.all(ctx); onFoldersChanged(folders)
                                                }
                                                addDrag = Offset.Zero
                                            },
                                            onDragCancel = { addDrag = Offset.Zero },
                                        ) { change, amount -> change.consume(); addDrag += amount }
                                    }
                                    .clickable {
                                        FolderStore.toggleApp(ctx, folder.id, app.pkg)
                                        folders = FolderStore.all(ctx); onFoldersChanged(folders)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIcon(repo, app.pkg, 36.dp)
                                Text(app.label, color = Vx.Ivory, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp))
                            }
                        }
                    }
                }
'''
if old_add_section not in s:
    raise SystemExit("Folder add-app section anchor not found")
s = s.replace(old_add_section, new_add_section, 1)

old_folder_row = '''                    items(folders, key = { it.id }) { f ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF202024)).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {'''
new_folder_row = '''                    items(folders, key = { it.id }) { f ->
                        var folderDrag by remember(f.id) { mutableStateOf(Offset.Zero) }
                        val folderIndex = folders.indexOfFirst { it.id == f.id }
                        Row(
                            Modifier.fillMaxWidth()
                                .offset { androidx.compose.ui.unit.IntOffset(folderDrag.x.toInt(), folderDrag.y.toInt()) }
                                .pointerInput(f.id, folders) {
                                    detectDragGesturesAfterLongPress(
                                        onDragEnd = {
                                            val direction = when {
                                                folderDrag.y > size.height * .4f -> 1
                                                folderDrag.y < -size.height * .4f -> -1
                                                else -> 0
                                            }
                                            val target = (folderIndex + direction).coerceIn(0, folders.lastIndex)
                                            if (folderIndex >= 0 && target != folderIndex) {
                                                FolderStore.reorderFolders(ctx, folderIndex, target)
                                                folders = FolderStore.all(ctx); onFoldersChanged(folders)
                                            }
                                            folderDrag = Offset.Zero
                                        },
                                        onDragCancel = { folderDrag = Offset.Zero },
                                    ) { change, amount -> change.consume(); folderDrag += amount }
                                }
                                .clip(RoundedCornerShape(14.dp)).background(Color(0xFF202024))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {'''
if old_folder_row not in s:
    raise SystemExit("Folder row drag anchor not found")
s = s.replace(old_folder_row, new_folder_row, 1)

path.write_text(s)
print("Added drag reorder for folders and drag/tap add-remove for folder apps.")
