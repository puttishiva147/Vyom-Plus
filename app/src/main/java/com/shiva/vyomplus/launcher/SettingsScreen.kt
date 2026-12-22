package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ConnectActivity
import com.shiva.vyomplus.ui.*
import kotlin.math.roundToInt

/** Everything a settings page can ask the home screen to open. */
private class Actions(
    val pages: () -> Unit, val widgets: () -> Unit, val folders: () -> Unit, val hidden: () -> Unit,
    val appLock: () -> Unit, val folderLock: () -> Unit, val wallpaper: () -> Unit,
)

private enum class Page(val title: String, val summary: String, val keywords: String) {
    HOME("Home screen", "Grid, pages, spacing, transitions", "grid rows columns pages spacing lock layout indicator new apps transition folders widgets"),
    ICONS("Icons", "Icon packs, shape, style, size, labels", "icon pack shape size label dot monochrome themed font"),
    DOCK("Dock", "Style, size, transparency, apps", "dock style height radius transparency opacity slots library button labels"),
    THEME("Theme and wallpaper", "Colours, font, wallpaper", "theme dark light black accent colour color font wallpaper dim background"),
    CLOCK("Clock", "Style, colour, size, position", "clock time date battery analog stacked colour color alignment 24 hour"),
    GESTURES("Gestures and motion", "Swipes, double-tap, haptics", "gesture swipe up down double tap lock haptics vibration animation"),
    PRIVACY("Privacy and security", "App lock, folder lock, hidden apps", "privacy security pin lock hidden apps folder"),
    PROFILES("Profiles", "Three independent home screens", "profile branch work personal rename switch"),
    ACCESS("Permissions", "Default home, badges, navigation", "default home permission notification badges accessibility brightness"),
    BACKUP("Backup and restore", "Save or restore your setup", "backup restore export import file"),
}

@Composable
fun SettingsScreen(
    repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit,
    onPages: () -> Unit, onWidgets: () -> Unit, onFolders: () -> Unit, onHidden: () -> Unit,
    onAppLock: () -> Unit, onFolderLock: () -> Unit, onWallpaper: () -> Unit,
) {
    val ctx = LocalContext.current
    var page by remember { mutableStateOf<Page?>(null) }
    var query by remember { mutableStateOf("") }
    val actions = Actions(onPages, onWidgets, onFolders, onHidden, onAppLock, onFolderLock, onWallpaper)
    BackHandler(enabled = page != null) { page = null }

    Column(Modifier.fillMaxSize().background(Vx.Graphite).clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page != null) { VxButton("‹") { page = null }; Spacer(Modifier.width(12.dp)) }
            else { DotLogo(28); Spacer(Modifier.width(12.dp)) }
            Mono(page?.title ?: "Settings", Vx.Ivory, 18, 1f, Modifier.weight(1f))
            VxButton("Done") { onClose() }
        }
        key(page) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (page) {
                    null -> {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search settings") }, singleLine = true)
                        val q = query.trim()
                        val found = Page.values().filter { q.isEmpty() || "${it.title} ${it.summary} ${it.keywords}".contains(q, ignoreCase = true) }
                        if (found.isEmpty()) Mono("No matching settings.", Vx.Dim, 12)
                        found.forEach { entry -> Link(entry.title, entry.summary) { page = entry } }
                        Link("TV Connect", "Remote, keyboard and voice for your TV") { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
                    }
                    Page.HOME -> HomePage(actions)
                    Page.ICONS -> IconsPage(repo, apps)
                    Page.DOCK -> DockPage(repo)
                    Page.THEME -> ThemePage(actions)
                    Page.CLOCK -> ClockPage()
                    Page.GESTURES -> GesturePage()
                    Page.PRIVACY -> Card("Protection") {
                        Link("App lock", "${LP.lockedApps.size} apps need your PIN", actions.appLock)
                        Link("Folder lock", "Require your PIN to open folders", actions.folderLock)
                        Link("Hidden apps", "${LP.hidden.size} hidden", actions.hidden)
                        Note("These protect apps opened through Vyom+. Android still lets them be opened from Settings, notifications or another launcher.")
                    }
                    Page.PROFILES -> ProfilesPage()
                    Page.ACCESS -> AccessPage()
                    Page.BACKUP -> BackupPage(repo)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- building blocks

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    VxCard {
        Mono(title, LocalAccent.current, 11, 1.5f)
        content()
    }
}

@Composable
private fun Link(title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Vx.Panel).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Mono(title, Vx.Ivory, 14); Mono(summary, Vx.Dim, 10) }
        Mono("›", Vx.Dim, 18)
    }
}

