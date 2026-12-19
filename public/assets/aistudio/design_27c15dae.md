# web3Vault — Complete Design & Architecture Specification

**web3Vault** is a private, multi-device personal Web3 tracker for organizing **Daily Check-ins**, **Testnets**, **Whitelist/Mint Wins**, **Public Wallets**, and **UTC-to-Local Time Conversions**. It consists of a **Web SPA** (React 19 + TypeScript + Vite + Tailwind CSS v4 on Cloudflare Workers Static Assets) and a **Native Android App** (Kotlin + Jetpack Compose + Material 3) backed by a shared **Supabase** (Auth + PostgreSQL with Row Level Security + Deno Edge Function) and **Firebase Cloud Messaging (FCM)** infrastructure.

---

## 1. Repository & Codebase Inventory

### 1.1 Root & Configuration Files
| File | Purpose |
| --- | --- |
| `index.html` | HTML entry point, OpenGraph/Twitter meta, initial `theme-color` (`#f8f9fa`), anti-FOUC inline dark-mode script (`web3vault_theme`) |
| `metadata.json` | App identity (`web3Vault`) and description |
| `package.json` | Web dependencies (`react` 19, `@supabase/supabase-js`, `@fontsource/inter`, `@fontsource/jetbrains-mono`, `lucide-react`, `motion`, Tailwind CSS v4, Vite 8) and scripts (`dev`, `build`, `preview`, `lint`, `deploy`) |
| `vite.config.ts` | Vite config (`@tailwindcss/vite`, `@vitejs/plugin-react`, `@` path alias, `DISABLE_HMR` toggle, `copy-unbundled-src-assets` build hook) |
| `tsconfig.json` | ES2022 strict bundler config (`noEmit`, `react-jsx`, excludes `dist`, `supabase`, `android`) |
| `wrangler.jsonc` | Cloudflare Workers Static Assets config (`directory: "./dist"`, `not_found_handling: "single-page-application"`) |
| `.env.example` | Environment variable template (`VITE_SUPABASE_URL`, `VITE_SUPABASE_PUBLISHABLE_KEY`, optional `VITE_SUPABASE_ANON_KEY`, `GEMINI_API_KEY`, `APP_URL`) |
| `public/favicon.svg` | Adaptive `w3v` (`wv-mark`) vector icon (`#212A3E` light / `#F1F6F9` dark via `prefers-color-scheme`) |

### 1.2 Web Application (`src/`)
| File | Purpose |
| --- | --- |
| `src/main.tsx` | Mounts React root; imports self-hosted `@fontsource/inter` (weights 300–700) & `@fontsource/jetbrains-mono` (weights 400–500) + `index.css` |
| `src/index.css` | Tailwind v4 `@theme` light tokens, `html.dark` overrides, hidden scrollbars, base typography, focus-visible rules, reduced-motion override |
| `src/App.tsx` | Top-level router (`/` / `/testnets` / `/wins` / `/wallets` / `/utctimeconverter`), gatekeeping (`SetupGuideView`, `PageStartupSkeleton`, `AuthView`), shell layout |
| `src/types/vault.ts` | Shared TS interfaces & union types (`VaultTab`, `WinType`, `WalletCategory`, `Wallet`, `ProjectRecord`, `Testnet`, `CheckinItem`, `WinItem`, `ToastMessage`) |
| `src/hooks/useTheme.ts` | `system` \| `light` \| `dark` persistence (`web3vault_theme`), `prefers-color-scheme` listener, `html.dark` toggle, `<meta name="theme-color">` sync |
| `src/hooks/useToasts.ts` | Toast queue (max 4 visible, 3,600ms auto-dismiss) |
| `src/hooks/useDismissLayer.ts` | `useDismissLayer` (outside mousedown/touchstart + Escape) & `useEscapeKey` |
| `src/hooks/useVaultData.ts` | Supabase session observer, `PASSWORD_RECOVERY` / `SIGNED_OUT` handling, parallel vault loading, scoped local sign-out, CRUD & check-in state mutations |
| `src/lib/supabase.ts` | Conditional `createClient` (`persistSession`, `autoRefreshToken`, `detectSessionInUrl`) |
| `src/lib/vaultApi.ts` | Typed PostgREST CRUD queries, `wallets.category` legacy-column fallback, `onConflict` check-in log upserts |
| `src/lib/streak.ts` | `Asia/Yangon` (UTC+06:30) day keys, `isCheckedInOnDate`, `calculateReadOnlyStreak` |
| `src/lib/validators.ts` | `sanitizeExternalUrl`, `validateOptionalUrl`, `validatePublicWalletAddress`, `truncateAddress`, `compareDisplayNames`, Yangon date/time formatters/parsers |
| `src/lib/utcConverter.ts` | Stateless 12h/24h UTC time parser & local-timezone formatter (`convertUtcInputToLocal`) |
| `src/components/TopBar.tsx` | Sticky header, wordmark, desktop tabs + count pill + underline, `ThemeToggleButton`, `#more-tools-menu`, `#mobile-nav-menu` accordion |
| `src/components/ThemeToggleButton.tsx` | Sun/Moon icon button (`40x40px`) |
| `src/components/SearchAddBar.tsx` | Right-aligned pill search input + circular `+` button |
| `src/components/CustomSelect.tsx` | Accessible custom listbox (`aria-haspopup`, ArrowUp/Down navigation, natural sort, optional mono subtitle, check indicator) |
| `src/components/VaultCardParts.tsx` | Shared card subcomponents (`VaultCardHeader`, `VaultCardActionButton`, `VaultWalletOpenRow`, `VaultSocialLinksRow`, `VaultProjectMoreSection`, `VaultCheckinRow`, `VaultCompletedHeader`, `VaultSectionContent`, `ClearFieldButton`) |
| `src/components/ProjectTrackerView.tsx` | Shared view for Check-ins & Testnets (search, active/completed split & sort, single-open `More` accordion, modal/confirm orchestration) |
| `src/components/ProjectCard.tsx` | Check-in/Testnet card binding Yangon today key, streak count, and shared card parts |
| `src/components/ProjectModal.tsx` | Add/Edit Check-in or Testnet form modal |
| `src/components/WinsView.tsx` | Wins tab view (closest-to-now mint sort, active/completed split, modal/delete orchestration) |
| `src/components/WinCard.tsx` | Win card (`Type`, `Mint`, `Notify`, `X · Discord`, wallet chooser, `Open` link) |
| `src/components/WinModal.tsx` | Add/Edit Win form modal (`WinType`, `datetime-local` Yangon inputs) |
| `src/components/WalletsView.tsx` | Wallets tab view (search by label/address/category, copy-to-clipboard 1.8s feedback, category tag) |
| `src/components/WalletModal.tsx` | Add/Edit Wallet modal (public-address validation + `Category` selector) |
| `src/components/UtcConverterView.tsx` | Standalone UTC Time Converter card |
| `src/components/VaultModalShell.tsx` | Shared modal backdrop, ESC close, error alert, `Cancel` + `Save` (`Loader2` spinner) footer |
| `src/components/ConfirmDialog.tsx` | Destructive action confirmation modal |
| `src/components/AuthView.tsx` | Sign-in, Sign-up (password strength & match rules), Forgot password, Password Recovery card |
| `src/components/SetupGuideView.tsx` | Missing-env onboarding guide with copyable `.env` snippet |
| `src/components/VaultSkeletons.tsx` | `CardSkeletonGrid` (`tracker`, `wins`, `wallets`) and `PageStartupSkeleton` |
| `src/components/BackToTopButton.tsx` | Floating circular button when `window.scrollY > 240` |
| `src/components/ToastStack.tsx` | Fixed bottom-right status toast stack |

