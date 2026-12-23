package com.shiva.vyomplus.launcher
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextAlign

import android.appwidget.AppWidgetProviderInfo
import android.app.WallpaperManager
import android.graphics.BitmapFactory
import android.provider.CalendarContract
import android.provider.AlarmClock
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ConnectActivity
import com.shiva.vyomplus.ui.*
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun WallpaperPreviewDialog(uri: String, onApply: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(uri) {
        try { context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) } }
        catch (_: Exception) { null }
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Preview wallpaper") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Crop)
                else Text("Preview unavailable. You can still cancel or apply this image.")
                Text("This changes only the active Vyom+ profile.")
            }
        },
        confirmButton = { TextButton(onClick = onApply) { Text("APPLY") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("CANCEL") } },
    )
}

@Composable
fun HiddenAppsScreen(repo: AppRepo, apps: List<AppInfo>, unlocked: Boolean, onUnlock: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? androidx.fragment.app.FragmentActivity
    var pin by remember { mutableStateOf("") }
    var selectedPinLength by remember { mutableIntStateOf(4) }
    var error by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(VyomPinVault.configured(ctx)) }
    var pendingLockedApp by remember { mutableStateOf<AppInfo?>(null) }
    fun fingerprint() {
        if (activity == null) { error = "Fingerprint unavailable. Use your PIN."; return }
        if (androidx.biometric.BiometricManager.from(ctx).canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG) != androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) { error = "Set up fingerprint in Android Settings, or use your PIN."; return }
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val prompt = androidx.biometric.BiometricPrompt(activity, executor, object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { onUnlock() }
            override fun onAuthenticationError(code: Int, message: CharSequence) { error = message.toString() }
            override fun onAuthenticationFailed() { error = "Fingerprint not recognised." }
        })
        prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Hidden Apps").setSubtitle("Authenticate to open your private app library").setNegativeButtonText("Use PIN").setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG).build())
    }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("HIDDEN APPS", Vx.Ivory, 17, 2f); Mono("PRIVATE APPLICATION LIBRARY", Vx.Dim, 9, 1f) }
            VxButton("CLOSE") { onClose() }
        }
        Spacer(Modifier.height(22.dp))
        if (!unlocked) {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).clip(RoundedCornerShape(26.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(26.dp)).verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Mono("PRIVATE ACCESS", Vx.Ivory, 14, 1.5f)
                Spacer(Modifier.height(8.dp))
                Mono(if (configured) "Enter your security PIN to continue." else "Choose a 4, 5 or 6 digit PIN for Hidden Apps.", Vx.Dim, 11)
                Spacer(Modifier.height(14.dp))
                if (!configured) PinLengthSelector(selectedPinLength) { selectedPinLength = it; pin = ""; error = "" }
                PinKeypad(value = pin, onValueChange = { pin = it; error = "" }, title = if (configured) "ENTER YOUR PIN" else "CREATE YOUR PIN", subtitle = if (configured) "Enter your saved security PIN" else "Select 4, 5 or 6 digits above", error = error, compact = true, maxDigits = if (configured) VyomPinVault.length(ctx) else selectedPinLength)
                Spacer(Modifier.height(10.dp))
                VxButton(if (configured) "UNLOCK PRIVATE LIBRARY" else "CREATE SECURITY PIN", Modifier.fillMaxWidth(), accent = true) {
                    if (configured) { if (VyomPinVault.verify(ctx, pin)) onUnlock() else error = "Incorrect PIN." }
                    else if (pin.length != selectedPinLength) error = "Enter exactly $selectedPinLength digits to continue."
                    else if (VyomPinVault.set(ctx, pin)) { configured = true; pin = ""; error = "PIN saved. Enter it to unlock." }
                    else error = "Choose a 4, 5 or 6 digit PIN."
                }
                if (configured) { Spacer(Modifier.height(8.dp)); VxButton("USE FINGERPRINT", Modifier.fillMaxWidth()) { fingerprint() } }
                if (error.isNotBlank()) { Spacer(Modifier.height(8.dp)); Mono(error, Vx.Ivory, 10) }
            }
        } else {
            val hiddenApps = remember(apps, LP.hidden.toList()) { LP.hidden.mapNotNull { pkg -> apps.firstOrNull { it.pkg == pkg } }.sortedBy { it.label.lowercase() } }
            if (hiddenApps.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mono("NO PRIVATE APPS YET", Vx.Dim, 11, 1f) }
            else LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
                items(hiddenApps, key = { it.pkg }) { app ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).clickable {
                        if (app.pkg in LP.lockedApps) pendingLockedApp = app
                        else if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}")
                    }.padding(vertical = 12.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(repo, app.pkg, 58.dp)
                        Spacer(Modifier.height(7.dp))
                        Text(app.label, color = Vx.Ivory, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp))
                        VxButton("Unhide") { LP.setHidden(app.pkg, false) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            VxButton("LOCK PRIVATE LIBRARY", Modifier.fillMaxWidth()) { onClose() }
        }
    }
    pendingLockedApp?.let { app -> ProtectedAppLaunchDialog(repo, app, onDismiss = { pendingLockedApp = null }, onLaunched = {}) }
}