@Composable
private fun Note(text: String) = Mono(text, Vx.Dim, 10)

@Composable
private fun Choice(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Mono(label, Vx.Ivory, 12)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, option -> VxButton(option, accent = i == selected) { onSelect(i) } }
    }
}

@Composable
private fun Range(label: String, key: String, value: Int, range: IntRange, unit: String = "") {
    Mono("$label  $value$unit", Vx.Ivory, 12)
    Slider(
        value.toFloat(), { LP.putInt(key, it.roundToInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(),
        colors = SliderDefaults.colors(thumbColor = LocalAccent.current, activeTrackColor = LocalAccent.current, inactiveTrackColor = Vx.Edge),
    )
}

@Composable
private fun Toggle(label: String, key: String, value: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Mono(label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
        Switch(value, { LP.putBool(key, it) }, colors = SwitchDefaults.colors(checkedTrackColor = LocalAccent.current))
    }
}

@Composable
private fun IconPreview(repo: AppRepo, apps: List<AppInfo>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        apps.take(4).forEach { AppIcon(repo, it.pkg, (52 * LP.iconScale / 100).dp) }
    }
}

// ---------------------------------------------------------------- pages

@Composable
private fun HomePage(actions: Actions) {
    Card("Grid") {
        Range("Columns", "cols", LP.cols, 3..8)
        Range("Rows", "rows", LP.rows, 3..9)
        Range("Spacing", "gridSpacing", LP.gridSpacing, 0..20, " dp")
        Note("Icons shrink to fit a dense grid, so they are never cut off. Widgets keep their place when they still fit.")
    }
    Card("Behaviour") {
        Toggle("Add new apps to home", "autoAddApps", LP.autoAddApps)
        Toggle("Lock layout", "lockLayout", LP.lockLayout)
        Choice("Page indicator", listOf("Dots", "Numbers", "Hidden"), LP.pageIndicator) { LP.putInt("pageIndicator", it) }
        Choice("Page transition", listOf("Slide", "Fade", "Instant home", "Cube", "Depth"), LP.transitionStyle) { LP.putInt("transitionStyle", it) }
    }
    Link("Pages", "Add, reorder, delete, choose the home page", actions.pages)
    Link("Widgets", "Add a widget to the home screen", actions.widgets)
    Link("Folders", "Create and organise folders", actions.folders)
    Card("App Library") {
        Range("Columns", "drawerCols", LP.drawerCols, 2..5)
        Choice("Sort apps", listOf("A to Z", "Z to A", "Package"), LP.drawerSort) { LP.putInt("drawerSort", it) }
    }
}

@Composable
private fun IconsPage(repo: AppRepo, apps: List<AppInfo>) {
    val packs = remember(repo.revision) { repo.iconPacks() }
    IconPreview(repo, apps)
    Card("Style") {
        Choice("Artwork", listOf("Dot matrix", "Original", "Monochrome"), LP.iconThemeMode) { LP.putInt("iconThemeMode", it) }
        if (LP.iconThemeMode == 0) Range("Dot density", "dotDensity", LP.dotDensity, 7..24)
        Choice("Shape", AppRepo.SHAPE_NAMES, LP.shape) { LP.putInt("shape", it) }
        Range("Size", "iconScale", LP.iconScale, 60..130, "%")
    }
    Card("Icon pack") {
        VxButton("None", Modifier.fillMaxWidth(), accent = LP.iconPack.isBlank()) { LP.putString("iconPack", "") }
        packs.forEach { pack -> VxButton(pack.label, Modifier.fillMaxWidth(), accent = LP.iconPack == pack.pkg) { LP.putString("iconPack", pack.pkg) } }
        if (packs.isEmpty()) Note("No icon packs installed. Packs made for Nova or ADW launchers appear here.")
        else Note("Apps the pack does not cover keep their own icon. Choose Original artwork to see the pack as designed.")
    }
    Card("Labels") {
        Toggle("Show app names", "labels", LP.labels)
        Range("Label size", "labelScale", LP.labelScale, 80..140, "%")
    }
}

@Composable
private fun DockPage(repo: AppRepo) {
    Card("Preview") {
        val shape = RoundedCornerShape(LP.dockRadius.dp)
        val alpha = LP.dockAlpha / 100f
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (LP.dockStyle == 2) 18.dp else 0.dp).height(LP.dockHeight.dp).clip(shape)
                .then(
                    when (LP.dockStyle) {
                        0 -> Modifier
                        3 -> Modifier.border(1.5.dp, LocalAccent.current.copy(alpha = alpha), shape)
                        else -> Modifier.background(Vx.Ghost.copy(alpha = alpha))
                    }
                ),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) { LP.dock.forEach { AppIcon(repo, it, minOf(50 * LP.dockIconScale / 100, LP.dockHeight - 12).dp) } }
    }
    Card("Appearance") {
        Choice("Style", listOf("Clear", "Panel", "Floating", "Outline"), LP.dockStyle) { LP.putInt("dockStyle", it) }
        Range("Transparency", "dockAlpha", LP.dockAlpha, 0..100, "% solid")
        Range("Corner radius", "dockRadius", LP.dockRadius, 0..40, " dp")
        Range("Height", "dockHeight", LP.dockHeight, 64..128, " dp")
        Range("Icon size", "dockIconScale", LP.dockIconScale, 60..130, "%")
        Toggle("App names", "dockLabels", LP.dockLabels)
    }
    Card("Layout") {
        Range("App slots", "dockSlots", LP.dockSlots, 3..7)
        Note("The number shown includes one slot for the library button, so ${LP.dockCapacity} apps fit.")
        Toggle("App Library button", "dockLibraryButton", LP.dockLibraryButton)
        Note("Drag apps between the home screen and the dock. With the button off, open the library with a swipe.")
    }
}

