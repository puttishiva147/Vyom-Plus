package com.shiva.vyomplus.launcher

import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.content.pm.LauncherApps
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import com.shiva.vyomplus.ui.Vx
import androidx.compose.ui.graphics.luminance
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.AndroidViewModel
import com.shiva.vyomplus.ui.VyomPlusTheme

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepo(app)

    private var warming: kotlinx.coroutines.Job? = null

    init { refresh(); warm() }

    fun warm() {
        warming?.cancel()
        val first = LP.dock.toList() + WorkspaceStore.layout.items.filter { it.type == ItemType.APP }.map { it.ref }
        warming = viewModelScope.launch(Dispatchers.Default) { repo.warm(first) }
    }

    fun refresh() {
        repo.reload()
        WorkspaceStore.load(getApplication())
        if (!LP.seeded) {
            val dock = repo.defaultDock()
            LP.dock.clear(); LP.dock.addAll(dock); LP.saveLists()
            if (WorkspaceStore.layout.items.isEmpty()) {
                repo.apps.value.map { it.pkg }.filter { it !in dock }.take(8).forEach { WorkspaceStore.addApp(it) }
            }
            LP.putBool("seeded", true)
        }
    }

    fun onPackageChanged(pkg: String?, removed: Boolean, added: Boolean) {
        if (pkg != null && removed) { LP.forgetPackage(pkg); WorkspaceStore.forgetPackage(pkg) }
        repo.reload()
        if (pkg != null) repo.evict(pkg)
        warm()
        if (pkg != null && added && LP.autoAddApps && repo.apps.value.any { it.pkg == pkg }) WorkspaceStore.addApp(pkg)
    }
}

