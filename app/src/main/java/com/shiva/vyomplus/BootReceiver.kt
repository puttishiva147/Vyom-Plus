package com.shiva.vyomplus

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.shiva.vyomplus.launcher.LP
import com.shiva.vyomplus.launcher.LockStore
import com.shiva.vyomplus.launcher.VyomPlusA11y

/**
 * After a restart or an update: wakes Vyom+ so the phone can reconnect its navigation service, and says so if
 * the phone did not. Android gives an app no way to switch that service on by itself.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        // Hands-free voice comes back by itself where Android allows it, and otherwise asks to be opened.
        try {
            if (WakeService.wanted(app) && (android.os.Build.VERSION.SDK_INT >= 34 || !WakeService.start(app))) Notifier.post(
                app, 12, "Hands-free voice is off", "Tap to switch it on again.",
                PendingIntent.getActivity(app, 12, Intent(app, ConnectActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
        } catch (e: Exception) { Health.note(app, "boot voice", e) }
        try {
            if (!LP.orb && !LockStore.enabled(app)) return
            KeepAlive.afterRestart(app)
            val result = goAsync()
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    if (VyomPlusA11y.instance == null) Notifier.post(
                        app, 11, "Assistive ball and lock screen are off",
                        "Tap, then turn Vyom+ Navigation off and on again.",
                        PendingIntent.getActivity(app, 11, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), PendingIntent.FLAG_IMMUTABLE),
                    )
                } catch (e: Exception) { Health.note(app, "boot", e) }
                result.finish()
            }, 8000)
        } catch (e: Exception) { Health.note(app, "boot", e) }
    }
}