@Composable
private fun ThemePage(actions: Actions) {
    Card("Theme") {
        Choice("Mode", listOf("Graphite", "Black", "Light"), LP.themeMode) { LP.putInt("themeMode", it) }
        Mono("Accent · ${ACCENT_NAMES[LP.accent]}", Vx.Ivory, 12)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ACCENTS.forEachIndexed { i, c -> Swatch(c, i == LP.accent) { LP.putInt("accent", i) } }
        }
        Choice("Font", listOf("Mono", "Sans", "Serif"), LP.fontStyle) { LP.putInt("fontStyle", it) }
    }
    Card("Home wallpaper") {
        Choice("Source", listOf("Dots", "Solid", "System", "My image"), LP.wallpaper) {
            if (it == 3 && LP.customWallpaperUri.isBlank()) actions.wallpaper() else LP.putInt("wallpaper", it)
        }
        VxButton("Choose image", Modifier.fillMaxWidth()) { actions.wallpaper() }
        Range("Dim image", "wallpaperDim", LP.wallpaperDim, 0..80, "%")
    }
    LockWallpaperCard()
}

@Composable
private fun LockWallpaperCard() {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openInputStream(uri)?.use {
                android.app.WallpaperManager.getInstance(ctx).setStream(it, null, true, android.app.WallpaperManager.FLAG_LOCK)
            }
            toast(ctx, "Lock screen wallpaper set")
        } catch (e: Exception) { toast(ctx, "This phone did not allow the change") }
    }
    Card("Lock screen") {
        VxButton("Set lock screen wallpaper", Modifier.fillMaxWidth()) { picker.launch("image/*") }
        Note("Android does not let a launcher redesign the lock screen or its clock. Those are changed in your phone's own settings.")
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(color).border(if (selected) 3.dp else 1.dp, if (selected) Vx.Ivory else Vx.Edge, CircleShape).clickable(onClick = onClick))
}

