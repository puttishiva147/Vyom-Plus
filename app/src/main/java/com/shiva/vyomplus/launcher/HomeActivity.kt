package com.shiva.vyomplus.launcher

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.AndroidViewModel
import com.shiva.vyomplus.ui.VyomPlusTheme

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepo(app)

    init { refresh() }

    fun refresh() {
        repo.reload()
        if (!LP.seeded) {
            val dock = repo.defaultDock()
            LP.dock.clear(); LP.dock.addAll(dock)
            LP.pins.clear()
            LP.pins.addAll(repo.apps.value.map { it.pkg }.filter { it !in dock }.take(12))
            LP.saveLists()
            LP.putBool("seeded", true)
        }
    }

    fun onPackageChanged(pkg: String?, removed: Boolean) {
        if (pkg != null) { repo.evict(pkg); if (removed) LP.forgetPackage(pkg) }
        repo.reload()
    }
}

class HomeActivity : FragmentActivity() {
    private val vm: HomeViewModel by viewModels()
    private lateinit var widgets: WidgetController
    private var pendingId = -1

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val pkg = i?.data?.schemeSpecificPart
            val removed = i?.action == Intent.ACTION_PACKAGE_REMOVED && i.getBooleanExtra(Intent.EXTRA_REPLACING, false).not()
            vm.onPackageChanged(pkg, removed)
            widgets.prune()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgets = WidgetController(this)
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent { VyomPlusTheme { HomeRoot(vm, widgets, onAddWidget = { addWidget(it) }) } }
    }

    override fun onStart() { super.onStart(); widgets.host.startListening() }
    override fun onStop() { widgets.host.stopListening(); super.onStop() }
    override fun onResume() { super.onResume(); HomeSignal.resume++ }
    override fun onDestroy() { unregisterReceiver(pkgReceiver); super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); HomeSignal.tick++ }

    // ---- widget bind / configure flow (system dialogs return here)
    private fun addWidget(info: AppWidgetProviderInfo) {
        val id = widgets.host.allocateAppWidgetId()
        pendingId = id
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
            widgets.host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null)
        } else {
            LP.addWidget(id)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val ok = resultCode == RESULT_OK
        when (requestCode) {
            REQ_BIND -> if (ok) configureOrCommit(pendingId) else widgets.host.deleteAppWidgetId(pendingId)
            REQ_CONFIG -> if (ok) LP.addWidget(pendingId) else widgets.host.deleteAppWidgetId(pendingId)
        }
    }

    companion object {
        private const val REQ_BIND = 71
        private const val REQ_CONFIG = 72
    }
}
