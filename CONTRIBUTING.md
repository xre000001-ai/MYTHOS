# Contributing to MYTHOS

Thank you for helping build a clean, neutral, modern Android media hub!

## Ground Rules
1. **Clean-room contributions only** — do not copy code from GPLv3 or noncommercial third-party repositories.
2. **Stay neutral** — PRs introducing copyrighted streams, pirated playlists, hardcoded API keys, or DRM circumvention will be closed.
3. **Zero-Box UI discipline** — use `:core:designsystem` tokens (`MythosColors`, `MythosInputField`, `HairlineProgressBar`). Avoid heavy card borders and opaque boxes.

## Development Workflow
1. Fork and create a feature branch (`feat/subtitle-preview`).
2. Add or update unit tests in the relevant `:core:*` module.
3. Verify locally:
   ```bash
   gradle testDebugUnitTest :app:lintDebug :app:assembleDebug
   ```
4. Open a pull request using the repository template.
