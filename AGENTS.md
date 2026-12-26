# AGENTS.md

Static rules for this repo. Inspect source directly; do not rely on git history.

## Targets, stack, builds

- **Web:** React 19 + TypeScript + Vite 8 + Tailwind CSS v4 (`src/`). Scripts: `npm install`, `npm run dev` (port 3000), `npm run build`, `npm run lint` (`tsc --noEmit`).
- **Android:** Kotlin + Jetpack Compose (`android/`, `com.keyvault.app`, minSdk 26, targetSdk 35, JDK 17). Build: `gradle -p android assembleRelease`.
- **Linux desktop:** Tauri v2 shell around the web UI (`src-tauri/`, Ubuntu `.deb`). Build: `npx @tauri-apps/cli@^2 build --bundles deb`.
- **Release CI:** `.github/workflows/release.yml` (APK + `.deb`). All three targets share UI flow, light/dark theme, security rules, and the sealed `.ksv` envelope.

## Architecture

- Web entry: `index.html` → `src/main.tsx` → `src/App.tsx`. Session: `src/hooks/useVaultSession.ts`.
- Theme: `src/index.css`, `public/theme-init.js`, `src/hooks/useTheme.ts`; Android `ui/theme/KeyVaultTheme.kt` and `res/values/colors.xml`.
- Core web dirs: `src/components/`, `src/crypto/`, `src/storage/`, `src/hooks/`, `src/utils/`, `src/types/`, `src/constants/`.
- Android: `MainActivity.kt`, `ui/VaultViewModel.kt`, `crypto/`, `storage/`, `usb/`, `model/VaultModels.kt`.
- Desktop USB: `src-tauri/src/lib.rs`, `src-tauri/src/usb_sync.rs`, `src-tauri/udev/70-keyvault-usb.rules`, `src-tauri/tauri.conf.json`.

## Rules and conventions

- Keep web, Android, and desktop in visual and security parity unless a target is gated. USB sync is desktop + Android only. Web keeps direct `.ksv` export/import; desktop/Android put `.ksv` under Advanced.
- Preserve theme tokens, Inter + JetBrains Mono, pill inputs (`h-11`, `rounded-input`), `rounded-[18px]` cards, `max-w-[1440px]`, and page gutters (`px-4 sm:px-6 lg:px-8`, `pt-8 pb-10`). Use CSS variables / `KeyVaultColors`; do not add one-off colors.
- Seeds UI is seedphrase-only. Keep decrypt/re-encrypt compatibility for legacy `password`, `descriptor`, and `note` records.
- Numeric PIN is 4–16 digits. Inputs use `NO_SUGGESTIONS_INPUT_PROPS`. Secrets stay masked until a 30s reveal; clipboard auto-wipes after 30s.
- USB sync exchanges sealed envelopes only. PINs stay local. Merge is additive (ID + seed fingerprint); edits/deletes are not propagated.
- Stay offline: no network, telemetry, cloud backup, Android `INTERNET`, or extra Tauri plugins. Keep `vite.config.ts` HMR/`DISABLE_HMR` and the asset-copy plugin unless asked.

## Protected unless explicitly requested

- Crypto/KDF/cipher params (PBKDF2-HMAC-SHA256 310000, AES-GCM) and `.ksv` envelope schema.
- AndroidManifest hardening (`allowBackup="false"`, no `INTERNET`, `FLAG_SECURE`), Tauri CSP/capabilities, USB `KVUS` v1 framing, udev rule.
- Storage keys (`keyvault_vault_db`, `keyvault_theme`, `keyvault_zoom`) and bundled BIP39 wordlist.

## Verify before finishing

- `npm run lint` and `npm run build`.
- If Android changed: `gradle -p android assembleRelease` (or debug).
- If Tauri/USB changed: desktop `.deb` build. USB needs a physical phone + Linux host.
- Manually check lock/unlock, theme, seed add/edit/reveal/copy, `.ksv` export/import, and target-specific USB/Advanced backup UI.
