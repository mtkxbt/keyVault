# keyVault

keyVault is a **local-only, encrypted seed phrase vault** available as a **web app**, a **native Android app** (Kotlin + Jetpack Compose), and an **Ubuntu Linux desktop app** (Tauri v2 `.deb`). It lets you generate, store, inspect, and back up BIP39 cryptocurrency recovery phrases completely offline—without accounts, cloud servers, telemetry, or sending your data over the internet.

All three platforms share the same **UI flow, light/dark theme, security rules, and sealed encrypted envelope format**:

- **Android ↔ Linux desktop:** Sync directly over a **USB data cable** using Android Open Accessory (AOA) mode. Only sealed encrypted vault envelopes cross the cable; no plaintext secrets or PINs are ever transmitted.
- **Web app:** Keeps its existing local-only **`.ksv` encrypted backup/restore** workflow unchanged.
- **`.ksv` recovery everywhere:** The same encrypted `.ksv` envelope remains compatible across web, Android, and Linux for offline disaster recovery. On Android and Linux, `.ksv` export/import lives under **Advanced · Encrypted backup (`.ksv`)**, while USB sync is the primary device-to-device flow.

---

## How the System Works

Most password managers upload your data to remote company servers. keyVault works like a physical safe locked inside your device:

1. **Everything stays on your device.** Your secrets are never transmitted over the internet or to any cloud service. USB sync only exchanges the sealed encrypted envelope between your own devices over a local cable.
2. **Nothing readable is ever saved at rest.** Every time you create, edit, or delete an entry, the entire vault is encrypted into a single sealed package (`.ksv` envelope) before being written to local storage.
3. **Your PIN is the only key.** Your numeric Master PIN derives a temporary unlocking key in memory—it is never stored on disk and is discarded the moment the vault locks.

```text
  Your Master PIN (4–16 digits)
         │
         ▼
  PBKDF2-HMAC-SHA256 (310,000 iterations + unique random 16-byte salt)
         │
         ▼
  Temporary 256-bit AES-GCM Key (active memory only, never saved)
         │
         ├──► Decrypts your vault while unlocked
         │
         └──► Cleared immediately on Lock, Auto-Lock timeout, or Wipe
```

### Sealed Envelope Format (`.ksv`)
Each vault snapshot is stored and exported as a versioned JSON envelope containing:
- `kdf`: `PBKDF2` with `SHA-256`, `310,000` iterations, and a random 16-byte base64 salt.
- `cipher`: `AES-GCM` (256-bit key, 128-bit authentication tag) with a fresh random 12-byte IV on every save.
- `securityState`: Failed attempt count, wipe threshold (`3` / `5` / `10`), cooldown lock timestamp, and inactivity auto-lock duration (`1` / `5` / `15` minutes).

---

## How Your Secrets Are Protected

### 1. Sealed Storage & Master PIN
- When you first open keyVault, you choose a **Master PIN** (`4` to `16` numeric digits only).
- Your PIN is never written to storage. It is stretched through **310,000 rounds of PBKDF2-HMAC-SHA256** to derive a 256-bit **AES-GCM** key that encrypts the entire vault as one authenticated ciphertext blob.
- Because all entries are encrypted together, even entry titles, word counts, and timestamps remain hidden from anyone inspecting browser storage or device files.

### 2. Automatic Locking & Memory Clearing
- Decrypted secrets exist only in temporary active memory while unlocked.
- You can lock immediately from the **`...` menu → Lock Vault**, or rely on the **Auto-Lock timer** (configurable to **1, 5, or 15 minutes** of inactivity).
- On Android, background time is also tracked so returning to the app after the timeout locks the vault immediately.
- Any in-progress USB sync is cancelled and its in-memory remote envelope/PIN cleared when the vault locks, auto-locks, wipes, the app goes to the background, or the USB connection drops.

