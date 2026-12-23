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
    OutlinedTextField(query, onChange, Modifier.fillMaxWidth(), placeholder = { Text("Search apps") }, singleLine = true)

private fun AppRepo.matching(apps: List<AppInfo>, query: String) =
    apps.filter { query.isBlank() || label(it).contains(query.trim(), ignoreCase = true) }

/** Set up the clone space, and clone apps into it. */
@Composable
fun ClonePage(repo: AppRepo, apps: List<AppInfo>) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    val ready = remember(HomeSignal.resume, apps) { Cloning.ready(ctx) }
    val setUp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { HomeSignal.resume++; repo.reload() }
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
                try { setUp.launch(Cloning.setUpIntent(ctx)) } catch (e: Exception) { toast(ctx, "This phone does not support it") }
            } else Mono("Android says this phone cannot create a work profile right now. Another work profile may already exist, or the phone maker has disabled it.", Vx.Ivory, 11)
            VxButton("Check again", Modifier.fillMaxWidth()) { HomeSignal.resume++; repo.reload() }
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
            VxButton("Open", Modifier.weight(1f), accent = true) { if (!repo.launch(app.pkg)) toast(ctx, "Cannot open") }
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
    Mono("${apps.size} apps", Vx.Dim, 10)
    repo.matching(apps, query).forEach { app ->
        val hidden = app.pkg in LP.hidden
        AppRow(repo, app, realPackage(app.pkg) + if (hidden) " · hidden" else "") {
            VxButton("Info", Modifier.weight(1f)) { appInfo(ctx, app.pkg) }
            VxButton(if (hidden) "Unhide" else "Hide", Modifier.weight(1f)) {
                // Unhiding goes through the PIN screen, so a hidden app cannot be revealed from here.
                if (hidden) toast(ctx, "Unhide it from Hidden applications")
                else { LP.setHidden(app.pkg, true); WorkspaceStore.removeApp(app.pkg) }
            }
            VxButton("Uninstall", Modifier.weight(1f)) { uninstall(ctx, app.pkg) }
        }
    }
}
