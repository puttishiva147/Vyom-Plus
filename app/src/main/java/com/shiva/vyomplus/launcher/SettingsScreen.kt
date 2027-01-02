package com.shiva.vyomplus.launcher

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.shiva.vyomplus.ui.Motion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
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

/** Individual options, so searching finds what is inside a page and not only the page. */
private val SETTING_OPTIONS: List<Pair<String, Page>> by lazy {
    fun on(page: Page, vararg labels: String) = labels.map { it to page }
    on(Page.APPPREFS, "Add new apps to home", "Show clones in App Library") +
    on(Page.LIBRARY, "Search bar on home", "Folder tiles per row", "App Library columns", "Sort apps", "App Library icon size", "App Library background colour", "App Library transparency", "Open My Space from the empty spot") +
    on(Page.LIBFOLDERS, "New App Library folder", "Category order", "Restore removed apps") +
    on(Page.HOME, "Touch and hold delay", "Grid columns", "Grid rows", "Icon spacing", "Lock layout", "Page indicator", "Add, reorder or delete pages", "Home page") +
    on(Page.HOMEFOLDERS, "Folder design", "Folder shape", "Folder preview", "Folder background", "Manage home screen folders") +
    on(Page.DOCK, "Hold time for hidden apps", "Dock style", "Dock transparency", "Dock corner radius", "Dock height", "Dock icon size", "Dock app names", "Dock app slots", "App Library button") +
    on(Page.WIDGETS, "Add a widget", "Resize widget") +
    on(Page.THEME, "Status bar", "Theme presets", "Save current look", "Dark, black or light mode", "Accent colour", "Font", "Background colour", "Background gradient", "Card and panel colour", "Text colour", "Icon colour", "Clock colour", "Control centre colour", "Home wallpaper", "Choose wallpaper image", "Dim wallpaper") +
    on(Page.CLOCK, "Clock style", "Clock font", "Clock thickness", "Clock letter spacing", "Clock effect", "Clock background", "Move and resize clock", "Clock size", "Clock width", "Clock alignment", "Clock position", "Date", "Date style", "Battery on clock", "24-hour time", "Clock on every page") +
    on(Page.LOCK, "Vyom+ lock screen", "Notifications on lock screen", "Music player on lock screen", "Charging animation", "Fingerprint button", "Double-tap to sleep", "Swipe to unlock length", "Lock screen clock style", "Depth effect", "Lock screen wallpaper", "Lock screen shortcuts", "Lock screen text") +
    on(Page.KEYPAD, "Keypad style", "Key colour", "Keypad borders", "Letters under numbers", "Key press animation", "Keypad vibration") +
    on(Page.ICONS, "Icon artwork", "Dot density", "Icon shape", "Icon size", "Icon pack", "Show app names", "Label size", "Monochrome icon colour") +
    on(Page.EFFECTS, "Animations", "Motion personality", "Page transition", "Haptics vibration", "Corner radius", "Blur behind panels") +
    on(Page.DROP, "Vyom Drop", "Notch card", "Big card", "Waterdrop notch") +
    on(Page.ORBIT, "Vyom Orbit", "Edge sidebar", "Sections", "Apps in the sidebar", "Buttons in the sidebar") +
    on(Page.STREAM, "Notification panel", "Transparency", "Group by app", "Clear all") +
    on(Page.GESTURES, "Swipe up", "Swipe down", "Double tap", "Long press", "Two finger swipe", "Pinch", "Edge swipe", "Dock swipe", "Swipe sensitivity") +
    on(Page.PANEL, "Control centre tiles", "Tile columns", "Tile shape", "Media controls", "Brightness and volume sliders", "Battery details", "Control centre background", "Control centre transparency") +
    on(Page.PRIVACY, "App lock", "Folder lock", "Security PIN", "Hidden apps") +
    on(Page.TRANSPARENCY, "Privacy Policy", "Terms of Service", "Data Vyom+ uses", "Third party services", "Permissions explained", "Delete my data", "Security information", "Privacy support") +
    on(Page.PROFILES, "Rename profile", "Switch profile") +
    on(Page.ACCESS, "Default home app", "Notification badges", "Vyom+ Navigation", "Brightness permission", "Do not disturb permission") +
    on(Page.BACKUP, "Export backup", "Restore from file")
}

/** Everything a settings page can ask the home screen to open. */
private class Actions(
    val pages: () -> Unit, val widgets: () -> Unit, val folders: () -> Unit, val hidden: () -> Unit,
    val appLock: () -> Unit, val folderLock: () -> Unit, val wallpaper: () -> Unit, val editClock: () -> Unit,
)

/** Set to open Settings straight at one page. */
var settingsStart: String? = null

private enum class Page(val section: String, val title: String, val summary: String, val keywords: String) {
    CLONE("App management", "App cloning", "Run a second, separate copy of an app", "clone dual second account parallel"),
    CLONES("App management", "Cloned applications", "Open, manage and remove clones", "clone manage remove dual"),
    INSTALLED("App management", "Installed applications", "Info, hide and uninstall", "installed apps uninstall info"),
    APPPREFS("App management", "App preferences", "New apps and clones", "preferences new apps auto add clones"),
    LIBRARY("App Library", "Appearance and layout", "Columns, icon size, colour, search", "app library search bar columns sort transparency colour icon style layout"),
    LIBFOLDERS("App Library", "Categories and folders", "Organise, rename, recolour, restore", "app library folders categories organisation arrange removed restore"),
    HOME("Home screen", "Home layout", "Grid, pages, spacing", "grid rows columns pages spacing lock layout indicator organisation"),
    HOMEFOLDERS("Home screen", "Home folders and appearance", "Separate from App Library folders", "home folder create rename shape colour preview"),
    DOCK("Home screen", "Dock", "Style, size, transparency, apps", "dock style height radius transparency opacity slots library button labels"),
    WIDGETS("Home screen", "Widgets", "Add and resize widgets", "widget add resize"),
    THEME("Look", "Themes and colours", "Presets, any colour, fonts, wallpaper, saved looks", "theme preset dark light black accent colour color gradient custom palette font wallpaper dim background save"),
    CLOCK("Look", "Clock studio", "Style, font, effects, drag anywhere", "clock time date battery analog words futuristic ring stacked colour alignment position move resize free 24 hour"),
    LOCK("Look", "Lock screen studio", "Clocks, depth effect, wallpapers, shortcuts", "lock screen wallpaper clock depth iphone shortcut camera torch"),
    KEYPAD("Look", "PIN keypad", "Keypad style, colour and feel", "pin keypad password circle glass minimal buttons"),
    ICONS("Look", "Icons", "Packs, shapes, sizes, labels", "icon pack shape size label dot monochrome themed tint"),
    EFFECTS("Look", "Animations and effects", "Transitions, blur, corners, haptics", "animation transition effect blur corner radius haptics vibration"),
    DROP("Controls", "Vyom Drop", "The notch: cards, calls and music", "notch tide waterdrop drop popup banner card call"),
    ORBIT("Controls", "Vyom Orbit", "The edge wheel: sections, apps, size", "orbit sidebar orb assistive ball wheel edge"),
    VANI("Controls", "Vyom Vani", "Voice, live cursor, ways to call it, your data", "vani voice assistant cursor mic speak command activation"),
    STREAM("Controls", "Notification panel", "Look and contents", "notification panel stream transparency clear group"),
    GESTURES("Controls", "Gestures", "Swipes, taps, edges", "gesture swipe up down left right double tap long press pinch edge dock sensitivity"),
    PANEL("Controls", "Quick settings", "Control centre tiles and look", "control centre center panel tiles quick settings media brightness volume transparency"),
    PRIVACY("System", "Privacy and security", "App lock, folder lock, PIN", "privacy security pin lock folder"),
    TRANSPARENCY("System", "Privacy and Transparency", "Privacy policy, your data, permissions, delete data", "privacy policy terms data collection third party permissions delete clear security support transparency google"),
    PROFILES("System", "Profiles", "Three independent home screens", "profile branch work personal rename switch"),
    ACCESS("System", "Permissions", "Default home, badges, navigation", "default home permission notification badges accessibility brightness do not disturb"),
    ABOUT("Vyom+", "About Vyom+", "Created by Shiva", "about version creator shiva stg signature"),
    BACKUP("System", "Backup and restore", "Save or restore your setup", "backup restore export import file"),
}