object VyomPinVault {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("vyomplus_security", android.content.Context.MODE_PRIVATE)
    fun configured(ctx: android.content.Context) = prefs(ctx).contains("pin_hash")
    fun set(ctx: android.content.Context, pin: String): Boolean {
        if (pin.length !in 4..8 || pin.any { !it.isDigit() }) return false
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 160_000, 256)
        val hash = try { javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
        prefs(ctx).edit().putString("pin_salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP)).putString("pin_hash", android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP))
            .putInt("pin_length", pin.length).apply()
        return true
    }
    /** Digits in the saved PIN, or 8 for a PIN saved before the length was recorded. */
    fun length(ctx: android.content.Context) = prefs(ctx).getInt("pin_length", 8).coerceIn(4, 8)
    fun verify(ctx: android.content.Context, pin: String): Boolean {
        return try {
            val p = prefs(ctx)
            val salt = android.util.Base64.decode(p.getString("pin_salt", null) ?: return false, android.util.Base64.NO_WRAP)
            val expected = android.util.Base64.decode(p.getString("pin_hash", null) ?: return false, android.util.Base64.NO_WRAP)
            val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 160_000, 256)
            val actual = try { javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
            java.security.MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) { false }
    }
}

@Composable
private fun PinLengthSelector(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Mono("CHOOSE PIN LENGTH", Vx.Dim, 9, 1.1f)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 5, 6).forEach { digits ->
                VxButton("$digits DIGITS", Modifier.weight(1f), active = selected == digits) {
                    onSelect(digits)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun AppLockHub(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var authenticated by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var lockedOnly by remember { mutableStateOf(false) }
    val configured = remember { VyomPinVault.configured(ctx) }
    val entryResume = remember { HomeSignal.resume }
    LaunchedEffect(HomeSignal.resume) {
        if (HomeSignal.resume != entryResume) { authenticated = false; pin = ""; error = "" }
    }
    val filtered = remember(apps, query, lockedOnly, LP.lockedApps.toList()) {
        apps.filter { (!lockedOnly || it.pkg in LP.lockedApps) && (query.isBlank() || it.label.contains(query.trim(), true) || it.pkg.contains(query.trim(), true)) }
            .sortedBy { it.label.lowercase() }
    }
    BackHandler(enabled = true) { onClose() }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("APP LOCK", Vx.Ivory, 18, 2f); Mono("INDIVIDUAL APPLICATION PROTECTION", Vx.Dim, 9, 1.2f) }
            VxButton("×") { onClose() }
        }
        Spacer(Modifier.height(18.dp))
        if (!authenticated) {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).clip(RoundedCornerShape(24.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(24.dp)).verticalScroll(rememberScrollState()).padding(18.dp)) {
                Mono("AUTHENTICATION REQUIRED", Vx.Ivory, 13, 1.2f)
                Spacer(Modifier.height(8.dp))
                Mono(if (configured) "Enter your existing VYOM security PIN to open App Lock settings." else "Create your security PIN first: Settings, Privacy and security.", Vx.Dim, 11)
                if (configured) {
                    Spacer(Modifier.height(14.dp))
                    PinKeypad(value = pin, onValueChange = { pin = it; error = "" }, title = "VERIFY SECURITY PIN", subtitle = "App Lock settings access", error = error, compact = true, maxDigits = VyomPinVault.length(ctx),
                        onBiometric = { authenticated = true; pin = ""; error = "" })
                    Spacer(Modifier.height(10.dp))
                    VxButton("VERIFY & CONTINUE", Modifier.fillMaxWidth(), accent = true) {
                        if (VyomPinVault.verify(ctx, pin)) { authenticated = true; pin = ""; error = "" } else error = "Incorrect PIN."
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                    VxButton("CLOSE", Modifier.fillMaxWidth()) { onClose() }
                }
            }
        } else {
            Mono("LOCKED APPS STAY VISIBLE IN APP LIBRARY. APP LOCK DOES NOT CHANGE FOLDER LOCKS.", Vx.Dim, 10)
            Spacer(Modifier.height(12.dp))
            androidx.compose.material3.OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Search installed applications") }, singleLine = true)
            Spacer(Modifier.height(8.dp))
            VxButton(if (lockedOnly) "SHOW ALL INSTALLED APPS" else "MANAGE LOCKED APPS (${LP.lockedApps.size})", Modifier.fillMaxWidth()) { lockedOnly = !lockedOnly }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Mono(if (lockedOnly) "LOCKED APPLICATIONS" else "INSTALLED APPLICATIONS", Vx.Ivory, 10, 1f, Modifier.weight(1f))
                Mono("${filtered.size} APPS", Vx.Dim, 9)
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp)) {
                items(filtered, key = { it.pkg }) { app ->
                    val locked = app.pkg in LP.lockedApps
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Vx.Panel).border(1.dp, Vx.Edge.copy(alpha = .55f), RoundedCornerShape(17.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(repo, app.pkg, 44.dp)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.label, color = Vx.Ivory, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp))
                            Mono(if (locked) "PROTECTED BY PIN" else "NOT LOCKED", if (locked) LocalAccent.current else Vx.Dim, 9)
                        }
                        VxButton(if (locked) "UNLOCK" else "LOCK") { LP.toggleAppLock(app.pkg) }
                    }
                }
            }
        }
    }
}

