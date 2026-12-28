package com.shiva.vyomplus

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.shiva.vyomplus.launcher.VyomPlusA11y
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Why Vyom+ stopped, kept on this phone so it can be looked at. Nothing is sent anywhere; the report is only
 * copied when the person asks for it.
 */
object Health {
    private fun file(ctx: Context) = File(ctx.filesDir, "problems.txt")
    private fun stamp(time: Long) = SimpleDateFormat("d MMM HH:mm", Locale.US).format(Date(time))

    fun note(ctx: Context, where: String, error: Throwable) {
        try {
            // Error type and code position only: messages can contain names or text from the phone.
            val trace = generateSequence(error) { it.cause }.take(3).joinToString("\n") { e ->
                e.javaClass.name + "\n" + e.stackTrace.take(14).joinToString("\n") { "  at $it" }
            }
            val old = file(ctx).takeIf { it.exists() }?.readText().orEmpty()
            file(ctx).writeText(("${stamp(System.currentTimeMillis())} $where\n$trace\n\n$old").take(12_000))
        } catch (e: Exception) {
            // recording a problem must never cause one
        }
    }

    private var lastParts = ""

    /** The internal names of what the phone's lock screen showed; names of parts, never any text on them. */
    fun lockParts(ctx: Context, names: Collection<String>) {
        val text = names.take(60).joinToString(", ")
        if (text.isEmpty() || text == lastParts) return
        lastParts = text
        try { File(ctx.filesDir, "lockparts.txt").writeText(text) } catch (e: Exception) {}
    }

    fun watch(ctx: Context) {
        val app = ctx.applicationContext
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            note(app, "crash", error)
            before?.uncaughtException(thread, error)
        }
    }

    /** The last few times Android says the app's process ended, then any crashes Vyom+ noted itself. */
    fun report(ctx: Context): String {
        val ends = if (Build.VERSION.SDK_INT >= 30) {
            ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 8).joinToString("\n") {
                val why = when (it.reason) {
                    ApplicationExitInfo.REASON_CRASH -> "crashed"
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "crashed (native)"
                    ApplicationExitInfo.REASON_ANR -> "froze"
                    ApplicationExitInfo.REASON_LOW_MEMORY -> "closed for memory"
                    ApplicationExitInfo.REASON_USER_REQUESTED -> "force stopped"
                    ApplicationExitInfo.REASON_SIGNALED -> "killed by the system"
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "closed for using too much"
                    ApplicationExitInfo.REASON_OTHER -> "closed by the system"
                    else -> "reason ${it.reason}"
                }
                "${stamp(it.timestamp)} $why ${it.description.orEmpty()}".trim()
            }
        } else ""
        val crashes = file(ctx).takeIf { it.exists() }?.readText().orEmpty()
        val parts = File(ctx.filesDir, "lockparts.txt").takeIf { it.exists() }?.readText().orEmpty()
            .let { if (it.isEmpty()) "" else "\n\nLock screen parts: $it" }
        return "Vyom+ ${ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n\n$ends\n\n$crashes$parts".trim()
    }

    /** Switched on in Android's settings but not running: the phone stopped it. */
    fun navigationStopped(ctx: Context): Boolean {
        if (VyomPlusA11y.instance != null) return false
        val on = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val mine = ComponentName(ctx, VyomPlusA11y::class.java)
        return on.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }
}
