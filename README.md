<div align="center">

<img src="vyom-plus-logo.svg" alt="Vyom+ app logo" width="112" />

# Vyom+

**A considered home-screen experience for Android, with a native companion for VYOM.**

[Overview](#product-overview) · [Vyom+ Home](#vyom-home) · [TV Connect](#tv-connect) · [Visual Preview](#visual-preview) · [Build](#build)

</div>

---

## Product overview

Vyom+ brings two distinct experiences together in one phone app, built in the VYOM design language:

- **Vyom+ Home** — a phone home-screen replacement (launcher).
- **TV Connect** — a companion for pairing with VYOM on your TV, with remote control, keys, voice and activity.

Vyom+ is a separate Android app and repository (`com.shiva.vyomplus`). It does not modify, include or replace VYOM (the Google TV launcher). **No Firebase.**

## Vyom+ Home

A customizable Android home screen with app access, widgets, navigation gestures and a VYOM-inspired visual system.

### Core experience

| Area | Capabilities |
|---|---|
| Home | Multiple app pages, configurable grid (3–6 columns × 4–7 rows), 4-app dock, all-apps control, page indicators and notification dots |
| Clock | VYOM-style dot-matrix clock; BIG, SMALL or OFF; 12/24-hour format, date, battery percentage and blinking colon |
| Widgets | Native Android widgets from installed apps on a swipe-left widgets page; add, configure and remove |
| All apps | Installed-app access, instant search, website entry and web search; hide apps and restore them |
| App menu | Long-press actions to add/remove Home, add/remove Dock, hide, view app info and uninstall |
| Quick panel | Torch, volume and brightness sliders, auto-rotate, and shortcuts for Wi-Fi, Bluetooth, airplane mode, location, sound, battery and display |
| Navigation | Swipe up for apps; swipe down for notification shade, quick panel or search; double-tap to lock; long-press for settings; Home returns to page one |
| Accessibility tools | Optional “Vyom+ Navigation” service for Back, Recents, Lock, Screenshot, Power menu and the shade. It does not read the screen |
| Look | Six accent colours, circle/squircle/square icons, icon sizing, app-name visibility and dots, solid or system wallpaper |
| Feel | Haptics and animations can be enabled or disabled |
| TV entry points | The “TV” chip on the clock and a quick-panel tile open TV Connect |

### Left App Library

The newer App Library experience replaces the traditional full-screen app drawer with a left-side library.

- The dock's central 9-dot control opens the library with one tap.
- An inward swipe from the left screen edge opens the same surface.
- Search finds installed, launchable apps by label or package name and launches them directly.
- Apps are organized dynamically into expandable categories using installed-app metadata, labels and package identifiers; the app catalogue is not hardcoded.
- Original app icons, long-press app actions and installed-app discovery are retained.

### Current scope and limitations

The following are explicit scope limits, not implied capabilities: no icon packs, no home-screen folders, no drag-and-drop rearranging (use the long-press menu), no app shortcuts/long-press jump actions, and no built-in weather (use an Android weather widget). A normal app cannot replace Android's system navigation bar or lock screen.

## TV Connect

TV Connect is the phone companion for VYOM on your TV. Open it from the TV chip, the quick panel or Settings.

Its visual language follows VYOM: Graphite `#0B0B0C`, Panel `#111113`, Edge `#2A2A2F`, Ivory `#EDEDEA`, Ember `#FF4D2E`, Dim `#808086`, Ghost `#1E1E22`, monospace typography and the dot-matrix “V” logo.

### Features

| Tab / feature | What it provides | Requirement |
|---|---|---|
| PAIR | Scan the QR shown by VYOM (VYOM menu > Pair phone) or enter IP + code. Pairing is saved. Only private-network IPs are accepted. | VYOM as-is |
| REMOTE | Touchpad, click, long press, drag, scroll strip, D-pad, OK, back/home/recents, volume, Spotlight, Terminal, TV notifications, power and screenshot | VYOM as-is; “Vyom Input” accessibility service enabled on TV; D-pad/OK need Android 13+ on TV |
| KEYS | Live typing into the TV's focused field, enter/backspace, copy/paste/cut/select-all | Same as REMOTE |
| VOICE | Phone microphone; COMMAND mode maps speech to VYOM commands, TYPE mode dictates into the TV field; English and Hindi | VYOM as-is; phone speech service (often needs internet) |
| ACTIVITY | Connection state, TV input-service state, TV API level and a live log of sent/received activity | VYOM as-is |
| Reconnect | Status poll every 2.5 seconds, exponential back-off (1–8 seconds), automatic recovery and phone notification on loss/recovery | VYOM as-is |
| Live TV → phone events | TV notification mirroring into phone notifications through `GET /events` (Server-Sent Events) | **VYOM patch** `docs/vyom-events.patch` |

## Connection design

See [docs/PROTOCOL.md](docs/PROTOCOL.md).

VYOM already runs a token-protected HTTP server on the TV (`RemoteServer`, port 8765..8775, `X-Vyom-Key`). Vyom+ is a native client of that server (`GET /s`, `POST /e`).

Because VYOM has no push channel, a small, backward-compatible addition is provided as a patch: `GET /events` using Server-Sent Events. Old Vyom+ builds and the existing phone web page keep working. Vyom+ detects a missing `/events` endpoint (404) and falls back to polling.

## Visual preview

The supplied reference set covers the following Vyom+ screens and states:

| Preview | What is shown |
|---|---|
| Home screen | Dot-matrix clock, search widget, app shortcuts, page indicator and dock |
| Home screen widgets | Folder cards, RAM usage and junk-data cards |
| Music widgets | Playback controls, current track and recently played content |
| Health and activity widgets | Steps and sleep cards |
| Screen-time widget | Usage summary and app-time visualization |
| Category folder | Social category, app search, app grid and folder editing controls |
| App Library | Category grid, app counts, search and library controls |
| Quick panel | Connectivity toggles, media controls, brightness, volume and system shortcuts |
| Locked folder | Vyom+ PIN entry and biometric unlock affordance |

> Preview image files are not yet stored in this repository. The descriptions above document the supplied reference set without linking to missing or external image files.

## Build

- Push to GitHub: the **Build Vyom+ APK** workflow produces the `Vyom-Plus-debug-apk` artifact.
- Or open the project in Android Studio with JDK 17.
- QR scanning uses Google Play services' code scanner (`play-services-code-scanner`); this is not Firebase.

## Latest launcher updates

### 0.3.3

- Exposes Private Space and Lock Screen Studio directly in the app drawer.
- Adds left/right lock-screen shortcut choices to the Lock Screen Studio design preview.
- Persists clock style, colour, position and shortcut preview selections.
- The preview does not override Android/OEM lock-screen UI or system shortcuts; wallpaper selection applies to the lock-screen wallpaper where supported.

### 0.3.5 — Left App Library

- Replaces the traditional full-screen app drawer with a single left-side App Library.
- The dock's central 9-dot control opens the library on one tap; a left-edge inward swipe opens the same surface.
- Searches installed launchable apps by label or package name and launches directly from results.
- Organizes apps dynamically into expandable categories using installed app metadata and app labels/package identifiers; no app catalogue is hardcoded.
- Keeps original app icons, long-press app actions and existing installed-app discovery intact.
- The old drawer composable and its drawer-only Settings tile are removed from the generated launcher source.

## Engineering status and known limitations

- The repository documents an approximately 2,200-line Kotlin implementation. It was **not compiled or run at the time of the original implementation notes**; build and on-device verification remain necessary before treating it as release-verified.
- Launcher areas requiring on-device checking include widget bind/configure dialogs, icon re-masking, torch, brightness and shade.
- VYOM has no “tasks” concept, so there are no tasks to sync. The dashboard reflects what VYOM actually exposes: connection, Vyom Input state, commands and events.
- Transport is plain HTTP on the home Wi-Fi (as VYOM's own server is), and the pairing code is the session token. TLS with a fingerprint in the QR and revocable per-device tokens are not built; they require a larger VYOM change.
- TV notification mirroring needs a TV-side `NotificationListenerService` in VYOM that publishes `notify` events to `EventBus`. The patch provides the bus and endpoint, not the listener.
- There is no background service: reconnect and notifications work while the app process is alive.
- Remote control does not cover other TV vendors' protocols (HDMI-CEC, Samsung, LG, etc.); it controls VYOM's TV.
- The Browser “Add to VYOM Home / website shortcuts” feature belongs to VYOM and is out of scope here.

---

<div align="center">

**Vyom+** · Android home-screen experience and VYOM companion

</div>

---

<table>
  <tr><td align="center" bgcolor="#111111">
    <a href="https://shiva-technologies-group.vercel.app/"><img src="STG-logo.svg" alt="Official Shiva Technologies Group logo" width="180" /></a>
    <br /><strong>Part of the SHIVA TECHNOLOGIES GROUP (STG) portfolio</strong>
  </td></tr>
</table>

## Credits

- **Product / platform:** Vyom+
- **Corporate portfolio:** SHIVA TECHNOLOGIES GROUP (STG)
- **Founder and project creator:** Putti Shiva Mallaya
- **Official corporate website:** https://shiva-technologies-group.vercel.app/
