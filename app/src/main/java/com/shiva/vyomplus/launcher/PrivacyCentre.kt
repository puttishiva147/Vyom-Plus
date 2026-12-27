package com.shiva.vyomplus.launcher

import android.app.ActivityManager
import android.appwidget.AppWidgetHost
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shiva.vyomplus.net.PairingStore
import com.shiva.vyomplus.ui.*

@Composable
private fun PrivacyRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Vx.Panel).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Mono(title, Vx.Ivory, 14); Mono(summary, Vx.Dim, 10) }
        Mono("›", Vx.Dim, 18)
    }
}

/** Settings page: the policies, then control over what is stored. */
@Composable
fun PrivacyCentre() {
    val ctx = LocalContext.current
    var reading by remember { mutableStateOf<Doc?>(null) }
    Mono("No account. No ads. No analytics. No Vyom+ server.", Vx.Dim, 11)
    listOf(PRIVACY_POLICY, TERMS, DATA_USED, THIRD_PARTIES, PERMISSIONS, SECURITY).forEach { doc ->
        PrivacyRow(doc.title, doc.summary) { reading = doc }
    }
    PrivacyRow("Change permissions", "Open Android's page for Vyom+") {
        open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
    DeleteData()
    PrivacyRow("Privacy support", "Opens a public GitHub page; post no personal details") {
        open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL)))
    }
    reading?.let { Reader(it) { reading = null } }
}

@Composable
private fun Reader(doc: Doc, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        FullScreen(doc.title, onClose) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                doc.sections.forEach { (heading, body) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(heading, color = LocalAccent.current, fontSize = 13.sp, fontFamily = Vx.font)
                        Text(body, color = Vx.Ivory, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = Vx.font)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private enum class Erase(val title: String, val summary: String, val warning: String) {
    PAIRING("Forget the TV", "Removes the TV address and pairing code", "You will have to pair the TV again."),
    PHOTO("Delete lock screen photo", "Removes Vyom+'s copy and its depth cut-out", "The lock screen goes back to a built-in wallpaper. Your gallery is not touched."),
    NOTES("Delete old private notes", "Notes saved by an earlier version", "The notes cannot be recovered."),
    EVERYTHING(
        "Delete all Vyom+ data", "Settings, layout, PIN, pairing, everything",
        "Vyom+ closes and starts like a new install. This cannot be undone. Cloned apps and backup files you exported are not deleted.",
    ),
}

@Composable
private fun DeleteData() {
    val ctx = LocalContext.current
    var asking by remember { mutableStateOf<Erase?>(null) }
    var checking by remember { mutableStateOf<Erase?>(null) }
    var version by remember { mutableIntStateOf(0) }
    val shown = remember(version) {
        Erase.values().filter {
            when (it) {
                Erase.PAIRING -> PairingStore(ctx).load() != null || com.shiva.vyomplus.net.GtvStore(ctx).host() != null
                Erase.PHOTO -> LockStore.photoFile(ctx).exists()
                Erase.NOTES -> ctx.getSharedPreferences("vyom_private_notes", Context.MODE_PRIVATE).contains("blob")
                Erase.EVERYTHING -> true
            }
        }
    }
    Mono("DELETE MY DATA", LocalAccent.current, 11, 1.5f, Modifier.padding(top = 8.dp))
    shown.forEach { item -> PrivacyRow(item.title, item.summary) { asking = item } }
    asking?.let { item ->
        AlertDialog(
            onDismissRequest = { asking = null }, containerColor = Vx.Panel,
            title = { Text(item.title + "?", color = Vx.Ivory) },
            text = { Text(item.warning, color = Vx.Ivory) },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    // Anyone holding the unlocked phone must not be able to wipe the locks away.
                    if (VyomPinVault.configured(ctx)) checking = item else { erase(ctx, item); version++ }
                }) { Text("DELETE") }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("CANCEL") } },
        )
    }
    checking?.let { item -> PinPrompt("Confirm delete", onDismiss = { checking = null }, allowSignature = false) { checking = null; erase(ctx, item); version++ } }
}

private fun erase(ctx: Context, item: Erase) {
    when (item) {
        Erase.PAIRING -> { PairingStore(ctx).clear(); com.shiva.vyomplus.net.GtvStore(ctx).clear() }
        Erase.PHOTO -> LockStore.deletePhoto(ctx)
        Erase.NOTES -> ctx.getSharedPreferences("vyom_private_notes", Context.MODE_PRIVATE).edit().clear().apply()
        Erase.EVERYTHING -> {
            try { AppWidgetHost(ctx.applicationContext, WIDGET_HOST_ID).deleteHost() } catch (e: Exception) {}
            if (!ctx.getSystemService(ActivityManager::class.java).clearApplicationUserData()) {
                toast(ctx, "Android did not allow it. Use Clear data on the app's info page.")
            }
            return
        }
    }
    toast(ctx, "Deleted")
}
