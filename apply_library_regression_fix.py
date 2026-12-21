from pathlib import Path
p = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt")
s = p.read_text()
for imp in [
    "import androidx.compose.ui.graphics.drawscope.Stroke",
    "import androidx.compose.ui.graphics.StrokeCap",
    "import androidx.compose.ui.graphics.StrokeJoin",
]:
    if imp not in s:
        s = s.replace("import androidx.compose.ui.graphics.Color\\n", "import androidx.compose.ui.graphics.Color\\n" + imp + "\\n", 1)

# Restore the App Library's custom monochrome vector icon language.
start = s.index("@Composable\\nprivate fun LibraryCategoryIcon(")
end = s.index("@Composable\\nprivate fun CategoryFolderCard(", start)
vector = """@Composable
private fun LibraryCategoryIcon(category: String, modifier: Modifier = Modifier) {
    val ink = LocalAccent.current
    Canvas(modifier.size(38.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.1.dp.toPx()
        val round = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(ink, Offset(x1 * w, y1 * h), Offset(x2 * w, y2 * h), strokeWidth = stroke, cap = StrokeCap.Round)
        fun circle(x: Float, y: Float, r: Float) =
            drawCircle(ink, radius = r * w, center = Offset(x * w, y * h), style = round)
        fun rect(l: Float, t: Float, r: Float, b: Float) =
            drawRoundRect(ink, Offset(l * w, t * h), androidx.compose.ui.geometry.Size((r-l)*w, (b-t)*h), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = round)
        when (category.lowercase()) {
            "chat" -> { rect(.12f,.2f,.88f,.72f); line(.28f,.72f,.2f,.86f); line(.3f,.38f,.7f,.38f); line(.3f,.53f,.6f,.53f) }
            "people" -> { circle(.5f,.29f,.13f); circle(.22f,.43f,.09f); circle(.78f,.43f,.09f); line(.24f,.82f,.24f,.68f); line(.76f,.82f,.76f,.68f); drawArc(ink,180f,180f,false,Offset(.29f*w,.47f*h),androidx.compose.ui.geometry.Size(.42f*w,.42f*h),style=round) }
            "layers" -> { rect(.16f,.18f,.84f,.36f); rect(.16f,.43f,.84f,.61f); rect(.16f,.68f,.84f,.86f) }
            "education" -> { line(.08f,.32f,.5f,.13f); line(.5f,.13f,.92f,.32f); line(.08f,.32f,.5f,.52f); line(.5f,.52f,.92f,.32f); line(.18f,.39f,.18f,.72f); line(.82f,.39f,.82f,.72f); line(.18f,.72f,.5f,.86f); line(.5f,.86f,.82f,.72f) }
            "play" -> { line(.28f,.16f,.28f,.84f); line(.28f,.16f,.82f,.5f); line(.82f,.5f,.28f,.84f) }
            "media" -> { rect(.12f,.16f,.88f,.84f); circle(.34f,.36f,.07f); line(.2f,.72f,.43f,.5f); line(.43f,.5f,.58f,.65f); line(.58f,.65f,.72f,.48f); line(.72f,.48f,.82f,.6f) }
            "tools" -> { circle(.34f,.66f,.13f); line(.43f,.57f,.78f,.22f); line(.67f,.18f,.84f,.35f); line(.68f,.18f,.78f,.12f); line(.84f,.35f,.91f,.25f) }
            "utilities" -> { rect(.14f,.14f,.86f,.86f); line(.5f,.14f,.5f,.86f); line(.14f,.5f,.86f,.5f) }
            "security" -> { line(.5f,.1f,.84f,.24f); line(.84f,.24f,.8f,.59f); line(.8f,.59f,.5f,.88f); line(.5f,.88f,.2f,.59f); line(.2f,.59f,.16f,.24f); line(.16f,.24f,.5f,.1f); line(.34f,.49f,.46f,.61f); line(.46f,.61f,.68f,.38f) }
            "games" -> { rect(.1f,.28f,.9f,.74f); line(.3f,.39f,.3f,.61f); line(.19f,.5f,.41f,.5f); circle(.68f,.44f,.035f); circle(.78f,.59f,.035f) }
            "system" -> { circle(.5f,.5f,.22f); circle(.5f,.5f,.08f); for (a in 0..7) { val ang = a * Math.PI / 4; val x = kotlin.math.cos(ang).toFloat(); val y = kotlin.math.sin(ang).toFloat(); line(.5f+x*.28f,.5f+y*.28f,.5f+x*.43f,.5f+y*.43f) } }
            else -> { circle(.5f,.5f,.32f); circle(.5f,.5f,.13f); line(.5f,.05f,.5f,.2f); line(.5f,.8f,.5f,.95f); line(.05f,.5f,.2f,.5f); line(.8f,.5f,.95f,.5f) }
        }
    }
}
"""
s = s[:start] + vector + s[end:]

old = 'LaunchedEffect(BranchProfiles.selected(ctx)) { libraryFolders = FolderStore.all(ctx) }'
new = 'LaunchedEffect(appLibrary, HomeSignal.tick, BranchProfiles.selected(ctx)) { if (appLibrary) libraryFolders = FolderStore.all(ctx) }'
if old in s: s = s.replace(old, new, 1)
elif new not in s: raise SystemExit("App Library folder refresh effect anchor missing")

old = 'onClose = { folderManager = false; folders = FolderStore.all(ctx) }, initialFolderId = openFolderId, onFoldersChanged = { folders = it }'
new = 'onClose = { folderManager = false; folders = FolderStore.all(ctx); HomeSignal.tick++ }, initialFolderId = openFolderId, onFoldersChanged = { folders = it; HomeSignal.tick++ }'
if old in s: s = s.replace(old, new, 1)
elif 'HomeSignal.tick++ }, initialFolderId = openFolderId' not in s: raise SystemExit("Home folder manager refresh callback anchor missing")

# Keep the existing App Library folder list visible and refresh after every manager action.
old = 'onFoldersChanged = { libraryFolders = it },'
new = 'onFoldersChanged = { libraryFolders = it; HomeSignal.tick++ },'
if old in s: s = s.replace(old, new, 1)
elif 'onFoldersChanged = { libraryFolders = it; HomeSignal.tick++ }' not in s: raise SystemExit("App Library folder callback anchor missing")

p.write_text(s)
print("Restored native vector category icons and fixed stale App Library folder state.")
