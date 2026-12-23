package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Optional accessibility service. It does NOT read the screen (canRetrieveWindowContent=false); it only
 * performs the system "global actions" that a normal app is not allowed to trigger.
 */
class VyomPlusA11y : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        enabled.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        enabled.value = false
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile var instance: VyomPlusA11y? = null
        val enabled = MutableStateFlow(false)
        fun act(action: Int): Boolean = instance?.performGlobalAction(action) ?: false
    }
}

/** Package-level unread notification counts consumed by launcher icon badges. No notification text is read. */
object NotifCounts {
    val counts = MutableStateFlow<Map<String, Int>>(emptyMap())

    internal fun aggregate(active: Array<StatusBarNotification>?): Map<String, Int> {
        val result = HashMap<String, Int>()
        active.orEmpty().forEach { sbn ->
            val pkg = sbn.packageName
            if (pkg.isNullOrBlank() || sbn.isOngoing) return@forEach
            result[pkg] = (result[pkg] ?: 0) + 1
        }
        return result
    }

    internal fun publish(active: Array<StatusBarNotification>?) {
        val next = try {
            aggregate(active)
        } catch (_: RuntimeException) {
            // Android can invalidate the active-notification snapshot while the listener is reconnecting.
            return
        }
        if (counts.value != next) counts.value = next
    }
}

/**
 * Optional notification listener for app-icon dots.
 *
 * The previous implementation queried activeNotifications synchronously from each binder callback.
 * On some Android/OEM builds that snapshot can be unavailable while the listener is connecting or
 * being torn down. Coalesce callbacks onto the main looper, guard the platform snapshot, and publish
 * only changed counts so badge recomposition remains small and predictable.
 */
class NotifListener : NotificationListenerService() {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var destroyed = false

    private val refreshTask = Runnable {
        if (destroyed) return@Runnable
        val snapshot = try {
            activeNotifications
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        NotifCounts.publish(snapshot)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        scheduleRefresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        scheduleRefresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        scheduleRefresh()
    }

    override fun onListenerDisconnected() {
        mainHandler.removeCallbacks(refreshTask)
        NotifCounts.counts.value = emptyMap()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        destroyed = true
        mainHandler.removeCallbacks(refreshTask)
        NotifCounts.counts.value = emptyMap()
        super.onDestroy()
    }

    private fun scheduleRefresh() {
        if (destroyed) return
        mainHandler.removeCallbacks(refreshTask)
        mainHandler.postDelayed(refreshTask, 80L)
    }
}
