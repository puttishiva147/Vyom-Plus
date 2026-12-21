from pathlib import Path

root = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher")
home = root / "HomeScreen.kt"
core = root / "Core.kt"
h = home.read_text()
c = core.read_text()

old_grid = """                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 14.dp),
                ) {
                    items(folderApps, key = { it.pkg }) { app ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = { if (repo.launch(app.pkg)) onClose() else toast(ctx, "Cannot open ${app.label}") },
                                    onLongClick = { onMenu(app) },
                                )
                                .padding(horizontal = 7.dp, vertical = 11.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Vx.Panel.copy(alpha = .62f))
                                .border(1.dp, Vx.Edge.copy(alpha = .65f), RoundedCornerShape(20.dp)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Keep the original app artwork clear and add a subtle tile surface.
                            AppIcon(repo, app.pkg, 68.dp)
                            Spacer(Modifier.height(9.dp))
                            Mono(app.label, Vx.Ivory, 11, 0f, Modifier.fillMaxWidth(), maxLines = 2)
                        }
                    }
                }"""
new_grid = """                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 14.dp),
                ) {
                    items(folderApps, key = { it.pkg }) { app ->
                        val cardShape = RoundedCornerShape(20.dp)
                        Column(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 148.dp)
                                .clip(cardShape)
                                .background(Vx.Panel.copy(alpha = .62f))
                                .border(1.dp, Vx.Edge.copy(alpha = .65f), cardShape)
                                .combinedClickable(
                                    onClick = { if (repo.launch(app.pkg)) onClose() else toast(ctx, "Cannot open ${app.label}") },
                                    onLongClick = { onMenu(app) },
                                )
                                .padding(horizontal = 10.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            AppIcon(repo, app.pkg, 62.dp, original = true)
                            Spacer(Modifier.height(9.dp))
                            Text(
                                text = app.label,
                                modifier = Modifier.fillMaxWidth(),
                                color = Vx.Ivory,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }"""
if h.count(old_grid) != 1:
    raise SystemExit(f"Category app grid anchor mismatch: expected 1, found {h.count(old_grid)}")
h = h.replace(old_grid, new_grid, 1)

old_icon = """        if (!original && LP.iconThemeMode == 0 && dotPixels != null && sourceBitmap != null) {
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
        }"""
new_icon = """        if (original || LP.iconThemeMode == 1) {
            // Category cards can request the complete app artwork regardless of the
            // launcher-wide dot icon preference. Fit preserves the source aspect ratio.
            sourceBitmap?.let {
                Image(it, null, Modifier.fillMaxSize().padding(0.5.dp), contentScale = ContentScale.Fit)
            }
        } else if (LP.iconThemeMode == 0 && dotPixels != null && sourceBitmap != null) {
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
        }"""
if c.count(old_icon) != 1:
    raise SystemExit(f"AppIcon rendering anchor mismatch: expected 1, found {c.count(old_icon)}")
c = c.replace(old_icon, new_icon, 1)

home.write_text(h)
# Use explicit semantic category symbols instead of generated/random starter tiles.
h = h.replace("DottedCategoryMark(", "LibraryCategoryIcon(")
if "private fun LibraryCategoryIcon(" not in h:
    h += r"""
@Composable
private fun LibraryCategoryIcon(name: String, modifier: Modifier = Modifier) {
    val key = name.lowercase()
    val symbol = when {
        listOf("communication", "social", "message", "chat", "call").any { key.contains(it) } -> "💬"
        listOf("photo", "camera", "image", "art", "design").any { key.contains(it) } -> "📷"
        listOf("video", "movie", "entertainment", "music", "media").any { key.contains(it) } -> "▶"
        listOf("game", "gaming").any { key.contains(it) } -> "🎮"
        listOf("productivity", "work", "business", "office").any { key.contains(it) } -> "▤"
        listOf("education", "learn", "book", "study").any { key.contains(it) } -> "📚"
        listOf("finance", "bank", "payment", "shopping", "commerce").any { key.contains(it) } -> "₹"
        listOf("travel", "map", "navigation", "transport").any { key.contains(it) } -> "⌖"
        listOf("health", "fitness", "medical").any { key.contains(it) } -> "✚"
        listOf("system", "tools", "utility", "settings").any { key.contains(it) } -> "⚙"
        else -> "▦"
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(symbol, color = LocalAccent.current, fontSize = 22.sp)
    }
}
"""
home.write_text(h)
core.write_text(c)
print("Patched category grid: equal two-column sizing, stable card bounds, centered wrapping labels, original aspect-fit icons.")