### 3. Brute-Force Cooldown & Auto-Wipe
- Incorrect unlock attempts against your local vault are recorded locally in the vault envelope.
- Starting on the 3rd failed attempt, keyVault enforces an exponentially increasing **waiting cooldown** before another try is allowed.
- Reaching the configured **maximum failed attempts limit** (**3, 5, or 10 attempts**) automatically **wipes the local encrypted vault** from the device.
- **Incoming USB vault PINs are verified locally and separately:** the receiving device decrypts only the incoming envelope in memory to verify that PIN, throttles wrong incoming attempts (starting at the 3rd failure, with exponential delays up to 5 minutes), and **never** changes the local vault's failed-attempt counter, cooldown, or auto-wipe state.

### 4. Shoulder-Surfing & Clipboard Safety
- **Masked by default:** Opening a seed card displays numbered placeholders (`••••••`) and hides derived wallet addresses.
- **30-second auto-hide:** Tapping the **Reveal** button shows the recovery words and derived addresses for **30 seconds**, then masks them again automatically.
- **30-second clipboard auto-wipe:** Copying a seed phrase or derived address starts a **30-second countdown** tracked at the session level so it continues even if you close the card modal, clearing the clipboard when it reaches zero (or immediately when you tap **Clear** or wipe the vault).

### 5. Autofill, Keyboard & OS-Level Protections
- **Browser autofill & suggestions disabled:** Inputs and textareas suppress browser autofill, autocorrect, spellcheck, and password manager popups while keeping keyVault's built-in offline **BIP39 matches** chips working.
- **Android hardening:** The native app disables keyboard autocorrect, flags copied secrets as sensitive (`android.content.extra.IS_SENSITIVE` on Android 13+), blocks screenshots and recents previews via `FLAG_SECURE`, disables cloud/ADB app backups (`allowBackup="false"`), and declares **zero `INTERNET` permissions**.
- **USB sync security:** Uses Android Open Accessory (AOA) mode directly—not ADB, not a network service. Only sealed AES-GCM envelope JSON is exchanged over the USB cable; the remote envelope is validated with strict size/KDF/cipher/security-state bounds and is kept only in memory until you confirm merging or replacing. PINs are never sent over USB; each device verifies the other vault's PIN locally.

---

## What You Can Store

The **Seeds** vault interface focuses on **BIP39 Seed Phrases**:
- **Generate offline:** Create cryptographically random **12-word** or **24-word** English BIP39 recovery phrases directly on your device.
- **Type or paste existing phrases:** Real-time **in-app `BIP39 matches` chips** assist when typing partial or misspelled words without relying on your browser or keyboard dictionary.
- **Automatic validation:** Every word is checked against the bundled 2,048-word BIP39 wordlist along with live **SHA-256 checksum verification** before saving.
- **Live derived wallet addresses:** Valid seed phrases automatically derive and display both:
  - **EVM address** (`0x...`, EIP-55 checksummed, `m/44'/60'/0'/0/0`)
  - **Bitcoin Native SegWit address** (`bc1...`, BIP84 Bech32, `m/84'/0'/0'/0/0`)
- **Card search & quick overview:** The responsive grid shows each seed's full title, shortened EVM and Bitcoin addresses, and word count (`12 Words` / `24 Words`), with instant search by title or address.

> **Schema compatibility:** The encrypted envelope format also preserves legacy `password`, `descriptor`, and `note` secret records if present in an imported backup file, so existing data is never lost during decryption or re-encryption.

---

## Local Browser Operation

- **100% client-side crypto:** Key derivation, AES-GCM encryption/decryption, BIP39 generation/validation, and HD address derivation run strictly in your browser using the **Web Crypto API** and local JavaScript libraries—no backend API calls.
- **Local persistence:** The encrypted envelope is stored in **IndexedDB** (`keyvault_vault_db`) with an automatic `localStorage` fallback.
- **Web workflow unchanged:** The web app continues to export and import `.ksv` backup files directly in **Settings** and on the lock/setup screen. USB sync controls are desktop-only and the `.ksv` UI is not moved or hidden on web.
- **Offline indicator:** When your browser loses internet connectivity, an **`Offline Mode — Local Encrypted Vault Active`** banner appears in the corner confirming the vault continues working offline.
- **Smooth light & dark mode:** Toggle between light and dark themes from the header (or the **`...` menu** once unlocked) with smooth color transitions and modal entry animations.

---

## Backups, Restoring, and Changing Your PIN

