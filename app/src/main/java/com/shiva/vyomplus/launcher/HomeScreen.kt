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
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(26.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Mono("PRIVATE ACCESS", Vx.Ivory, 14, 1.5f)
                Spacer(Modifier.height(8.dp))
                Mono(if (configured) "Enter your security PIN to continue." else "Choose a 4, 5 or 6 digit PIN for Hidden Apps.", Vx.Dim, 11)
                Spacer(Modifier.height(14.dp))
                if (!configured) PinLengthSelector(selectedPinLength) { selectedPinLength = it; pin = ""; error = "" }
                PinKeypad(value = pin, onValueChange = { pin = it; error = "" }, title = if (configured) "ENTER YOUR PIN" else "CREATE YOUR PIN", subtitle = if (configured) "Enter your saved security PIN" else "Select 4, 5 or 6 digits above", error = error, maxDigits = if (configured) 8 else selectedPinLength)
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

private data class LibraryGroup(val name: String, val symbol: String)

private val libraryGroups = listOf(
    LibraryGroup("Communication", "chat"),
    LibraryGroup("Social", "people"),
    LibraryGroup("Productivity", "layers"),
    LibraryGroup("Education", "education"),
    LibraryGroup("Entertainment", "play"),
    LibraryGroup("Music", "music"),
    LibraryGroup("Finance", "finance"),
    LibraryGroup("Shopping", "shopping"),
    LibraryGroup("Travel & Maps", "travel"),
    LibraryGroup("Security", "security"),
    LibraryGroup("System", "system"),
    LibraryGroup("Health & Fitness", "health"),
    LibraryGroup("Food & Delivery", "food"),
    LibraryGroup("News & Reading", "news"),
    LibraryGroup("Media", "media"),
    LibraryGroup("Tools", "tools"),
    LibraryGroup("Utilities", "utilities"),
    LibraryGroup("Security", "security"),
    LibraryGroup("Games", "games"),
    LibraryGroup("System Apps", "system"),
    LibraryGroup("Others", "other"),
)

private fun appLibraryCategory(context: android.content.Context, app: AppInfo): String {
    val key = (app.label + " " + app.pkg).lowercase()
    val info = try { context.packageManager.getApplicationInfo(app.pkg, 0) } catch (_: Exception) { null }
    val platformCategory = info?.category ?: android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED
    fun has(vararg terms: String) = terms.any { key.contains(it) }
    if (has("music", "spotify", "soundcloud", "podcast", "audio player", "audioplayer", "mp3 player", "mp3player", "jiosaavn", "saavn", "gaana", "wynk", "deezer", "tidal", "amazon music", "apple music", "youtube music", "radio fm")) return "Music"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_AUDIO) return "Music"
    if (has("bank", "banking", "upi", "paytm", "phonepe", "gpay", "google pay", "bhim", "cred", "wallet", "finance", "investment", "trading", "insurance", "mutual fund")) return "Finance"
    if (has("shopping", "shop", "amazon", "flipkart", "myntra", "meesho", "ajio", "blinkit", "zepto", "bigbasket", "instamart", "ecommerce", "e-commerce", "marketplace")) return "Shopping"
    if (has("maps", "map", "navigation", "travel", "flight", "train", "railway", "metro", "irctc", "booking", "hotel", "uber", "ola", "rapido", "redbus", "makemytrip", "goibibo")) return "Travel & Maps"
    if (has("password manager", "passwordmanager", "authenticator", "2fa", "antivirus", "security", "vpn", "privacy", "bitwarden", "1password", "proton pass")) return "Security"
    if (has("settings", "system ui", "systemui", "launcher", "file manager", "files", "device care", "support", "software update", "package installer")) return "System"
    if (has("fitness", "workout", "health", "medical", "doctor", "pharmacy", "medicine", "healthcare", "yoga", "running", "step counter")) return "Health & Fitness"
    if (has("food", "restaurant", "delivery", "swiggy", "zomato", "dominos", "pizza", "grocery", "instacart", "dunzo")) return "Food & Delivery"
    if (has("news", "newspaper", "reader", "reading", "book", "kindle", "novel", "magazine", "epaper", "comics")) return "News & Reading"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_MAPS) return "Travel & Maps"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_NEWS) return "News & Reading"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_VIDEO) return "Entertainment"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_IMAGE) return "Media"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_SOCIAL) return "Social"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY) return "Productivity"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_GAME) return "Games"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_SOCIAL) return "Social"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY) return "Productivity"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_IMAGE) return "Media"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_VIDEO) return "Entertainment"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_NEWS) return "Media"
    return when {
        has("whatsapp", "telegram", "signal", "messag", "sms", "dialer", "phone", "contact", "gmail", "outlook", "mail", "chat", "call") -> "Communication"
        has("instagram", "facebook", "snapchat", "reddit", "linkedin", "pinterest", "twitter", "threads", "social") -> "Social"
        has("classroom", "school", "learn", "education", "course", "duolingo", "khan", "student", "study", "exam", "quiz") -> "Education"
        has("netflix", "hotstar", "primevideo", "disney", "stream", "movie", "ott", "video", "tv") -> "Entertainment"
        has("gallery", "photos", "camera", "editor", "recorder", "image", "photo") -> "Media"
        has("docs", "sheets", "slides", "office", "word", "excel", "drive", "notion", "calendar", "notes", "task", "todo", "meet", "zoom", "document") -> "Productivity"
        has("antivirus", "authenticator", "password", "security", "privacy", "vpn", "firewall", "lock") -> "Security"
        has("browser", "chrome", "firefox", "file", "manager", "scanner", "qr", "terminal", "developer", "code") -> "Tools"
        has("calculator", "clock", "alarm", "weather", "compass", "flashlight", "torch", "unit", "converter", "maps", "navigation") -> "Utilities"
        info != null && (info.flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0 -> "System Apps"
        else -> "Others"
    }
}