@Composable
fun SettingsScreen(
    repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit,
    onPages: () -> Unit, onWidgets: () -> Unit, onFolders: () -> Unit, onHidden: () -> Unit,
    onAppLock: () -> Unit, onFolderLock: () -> Unit, onWallpaper: () -> Unit, onEditClock: () -> Unit,
) {
    val ctx = LocalContext.current
    var page by remember { mutableStateOf(settingsStart?.let { Page.valueOf(it) }.also { settingsStart = null }) }
    var query by remember { mutableStateOf("") }
    var sought by remember { mutableStateOf("") }
    LaunchedEffect(page) { if (page == null) sought = "" }
    val actions = Actions(onPages, onWidgets, onFolders, onHidden, onAppLock, onFolderLock, onWallpaper, onEditClock)
    BackHandler(enabled = page != null) { page = null }

    Column(Modifier.fillMaxSize().background(Vx.Graphite).clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page != null) { VxButton("‹") { page = null }; Spacer(Modifier.width(12.dp)) }
            else { DotLogo(28); Spacer(Modifier.width(12.dp)) }
            page?.let { PageIcon(it.icon, it.tint, 34.dp); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Mono(page?.title ?: "Customization Studio", Vx.Ivory, 17, .5f, maxLines = 1)
                page?.let { Mono("Settings › ${it.section}", it.tint, 10, maxLines = 1) }
            }
            if (LP.canUndo) { VxButton("↶") { LP.undo() }; Spacer(Modifier.width(6.dp)) }
            if (LP.canRedo) { VxButton("↷") { LP.redo() }; Spacer(Modifier.width(6.dp)) }
            VxButton("Done") { onClose() }
        }
        // A page slides in from the side it lives on: deeper from the right, back from the left.
        AnimatedContent(
            targetState = page, modifier = Modifier.weight(1f).fillMaxWidth(), label = "settings",
            transitionSpec = {
                val side = if (targetState == null) -1 else 1
                val slide = IntOffset.VisibilityThreshold
                (slideInHorizontally(Motion.page(slide)) { side * it / 3 } + fadeIn(Motion.page()) + scaleIn(Motion.page(), .96f)) togetherWith
                    (slideOutHorizontally(Motion.page(slide)) { -side * it / 4 } + fadeOut(Motion.leave()))
            },
        ) { shownPage ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (shownPage != null && sought.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(shownPage.tint.copy(alpha = .18f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VIcon("search", shownPage.tint, 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Mono("${shownPage.section} › ${shownPage.title} › $sought", Vx.Ivory, 11)
                }
                CompositionLocalProvider(LocalFind provides if (shownPage == page) sought else "") {
                when (shownPage) {
                    null -> {
                        SearchBar(query, { query = it }, "Search settings")
                        val q = query.trim()
                        val found = Page.values().filter { q.isEmpty() || "${it.title} ${it.summary} ${it.keywords}".contains(q, ignoreCase = true) }
                        val options = if (q.length < 2) emptyList() else SETTING_OPTIONS.filter { matchesQuery(it.first, q) }
                        val phone = q.isEmpty() || "phone system android settings".contains(q, ignoreCase = true)
                        if (phone) Link("Phone settings", "Open Android's own settings", "settings" to Color(0xFF8A8F98)) { open(ctx, Intent(android.provider.Settings.ACTION_SETTINGS)) }
                        if (found.isEmpty() && options.isEmpty() && !phone) Mono("No matching settings.", Vx.Dim, 12)
                        if (options.isNotEmpty()) {
                            Mono("Options", LocalAccent.current, 11, 1.5f, Modifier.padding(top = 8.dp))
                            options.forEach { (label, target) ->
                                Link(label, "${target.section} › ${target.title} › $label", target.row) { sought = label; page = target }
                            }
                        }
                        found.groupBy { it.section }.forEach { (section, entries) ->
                            Mono(section, entries.first().tint, 11, 1.5f, Modifier.padding(top = 8.dp))
                            entries.forEach { entry ->
                                // Says what is inside; while searching, the matching options come first.
                                val inside = SETTING_OPTIONS.filter { it.second == entry }.map { it.first }
                                    .sortedByDescending { q.isNotEmpty() && matchesQuery(it, q) }.take(3).joinToString(" · ")
                                Link(entry.title, if (q.isEmpty()) entry.summary else "$section › ${entry.title}\n$inside", entry.row) { sought = ""; page = entry }
                            }
                        }
                        Link("Vyom+ Keyboard", "Turn it on and set it up in Quick settings", "edit" to Color(0xFF6E9BFF)) { page = Page.PANEL }
                        Link("Notes and clipboard", "Quick notes and saved copied text", "work" to Color(0xFFD2A661)) { open(ctx, Intent(ctx, NotesActivity::class.java)) }
                        Link("My Space", "Your signature, private notes, photos and files", "security" to Color(0xFFD27661)) { open(ctx, Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java)) }
                        Link("TV Connect", "Remote, keyboard and voice for your TV", "tv" to Color(0xFF22C1D6)) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
                    }
                    Page.CLONE -> ClonePage(repo, apps)
                    Page.CLONES -> ClonedAppsPage(repo, apps)
                    Page.INSTALLED -> InstalledAppsPage(repo, apps)
                    Page.APPPREFS -> Card("Preferences") {
                        Toggle("Add new apps to home", "autoAddApps", LP.autoAddApps)
                        Toggle("Show clones in App Library", "clonesInLibrary", LP.clonesInLibrary)
                    }
                    Page.LIBFOLDERS -> LibraryOrganiser(repo, apps)
                    Page.HOME -> HomePage(actions)
                    Page.HOMEFOLDERS -> HomeFoldersPage(actions)
                    Page.KEYPAD -> KeypadPage()
                    Page.ICONS -> IconsPage(repo, apps)
                    Page.DOCK -> DockPage(repo)
                    Page.THEME -> ThemePage(actions)
                    Page.CLOCK -> ClockPage(actions)
                    Page.GESTURES -> GesturePage(repo, apps)
                    Page.DROP -> TideCard()
                    Page.ORBIT -> OrbCard()
                    Page.STREAM -> StreamPage()
                    Page.VANI -> VaniPage()
                    Page.LOCK -> LockStudio(repo, apps)
                    Page.PANEL -> PanelPage()
                    Page.WIDGETS -> Card("Widgets") {
                        VxButton("Add a widget", Modifier.fillMaxWidth(), accent = true) { actions.widgets() }
                        Note("On the home screen, long-press a widget to move, resize or remove it.")
                    }
                    Page.EFFECTS -> EffectsPage()
                    Page.LIBRARY -> LibraryPage()
                    Page.PRIVACY -> Card("Protection") {
                        Link("App lock", "${LP.lockedApps.size} apps need your PIN", onClick = actions.appLock)
                        Link("Folder lock", "Require your PIN to open folders", onClick = actions.folderLock)
                        // Hidden apps are deliberately not listed here; this only appears until a PIN exists.
                        if (!VyomPinVault.configured(ctx)) Link("Create security PIN", "Needed for locks and private apps", onClick = actions.hidden)
                        Note("These protect apps opened through Vyom+. Android still lets them be opened from Settings, notifications or another launcher.")
                    }.also { HiddenCard(repo, apps); SignatureCard() }
                    Page.TRANSPARENCY -> PrivacyCentre()
                    Page.PROFILES -> ProfilesPage()
                    Page.ACCESS -> AccessPage()
                    Page.BACKUP -> BackupPage(repo)
                    Page.ABOUT -> AboutPage()
                }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- building blocks

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    VxCard(Modifier.animateContentSize(Motion.page())) {
        Mono(title, LocalAccent.current, 11, 1.5f)
        content()
    }
}

/** Where apps are unhidden. The names are only shown after the PIN, and are locked again on leaving. */
@Composable
private fun HiddenCard(repo: AppRepo, apps: List<AppInfo>) {
    var open by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val entered = remember { HomeSignal.resume }
    LaunchedEffect(HomeSignal.resume) { if (HomeSignal.resume != entered) open = false }
    Card("Hidden apps") {
        if (!open) VxButton("Unlock to see and unhide", Modifier.fillMaxWidth(), accent = true) { asking = true }
        else {
            val hidden = LP.hidden.toList().map { pkg -> pkg to (apps.firstOrNull { it.pkg == pkg }?.label ?: pkg) }.sortedBy { it.second.lowercase() }
            if (hidden.isEmpty()) Note("No hidden apps.")
            hidden.forEach { (pkg, label) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(repo, pkg, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Mono(label, Vx.Ivory, 13, 0f, Modifier.weight(1f))
                    VxButton("Unhide") { LP.setHidden(pkg, false) }
                }
            }
            VxButton("Lock again", Modifier.fillMaxWidth()) { open = false }
        }
        Note("To open a hidden app, hold the App Library button in the dock and choose Hidden apps.")
    }
    if (asking) PinPrompt("Hidden apps", onDismiss = { asking = false }) { asking = false; open = true }
}

/** Set up, change or remove the signature password. Changing it always needs the PIN. */
@Composable
private fun SignatureCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(SignatureVault.configured(ctx)) }
    var asking by remember { mutableStateOf<String?>(null) }
    var drawing by remember { mutableStateOf(false) }
    Card("Signature password") {
        Note("Unlock Vyom+ locks by signing with your finger. Your PIN still works. A signature is easier to copy than a PIN, so do not let others watch.")
        if (drawing) SignatureSetup(onSaved = { drawing = false; on = true }, onCancel = { drawing = false })
        else {
            VxButton(if (on) "Change signature" else "Set up signature", Modifier.fillMaxWidth(), accent = true) {
                if (VyomPinVault.configured(ctx)) asking = "set" else toast(ctx, "Create a PIN first")
            }
            if (on) VxButton("Turn off signature", Modifier.fillMaxWidth()) { asking = "off" }
        }
        Note("It works on app, folder and My Space locks. On the lock screen it is offered only if you set a lock screen passcode there and the phone itself has no screen lock.")
    }
    asking?.let { what ->
        PinPrompt("Confirm your PIN", onDismiss = { asking = null }, allowSignature = false) {
            asking = null
            if (what == "set") drawing = true else { SignatureVault.remove(ctx); on = false }
        }
    }
}

@Composable
private fun Link(title: String, summary: String, icon: Pair<String, Color>? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Vx.Panel).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { PageIcon(icon.first, icon.second, 40.dp); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) { Mono(title, Vx.Ivory, 14); Mono(summary, Vx.Dim, 10) }
        Mono("›", Vx.Dim, 18)
    }
}

