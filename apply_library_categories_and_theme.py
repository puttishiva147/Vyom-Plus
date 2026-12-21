from pathlib import Path
p = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt")
s = p.read_text()

# Add real-world categories; visibleGroups already filters categories with no
# installed apps, so empty cards will never be shown.
anchor = '    LibraryGroup("Music", "music"),'
extra = '''    LibraryGroup("Music", "music"),
    LibraryGroup("Finance", "finance"),
    LibraryGroup("Shopping", "shopping"),
    LibraryGroup("Travel & Maps", "travel"),
    LibraryGroup("Security", "security"),
    LibraryGroup("System", "system"),
    LibraryGroup("Health & Fitness", "health"),
    LibraryGroup("Food & Delivery", "food"),
    LibraryGroup("News & Reading", "news"),'''
if anchor in s and 'LibraryGroup("Finance", "finance")' not in s:
    s = s.replace(anchor, extra, 1)
elif 'LibraryGroup("Finance", "finance")' not in s:
    raise SystemExit("Library category list anchor missing")

# Expand automatic classification using both app label and package identifier
# (the existing classifier's normalized key), before broad fallback rules.
needle = '    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_AUDIO) return "Music"'
rules = '''    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_AUDIO) return "Music"
    if (has("bank", "banking", "upi", "paytm", "phonepe", "gpay", "google pay", "bhim", "cred", "wallet", "finance", "investment", "trading", "insurance", "mutual fund")) return "Finance"
    if (has("shopping", "shop", "amazon", "flipkart", "myntra", "meesho", "ajio", "blinkit", "zepto", "bigbasket", "instamart", "ecommerce", "e-commerce", "marketplace")) return "Shopping"
    if (has("maps", "map", "navigation", "travel", "flight", "train", "railway", "metro", "irctc", "booking", "hotel", "uber", "ola", "rapido", "redbus", "makemytrip", "goibibo")) return "Travel & Maps"
    if (has("password manager", "passwordmanager", "authenticator", "2fa", "antivirus", "security", "vpn", "lock", "privacy", "bitwarden", "1password", "proton pass")) return "Security"
    if (has("settings", "system ui", "systemui", "launcher", "file manager", "files", "device care", "support", "software update", "package installer")) return "System"
    if (has("fitness", "workout", "health", "medical", "doctor", "pharmacy", "medicine", "healthcare", "yoga", "running", "step counter")) return "Health & Fitness"
    if (has("food", "restaurant", "delivery", "swiggy", "zomato", "dominos", "pizza", "grocery", "instacart", "dunzo")) return "Food & Delivery"
    if (has("news", "newspaper", "reader", "reading", "book", "kindle", "novel", "magazine", "epaper", "comics")) return "News & Reading"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_MAPS) return "Travel & Maps"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_NEWS) return "News & Reading"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_VIDEO) return "Entertainment"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_IMAGE) return "Media"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_SOCIAL) return "Social"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY) return "Productivity"'''
if needle in s and 'return "Travel & Maps"' not in s:
    s = s.replace(needle, rules, 1)
elif 'return "Travel & Maps"' not in s:
    raise SystemExit("Classifier insertion anchor missing")

# Add category-specific vector artwork. Keep the App Library's native
# monochrome line-icon style; no emoji glyphs.
needle = '            "media" -> {'
icons = '''            "finance" -> { circle(.5f,.5f,.34f); line(.5f,.18f,.5f,.82f); line(.34f,.34f,.66f,.34f); line(.34f,.66f,.66f,.66f) }
            "shopping" -> { line(.18f,.32f,.82f,.32f); line(.18f,.32f,.25f,.84f); line(.82f,.32f,.75f,.84f); line(.25f,.84f,.75f,.84f); drawArc(ink,180f,180f,false,Offset(.32f*w,.1f*h),androidx.compose.ui.geometry.Size(.36f*w,.42f*h),style=round) }
            "travel" -> { circle(.5f,.5f,.34f); line(.5f,.16f,.5f,.84f); line(.16f,.5f,.84f,.5f); line(.27f,.27f,.73f,.73f); line(.73f,.27f,.27f,.73f) }
            "security" -> { line(.5f,.1f,.84f,.24f); line(.84f,.24f,.8f,.59f); line(.8f,.59f,.5f,.88f); line(.5f,.88f,.2f,.59f); line(.2f,.59f,.16f,.24f); line(.16f,.24f,.5f,.1f); line(.34f,.49f,.46f,.61f); line(.46f,.61f,.68f,.38f) }
            "system" -> { circle(.5f,.5f,.22f); circle(.5f,.5f,.08f); for (a in 0..7) { val ang = a * Math.PI / 4; val x = kotlin.math.cos(ang).toFloat(); val y = kotlin.math.sin(ang).toFloat(); line(.5f+x*.28f,.5f+y*.28f,.5f+x*.43f,.5f+y*.43f) } }
            "health" -> { line(.08f,.52f,.3f,.52f); line(.3f,.52f,.42f,.28f); line(.42f,.28f,.58f,.74f); line(.58f,.74f,.7f,.52f); line(.7f,.52f,.92f,.52f) }
            "food" -> { line(.22f,.16f,.22f,.48f); line(.12f,.16f,.12f,.34f); line(.32f,.16f,.32f,.34f); line(.12f,.34f,.32f,.34f); line(.22f,.48f,.22f,.86f); line(.7f,.16f,.7f,.86f); drawArc(ink,180f,180f,false,Offset(.55f*w,.12f*h),androidx.compose.ui.geometry.Size(.3f*w,.4f*h),style=round) }
            "news" -> { rect(.18f,.12f,.82f,.88f); line(.3f,.28f,.7f,.28f); line(.3f,.42f,.7f,.42f); line(.3f,.56f,.7f,.56f); line(.3f,.7f,.56f,.7f) }
            "media" -> {'''
if needle in s and '"finance" -> {' not in s:
    s = s.replace(needle, icons, 1)
elif '"finance" -> {' not in s:
    raise SystemExit("Category vector icon insertion anchor missing")

# Reduce the over-bright red accent only inside App Library surfaces.
# Keep global launcher theme and app icons untouched.
start = s.index("private fun LeftAppLibrary(")
end = s.find("\n@Composable\n", start + 1)
if end < 0:
    end = len(s)
library = s[start:end]
library = library.replace("LocalAccent.current", "Color(0xFFB9B3AA)")
s = s[:start] + library + s[end:]

# Category icon helper is separate from LeftAppLibrary.
start_icon = s.index("private fun LibraryCategoryIcon(")
end_icon = s.find("\n@Composable\n", start_icon + 1)
if end_icon < 0:
    raise SystemExit("Category icon helper end anchor missing")
icon = s[start_icon:end_icon].replace("val ink = LocalAccent.current", "val ink = Color(0xFFB9B3AA)")
s = s[:start_icon] + icon + s[end_icon:]

# The category tile composable also uses the global accent for corner marks
# and selected states; soften those accents without recolouring other screens.
start_card = s.index("private fun CategoryFolderCard(")
end_card = s.find("\n@Composable\n", start_card + 1)
if end_card < 0:
    raise SystemExit("Category card helper end anchor missing")
card = s[start_card:end_card].replace("LocalAccent.current", "Color(0xFFB9B3AA)")
s = s[:start_card] + card + s[end_card:]

p.write_text(s)
print("Added automatic Finance, Shopping, Travel, Security and System categories; softened App Library accent.")
