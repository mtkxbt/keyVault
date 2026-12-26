# PROGRESS.md

Living handoff based on the current codebase only.

## Current State

- Local-only encrypted BIP39 seed vault implemented for web, native Android, and Ubuntu Tauri desktop, with a shared sealed `.ksv` envelope (PBKDF2 310000 + AES-GCM).
- Vault lifecycle: numeric Master PIN setup/unlock, auto-lock (1/5/15 min), failed-attempt cooldown, wipe at 3/5/10 tries, PIN rotation, and local wipe/reset.
- Seeds UI: generate/import 12- or 24-word phrases, BIP39 match chips, checksum validation, EVM + BIP84 address derivation, search by title/address, masked reveal, 30s clipboard wipe.
- Web persistence uses IndexedDB (`keyvault_vault_db`) with `localStorage` fallback; Android stores `primary_envelope.ksv` in app files.
- `.ksv` export/import with merge or replace; web shows this directly, desktop/Android keep it under Advanced.
- USB AOA sync (`KVUS` v1) between Android and Linux desktop exchanges sealed envelopes only; incoming PINs are verified locally; merge is additive.
- Light/dark/system theme with shared tokens; Android `FLAG_SECURE`, no `INTERNET` permission, sensitive clipboard flag; Tauri CSP locked to IPC.
- Offline indicator on web; Android tracks background time for auto-lock.

## Needs Testing / Review

- No automated tests in the repo; lock/unlock, wipe, theme, seed CRUD, and `.ksv` round-trips need manual checks on web, Android, and desktop.
- USB sync, udev access, fresh-device restore, and cancel/disconnect cleanup need a physical Android phone plus Linux desktop.
- Cross-platform `.ksv` compatibility (web ↔ Android ↔ desktop) and additive USB merge vs replace still need end-to-end verification.
- Legacy `password` / `descriptor` / `note` records are preserved in the envelope, but the Seeds grid hides them; composer/inspector still contain those form branches.
- Duplicate release workflows (`release.yml` and `android-release.yml`) both trigger on `v*` tags.
- Leftover AI Studio artifacts: unused `@google/genai` / `express` / `dotenv` deps and unrelated `public/assets/aistudio/` design docs (`metadata.json` still references Gemini capability).
- Android tree has no checked-in Gradle wrapper; local builds depend on a system `gradle`.

## Next Steps

- [ ] Placeholder: next feature or fix
- [ ] Placeholder: cross-target verification pass
- [ ] Placeholder: follow-up cleanup or review
