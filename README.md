# Vyom+

Two things in one phone app, in the VYOM design language. Separate app, separate repo, package `com.shiva.vyomplus`.
It does not modify, include or replace VYOM (the Google TV launcher). **No Firebase.**

1. **Vyom+ Home**: a complete replacement for your phone's home screen (launcher), described next.
2. **TV Connect**: the companion that pairs with VYOM on your TV (remote, keys, voice, activity), described after.

## Signing key

Add a repository secret named `VYOM_KEYSTORE_BASE64` (Settings, Secrets and variables, Actions) holding the
base64 of a PKCS12 keystore with alias and passwords `vyomplus`. Builds then share one signature and install over
each other. Keep a private copy; never commit it.

## Vyom+ Home (phone launcher)

Make it your home: Settings > Permissions > Default home app (or Android Settings > Apps > Default apps).

| Area | What you get |
|---|---|
| Home grid | 3-8 columns x 3-9 rows; long-press to drag apps, folders and widgets, across pages; new pages are created at the right edge |
| Pages | Add, delete, reorder, choose the home page (long-press empty space > Manage pages) |
| Widgets | Real Android widgets; place, move, resize, reconfigure, remove |
| Home folders | Drop one app on another, or create them in Settings; rename, icon, colour, shape; PIN lock |
| App Library | Its own folders and categories, completely separate from home folders: drag to arrange, move apps, remove and restore (never uninstalls) |
| App cloning | A real second copy of an app with separate data, using an Android work profile that Vyom+ manages |
| PIN keypad | Circle, rounded, glass and minimal styles with colour and animation options |
| Dock | Drag to add, remove and reorder; 4 styles, height, transparency, radius, icon size, names |
| Icons | ADW/Nova icon packs, 6 shapes, dot-matrix/original/monochrome, per-app icon and name |
| Themes | 10 presets, any colour for background, gradient, panels, text, icons, clock, App Library and control centre; saved looks with undo |
| Clock | 11 styles, fonts, thickness, spacing, effects, date formats; drag anywhere on home and resize (long-press the clock) |
| Control centre | Connection card, media card, thick brightness and volume sliders, round keys with Vyom+ icons; add, remove, move and widen tiles; colour, transparency and blur |
| Lock screen studio | Compose a lock wallpaper (photo or gradient, blur, dim, your own text) with a live preview |
| Search | Apps, web, Play Store and Maps; optional search bar on home |
| Gestures | 14 assignable gestures: swipes, tap, double-tap, long-press, two fingers, pinch, dock and edge swipes; adjustable sensitivity |
| Other | App Library, app shortcuts, app lock, hidden apps, 3 profiles, backup and restore |

### Limits

- A normal launcher cannot redesign the lock screen or its clock, the status bar, notification cards,
  or the system navigation bar. Vyom+ can set the lock screen wallpaper and open the notification shade.
- Android does not let apps switch Wi-Fi, Bluetooth, mobile data, airplane mode, location or battery saver directly
  (the tiles open the system switch), record the screen, or change the system dark mode.
- Not available yet: overlapping items, per-page grids or wallpapers, folders in the dock,
  custom folder sizes, imported font files, landscape.
- App lock and hidden apps only cover launches from Vyom+.
- Cloning gives one clone per app. It is not available where the phone already has a work profile or the maker
  blocks it; some apps refuse to run in one; clones are not included in backups.

## TV Connect (companion for VYOM on your TV)

Open it from the TV chip, the control centre, or Settings.

Look and feel is taken from VYOM itself: Graphite `#0B0B0C`, Panel `#111113`, Edge `#2A2A2F`, Ivory `#EDEDEA`,
Ember `#FF4D2E`, Dim `#808086`, Ghost `#1E1E22`, monospace type, dot-matrix "V" logo.

## What it does

| Tab | Feature | Needs |
|---|---|---|
| PAIR | Scan the QR VYOM shows (VYOM menu > Pair phone) or enter IP + code. Pairing is saved. Only private-network IPs are accepted. | VYOM as-is |
| REMOTE | Touchpad (virtual mouse), click, long press, drag, scroll strip, D-pad, OK, back/home/recents, volume, Spotlight, Terminal, TV notifications, power, screenshot | VYOM as-is; "Vyom Input" accessibility service ON on the TV; D-pad/OK need Android 13+ on the TV |
| KEYS | Live typing into the TV's focused field, enter/backspace, copy/paste/cut/select-all | same |
| VOICE | Phone microphone. COMMAND mode maps speech ("home", "volume up", "scroll down", "search"...) to VYOM commands. TYPE mode dictates into the TV field. English and Hindi. | VYOM as-is; the phone's speech service (often needs internet) |
| ACTIVITY | Connection state, TV input-service state, TV API level, live log of what was sent and received | VYOM as-is |
| Reconnect | Status poll every 2.5 s, exponential back-off (1 s to 8 s) after loss, automatic recovery, phone notification on loss and recovery | VYOM as-is |
| Live TV -> phone events, TV notification mirroring into phone notifications | `GET /events` (Server-Sent Events) | **VYOM patch** `docs/vyom-events.patch` |

