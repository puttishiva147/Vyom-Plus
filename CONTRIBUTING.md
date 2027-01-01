# Contributing to Vyom+

Thank you for considering a contribution. This project values focused changes, reproducible bug reports and honest documentation.

## Before you start

1. Read the [README](README.md), [TV protocol](PROTOCOL.md) and relevant documents in [docs/](docs/).
2. Search existing issues before opening a new one.
3. For a substantial change, open an issue first so the scope and compatibility impact can be discussed.
4. Never include signing keys, passwords, pairing tokens, personal data or private device logs in a commit or issue.

## Current source layout

The Android Studio project is currently stored as a Base64-encoded ZIP in `vyom-plus-bundle.txt`. The CI workflow extracts it and applies the checked-in patch/customization scripts. This is not yet the usual source-first Android repository layout. Read [Repository maintenance](docs/REPOSITORY_MAINTENANCE.md) before changing the bundle or patch pipeline.

Do not manually edit generated output and assume it will survive the next CI run. Identify the authoritative source or patch step first.

## Development expectations

- Preserve the separate Vyom+ app identity and package `com.shiva.vyomplus`.
- Keep the existing official Vyom+ logo and visual identity.
- Do not merge Vyom+ into the VYOM TV application.
- Do not introduce Firebase; the current integration explicitly does not use it.
- Keep TV requests compatible with the documented protocol and private-network pairing model.
- Request only Android permissions needed for a clearly described feature.
- Keep changes focused; avoid unrelated refactors and dependency upgrades.

## Pull request checklist

- [ ] Explain the user-visible problem and the change.
- [ ] Link the related issue or design/specification.
- [ ] Include device model, Android version and OEM details for device-specific changes.
- [ ] Describe permissions, network behaviour and privacy impact.
- [ ] Update documentation when behaviour or limitations change.
- [ ] Run the relevant build or tests and include the workflow result.
- [ ] Add genuine screenshots or recordings for UI changes; do not use concept mockups as evidence.
- [ ] Confirm no secrets, signing material or personal data are included.

## Reporting bugs

Use the Bug Report issue template. Include exact steps, expected behaviour, actual behaviour, reproducibility and relevant logs with sensitive values removed.

## Code of conduct

Participation is subject to the [Code of Conduct](CODE_OF_CONDUCT.md).