### 1.3 Native Android Application (`android/`)
| File | Purpose |
| --- | --- |
| `android/build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml` | AGP `8.7.3`, Kotlin `2.0.21`, Compose BOM `2024.11.00`, Supabase-kt `3.0.3`, Ktor `3.0.3`, Firebase BOM `33.7.0`, Google Services `4.4.2` |
| `android/app/build.gradle.kts` | `applicationId = "app.web3vault.android"`, `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`, JVM 17, reads `local.properties` / env into `BuildConfig` (`SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, `APP_UPDATE_URL`), conditional `google-services` plugin |
| `android/app/proguard-rules.pro` | Keeps `app.web3vault.android.data.**` and `@Annotation` attributes |
| `android/app/src/main/AndroidManifest.xml` | Permissions (`INTERNET`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM` <=32, `USE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_INSTALL_PACKAGES`), `allowBackup="false"`, `MainActivity` (`singleTop`, `adjustResize`), `Web3VaultMessagingService`, `WinAlarmReceiver`, `BootCompletedReceiver`, `FileProvider` |
| `android/app/src/main/res/xml/file_paths.xml` | `FileProvider` `<cache-path name="apk_updates" path="updates/" />` |
| `android/app/src/main/res/values*/` & `drawable/` | `colors.xml` / `values-night/colors.xml`, `themes.xml` / `values-night/themes.xml`, `strings.xml`, `ic_launcher_foreground.xml`, `ic_notification.xml`, `mipmap-anydpi-v26/*`, bundled fonts (`inter_*.ttf`, `jetbrains_mono_*.ttf`, `google_sans_bold.ttf`) |
| `MainActivity.kt` | Edge-to-edge system bar sync, notification channel init, notification deep-link (`target_tab = "wins"`), `Web3VaultRoot` with `HorizontalPager`, `Scaffold`, `VaultModalHost`, `AppUpdateDialog`, `onResume()` update & session check |
| `ui/theme/Theme.kt` | `ThemePreference`, `VaultColorPalette` (`LightVaultPalette` / `DarkVaultPalette`), `VaultColors`, `InterFontFamily`, `JetBrainsMonoFontFamily`, `GoogleSansFontFamily`, Material 3 color schemes & `VaultTypography` |
| `ui/VaultViewModel.kt` | `StateFlow<VaultUiState>`, Supabase session collector, anti-logout refresh resilience, optimistic wallet updates, check-in/testnet/win/wallet mutations, `WinAlarmScheduler` sync, R2 `AppUpdater` download state |
| `data/VaultModels.kt` | Enums (`VaultTab`, `WinType`, `WalletCategory`), `ProjectRowData` / `ProjectTrackerItem`, `@Serializable` row & payload DTOs, `VaultDataSnapshot` |
| `data/SupabaseRepository.kt` | Lazy Supabase-kt client (`Auth` autoLoad/autoSave/alwaysAutoRefresh + `Postgrest`), `KotlinXSerializer`, parallel vault fetch + legacy `wallets` fallback, CRUD, `device_tokens` upsert/delete |
| `data/AppUpdater.kt` | Cloudflare R2 `version.json` checker, HTTPS-enforced streaming APK downloader (`64KB` buffer + progress), unknown-sources permission check, `FileProvider` package installer |
| `notifications/*` | `WinNotificationHelper`, `WinAlarmScheduler`, `WinAlarmReceiver`, `BootCompletedReceiver`, `Web3VaultMessagingService` |
| `ui/components/*` | `VaultAppChrome.kt`, `VaultCardParts.kt`, `VaultInputs.kt`, `VaultModalScaffold.kt`, `VaultFormModals.kt`, `VaultSkeletons.kt`, `AppUpdateDialog.kt` |
| `ui/screens/*` | `AuthScreen.kt`, `ProjectTrackerScreen.kt`, `WinsScreen.kt`, `WalletsScreen.kt`, `UtcConverterScreen.kt` |
| `util/*` | `YangonTime.kt`, `Validators.kt`, `UtcConverter.kt` |

### 1.4 Backend (`supabase/`)
| File | Purpose |
| --- | --- |
| `0001_tvault_schema.sql` | `pgcrypto`, `tvault_set_updated_at()`, `wallets`, `testnets`, `testnet_tasks`, `check_ins` + RLS policies |
| `0002_checkins.sql` | `checkin_items`, `checkin_tasks`, `checkin_logs` + RLS policies |
| `0003_wins.sql` | `wins` table (`win_type` check constraint) + RLS policies |
| `0004_wins_notifications.sql` | `wins.notify_at`, `wins.notified_at`, `wins_reset_notified_at()` trigger, partial pending index, `device_tokens` table + RLS |
| `0005_testnet_logs.sql` | `testnet_logs` table + RLS policies |
| `0006_wallet_category.sql` | `wallets.category` column (`checkins` \| `testnets` \| `wins`, default `testnets`) + index |
| `functions/send-win-notifications/index.ts` | Deno cron worker polling due active Wins and dispatching FCM HTTP v1 data notifications |

---

## 2. Visual Design System

### 2.1 Color System (OpenSea Light & Dark Palettes)
Both Web (`src/index.css`) and Android (`Theme.kt`) use identical semantic color tokens aligned to OpenSea's Light and Dark color palettes, with OpenSea Blue (`#0086FF`) as the unified brand/interactive accent across both modes.

| Semantic Token | Web CSS Var | Light Mode | Dark Mode | Usage |
| --- | --- | --- | --- | --- |
| **Canvas** | `--color-canvas` | `#f8f9fa` | `#101011` | Root page/scaffold background, input tint (`45%` alpha) |
| **Surface** | `--color-surface` | `#ffffff` | `#18191c` | Cards, modals, top bar, bottom bar, dropdowns, toasts |
| **Surface Subtle** | `--color-surface-subtle` | `#f1f3f5` | `#202225` | Icon hover backgrounds, skeleton shimmer base, code blocks |
| **Pearl** | `--color-pearl` | `#f4f5f6` | `#202225` | Secondary buttons (`Cancel`, `Later`, `Open` link button) |
| **Border Hairline** | `--color-border-hairline` | `#e5e8eb` | `#2d3139` | `1px`/`1.dp` borders on cards, inputs, dividers, menus |
| **Ink** | `--color-ink` | `#04111d` | `#ffffff` | Primary headings, body values, wordmark |
| **Ink Muted** | `--color-ink-muted` | `#646d75` | `#8a939b` | Secondary labels, inactive nav tabs, timestamps, metadata |
| **Forest (Primary)** | `--color-forest` | `#0086ff` | `#0086ff` | Primary CTAs (`+`, `Save`, `Check in`, `Sign in`, met rules) |
| **Forest Hover** | `--color-forest-hover` | `#0073e6` | `#1a94ff` | Hover state for primary buttons (Web) |
| **Forest Border** | `--color-forest-border` | `transparent` | `rgba(255,255,255,0.14)` (`0x24FFFFFF`) | Subtle inner/outer highlight on primary fills in Dark Mode |
| **On Forest** | `--color-on-forest` | `#ffffff` | `#ffffff` | Text/icons on primary fill buttons |
| **Forest Soft** | `--color-forest-soft` | `rgba(0,134,255,0.10)` (`0x1A0086FF`) | `rgba(0,134,255,0.16)` (`0x290086FF`) | Active nav pills, count badges, `Checked in` pill, selected menu/dropdown rows, notification banner |
| **Accent Ink** | `--color-accent-ink` | `#0086ff` | `#0086ff` | Active links, active status indicator, streak flame (when `> 0`), active nav text |
| **Focus Ring** | `--color-focus-ring` | `#0086ff` | `#0086ff` | Input focus borders, keyboard focus outlines (`2px` offset `2px`) |
| **Danger** | `--color-danger` | `#d70015` | `#ff6961` | Form validation error text, error toast icon, hover delete icon tint |
| **Danger Fill** | `--color-danger-fill` | `#d70015` | `#d70015` | Destructive confirmation button background (`Delete`) |
| **Danger Soft** | `--color-danger-soft` | `rgba(215,0,21,0.08)` (`0x14D70015`) | `rgba(255,69,58,0.16)` (`0x29FF453A`) | Hover background on delete card action button |
| **Backdrop** | `--color-backdrop` | `rgba(4,17,29,0.48)` | `rgba(0,0,0,0.72)` | Modal overlay scrim |