### Primary: Sync Over USB (Android ↔ Linux Desktop)

USB cable sync is the primary way to move a vault between the native Android app and the Ubuntu Linux desktop app. It works on a fresh device too: if one device already has an unlocked vault, the other device can restore it over USB.

**Requirements**
- A data-capable USB cable (charge-only cables will not work) connecting the Android phone directly to the Linux computer.
- Android 8.0+ (`minSdk 26`) with keyVault installed.
- Linux keyVault installed from the `.deb` package. The `.deb` installs a udev rule at `/lib/udev/rules.d/70-keyvault-usb.rules` granting the active desktop user access to Android/AOA USB devices. If you manually copied or updated the rule, reload udev (`sudo udevadm control --reload-rules && sudo udevadm trigger`) and reconnect the phone.
- Keep both devices unlocked/foreground with **keyVault open** and do not unplug the cable during the exchange.

**Steps**
1. On the **Linux desktop**, open **Settings → USB Sync** (or **Restore over USB** on a fresh setup screen) and start USB sync. On the **Android phone**, open keyVault and tap **Settings → USB Sync → Sync over USB** (or **Restore over USB** on a fresh setup screen). If keyVault is launched automatically by the USB accessory prompt, the phone opens the USB sync dialog and starts the handshake (allow USB accessory access if prompted). The desktop waits for the phone to begin the handshake.
2. The Linux side switches the Android device into **Android Open Accessory (AOA)** mode. Both sides exchange their sealed encrypted envelopes over the USB cable—never PINs or decrypted secrets. If the desktop has no vault yet, the phone sends its vault so the desktop can restore; if the phone is fresh, the desktop sends its vault so the phone can restore.
3. On any device that received a remote vault, enter **the other vault's PIN** into **that device's dialog**. The PIN is verified locally against the incoming encrypted envelope. Wrong incoming PIN attempts are throttled locally and do **not** count toward your local failed-attempt limit or wipe your local vault.
4. After a successful verification, review the preview (local count, incoming count, missing entries, duplicates skipped, total after merge) and choose:
   - **Add missing (merge):** Keeps your current entries, PIN, and security policy, and adds incoming entries whose ID and recovery phrase/passphrase are not already present. Duplicates are skipped. **Edits and deletions are not propagated in v1** (USB sync is additive, not a full bidirectional sync).
   - **Replace / Restore vault:** Explicitly overwrites your current entries, PIN, and security policy with the incoming vault after confirmation. Fresh-device restore uses **Replace** against the empty local vault.
5. Applying writes through the existing encrypted local storage path with atomic file/database replacement. The operation is aborted and sensitive in-memory sync state cleared if the vault locks, auto-locks, wipes, the app is backgrounded, or the USB accessory disconnects. After applying a fresh-device restore, the new vault unlocks on that device with the incoming vault's PIN.

> **Tip:** If retrying after cancelling, wait for the previous attempt to finish closing and reconnect/restart USB sync on both devices. If the phone does not enter accessory mode, unlock it, keep the cable connected, and ensure keyVault is open; on Linux, confirm the `.deb` udev rule is installed and reconnect the phone.

### Advanced: Encrypted Backup Files (`.ksv`)

`.ksv` export/import remains available for offline disaster recovery and cross-platform migration. On **Android** and **Linux desktop**, it is intentionally grouped under **Advanced · Encrypted backup (`.ksv`)** rather than removed:

- **Settings → Advanced · Encrypted backup (`.ksv`)** (Android: expand the Advanced section) → **Download .ksv** / **Select .ksv** for merge or replace.
- **Fresh device / after reset:** On Android and Linux desktop setup screens, tap **Advanced → Restore .ksv backup**. On the **web app**, use **Restore .ksv** directly (unchanged workflow).

**Export an Encrypted Backup (`.ksv`)**
1. Open **Settings** and expand **Advanced · Encrypted backup (`.ksv`)** on Android/Linux (on web, **Export** is directly in Settings).
2. Tap **Download .ksv** (saves `keyvault-backup-YYYY-MM-DD.ksv`).
3. The exported file holds the same AES-256-GCM encrypted envelope stored on your device—nobody can read it without your Master PIN.