private val Page.tint: Color get() = Color(
    when (section) {
        "App management" -> 0xFF5B8CFF
        "App Library" -> 0xFFA77BFF
        "Home screen" -> 0xFF34C77B
        "Look" -> 0xFFFF9F43
        "Controls" -> 0xFF22C1D6
        else -> 0xFFFF6B6B
    },
)

private val Page.icon: String get() = when (this) {
    Page.CLONE -> "apps"; Page.CLONES -> "people"; Page.INSTALLED -> "system"; Page.APPPREFS -> "tools"
    Page.LIBRARY -> "apps"; Page.LIBFOLDERS -> "folder"; Page.HOME -> "display"; Page.HOMEFOLDERS -> "folder"
    Page.DOCK -> "shade"; Page.WIDGETS -> "edit"; Page.THEME -> "theme"; Page.CLOCK -> "alarm"; Page.LOCK -> "lock"
    Page.KEYPAD -> "security"; Page.ICONS -> "media"; Page.EFFECTS -> "sun"; Page.GESTURES -> "rotation"
    Page.DROP -> "bell"; Page.ORBIT -> "recents"; Page.STREAM -> "shade"; Page.VANI -> "vani"
    Page.PANEL -> "settings"; Page.PRIVACY -> "security"; Page.TRANSPARENCY -> "search"; Page.PROFILES -> "people"
    Page.ACCESS -> "bell"; Page.BACKUP -> "data"; Page.ABOUT -> "people"
}

private val Page.row get() = icon to tint

@Composable
private fun PageIcon(key: String, tint: Color, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .32f)).background(tint), contentAlignment = Alignment.Center) {
        VIcon(key, Color.White, size * .58f)
    }
}

@Composable
private fun Note(text: String) = Mono(text, Vx.Dim, 10)

@Composable
private fun Choice(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Found(label) {
        Mono(label, Vx.Ivory, 12)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, option -> VxButton(option, accent = i == selected) { onSelect(i) } }
        }
    }
}