private data class Lockable(val id: String, val name: String, val icon: String, val detail: String)

/** Every folder of both systems, listed separately. */
private fun lockables(ctx: android.content.Context): List<Lockable> {
    val names = BranchProfiles.names(ctx)
    return (0..2).flatMap { profile ->
        FolderStore.all(ctx, profile).map { Lockable(it.id, it.name, it.icon, "Home screen · ${names[profile]}") } +
            LibraryStore.load(ctx, profile).groups.filter { it.folder }.map { Lockable(it.id, it.name, it.icon, "App Library · ${names[profile]}") }
    }
}

@Composable
fun FolderLockScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val folders = remember(HomeSignal.tick, LibraryStore.revision) { lockables(ctx) }
    var lockRefresh by remember { mutableIntStateOf(0) }
    var unlocking by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = true) { onClose() }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mono("Folder lock", Vx.Ivory, 18, 1f, Modifier.weight(1f))
            VxButton("×") { onClose() }
        }
        Spacer(Modifier.height(12.dp))
        Mono("A locked folder asks for your PIN before it opens. It does not lock the apps inside.", Vx.Dim, 11)
        Spacer(Modifier.height(10.dp))
        if (folders.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Mono("No folders yet", Vx.Dim, 11) }
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            items(folders, key = { it.id }) { folder ->
                val locked = remember(lockRefresh, folder.id) { FolderLockStore.isLocked(ctx, folder.id) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(18.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    VIcon(folder.icon, LocalAccent.current, 26.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Mono(folder.name, Vx.Ivory, 13)
                        Mono(folder.detail + if (locked) " · PIN required" else "", Vx.Dim, 9)
                    }
                    VxButton(if (locked) "Unlock" else "Lock") {
                        if (!VyomPinVault.configured(ctx)) toast(ctx, "Create a PIN first in Settings, Privacy and security")
                        else if (locked) unlocking = folder.id
                        else { FolderLockStore.setLocked(ctx, folder.id, true); lockRefresh++ }
                    }
                }
            }
        }
    }
    unlocking?.let { id -> PinPrompt("Remove folder lock", onDismiss = { unlocking = null }) { FolderLockStore.setLocked(ctx, id, false); unlocking = null; lockRefresh++ } }
}
