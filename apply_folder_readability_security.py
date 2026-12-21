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