**Platform-Specific Chrome & Assets:**
- **Web `<meta name="theme-color">`**: `#f8f9fa` (light) / `#101011` (dark).
- **Android System Bars (`MainActivity.kt`)**: Edge-to-edge `SystemBarStyle.light(#FFFFFF, #FFFFFF)` in Light Mode; `SystemBarStyle.dark(#18191C)` in Dark Mode.
- **Android Window Splash (`values/colors.xml`, `values-night/colors.xml`, `themes.xml`)**: Light `canvas = #F8F9FA`, `forest = #0086FF`; Night `canvas = #101011`, `forest = #0086FF`.
- **Android Launcher Icon**: Background `#F1F6F9`, `w3v` path fill `#394867`.
- **Android Notification Icon**: Monochrome white `#FFFFFF` `w3v` glyph tinted with `@color/forest` (`#0086FF`).
- **Android Skeleton Shimmer (`VaultSkeletons.kt`)**: Base `SurfaceSubtle` (`75%` light / `85%` dark) sweeping to `#FFFFFF` (light) or `#2D3139` (dark) over `1150ms` linear infinite loop.
- **Android Snackbar (`VaultSnackbarHost`)**: Light container `Ink` (`#04111D`) / Dark container `Surface` (`#18191C`) with `1.dp` `BorderHairline`; text `#FFFFFF`; action `AccentInk`.

### 2.2 Typography
- **Primary UI Font (`Inter`)**:
  - **Web**: Self-hosted via `@fontsource/inter` (weights `300`, `400`, `500`, `600`, `700`) imported in `src/main.tsx`—zero external Google Fonts dependency so typography works reliably without VPN access. Mapped to `--font-sans`, `--font-display`, and `--font-logo`.
  - **Android**: Bundled font files in `res/font/` (`inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`, `inter_bold.ttf`) configured as `InterFontFamily` and applied as the default across Material 3 `VaultTypography`. (`google_sans_bold.ttf` is also retained as `GoogleSansFontFamily` resource.)
- **Monospace Font (`JetBrains Mono`)**:
  - **Web**: Self-hosted `@fontsource/jetbrains-mono` (`400`, `500`) mapped to `--font-mono`.
  - **Android**: Bundled `jetbrains_mono_regular.ttf` & `jetbrains_mono_medium.ttf` as `JetBrainsMonoFontFamily`.
  - **Applied to**: Wallet addresses, streak counters, tab & completed count pills, Mint/Notify/Start timestamps, Win types, UTC converter input/output, and setup code snippets (`tabular-nums` on Web).

**Type Scale:**
| Role | Web Size / Weight / Tracking | Android Size / Weight / Tracking |
| --- | --- | --- |
| **Auth Wordmark** | `21px` / `600` / `-0.02em` | `21.sp` / `SemiBold` / `-0.28.sp` |
| **TopBar Wordmark & UTC Heading** | `19px` / `600` / `-0.02em` (UTC `-0.022em`) | `19.sp` / `SemiBold` / `-0.32.sp` |
| **Card / Modal Title** | `17px` / `600` / `-0.022em` | `17.sp` / `SemiBold` / `-0.37.sp` |
| **Inputs & Auth Submit** | `15px` / `400`–`600` (search `-0.014em`) | `15.sp` / `Normal`–`SemiBold` (`14.sp` mono) |
| **Nav Tabs, Selects, Buttons, Completed Header** | `14px` / `400`–`600` | `14.sp` / `Normal`–`SemiBold` |
| **Check-in Button / Updater Version** | `13px` / `600` | `12.sp` / `SemiBold` (check-in), `13.sp` mono (updater) |
| **Detail Rows, More Toggle, Auth Footer, Errors** | `12px` (`text-xs`) | `12.sp` |
| **Bottom Nav Label & Count Badges** | `11px` (`text-[11px]`) | `11.sp` label / `10.sp` count badge |
| **UTC Output Time** | `30px` (`text-3xl`) / `600` / `tracking-tight` | `28.sp` / `SemiBold` |

*Dark mode body adjustment (Web)*: `html.dark body { letter-spacing: 0.01em; }`.

### 2.3 Geometry, Spacing, Borders & Elevation
- **Page & Grid Layout**:
  - **Web Container**: `max-w-[1440px]` centered (`mx-auto`), horizontal padding `16px` (`px-4`, `<640px`), `24px` (`sm:px-6`), `32px` (`lg:px-8`); vertical padding `24px` (`py-6`, or `32px` on UTC Converter).
  - **Web Card Grid**: `grid-cols-1 md:grid-cols-2 lg:grid-cols-3`, `items-start` (independent card accordion height); gap `20px` (`gap-5`) on Check-ins/Testnets/Wins and `16px` (`gap-4`) on Wallets. Top gap below `SearchAddBar`: `24px` (`mt-6`). Completed section separated by `mt-10 pt-8` + `1px` top border (`BorderHairline`), `mt-4` below `Completed` header.
  - **Android List (`VaultScrollableList`)**: Full-width `LazyColumn`, content padding `start/end/top = 16.dp`, `bottom = 24.dp`, vertical item spacing `16.dp`, `4.dp` extra spacer under search bar (`20.dp` effective gap to first card). Completed divider uses `4.dp` top/bottom spacers around `1.dp` `HorizontalDivider(BorderHairline)`.
- **Border Radius Scale**:
  - **Cards, Modals & Auth/Setup Containers**: `18px` / `18.dp` (`rounded-[18px]`, `CardShape`, `ModalShape`).
  - **Dropdown Menus, Notification Banner, Snackbars & Toasts**: `14px` / `14.dp` (`rounded-[14px]`, `MenuShape`).
  - **Bottom Nav Pill Highlight (Android)**: `13.dp` (pill height `26.dp`).
  - **Text Inputs, Date/DateTime Pickers, Select Triggers, `Open` Button & Code Snippets**: `11px` / `11.dp` (`rounded-[11px]`, `FieldShape`).
  - **Overflow Menu Items (`#more-tools-menu` / `VaultMoreMenuItem`) & Android BottomNav Item Touch Target**: `10px` / `10.dp` (`rounded-[10px]`) with `4px` / `4.dp` container padding so active/hover fills never clip parent `14px`/`14.dp` corners.
  - **Icon Buttons, Mobile Nav Links & Skeleton Header Icons**: `8px` / `8.dp` (`rounded-lg`, `ActionControlShape`).
  - **Password Eye Toggle, Auth Footer Links, Android More Toggle & Skeleton Boxes**: `6px` / `6.dp` (`rounded-md`).
  - **Updater Progress Bar Track (Android)**: `3.dp`.
  - **Full Pills / Circles**: `rounded-full` / `CircleShape` (`PillShape`) — Search input, `+` button, `Save`/`Cancel`/`Later`/`Update`/`Delete`, `Check in`/`Checked in`, Auth submit, `Back to top`, Close modal `X`, Clear field `X`, Count badges, Password rule dots, UTC clock badge.
- **Border Widths & Focus**:
  - Standard stroke: `1px` (`border`) / `1.dp` in `BorderHairline` (`#E5E8EB` light / `#2D3139` dark).
  - Primary button border (`ForestBorder`): `transparent` in Light Mode; `1px`/`1.dp` `rgba(255,255,255,0.14)` (`0x24FFFFFF`) in Dark Mode.
  - Active `"Checked in"` pill border: `1px`/`1.dp` `AccentInk` at `35%` alpha (`border-[var(--color-accent-ink)]/35`).
  - Input focus / expanded select border: transitions to `1px`/`1.dp` `FocusRing` (`#0086FF`).
  - Keyboard focus ring (Web `button:focus-visible`, `a:focus-visible`): `outline: 2px solid #0086FF; outline-offset: 2px`.
- **Shadows & Scrims**:
  - **Web**: Flat hairline surfaces for cards; `shadow-sm` on `#more-tools-menu`, `#mobile-nav-menu`, `CustomSelect` listbox, `ToastStack`, and Auth floating `ThemeToggleButton`; `shadow-md` on `VaultModalShell` & `ConfirmDialog`; backdrop scrim `rgba(4,17,29,0.48)` light / `rgba(0,0,0,0.72)` dark.
  - **Android**: Flat `0.dp` elevation on cards and inputs; `shadowElevation = 4.dp` on `VaultTopBar` `DropdownMenu`; `shadowElevation = 8.dp` on `VaultCustomDropdown` `Popup`; `shadowElevation = 2.dp` on `VaultBackToTopButton`.