@Composable
private fun LibraryCategoryIcon(category: String, modifier: Modifier = Modifier) {
    val ink = Color(0xFFB9B3AA)
    Canvas(modifier.size(38.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.1.dp.toPx()
        val round = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(ink, Offset(x1 * w, y1 * h), Offset(x2 * w, y2 * h), strokeWidth = stroke, cap = StrokeCap.Round)
        fun circle(x: Float, y: Float, r: Float) =
            drawCircle(ink, radius = r * w, center = Offset(x * w, y * h), style = round)
        fun rect(l: Float, t: Float, r: Float, b: Float) =
            drawRoundRect(ink, Offset(l * w, t * h), androidx.compose.ui.geometry.Size((r-l)*w, (b-t)*h), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = round)
        when (category.lowercase()) {
            "chat" -> { rect(.12f,.2f,.88f,.72f); line(.28f,.72f,.2f,.86f); line(.3f,.38f,.7f,.38f); line(.3f,.53f,.6f,.53f) }
            "people" -> { circle(.5f,.29f,.13f); circle(.22f,.43f,.09f); circle(.78f,.43f,.09f); line(.24f,.82f,.24f,.68f); line(.76f,.82f,.76f,.68f); drawArc(ink,180f,180f,false,Offset(.29f*w,.47f*h),androidx.compose.ui.geometry.Size(.42f*w,.42f*h),style=round) }
            "layers" -> { rect(.16f,.18f,.84f,.36f); rect(.16f,.43f,.84f,.61f); rect(.16f,.68f,.84f,.86f) }
            "education" -> { line(.08f,.32f,.5f,.13f); line(.5f,.13f,.92f,.32f); line(.08f,.32f,.5f,.52f); line(.5f,.52f,.92f,.32f); line(.18f,.39f,.18f,.72f); line(.82f,.39f,.82f,.72f); line(.18f,.72f,.5f,.86f); line(.5f,.86f,.82f,.72f) }
            "play" -> { line(.28f,.16f,.28f,.84f); line(.28f,.16f,.82f,.5f); line(.82f,.5f,.28f,.84f) }
            "music" -> { line(.64f,.16f,.64f,.68f); line(.64f,.16f,.86f,.22f); line(.86f,.22f,.86f,.69f); circle(.43f,.72f,.12f); circle(.75f,.73f,.12f) }
            "finance" -> { circle(.5f,.5f,.34f); line(.5f,.18f,.5f,.82f); line(.34f,.34f,.66f,.34f); line(.34f,.66f,.66f,.66f) }
            "shopping" -> { line(.18f,.32f,.82f,.32f); line(.18f,.32f,.25f,.84f); line(.82f,.32f,.75f,.84f); line(.25f,.84f,.75f,.84f); drawArc(ink,180f,180f,false,Offset(.32f*w,.1f*h),androidx.compose.ui.geometry.Size(.36f*w,.42f*h),style=round) }
            "travel" -> { circle(.5f,.5f,.34f); line(.5f,.16f,.5f,.84f); line(.16f,.5f,.84f,.5f); line(.27f,.27f,.73f,.73f); line(.73f,.27f,.27f,.73f) }
            "security" -> { line(.5f,.1f,.84f,.24f); line(.84f,.24f,.8f,.59f); line(.8f,.59f,.5f,.88f); line(.5f,.88f,.2f,.59f); line(.2f,.59f,.16f,.24f); line(.16f,.24f,.5f,.1f); line(.34f,.49f,.46f,.61f); line(.46f,.61f,.68f,.38f) }
            "system" -> { circle(.5f,.5f,.22f); circle(.5f,.5f,.08f); for (a in 0..7) { val ang = a * Math.PI / 4; val x = kotlin.math.cos(ang).toFloat(); val y = kotlin.math.sin(ang).toFloat(); line(.5f+x*.28f,.5f+y*.28f,.5f+x*.43f,.5f+y*.43f) } }
            "health" -> { line(.08f,.52f,.3f,.52f); line(.3f,.52f,.42f,.28f); line(.42f,.28f,.58f,.74f); line(.58f,.74f,.7f,.52f); line(.7f,.52f,.92f,.52f) }
            "food" -> { line(.22f,.16f,.22f,.48f); line(.12f,.16f,.12f,.34f); line(.32f,.16f,.32f,.34f); line(.12f,.34f,.32f,.34f); line(.22f,.48f,.22f,.86f); line(.7f,.16f,.7f,.86f); drawArc(ink,180f,180f,false,Offset(.55f*w,.12f*h),androidx.compose.ui.geometry.Size(.3f*w,.4f*h),style=round) }
            "news" -> { rect(.18f,.12f,.82f,.88f); line(.3f,.28f,.7f,.28f); line(.3f,.42f,.7f,.42f); line(.3f,.56f,.7f,.56f); line(.3f,.7f,.56f,.7f) }
            "media" -> { rect(.12f,.16f,.88f,.84f); circle(.34f,.36f,.07f); line(.2f,.72f,.43f,.5f); line(.43f,.5f,.58f,.65f); line(.58f,.65f,.72f,.48f); line(.72f,.48f,.82f,.6f) }
            "tools" -> { circle(.34f,.66f,.13f); line(.43f,.57f,.78f,.22f); line(.67f,.18f,.84f,.35f); line(.68f,.18f,.78f,.12f); line(.84f,.35f,.91f,.25f) }
            "utilities" -> { rect(.14f,.14f,.86f,.86f); line(.5f,.14f,.5f,.86f); line(.14f,.5f,.86f,.5f) }
            "security" -> { line(.5f,.1f,.84f,.24f); line(.84f,.24f,.8f,.59f); line(.8f,.59f,.5f,.88f); line(.5f,.88f,.2f,.59f); line(.2f,.59f,.16f,.24f); line(.16f,.24f,.5f,.1f); line(.34f,.49f,.46f,.61f); line(.46f,.61f,.68f,.38f) }
            "games" -> { rect(.1f,.28f,.9f,.74f); line(.3f,.39f,.3f,.61f); line(.19f,.5f,.41f,.5f); circle(.68f,.44f,.035f); circle(.78f,.59f,.035f) }
            "system" -> { circle(.5f,.5f,.22f); circle(.5f,.5f,.08f); for (a in 0..7) { val ang = a * Math.PI / 4; val x = kotlin.math.cos(ang).toFloat(); val y = kotlin.math.sin(ang).toFloat(); line(.5f+x*.28f,.5f+y*.28f,.5f+x*.43f,.5f+y*.43f) } }
            else -> { circle(.5f,.5f,.32f); circle(.5f,.5f,.13f); line(.5f,.05f,.5f,.2f); line(.5f,.8f,.5f,.95f); line(.05f,.5f,.2f,.5f); line(.8f,.5f,.95f,.5f) }
        }
    }
}

@Composable
private fun CategoryFolderCard(group: LibraryGroup, count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(27.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1.06f).clip(shape)
            .background(Color(0xFF0D0D0E))
            .border(1.dp, Color(0xFF38383B), shape)
            .clickable(onClick = onClick),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.2.dp.toPx()
            val length = 30.dp.toPx()
            // Small orange-red corner marks, matching the approved VYOM+ library reference.
            drawLine(Vx.Ember, Offset(2.dp.toPx(), 37.dp.toPx()), Offset(2.dp.toPx(), 20.dp.toPx()), strokeWidth = stroke)
            drawLine(Vx.Ember, Offset(2.dp.toPx(), 20.dp.toPx()), Offset(20.dp.toPx(), 2.dp.toPx()), strokeWidth = stroke)
            drawLine(Vx.Ember, Offset(size.width - length, size.height - 2.dp.toPx()), Offset(size.width - 20.dp.toPx(), size.height - 2.dp.toPx()), strokeWidth = stroke)
            drawLine(Vx.Ember, Offset(size.width - 2.dp.toPx(), size.height - 20.dp.toPx()), Offset(size.width - 2.dp.toPx(), size.height - length), strokeWidth = stroke)
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 15.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(62.dp).clip(RoundedCornerShape(19.dp))
                    .background(Vx.Panel)
                    .border(1.dp, Color(0xFF38383B), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                LibraryCategoryIcon(group.symbol, Modifier.size(38.dp))
            }
            Spacer(Modifier.height(8.dp))
            Mono(group.name, Vx.Ivory, 12, .1f, maxLines = 1)
            Spacer(Modifier.height(5.dp))
            Mono("$count APPLICATIONS", Vx.Dim, 9, .45f, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LeftAppLibrary(
    repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, onMenu: (AppInfo) -> Unit,
    onSettings: () -> Unit, onHidden: () -> Unit, onFolderLock: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var manageLibraryFolders by remember { mutableStateOf(false) }
    var openLibraryFolderId by remember { mutableStateOf<String?>(null) }
    var libraryFolders by remember { mutableStateOf(emptyList<VyomFolder>()) }
    var pendingLockedFolder by remember { mutableStateOf<String?>(null) }
    var folderUnlockPin by remember { mutableStateOf("") }
    var folderUnlockError by remember { mutableStateOf("") }
    var pendingLockedApp by remember { mutableStateOf<AppInfo?>(null) }
    var appUnlockPin by remember { mutableStateOf("") }
    var appUnlockError by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    LaunchedEffect(HomeSignal.tick, BranchProfiles.selected(ctx)) { libraryFolders = FolderStore.all(ctx) }
    val visibleApps = remember(apps, LP.hidden.toList()) {
        apps.filter { it.pkg !in LP.hidden }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
    }
    val grouped = remember(visibleApps) {
        libraryGroups.associate { group -> group.name to visibleApps.filter { appLibraryCategory(ctx, it) == group.name } }
    }
    val visibleGroups = remember(grouped, query) {
        libraryGroups.filter { group ->
            val members = grouped[group.name].orEmpty()
            members.isNotEmpty() && (query.isBlank() || group.name.contains(query.trim(), true) ||
                members.any { it.label.contains(query.trim(), true) || it.pkg.contains(query.trim(), true) })
        }
    }
    val folderApps = remember(grouped, selectedCategory, query) {
        (if (query.isNotBlank()) visibleApps else grouped[selectedCategory.orEmpty()].orEmpty()).filter { query.isBlank() ||
            it.label.contains(query.trim(), true) || it.pkg.contains(query.trim(), true) }
    }
    androidx.activity.compose.BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
        query = ""
    }
    Column(
        Modifier.fillMaxSize().background((if (LP.cLibrary != 0) Color(LP.cLibrary) else Vx.Graphite).copy(alpha = LP.libraryAlpha / 100f))
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectedCategory != null) {
                VxButton("‹", onClick = { selectedCategory = null; query = "" })
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Mono(selectedCategory ?: "APP LIBRARY", Vx.Ivory, 17, 2.2f)
                Mono(
                    if (selectedCategory == null) "${visibleApps.size} APPLICATIONS" else "${folderApps.size} APPLICATIONS",
                    Vx.Dim, 9, 1.2f,
                )
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(Vx.Panel)
                    .border(1.dp, Vx.Edge, CircleShape)
                    .clickable { onSettings() },
                contentAlignment = Alignment.Center,
            ) {
                Text("⚙", color = Vx.Ivory, fontSize = 21.sp)
            }
            Spacer(Modifier.width(8.dp))
            VxButton("×") { onClose() }
        }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(22.dp))
                .background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(22.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("⌕", Vx.Dim, 17)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isBlank()) Mono("Search all installed apps", Vx.Dim, 10)
                BasicTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    cursorBrush = SolidColor(Vx.Ember),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotBlank()) VxButton("×") { query = "" }
        }
    }
        Spacer(Modifier.height(12.dp))
        if (selectedCategory == null && query.isBlank()) {
            val userFolders = libraryFolders
            if (userFolders.isNotEmpty()) {
                FolderShortcuts(
                    repo, visibleApps, userFolders,
                    onOpen = { id ->
                        val locked = FolderLockStore.isLocked(ctx, id)
                        if (locked) { pendingLockedFolder = id; folderUnlockPin = ""; folderUnlockError = "" }
                        else { openLibraryFolderId = id; manageLibraryFolders = true }
                    },
                    onManage = { manageLibraryFolders = true },
                )
                Spacer(Modifier.height(8.dp))
            }
            if (visibleGroups.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Mono("NO CATEGORIES FOUND", Vx.Ivory, 12, 1.4f)
                        Mono("Try another app or category name.", Vx.Dim, 10)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(visibleGroups, key = { it.name }) { group ->
                        CategoryFolderCard(group, grouped[group.name].orEmpty().size) {
                            selectedCategory = group.name
                            query = ""
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp)
                                .clip(RoundedCornerShape(22.dp)).background(Vx.Panel)
                                .border(1.dp, Vx.Edge, RoundedCornerShape(22.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            VxButton("⚙ FOLDER LOCK", Modifier.fillMaxWidth()) { onFolderLock() }
                            VxButton("+ NEW FOLDER", Modifier.fillMaxWidth(), accent = true) { openLibraryFolderId = null; manageLibraryFolders = true }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                Mono("Swipe from left edge or tap the dock button to open", Vx.Dim, 8)
            }
        } else {
            if (query.isNotBlank()) {
                Mono("SEARCH RESULTS · ALL APPS", Vx.Dim, 9, 1f)
                Spacer(Modifier.height(5.dp))
            }
            if (folderApps.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Mono("NO APPS IN THIS CATEGORY", Vx.Dim, 11, 1f)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(LP.drawerCols),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 14.dp),
                ) {
                    items(when (LP.drawerSort) { 1 -> folderApps.reversed(); 2 -> folderApps.sortedBy { it.pkg }; else -> folderApps }, key = { it.pkg }) { app ->
                        val cardShape = RoundedCornerShape(20.dp)
                        Column(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 148.dp)
                                .clip(cardShape)
                                .background(Vx.Panel.copy(alpha = .62f))
                                .border(1.dp, Vx.Edge.copy(alpha = .65f), cardShape)
                                .combinedClickable(
                                    onClick = { if (app.pkg in LP.lockedApps) { pendingLockedApp = app; appUnlockPin = ""; appUnlockError = "" } else if (repo.launch(app.pkg)) onClose() else toast(ctx, "Cannot open ${app.label}") },
                                    onLongClick = { onMenu(app) },
                                )
                                .padding(horizontal = 10.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            AppIcon(repo, app.pkg, (62 * LP.libraryIconScale / 100).dp)
                            Spacer(Modifier.height(9.dp))
                            Text(
                                text = repo.label(app),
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
                }
            }
        }
    }

    if (pendingLockedApp != null) {
        val app = pendingLockedApp!!
        AlertDialog(onDismissRequest = { pendingLockedApp = null; appUnlockPin = ""; appUnlockError = "" }, containerColor = Vx.Panel,
            title = { Text("Unlock ${app.label}", color = Vx.Ivory) },
            text = { PinKeypad(value = appUnlockPin, onValueChange = { appUnlockPin = it; appUnlockError = "" }, title = "APP PROTECTED", subtitle = "Enter VYOM security PIN", error = appUnlockError, compact = true) },
            confirmButton = { TextButton(onClick = { if (VyomPinVault.verify(ctx, appUnlockPin)) { pendingLockedApp = null; appUnlockPin = ""; if (repo.launch(app.pkg)) onClose() else toast(ctx, "Cannot open ${app.label}") } else appUnlockError = "Incorrect PIN" }) { Text("UNLOCK", color = Color(0xFFB9B3AA)) } },
            dismissButton = { TextButton(onClick = { pendingLockedApp = null; appUnlockPin = "" }) { Text("CANCEL", color = Vx.Dim) } })
    }
    if (pendingLockedFolder != null) {
        AlertDialog(
            onDismissRequest = { pendingLockedFolder = null; folderUnlockPin = ""; folderUnlockError = "" },
            containerColor = Vx.Panel,
            title = { Text("Unlock folder", color = Vx.Ivory) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your AppLock security PIN to open this folder.", color = Vx.Dim)
                    PinKeypad(
                        value = folderUnlockPin,
                        onValueChange = { folderUnlockPin = it; folderUnlockError = "" },
                        title = "FOLDER PROTECTED",
                        subtitle = "Enter AppLock PIN to open",
                        error = folderUnlockError,
                        compact = true,
                    )
                }
            },
            confirmButton = { TextButton(onClick = {
                if (VyomPinVault.verify(ctx, folderUnlockPin)) { openLibraryFolderId = pendingLockedFolder; pendingLockedFolder = null; manageLibraryFolders = true; folderUnlockPin = "" }
                else folderUnlockError = "Incorrect PIN"
            }) { Text("UNLOCK", color = Color(0xFFB9B3AA)) } },
            dismissButton = { TextButton(onClick = { pendingLockedFolder = null; folderUnlockPin = "" }) { Text("CANCEL", color = Vx.Dim) } },
        )
    }
    if (manageLibraryFolders) {
        FolderManagerDialog(
            repo, visibleApps,
            onClose = { libraryFolders = FolderStore.all(ctx); manageLibraryFolders = false; openLibraryFolderId = null },
            initialFolderId = openLibraryFolderId,
            onFoldersChanged = { libraryFolders = it; HomeSignal.tick++ },
        )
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
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(24.dp)).padding(18.dp)) {
                Mono("AUTHENTICATION REQUIRED", Vx.Ivory, 13, 1.2f)
                Spacer(Modifier.height(8.dp))
                Mono(if (configured) "Enter your existing VYOM security PIN to open App Lock settings." else "Set up your VYOM security PIN in Private Library before using App Lock.", Vx.Dim, 11)
                if (configured) {
                    Spacer(Modifier.height(14.dp))
                    PinKeypad(value = pin, onValueChange = { pin = it; error = "" }, title = "VERIFY SECURITY PIN", subtitle = "App Lock settings access", error = error, maxDigits = VyomPinVault.length(ctx),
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

@Composable
fun FolderLockScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var folders by remember { mutableStateOf(FolderStore.allAcrossBranches(ctx)) }
    LaunchedEffect(HomeSignal.tick) { folders = FolderStore.allAcrossBranches(ctx) }
    var lockRefresh by remember { mutableIntStateOf(0) }
    BackHandler(enabled = true) { onClose() }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("FOLDER LOCK", Vx.Ivory, 18, 2f); Mono("APP LIBRARY FOLDER PROTECTION", Vx.Dim, 9, 1.2f) }
            VxButton("×") { onClose() }
        }
        Spacer(Modifier.height(12.dp))
        Mono("Protect folders independently. Locking a folder never locks the apps inside it, and unlocking a folder never changes App Lock.", Vx.Dim, 11)
        Spacer(Modifier.height(10.dp))
        VxButton("↻ REFRESH FOLDERS", Modifier.fillMaxWidth()) {
            folders = FolderStore.allAcrossBranches(ctx)
        }
        Spacer(Modifier.height(10.dp))
        if (folders.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Mono("CREATE A FOLDER IN APP LIBRARY TO PROTECT IT", Vx.Dim, 11, 1f) }
        } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            items(folders, key = { it.second.id }) { entry ->
                val branchName = entry.first
                val folder = entry.second
                val locked = remember(lockRefresh, folder.id) { FolderLockStore.isLocked(ctx, folder.id) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Vx.Panel).border(1.dp, Vx.Edge.copy(alpha = .6f), RoundedCornerShape(18.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(folder.icon, color = LocalAccent.current, fontSize = 23.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(folder.name, color = Vx.Ivory, style = TextStyle(fontSize = 13.sp))
                        Mono("$branchName · ${folder.packages.size} APPS", Vx.Dim, 8)
                        Mono(if (locked) "PIN REQUIRED" else "OPEN ACCESS", Vx.Dim, 9)
                    }
                    VxButton(if (locked) "UNLOCK" else "LOCK") {
                        FolderLockStore.setLocked(ctx, folder.id, !locked)
                        lockRefresh++
                    }
                }
            }
        }
        Mono("Folder Lock and App Lock are independent security controls.", Vx.Dim, 9)
    }
}