## Connection design (see docs/PROTOCOL.md)

VYOM already runs a token-protected HTTP server on the TV (`RemoteServer`, port 8765..8775, `X-Vyom-Key`).
Vyom+ is a native client of that server (`GET /s`, `POST /e`). Because VYOM has no push channel, one small,
backward-compatible addition is provided as a patch: `GET /events` as Server-Sent Events. Old Vyom+ builds and the
existing phone web page keep working; Vyom+ detects a missing `/events` (404) and falls back to polling.

## Not implemented / limits (honest list)

- The launcher needs on-device testing, especially drag and drop, widget setup and icon packs.
- VYOM has no "tasks" concept, so there are no tasks to sync. The dashboard shows what VYOM really has: connection,
  Vyom Input state, commands and events.
- Transport is plain HTTP on the home Wi-Fi (as VYOM's own server is) and the pairing code is the session token.
  TLS with a fingerprint in the QR, and revocable per-device tokens, are **not** built; they need a larger VYOM change.
- TV notification mirroring needs a TV-side `NotificationListenerService` in VYOM that publishes `notify` events
  to `EventBus`. The patch provides the bus and endpoint, not the listener.
- No background service: reconnect and notifications work while the app process is alive.
- Remote control of the TV does not cover other TV vendors' protocols (HDMI-CEC, Samsung, LG...). It controls VYOM's TV.
- The Browser "Add to VYOM Home / website shortcuts" feature belongs to VYOM and is out of scope here.

## Build

Push to GitHub: the **Build Vyom+ APK** workflow produces `Vyom-Plus-debug-apk`. Or open in Android Studio (JDK 17).
QR scanning uses Google Play services' code scanner (`play-services-code-scanner`), which is not Firebase.

## 0.8.0

- App Library folders move live while you hold and drag; Removed, Folder lock and Hidden buttons are gone from the library. Hidden apps open by holding the "App Library" title (or the library button), behind the PIN.
- Home folders can be resized (hold and release) and use the Vyom+ emblem design, with app previews as an option.
- The clock shows on the main page only (switch in Clock studio), app names are no longer clipped, and settings search finds individual options.

## 0.9.0

- Vyom+ lock screen (Settings → Lock screen studio): seven clock styles, depth effect, six drawn wallpapers or your photo, two shortcuts. It sits above Android's lock; the system PIN/fingerprint still protects the phone. Needs Vyom+ Navigation. Some makers also require a "show on lock screen" permission.
- Vyom Orb (Settings → Navigation and gestures): floating assistive button. Needs Vyom+ Navigation.
- Built-in Vyom+ wallpapers for the home screen.
- Protected items open with fingerprint first; the keypad appears only on "Use passcode".
- Voice commands understand Hindi/Hinglish, report the TV's answer and fall back to the system voice window.
- Rounded search bars, keyboard no longer pushes screens off, restore refreshes folders and library, smoother page swipes, home folders can be renamed.
- The depth effect for photos uses Google Play services on-device subject segmentation (model downloaded once).

## 0.10.0

- The Vyom+ lock screen is now drawn by the accessibility service over the system lock, so it covers the system clock. Swiping up opens the phone's own PIN or fingerprint.
- Full-screen lock editor: add clocks, date, text, battery and shortcuts; drag to move, pinch to resize; move and zoom the wallpaper; 20 clock designs and 6 ready themes.

## 0.13.0 (privacy)

- Settings, Privacy and Transparency: policy, terms, data used, third parties, permissions, security, delete data.
- Google's diagnostics upload from the ML Kit libraries is switched off; the build fails if it returns.
- TV Connect accepts only real private IPv4 addresses and follows no redirects; the pairing code is encrypted.
- Locked apps ask for the PIN from the lock screen too; wrong PIN pauses survive restarts.
- 0.13.1: the lock screen shows Cast and TV controls, ongoing notifications and notification buttons.
- 0.14.0: Google TV remote protocol (no TV app needed), simpler remote screen, "play ..." starts the video, "hey TV" hands-free, widget uses the same link, Activity tab removed.
- 0.15.0: redesigned remote, voice and TV screens; voice keeps listening without tapping; "open YouTube and play ..." plays; lock screen shows TV/remote players more reliably.
- 0.15.1: the lock screen no longer comes back over a slow unlock; less work while the PIN is typed.
- 0.16.0 (with VYOM TV 1.3.0): a paired TV is found again after its address changes; "play ..." also works through the VYOM app.
- 0.17.0: My Space, an encrypted place for notes, photos and files behind the PIN, with your signature and a signature widget.
- 0.18.0: steadier TV connection (dead links are detected and reopened); TV and My Space screens in English with a Hindi option.
- 0.19.0: guards around the navigation service, a keep-running notification, a problem report, and a clear message when the phone has stopped the service.
- 0.19.1: lock screen player shows icon buttons and a TV picture for Cast sessions.
- 0.20.0: optional signature password next to the PIN (Settings, Privacy and security).
- 0.20.1: TV remote widget buttons are attached as soon as it is added, and repaired when Vyom+ starts.
- 0.21.0: lock notifications use the free space; signature unlock from the lock screen; cleaner My Space.
- 0.21.1: signature unlock forgives small differences in size, slant and speed.
- 0.22.0: the APK is no longer built debuggable (much smoother), smoother screen transitions, a Phone settings button, and a new My Space look.
- 0.22.1: holding the dock button asks for Hidden apps or My Space.
- 0.23.0: a hidden spot after the last App Library folder opens My Space (off, tap or double tap).
- 0.24.0: the lock screen has its own passcode and never shows it when the phone has a screen lock; player no longer overlaps the date; older notifications are compact.
- 0.25.0: settings with coloured icons and search that shows the path to each option; assistive orb vibration, styles, colour, actions and ring buttons.
- 0.25.1: the lock screen player shows only while something is playing; stricter signature match.
- 0.25.2: wakes after a phone restart, and warns when the phone did not bring back Vyom+ Navigation.
- 0.25.3: the Vyom+ lock screen returns sooner when the phone keypad is swiped away.
- 0.25.4: hidden apps open with a tap; unhiding moved to Settings, behind the PIN.
- 0.27.0: Tide, a waterdrop notch display (off until switched on); friendlier assistive orb; one-at-a-time TV connect screen; own wake name, hands-free with the screen off; locked-folder apps left out of search; lock player hides when sound stops elsewhere.
- 0.28.0: one motion engine (springs, press response, screens growing from the touch, app launch reveal, landing bounce, motion personality setting); About Vyom+ page.
- 0.28.1: Tide cards cover the system popup, with call Answer/Decline and notification buttons and smooth exit; music pill; redrawn assistive ball.
- 0.29.0: icons fall with gravity and bounce; the ball can be thrown; lighter home swiping; lock player play/pause follows the player; volume slider on the lock screen.
- 0.29.1: ball looks as before; its menu is plain and single-colour; smaller notch cards.
- 0.29.2: switch knobs visible with any accent colour; ball menu buttons drop in.
- 0.30.0: control centre from a right-side pull in any app; TV mouse tab always listed; unknown voice sentences are searched; copyable TV report.
- 0.30.1: App Library opens without bounce or falling icons; calmer press feedback.
- 0.31.0: circular action dial from the ball or a chosen edge; notification card with sender picture; faster page turning.
- 0.32.0: edge sidebar replaces the floating ball; left pull shows Vyom+ notifications; control centre editor with colours, shapes, icons and drag; compact floating notification card.
- 0.33.0: reply from the notification card; sidebar size, strength, position, quick apps and notes; notes and clipboard screen; moving keypad and fingerprint.
- 0.34.0: compact notch card with icon buttons; new notification panel; Back and Home close pulled panels; movable control centre sections and user switch; open button on large home folders.
- 0.35.0: the edge sidebar is a turning 3D wheel with Navigate, Tools, Apps and Notes sections; text and voice notes.
- 0.36.0: the wheel redrawn as one solid dial on the screen edge, with sections in its hub and named icons. New notification panel and control centre; settings links moved into a three-dot menu.
- 0.36.1: the notch card is large enough to hide the system popup; a setting keeps it compact instead.
- 0.37.0: Vyom Drop and Vyom Orbit have their own settings pages, as does the notification panel; see-through notification panel with Clear all; tap the notch to open; system shade sent away more firmly.
- 0.37.1: the panels can be pulled from just below the status bar, where the system shade does not listen.
- 0.61.0: the lock and panels are painted ahead and only revealed; Vani can message a chat by name and returns afterwards.
- 0.60.1: Vani has no buttons: tap her to speak, tap the words to type, hold her for settings.
- 0.60.0: a pre-painted dark sheet hides the system lock on waking; Vani has no frame, only spreading ink and dust.
- 0.59.1: the phone is kept awake for a moment after screen-off so the lock is really drawn before the next wake.
- 0.59.0: messages silenced in Android are sounded by Vyom+ along with the notch card.
- 0.58.0: Vani is a bottom sheet with a new mark and orange light; a real pointer icon for the live cursor; panels open sooner.
- 0.57.0: Vani lies over the open app with lighter glass, smoother motion and the Poppins typeface (SIL Open Font License).
- 0.56.0: Vani is full screen on blurred glass with a new animated form; the live cursor shares her colours.
- 0.55.2: the lock no longer returns while a correct PIN is still unlocking; it is drawn after the screen is dark.
- 0.55.1: a pull the phone takes away from Vyom+ now opens Vyom+ at once.
- 0.55.0: much lighter on the phone (no repeated screenshots or window reads); no Vyom lock when the phone itself did not lock; Hindi or English speech; screen-aware suggestions; a brighter cursor with a tile and key shortcut; notch player buttons no longer overlap.
- 0.54.0: Vani is a small floating card with a voice line over the app in use; new five-bar mark.
- 0.53.0: calmer blue-violet Vani with its own orbit mark everywhere; on the lock screen it appears only when called.
- 0.52.0: a calmer, finer Vani: liquid glass orb, light around the screen edge, glass controls.
- 0.51.1: the phone's own popup for an incoming call is tucked away behind the notch card.
- 0.51.0: Vani is bright, with moving northern lights and a multicolour orb; keyboard emoji sets use drawn icons.
- 0.50.0: Vani floats over a blurred screen and is seen listening, thinking, speaking and working; it has a button on the lock screen.
- 0.49.0: the live cursor strolls and follows "go up", "go to Search", "tap this"; Vani has its own full screen and settings page and sits in the sidebar; hold a tile for its settings; closed apps leave no player behind; keyboard voice typing stays on.
- 0.48.0: drag the live cursor with a finger; Vani plays songs by name; draw a V on the lock screen to speak; more quick settings tiles with search; cleared notifications leave the status bar; nothing is drawn while the screen is off; new Vani mark on the keyboard.
- 0.47.0: cursor arrives with particles and a shockwave on a frosted bar; keyboard auto-correction (delete undoes it) and better voice typing; Wi-Fi, data, Bluetooth lead quick settings; music title has its own line.
- 0.46.0: Vyom Vani live cursor (listens over any app, travels to the target, taps, holds, types, pastes, sends, numbers the buttons, reads the screen aloud); Notes redesigned with tabs, search, one write box and undo for delete.
- 0.45.1: nothing is drawn or swiped while the screen is off or locked.
- 0.45.0: free layout for quick settings, redesigned Vyom Vani and keyboard, shade replacement, sidebar and settings links fixed, charging ring.
- 0.44.0: Vyom+ Keyboard; charging light and low-battery warning on the lock screen.
- 0.43.0: the phone shade is swapped for Vyom+ as it appears; size sliders and an easier resize grip.
- 0.42.0: Vyom Vani, voice and typed control of the phone; edge grip to resize tiles.
- 0.41.0: sliders on top, swipeable tile pages, no edit on hold, drag to widen tiles, notification panel hint only without access, full wallpaper behind the app library.
- 0.40.0: frosted glass panels, colours and fonts apply at once, drag to move and resize quick settings blocks, undo and redo.
- 0.39.0: quicker quick-settings taps, network names, copied text kept 29 hours, phone popup swiped away, TV and music controls in the notch window, button size setting.
- 0.38.0: one-tap radio switches behind the control centre; tidier notch window; new reply box; tapping a notification opens its app.
- 0.29.2: switches stay visible with a light accent colour.
- 0.30.0: control centre from a right-side pull in any app; TV mouse tab always listed; unknown voice sentences are searched; copyable TV report.
- 0.30.1: App Library opens without bounce or falling icons; calmer press feedback.
- 0.31.0: circular action dial from the ball or a chosen edge; notification card with sender picture; faster page turning.
- 0.32.0: edge sidebar replaces the floating ball; left pull shows Vyom+ notifications; control centre editor with colours, shapes, icons and drag; compact floating notification card.
- 0.33.0: reply from the notification card; sidebar size, strength, position, quick apps and notes; notes and clipboard screen; moving keypad and fingerprint.
- 0.34.0: compact notch card with icon buttons; new notification panel; Back and Home close pulled panels; movable control centre sections and user switch; open button on large home folders.
- 0.35.0: the edge sidebar is a turning 3D wheel with Navigate, Tools, Apps and Notes sections; text and voice notes.
- 0.36.0: the wheel redrawn as one solid dial on the screen edge, with sections in its hub and named icons. New notification panel and control centre; settings links moved into a three-dot menu.
- 0.36.1: the notch card is large enough to hide the system popup; a setting keeps it compact instead.
- 0.37.0: Vyom Drop and Vyom Orbit have their own settings pages, as does the notification panel; see-through notification panel with Clear all; tap the notch to open; system shade sent away more firmly.
- 0.37.1: the panels can be pulled from just below the status bar, where the system shade does not listen.
- 0.38.0: one-tap radio switches behind the control centre; tidier notch window; new reply box; tapping a notification opens its app.
- 0.26.0: app cloning fixed: setup stays inside Android, and the launcher can now reach the clone space.