### 2.4 Motion & Interaction
- **Web**: `transition-colors` / `transition-all` + `active:scale-95` on buttons (suppressed via `@media (prefers-reduced-motion: reduce)`). Chevron rotation (`180deg`, `duration-150`) on open selects & project `More` panels. Mobile nav drawer animates via CSS grid rows (`grid-rows-[0fr]` ↔ `grid-rows-[1fr]`, `200ms ease-out`). Spinners (`Loader2`) use `animate-spin`. Completed cards dim to `opacity-55`.
- **Android**: `HorizontalPager` scroll progress drives bottom-nav sliding top bar offset, `lerp` color blend (`InkMuted ↔ AccentInk`), `1f → 1.08f` icon scale, and `AnimatedVisibility` (`fadeIn + expandHorizontally` `180ms` / `fadeOut + shrinkHorizontally` `140ms`) on active count badge. `VaultBackToTopButton` animates with `fadeIn + scaleIn(0.9f)` / `fadeOut + scaleOut(0.9f)`. Skeleton shimmer sweeps linearly over `1150ms`. Completed cards dim via `graphicsLayer { alpha = 0.55f }`.

### 2.5 Component-by-Component Specifications

#### A. App Chrome & Navigation
| Component | Platform | Dimensions (`W × H`) | Spacing / Padding | Border & Radius | Typography & Colors |
| --- | --- | --- | --- | --- | --- |
| **TopBar (`TopBar.tsx` / `VaultTopBar`)** | Web | `w-full` (`max-w-[1440px]` inner) × `64px` (`h-16`), sticky `z-30` | `px-4 sm:px-6 lg:px-8`; brand-to-nav gap `24px` (`gap-6 sm:gap-8`), tabs `gap-4`, actions `gap-1.5` | `1px` bottom `BorderHairline` | Bg `Surface`; Wordmark `19px` `600` `-0.02em` `Ink`; Desktop tabs `min-h-[44px] px-2.5` `14px` (`600` `AccentInk` + `2px` underline vs `400` `InkMuted`) |
| **TopBar** | Android | `fillMaxWidth` × `56.dp` + `statusBarsPadding()` | `px = 16.dp`; right actions gap `4.dp` | `1.dp` bottom `BorderHairline` | Bg `Surface`; Wordmark `19.sp` `SemiBold` `-0.32.sp` `Ink` |
| **Header Icon Buttons (`ThemeToggleButton`, `More`, Hamburger)** | Web | Theme & More: `40×40px` (`h-10 w-10`); Mobile Hamburger: `44×44px` (`h-11 w-11`) | Icon `18×18px` (`Theme`/`More`), `20×20px` (Hamburger) | `8px` (`rounded-lg`); `border` on floating Auth toggle | Idle `InkMuted`, hover `SurfaceSubtle` + `Ink`; active More `ForestSoft` + `AccentInk` |
| **Header Icon Buttons (`VaultTopBarIconButton`)** | Android | `40×40.dp` (Auth floating toggle `40×40.dp` + `1.dp` `BorderHairline`) | Icon `20×20.dp` (`18.dp` on Auth) | `8.dp` (`ActionControlShape`) | Idle `InkMuted`, active More `ForestSoft` + `AccentInk` |
| **Count Badge Pill (Nav & Completed Header)** | Web | `min-w-[20px]` (`22px` mobile menu) | `px-1.5 py-0.5` | Full pill (`rounded-full`) | `JetBrains Mono` `11px` `500` `tabular-nums`, `AccentInk` on `ForestSoft` (`Surface/90` in mobile nav) |
| **Count Badge Pill (Bottom Nav & Completed)** | Android | Bottom nav `min-w` natural; Completed `minWidth = 20.dp` | Bottom `px=6.dp py=1.dp`; Completed `px=6.dp py=2.dp` | `CircleShape` | `JetBrains Mono` `10.sp` `SemiBold` (`11.sp` `Medium` Completed), `AccentInk` on `Surface(90%)` / `ForestSoft` |
| **Overflow Menu (`#more-tools-menu` / `DropdownMenu`)** | Web / Android | `min-w: 180px` / `180.dp`; Web `mt-2` | Outer `p-1` (`4px`); Desktop item `px-2.5 py-2` (`10px` Android) `gap-2` (`8.dp`); `1px`/`1.dp` divider `my-1` / `4.dp` | Menu `14px`/`14.dp` + `1px`/`1.dp` `BorderHairline`; Item `10px`/`10.dp` (`4.dp` horizontal inset on Android) | Bg `Surface`; Item `14px`/`14.sp` (`600` `AccentInk` on `ForestSoft` + `14px`/`14.dp` Check when active, else `400` `InkMuted`) |
| **Mobile Nav Drawer (`#mobile-nav-menu`)** | Web | `w-full` (`< 640px`), animated height | Inner `px-4 py-3`; nav stack `gap-1`; sections separated by `mt-2 pt-2` `1px` `BorderHairline` | Items `min-h-[44px] px-3 rounded-lg` (`8px`) | `14px`; active `ForestSoft` + `600` `AccentInk`; inactive `InkMuted`, hover `SurfaceSubtle` |
| **Bottom Navigation Bar (`VaultBottomNavBar`)** | Android | `fillMaxWidth` × `64.dp` + `navigationBarsPadding()` | Outer `px=8.dp`; item `py=6.dp`, `spacedBy(3.dp)`; icon pill `h=26.dp px=10.dp gap=4.dp` | Top divider `1.dp` `BorderHairline`; top indicator bar `28×2.5.dp` (`bottomStart/End = 2.dp`); pill `13.dp`; item touch `10.dp` | Bg `Surface`; Icon `18.dp` (filled active / outlined inactive, scale `1.08x`); Label `11.sp` (`SemiBold` active / `Normal` inactive); active tint `AccentInk` on `ForestSoft` |

#### B. Search, Inputs & Custom Selects
| Component | Platform | Dimensions (`W × H`) | Spacing / Padding | Border & Radius | Typography & Colors |
| --- | --- | --- | --- | --- | --- |
| **Search + Add Bar (`SearchAddBar`)** | Web | Row right-aligned, `gap-3` (`12px`); input `flex-1 max-w-md` (`448px`) × `44px` (`h-11`); `+` button `44×44px` | Input `pl-10` (`40px`), `pr-4` (or `pr-11` with clear `X`); Search icon `16×16px` at `left-3.5`; `+` icon `20×20px` | Input `rounded-full` (`1px` `BorderHairline`, focus `FocusRing`); `+` `rounded-full` (`1px` `ForestBorder`) | Input `Surface` bg, `15px` `-0.014em` `Ink`, placeholder `InkMuted/70`; `+` `Forest` bg (`ForestHover` hover), `OnForest` icon |
| **Search + Add Bar (`SearchAddBar`)** | Android | Right-aligned `max = 504.dp`, `spacedBy(12.dp)`; input `weight(1f)` × `44.dp`; `+` button `44×44.dp` | Input `px=14.dp`, leading `16.dp` Search + `8.dp` gap; `+` icon `20.dp` | Input `PillShape` (`1.dp` `BorderHairline`, focus `FocusRing`); `+` `PillShape` (`ForestBorder`) | Input `Surface` bg, `15.sp` `Ink`, placeholder `InkMuted(72%)`; `+` `Forest` bg, `OnForest` icon |
| **Clear Field Button (`ClearFieldButton` / `VaultClearIconButton`)** | Web / Android | Web `32×32px` (`h-8 w-8`, `right-1.5`); Android `30×30.dp` (Date `X` `28×28.dp`) | Icon `16×16px` / `16.dp` (`14.dp` Date `X`) | Full pill (`rounded-full` / `CircleShape`) | `InkMuted`, Web hover `SurfaceSubtle` + `Ink` |
| **Text / Mono / Date Inputs (Modals, Auth, UTC)** | Web | `w-full` × `44px` (`h-11`) | `px-3.5` (`14px`), `pr-10`/`pr-11` when trailing icon present | `11px` (`rounded-[11px]`), `1px` `BorderHairline` → `FocusRing` on focus | Bg `Canvas/45`; standard `15px` `Ink`; Date/Notify/UTC mono `14px` `JetBrains Mono` (Address `12px` `text-xs`); placeholder `Inter` `15px` (`14px` UTC) `InkMuted/75` (`/65` Auth/UTC) |
| **Text & Date Fields (`VaultTextInput`, `DateTapField`)** | Android | `fillMaxWidth` × `44.dp` | `px=14.dp` (`8.dp` leading gap, `4.dp` trailing gap); Calendar icon `16.dp` | `11.dp` (`FieldShape`), `1.dp` `BorderHairline` → `FocusRing` on focus | Bg `Canvas(45%)` (modal/auth/UTC) or `Surface`; `15.sp` `Inter` / `14.sp` `JetBrains Mono` `Ink`; placeholder `15.sp` `InkMuted(72%–75%)` |
| **Select Trigger (`CustomSelect` / `VaultCustomDropdown`)** | Web / Android | `w-full` × `44px`/`44.dp` (modals) or `40px`/`40.dp` (cards) | Web `px-3 gap-2`; Android `px=12.dp` (`8.dp` label end gap); Chevron `16×16px` / `16.dp` | `11px` / `11.dp` (`FieldShape`), `1px`/`1.dp` `BorderHairline` (`InkMuted/50` hover Web; `FocusRing` when open/focused) | Bg `Surface` (or `Canvas(45%)` Wallet category); `14px`/`14.sp` (`Ink` selected, `InkMuted/75` placeholder) |
| **Select Dropdown Menu (`<ul>` / `Popup`)** | Web / Android | Trigger width, `max-h: 224px` (`max-h-56`) / `224.dp`, offset `6px` (`mt-1.5`) / `6.dp` | Menu `py-1` (`4.dp`); Option `px-3 py-2` (`px=12.dp py=9.dp` Android); Check `14×14px` / `14.dp` | `14px` / `14.dp` (`MenuShape`), `1px`/`1.dp` `BorderHairline`; Web `shadow-sm`, Android `shadowElevation = 8.dp` | Bg `Surface`; Option label `14px`/`14.sp`, mono address subtitle `11px`/`11.sp` `InkMuted`; selected `ForestSoft` + `600` `AccentInk` |

