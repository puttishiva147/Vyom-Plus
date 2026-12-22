from pathlib import Path
import sys

root = Path(sys.argv[1])
panels = root / "app/src/main/java/com/shiva/vyomplus/launcher/Panels.kt"
home = root / "app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt"
gradle = root / "app/build.gradle.kts"
s = panels.read_text()

def replace_once(source, old, new, label):
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one anchor, found {count}")
    return source.replace(old, new, 1)

if "private fun AppLockAuthenticationScreen(" not in s:
    s = s.replace("import androidx.compose.material3.Slider\n",
                  "import androidx.compose.material3.Slider\nimport androidx.compose.ui.window.Dialog\nimport androidx.compose.ui.window.DialogProperties\n")
    s = s.replace("import androidx.compose.ui.platform.LocalContext\n",
                  "import androidx.compose.ui.platform.LocalContext\nimport androidx.fragment.app.FragmentActivity\n")
    s = replace_once(s,
        '    var settingsQuery by remember { mutableStateOf("") }\n',
        '    var settingsQuery by remember { mutableStateOf("") }\n    var appLockAuthorized by remember { mutableStateOf(false) }\n    var showAppLockAuthentication by remember { mutableStateOf(false) }\n',
        "App Lock auth state")
    old = '''            Section("APP LOCK") {
                Mono("Lock selected apps without hiding them. Locked apps remain visible in the App Library. App Lock currently uses the existing Vyom security PIN.", Vx.Dim, 11)
                apps.sortedBy { it.label.lowercase() }.forEach { app ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mono(app.label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                        VxButton(if (app.pkg in LP.lockedApps) "UNLOCK" else "LOCK") {
                            if (!VyomPinVault.configured(ctx)) toast(ctx, "Set a Private Space PIN first") else LP.toggleAppLock(app.pkg)
                        }
                    }
                }
            }'''
    new = '''            Section("APP LOCK") {
                Mono("Individual application protection. Locked apps remain visible in the App Library.", Vx.Dim, 11)
                if (!appLockAuthorized) {
                    VxButton("OPEN APP LOCK SETTINGS", Modifier.fillMaxWidth(), accent = true) {
                        if (!VyomPinVault.configured(ctx)) toast(ctx, "Create your VYOM security PIN in Private Space first")
                        else showAppLockAuthentication = true
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Mono("AUTHENTICATED · APP LOCK SETTINGS", Vx.Dim, 9, 1f, Modifier.weight(1f))
                        VxButton("LOCK SETTINGS") { appLockAuthorized = false }
                    }
                    apps.sortedBy { it.label.lowercase() }.forEach { app ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Mono(app.label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                            VxButton(if (app.pkg in LP.lockedApps) "UNLOCK" else "LOCK") { LP.toggleAppLock(app.pkg) }
                        }
                    }
                }
            }'''
    s = replace_once(s, old, new, "App Lock settings gate")
    tail = '''        }
    }
}'''
    if not s.rstrip().endswith(tail):
        raise SystemExit("SettingsScreen closing anchor not found")
    s = s.rstrip()[:-len(tail)] + '''        }
    }
    if (showAppLockAuthentication) {
        Dialog(
            onDismissRequest = { showAppLockAuthentication = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            AppLockAuthenticationScreen(
                onAuthenticated = { appLockAuthorized = true; showAppLockAuthentication = false },
                onClose = { showAppLockAuthentication = false },
            )
        }
    }
}'''
    s += r"""

@Composable
private fun AppLockAuthenticationScreen(onAuthenticated: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val prefs = remember { ctx.getSharedPreferences("vyomplus_security", Context.MODE_PRIVATE) }
    val savedLength = remember { prefs.getInt("pin_length", 0) }
    val biometricAvailable = remember {
        androidx.biometric.BiometricManager.from(ctx).canAuthenticate(
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
        ) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
    }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val targetLength = if (savedLength in 4..8) savedLength else 4
    val slotCount = if (savedLength in 4..8) targetLength else maxOf(targetLength, pin.length)
    val accent = LocalAccent.current

    fun authenticateFingerprint() {
        if (!biometricAvailable || activity == null) {
            error = "Fingerprint authentication is unavailable. Use your security PIN."
            return
        }
        val executor = java.util.concurrent.Executor { command -> activity.runOnUiThread(command) }
        val prompt = androidx.biometric.BiometricPrompt(
            activity, executor,
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { onAuthenticated() }
                override fun onAuthenticationError(code: Int, message: CharSequence) { error = message.toString() }
                override fun onAuthenticationFailed() { error = "Fingerprint not recognised. Try again." }
            },
        )
        val info = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
            .setTitle("Verify VYOM security")
            .setSubtitle("Use your enrolled fingerprint to open App Lock settings")
            .setNegativeButtonText("USE PIN")
            .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info)
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Mono("APP LOCK", Vx.Ivory, 19, 3f)
                Mono("INDIVIDUAL APPLICATION PROTECTION", Vx.Dim, 9, 1.5f)
            }
            VxButton("×") { onClose() }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF090909)).border(1.dp, Vx.Edge, RoundedCornerShape(28.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Mono("AUTHENTICATION REQUIRED", Vx.Ivory, 14, 1.5f)
            Mono("Enter your existing VYOM security PIN to open App Lock settings.", Vx.Dim, 11)
            Column(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(26.dp))
                    .border(1.dp, Vx.Edge, RoundedCornerShape(26.dp)).padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(6.dp))
                Mono("✦", Vx.Ivory, 26)
                Mono("VERIFY SECURITY PIN", Vx.Ivory, 15, 2f)
                Mono(if (savedLength in 4..8) "Enter your $targetLength-digit security PIN" else "Enter your existing security PIN", Vx.Dim, 11)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                    repeat(slotCount.coerceIn(4, 8)) { index ->
                        Box(Modifier.padding(horizontal = 5.dp).size(12.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (index < pin.length) accent else Vx.Ivory.copy(alpha = .9f)))
                    }
                }
                if (error.isNotBlank()) Text(error, color = Color(0xFFFF8C82), fontSize = 11.sp)
                val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("fingerprint", "0", "delete"))
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { key ->
                            Box(
                                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFF171719)).border(1.dp, Vx.Edge, RoundedCornerShape(18.dp))
                                    .clickable {
                                        when (key) {
                                            "delete" -> { pin = pin.dropLast(1); error = "" }
                                            "fingerprint" -> authenticateFingerprint()
                                            else -> {
                                                val maxDigits = if (savedLength in 4..8) targetLength else 8
                                                if (pin.length < maxDigits) { pin += key; error = "" }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                when (key) {
                                    "fingerprint" -> Mono(if (biometricAvailable) "◎" else "·", if (biometricAvailable) accent else Vx.Dim, 21)
                                    "delete" -> Mono("⌫", Vx.Ivory, 22)
                                    else -> Mono(key, Vx.Ivory, 22)
                                }
                            }
                        }
                    }
                }
                if (biometricAvailable) {
                    VxButton("USE FINGERPRINT", Modifier.fillMaxWidth()) { authenticateFingerprint() }
                } else {
                    Mono("Fingerprint is not enrolled or unavailable on this device. PIN remains available.", Vx.Dim, 9)
                }
            }
            VxButton("VERIFY & CONTINUE", Modifier.fillMaxWidth(), accent = true) {
                val validLength = if (savedLength in 4..8) pin.length == targetLength else pin.length in 4..8
                if (!validLength) {
                    error = if (savedLength in 4..8) "Enter all $targetLength digits." else "Enter your complete 4–8 digit PIN."
                } else if (VyomPinVault.verify(ctx, pin)) {
                    if (savedLength !in 4..8) prefs.edit().putInt("pin_length", pin.length).apply()
                    onAuthenticated()
                } else {
                    error = "Incorrect PIN."
                    pin = ""
                }
            }
        }
    }
}
"""
    panels.write_text(s)

h = home.read_text()
old = '''        prefs(ctx).edit().putString("pin_salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP)).putString("pin_hash", android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)).apply()'''
new = '''        prefs(ctx).edit()
            .putString("pin_salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            .putString("pin_hash", android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP))
            .putInt("pin_length", pin.length)
            .apply()'''
if ".putInt(\"pin_length\", pin.length)" not in h:
    h = replace_once(h, old, new, "Persist security PIN length")
    home.write_text(h)

g = gradle.read_text()
if 'versionName = "0.4.2"' in g:
    g = g.replace('versionCode = 15', 'versionCode = 16').replace('versionName = "0.4.2"', 'versionName = "0.4.3"')
    gradle.write_text(g)
print("App Lock PIN-length and biometric authentication patch applied.")
