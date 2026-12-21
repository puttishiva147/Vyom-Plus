from pathlib import Path
p = Path("src/Vyom-Plus/app/src/main/java/com/shiva/vyomplus/launcher/HomeScreen.kt")
s = p.read_text()

# Give audio/music apps their own category instead of burying them under Media.
old_group = '    LibraryGroup("Entertainment", "play"),\n    LibraryGroup("Media", "media"),'
new_group = '    LibraryGroup("Entertainment", "play"),\n    LibraryGroup("Music", "music"),\n    LibraryGroup("Media", "media"),'
if old_group in s:
    s = s.replace(old_group, new_group, 1)
elif 'LibraryGroup("Music", "music")' not in s:
    raise SystemExit("Music category insertion anchor missing")

# Match music services and audio players before generic Android app-category
# metadata, since many music apps are reported simply as CATEGORY_AUDIO.
old_platform = '''    val platformCategory = info?.category ?: android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_GAME) return "Games"'''
new_platform = '''    val platformCategory = info?.category ?: android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED
    fun has(vararg terms: String) = terms.any { key.contains(it) }
    if (has("music", "spotify", "soundcloud", "podcast", "audio player", "audioplayer", "mp3 player", "mp3player", "jiosaavn", "saavn", "gaana", "wynk", "deezer", "tidal", "amazon music", "apple music", "youtube music", "radio fm")) return "Music"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_AUDIO) return "Music"
    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_GAME) return "Games"'''
if old_platform in s:
    s = s.replace(old_platform, new_platform, 1)
elif 'return "Music"\n    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_GAME)' not in s:
    raise SystemExit("Music classifier insertion anchor missing")

# The classifier now declares the helper before platform-category checks;
# remove the former declaration that followed those checks.
helper = '    fun has(vararg terms: String) = terms.any { key.contains(it) }\\n'
if s.count(helper) == 2:
    pos = s.rfind(helper)
    s = s[:pos] + s[pos + len(helper):]
elif s.count(helper) != 1:
    raise SystemExit(f"Classifier helper count unexpected: {s.count(helper)}")

# Keep images, camera and gallery in Media; music/audio has its own group.
s = s.replace('''    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_AUDIO ||
        platformCategory == android.content.pm.ApplicationInfo.CATEGORY_IMAGE) return "Media"''',
'''    if (platformCategory == android.content.pm.ApplicationInfo.CATEGORY_IMAGE) return "Media"''', 1)

# Remove music/audio tokens from the broad media matcher so classification
# cannot regress when platform metadata is undefined.
s = s.replace('has("music", "spotify", "player", "podcast", "gallery", "photos", "camera", "editor", "recorder", "image")',
              'has("gallery", "photos", "camera", "editor", "recorder", "image", "photo")', 1)

# Draw a recognizable native music-note glyph in the same custom vector style.
needle = '            "media" -> { rect(.12f,.16f,.88f,.84f);'
music = '''            "music" -> { line(.64f,.16f,.64f,.68f); line(.64f,.16f,.86f,.22f); line(.86f,.22f,.86f,.69f); circle(.43f,.72f,.12f); circle(.75f,.73f,.12f) }
            "media" -> { rect(.12f,.16f,.88f,.84f);'''
if needle in s:
    s = s.replace(needle, music, 1)
elif '"music" -> { line(.64f' not in s:
    raise SystemExit("Music vector icon insertion anchor missing")

p.write_text(s)
print("Added a dedicated, non-empty Music category with audio-app classification and a native vector icon.")