@Composable
private fun Range(label: String, key: String, value: Int, range: IntRange, unit: String = "") {
    Found(label) {
    Mono("$label  $value$unit", Vx.Ivory, 12)
    Slider(
        value.toFloat(), { LP.putInt(key, it.roundToInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(),
        colors = SliderDefaults.colors(thumbColor = LocalAccent.current, activeTrackColor = LocalAccent.current, inactiveTrackColor = Vx.Edge),
    )
    }
}

@Composable
private fun VxSwitch(on: Boolean, change: (Boolean) -> Unit) {
    val accent = LocalAccent.current
    val x by animateDpAsState(if (on) 22.dp else 0.dp, Motion.control(Dp.VisibilityThreshold), label = "thumb")
    // The thumb stretches while it travels, like something elastic.
    val stretch = (minOf(x.value, 22f - x.value).coerceAtLeast(0f) * .6f).dp
    val track by animateColorAsState(if (on) accent else Vx.Edge, label = "track")
    Box(
        Modifier.size(52.dp, 30.dp).clip(CircleShape).background(track)
            .toggleable(on, role = Role.Switch, onValueChange = change).padding(3.dp),
    ) {
        Box(Modifier.offset(x = (x - stretch / 2).coerceIn(0.dp, 22.dp - stretch)).size(24.dp + stretch, 24.dp).clip(CircleShape).background(if (on) com.shiva.vyomplus.ui.onColor(accent) else Vx.Ivory))
    }
}

@Composable
private fun Toggle(label: String, key: String, value: Boolean) {
    Found(label) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Mono(label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
        VxSwitch(value) { LP.putBool(key, it) }
    }
    }
}

/** Asks for a second tap, so a section is never reset by accident. */
@Composable
private fun Reset(label: String, vararg keys: String) {
    var armed by remember { mutableStateOf(false) }
    VxButton(if (armed) "Tap again to reset" else label, Modifier.fillMaxWidth(), active = armed) {
        if (armed) LP.reset(*keys)
        armed = !armed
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
        Toggle("Lock layout", "lockLayout", LP.lockLayout)
        Range("Touch and hold delay", "holdTime", LP.holdTime, 200..1200, " ms")
        Choice("Page indicator", listOf("Dots", "Numbers", "Hidden"), LP.pageIndicator) { LP.putInt("pageIndicator", it) }
    }
    Link("Pages", "Add, reorder, delete, choose the home page", onClick = actions.pages)
    Link("Widgets", "Add a widget to the home screen", onClick = actions.widgets)
    Reset("Reset home layout options", "holdTime", "gridSpacing", "autoAddApps", "lockLayout", "pageIndicator")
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
    Card("Icon colour") {
        ColorRow("Dot and monochrome icons", LP.cIcon, LocalAccent.current) { LP.putInt("cIcon", it) }
        Note("Original artwork keeps its own colours.")
    }
    Reset("Reset icons", "iconThemeMode", "dotDensity", "shape", "iconScale", "iconPack", "labels", "labelScale", "cIcon")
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
        Range("Hold time on this button for hidden apps", "dockHold", LP.dockHold, 300..3000, " ms")
        Note("Drag apps between the home screen and the dock. With the button off, open the library with a swipe.")
    }
    Reset("Reset dock", "dockHold", "dockStyle", "dockAlpha", "dockRadius", "dockHeight", "dockIconScale", "dockLabels", "dockSlots", "dockLibraryButton")
}

/** A small picture of the home screen drawn with the live colours. */
@Composable
private fun ThemePreview() {
    val shape = RoundedCornerShape(Vx.corner.dp)
    val bottom = if (LP.cBg2 != 0) Color(LP.cBg2) else Vx.Graphite
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Vx.Graphite, bottom))).border(1.dp, Vx.Edge, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ClockHeader()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) { Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (it == 0) LocalAccent.current else Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(12.dp))) }
        }
        Column(Modifier.fillMaxWidth().clip(shape).background(Vx.Panel).padding(12.dp)) {
            Mono("Panel title", Vx.Ivory, 13); Mono("Secondary text", Vx.Dim, 10)
        }
    }
}

@Composable
private fun ThemePage(actions: Actions) {
    val ctx = LocalContext.current
    Card("Status bar on home") {
        Choice("Style", listOf("Phone's own", "Vyom+", "Hidden"), LP.statusBar) { LP.putInt("statusBar", it) }
        Note("Android lets a launcher change this on the home screen only. Other apps keep the phone's bar.")
    }
    var before by remember { mutableStateOf<Map<String, Any>?>(null) }
    var saved by remember { mutableStateOf(Looks.saved(ctx)) }
    var name by remember { mutableStateOf("") }
    fun preview(apply: () -> Unit) { if (before == null) before = LP.lookSnapshot(); apply() }

    ThemePreview()
    before?.let { old ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("Keep this look", Modifier.weight(1f), accent = true) { before = null }
            VxButton("Undo", Modifier.weight(1f)) { LP.applyLook(old); before = null }
        }
    }
    Card("Presets") {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Looks.PRESETS.forEach { (label, look) -> VxButton(label) { preview { LP.applyPreset(look) } } }
        }
    }
    Card("My looks") {
        OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth(), placeholder = { Text("Name this look") }, singleLine = true)
        VxButton("Save current look", Modifier.fillMaxWidth()) {
            if (name.isBlank()) toast(ctx, "Type a name first")
            else { Looks.save(ctx, name.trim()); name = ""; saved = Looks.saved(ctx) }
        }
        saved.forEach { look ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VxButton(look, Modifier.weight(1f)) { preview { LP.applyLook(Looks.load(ctx, look)) } }
                VxButton("×") { Looks.delete(ctx, look); saved = Looks.saved(ctx) }
            }
        }
    }
    Card("Base") {
        Choice("Mode", listOf("Graphite", "Black", "Light"), LP.themeMode) { LP.putInt("themeMode", it) }
        Mono("Accent", Vx.Ivory, 12)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ACCENTS.forEachIndexed { i, c -> Swatch(c, LP.cAccent == 0 && i == LP.accent) { LP.putInt("cAccent", 0); LP.putInt("accent", i) } }
        }
        Mono("Font inside Vyom+", Vx.Dim, 11)
        listOf("Mono", "Sans", "Serif", "Condensed", "Casual", "Script").withIndex().chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (i, label) -> VxButton(label, Modifier.weight(1f), accent = LP.fontStyle == i) { LP.putInt("fontStyle", i) } }
            }
        }
        VxButton("Use my own font file (.ttf or .otf)", Modifier.fillMaxWidth(), accent = LP.fontStyle == 6) {
            generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<HomeActivity>().firstOrNull()?.pickFont()
        }
        Note("This changes Vyom+ only. Android does not let a launcher change the whole phone's font; use the phone's Settings, Display, Font for that.")
    }
    Card("Your own colours") {
        ColorRow("Accent", LP.cAccent, ACCENTS[LP.accent]) { LP.putInt("cAccent", it) }
        ColorRow("Background", LP.cBg, Vx.Graphite) { LP.putInt("cBg", it) }
        ColorRow("Background gradient", LP.cBg2, Vx.Graphite) { LP.putInt("cBg2", it) }
        ColorRow("Cards and panels", LP.cPanel, Vx.Panel) { LP.putInt("cPanel", it) }
        ColorRow("Text", LP.cText, Vx.Ivory) { LP.putInt("cText", it) }
        ColorRow("Icons", LP.cIcon, LocalAccent.current) { LP.putInt("cIcon", it) }
        ColorRow("Clock", LP.cClock, Vx.Ivory) { LP.putInt("cClock", it) }
        ColorRow("App Library", LP.cLibrary, Vx.Graphite) { LP.putInt("cLibrary", it) }
        ColorRow("Control centre", LP.cQuick, Vx.Panel) { LP.putInt("cQuick", it) }
        Note("Background colours show when the wallpaper is Dots or Solid.")
    }
    Card("Home wallpaper") {
        WallStrip(if (LP.wallpaper == 4) LP.wallId else -1) { LP.putInt("wallId", it); LP.putInt("wallpaper", 4) }
        Choice("Or use", listOf("Dots", "Solid", "System", "My image"), LP.wallpaper) {
            if (it == 3 && LP.customWallpaperUri.isBlank()) actions.wallpaper() else LP.putInt("wallpaper", it)
        }
        VxButton("Choose image", Modifier.fillMaxWidth()) { actions.wallpaper() }
        Range("Dim image", "wallpaperDim", LP.wallpaperDim, 0..80, "%")
    }
    Reset("Reset all colours", "themeMode", "accent", "fontStyle", "cAccent", "cBg", "cBg2", "cPanel", "cText", "cIcon", "cClock", "cLibrary", "cQuick")
}

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(color).border(if (selected) 3.dp else 1.dp, if (selected) Vx.Ivory else Vx.Edge, CircleShape).clickable(onClick = onClick))
}

