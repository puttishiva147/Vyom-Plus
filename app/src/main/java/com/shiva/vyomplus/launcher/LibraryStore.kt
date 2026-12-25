package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Built-in App Library categories: name to icon. */
val LIBRARY_CATEGORIES = listOf(
    "Communication" to "chat", "Social" to "people", "Productivity" to "work", "Education" to "education",
    "Entertainment" to "play", "Music" to "music", "Finance" to "finance", "Shopping" to "shopping",
    "Travel & Maps" to "travel", "Security" to "security", "System" to "system", "Health & Fitness" to "health",
    "Food & Delivery" to "food", "News & Reading" to "news", "Media" to "media", "Tools" to "tools",
    "Utilities" to "utilities", "Games" to "games", "System Apps" to "system", "Others" to "apps",
).map { (name, icon) -> LibGroup("cat-$name", name, icon) }

/** Saves the App Library per profile, in its own file. Home screen folders live in [FolderStore] and are never touched here. */
object LibraryStore {
    /** Bumped on every change so open screens redraw. */
    var revision by mutableIntStateOf(0); private set

    private fun prefs(ctx: Context, profile: Int = BranchProfiles.selected(ctx)) =
        ctx.getSharedPreferences("vyomplus_library_$profile", Context.MODE_PRIVATE)

    fun load(ctx: Context, profile: Int = BranchProfiles.selected(ctx)): LibState {
        revision // read, so composables that call this are redrawn after a save
        val sp = prefs(ctx, profile)
        val saved = sp.getString("state", null)
        if (saved != null) return LibState.decode(saved).withCategories(LIBRARY_CATEGORIES)
        // Folders made before the two systems were separated showed in the library, so it gets its own copies once.
        var state = LibState().withCategories(LIBRARY_CATEGORIES)
        FolderStore.all(ctx, profile).asReversed().forEach { old ->
            val id = "lib-${old.id}"
            state = state.create(id, old.name, vectorIconKey(old.icon), old.color, old.packages)
            if (FolderLockStore.isLocked(ctx, old.id)) FolderLockStore.setLocked(ctx, id, true)
        }
        sp.edit().putString("state", state.encode()).apply()
        return state
    }

    fun update(ctx: Context, change: (LibState) -> LibState) {
        val next = change(load(ctx))
        prefs(ctx).edit().putString("state", next.encode()).apply()
        revision++
    }

    /** For changes written to the files directly, such as a restore. */
    fun refresh() { revision++ }

    fun newId() = "lib-" + java.util.UUID.randomUUID()
}

/** The category an app falls into before the user moves it. */
private val categoryCache = java.util.concurrent.ConcurrentHashMap<String, String>()

fun appCategoryId(ctx: Context, app: AppInfo): String =
    categoryCache.getOrPut(app.pkg + "|" + app.label) { findCategoryId(ctx, app) }

private fun findCategoryId(ctx: Context, app: AppInfo): String {
    val pkg = realPackage(app.pkg)
    val key = (app.label + " " + pkg).lowercase()
    val info = try { ctx.packageManager.getApplicationInfo(pkg, 0) } catch (_: Exception) { null }
    val platform = info?.category ?: ApplicationInfo.CATEGORY_UNDEFINED
    fun has(vararg terms: String) = terms.any { key.contains(it) }
    val name = when {
        has("music", "spotify", "soundcloud", "podcast", "audio player", "audioplayer", "mp3", "saavn", "gaana", "wynk", "deezer", "radio fm") ||
            platform == ApplicationInfo.CATEGORY_AUDIO -> "Music"
        has("bank", "upi", "paytm", "phonepe", "gpay", "google pay", "bhim", "wallet", "finance", "investment", "trading", "insurance", "mutual fund") -> "Finance"
        has("shopping", "shop", "amazon", "flipkart", "myntra", "meesho", "ajio", "blinkit", "zepto", "bigbasket", "marketplace") -> "Shopping"
        has("maps", "navigation", "travel", "flight", "railway", "metro", "irctc", "booking", "hotel", "uber", "rapido", "redbus", "makemytrip", "goibibo") -> "Travel & Maps"
        has("authenticator", "2fa", "antivirus", "security", "vpn", "privacy", "password", "bitwarden", "proton pass") -> "Security"
        has("settings", "systemui", "launcher", "file manager", "files", "device care", "software update", "package installer") -> "System"
        has("fitness", "workout", "health", "medical", "doctor", "pharmacy", "medicine", "yoga", "step counter") -> "Health & Fitness"
        has("food", "restaurant", "delivery", "swiggy", "zomato", "dominos", "pizza", "grocery") -> "Food & Delivery"
        has("news", "reader", "reading", "book", "kindle", "novel", "magazine", "epaper", "comics") -> "News & Reading"
        platform == ApplicationInfo.CATEGORY_MAPS -> "Travel & Maps"
        platform == ApplicationInfo.CATEGORY_NEWS -> "News & Reading"
        platform == ApplicationInfo.CATEGORY_VIDEO -> "Entertainment"
        platform == ApplicationInfo.CATEGORY_IMAGE -> "Media"
        platform == ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        platform == ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
        platform == ApplicationInfo.CATEGORY_GAME -> "Games"
        has("whatsapp", "telegram", "signal", "messag", "sms", "dialer", "phone", "contact", "gmail", "outlook", "mail", "chat", "call") -> "Communication"
        has("instagram", "facebook", "snapchat", "reddit", "linkedin", "pinterest", "twitter", "threads", "social") -> "Social"
        has("classroom", "school", "learn", "education", "course", "duolingo", "student", "study", "exam", "quiz") -> "Education"
        has("netflix", "hotstar", "primevideo", "disney", "stream", "movie", "video", "tv") -> "Entertainment"
        has("gallery", "photos", "camera", "editor", "recorder", "image", "photo") -> "Media"
        has("docs", "sheets", "slides", "office", "word", "excel", "drive", "notion", "calendar", "notes", "task", "todo", "meet", "zoom", "document") -> "Productivity"
        has("browser", "chrome", "firefox", "file", "manager", "scanner", "qr", "terminal", "developer", "code") -> "Tools"
        has("calculator", "clock", "alarm", "weather", "compass", "flashlight", "torch", "unit", "converter") -> "Utilities"
        info != null && (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0 -> "System Apps"
        else -> "Others"
    }
    return "cat-$name"
}