@Composable
private fun ClockPage() {
    Card("Preview") { ClockHeader {} }
    Card("Design") {
        Choice("Style", CLOCK_STYLES, LP.clockStyle) { LP.putInt("clockStyle", it) }
        Range("Size", "clockScale", LP.clockScale, 60..160, "%")
        Mono("Colour", Vx.Ivory, 12)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (listOf(Vx.Ivory, LocalAccent.current) + CLOCK_COLORS).forEachIndexed { i, c -> Swatch(c, i == LP.clockColor) { LP.putInt("clockColor", i) } }
        }
    }
    Card("Layout") {
        Choice("Alignment", listOf("Left", "Centre", "Right"), LP.clockAlign) { LP.putInt("clockAlign", it) }
        Choice("Position", listOf("Above apps", "Below apps"), if (LP.clockPosition == 2) 1 else 0) { LP.putInt("clockPosition", it * 2) }
        Toggle("Date", "clockDate", LP.clockDate)
        Toggle("Battery", "clockBattery", LP.clockBattery)
        Toggle("24-hour time", "h24", LP.h24)
    }
}

@Composable
private fun GesturePage() {
    val actions = listOf("Nothing", "Notifications", "Quick panel", "App Library", "Settings", "Lock screen")
    Card("On the home screen") {
        Choice("Swipe up", actions, LP.gestureUp) { LP.putInt("gestureUp", it) }
        Choice("Swipe down", actions, LP.gestureDown) { LP.putInt("gestureDown", it) }
        Choice("Double-tap empty space", actions, LP.gestureDoubleTap) { LP.putInt("gestureDoubleTap", it) }
        Note("Lock screen needs Vyom+ Navigation (Permissions). Long-press empty space always opens the home menu, and swiping in from the left edge opens the App Library.")
    }
    Card("Feel") {
        Toggle("Haptics", "haptics", LP.haptics)
        Toggle("Animations", "anim", LP.anim)
    }
}

@Composable
private fun ProfilesPage() {
    val ctx = LocalContext.current
    var selected by remember { mutableIntStateOf(BranchProfiles.selected(ctx)) }
    var names by remember { mutableStateOf(BranchProfiles.names(ctx)) }
    Note("Each profile keeps its own pages, dock, folders, icons and appearance. A new profile starts with the current look and dock, and an empty home screen.")
    names.forEachIndexed { i, name ->
        Card(if (i == selected) "Active" else "Profile ${i + 1}") {
            var draft by remember(name) { mutableStateOf(name) }
            OutlinedTextField(draft, { draft = it.take(24) }, Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VxButton("Save name") { BranchProfiles.rename(ctx, i, draft); names = BranchProfiles.names(ctx) }
                if (i != selected) VxButton("Switch", accent = true) { BranchProfiles.switch(ctx, i); selected = i; HomeSignal.resume++ }
            }
        }
    }
}

