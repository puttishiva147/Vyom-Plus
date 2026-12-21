# App Library folder QA checklist

- [ ] Category overview renders two native rounded-square folder cards per row.
- [ ] Header has no logo and no Private button; Settings and Close remain functional.
- [ ] Installed apps are discovered at runtime and classified from Android metadata with label/package fallback.
- [ ] Category counts match visible, non-hidden installed apps; empty categories are omitted.
- [ ] Category cards show only custom white dotted symbols and restrained orange-red accents.
- [ ] Opening Communication (and every other category) shows only its matching installed apps with original app icons.
- [ ] App taps launch; long-press still opens the existing app action menu.
- [ ] Search works on the overview and inside an opened category; Back returns to the category overview.
- [ ] Hidden apps remain excluded and the current branch/profile data remains isolated.
- [ ] Existing launcher, Private Space, notes, widgets, dock and TV Connect regressions remain intact.
