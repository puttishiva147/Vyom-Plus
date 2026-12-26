package com.shiva.vyomplus.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import kotlin.math.ceil

const val WIDGET_HOST_ID = 0x5679

/** Hosts real Android widgets (clock, weather, calendar, music... from any installed app). */
class WidgetController(private val ctx: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(ctx)
    val host = AppWidgetHost(ctx, WIDGET_HOST_ID)

    fun providers(): List<AppWidgetProviderInfo> =
        manager.installedProviders.sortedBy { label(it).lowercase() }

    fun label(p: AppWidgetProviderInfo): String = p.loadLabel(ctx.packageManager)

    fun appLabel(p: AppWidgetProviderInfo): String = try {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p.provider.packageName, 0)).toString()
    } catch (e: Exception) { p.provider.packageName }

    /** Cells needed for a size the provider states in pixels. */
    private fun span(px: Int, cellPx: Float, max: Int) =
        if (cellPx <= 0f) 1 else ceil(px / cellPx).toInt().coerceIn(1, max)

    fun defaultSpan(p: AppWidgetProviderInfo, cellW: Float, cellH: Float): Pair<Int, Int> =
        span(p.minWidth, cellW, LP.cols) to span(p.minHeight, cellH, LP.rows)

    /** The smallest span the provider allows while resizing. */
    fun minSpan(p: AppWidgetProviderInfo, cellW: Float, cellH: Float): Pair<Int, Int> {
        val w = if (p.minResizeWidth in 1..p.minWidth) p.minResizeWidth else p.minWidth
        val h = if (p.minResizeHeight in 1..p.minHeight) p.minResizeHeight else p.minHeight
        return span(w, cellW, LP.cols) to span(h, cellH, LP.rows)
    }

    /** Releases widgets whose provider app was uninstalled, in the visible profile. */
    fun prune() {
        WorkspaceStore.layout.items.filter { it.type == ItemType.WIDGET }.forEach {
            val id = it.ref.toIntOrNull() ?: return@forEach
            if (manager.getAppWidgetInfo(id) == null) {
                host.deleteAppWidgetId(id)
                WorkspaceStore.update(WorkspaceStore.layout.remove(it.id))
            }
        }
    }

    fun release(ref: String) { ref.toIntOrNull()?.let { host.deleteAppWidgetId(it) } }
}
