from pathlib import Path
import sys

p = Path(sys.argv[1]) / "app/src/main/java/com/shiva/vyomplus/launcher/Core.kt"
s = p.read_text()
if "import androidx.compose.ui.graphics.toPixelMap" not in s:
    anchor = "import androidx.compose.ui.graphics.Shape"
    if anchor not in s:
        raise SystemExit("Core.kt: graphics import anchor missing")
    s = s.replace(anchor, anchor + "\nimport androidx.compose.ui.graphics.toPixelMap", 1)

old = """    val iconShape = shapeOf(LP.shape)
    Box(Modifier.size(size).shadow(4.dp, iconShape, clip = false).clip(iconShape).background(Vx.Ghost), contentAlignment = Alignment.Center) {
        if (LP.iconThemeMode == 0) {
            // Launcher-only dot framing; never alters the installed app's icon resource.
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val minSide = minOf(this.size.width, this.size.height)
                val dot = minSide * .035f
                val pitch = minSide * .16f
                for (row in 0..2) for (col in 0..2) {
                    drawCircle(Vx.Ivory.copy(alpha = .22f), dot,
                        androidx.compose.ui.geometry.Offset(this.size.width * .13f + col * pitch, this.size.height * .13f + row * pitch))
                }
            }
            bmp?.let { Image(it, null, Modifier.fillMaxSize(.76f), contentScale = ContentScale.Fit) }
        } else {
            bmp?.let { Image(it, null, Modifier.fillMaxSize().padding(0.5.dp), contentScale = ContentScale.Fit) }
        }
    }"""
new = """    val iconShape = shapeOf(LP.shape)
    val sourceBitmap = bmp
    val dotPixels = remember(sourceBitmap) { sourceBitmap?.toPixelMap() }
    Box(Modifier.size(size).shadow(4.dp, iconShape, clip = false).clip(iconShape).background(Vx.Ghost), contentAlignment = Alignment.Center) {
        if (LP.iconThemeMode == 0 && dotPixels != null && sourceBitmap != null) {
            // Convert the original artwork to a recognizable dot matrix at launcher render time.
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val columns = 7
                val rows = 7
                val cellW = this.size.width / columns
                val cellH = this.size.height / rows
                for (row in 0 until rows) for (col in 0 until columns) {
                    val px = ((col + .5f) * sourceBitmap.width / columns).toInt().coerceIn(0, sourceBitmap.width - 1)
                    val py = ((row + .5f) * sourceBitmap.height / rows).toInt().coerceIn(0, sourceBitmap.height - 1)
                    val color = dotPixels[px, py]
                    if (color.alpha > .12f) {
                        drawCircle(color, minOf(cellW, cellH) * .43f,
                            androidx.compose.ui.geometry.Offset((col + .5f) * cellW, (row + .5f) * cellH))
                    }
                }
            }
        } else if (LP.iconThemeMode == 1) {
            sourceBitmap?.let { Image(it, null, Modifier.fillMaxSize().padding(0.5.dp), contentScale = ContentScale.Fit) }
        }
    }"""
if new not in s:
    n = s.count(old)
    if n != 1:
        raise SystemExit(f"Core.kt: expected one icon rendering block, found {n}")
    s = s.replace(old, new, 1)
p.write_text(s)
print("Applied VYOM dot-matrix launcher icon rendering.")
