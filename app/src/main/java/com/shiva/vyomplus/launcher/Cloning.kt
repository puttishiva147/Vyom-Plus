package com.shiva.vyomplus.launcher

/*
 * App cloning uses an Android managed ("work") profile with Vyom+ as its owner. Android itself keeps the
 * second copy's data, accounts and storage separate. One profile means at most one clone per app.
 */

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.widget.Toast
import java.io.File

/* An app in another profile is written "package@@serial" wherever the launcher stores a package name. */
private const val MARK = "@@"
fun isCloneKey(key: String) = MARK in key
fun realPackage(key: String) = key.substringBefore(MARK)
fun cloneKey(ctx: Context, pkg: String, user: UserHandle) =
    "$pkg$MARK${ctx.getSystemService(UserManager::class.java).getSerialNumberForUser(user)}"
fun userOfKey(ctx: Context, key: String): UserHandle? = key.substringAfter(MARK, "").toLongOrNull()
    ?.let { ctx.getSystemService(UserManager::class.java).getUserForSerialNumber(it) }
fun activityOfKey(ctx: Context, key: String): LauncherActivityInfo? {
    val user = userOfKey(ctx, key) ?: return null
    return try { ctx.getSystemService(LauncherApps::class.java).getActivityList(realPackage(key), user).firstOrNull() }
    catch (_: Exception) { null }
}

object Cloning {
    const val ACTION_AGENT = "com.shiva.vyomplus.CLONE_AGENT"

    fun admin(ctx: Context) = ComponentName(ctx, CloneAdminReceiver::class.java)
    private fun policy(ctx: Context) = ctx.getSystemService(DevicePolicyManager::class.java)
    private fun agentIntent() = Intent(ACTION_AGENT).addCategory(Intent.CATEGORY_DEFAULT)

    /** True once the clone space exists and can be reached from here. */
    fun ready(ctx: Context) = ctx.packageManager.queryIntentActivities(agentIntent(), 0).isNotEmpty()

    fun canSetUp(ctx: Context) = try {
        policy(ctx).isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
    } catch (_: Exception) { false }

