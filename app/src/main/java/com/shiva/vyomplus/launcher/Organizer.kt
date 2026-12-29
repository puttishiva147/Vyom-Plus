package com.shiva.vyomplus.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Three isolated launcher branches. Each branch keeps its own home layout and appearance. */
object BranchProfiles {
    private const val PREF = "vyomplus_branches"
    private const val SELECTED = "selected"
    private val defaultNames = listOf("BRANCH 1", "BRANCH 2", "BRANCH 3")
    fun names(ctx: Context): List<String> {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return defaultNames.indices.map { i -> p.getString("branch_name_$i", defaultNames[i]) ?: defaultNames[i] }
    }
    fun rename(ctx: Context, branch: Int, name: String) {
        if (branch in 0..2 && name.isNotBlank()) ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("branch_name_$branch", name.trim().take(24)).apply()
    }

    fun selected(ctx: Context): Int = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt(SELECTED, 0).coerceIn(0, 2)

    fun switch(ctx: Context, target: Int) {
        if (target !in 0..2 || target == selected(ctx)) return
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        p.edit().also { LP.saveProfile(it, "b${selected(ctx)}_") }.apply()
        LP.loadProfile(p, "b${target}_")
        p.edit().putInt(SELECTED, target).apply()
        WorkspaceStore.load(ctx)
    }
}

object FolderLockStore {
    private const val PREF = "vyomplus_folder_lock"
    private const val KEY = "locked_folder_ids"
    private fun ids(ctx: Context): MutableSet<String> {
        val prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY)) {
            val legacy = ctx.getSharedPreferences("vyomplus_applock", Context.MODE_PRIVATE).getStringSet("locked_folders", emptySet())?.toMutableSet() ?: mutableSetOf()
            prefs.edit().putStringSet(KEY, legacy).apply()
            return legacy
        }
        return prefs.getStringSet(KEY, emptySet())?.toMutableSet() ?: mutableSetOf()
    }
    fun isLocked(ctx: Context, id: String): Boolean = id in ids(ctx)
    fun any(ctx: Context) = ids(ctx).isNotEmpty()
    fun setLocked(ctx: Context, id: String, locked: Boolean) {
        val next = ids(ctx)
        if (locked) next.add(id) else next.remove(id)
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putStringSet(KEY, next).apply()
    }
}

/** A home screen folder. The App Library has its own, separate folders (see LibraryStore). */
data class VyomFolder(val id: String, val name: String, val packages: List<String>, val icon: String = "folder", val color: Int = 0)

object FolderStore {
    private fun prefs(branch: Int) = "vyomplus_folders_${branch.coerceIn(0, 2)}"
    private const val KEY = "items"
    fun all(ctx: Context): List<VyomFolder> = all(ctx, BranchProfiles.selected(ctx))
    fun all(ctx: Context, branch: Int): List<VyomFolder> {
        val raw = ctx.getSharedPreferences(prefs(branch), Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val apps = o.optJSONArray("apps") ?: JSONArray()
                val savedIcon = vectorIconKey(o.optString("icon"))
                VyomFolder(o.optString("id"), o.optString("name", "Folder"), (0 until apps.length()).map { apps.optString(it) }, savedIcon, o.optInt("color", 0))
            }
        } catch (_: Exception) { emptyList() }
    }
    private fun save(ctx: Context, folders: List<VyomFolder>) {
        val arr = JSONArray()
        folders.forEach { f ->
            val apps = JSONArray(); f.packages.distinct().forEach { apps.put(it) }
            arr.put(JSONObject().put("id", f.id).put("name", f.name).put("apps", apps).put("icon", f.icon).put("color", f.color))
        }
        ctx.getSharedPreferences(prefs(BranchProfiles.selected(ctx)), Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
    fun create(ctx: Context, name: String, packages: List<String>, icon: String = "folder"): String {
        val current = all(ctx).toMutableList()
        val id = java.util.UUID.randomUUID().toString()
        current.add(VyomFolder(id, name.ifBlank { "New Folder" }, packages.distinct(), icon))
        save(ctx, current)
        return id
    }
    fun rename(ctx: Context, id: String, name: String) = save(ctx, all(ctx).map { if (it.id == id) it.copy(name = name) else it })
    fun delete(ctx: Context, id: String) {
        save(ctx, all(ctx).filterNot { it.id == id })
        FolderLockStore.setLocked(ctx, id, false)
    }
    fun toggleApp(ctx: Context, id: String, pkg: String) = save(ctx, all(ctx).map { f ->
        if (f.id != id) f else f.copy(packages = if (pkg in f.packages) f.packages - pkg else f.packages + pkg)
    })
    fun reorder(ctx: Context, id: String, from: Int, to: Int) {
        val current = all(ctx).toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return
        val packages = current[index].packages.toMutableList()
        if (from !in packages.indices || to !in packages.indices || from == to) return
        val item = packages.removeAt(from); packages.add(to, item)
        current[index] = current[index].copy(packages = packages); save(ctx, current)
    }
    fun style(ctx: Context, id: String, icon: String, color: Int) = save(ctx, all(ctx).map { if (it.id == id) it.copy(icon = icon, color = color) else it })
    fun setApps(ctx: Context, id: String, packages: List<String>) = save(ctx, all(ctx).map { if (it.id == id) it.copy(packages = packages) else it })
}

/** Apps kept inside a locked folder. Searches leave them out; they are found only by opening the folder. */
fun appsInLockedFolders(ctx: Context, apps: List<AppInfo>): Set<String> {
    val home = FolderStore.all(ctx).filter { FolderLockStore.isLocked(ctx, it.id) }.flatMap { it.packages }
    val library = LibraryStore.load(ctx)
    val auto = apps.associate { it.pkg to appCategoryId(ctx, it) }
    return (home + library.groups.filter { FolderLockStore.isLocked(ctx, it.id) }.flatMap { library.members(it.id, auto) }).toSet()
}