class HomeActivity : FragmentActivity() {
    private val vm: HomeViewModel by viewModels()
    private lateinit var widgets: WidgetController
    private var pendingId = -1
    private var pendingPage = 0
    private var pendingW = 1
    private var pendingH = 1

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val pkg = i?.data?.schemeSpecificPart
            val replacing = i?.getBooleanExtra(Intent.EXTRA_REPLACING, false) == true
            val removed = i?.action == Intent.ACTION_PACKAGE_REMOVED && !replacing
            vm.onPackageChanged(pkg, removed, i?.action == Intent.ACTION_PACKAGE_ADDED && !replacing)
            if (removed) widgets.prune()
        }
    }

    /** Changes inside the clone space only arrive through LauncherApps. */
    private val profileApps = object : LauncherApps.Callback() {
        private fun other(user: UserHandle) = user != Process.myUserHandle()
        override fun onPackageAdded(pkg: String, user: UserHandle) { if (other(user)) vm.onPackageChanged(null, false, false) }
        override fun onPackageChanged(pkg: String, user: UserHandle) { if (other(user)) vm.onPackageChanged(null, false, false) }
        override fun onPackageRemoved(pkg: String, user: UserHandle) {
            if (other(user)) vm.onPackageChanged(cloneKey(this@HomeActivity, pkg, user), true, false)
        }
        override fun onPackagesAvailable(pkgs: Array<out String>, user: UserHandle, replacing: Boolean) { vm.onPackageChanged(null, false, false) }
        override fun onPackagesUnavailable(pkgs: Array<out String>, user: UserHandle, replacing: Boolean) { vm.onPackageChanged(null, false, false) }
    }

    private val lockPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) lifecycleScope.launch { LockStore.usePhoto(applicationContext, uri) }
    }

    private val fontFile get() = java.io.File(filesDir, "custom_font")

    private val fontPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val next = java.io.File(filesDir, "custom_font.new")
                    contentResolver.openInputStream(uri)?.use { input -> next.outputStream().use { input.copyTo(it) } }
                    // Only a file that really is a font replaces the old one.
                    android.graphics.Typeface.Builder(next).build() != null && next.renameTo(fontFile)
                } catch (e: Exception) { false }
            }
            if (ok && Vx.loadFont(fontFile)) LP.putInt("fontStyle", 6) else toast(this@HomeActivity, "That file is not a font")
        }
    }

    fun pickFont() {
        try { fontPicker.launch(arrayOf("*/*")) } catch (e: Exception) { toast(this, "No file picker on this phone") }
    }

    fun pickLockPhoto() {
        try { lockPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        catch (e: Exception) { LockStore.message = "No gallery app could be opened" }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        Vx.loadFont(fontFile)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        getSystemService(LauncherApps::class.java)?.registerCallback(profileApps)
        // The system may recreate us while a bind or configure screen is on top.
        savedInstanceState?.getIntArray(STATE_PENDING)?.let { pendingId = it[0]; pendingPage = it[1]; pendingW = it[2]; pendingH = it[3] }
        widgets = WidgetController(this)
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            SideEffect {
                Vx.mode = LP.themeMode; Vx.fontStyle = LP.fontStyle
                fun custom(argb: Int) = if (argb == 0) androidx.compose.ui.graphics.Color.Unspecified else androidx.compose.ui.graphics.Color(argb)
                Vx.customBg = custom(LP.cBg); Vx.customPanel = custom(LP.cPanel); Vx.customText = custom(LP.cText)
                Vx.accent = LP.accentColor; Vx.corner = LP.corner
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    val light = Vx.Graphite.luminance() > .5f
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                    // A swipe from the top still brings the phone's bar and quick settings for a moment.
                    systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    val bar = androidx.core.view.WindowInsetsCompat.Type.statusBars()
                    if (LP.statusBar == 0) show(bar) else hide(bar)
                }
            }
            VyomPlusTheme { HomeRoot(vm, widgets, onAddWidget = { info, page, w, h -> addWidget(info, page, w, h) }) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_PENDING, intArrayOf(pendingId, pendingPage, pendingW, pendingH))
    }

    override fun onStart() { super.onStart(); widgets.host.startListening() }
    override fun onStop() { widgets.host.stopListening(); super.onStop() }
    private var warned = false
    /** Asks for the screen's fastest refresh rate; some phones hold launchers at 60 otherwise. */
    private fun smoothest() {
        @Suppress("DEPRECATION") val screen = windowManager.defaultDisplay
        val best = screen.supportedModes.maxOfOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredRefreshRate = best }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) Clips.grab(this)
    }

    override fun onResume() {
        super.onResume()
        HomeSignal.resume++
        smoothest()
        com.shiva.vyomplus.KeepAlive.sync(this)
        if (!warned && com.shiva.vyomplus.Health.navigationStopped(this)) {
            warned = true
            toast(this, "The phone stopped Vyom+ Navigation. In Settings > Accessibility, turn it off and on again.")
        }
    }
    override fun onDestroy() {
        getSystemService(LauncherApps::class.java)?.unregisterCallback(profileApps); unregisterReceiver(pkgReceiver); super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); HomeSignal.tick++; intent.getStringExtra("vani_open")?.let { HomeSignal.ask = it } }

    // ---- widget bind / configure flow (system dialogs return here)
    private fun addWidget(info: AppWidgetProviderInfo, page: Int, w: Int, h: Int) {
        val id = widgets.host.allocateAppWidgetId()
        pendingId = id; pendingPage = page; pendingW = w; pendingH = h
        if (widgets.manager.bindAppWidgetIdIfAllowed(id, info.provider)) {
            configureOrCommit(id)
        } else {
            val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_BIND)
        }
    }

    private fun configureOrCommit(id: Int) {
        val info = widgets.manager.getAppWidgetInfo(id)
        if (info?.configure != null) {
            try {
                widgets.host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null)
            } catch (e: Exception) { commit(id) } // some providers declare a screen they do not export
        } else commit(id)
    }

    private fun commit(id: Int) =
        WorkspaceStore.update(WorkspaceStore.layout.add(ItemType.WIDGET, id.toString(), pendingW, pendingH, pendingPage))

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val ok = resultCode == RESULT_OK
        when (requestCode) {
            REQ_BIND -> if (ok) configureOrCommit(pendingId) else widgets.host.deleteAppWidgetId(pendingId)
            REQ_CONFIG -> if (ok) commit(pendingId) else widgets.host.deleteAppWidgetId(pendingId)
        }
    }

    companion object {
        private const val REQ_BIND = 71
        private const val REQ_CONFIG = 72
        private const val STATE_PENDING = "pendingWidget"
    }
}