@Composable
private fun AccessPage() {
    val ctx = LocalContext.current
    val resumed = HomeSignal.resume
    val navigation by VyomPlusA11y.enabled.collectAsState()
    @Composable
    fun status(title: String, on: Boolean, why: String, grant: () -> Unit) =
        Link(title, (if (on) "On · " else "Off · ") + why, grant)
    status("Default home app", remember(resumed) { isDefaultHome(ctx) }, "needed for app shortcuts") { requestDefaultHome(ctx) }
    status("Notification badges", remember(resumed) { notificationListenerOn(ctx) }, "counts only, text is never read") {
        open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    status("Vyom+ Navigation", navigation, "lock, recents, screenshot; does not read the screen") { open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    status("Brightness and rotation", remember(resumed) { Settings.System.canWrite(ctx) }, "used by the quick panel") {
        open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
}

@Composable
private fun BackupPage(repo: AppRepo) {
    val ctx = LocalContext.current
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<String?>(null) }

    fun restore(raw: String) {
        message = if (LauncherBackup.restore(ctx, raw)) { repo.refreshIcons(); HomeSignal.resume++; "Restored." } else "That file is not a Vyom+ backup."
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) message = try {
            ctx.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { it.write(LauncherBackup.create(ctx)) }
            "Backup saved."
        } catch (e: Exception) { "Could not write the backup." }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try {
            val raw = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            // A backup can change which apps are locked, so it must not be a way past the PIN.
            if (VyomPinVault.configured(ctx)) pending = raw else restore(raw)
        } catch (e: Exception) { message = "Could not read that file." }
    }
    Card("This phone") {
        VxButton("Export backup", Modifier.fillMaxWidth(), accent = true) { export.launch("vyomplus-backup.json") }
        VxButton("Restore from file", Modifier.fillMaxWidth()) { import.launch("*/*") }
        if (message.isNotBlank()) Mono(message, Vx.Ivory, 11)
        Note("Covers pages, dock, folders, profiles and settings. Your PIN is not included. Widgets need to be added again after moving to another phone.")
    }
    pending?.let { raw -> PinPrompt("Restore backup", onDismiss = { pending = null }) { pending = null; restore(raw) } }
}

// ---------------------------------------------------------------- backup format

object LauncherBackup {
    private val files = listOf(
        "vyomplus_launcher", "vyomplus_branches", "vyom_preferences", "vyomplus_workspace", "vyomplus_folder_lock",
    ) + (0..2).flatMap { listOf("vyomplus_folders_$it", "vyomplus_icons_$it") }

    fun create(ctx: Context): String {
        val root = org.json.JSONObject().put("format", "vyomplus-backup-v1")
        files.forEach { name ->
            val values = org.json.JSONObject()
            ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                val type = when (value) {
                    is String -> "string"; is Int -> "int"; is Long -> "long"; is Float -> "float"; is Boolean -> "boolean"; is Set<*> -> "strings"; else -> return@forEach
                }
                val stored: Any? = if (value is Set<*>) org.json.JSONArray(value.filterIsInstance<String>()) else value
                values.put(key, org.json.JSONObject().put("type", type).put("value", stored))
            }
            root.put(name, values)
        }
        return root.toString(2)
    }

    /** Only the known files are written. A file missing from an older backup is left as it is. */
    fun restore(ctx: Context, raw: String): Boolean = try {
        val root = org.json.JSONObject(raw)
        require(root.optString("format") == "vyomplus-backup-v1")
        files.forEach { name ->
            val values = root.optJSONObject(name) ?: return@forEach
            val edit = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            values.keys().forEach { key ->
                val item = values.getJSONObject(key)
                when (item.getString("type")) {
                    "string" -> edit.putString(key, item.getString("value"))
                    "int" -> edit.putInt(key, item.getInt("value"))
                    "long" -> edit.putLong(key, item.getLong("value"))
                    "float" -> edit.putFloat(key, item.getDouble("value").toFloat())
                    "boolean" -> edit.putBoolean(key, item.getBoolean("value"))
                    "strings" -> item.getJSONArray("value").let { a -> edit.putStringSet(key, (0 until a.length()).map { a.getString(it) }.toSet()) }
                }
            }
            edit.commit()
        }
        // A backup from before the grid has no layout; drop the current one so it is rebuilt from the backup.
        if (!root.has("vyomplus_workspace")) ctx.getSharedPreferences("vyomplus_workspace", Context.MODE_PRIVATE).edit().clear().commit()
        LP.init(ctx)
        WorkspaceStore.load(ctx)
        true
    } catch (_: Exception) { false }
}