@Composable
fun PinKeypad(
    value: String,
    onValueChange: (String) -> Unit,
    title: String,
    subtitle: String,
    error: String = "",
    compact: Boolean = false,
    maxDigits: Int = 8,
    onBiometric: (() -> Unit)? = null,
) {
    val fingerprint = rememberFingerprint(onBiometric)
    val keys = listOf("1","2","3","4","5","6","7","8","9","finger","0","back")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(if (compact) 20.dp else 26.dp))
            .background(Vx.Panel)
            .border(1.dp, Vx.Edge, RoundedCornerShape(if (compact) 20.dp else 26.dp))
            .padding(if (compact) 12.dp else 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("✦", color = LocalAccent.current, fontSize = if (compact) 20.sp else 26.sp)
        Spacer(Modifier.height(5.dp))
        Text(title, color = Vx.Ivory, fontSize = if (compact) 11.sp else 13.sp,
            fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Vx.Dim, fontSize = 10.sp)
        Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(maxDigits) { i ->
                Box(
                    Modifier.size(if (compact) 9.dp else 11.dp).clip(CircleShape)
                        .background(if (i < value.length) LocalAccent.current else Vx.Edge)
                )
            }
        }
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = Color(0xFFFF8C82), fontSize = 10.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
        keys.chunked(3).forEach { rowKeys ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                rowKeys.forEach { key ->
                    val isAction = key == "finger" || key == "back"
                    if (key == "finger" && fingerprint == null) { Spacer(Modifier.weight(1f)); return@forEach }
                    Box(
                        Modifier.weight(1f).height(if (compact) 43.dp else 52.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (isAction) Vx.Ghost else Vx.Ghost)
                            .border(1.dp, if (isAction) Vx.Edge else Vx.Edge, RoundedCornerShape(15.dp))
                            .clickable {
                                when (key) {
                                    "back" -> if (value.isNotEmpty()) onValueChange(value.dropLast(1))
                                    "finger" -> fingerprint?.invoke()
                                    else -> if (value.length < maxDigits) onValueChange(value + key)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            when (key) { "finger" -> "◎"; "back" -> "⌫"; else -> key },
                            color = if (isAction) LocalAccent.current else Vx.Ivory,
                            fontSize = if (key == "finger" || key == "back") 18.sp else if (compact) 17.sp else 20.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun ProtectedAppLaunchDialog(repo: AppRepo, app: AppInfo, onDismiss: () -> Unit, onLaunched: () -> Unit) {
    val ctx = LocalContext.current
    var pin by remember(app.pkg) { mutableStateOf("") }
    var error by remember(app.pkg) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Vx.Panel,
        title = { Text("Unlock ${app.label}", color = Vx.Ivory) },
        text = { PinKeypad(value = pin, onValueChange = { pin = it; error = "" }, title = "APP PROTECTED", subtitle = "Enter your VYOM security PIN", error = error, compact = true, maxDigits = VyomPinVault.length(ctx),
            onBiometric = { if (repo.launch(app.pkg)) { onDismiss(); onLaunched() } else error = "Cannot open ${app.label}" }) },
        confirmButton = { TextButton(onClick = {
            if (VyomPinVault.verify(ctx, pin)) {
                if (repo.launch(app.pkg)) { onDismiss(); onLaunched() } else { error = "Cannot open ${app.label}" }
            } else error = "Incorrect PIN"
        }) { Text("UNLOCK", color = LocalAccent.current) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = Vx.Dim) } },
    )
}

/** Returns a function that shows the system fingerprint prompt, or null where there is none to offer. */
@Composable
private fun rememberFingerprint(onSuccess: (() -> Unit)?): (() -> Unit)? {
    val ctx = LocalContext.current
    val latest by androidx.compose.runtime.rememberUpdatedState(onSuccess)
    val strong = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
    val activity = remember(ctx) {
        generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<androidx.fragment.app.FragmentActivity>().firstOrNull()
    }
    val available = remember {
        androidx.biometric.BiometricManager.from(ctx).canAuthenticate(strong) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
    }
    if (onSuccess == null || activity == null || !available) return null
    return {
        val prompt = androidx.biometric.BiometricPrompt(
            activity, { command -> activity.runOnUiThread(command) },
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { latest?.invoke() }
            },
        )
        prompt.authenticate(
            androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                .setTitle("Verify it's you")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(strong)
                .build()
        )
    }
}
