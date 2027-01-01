<div align="center">

<img src="vyom-plus-logo.svg" alt="Vyom+ official app logo" width="104" />

# Vyom+

**A native Android home-screen experience, with a companion interface for VYOM on TV.**

[Features](#features) · [Architecture](#how-the-repository-builds) · [Build](#build) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

[![Build Vyom+ APK](https://github.com/puttishiva147/Vyom-Plus/actions/workflows/build-apk.yml/badge.svg)](https://github.com/puttishiva147/Vyom-Plus/actions/workflows/build-apk.yml)
[![Android](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Language](https://img.shields.io/badge/app-language-Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)

</div>

---

## About

Vyom+ is an Android application with two related experiences:

- **Vyom+ Home** — a customizable home-screen replacement for Android phones.
- **TV Connect** — a phone-side companion for pairing with and controlling a TV running VYOM.

Vyom+ is a separate application with its own package identity (`com.shiva.vyomplus), settings and lifecycle. It does not replace or modify the VYOM TV application. The phone-to-TV connection uses VYOM's local-network HTTP interface. **Firebase is not used.**

This repository is maintained by **Putti Shiva Mallaya**.

## Features

### Vyom+ Home

| Area | Current capabilities |
| --- | --- |
| Home screen | Multiple pages, configurable grid, dock, page indicators and notification dots |
| App Library | Left-edge gesture and central 9-dot dock control; searchable, dynamically categorized installed apps |
| Widgets | Android app widgets on a dedicated page; add, configure and remove |
| App management | Launch, hide/restore, app information, uninstall and Home/Dock actions |
| Clock | Dot-matrix clock, date, battery percentage and 12/24-hour settings |
| Quick panel | Brightness and volume controls, torch, rotation and system shortcuts |
| Navigation | Configurable gestures for app library, notifications, quick settings, search and lock |
| Personalization | Accent colours, icon shapes and sizes, labels, wallpaper, haptics and animation preferences |
| Accessibility | Optional navigation service for supported system actions |

### TV Connect

- Pair using a QR code or a private-network IP address and pairing code.
- Use touchpad, D-pad, keyboard, volume and supported system controls.
- Send text to the focused TV field.
- Use phone speech input for command or dictation modes.
- Inspect connection state and activity.
- Reconnect automatically while the app process is running.

See [PROTOCOL.md](PROTOCOL.md) for the phone-to-TV protocol and [docs/](docs/) for implementation notes.

## Screenshots and media

The official app mark is stored in [vyom-plus-logo.svg](vyom-plus-logo.svg). The repository does not currently include verified in-app screenshots or a recorded demo. They will be added here when actual device captures are available; no mockups are presented as product screenshots.

## How the repository builds

The Android project is currently packaged as a Base64-encoded ZIP in `vyom-plus-bundle.txt`. The GitHub Actions workflow:

1. Decodes and extracts the Android project.
2. Applies the checked-in feature patch and customization scripts.
3. Builds the debug APK with JDK 17 and Gradle 8.7.
4. Uploads the APK, source-repair archive and build logs as workflow artifacts.

This packaging approach is an implementation detail and a contributor limitation: the complete Android Studio project is not yet laid out as ordinary source files at the repository root. See [repository maintenance notes](docs/REPOSITORY_MAINTENANCE.md). Do not assume a successful build until the latest workflow run is green.

## Build

### Automated build

1. Open [Actions](https://github.com/puttishiva147/Vyom-Plus/actions).
2. Select **Build Vyom+ APK**.
3. Choose **Run workflow** on the branch you want to build.
4. Open the completed run and download the `Vyom-Plus-debug-apk` artifact.

A debug APK is for testing. It is not a Play Store release and may not be compatible with an already-installed build signed with a different key.

### Local Android Studio build

The repository currently does not expose the extracted Gradle project at its root. To build locally, first decode `vyom-plus-bundle.txt` as a ZIP, extract it, then follow the Android project's own Gradle configuration. The CI workflow is the authoritative, checked-in build procedure.

## Requirements

- Android device running a version supported by the packaged project.
- For local builds: Android Studio, JDK 17 and the Gradle version used by CI.
- For TV Connect: a VYOM installation on the same private network.
- Microphone access only when using voice input; notification access only for notification badges; accessibility access only for the optional navigation service.

Android and OEM restrictions may affect individual launcher, accessibility and system-control features.

## Privacy and network behaviour

- TV pairing is intended for private-network addresses.
- TV requests carry the pairing token in the `X-Vyom-Key` header.
- The current VYOM server uses plain HTTP on the local network; this is not end-to-end encrypted transport.
- Voice input uses the Android speech-recognition service available on the device and may require internet, depending on that service.
- Vyom+ does not claim to provide a background always-on connection. Reconnection and live activity are available while the app process is active.

Review [AndroidManifest.xml](AndroidManifest.xml) and [PROTOCOL.md](PROTOCOL.md) before enabling sensitive permissions or pairing a device.

## Known limitations

- No icon-pack support, home-screen folders or drag-and-drop rearrangement are documented in the current implementation.
- Android controls the system navigation bar and lock screen; a normal launcher cannot freely replace them.
- TV notification mirroring requires the corresponding TV-side VYOM event listener implementation.
- TV remote functions target VYOM, not arbitrary television vendors or proprietary remote protocols.
- Accessibility and device-specific controls require testing across Android versions and OEMs.

## Project documentation

- [TV communication protocol](PROTOCOL.md)
- [Repository maintenance and source layout](docs/REPOSITORY_MAINTENANCE.md)
- [Launcher upgrade specification](docs/VYOM_PLUS_LAUNCHER_UPGRADE_SPEC.md)
- [App Library folder specification](docs/APP_LIBRARY_FOLDER_SPEC.md)
- [App Library folder behaviour](docs/APP_LIBRARY_FOLDER_BEHAVIOUR.md)
- [App Library folder QA notes](docs/APP_LIBRARY_FOLDER_QA.md)

## Contributing

Contributions, bug reports and carefully scoped improvements are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request. Please report reproducible behaviour, Android version, device/OEM and relevant workflow run where possible.

## Credits and acknowledgements

- **Project creator and maintainer:** Putti Shiva Mallaya.
- **Android platform:** Android APIs and Android Open Source Project documentation.
- **Build tooling:** Kotlin, Gradle and GitHub Actions, as used by the project.
- **TV integration:** VYOM's existing local-network remote interface; Vyom+ remains a separate companion app.

Third-party names and marks belong to their respective owners. This section acknowledges technologies and integration points; it does not imply endorsement.

## License

**A project license has not yet been selected or added.** Until a license is included, do not assume that this public repository grants permission to reuse, redistribute or modify its code. A public GitHub repository is not automatically open-source licensed.

## Project identity

Vyom+ has its own app identity and official logo. It is a separate companion project and must not be confused with, or represented as a replacement for, VYOM.

---

<div align="center">

**Vyom+** · Built for Android

[Repository](https://github.com/puttishiva147/Vyom-Plus) · [Issues](https://github.com/puttishiva147/Vyom-Plus/issues)

</div>
