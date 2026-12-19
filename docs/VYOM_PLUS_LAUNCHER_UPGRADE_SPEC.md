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