**Import / Restore a `.ksv` Backup**
- **On a fresh device or after a wipe:** Open **Advanced → Restore .ksv backup** on Android/Linux (or **Restore .ksv** on web), select your `.ksv` file (validated up to 5 MB with strict envelope and KDF parameter bounds), and enter the numeric PIN protecting that backup.
- **Inside an unlocked vault:** Open **Settings → Advanced · Encrypted backup (`.ksv`) → Import → Select .ksv**, choose the file, enter its backup PIN, and choose **Merge** or **Replace** (Replace requires confirmation).
- **Cross-platform compatible:** Backups created on the web app decrypt cleanly in the native Android app and Linux desktop app, and vice versa.

### Update Your Master PIN
1. Open **Settings → Update Master PIN**.
2. Enter your **Current PIN**, choose a **New PIN (4–16 numbers)**, and confirm it.
3. Tap **Update** to generate a brand-new random salt and re-encrypt your entire vault with the new PIN.

### Update Security Policy
In **Settings → Policy**, change:
- **Auto-lock timeout:** `1`, `5`, or `15` minutes
- **Wipe after failed attempts:** `3`, `5`, or `10` attempts

Tap **Save** to apply immediately.

### Delete / Reset Vault
- From **Settings → Delete Vault**, tap **Delete** and confirm to permanently erase the local encrypted vault from the device.
- From the **Lock screen**, **Reset** performs the same permanent local wipe if you need to start over or restore from another device over USB or from an advanced `.ksv` backup.

---

## Important Safety Reminders

- **There is no "Forgot PIN" recovery:** Because keyVault has no servers, accounts, or password reset service, nobody can recover a lost PIN. Use a memorable PIN and keep it safe.
- **Keep external backups:** Clearing browser data, uninstalling your browser/app, or resetting your phone/computer permanently deletes local vault storage. Use USB sync for convenient device-to-device updates, and regularly export `.ksv` backups to a secure offline location—plus keep physical paper/metal backups of critical recovery phrases.
- **Use a trusted device and cable:** Your vault is encrypted while locked, and USB sync only transfers ciphertext, but always make sure your computer or phone is free from malware or screen recorders before revealing recovery phrases. Avoid untrusted USB hubs/charging stations.
- **Android update signing:** If you install APK builds created without persistent GitHub signing secrets, Android will treat later builds with different ephemeral keys as a different signature. Always export a `.ksv` backup before reinstalling, or configure persistent signing secrets as described below.

---

## Native Android App & GitHub Release APK

The `android/` folder contains the native **Kotlin + Jetpack Compose** Android application (`com.keyvault.app`, `minSdk 26`, `targetSdk 35`) built for full feature, security, and visual parity with the web app:

- **Offline-first & zero network access:** No `INTERNET` permission declared in `AndroidManifest.xml`.
- **USB sync (AOA):** Declares the USB accessory feature/intent filter (`res/xml/accessory_filter.xml`), handles `USB_ACCESSORY_ATTACHED` intents in `MainActivity`, and runs the framed `KVUS` v1 encrypted-envelope exchange through native Android USB accessory streams. PINs are verified locally against the incoming envelope; wrong incoming attempts are throttled locally and never mutate local failed-attempt/wipe state.
- **Advanced `.ksv` recovery:** Export/import remains available under **Settings → Advanced · Encrypted backup (`.ksv`)**, and fresh setup offers **Restore over USB** plus **Advanced → Restore .ksv backup**.
- **Full cryptographic parity:** Uses `PBKDF2WithHmacSHA256` (310,000 iterations), `AES/GCM/NoPadding` (128-bit tag), bundled `bip39_english.txt` (2,048 words), and BouncyCastle for secp256k1/Keccak-256/RIPEMD-160 BIP32/BIP84/EIP-55 derivation.
- **Native system integration:** Storage Access Framework (`CreateDocument` / `OpenDocument`) for `.ksv` export and import, edge-to-edge light/dark system bars, `FLAG_SECURE` screen protection, and `IS_SENSITIVE` clipboard flagging with 30-second auto-wipe.

