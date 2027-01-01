# Repository maintenance notes

## Current layout

This repository contains project documentation, the official Vyom+ SVG mark, Android manifest/resource references, a Base64-encoded Android project archive, patch payloads and Python scripts used by the CI build.

The Android Studio project is currently embedded in `vyom-plus-bundle.txt`; the root is not itself a conventional Gradle project. The build workflow reconstructs the project before compiling it.

## Build pipeline

The authoritative workflow is [build-apk.yml](../.github/workflows/build-apk.yml). In broad terms it:

1. Decodes `vyom-plus-bundle.txt` into a ZIP archive.
2. Extracts the Android project under the CI workspace.
3. Applies the organizer patch and Python customization scripts.
4. Runs `gradle :app:assembleDebug`.
5. Uploads the APK, source-repair archive and logs.

The workflow also publishes a latest APK release on successful builds from `main`. Review the workflow itself before relying on any release URL or artifact.

## Contributor implications

- The bundle and patch scripts are build inputs, not disposable generated files.
- A change to a patch script may affect the reconstructed source even when no Kotlin file is visible at repository root.
- Do not edit only a temporary extracted file; the change may be lost on the next workflow run.
- Validate patch application and the Android build in CI.
- Keep generated APKs, signing keys and local build output out of source commits.

## Recommended source-first migration

A future repository-maintenance task should make the extracted Android Studio project reviewable as ordinary tracked source files. That migration should preserve the existing package, app behaviour, branding, versioning and build outputs. It should be performed as a dedicated change with a clean build comparison—not mixed into unrelated feature work.

## Branding and ownership

Use the existing `vyom-plus-logo.svg` as the Vyom+ project mark. Keep the Vyom+ identity distinct from the VYOM TV app. Do not replace the logo with a generated approximation or imply that Vyom+ is the VYOM TV application.
