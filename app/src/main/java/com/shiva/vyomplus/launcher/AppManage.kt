package com.shiva.vyomplus.launcher

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

@Composable
private fun AppRow(repo: AppRepo, app: AppInfo, detail: String = "", actions: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Vx.Panel).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(repo, app.pkg, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Mono(repo.label(app), Vx.Ivory, 12, maxLines = 1)
                if (detail.isNotEmpty()) Mono(detail, Vx.Dim, 9, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
    }
}

@Composable
private fun Search(query: String, onChange: (String) -> Unit) =
    SearchBar(query, onChange, "Search apps")

private fun AppRepo.matching(apps: List<AppInfo>, query: String) =
    apps.filter { matchesQuery(label(it), query) }

/** Set up the clone space, and clone apps into it. */
@Composable
fun ClonePage(repo: AppRepo, apps: List<AppInfo>) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    val ready = remember(HomeSignal.resume, apps) { Cloning.ready(ctx) }
    var outcome by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("not tried since this page opened") }
    var started by remember { mutableStateOf(0L) }
    val setUp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        result = "code ${it.resultCode} after ${(android.os.SystemClock.elapsedRealtime() - started) / 1000} seconds"
        outcome = if (it.resultCode == android.app.Activity.RESULT_OK) "Android finished the setup. If it does not show as ready, wait a few seconds and tap Check again."
        else "Android stopped the setup before it finished. Tap Copy cloning report to see what the phone says."
        HomeSignal.resume++; repo.reload()
    }
    // A clone made a moment ago appears when this page is opened again.
    LaunchedEffect(HomeSignal.resume) { repo.reload() }
    val cloned = apps.filter { isCloneKey(it.pkg) }.map { realPackage(it.pkg) }.toSet()

    VxCard {
        Mono(if (ready) "Clone space is ready" else "Set up the clone space", LocalAccent.current, 12)
        Mono(
            "A clone is a real second copy with its own sign-in and data. Android keeps it in a separate \"work profile\" that Vyom+ manages, so its screens say work profile and its icons carry a badge.",
            Vx.Ivory, 11,
        )
        Mono("Limits: one clone per app. Some apps, such as banking apps, may refuse to run. Phones that already have a work profile, or whose maker blocks it, cannot set this up. Battery savers may delay clone notifications.", Vx.Dim, 10)
        if (!ready) {
            if (Cloning.canSetUp(ctx)) VxButton("Set up now", Modifier.fillMaxWidth(), accent = true) {
                started = android.os.SystemClock.elapsedRealtime()
                try { setUp.launch(Cloning.setUpIntent(ctx)) } catch (e: Exception) { result = "could not open setup: ${e.javaClass.simpleName}"; toast(ctx, "This phone does not support it") }
            } else Mono("Android says this phone cannot create a work profile right now. Another work profile may already exist, or the phone maker has disabled it.", Vx.Ivory, 11)
            if (outcome.isNotEmpty()) Mono(outcome, LocalAccent.current, 11)
            VxButton("Check again", Modifier.fillMaxWidth()) { HomeSignal.resume++; repo.reload() }
            VxButton("Copy cloning report", Modifier.fillMaxWidth()) {
                ctx.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Vyom+ cloning report", Cloning.report(ctx, result)))
                toast(ctx, "Copied")
            }
            Mono("If a half-made work profile is left over, remove it in the phone's Settings (search \"work profile\"), then set up again.", Vx.Dim, 10)
        }
    }
    if (ready) {
        Search(query) { query = it }
        repo.matching(apps.filter { !isCloneKey(it.pkg) }, query).forEach { app ->
            val done = app.pkg in cloned
            AppRow(repo, app, if (done) "Already cloned" else "") {
                VxButton(if (done) "Manage clone" else "Clone", Modifier.weight(1f), accent = !done) {
                    if (done) apps.firstOrNull { isCloneKey(it.pkg) && realPackage(it.pkg) == app.pkg }?.let { appInfo(ctx, it.pkg) }
                    else Cloning.clone(ctx, app.pkg)
                }
            }
        }
    }
}

@Composable
fun ClonedAppsPage(repo: AppRepo, apps: List<AppInfo>) {
    val ctx = LocalContext.current
    val clones = apps.filter { isCloneKey(it.pkg) }
    if (clones.isEmpty()) Mono("No cloned apps yet. Clone one from App cloning.", Vx.Dim, 12)
    clones.forEach { app ->
        AppRow(repo, app, "Separate data from the original") {
            VxButton("Open", Modifier.weight(1f), accent = true) { if (app.pkg in LP.lockedApps) PinGateActivity.start(ctx, app.pkg, app.pkg, null)
                else if (!repo.launch(app.pkg)) toast(ctx, "Cannot open") }
            VxButton("Manage", Modifier.weight(1f)) { appInfo(ctx, app.pkg) }
            VxButton("Remove", Modifier.weight(1f)) { Cloning.remove(ctx, app.pkg) }
        }
    }
    if (Cloning.ready(ctx)) VxButton("Delete the whole clone space", Modifier.fillMaxWidth()) { Cloning.removeAll(ctx) }
}

@Composable
fun InstalledAppsPage(repo: AppRepo, apps: List<AppInfo>) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    Search(query) { query = it }
    // Hidden apps are left out entirely, so this page does not reveal them.
    val shown = apps.filter { it.pkg !in LP.hidden }
    Mono("${shown.size} apps", Vx.Dim, 10)
    repo.matching(shown, query).forEach { app ->
        AppRow(repo, app, realPackage(app.pkg)) {
            VxButton("Info", Modifier.weight(1f)) { appInfo(ctx, app.pkg) }
            VxButton("Hide", Modifier.weight(1f)) { LP.setHidden(app.pkg, true); WorkspaceStore.removeApp(app.pkg) }
            VxButton("Uninstall", Modifier.weight(1f)) { uninstall(ctx, app.pkg) }
        }
    }
}