#### C. Cards & Card Subcomponents
| Component | Platform | Dimensions & Padding | Spacing / Dividers | Border & Radius | Typography & Colors |
| --- | --- | --- | --- | --- | --- |
| **Tracker & Win Card (`ProjectCard`, `WinCard`, `VaultCard`)** | Web | `p-6` (`24px`), `flex-col` | `VaultWalletOpenRow` `mt-4`; Check-in/Details `mt-4 pt-4` (`pt-3.5` Wins) + `1px` top `BorderHairline`; More `mt-4 pt-3` + `1px` top `BorderHairline` | `18px` (`rounded-[18px]`), `1px` `BorderHairline` | Bg `Surface`; completed opacity `0.55` |
| **Tracker & Win Card (`VaultCard`)** | Android | `fillMaxWidth`, `padding = 20.dp` | Wallet row `pt=16.dp`; Divider `16.dp` above & `14.dp`–`16.dp` below (`1.dp` `BorderHairline`); Wins detail rows `spacedBy(10.dp)` | `18.dp` (`CardShape`), `1.dp` `BorderHairline` | Bg `Surface`; completed alpha `0.55f` |
| **Wallet Card (`WalletsView` / `WalletsScreen`)** | Web / Android | Web `p-6` (`24px`); Android `20.dp` | Left column (`min-w-0`) + right action buttons `gap-1` (`4.dp`); address `·` category `mt-1` / `4.dp` spacer, `gap-2` (`8.dp`) | `18px` / `18.dp`, `1px`/`1.dp` `BorderHairline` | Title `17px`/`17.sp` `600` `-0.022em`/`-0.37.sp` `Ink`; address `12px`/`12.sp` mono `InkMuted`; category `12px`/`12.sp` `InkMuted` |
| **Card Header (`VaultCardHeader`)** | Web / Android | Title row `gap-3` (`12.dp` end pad before actions); Icon buttons `36×36px` (`h-9 w-9`) / `36×36.dp` with `16×16px` / `16.dp` icons | Name-to-status gap `10px` (`gap-2.5`) / `10.dp`; Status icon `14px`/`14.dp` + `4px`/`4.dp` gap | Icon buttons `8px` / `8.dp` (`ActionControlShape`) | Title `17px`/`17.sp` `600` `-0.022em`/`-0.37.sp` `Ink`; Status `12px`/`12.sp` (`600` `AccentInk` Active vs `400`/`600` `InkMuted` Completed) |
| **Wallet + Open Row (`VaultWalletOpenRow`)** | Web / Android | Equal `1:1` split (`gap-3` / `12.dp`) when `openUrl` exists; height `40px` / `40.dp` | `mt-4` / `pt=16.dp`; `Open` icon `14×14px` / `14.dp` (`3.5` Web = `14px`) + `6px`/`6.dp` gap | `Open` button `11px` / `11.dp` (`FieldShape`), `1px`/`1.dp` `BorderHairline` | `Open` bg `Pearl` (Web hover `ForestSoft`), text & icon `14px`/`14.sp` `600` `AccentInk` |
| **Check-in Row (`VaultCheckinRow`)** | Web / Android | Streak flame `16×16px` / `16.dp` + `6px`/`6.dp` gap; Check-in button `min-h-[38px] px-4` / `h=38.dp px=16.dp` | Check icon `14px`/`14.dp` + `6px`/`6.dp` gap | Pill (`rounded-full` / `PillShape`); Checked in `1px`/`1.dp` `AccentInk(35%)`; Unchecked `ForestBorder` | Streak `14px`/`14.sp` `JetBrains Mono` `500` `Ink`; Button `13px` Web / `12.sp` Android `600` (`OnForest` on `Forest` ↔ `AccentInk` on `ForestSoft`) |
| **More Disclosure (`VaultProjectMoreSection`)** | Web / Android | Toggle height `36px` (`min-h-[36px]`) / `36.dp`, `px-1` / `4.dp`; Chevron `16×16px` / `16.dp` | Expanded rows `mt-2.5 space-y-2.5` / `pt=10.dp spacedBy(10.dp)`; Explorer `12px`/`12.dp` icon; Social `gap-2` (`8.dp`) | Toggle `8px` Web / `6.dp` Android | Labels `12px`/`12.sp` `InkMuted`; Active links `600` `AccentInk` (dimmed `InkMuted/70` if unset); `Start` mono `Ink` |
| **Win Details Stack (`WinCard` / `WinsScreen`)** | Web / Android | `mt-4 pt-3.5 space-y-2.5` / `pt=14.dp spacedBy(10.dp)` | Key left (`InkMuted`), Value right (`Ink`), `gap-3` / `12.dp` | `1px`/`1.dp` top `BorderHairline` | `12px`/`12.sp`; `Type` mono `500`/`SemiBold`, `Mint` & `Notify` mono `tabular-nums`, `Links` (`X · Discord`) |

