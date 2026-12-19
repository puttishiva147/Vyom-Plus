# VYOM+ Launcher Customization Upgrade

Status: Approved implementation scope. This document is a requirements baseline, not a claim that the features are already implemented.

## Product constraints
- Preserve the existing VYOM+ Android architecture, current working features, profile model, and synchronization with the original VYOM experience.
- Keep the official VYOM dotted visual identity recognizable and consistent.
- Do not replace working functionality with mock UI or placeholder controls.
- Persist user layout and appearance settings across app restarts and profile changes.

## 1. Home screen and edit mode
- Remove the permanently visible Add Widgets control from the normal home screen.
- Show Add Widgets only while the launcher is in Edit Mode.
- Show remove (×) controls only in Edit Mode; never show them as permanent widget content.
- After adding a widget, render the real widget/card and return to the normal home screen without edit controls.
- Support multiple widgets, stable layout persistence, and smooth entry/exit transitions.

## 2. Official VYOM Dot icon language
- Apply the official VYOM dot visual language consistently to launcher icons, folders, dock, app drawer, and widget surfaces.
- Preserve recognizable app identity and legibility; do not force an unreadable generic dot glyph over every app.
- Provide dark and light dot variants and consistent sizing, padding, and alignment.

## 3. Clock styles
- Digital, analog, dot-matrix, minimal, and flip-style clock presentations.
- User-adjustable clock size, placement, date visibility, and time format.
- Clock styles must remain functional and update from system time.

## 4. Icon customization
- Per-icon and global icon size, shape, spacing, and placement controls.
- Support compatible icon packs and the official VYOM Dot theme.
- Preserve app labels and accessible descriptions.

## 5. Dock customization
- Bottom, floating, top, and hidden dock modes.
- Adjustable position, size, icon count, spacing, background, and transparency.
- Dock changes must not obstruct system navigation or app content.

## 6. App drawer
- Grid, list, and category layouts with app search.
- Adjustable columns, icon size, and spacing.
- Consistent VYOM Dot styling and functional app launching.

## 7. Long-press editing and free placement
- Long-press apps, widgets, folders, and empty home-screen areas to enter contextual edit actions.
- Drag and drop elements to user-selected positions; support resizing, remove, add, folder creation, and dock placement.
- Provide undo/cancel and explicit save/apply behavior.
- Avoid accidental launches while dragging and provide clear drag handles or selection feedback.

## 8. Touch target controls
- Allow touch-target size to be adjusted independently of visual icon size.
- Allow supported target placement/offset adjustment.
- Enforce minimum accessible touch dimensions and prevent overlapping hit regions from making controls unusable.

## 9. Widget and card system
- Functional clock, weather, calendar, music, storage, battery, tasks, reminders, quick-settings, and custom information cards.
- Support multiple card sizes, resizing, repositioning, and per-card appearance.
- Only expose data-backed widgets when the required data source/permission is available; show honest permission or unavailable states.

## 10. Folder system
- Grid, stack, preview, large, and compact folder presentations.
- Rename, move, resize, custom background/icon, and app grouping.
- Folder contents must remain accessible and survive restart.

## 11. Theme system
- Dot Dark, Dot Light, Mono, Soft, and Classic theme presets.
- Independently configurable icon, clock, dock, folder, and widget appearance.
- Wallpaper customization without breaking contrast or readability.

## 12. Motion and transitions
- Fade, slide, zoom, and cube page transitions where supported.
- Smooth app/folder open, drag/drop, and widget resize motion.
- Adjustable animation speed and a reduce-motion option.
- Avoid animation jank and respect Android accessibility/system animation settings.

## 13. Layout and profiles
- Multiple home-screen pages, configurable grid, and optional free placement.
- Save, restore, and reset layouts.
- Keep layout customization independent per existing VYOM+ profile/branch.
- Do not alter the original VYOM experience while extending VYOM+.

## 14. QA and release gates
- Verify widget add/remove controls are only visible in Edit Mode.
- Verify drag, resize, free placement, dock, folders, themes, and layout persistence.
- Verify app launching, profile separation, synchronization, accessibility, and screen-size behavior.
- Test on supported Android versions and physical-device densities.
- No mock-only feature claims; document any feature that cannot be implemented because Android or an app data provider does not expose the required capability.
- Build and install a debug APK, inspect build logs, and run regression checks before preparing a release APK.

## Suggested implementation order
1. Fix home-screen widget/edit-mode behavior and layout persistence.
2. Establish VYOM Dot design tokens and icon treatment.
3. Implement long-press edit, drag/drop, resizing, and touch-target controls.
4. Implement dock, drawer, clock, folders, widgets/cards, and theme settings.
5. Add transitions, accessibility options, profile persistence, and regression testing.

## Acceptance criteria
A feature is complete only when it is implemented in the existing Android source, builds successfully, works on-device, persists correctly, and passes its relevant regression checks. A requirements document or visual mockup alone does not count as implementation.


## Additional product requirements — Privacy, Settings and built-in apps

### Hidden Apps and security
- Add a dedicated Hidden Apps area in the app drawer, protected by a user-configured app-lock PIN and Android biometric prompt (fingerprint/biometric where the device supports it).
- Hidden apps must be excluded from normal drawer and launcher search results while locked. Unlocking must be explicit; returning from the protected area must relock it.
- Provide clear hide/unhide controls and persist the hidden state. Never auto-hide an app merely because it was launched frequently. Usage history may power optional suggestions, but the user must confirm every hide action.
- Use AndroidX BiometricPrompt and secure local credential handling; never store a raw PIN.

### App cloning
- Provide a Clone Manager UI that clearly distinguishes supported isolated clones from ordinary shortcuts.
- Do not claim that a shortcut is an independent clone. True independent app instances require an Android-supported isolated profile/container or app-specific multi-account support. If unavailable, explain that cloning is unsupported for that app and offer a normal shortcut only when the user chooses it.
- Never silently clone apps or access another app's private data.

### Dedicated Settings application
- Add a dedicated VYOM+ Settings entry in the app drawer, with a professional searchable settings surface and grouped categories: Home Screen, Appearance, Icons, Dock, App Drawer, Widgets, Folders, Privacy, Security, Gestures, Animations, Haptics, Profiles & Sync, and About.
- Settings must open the relevant functional controls, persist changes, respect profile isolation, and expose reset/restore actions with confirmation.

### Built-in VYOM+ apps
- Add first-party Browser, Calendar and Clock entries only when their screens are implemented and functional. Browser must load real web pages; Calendar must show real dates/events and support user event creation; Clock must provide working alarms, timers and stopwatch or delegate to installed system components with correct intents.
- Do not present placeholder screens or nonfunctional icons as finished apps.

### Motion and touch feedback
- Add consistent micro-interactions for taps, selection, opening/closing screens, drawer transitions, folders, widgets and settings navigation.
- Respect the system animator scale/reduce-motion preference and VYOM+ animation toggle. Haptics must be configurable and use appropriate short feedback, not vibrate on every recomposition.
