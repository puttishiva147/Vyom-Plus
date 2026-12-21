from pathlib import Path
import sys

root = Path(sys.argv[1]) / "app/src/main/java/com/shiva/vyomplus/launcher"
home = root / "HomeScreen.kt"
s = home.read_text()

# Increase launcher/drawer app artwork without changing the user's configured scale.
s = s.replace("(54 * LP.iconScale / 100f).dp", "(62 * LP.iconScale / 100f).dp")

# Improve tiny app previews used by category/folder tiles.
s = s.replace("AppIcon(repo, it.pkg, 19.dp)", "AppIcon(repo, it.pkg, 23.dp)")
s = s.replace("AppIcon(repo, it.pkg, 17.dp)", "AppIcon(repo, it.pkg, 21.dp)")
s = s.replace("AppIcon(repo, app.pkg, 38.dp)", "AppIcon(repo, app.pkg, 46.dp)")
s = s.replace("AppIcon(repo, app.pkg, 44.dp)", "AppIcon(repo, app.pkg, 50.dp)")

# Replace springy/default page movement with short, deterministic easing.
s = s.replace(
    "enter = androidx.compose.animation.slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),",
    "enter = androidx.compose.animation.slideInHorizontally(\n                    initialOffsetX = { -it },\n                    animationSpec = androidx.compose.animation.core.tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing),\n                ) + fadeIn(animationSpec = androidx.compose.animation.core.tween(150)),"
)
s = s.replace(
    "exit = androidx.compose.animation.slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),",
    "exit = androidx.compose.animation.slideOutHorizontally(\n                    targetOffsetX = { -it },\n                    animationSpec = androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.FastOutLinearInEasing),\n                ) + fadeOut(animationSpec = androidx.compose.animation.core.tween(130)),"
)

# Prevent the same large transition from being re-created by recomposition.
if "FastOutSlowInEasing" not in s and "slideInHorizontally" in s:
    raise SystemExit("Motion timing update did not apply")

home.write_text(s)

# Make the official dot-matrix artwork denser while keeping the original app identity readable.
core = root / "Core.kt"
c = core.read_text()
c = c.replace("val columns = 9\n                val rows = 9", "val columns = 11\n                val rows = 11")
c = c.replace("minOf(cellW, cellH) * .37f", "minOf(cellW, cellH) * .39f")
core.write_text(c)

print("Applied larger app icons, clearer folder previews, denser VYOM dots, and tuned drawer motion.")
