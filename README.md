# Vyom+

Two things in one phone app, in the VYOM design language. Separate app, separate repo, package `com.shiva.vyomplus`.
It does not modify, include or replace VYOM (the Google TV launcher). **No Firebase.**

1. **Vyom+ Home**: a complete replacement for your phone's home screen (launcher), described next.
2. **TV Connect**: the companion that pairs with VYOM on your TV (remote, keys, voice, activity), described after.

## Vyom+ Home (phone launcher)

Make it your home: open the app, long-press empty space > HOME SETTINGS > ACCESS > "Vyom+ is my home app" > SET
(or Android Settings > Apps > Default apps > Home app).

| Area | What you get |
|---|---|
| Home | Pages of apps (grid 3-6 columns x 4-7 rows), 4-app dock plus an all-apps button, page dots, notification dots on icons |
| Clock | Dot-matrix clock in the VYOM style (also BIG, SMALL or OFF), 12/24 h, date, battery %, blinking colon |
| Widgets | Real Android widgets from any app (weather, calendar, music, notes...) on a swipe-left widgets page; add, configure, remove |
| All apps | Swipe up. Instant search; type a website or press search to search the web. Hide apps (and bring them back) |
| App menu | Long-press: add/remove Home, add/remove Dock, hide, app info, uninstall |
| Quick panel | Torch, volume and brightness sliders, auto-rotate, shortcuts to Wi-Fi, Bluetooth, airplane, location, sound, battery, display |
| Navigation | Swipe up: apps. Swipe down: notification shade, quick panel or search (your choice). Double-tap: lock. Long-press: settings. Home button: back to page 1 |
| Accessibility tools | Optional "Vyom+ Navigation" service gives Back, Recents, Lock, Screenshot, Power menu and the shade. It does not read your screen |
| Look | 6 accent colours, circle/squircle/square icons, icon size, app names on/off, wallpaper: dots, solid or your system wallpaper |
| Feel | Haptics and animations on/off |
| TV | The "TV" chip on the clock and a tile in the quick panel open TV Connect |

Honest limits of Vyom+ Home: no icon packs, no home-screen folders, no drag-and-drop rearranging (use the long-press menu),
no app shortcuts/long-press jump actions, no weather of its own (use any weather widget), no on-screen nav buttons
(gestures plus the quick-panel buttons instead). Replacing the system's own nav bar or lock screen is not possible for a normal app.

## TV Connect (companion for VYOM on your TV)

Open it from the TV chip, the quick panel, or Settings.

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

- **Not compiled or run yet** (no Android SDK was available where this was written, ~2,200 lines of Kotlin). Build it with the
  included GitHub Actions workflow or Android Studio and fix anything the compiler reports; expect a few small errors.
- Launcher parts that need on-device checking: widget bind/configure dialogs, icon re-masking, torch, brightness, shade.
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


## Latest launcher update — 0.3.3

- Exposes Private Space and Lock Screen Studio directly in the app drawer.
- Adds left/right lock-screen shortcut choices to the Lock Screen Studio design preview.
- Persists clock style, colour, position, and shortcut preview selections.
- The preview does not override Android/OEM lock-screen UI or system shortcuts; wallpaper selection applies to the lock-screen wallpaper where supported.


## Vyom+ 0.3.5 — Left App Library

- Replaces the traditional full-screen app drawer with a single left-side App Library.
- The dock's central 9-dot control opens the library on one tap; a left-edge inward swipe opens the same surface.
- Searches installed launchable apps by label or package name and launches directly from results.
- Organizes apps dynamically into expandable categories using installed app metadata and app labels/package identifiers; no app catalogue is hardcoded.
- Keeps original app icons, long-press app actions, and existing installed-app discovery intact.
- The old drawer composable and its drawer-only Settings tile are removed from the generated launcher source.
