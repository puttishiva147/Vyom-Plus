package com.shiva.vyomplus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * A quiet notification that tells the phone Vyom+ is in use, so that battery savers are less likely to close
 * it and take the lock screen and ball with it. It does no work of its own.
 */
class KeepAlive : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(ID, note())
        } catch (e: Exception) { Health.note(this, "keep alive", e); stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    private fun note(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Keep Vyom+ running", NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, Intent(this, com.shiva.vyomplus.launcher.HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Vyom+ is keeping your lock screen ready").setContentIntent(open).setOngoing(true).build()
    }

    companion object {
        private const val ID = 9
        private const val CHANNEL = "vyomplus_keep"

        private fun prefs(ctx: Context) = ctx.getSharedPreferences("vyomplus_keep", Context.MODE_PRIVATE)
        fun wanted(ctx: Context) = prefs(ctx).getBoolean("on", true)

        fun set(ctx: Context, on: Boolean) {
            prefs(ctx).edit().putBoolean("on", on).apply()
            if (on) sync(ctx) else ctx.stopService(Intent(ctx, KeepAlive::class.java))
        }

        /** Right after a restart the service is started first, so the phone has a running app to reconnect to. */
        fun afterRestart(ctx: Context) {
            if (!wanted(ctx)) return
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, KeepAlive::class.java)) }
            catch (e: Exception) { Health.note(ctx, "keep alive at restart", e) }
        }

        /** Runs only while there is something to keep alive. Refused starts are tried again next time. */
        fun sync(ctx: Context) {
            if (!wanted(ctx) || com.shiva.vyomplus.launcher.VyomPlusA11y.instance == null) return
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, KeepAlive::class.java)) }
            catch (e: Exception) { /* Android does not allow it from here; the home screen starts it */ }
        }
    }
}