    fun setUpIntent(ctx: Context): Intent = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
        .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, admin(ctx))
        .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)
        // Android 13 and later otherwise hand the setup to the phone's "Device Policy" company app, which is
        // meant for employers and stops with "Something went wrong, contact your IT admin". This keeps it
        // inside Android itself.
        .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_ALLOW_OFFLINE, true)

    /** What is needed to tell why a phone refused. Copied by the person; never sent anywhere. */
    fun report(ctx: Context, result: String): String {
        val users = ctx.getSystemService(UserManager::class.java)
        val rolePolicy = try {
            val info = ctx.packageManager.getApplicationInfo("com.google.android.apps.work.clouddpc", 0)
            if (info.enabled) "installed" else "disabled"
        } catch (_: Exception) { "not installed" }
        return "Vyom+ cloning report\n" +
            "Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), build ${Build.DISPLAY}\n" +
            "Android allows a new work profile: ${canSetUp(ctx)}\n" +
            "Profiles on this phone: ${users.userProfiles.size}\n" +
            "Clone space ready: ${ready(ctx)}\n" +
            "Android Device Policy app: $rolePolicy\n" +
            "Last setup result: $result"
    }

    private fun send(ctx: Context, intent: Intent) {
        try { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { toast(ctx, "The clone space is not reachable. Check that it is turned on.") }
    }

    fun clone(ctx: Context, pkg: String) {
        if (!ready(ctx)) { toast(ctx, "First set up cloning in Settings, App management"); return }
        val info = try { ctx.packageManager.getApplicationInfo(pkg, 0) } catch (_: Exception) { toast(ctx, "App not found"); return }
        val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val paths = listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty()
        send(ctx, agentIntent().putExtra("op", "install").putExtra("pkg", pkg)
            .putExtra("label", info.loadLabel(ctx.packageManager).toString())
            .putExtra("system", system).putExtra("paths", paths.toTypedArray()))
    }

    fun remove(ctx: Context, key: String) =
        send(ctx, agentIntent().putExtra("op", "uninstall").putExtra("pkg", realPackage(key)))

    fun removeAll(ctx: Context) = send(ctx, agentIntent().putExtra("op", "wipe"))

    /** Runs at every process start, in both profiles. */
    fun onAppStart(ctx: Context) {
        try {
            if (policy(ctx).isProfileOwnerApp(ctx.packageName)) finishSetUp(ctx)
            // Outside the clone space the agent must not answer, or it would compete with the forwarder.
            else setEnabled(ctx, CloneAgentActivity::class.java, false)
        } catch (_: Exception) { }
    }

    /** Only does anything inside the profile Vyom+ owns. */
    fun finishSetUp(ctx: Context) {
        val dpm = policy(ctx)
        if (!dpm.isProfileOwnerApp(ctx.packageName)) return
        val admin = admin(ctx)
        dpm.setProfileName(admin, "Vyom+ Clones")
        dpm.clearCrossProfileIntentFilters(admin)
        dpm.addCrossProfileIntentFilter(
            admin, IntentFilter(ACTION_AGENT).apply { addCategory(Intent.CATEGORY_DEFAULT) },
            // The name reads backwards: this is the direction "asked in the parent, answered in the clone space".
            DevicePolicyManager.FLAG_MANAGED_CAN_ACCESS_PARENT,
        )
        dpm.clearUserRestriction(admin, UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        dpm.setProfileEnabled(admin)
        // The app may have started before it owned the profile, which switches the agent off; turn it on again.
        setEnabled(ctx, CloneAgentActivity::class.java, true)
        // The clone space needs no second launcher.
        setEnabled(ctx, HomeActivity::class.java, false)
    }

    private fun setEnabled(ctx: Context, component: Class<*>, enabled: Boolean) {
        val name = ComponentName(ctx, component)
        val wanted = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (ctx.packageManager.getComponentEnabledSetting(name) != wanted) {
            ctx.packageManager.setComponentEnabledSetting(name, wanted, PackageManager.DONT_KILL_APP)
        }
    }

    /** Apps living in other profiles: clones, and any work or dual apps the phone already has. */
    fun otherProfileApps(ctx: Context): List<AppInfo> = try {
        val launcher = ctx.getSystemService(LauncherApps::class.java)
        launcher.profiles.filter { it != Process.myUserHandle() }.flatMap { user ->
            val ours = Build.VERSION.SDK_INT >= 26 && try { launcher.isPackageEnabled(ctx.packageName, user) } catch (_: Exception) { false }
            launcher.getActivityList(null, user)
                .filter { it.applicationInfo.packageName != ctx.packageName }
                .distinctBy { it.applicationInfo.packageName }
                .map { AppInfo(cloneKey(ctx, it.applicationInfo.packageName, user), "${it.label} (${if (ours) "Clone" else "Work"})") }
        }
    } catch (_: Exception) { emptyList() }
}

/** An update is delivered to every profile, so it repairs a clone space that was left half set up. */
class CloneRepairReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Cloning.onAppStart(context)
}

class CloneAdminReceiver : DeviceAdminReceiver() {
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) = Cloning.finishSetUp(context)
}

/** Android opens this inside the new profile when provisioning succeeds. */
class CloneSetupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { Cloning.finishSetUp(this); Toast.makeText(this, "Clone space is ready", Toast.LENGTH_LONG).show() }
        catch (e: Exception) { Toast.makeText(this, "Clone setup failed: ${e.message}", Toast.LENGTH_LONG).show() }
        finish()
    }
}

/**
 * Runs inside the clone space. Any app could send it a request, so it always asks the user first, and it
 * only installs APKs of apps that are already installed on this phone.
 */