#### D. Auth, Setup, UTC Converter, Modals, Dialogs, Banners, Toasts & Skeletons
| Component | Platform | Dimensions & Padding | Spacing & Radii | Borders & Typography | Colors & Shadows |
| --- | --- | --- | --- | --- | --- |
| **Auth Card (`AuthView` / `AuthScreen`)** | Web / Android | Web `max-w-sm` (`384px`) `p-7 sm:p-8` (`28–32px`); Android `fillMaxWidth` (`16.dp` outer pad), `padding = 28.dp`; Submit `h=44px`/`44.dp`; Eye button `32×32px`/`32×32.dp` | Fields `space-y-4` / `16.dp`; Rules dot `14×14px`/`14.dp` (`10px`/`10.dp` check), `space-y-1.5`/`6.dp`; Card `18px`/`18.dp`, Submit `PillShape` | `1px`/`1.dp` `BorderHairline`; Wordmark `21px`/`21.sp` `600`; Submit `15px`/`15.sp` `600` (disabled `opacity 0.6`); Footer `12px`/`12.sp` (`pt-4 mt-5` / `16.dp`) | Bg `Surface`; Submit `Forest` + `OnForest`; Links `AccentInk` / `InkMuted`; Rule met `Forest` dot + `Ink` text |
| **Setup Card (`SetupGuideView` / `AuthScreen`)** | Web / Android | Web `max-w-lg` (`512px`) `p-7 sm:p-8`; Android `padding = 28.dp`; Code box `p-3.5` / `12.dp` | Card `18px`/`18.dp`; Code box `11px`/`11.dp`; Copy button `36×36px` `rounded-lg` | Web heading `21px` `600`, steps `14px`, code `12px` mono; Android heading `18.sp`, body `14.sp`, code `12.sp` mono | Bg `Surface`, code bg `SurfaceSubtle`, numbers & icons `AccentInk` |
| **UTC Time Converter (`UtcConverterView` / `UtcConverterScreen`)** | Web / Android | `max-w-lg` (`512px` / `512.dp`), `p-6 sm:p-8` / `24.dp`; Clock badge `36×36px`/`36×36.dp` (`16px`/`16.dp` icon) | Card `18px`/`18.dp`; Badge `CircleShape`; Input `h=44px`/`44.dp` (`11px`/`11.dp`); Divider `mt-6 pt-6` / `20.dp` | Heading `19px`/`19.sp` `600` `-0.022em`/`-0.32.sp`; TZ label `14px`/`14.sp`; Output time `30px`/`28.sp` `JetBrains Mono` `600` | Bg `Surface`; Badge `ForestSoft` + `AccentInk`; Output `Ink` |
| **Form Modals (`VaultModalShell` / `ModalSurfaceDialog`)** | Web / Android | Web `max-w-lg` (`512px`, `max-w-md` `448px` Wallet) `max-h-[90vh] p-6`; Android `fillMaxWidth` (`mx=16.dp`) `padding = 24.dp`; Close `X` `36×36px`/`36×36.dp`; Footer buttons `min-h-[40px]`/`40.dp` | Dialog `18px`/`18.dp`; Form fields `space-y-3.5` (`14px`) / `14.dp`; Footer `grid-cols-2 gap-2.5` (`10px`) / `10.dp`; Buttons `PillShape` | `1px`/`1.dp` `BorderHairline`; Title `17px`/`17.sp` `600`; Error `12px`/`12.sp` `600` `Danger`; Footer buttons `14px`/`14.sp` `600` | Bg `Surface`; Scrim `Backdrop`; Cancel `Pearl` + `Ink`; Save `Forest` + `OnForest`; Web `shadow-md` |
| **Confirm & Update Dialogs (`ConfirmDialog`, `DeleteConfirmDialog`, `AppUpdateDialog`)** | Web / Android | Web `max-w-sm` (`384px`) `p-6`; Android `fillMaxWidth` (`mx=16.dp`) `padding = 24.dp`; Buttons `min-h-[40px]`/`40.dp`; Progress bar `h=6.dp` (`3.dp` radius) | Dialog `18px`/`18.dp`; Actions `gap-2.5` / `10.dp`; Buttons `PillShape` | `1px`/`1.dp` `BorderHairline`; Title `17px`/`17.sp` `600`; Body `14px`/`14.sp` `InkMuted`; Update version `13.sp` mono `AccentInk` | Cancel/Later `Pearl` + `Ink`; Delete `DangerFill` + `#FFFFFF`; Update `Forest` + `OnForest`; Track `ForestSoft` |
| **Notification Permission Banner (`VaultNotificationBanner`)** | Android | `fillMaxWidth`, `padding(start=16, top=12, end=16).dp`; inner `px=12.dp py=6.dp`; Bell icon `18.dp` + `8.dp` gap | `14.dp` radius | `1.dp` `AccentInk(25%)`; Text & `"Enable"` CTA `12.sp` | Bg `ForestSoft`; Icon & `"Enable"` `AccentInk`; Copy `Ink` |
| **Toast Stack & Snackbar (`ToastStack` / `VaultSnackbarHost`)** | Web / Android | Web `bottom-4 right-4 max-w-sm w-[calc(100vw-2rem)]`, item `px-4 py-2.5 gap-3`, icon `16px`, dismiss `28×28px`; Android default `Snackbar` inset | `14px` / `14.dp` radius; stack `gap-2` (`8px`) | Web `1px` `BorderHairline` + `shadow-sm`; Android `1.dp` `BorderHairline` in Dark Mode; `14px`/`14.sp` | Web `Surface` + `Ink` (`AccentInk` success / `Danger` error); Android Light `Ink` + `#FFFFFF`, Dark `Surface` + `#FFFFFF`, action `AccentInk` |
| **Back to Top (`BackToTopButton` / `VaultBackToTopButton`)** | Web / Android | `44×44px` / `44×44.dp`; Arrow icon `20×20px` / `20.dp` | Offset `20px` (`bottom-5 right-5`) / `16.dp` | `CircleShape`, `1px`/`1.dp` `BorderHairline`; Android `shadowElevation = 2.dp` | Bg `Surface`, icon `Ink` (Web hover `FocusRing` border + `AccentInk`) |
| **Skeleton Loaders (`VaultSkeletons`)** | Web / Android | Mirrors `1:1` SearchBar (`44px`/`44.dp`), TopBar (`64px`/`56.dp`), BottomNav (`64.dp`), and 6 Web / 3 Android `18px`/`18.dp` cards (`p-6` / `20.dp`) | Block radii: `6px`/`6.dp` text, `8px`/`8.dp` icons, `11px`/`11.dp` select, `rounded-full`/`CircleShape` pills | `1px`/`1.dp` `BorderHairline` on outer cards & search pill | Web `animate-pulse` `SurfaceSubtle`; Android `1150ms` linear shimmer `SurfaceSubtle(75% light / 85% dark)` → `#FFFFFF` / `#2D3139` |

---

## 3. Navigation, Routing & App Chrome

### 3.1 Tab & Route Structure
| Tab | Web Route | Android Surface | Badge Count Metric |
| --- | --- | --- | --- |
| **Check-ins** (default) | `/` | `HorizontalPager` page 0 | Active check-ins (`is_active == true`) |
| **Testnets** | `/testnets` | `HorizontalPager` page 1 | Active testnets (`is_active == true`) |
| **Wins** | `/wins` | `HorizontalPager` page 2 | Active wins (`is_active == true`) |
| **Wallets** | `/wallets` | `HorizontalPager` page 3 | Total saved wallets (`wallets.size`) |
| **UTC Time Converter** | `/utctimeconverter` | TopBar `More` overlay (`isUtcConverterVisible`) | None |

- **Web Routing**: Client-side `window.history.pushState` synced with `popstate`; Cloudflare Workers serves `index.html` with `200 OK` on direct deep links (`single-page-application`).
- **Android Deep Link & Back Navigation**: Tapping a Wins notification launches `MainActivity` (`launchMode="singleTop"`) with `EXTRA_TARGET_TAB = "wins"` and jumps directly to `VaultTab.WINS`. Pressing system Back while `isUtcConverterVisible` closes the UTC converter back to the active pager tab.

### 3.2 Top Navigation & Overflow Menus
- **Web Desktop (`>= sm`)**: Left-aligned `web3Vault` wordmark + 4 inline tabs (`Check-ins`, `Testnets`, `Wins`, `Wallets`) with active count pill (`font-mono`) and `2px` bottom underline; right-aligned `ThemeToggleButton` + `...` (`MoreHorizontal`) menu opening `#more-tools-menu` (`min-w-[180px]`, `p-1`):
  1. `UTC Time Converter` (Clock icon + active Check icon)
  2. Hairline divider
  3. `Sign out` (LogOut icon)
- **Web Mobile (`< sm`)**: Top bar with wordmark, `ThemeToggleButton`, and Hamburger/Close toggle expanding `#mobile-nav-menu` with stacked primary nav buttons, `UTC Time Converter` directly separated by hairlines (no "More" section label), and `Sign out`.
- **Android**: `VaultTopBar` (`56.dp`) with wordmark, theme toggle, and `MoreHoriz` `DropdownMenu` (`min = 180.dp`, `8.dp` icon-to-label gap, `4.dp` horizontal item inset, `10.dp` rounded corners) mirroring Web's desktop `#more-tools-menu`. Primary tabs live in `VaultBottomNavBar` with filled/outlined Material icons and a top sliding pill bar (`28.dp x 2.5.dp`).

---

