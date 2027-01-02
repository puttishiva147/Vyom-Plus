package com.shiva.vyomplus.launcher

/*
 * The words of the Privacy and Transparency Centre. They describe what the code does; change them in the same
 * commit as any change to what is read, stored or sent. No Android imports, so they are unit-tested.
 */

class Doc(val title: String, val summary: String, val sections: List<Pair<String, String>>)

const val PRIVACY_UPDATED = "26 December 2026"
const val SUPPORT_URL = "https://github.com/puttishiva147/Vyom-Plus/issues"

val PRIVACY_POLICY = Doc(
    "Privacy Policy", "What is used, where it stays, what leaves the phone",
    listOf(
        "In short" to "Vyom+ is a home screen. It has no account, no server of its own, no advertising and no analytics. Its developer receives nothing from your phone. A few features hand data to another device or app, only as listed under \"What leaves the phone\".",
        "Who this covers" to "This build of Vyom+ (package com.shiva.vyomplus), made for private use and published by the GitHub account puttishiva147. Last updated $PRIVACY_UPDATED.",
        "What Vyom+ reads" to "See \"Data Vyom+ uses\" for the full list: the apps on your phone, your layout and settings, pictures and fonts you pick, and, only if you allow it, notifications, media playing, and the state of the phone's lock keypad.",
        "What is stored" to "Layout, folders, settings, the names of hidden and locked apps, your PIN as a salted hash, the signature password samples if you set one, the TV pairing (code encrypted), and copies of the lock screen photo and font you picked. All of it is in Vyom+'s private storage. Notification text and what you say are not stored. If Vyom+ crashes, the error type and code position are kept on the phone so you can copy them. After an unlock that was given up, the internal names of the parts of the phone's lock screen (never its text) may be kept for the same report. Notes, photos and files you put in My Space are encrypted with a key in the Android Keystore, stay on this phone, are not in backups, and are removed for good if Vyom+ is uninstalled.",
        "What leaves the phone" to "1. TV Connect: commands, typed or spoken text and the pairing code go to your own VYOM TV over your home Wi-Fi. This is plain HTTP, not encrypted, so use it only on a network you trust.\n2. Voice: while the voice tab is open and listening, or while hands-free \"hey TV\" is on, your phone's speech service (often Google) receives the audio and may process it online.\n3. Web, Play Store and Maps search: what you typed goes to the app that opens (web search uses google.com).\n   Google TV remote: keys, typed text and links go to your TV, encrypted, over your Wi-Fi. When you say \"play ...\", the words are searched on youtube.com from your phone to find the video.\n4. Google Play services: downloads the models for the depth effect and QR scanner, and runs the scanner.\nIf a paired TV stops answering, Vyom+ looks for it on your Wi-Fi in case its address has changed.\nVyom+ itself sends nothing anywhere else.",
        "Why permissions are asked" to "Each one is for a feature you can see. \"Permissions explained\" lists every one. Optional access stays off until you switch it on in Android.",
        "Third parties" to "Google's ML Kit and code scanner libraries are inside the app. See \"Third party services\". Data is not sold or shared for advertising, and is not sent to any AI company by Vyom+. Your phone's own speech or assistant apps follow their makers' policies.",
        "How long data is kept" to "Until you delete it, reset Vyom+, or uninstall it. Notification text is held only in memory. Vyom+ is excluded from Android cloud backup and phone-to-phone transfer.",
        "Deleting data" to "Use \"Delete my data\". Uninstalling also removes everything Vyom+ stored. Backup files you exported stay where you saved them until you delete them.",
        "Your rights and Indian law" to "India's Digital Personal Data Protection Act, 2023, gives rights to access, correct and erase personal data held by an organisation, and to raise a grievance. Its Rules were notified on 14 November 2025 and take effect in phases. Vyom+'s developer holds none of your data, so you see, change and erase it on the phone itself. This is a plain description, not legal advice or a compliance certificate.",
        "Changes" to "If what Vyom+ reads or sends changes, this text changes in the same update.",
        "Contact" to "Raise a privacy question at $SUPPORT_URL. That page is public, so do not post personal information there.",
    ),
)