class CloneAgentActivity : Activity() {
    private val ALLOW_INSTALLS = 7
    private var session = -1
    private var receiver: BroadcastReceiver? = null
    private val statusAction = "com.shiva.vyomplus.CLONE_STATUS"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (!dpm.isProfileOwnerApp(packageName)) { finish(); return }
        if (savedInstanceState != null) { finish(); return }
        val pkg = intent.getStringExtra("pkg").orEmpty()
        val label = intent.getStringExtra("label") ?: pkg
        when (intent.getStringExtra("op")) {
            "install" -> ask("Clone $label?", "Package: $pkg\n\nA second, separate copy is installed in the clone space. It starts signed out, with its own data.") { install(pkg) }
            "uninstall" -> ask("Remove the clone of $pkg?", "The clone and its data are deleted. The original app is not touched.") { uninstall(pkg) }
            "wipe" -> ask("Delete the whole clone space?", "Every cloned app and its data are deleted. Original apps are not touched.") {
                try { dpm.wipeData(0) } catch (e: Exception) { done("Could not delete: ${e.message}") }
            }
            else -> finish()
        }
    }

    private fun ask(title: String, message: String, action: () -> Unit) {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title).setMessage(message)
            .setPositiveButton("Continue") { _, _ -> action() }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun done(message: String) {
        if (message == "Done" || message == "Cloned" || message == "Clone removed") {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            finish()
        } else if (!isFinishing) AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Cloning did not work").setMessage(message)
            .setPositiveButton("OK") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun install(pkg: String) {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val admin = Cloning.admin(this)
        if (intent.getBooleanExtra("system", false)) {
            try {
                dpm.enableSystemApp(admin, pkg)
                dpm.setApplicationHidden(admin, pkg, false)
                done("Cloned")
            } catch (e: Exception) { done("Android does not allow cloning this app") }
            return
        }
        val paths = intent.getStringArrayExtra("paths").orEmpty()
        val genuine = paths.isNotEmpty() && paths.all { File(it).canonicalPath.startsWith("/data/app/") && it.endsWith(".apk") } &&
            packageManager.getPackageArchiveInfo(paths[0], 0)?.packageName == pkg
        if (!genuine) { done("This app cannot be cloned"); return }
        // The clone space has its own "install unknown apps" switch, and copying an app needs it.
        if (!packageManager.canRequestPackageInstalls()) {
            ask("One permission first", "Android needs you to allow Vyom+ to install apps in the clone space. On the next screen turn on \"Allow from this source\", then go back.") { openInstallPermission() }
            return
        }
        Toast.makeText(this, "Copying the app…", Toast.LENGTH_SHORT).show()
        val sender = listen()
        Thread {
            try {
                val installer = packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(pkg) }
                session = installer.createSession(params)
                installer.openSession(session).use { open ->
                    paths.forEachIndexed { i, path ->
                        val file = File(path)
                        file.inputStream().use { input ->
                            open.openWrite("part$i.apk", 0, file.length()).use { out -> input.copyTo(out); open.fsync(out) }
                        }
                    }
                    open.commit(sender)
                }
            } catch (e: Exception) { runOnUiThread { done("Clone failed: ${e.message}") } }
        }.start()
    }

    private fun openInstallPermission() {
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")), ALLOW_INSTALLS)
        } catch (e: Exception) { done("Open the phone's Settings, search \"Install unknown apps\", and allow the Vyom+ that carries the work badge. Then clone again.") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != ALLOW_INSTALLS) return
        if (packageManager.canRequestPackageInstalls()) install(intent.getStringExtra("pkg").orEmpty())
        else done("Installing was not allowed, so the app was not cloned. Clone it again to try once more.")
    }

    private fun uninstall(pkg: String) {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            if (info.flags and ApplicationInfo.FLAG_SYSTEM != 0) {
                dpm.setApplicationHidden(Cloning.admin(this), pkg, true)
                done("Clone removed")
            } else packageManager.packageInstaller.uninstall(pkg, listen())
        } catch (e: Exception) { done("Could not remove this clone") }
    }

    private fun listen(): android.content.IntentSender {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, result: Intent) {
                if (session >= 0 && result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, session) != session) return
                when (result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        result.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { startActivity(it) }
                    }
                    PackageInstaller.STATUS_SUCCESS -> done("Done")
                    else -> done("Android refused: ${result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()}")
                }
            }
        }
        receiver = r
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, IntentFilter(statusAction), Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(r, IntentFilter(statusAction))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(this, 0, Intent(statusAction).setPackage(packageName), flags).intentSender
    }

    override fun onDestroy() {
        receiver?.let { try { unregisterReceiver(it) } catch (_: Exception) { } }
        super.onDestroy()
    }
}
