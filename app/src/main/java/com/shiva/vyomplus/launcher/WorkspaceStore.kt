package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The live home screen of the selected profile. One saved layout per profile. */
object WorkspaceStore {
    private lateinit var sp: SharedPreferences
    private var profile = 0

    var layout by mutableStateOf(Layout(4, 5)); private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vyomplus_workspace", Context.MODE_PRIVATE)

    /** Loads the selected profile, building it from the pre-grid settings the first time. */
    fun load(ctx: Context) {
        sp = prefs(ctx)
        profile = BranchProfiles.selected(ctx)
        val saved = sp.getString("layout_$profile", null)?.let(Layout::decode)
        layout = saved ?: migrate(ctx)
        update(layout.regrid(LP.cols, LP.rows))
    }

    private fun migrate(ctx: Context): Layout {
        val old = ctx.getSharedPreferences("vyomplus_launcher", Context.MODE_PRIVATE)
        val branches = ctx.getSharedPreferences("vyomplus_branches", Context.MODE_PRIVATE)
        fun list(key: String): List<String> {
            val raw = branches.getString("b${profile}_$key", null) ?: if (profile == 0 || profile == BranchProfiles.selected(ctx)) old.getString(key, "") else ""
            return raw.orEmpty().split("|").filter { it.isNotEmpty() }
        }
        var l = Layout(LP.cols, LP.rows)
        FolderStore.all(ctx, profile).forEach { l = l.add(ItemType.FOLDER, it.id, from = 0) }
        list("pins").forEach { l = l.add(ItemType.APP, it, from = 0) }
        list("widgets").forEach { l = l.add(ItemType.WIDGET, it, l.cols, 2, from = 0) }
        return l
    }

    fun update(next: Layout?) {
        if (next == null) return
        layout = next
        sp.edit().putString("layout_$profile", next.encode()).apply()
    }

    fun addApp(pkg: String, page: Int = layout.home) {
        if (!layout.contains(ItemType.APP, pkg)) update(layout.add(ItemType.APP, pkg, from = page))
    }
    fun removeApp(pkg: String) = update(layout.removeRef(ItemType.APP, pkg))

    /** Widget ids referenced by any profile, so none is released while still in use. */
    fun widgetIds(): List<Int> = (0..2).flatMap { i ->
        val l = if (i == profile) layout else sp.getString("layout_$i", null)?.let(Layout::decode)
        l?.items?.filter { it.type == ItemType.WIDGET }?.mapNotNull { it.ref.toIntOrNull() }.orEmpty()
    }

    /** Removes an uninstalled app from every profile. */
    fun forgetPackage(pkg: String) {
        for (i in 0..2) {
            if (i == profile) continue
            val l = sp.getString("layout_$i", null)?.let(Layout::decode) ?: continue
            sp.edit().putString("layout_$i", l.removeRef(ItemType.APP, pkg).encode()).apply()
        }
        removeApp(pkg)
    }
}