val TERMS = Doc(
    "Terms of Service", "The rules for using Vyom+",
    listOf(
        "Use" to "Vyom+ is provided for personal use, free of charge. You are responsible for your phone, your PIN and the TVs you pair.",
        "No warranty" to "It is provided as it is. It may have faults, and features depend on your phone and Android version. Keep your phone's own screen lock on: Vyom+ locks are an extra layer, not a replacement.",
        "Liability" to "As far as the law allows, the developer is not liable for loss caused by using the app. Nothing here removes rights the law does not let you give up.",
        "Other services" to "Android, Google Play services, speech, search and other apps you open have their own terms.",
        "Ending" to "You can stop at any time by choosing another home app and uninstalling Vyom+.",
    ),
)

val DATA_USED = Doc(
    "Data Vyom+ uses", "Every kind of data, why, and where it goes",
    listOf(
        "Installed apps" to "Names and icons, to show and sort them. Stays on the phone.",
        "Layout and settings" to "Pages, folders, dock, themes, gestures, lock screen text. Stays on the phone; included in a backup you export.",
        "Hidden and locked apps" to "Their package names. Stays on the phone; included in a backup, so export asks for your PIN.",
        "PIN" to "Only a salted PBKDF2 hash. The PIN itself is never stored. Not in backups.",
        "Lock screen passcode" to "Only if you set one: a salted PBKDF2 hash, separate from the PIN. Not in backups.",
        "Signature password" to "Only if you set it up: three samples of the drawing, as points. Not in backups.",
        "Notes and clipboard" to "Vyom+ Keyboard sends what you type only to the app you are typing in. It keeps the words you use, and recent emoji, on this phone for suggestions, never from password fields; while it is your keyboard it also keeps copied text. Vyom Vani listens only while its sheet is open, using the phone's speech service; to carry out a command it may read the screen in front to find a button or text box. Of the hardware keys, Vyom+ Navigation looks only at the volume buttons. For the glass behind its panels, Vyom+ Navigation takes a picture of the screen when you pull a panel or open Vyom Vani, blurs it beyond reading, holds it in memory only and drops it on close. Notes and voice notes you record stay in Vyom+ on this phone. Text you copy is also kept there for 29 hours, unless an app marks it sensitive; to catch it, Vyom+ Navigation notices when a button labelled Copy is pressed. A reply you type is handed to the app that sent the message.",
        "One-tap switches" to "When you tap Wi-Fi, Bluetooth, data or a similar tile, Vyom+ Navigation opens the phone's own quick settings behind the panel, finds that tile by its name, presses it and closes them. Nothing is stored or sent.",
        "Fingerprint" to "Android checks it and tells Vyom+ yes or no. Vyom+ never sees the fingerprint. Any fingerprint enrolled on the phone is accepted.",
        "Notifications (if allowed)" to "App, title, text and buttons, for badges, the lock screen and its players (including TV and Cast controls). Held in memory, not saved, not sent. Locked apps show no text; hidden apps are left out.",
        "Music playing (if allowed)" to "Title, artist and picture for the player controls. Not saved or sent.",
        "Phone lock keypad (if allowed)" to "The accessibility service looks at the phone's lock screen only to see whether its keypad is open, and at which app is in front. Nothing is recorded.",
        "Microphone" to "For a few seconds after you draw a V on the lock screen. While the live cursor is on, a blurred picture of the screen is made for its glass bar and not kept. While the Vyom Vani sheet or its live cursor is on screen (the cursor stops when the screen goes off or after five quiet minutes). With the live cursor, Vani reads the words and buttons of the screen only to do what you ask, including reading them aloud. While the TV voice tab is open on screen (it keeps listening until you tap the mic off or leave), or while you have switched on hands-free \"hey TV\" (a notification stays up; on-phone recognition is used where available, otherwise your speech service hears it). Audio goes to your phone's speech service; Vyom+ gets the words and does not save them.",
        "Camera" to "Vyom+ has no camera permission. The QR scanner belongs to Google Play services and hands back only the code's text.",
        "Photos and files" to "Only what you pick: wallpaper, icons, lock screen photo, font, backup file.",
        "TV pairing" to "The TV's local address, the VYOM pairing code (encrypted), and for Google TV a key held in the Android Keystore and the TV's certificate fingerprint.",
        "Phone status" to "Battery, Wi-Fi signal, Bluetooth and location switched on or off (not where you are), shown in the control centre and lock screen.",
    ),
)