## 4. Authentication & Session Lifecycle

### 4.1 Configuration Gate
- **Web**: `isSupabaseConfigured` checks `VITE_SUPABASE_URL` and (`VITE_SUPABASE_PUBLISHABLE_KEY` or `VITE_SUPABASE_ANON_KEY`). If missing, renders `SetupGuideView` with 3 numbered instructions and copyable `.env` snippet.
- **Android**: `SupabaseRepository.isConfigured` checks `BuildConfig.SUPABASE_URL` and `BuildConfig.SUPABASE_PUBLISHABLE_KEY`. If missing, `AuthScreen` renders a setup card showing required `android/local.properties` keys.

### 4.2 Auth Modes & Validation
- **Modes**:
  - Web: `signin`, `signup`, `forgot`, `recovery` (entered automatically when Supabase emits `PASSWORD_RECOVERY`).
  - Android: `SIGN_IN`, `SIGN_UP`, `RESET_PASSWORD`.
- **Password Rules** (shown during `signup` / `recovery`):
  1. At least 8 characters
  2. Uppercase & lowercase letters
  3. At least one number
  4. Confirm password match (`Passwords match`)
- **Submit Gating & Feedback**: Submit button remains disabled at `60%` opacity until required fields are valid (`isAuthFormReady`), and displays a centered `18px`/`18.dp` spinner (`Loader2` / `CircularProgressIndicator`) while submitting. Already-registered emails map to `"Account already registered."`.

### 4.3 Session Persistence & Auto-Logout Prevention
- **Web (`src/lib/supabase.ts`, `useVaultData.ts`)**: Enables `persistSession: true`, `autoRefreshToken: true`, `detectSessionInUrl: true`. Sign-out calls `supabase.auth.signOut({ scope: 'local' })` so signing out on Web never revokes refresh tokens on Android (and vice versa).
- **Android (`SupabaseRepository.kt`, `VaultViewModel.kt`, `MainActivity.kt`, `AndroidManifest.xml`)**:
  - `Auth` plugin configured with `autoLoadFromStorage = true`, `autoSaveToStorage = true`, `alwaysAutoRefresh = true`.
  - `android:allowBackup="false"` prevents stale Android Auto Backup snapshots from overwriting stored Supabase session preferences across reinstalls/restores.
  - `VaultViewModel` guards against transient drops:
    - `SessionStatus.Initializing`: Does not reset `isAuthInitializing` if already authenticated.
    - `SessionStatus.RefreshFailure`: Preserves `isAuthenticated` if a session was already active (`needsSessionRefresh = true`) and notifies `"Session refresh failed. Check your connection."` instead of logging the user out.
    - `MainActivity.onResume()` -> `VaultViewModel.onAppResumed()` invokes `SupabaseRepository.refreshSessionIfNeeded()` whenever `needsSessionRefresh` is true.
- **Initial Load Flash Prevention**:
  - Web uses `isVaultPending = vaultLoading || !hasLoadedVault`.
  - Android uses `hasLoadedData` in `VaultUiState`, setting `isLoadingData = true` atomically upon `SessionStatus.Authenticated` so skeleton loaders appear immediately before empty states can render.

---

## 5. Core Features, Card Anatomy & Business Logic

### 5.1 Check-ins & Testnets (`ProjectTrackerView` / `ProjectTrackerScreen`)
Both tabs share identical card UI, modal forms, sorting, and streak mechanics against separate tables (`checkin_items` + `checkin_logs` vs `testnets` + `testnet_logs`).
- **Card Anatomy**:
  1. **Header (`VaultCardHeader`)**: Truncated `name` + `Active` (blue `CheckCircle`) or `Completed` (muted `CheckCircle`) indicator + `Edit` & `Delete` icon buttons.
  2. **Wallet & Open Row (`VaultWalletOpenRow`)**: 2-column row (`1:1` when `app_url` is present, full-width dropdown otherwise) with category-filtered Wallet selector + `Open` external link button.
  3. **Check-in Row (`VaultCheckinRow`)**: Top hairline divider; left shows Flame icon (accent blue when `streak > 0`, muted when `0`) + monospace streak counter; right shows pill toggle button (`Check in` solid primary fill ↔ `Checked in` soft tint with border & check icon).
  4. **More Disclosure (`VaultProjectMoreSection`)**: Top hairline divider; exclusive accordion (opening one card closes any previously open card on that tab via `openMoreId` / `openMoreCheckinId` / `openMoreTestnetId`). Reveals:
     - `Explorer` (`Open` link if `explorer_url` exists)
     - `Links` (`X · Discord · CryptoRank`, accent blue if set, dimmed if empty)
     - `Start` (formatted `MMM d, yyyy` in `Asia/Yangon` or `—`)
     - `Reward` (truncated single-line text or `—`)
