from pathlib import Path
import sys

root = Path(sys.argv[1]) / "app/src/main/java/com/shiva/vyomplus/launcher"

def replace_once(path, old, new, label):
    p = root / path
    s = p.read_text()
    if new in s:
        return
    n = s.count(old)
    if n != 1:
        raise SystemExit(f"{path}: {label}: expected one anchor, found {n}")
    p.write_text(s.replace(old, new, 1))

replace_once("HomeScreen.kt", """    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            LP.putString("customWallpaperUri", uri.toString()); LP.putInt("wallpaper", 3)
        } catch (_: Exception) { toast(ctx, "Unable to access this wallpaper.") }
    }""", """    var pendingWallpaperUri by remember { mutableStateOf<String?>(null) }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingWallpaperUri = uri.toString()
    }""", "home wallpaper preview state")

replace_once("HomeScreen.kt", """            if (homeEditMenu) HomeEditSheet(""", """            pendingWallpaperUri?.let { uri ->
                WallpaperPreviewDialog(uri,
                    onApply = {
                        try {
                            ctx.contentResolver.takePersistableUriPermission(android.net.Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            LP.putString("customWallpaperUri", uri); LP.putInt("wallpaper", 3)
                        } catch (_: Exception) { toast(ctx, "Unable to save this wallpaper.") }
                        pendingWallpaperUri = null
                    },
                    onCancel = { pendingWallpaperUri = null },
                )
            }
            if (homeEditMenu) HomeEditSheet(""", "home wallpaper preview dialog")

replace_once("HomeScreen.kt", """@Composable
private fun Wallpaper() {""", """@Composable
fun WallpaperPreviewDialog(uri: String, onApply: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(uri) {
        try { context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) } }
        catch (_: Exception) { null }
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Preview wallpaper") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Crop)
                else Text("Preview unavailable. You can still cancel or apply this image.")
                Text("This changes only the active Vyom+ profile.")
            }
        },
        confirmButton = { TextButton(onClick = onApply) { Text("APPLY") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("CANCEL") } },
    )
}

@Composable
private fun Wallpaper() {""", "wallpaper preview dialog component")

replace_once("Panels.kt", """    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            LP.putString("customWallpaperUri", uri.toString()); LP.putInt("wallpaper", 3)
        } catch (_: Exception) { toast(ctx, "Unable to access this wallpaper.") }
    }""", """    var pendingWallpaperUri by remember { mutableStateOf<String?>(null) }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingWallpaperUri = uri.toString()
    }""", "settings wallpaper preview state")

replace_once("Panels.kt", """            Spacer(Modifier.height(30.dp))
        }
    }
}""", """            Spacer(Modifier.height(30.dp))
        }
        pendingWallpaperUri?.let { uri ->
            WallpaperPreviewDialog(uri,
                onApply = {
                    try {
                        ctx.contentResolver.takePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        LP.putString("customWallpaperUri", uri); LP.putInt("wallpaper", 3)
                    } catch (_: Exception) { toast(ctx, "Unable to save this wallpaper.") }
                    pendingWallpaperUri = null
                },
                onCancel = { pendingWallpaperUri = null },
            )
        }
    }
}""", "settings wallpaper preview dialog")

print("Added wallpaper preview-before-apply flow.")
