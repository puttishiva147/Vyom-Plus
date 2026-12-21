# Vyom+ App Library — Dynamic Category Folders

## Approved visual system

- Preserve the existing VYOM+ black theme and system palette.
- App Library header contains only the title, live installed-app count, Settings and Close. No brand logo and no Private button.
- Search remains directly below the header.
- Render category folders as large rounded-square cards in a two-column grid.
- Use the approved ivory/white dotted category symbols with restrained Ember (#FF4D2E) accents, thin grey borders and short orange-red corner strokes.
- Keep category symbols slightly smaller than the earlier oversized mockup; never show installed app logos on the category overview.
- Avoid glow, gradients, game-like decoration and unnecessary motion.

## Runtime behaviour

- Discover launchable applications from Android PackageManager at runtime.
- Classify each installed app from Android application category metadata first, then its real app label/package identifier as a fallback.
- Do not maintain a hardcoded catalogue of installed apps or fixed per-category membership.
- Create a category card only when that category has one or more visible apps. Update counts and membership when the installed-app list changes.
- Keep a safe Others category for apps that cannot be confidently classified.
- Respect the active VYOM+ branch and hidden-app state.

## Category folder contents

- Tapping a category card opens a dedicated native folder screen.
- The folder screen shows only apps classified into that category, with their original installed app icons and readable labels.
- Tapping an app launches it; long-press retains the existing app-specific action menu.
- Search filters the currently visible categories or the apps inside the open category.
- Back returns from a category folder to the category overview; it must not exit the whole App Library.
- The overview and folder contents remain native Jetpack Compose UI. No WebView or HTML screen.
