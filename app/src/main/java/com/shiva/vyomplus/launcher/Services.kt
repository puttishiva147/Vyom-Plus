package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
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

object NotifCounts {
    val counts = MutableStateFlow<Map<String, Int>>(emptyMap())
}

/** Optional: lets the home screen show unread-notification dots on app icons. Counts only; text is never read or stored. */
class NotifListener : NotificationListenerService() {
    override fun onListenerConnected() { refresh() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { refresh() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { refresh() }
    override fun onListenerDisconnected() { NotifCounts.counts.value = emptyMap() }

    private fun refresh() {
        val m = HashMap<String, Int>()
        try {
            activeNotifications?.forEach { if (!it.isOngoing) m[it.packageName] = (m[it.packageName] ?: 0) + 1 }
        } catch (e: Exception) {
            // service not ready
        }
        NotifCounts.counts.value = m
    }
}
