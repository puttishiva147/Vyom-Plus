package com.shiva.vyomplus.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context

/** Hosts real Android widgets (clock, weather, calendar, music... from any installed app). */
class WidgetController(private val ctx: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(ctx)
    val host = AppWidgetHost(ctx, 0x5679)

    fun providers(): List<AppWidgetProviderInfo> =
        manager.installedProviders.sortedBy { it.loadLabel(ctx.packageManager).lowercase() }

    fun label(p: AppWidgetProviderInfo): String = p.loadLabel(ctx.packageManager)

    fun appLabel(p: AppWidgetProviderInfo): String = try {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p.provider.packageName, 0)).toString()
    } catch (e: Exception) { p.provider.packageName }

    /** Removes widgets whose provider app was uninstalled. */
    fun prune() {
        LP.widgetIds.toList().forEach { if (manager.getAppWidgetInfo(it) == null) { host.deleteAppWidgetId(it); LP.removeWidget(it) } }
    }
}