@Composable
private fun ClockPage(actions: Actions) {
    Card("Preview") { ClockHeader() }
    Card("Design") {
        Choice("Style", CLOCK_STYLES, LP.clockStyle) { LP.putInt("clockStyle", it) }
        Choice("Font", CLOCK_FONTS, LP.clockFont) { LP.putInt("clockFont", it) }
        Range("Thickness", "clockWeight", LP.clockWeight, 1..9)
        Range("Letter spacing", "clockSpacing", LP.clockSpacing, -4..16)
        Choice("Effect", listOf("None", "Shadow", "Glow", "Gradient"), LP.clockEffect) { LP.putInt("clockEffect", it) }
        Choice("Background", listOf("None", "Card", "Outline"), LP.clockBackdrop) { LP.putInt("clockBackdrop", it) }
        Note("Font, thickness, spacing and effects apply to the styles made of letters.")
    }
    Card("Colour") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (listOf(Vx.Ivory, LocalAccent.current) + CLOCK_COLORS).forEachIndexed { i, c ->
                Swatch(c, LP.cClock == 0 && i == LP.clockColor) { LP.putInt("cClock", 0); LP.putInt("clockColor", i) }
            }
        }
        ColorRow("Any colour", LP.cClock, Vx.Ivory) { LP.putInt("cClock", it) }
    }
    Card("Size and position") {
        VxButton("Move and resize on home screen", Modifier.fillMaxWidth(), accent = true) { actions.editClock() }
        Note("Or long-press the clock on the home screen. Drag it anywhere, then use the dots to resize.")
        Range("Size", "clockScale", LP.clockScale, 60..160, "%")
        Range("Width", "clockWidth", LP.clockWidth, 40..100, "%")
        Choice("Alignment", listOf("Left", "Centre", "Right"), LP.clockAlign) { LP.putInt("clockAlign", it) }
        Choice("Position", listOf("Above apps", "Below apps", "Free"), when (LP.clockPosition) { 2 -> 1; 3 -> 2; else -> 0 }) {
            LP.putInt("clockPosition", intArrayOf(0, 2, 3)[it])
        }
    }
    Card("Date and time") {
        Toggle("Date", "clockDate", LP.clockDate)
        Choice("Date style", listOf("Short", "Long", "Numbers", "Month", "Day"), LP.dateFormat) { LP.putInt("dateFormat", it) }
        Choice("Date goes", listOf("Below time", "Above time"), LP.datePlace) { LP.putInt("datePlace", it) }
        Toggle("Battery", "clockBattery", LP.clockBattery)
        Toggle("24-hour time", "h24", LP.h24)
        Toggle("Clock on every page", "clockAllPages", LP.clockAllPages)
    }
    Note("To keep a clock design, save it under Themes and colours, My looks.")
    Reset("Reset clock", "clockStyle", "clockPosition", "clockAlign", "clockScale", "clockColor", "cClock", "clockDate", "clockBattery",
        "clockX", "clockY", "clockWidth", "clockFont", "clockWeight", "clockSpacing", "clockEffect", "clockBackdrop", "dateFormat", "datePlace", "clockAllPages")
}