- **Modal Fields (`ProjectModal` / `ProjectItemDialog`)**: `Name` (required), `Status` (`Active`/`Completed`), `Wallet` (filtered to tab's wallet category), `URL`, `X`, `Discord`, `CryptoRank`, `Start` (native date picker / HTML date input), `Reward`. (`explorer_url` is preserved on edits.)
- **Search & Sorting**:
  - Matches `name`, `reward`, or assigned wallet `label`.
  - Order: Active items first (then Completed section under `Completed [count]` header with `opacity 0.55`), then unchecked-today before checked-in-today, then natural/case-insensitive alphabetical by `name` (ID tie-breaker).

### 5.2 Wins (`WinsView` / `WinsScreen`)
- **Card Anatomy**:
  1. `VaultCardHeader` (`name`, `Active`/`Completed`, Edit/Delete).
  2. `VaultWalletOpenRow` (filtered to `wins` wallets + `Open` link for `url`).
  3. Hairline divider + details stack:
     - `Type`: `Public` | `WL` | `GTD` | `FCFS` (monospace)
     - `Mint`: `MMM d, yyyy, h:mm a` in `Asia/Yangon` (or `—`)
     - `Notify`: `MMM d, yyyy, h:mm a` in `Asia/Yangon` (or `—`)
     - `Links`: `X · Discord`
- **Modal Fields (`WinModal` / `WinDialog`)**: `Name` (required), `Status`, `Type` (`Public`/`WL`/`GTD`/`FCFS`), `Wallet`, `URL`, `Mint` (Yangon `datetime-local` / Android `DatePickerDialog` + `TimePickerDialog`), `Notify` (Yangon `datetime-local` / DateTime picker), `X`, `Discord`.
- **Search & Sorting**:
  - Matches `name`, `win_type`, or assigned wallet `label`.
  - Order: Active before Completed; within each group, entries with `mint_at` precede nulls, sorted by smallest `|mint_at - now|` (closest-to-now first), preferring upcoming (`>= now`) on ties, then alphabetical by `name`.

### 5.3 Wallets Vault (`WalletsView` / `WalletsScreen`)
- **Card Anatomy**:
  - Left: `label` (`17px/17.sp` semibold), below it `truncateAddress(address)` (`6...4` monospace when length `> 14`) `·` `Category` (`Check-ins` | `Testnets` | `Wins`).
  - Right: `Copy` (swaps to blue `Check` icon for `1,800ms` + toast), `Edit`, `Delete`.
- **Modal & Security Validation (`WalletModal` / `WalletDialog`)**:
  - Fields: `Name` (required), `Address` (required, monospace when populated, `spellCheck=false`), `Category` (`Check-ins` | `Testnets` | `Wins`, required).
  - **Public-Only Address Guard (`validatePublicWalletAddress`)**:
    - Rejects empty input, any whitespace (`>= 6` words triggers explicit seed-phrase rejection), private-key prefixes (`nsec1`, `xprv`, `tprv`), sensitive keywords (`mnemonic`, `seedphrase`, `private_key`/`private-key`), and strings `< 16` characters.
  - Deleting a wallet sets `wallet_id = null` on any referencing Check-ins, Testnets, or Wins both in PostgreSQL (`ON DELETE SET NULL`) and immediately in local client state.

### 5.4 UTC Time Converter (`UtcConverterView` / `UtcConverterScreen`)
- **Stateless Client Tool**: No network calls or database persistence.
- **UI**: Centered card (`max-w-lg` / `512.dp`) with `"UTC Time Converter"` heading + circular Clock badge (`ForestSoft`), single monospace text input (`placeholder="14:30 or 2:30 PM"`) with inline clear `X` button.
- **Parsing (`utcConverter.ts` / `UtcConverter.kt`)**:
  - Strips optional trailing `UTC`/`GMT` (`+00:00`/`-00`) and `Z` markers.
  - Accepts 12-hour (`2:30 PM`, `2 PM`, `12:05:10am`) and 24-hour (`14:30`, `9:05`, `23:59:10`) inputs; invalid inputs silently hide the result panel until valid.
- **Conversion & Display**:
  - Anchors parsed hour/minute/second to today's UTC date and converts to the device's local system timezone (`Intl.DateTimeFormat` / `ZoneId.systemDefault()`).
  - Output divider reveals `<TIMEZONE_NAME (GMT...)>` (word `"Time"` stripped, uppercase, in `InkMuted` `14px/14.sp`) above `h:mm[:ss] AM/PM` (`30px/28.sp` monospace).

### 5.5 Timekeeping & External Link Security
- **Fixed Tracker Timezone**: Check-in day boundaries (`getYangonTodayDateKey`), read-only streak counters (consecutive days ending today or yesterday in `Asia/Yangon`), `start_date`, `mint_at`, and `notify_at` are all evaluated in **`Asia/Yangon` (UTC+06:30, no DST)** across Web, Android, and the Edge Function.
- **URL Sanitization (`sanitizeExternalUrl`)**: Rejects `javascript:`, `data:`, `vbscript:`, `file:` schemes; prepends `https://` if scheme omitted; allows only `http:`/`https:` with a valid host. Web opens links with `target="_blank" rel="noopener noreferrer"`; Android delegates to `LocalUriHandler.openUri`.

---

## 6. Database Schema, Row Level Security & Backend Automation

### 6.1 PostgreSQL Schema (`supabase/migrations/0001`–`0006`)
All tables belong to `public`, enable **Row Level Security**, and enforce `auth.uid() = user_id` (`SELECT`, `INSERT`, `UPDATE`, `DELETE` as applicable) with `user_id` defaulting to `auth.uid()`:

| Table | Key Columns & Constraints | Triggers / Indexes |
| --- | --- | --- |
| `wallets` | `id`, `user_id`, `label`, `address`, `category` (`'checkins' \| 'testnets' \| 'wins'`, default `'testnets'`), timestamps | `trg_wallets_updated_at`, `idx_wallets_user_id`, `idx_wallets_user_category` |
| `testnets` | `id`, `user_id`, `name`, `is_active`, `wallet_id` (`ON DELETE SET NULL`), `app_url`, `explorer_url`, `x_url`, `discord_url`, `cryptorank_url`, `start_date`, `reward`, timestamps | `trg_testnets_updated_at`, `idx_testnets_user_id`, `idx_testnets_wallet_id` |
| `testnet_logs` | `id`, `user_id`, `testnet_id` (`ON DELETE CASCADE`), `checked_in_on` (`date`), `created_at`; `UNIQUE(testnet_id, checked_in_on)` | `idx_testnet_logs_user_id`, `idx_testnet_logs_testnet_date` |
| `checkin_items` | Same project structure as `testnets` | `trg_checkin_items_updated_at`, `idx_checkin_items_user_id`, `idx_checkin_items_wallet_id` |
| `checkin_logs` | `id`, `user_id`, `checkin_id` (`ON DELETE CASCADE`), `checked_in_on` (`date`), `created_at`; `UNIQUE(checkin_id, checked_in_on)` | `idx_checkin_logs_user_id`, `idx_checkin_logs_checkin_date` |
| `wins` | `id`, `user_id`, `name`, `is_active`, `wallet_id` (`ON DELETE SET NULL`), `win_type` (`WL \| GTD \| FCFS \| Public`), `url`, `x_url`, `discord_url`, `mint_at`, `notify_at`, `notified_at`, timestamps | `trg_wins_updated_at`, `trg_wins_reset_notified_at` (clears `notified_at` whenever `notify_at` changes), `idx_wins_pending_notifications` |
| `device_tokens` | `id`, `user_id`, `fcm_token`, `platform` (`android \| web`), `device_name`, timestamps; `UNIQUE(user_id, fcm_token)` | `trg_device_tokens_updated_at`, `idx_device_tokens_user_id` |
| *Preserved Legacy* | `testnet_tasks`, `checkin_tasks`, `check_ins` (read-only/preserved non-destructively) | Owner-scoped RLS |

### 6.2 Edge Function (`supabase/functions/send-win-notifications/index.ts`)
- Invoked via `POST` (typically scheduled every minute via `pg_cron` + `pg_net`) authenticated with constant-time Bearer token comparison against `CRON_SECRET` or `SUPABASE_SERVICE_ROLE_KEY`.
- Queries up to 100 active Wins where `notify_at <= now()` and `notified_at IS NULL`, looks up `device_tokens` for those `user_id`s, mints/caches a Google OAuth2 RS256 token using `FIREBASE_SERVICE_ACCOUNT_JSON`, sends high-priority data-only FCM HTTP v1 payloads, deletes unregistered/invalid tokens (`UNREGISTERED`, `INVALID_ARGUMENT`, `SENDER_ID_MISMATCH`), and stamps `notified_at`.

---

## 7. Native Android Push, Local Alarms & R2 Updater

### 7.1 Hybrid Wins Reminder Pipeline (`notifications/`)
- **Channel**: High-importance `wins_reminders` (`Wins Mint Reminders`) with vibration enabled.
- **Notification Layout (`WinNotificationHelper`)**:
  - **Title**: Win name (e.g., `Test 0`).
  - **Body**: `<WinType> & <h:mma> (MMT)` (e.g., `Public & 2:35PM (MMT)` in `Asia/Yangon`; falls back to `<WinType> mint reminder` when `mint_at` is unset).
  - **Action Button**: When a sanitized `http`/`https` Win `url` exists, attaches an `"Open URL"` notification action launching `Intent.ACTION_VIEW` directly in the browser.
- **Dual Delivery + Deduplication**:
  1. **Local Alarms (`WinAlarmScheduler`)**: Syncs future active, un-notified, unclaimed Wins (including `url`) into `AlarmManager` (`setExactAndAllowWhileIdle` when permitted, `setAndAllowWhileIdle` fallback), persisted in `SharedPreferences("win_alarms_prefs")` and restored on device reboot by `BootCompletedReceiver`. Fires via `WinAlarmReceiver`.
  2. **Remote FCM (`Web3VaultMessagingService`)**: Registers token on login/token refresh into `public.device_tokens` (`Build.MANUFACTURER Build.MODEL`), unregisters on sign-out, formats the body locally with `WinAlarmScheduler.buildReminderBody`, and passes `url` to `WinNotificationHelper`.
  3. **Idempotency & Slot Sharing**: Both paths call `WinAlarmScheduler.tryClaimNotification(context, winId, notifyAt)` (normalizing `OffsetDateTime`/`Instant` to epoch ms, persisting synchronously via `.commit()`, and cancelling any pending `AlarmManager` intent for `winId`) and post under `manager.notify(winId, 0, notification)` (`setOnlyAlertOnce(true)`). Requires the `data`-only `send-win-notifications` Edge Function to be deployed so background FCM messages always route through `Web3VaultMessagingService`.

### 7.2 Self-Hosted APK Updater (`AppUpdater.kt` & `AppUpdateDialog.kt`)
- Activated only when `BuildConfig.APP_UPDATE_URL` is a valid `https://` URL (typically pointing to Cloudflare R2 `version.json`).
- Checks on ViewModel init and on `MainActivity.onResume()` (throttled to once every 60s), appending `?t=<epochMs>` with `Cache-Control: no-cache`.
- Compares `manifest.versionCode > BuildConfig.VERSION_CODE`, validates HTTPS for `apkUrl`, gates on `canRequestPackageInstalls()` (`ACTION_MANAGE_UNKNOWN_APP_SOURCES` prompt if disabled), streams APK download in 64KB chunks with progress callback into `cacheDir/updates/web3vault-<versionCode>.apk`, cleans stale APKs, and invokes `ACTION_VIEW` via `FileProvider`.