val THIRD_PARTIES = Doc(
    "Third party services", "Every company that is involved",
    listOf(
        "Google: ML Kit subject segmentation" to "Purpose: the lock screen depth effect.\nReads: the lock screen photo you chose.\nSent: Google states ML Kit processes images on the phone. The library's usage diagnostics are switched off in Vyom+.\nNeeded: only for depth from your own photo.",
        "Google: code scanner" to "Purpose: scanning the TV's QR code.\nReads: the camera, inside Google Play services.\nSent: Vyom+ receives only the text in the code; diagnostics from the library are switched off in Vyom+.\nNeeded: no, you can type the address and code instead.",
        "Google Play services" to "Purpose: runs the two features above and downloads their models.\nReads and sends: it is a separate app on your phone and may collect its own diagnostics under Google's Privacy Policy. Vyom+ cannot control that.\nNeeded: only for those two features.",
        "Your phone's speech service" to "Usually Google. Purpose: voice commands and voice typing.\nReads and sends: your voice, while the voice tab is listening or hands-free \"hey TV\" is on.\nNeeded: only for voice.",
        "YouTube" to "A \"play ...\" command looks the words up on youtube.com to find the video to start on your Google TV.",
        "Search apps" to "Web search opens google.com in your browser; Play Store and Maps searches open those apps. Only when you tap them.",
        "Helper libraries" to "ML Kit brings libraries whose names begin with com.google.firebase. They are code building blocks. Vyom+ has no Firebase project, database or analytics.",
        "Not present" to "No advertising network, no analytics or crash reporting service, no tracking SDK, no AI service or API, and no Vyom+ server.",
    ),
)

val PERMISSIONS = Doc(
    "Permissions explained", "Why each permission is there",
    listOf(
        "Run after restart" to "To wake Vyom+ after the phone restarts, so the lock screen and assistive orb come back, and to warn you if they did not.",
        "Keep the phone awake" to "Only while hands-free voice is switched on, so it still hears with the screen off, and while a notch countdown runs.",
        "Vibrate" to "For the short buzz of the assistive orb. It can be switched off.",
        "Internet, network and Wi-Fi state" to "To reach your TV on the home Wi-Fi and show the Wi-Fi state.",
        "Microphone" to "Voice commands for the TV. Asked when you first open the voice tab.",
        "Foreground service (keep running)" to "Shows a quiet notification so battery savers are less likely to close the lock screen and ball. Can be switched off in Settings, Permissions.",
        "Foreground service (microphone)" to "Keeps hands-free \"hey TV\" listening while you have it on.",
        "Show notifications" to "TV connection and TV alerts.",
        "Status bar" to "To pull down the notification shade with a gesture.",
        "Change system settings" to "Brightness and rotation in the control centre. Off until you allow it.",
        "Set wallpaper" to "To apply a wallpaper you choose.",
        "Bluetooth (Android 11 and older)" to "To show whether Bluetooth is on.",
        "Do not disturb access" to "The control centre tile. Off until you allow it.",
        "Fingerprint and biometrics" to "Unlocking Vyom+ locks.",
        "Delete and install packages" to "The Uninstall menu and app cloning. Android asks you before anything is installed or removed.",
        "Notification access (optional)" to "Badges, lock screen notifications and media controls.",
        "Accessibility: Vyom+ Navigation (optional)" to "Lock screen, floating orb, recents, screenshot and power menu. This is a powerful Android access; leave it off if you do not use these.",
        "Not asked for" to "Location, contacts, SMS, call logs, camera, files access or usage statistics.",
    ),
)

val SECURITY = Doc(
    "Security information", "How locks work and their limits",
    listOf(
        "PIN" to "4 to 8 digits, stored as a salted PBKDF2 hash. After every five wrong tries there is a pause: 30 seconds, then 1 minute, then 5 minutes. A restart does not remove it.",
        "Signature password" to "Optional, next to the PIN. A drawing cannot be hashed, so three samples are kept as points in Vyom+'s private storage, not in backups. It is easier to copy than a PIN. Changing it, backups and deleting data still ask for the PIN.",
        "Screens" to "The PIN dialog is blocked from screenshots and the recent apps preview.",
        "App lock limits" to "It guards opening an app from Vyom+, including its lock screen. It cannot stop opening from Android Settings, the notification shade, recent apps, a widget, a link or another launcher.",
        "Folder lock limits" to "It guards opening the folder. It does not lock the apps inside, and App Library search still finds them.",
        "Hidden apps" to "Hidden only inside Vyom+. Android still lists them.",
        "TV connection" to "Local network only and not encrypted. Anyone who can watch your Wi-Fi could read it.",
        "Testing" to "Vyom+ has not had an outside security certification.",
    ),
)