@Composable
private fun <T> Picker(title: String, options: List<T>, label: (T) -> String, onDismiss: () -> Unit, onPick: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Vx.Panel,
        title = { Text(title, color = Vx.Ivory) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(options) { item -> Box(Modifier.fillMaxWidth().clickable { onPick(item) }.padding(vertical = 13.dp)) { Mono(label(item), Vx.Ivory, 13) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
    )
}

@Composable
private fun TideCard() {
    val ctx = LocalContext.current
    val navigation by VyomPlusA11y.enabled.collectAsState()
    LaunchedEffect(LP.tide) { VyomPlusA11y.instance?.syncTide() }
    Card("Vyom Drop") {
        Toggle("Vyom Drop around the notch", "tide", LP.tide)
        Note("Music shows as a small pill around the camera. News, notifications and calls drop out of it. Touch just below the camera to open music, timers, torch and notifications; swipe up to close. Hidden when the phone is sideways and on the lock screen.")
        if (LP.tide) {
            Toggle("Show new notifications", "tideNotes", LP.tideNotes)
            Toggle("Sound for messages silenced in Android", "tideSound", LP.tideSound)
            Toggle("Big card that hides Android's popup", "tideCover", LP.tideCover)
            Note("If Android's own popup still appears, turn off banners (pop on screen) for that app. Vyom Drop keeps showing its card.")
            VxButton("Phone notification settings", Modifier.fillMaxWidth()) { open(ctx, Intent("android.settings.NOTIFICATION_SETTINGS")) }
            Note("Music and notifications need notification access.")
            if (!navigation) VxButton("Turn on Vyom+ Navigation to show it", Modifier.fillMaxWidth(), accent = true) {
                open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
    }
}

@Composable
private fun OrbCard() {
    val ctx = LocalContext.current
    val navigation by VyomPlusA11y.enabled.collectAsState()
    LaunchedEffect(LP.orb, LP.orbSize, LP.orbAlpha, LP.orbStyle, LP.orbColor, LP.orbIdle, LP.orbSnap, LP.orbItems, LP.orbEdge, LP.orbScale, LP.orbPos) { VyomPlusA11y.instance?.syncOrb() }
    Card("Vyom Orbit") {
        Toggle("Swipe from an edge for quick actions", "orb", LP.orb)
        Note("Swipe inward from the thin mark to open. Turn the wheel up or down, tap the front item. Swipe sideways or tap a tab to change section. Slide the mark along the edge to move it.")
        if (LP.orb) Choice("Edge", listOf("Right", "Left", "Top", "Bottom"), LP.orbEdge - 1) { LP.putInt("orbEdge", it + 1) }
        if (LP.orb && !navigation) VxButton("Turn on Vyom+ Navigation to show it", Modifier.fillMaxWidth(), accent = true) {
            open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }
    if (!LP.orb) return
    Card("Size and see-through") {
        Range("Size", "orbScale", LP.orbScale, 70..130, "%")
        Range("Solid (lower is more see-through)", "orbAlpha", LP.orbAlpha, 20..100, "%")
        Range("Position on the edge", "orbPos", LP.orbPos, 5..95, "%")
    }
    Card("Sections: move up, or hide") {
        val sections = orbSections()
        fun keep(list: List<Pair<String, Boolean>>) = LP.putString("orbSections", list.joinToString(",") { (if (it.second) "" else "-") + it.first })
        sections.forEachIndexed { i, (name, on) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mono(name, if (on) Vx.Ivory else Vx.Dim, 12, 0f, Modifier.weight(1f))
                VxButton("↑") { if (i > 0) keep(sections.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                VxButton(if (on) "Hide" else "Show") { keep(sections.map { if (it.first == name) name to !on else it }) }
            }
        }
    }
    Card("Apps in the sidebar") {
        val apps = remember {
            ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName to it.loadLabel(ctx.packageManager).toString() }
                .filter { it.first != ctx.packageName && it.first !in LP.hidden }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        }
        var choosing by remember { mutableStateOf(false) }
        val on = sideApps(ctx)
        Note("The Apps section of the wheel, up to twelve. " + apps.filter { it.first in on }.joinToString { it.second })
        VxButton(if (choosing) "Done" else "Choose apps", Modifier.fillMaxWidth()) { choosing = !choosing }
        if (choosing) apps.forEach { (pkg, label) ->
            VxButton(label, Modifier.fillMaxWidth(), accent = pkg in on) {
                val next = if (pkg in on) on - pkg else (on + pkg).takeLast(12)
                LP.putString("sideApps", next.joinToString(","))
            }
        }
    }
    Card("Buttons in the sidebar") {
        val chosen = orbItems()
        Note("Switch buttons on or off. The arrow moves a button earlier on the wheel.")
        (chosen + ORB_ACTIONS.map { it.key }.filter { it !in chosen }).forEach { key ->
            val action = ORB_ACTIONS.first { it.key == key }
            val on = key in chosen
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mono(action.label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                if (on) VxButton("↑") {
                    val i = chosen.indexOf(key)
                    if (i > 0) LP.putString("orbItems", chosen.toMutableList().apply { add(i - 1, removeAt(i)) }.joinToString(","))
                }
                Switch(on, { want ->
                    if (!want && chosen.size <= 1) toast(ctx, "Keep at least one")
                    else LP.putString("orbItems", (if (want) chosen + key else chosen - key).joinToString(","))
                }, colors = SwitchDefaults.colors(checkedTrackColor = LocalAccent.current))
            }
        }
    }
    Reset("Reset the sidebar", "orbEdge", "orbItems", "orbScale", "orbAlpha", "orbPos", "sideApps", "orbSections")
}

@Composable
private fun GesturePage(repo: AppRepo, apps: List<AppInfo>) {
    var choosing by remember { mutableStateOf<GestureSlot?>(null) }
    var choosingApp by remember { mutableStateOf<GestureSlot?>(null) }
    Card("Gestures on the home screen") {
        GESTURE_SLOTS.forEach { slot ->
            val action = slot.current()
            val chosen = if (action == ACTION_APP) "Open " + (apps.firstOrNull { it.pkg == LP.gestureApp(slot.key) }?.let { repo.label(it) } ?: "an app")
            else GESTURE_ACTIONS[action]
            Row(Modifier.fillMaxWidth().clickable { choosing = slot }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Mono(slot.label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                Mono(chosen, LocalAccent.current, 11)
            }
        }
    }
    Card("Feel") {
        Range("Swipe sensitivity", "sensitivity", LP.sensitivity, 1..5)
        Toggle("Haptics", "haptics", LP.haptics)
    }
    Note("Lock screen, Recent apps and Screenshot need Vyom+ Navigation (Permissions). Android keeps the very edge of the screen and the bottom bar for its own back and home gestures, so start edge swipes a little inwards. Long-pressing the clock always moves the clock.")
    Reset("Reset gestures", *(GESTURE_SLOTS.map { it.key } + "sensitivity").toTypedArray())
    choosing?.let { slot ->
        Picker(slot.label, GESTURE_ACTIONS.indices.toList(), { GESTURE_ACTIONS[it] }, { choosing = null }) {
            LP.putInt(slot.key, it); choosing = null
            if (it == ACTION_APP) choosingApp = slot
        }
    }
    choosingApp?.let { slot ->
        Picker("Open which app?", apps.filter { it.pkg !in LP.hidden }, { repo.label(it) }, { choosingApp = null }) {
            LP.setGestureApp(slot.key, it.pkg); choosingApp = null
        }
    }
}

@Composable
private fun StreamPage() {
    Card("Notification panel") {
        Note("Pull down from the top, left of the camera. It uses the same switch as Quick settings.")
        Range("Glass (lower is clearer)", "glass", LP.glass, 15..100, "%")
        Toggle("Group by app", "noteGroup", LP.noteGroup)
        Toggle("Reply and action buttons", "noteActions", LP.noteActions)
        Toggle("Show running tasks", "noteOngoing", LP.noteOngoing)
    }
    Reset("Reset notification panel", "noteAlpha", "noteGroup", "noteActions", "noteOngoing")
}

@Composable
private fun PanelPage() {
    Card("Open from anywhere") {
        Toggle("Pull down from the top in any app", "pullPanel", LP.pullPanel)
        if (LP.pullPanel) Toggle("Also pull from just below the status bar", "pullBelow", LP.pullBelow)
        LaunchedEffect(LP.pullPanel, LP.pullBelow) { VyomPlusA11y.instance?.redrawPull() }
        if (LP.pullPanel && LP.pullBelow) Note("Start your swipe just under the status bar so the phone's own panel stays shut. That thin band does not pass taps to the app underneath; switch this off if it gets in the way.")
        Note("Left of the camera: notifications. Right of it: the control centre. Needs Vyom+ Navigation.")
    }
    Card("Vyom+ Keyboard") {
        val here = LocalContext.current
        VxButton("1. Turn the keyboard on", Modifier.fillMaxWidth()) { open(here, Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        VxButton("2. Choose Vyom+ Keyboard", Modifier.fillMaxWidth(), accent = true) { here.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showInputMethodPicker() }
        Range("Key height", "keyHeight", LP.keyHeight, 70..150, "%")
        Range("Key roundness", "keyRound", LP.keyRound, 0..26)
        Range("Hold time for more letters", "keyHold", LP.keyHold, 150..600, " ms")
        Choice("One hand", listOf("Full", "Left", "Right"), LP.keySide) { LP.putInt("keySide", it) }
        Toggle("Number row", "keyNumbers", LP.keyNumbers)
        Toggle("Key borders", "keyBorders", LP.keyBorders)
        Toggle("Letter preview", "keyPreview", LP.keyPreview)
        Toggle("Vibrate", "keyVibrate", LP.keyVibrate)
        Toggle("Sound", "keySound", LP.keySound)
        Toggle("Word suggestions", "keySuggest", LP.keySuggest)
        Toggle("Auto-correction", "keyCorrect", LP.keyCorrect)
        Toggle("Capital at the start", "keyCaps", LP.keyCaps)
        Toggle("Two spaces make a full stop", "keyPeriod", LP.keyPeriod)
        Note("Slide on the space bar to move the cursor, and left from delete to remove words. Hold a letter for more. Colours follow the Vyom+ theme.")
    }
    Card("Only Vyom+ at the top") {
        Toggle("Replace the phone's quick settings", "replaceShade", LP.replaceShade)
    }
    Card("Notch card") {
        val here = LocalContext.current
        Range("Card stays", "tideStay", LP.tideStay, 3..12, " s")
        Note("To have no popup behind the card at all, turn off pop-up (banner) notifications for the app. Sound still plays.")
        val pm = here.packageManager
        listOf("com.whatsapp", "org.telegram.messenger", "com.instagram.android", "com.google.android.apps.messaging", "com.google.android.gm").forEach { pkg ->
            val name = remember(pkg) { try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { null } }
            if (name != null) VxButton("$name popup settings", Modifier.fillMaxWidth()) {
                open(here, Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg))
            }
        }
    }
    Card("Network names") {
        val here = LocalContext.current
        Note("Shows the Wi-Fi name on its tile. Android gives it only with the location permission, and with Location on.")
        VxButton("Allow network name", Modifier.fillMaxWidth()) { open(here, Intent(here, NamesActivity::class.java)) }
    }
    Card("One-tap switches") {
        Toggle("Switch Wi-Fi, Bluetooth and data in one tap", "directSwitch", LP.directSwitch)
        Note("Vyom+ Navigation presses the phone's own tile behind the panel. If your phone's tile cannot be found, the phone's own switch opens instead.")
    }
    Card("Tiles") {
        Toggle("Large tiles with names", "bigTiles", LP.bigTiles)
        Range("Columns (small tiles)", "tileColumns", LP.tileColumns, 4..5)
        Choice("Shape", listOf("Circle", "Rounded", "Square"), LP.tileShape) { LP.putInt("tileShape", it) }
        Note("Open the control centre and tap Edit tiles to add, remove, move or widen tiles.")
        Reset("Restore default tiles", "tiles")
    }
    Card("Sections") {
        Toggle("Media controls", "panelMedia", LP.panelMedia)
        Range("Music button size", "mediaSize", LP.mediaSize, 80..170, "%")
        Toggle("Brightness and volume", "panelSliders", LP.panelSliders)
        Toggle("Battery details", "panelInfo", LP.panelInfo)
    }
    Card("Background") {
        ColorRow("Colour", LP.cQuick, Vx.Panel) { LP.putInt("cQuick", it) }
        Range("Glass (lower is clearer)", "glass", LP.glass, 15..100, "%")
        Range("Blur behind", "blur", LP.blur, 0..30)
    }
    Note("Android lets only the system switch Wi-Fi, Bluetooth, mobile data, airplane mode, location and battery saver, so those tiles show the state and open the system switch. Screen recording is started from the System panel tile.")
    Reset("Reset quick settings", "tiles", "tileColumns", "tileShape", "panelMedia", "panelSliders", "panelInfo", "cQuick", "quickAlpha", "mediaSize")
}

@Composable
private fun EffectsPage() {
    Card("Motion") {
        Toggle("Animations", "anim", LP.anim)
        Choice("Motion personality", listOf("Calm", "Alive", "Playful"), LP.motionStyle) { LP.putInt("motionStyle", it) }
        Choice("Page transition", listOf("Slide", "Fade", "Instant home", "Cube", "Depth"), LP.transitionStyle) { LP.putInt("transitionStyle", it) }
        Toggle("Haptics", "haptics", LP.haptics)
    }
    Card("Surfaces") {
        Range("Corner radius", "corner", LP.corner, 4..30, " dp")
        Range("Blur behind panels", "blur", LP.blur, 0..30)
        Note("Blur needs Android 12 or newer.")
    }
    Reset("Reset effects", "anim", "motionStyle", "transitionStyle", "haptics", "corner", "blur")
}

@Composable
private fun HomeFoldersPage(actions: Actions) {
    Link("Manage home screen folders", "Create, fill, rename, recolour, delete", onClick = actions.folders)
    Card("Appearance") {
        Choice("Shape", listOf("Rounded", "Circle", "Square"), LP.folderShape) { LP.putInt("folderShape", it) }
        Choice("Folder design", listOf("Vyom+ emblem", "App previews"), LP.folderLook) { LP.putInt("folderLook", it) }
        if (LP.folderLook == 1) Choice("Preview", listOf("2 × 2", "3 × 3"), LP.folderGrid - 2) { LP.putInt("folderGrid", it + 2) }
        Range("Background", "folderAlpha", LP.folderAlpha, 0..100, "% solid")
        Note("Hold a folder and release to resize or edit it. Move it by holding and dragging; hold it at a screen edge to change page. These folders are not shared with the App Library.")
    }
    Reset("Reset folder appearance", "folderShape", "folderGrid", "folderAlpha", "folderLook")
}

/** Order, names and visibility of the App Library's own categories and folders. */
@Composable
private fun LibraryOrganiser(repo: AppRepo, apps: List<AppInfo>) {
    val ctx = LocalContext.current
    val state = remember(LibraryStore.revision) { LibraryStore.load(ctx) }
    var name by remember { mutableStateOf("") }
    Card("New App Library folder") {
        OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), placeholder = { Text("Folder name") }, singleLine = true)
        VxButton("Create", Modifier.fillMaxWidth(), accent = true) {
            if (name.isBlank()) toast(ctx, "Type a name first")
            else { LibraryStore.update(ctx) { it.create(LibraryStore.newId(), name) }; name = "" }
        }
    }
    Card("Order") {
        state.groups.forEachIndexed { i, group ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VIcon(group.icon, if (group.color != 0) Color(group.color) else LocalAccent.current, 22.dp)
                Mono(group.name, Vx.Ivory, 12, 0f, Modifier.weight(1f), maxLines = 1)
                VxButton("↑") { if (i > 0) LibraryStore.update(ctx) { it.moveGroup(group.id, state.groups[i - 1].id) } }
                VxButton("↓") { if (i < state.groups.lastIndex) LibraryStore.update(ctx) { it.moveGroup(group.id, state.groups[i + 1].id) } }
            }
        }
    }
    val gone = apps.filter { it.pkg in state.removed && it.pkg !in LP.hidden }
    if (gone.isNotEmpty()) Card("Removed from App Library") {
        gone.forEach { app ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(repo, app.pkg, 36.dp); Spacer(Modifier.width(10.dp))
                Mono(repo.label(app), Vx.Ivory, 12, 0f, Modifier.weight(1f), maxLines = 1)
                VxButton("Restore") { LibraryStore.update(ctx) { it.restore(app.pkg) } }
            }
        }
    }
    Note("In the App Library itself: hold a folder to rename, recolour, lock or delete it, drag it to move it, and hold an app to move it between folders. Home screen folders are separate and are not affected.")
}

@Composable
private fun KeypadPage() {
    var sample by remember { mutableStateOf("") }
    Card("Live preview") {
        PinKeypad(value = sample, onValueChange = { sample = it }, title = "Preview", subtitle = "Nothing typed here is saved", compact = true, maxDigits = 4)
    }
    Card("Style") {
        Choice("Keys", KEYPAD_STYLES, LP.keypadStyle) { LP.putInt("keypadStyle", it) }
        ColorRow("Key colour", LP.keypadColor, Vx.Ivory) { LP.putInt("keypadColor", it) }
        Range("Key strength", "keypadAlpha", LP.keypadAlpha, 20..100, "%")
        Toggle("Borders", "keypadBorder", LP.keypadBorder)
        Toggle("Letters under numbers", "keypadLetters", LP.keypadLetters)
        Toggle("Press animation", "keypadAnim", LP.keypadAnim)
        Toggle("Haptics", "haptics", LP.haptics)
    }
    Reset("Reset keypad", "keypadStyle", "keypadColor", "keypadAlpha", "keypadBorder", "keypadLetters", "keypadAnim")
}

@Composable
private fun LibraryPage() {
    Card("Search") {
        Choice("Search bar on home", listOf("Off", "Top", "Above dock"), LP.searchBar) { LP.putInt("searchBar", it) }
        Note("You can also give Search to any gesture.")
    }
    Card("App Library") {
        Choice("Folder tiles per row", listOf("2", "3"), LP.libraryGroupColumns - 2) { LP.putInt("libraryGroupColumns", it + 2) }
        Range("Columns", "drawerCols", LP.drawerCols, 2..5)
        Choice("Sort apps", listOf("A to Z", "Z to A", "Package"), LP.drawerSort) { LP.putInt("drawerSort", it) }
        Range("Icon size", "libraryIconScale", LP.libraryIconScale, 70..130, "%")
        Range("Folder tile roundness", "libraryCorner", LP.libraryCorner, 8..48, " dp")
        Choice("Folder art shape", listOf("Rounded", "Circle", "Square"), LP.folderShape) { LP.putInt("folderShape", it) }
        Choice("Open My Space from the empty spot", listOf("Off", "Tap", "Double tap"), LP.spaceSpot) { LP.putInt("spaceSpot", it) }
        Note("The blank place after the last folder, at the bottom right. My Space still asks for your PIN.")
        ColorRow("Background", LP.cLibrary, Vx.Graphite) { LP.putInt("cLibrary", it) }
        Range("Solid", "libraryAlpha", LP.libraryAlpha, 40..100, "%")
    }
    Reset("Reset search and library", "libraryCorner", "searchBar", "drawerCols", "drawerSort", "libraryIconScale", "cLibrary", "libraryAlpha")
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
        Link(title, (if (on) "On · " else "Off · ") + why, onClick = grant)
    status("Default home app", remember(resumed) { isDefaultHome(ctx) }, "needed for app shortcuts") { requestDefaultHome(ctx) }
    status("Notification badges", remember(resumed) { notificationListenerOn(ctx) }, "badges, media controls and lock screen notifications; kept on this phone") {
        open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    val stopped = remember(resumed, navigation) { com.shiva.vyomplus.Health.navigationStopped(ctx) }
    Link("Vyom+ Navigation", when {
        stopped -> "Stopped by the phone · turn it off and on again"
        navigation -> "On · lock, recents, screenshot; only checks whether the lock keypad is open"
        else -> "Off · lock, recents, screenshot; only checks whether the lock keypad is open"
    }) { open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    var keep by remember { mutableStateOf(com.shiva.vyomplus.KeepAlive.wanted(ctx)) }
    status("Keep Vyom+ running", keep, "quiet notification so the phone is less likely to close the lock screen and ball; tap to change") {
        keep = !keep
        com.shiva.vyomplus.KeepAlive.set(ctx, keep)
    }
    Link("Allow in battery settings", "Set Vyom+ to unrestricted, and turn on Auto launch in App info") {
        open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
    Link("Copy problem report", "Why Vyom+ last stopped; stays on this phone until you paste it") {
        ctx.getSystemService(android.content.ClipboardManager::class.java)
            .setPrimaryClip(android.content.ClipData.newPlainText("Vyom+ report", com.shiva.vyomplus.Health.report(ctx)))
        toast(ctx, "Report copied. Paste it in the chat.")
    }
    status("Brightness and rotation", remember(resumed) { Settings.System.canWrite(ctx) }, "used by the control centre") {
        open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
    status("Do not disturb", remember(resumed) { ctx.getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted }, "for the control centre tile") {
        open(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }
}

@Composable
private fun BackupPage(repo: AppRepo) {
    val ctx = LocalContext.current
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<String?>(null) }
    var needPin by remember { mutableStateOf(false) }
    var askExport by remember { mutableStateOf(false) }

    fun restore(raw: String) {
        message = if (LauncherBackup.restore(ctx, raw)) {
            repo.reload(); repo.refreshIcons(); LibraryStore.refresh(); HomeSignal.resume++
            // Locks travel in the backup but the PIN does not, so one has to exist to open them.
            if (!VyomPinVault.configured(ctx) && (LP.hidden.isNotEmpty() || LP.lockedApps.isNotEmpty() || FolderLockStore.any(ctx))) needPin = true
            "Restored."
        } else "That file is not a Vyom+ backup."
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) message = try {
            ctx.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(LauncherBackup.create(ctx)) }
            "Backup saved."
        } catch (e: Exception) { "Could not write the backup." }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try {
            val raw = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }.trimStart('\uFEFF')
            // A backup can change which apps are locked, so it must not be a way past the PIN.
            if (VyomPinVault.configured(ctx)) pending = raw else restore(raw)
        } catch (e: Exception) { message = "Could not read that file." }
    }
    Card("This phone") {
        VxButton("Export backup", Modifier.fillMaxWidth(), accent = true) {
            // The file lists hidden and locked apps, so it is not handed out without the PIN.
            if (VyomPinVault.configured(ctx) && (LP.hidden.isNotEmpty() || LP.lockedApps.isNotEmpty())) askExport = true
            else export.launch("vyomplus-backup.json")
        }
        VxButton("Restore from file", Modifier.fillMaxWidth()) { import.launch("*/*") }
        if (message.isNotBlank()) Mono(message, Vx.Ivory, 11)
        Note("Covers pages, dock, folders, profiles and settings. Your PIN is not included. Widgets need to be added again after moving to another phone.")
    }
    if (askExport) PinPrompt("Export backup", onDismiss = { askExport = false }, allowSignature = false) { askExport = false; export.launch("vyomplus-backup.json") }
    pending?.let { raw -> PinPrompt("Restore backup", onDismiss = { pending = null }, allowSignature = false) { pending = null; restore(raw) } }
    if (needPin) PinPrompt("Set a PIN for your locks", onDismiss = { needPin = false }) { needPin = false; message = "Restored. PIN saved." }
}

// ---------------------------------------------------------------- backup format

object LauncherBackup {
    private val files = listOf(
        "vyomplus_launcher", "vyomplus_branches", "vyom_preferences", "vyomplus_workspace", "vyomplus_folder_lock",
        "vyomplus_looks", "vyomplus_lockstudio",
    ) + (0..2).flatMap { listOf("vyomplus_folders_$it", "vyomplus_icons_$it", "vyomplus_library_$it") }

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
        // Widget ids only mean something on the installation that made them.
        val widgets = android.appwidget.AppWidgetManager.getInstance(ctx)
        val layout = WorkspaceStore.layout
        val dead = layout.items.filter { it.type == ItemType.WIDGET && it.ref.toIntOrNull()?.let(widgets::getAppWidgetInfo) == null }
        if (dead.isNotEmpty()) WorkspaceStore.update(dead.fold(layout) { l, item -> l.remove(item.id) })
        true
    } catch (_: Exception) { false }
}

@Composable
private fun VaniPage() {
    val ctx = LocalContext.current
    val accent = LocalAccent.current
    val mic = ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val hands = VyomPlusA11y.instance != null
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(accent.copy(alpha = .45f), Color(0xFF14141B)))).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        VIcon("vani", Color.White, 44.dp)
        Mono("Vyom Vani", Color.White, 24)
        Mono("Your voice is the remote for this phone", Color(0xFFD0D0DA), 12)
        VxButton("Talk to Vani", Modifier.fillMaxWidth(), accent = true) { Vani.show(ctx) }
        VxButton("Start live cursor", Modifier.fillMaxWidth()) {
            val service = VyomPlusA11y.instance
            if (service == null) toast(ctx, "Turn on Vyom+ Navigation first") else VaniCursor.start(service)
        }
    }
    Card("Activation") {
        Toggle("Open with both volume buttons", "vaniKeys", LP.vaniKeys)
        Toggle("Volume buttons start the live cursor", "vaniKeysCursor", LP.vaniKeysCursor)
        Toggle("Hold the lock screen to call Vani", "vaniLock", LP.vaniLock)
        Toggle("Vani answers aloud", "vaniSpeak", LP.vaniSpeak)
        Note("Hold the middle of the status bar.\nLock screen: hold an empty spot, press both volume buttons, or draw a large V.\nQuick settings: the Vyom Vani tile.\nVyom Orbit sidebar: Vyom Vani or Live cursor.\nVyom+ Keyboard and the notch panel: the Vani button.")
    }
    Card("Things to say") {
        Note("Open WhatsApp · Play Kesariya on Spotify · Type see you soon · Send on my way · Wi-Fi off · Volume 50 · Timer 5 minutes · Scroll down")
        Note("With the live cursor: Go up · Go to Search · Tap this button · Show numbers · Long press · Read screen · Stop")
    }
    Card("Permissions and data") {
        Note("Microphone: " + (if (mic) "allowed" else "not allowed yet") + "\nVyom+ Navigation (to tap and type): " + (if (hands) "on" else "off"))
        if (!mic) VxButton("Allow microphone", Modifier.fillMaxWidth()) { open(ctx, Intent(ctx, NamesActivity::class.java).putExtra("mic", true)) }
        if (!hands) VxButton("Open accessibility settings", Modifier.fillMaxWidth()) { open(ctx, Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        Note("Your phone's speech service, usually Google, turns speech into text. Commands are understood on the phone. Vyom+ keeps no recording and no history of what you said.")
    }
}