### Build Locally in Android Studio
1. Open the `android/` directory in **Android Studio**.
2. Sync Gradle and run the `app` configuration on an emulator or physical device (Android 8.0 / API 26 or newer; USB sync requires a physical device with USB accessory support).
3. To produce a release APK locally from the repository root:
   ```bash
   gradle -p android assembleRelease
   ```
   *(Set `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` to sign with your release keystore.)*

### Automated GitHub Releases (Android APK & Ubuntu `.deb`)
The unified workflow at `.github/workflows/release.yml` automatically builds both the signed Android APK (`keyVault-<version>.apk`) and the Ubuntu Linux desktop package (`keyVault-<version>-amd64.deb`) in parallel, then publishes them together under the same **GitHub Release** tag:

- **Trigger by tag push:**
  ```bash
  git tag v1.0.0
  git push origin v1.0.0
  ```
- **Trigger manually:** Go to **Actions → Release Android APK & Ubuntu .deb → Run workflow** and optionally enter a release tag (otherwise it auto-numbers as `v1.0.<run_number>`).
- **Persistent Android signing secrets (recommended):** To allow seamless in-place APK updates on Android without uninstalling, add these four repository secrets under **Settings → Secrets and variables → Actions**:
  - `ANDROID_KEYSTORE_BASE64` — base64-encoded `.jks` / `.keystore` file
  - `ANDROID_KEYSTORE_PASSWORD` — keystore password
  - `ANDROID_KEY_ALIAS` — signing key alias
  - `ANDROID_KEY_PASSWORD` — signing key password

If `ANDROID_KEYSTORE_BASE64` is not configured, the workflow generates a random ephemeral release keystore password in CI so the published APK is still signed and installable without storing any hardcoded passwords in the repository.

---

## Ubuntu Linux Desktop App (Tauri v2)

The `src-tauri/` folder wraps the shared web app in a lightweight **Tauri v2** native desktop shell (`com.keyvault.desktop`) built with zero network or filesystem plugins:

- **Strict offline security:** Enforces a locked-down Content Security Policy (`connect-src` restricted to Tauri IPC only, `script-src 'self'`, `object-src 'none'`, `frame-ancestors 'none'`) with all fonts bundled locally.
- **USB sync (AOA):** Native Rust Tauri commands (`usb_sync_exchange`, `usb_sync_cancel`) discover Android devices, switch compatible phones into Android Open Accessory mode, claim the accessory bulk endpoints, and run the framed `KVUS` v1 envelope exchange. Only validated sealed envelope JSON is exchanged before reaching the UI. The UI is gated to the desktop runtime so the web build keeps its existing `.ksv` interface unchanged.
- **Advanced `.ksv` backup/restore:** On Linux desktop, **Settings → USB Sync** is primary; **Advanced · Encrypted backup (`.ksv`)** remains available for offline `.ksv` export/import and fresh-device restore.
- **Packaged udev rule:** The `.deb` installs `/lib/udev/rules.d/70-keyvault-usb.rules` so the active desktop user can access Android/AOA USB devices without running the app as root.
- **Native system chrome:** Uses a single standard Ubuntu window title bar with centered default sizing (`1120 × 760`, minimum `360 × 560`).
- **Ubuntu 22.04 & 24.04 compatibility:** Built on Ubuntu 22.04 LTS against WebKitGTK 4.1 so the resulting `.deb` runs on both Ubuntu 22.04 LTS and Ubuntu 24.04 LTS.

### Install the `.deb` Package on Ubuntu
```bash
sudo apt install ./keyVault-<version>-amd64.deb
```
Reconnect any already-connected Android phone after installing or updating the package so the packaged udev rule is applied. If USB permission errors persist, check the rule and reload udev:
```bash
sudo udevadm control --reload-rules
sudo udevadm trigger
```

### Build Locally on Ubuntu
Install the Tauri v2 system dependencies (`libwebkit2gtk-4.1-dev`, `build-essential`, `curl`, `wget`, `file`, `libxdo-dev`, `libssl-dev`, `libayatana-appindicator3-dev`, `librsvg2-dev`, `patchelf`), Rust stable, and Node.js 22, then run:
```bash
npm install
npx @tauri-apps/cli@^2 build --bundles deb
```
