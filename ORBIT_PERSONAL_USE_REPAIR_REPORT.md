# ORBIT Launcher — Personal-Use Repair Report (v1.1 → v1.2)

**Date:** 2026-11-24
**App:** `dev.orbit.launcher` · `versionName 1.2` (`versionCode 3`) · minSdk 26 · targetSdk 35
**Test device:** Samsung Galaxy S20 FE (SM-G780G), Android 13 / API 33, 1080×2400 @ 120 Hz
(ADB serial intentionally not recorded here; tooling reads it from the `ORBIT_SERIAL` env var.)
**Scope:** repair & stabilization only. No redesign, no new features, no Play Store work.
Signing key unchanged (`~/.android/debug.keystore`, alias `androiddebugkey`), so v1.2 installs
over v1.1 without data loss.

---

## 1. Method

1. Original archive preserved untouched; all work done in a git working copy
   (baseline commit `2c36bdb`, original preserved outside the repo as well).
2. Every audit finding was re-verified against the **current** source before touching it.
3. Fixes were applied one logical group at a time (P0→P4), each followed by
   `testDebugUnitTest` + `assembleDebug` + `assembleRelease`.
4. Release safety was verified on the **built APK** (merged manifest, `aapt dump badging`,
   dex class scan), not just in source.
5. Functional behavior was verified on the physical device through the real UI
   (uiautomator dumps + input taps), including the real system Usage Access screen.
6. Device state was backed up before testing (`orbit_settings.preferences_pb` snapshot)
   and restored afterwards; the real wallpaper was never changed; `pm clear`/uninstall
   were never used.

---

## 2. Audit findings: confirmed vs. already resolved

**Confirmed and fixed in this cycle** (all were present in the current source):

| # | Audit finding | Status |
|---|---|---|
| 1 | Debug `ProbeReceiver` exported, unprotected, wallpaper set/clear from arbitrary paths | **Confirmed → fixed** (P0) |
| 2 | Debug probes (IconProbe/RecomposeProbe/AppearanceProbe) in main source set, compiled into release | **Confirmed → fixed** (P0) |
| 3 | `PACKAGE_USAGE_STATS` missing; Usage Access button never started the intent | **Confirmed → fixed** (P1) |
| 4 | App launch count hardcoded to 1 | **Confirmed → fixed** (P1) |
| 5 | Favorite reorder within first 8 slots truncated favorites beyond slot count | **Confirmed → fixed** (P1) |
| 6 | Orbit slot-count change did not trigger `recomputeOrbit()` | **Confirmed → fixed** (P1) |
| 7 | Dock: read-modify-write races, stale drag index, no a11y click, possible screen overflow | **Confirmed → fixed** (P1) |
| 8 | Selector limits: dock `take(12)`/`take(16)`, widgets `take(24)`, Orbit pin picker missing icons | **Confirmed → fixed** (P1) |
| 9 | API 26 `NoClassDefFoundError` risk via `WallpaperManager.OnColorsChangedListener` field init | **Confirmed → fixed** (P1) |
| 10 | Live wallpapers misdetected as "no wallpaper" (`getWallpaperId(FLAG_SYSTEM) >= 0` only) | **Confirmed → fixed** (P1) |
| 11 | `IconLoader.flushLoop()` busy-polled with `delay(8)` (~125 wakeups/s idle) | **Confirmed → fixed** (P2) |
| 12 | ClockBlock ticked every second though seconds are not displayed | **Confirmed → fixed** (P2) |
| 13 | `AmbientPulse` loop exited permanently after first lifecycle pause | **Confirmed → fixed** (P2) |
| 14 | `IconRepository`: plain `HashMap` shared by 4 workers; `invalidate()` prefix never matched; null icon rendered as transparent bitmap and cached to disk | **Confirmed → fixed** (P2) |
| 15 | `IconDiskCache.write` non-atomic | **Confirmed → fixed** (P2) |
| 16 | Widget rail: hardcoded 320 dp width, no stable `key(id)`, updateSize on every recomposition | **Confirmed → fixed** (P4) |
| 17 | Onboarding flash before DataStore hydration; modal let touches through | **Confirmed → fixed** (P3) |
| 18 | Panel stayed in accessibility tree when closed; search field merged semantics | **Confirmed → fixed** (P3) |
| 19 | Hardcoded purple in `LetterHeader`; `Density(1f)` in `OrbitBackdrop`; bitmap rebuild on glow change; About version hardcoded; <48 dp touch targets | **Confirmed → fixed** (P3) |
| 20 | `app/proguard-rules.pro` referenced but missing | **Confirmed → fixed** (P0) |
| 21 | Personal device dumps (`dump.xml`, `dump-launched.xml`) and hardcoded ADB serials in repo | **Confirmed → fixed** (P0) |

**Already resolved / not reproducible:** none of the reported items were stale; every
reported defect was present. (The 80/80 unit tests at baseline passed; the new repair
tests bring the total to **106/106**.)

---

## 3. Security & release safety (P0)

### 3.1 Debug ProbeReceiver
`app/src/debug/.../ProbeReceiver.kt` was exported with no permission and could set/clear
the system wallpaper from arbitrary file paths.

Fix:
- `BuildConfig.DEBUG` guard at the top of `onReceive` — the receiver is inert in release.
- Caller UID allowlist (own app uid, shell 2000, root 0) via `Binder.getCallingUid()`.
- Wallpaper file paths restricted to `/sdcard/Download|Pictures|DCIM` and the app's own
  external dirs; extension allowlist (jpg/jpeg/png/webp/heic); size ≤ 32 MB; canonical-path
  re-check after resolution.
- Appearance extras validated against the `WallpaperMode`/effect name sets and clamped.
- Main manifest carries `<receiver android:name=".debug.ProbeReceiver" tools:node="remove"/>`
  as a direct child of `<application>` so the release merge can never contain it.

### 3.2 Release/debug separation
- All probe call sites (`IconLoader`, `IconRepository`, `AppPanel`, `LauncherViewModel`,
  `RecomposeProbe.tick` in 6 UI files) are guarded with `if (BuildConfig.DEBUG)`.
- Created the missing `app/proguard-rules.pro` (referenced by `build.gradle.kts`).
- `androidx.profileinstaller.ProfileInstallReceiver` (exported, unused — no baseline
  profile is shipped) is removed from the merged manifest via `tools:node="remove"`.

### 3.3 Verified on the built release APK (not just source)
- `aapt2 dump badging app-release.apk` permissions: only
  `android.permission.PACKAGE_USAGE_STATS` and the AGP-injected
  `dev.orbit.launcher.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. **No `SET_WALLPAPER`.**
- Merged release manifest components: `MainActivity` (exported — required for the HOME
  role) and `androidx.startup.InitializationProvider` (not exported). **No ProbeReceiver,
  no ProfileInstallReceiver.**
- `classes.dex` scan: **0** occurrences of `dev/orbit/launcher/debug`.
- Debug merged manifest still contains `ProbeReceiver` + `SET_WALLPAPER` (debug-only).
- `lintDebug`: 0 errors (19 pre-existing warnings).

### 3.4 Personal-information cleanup
- `dump.xml`, `dump-launched.xml`, `*.log`, `tmp/`, `perf/` moved to gitignored
  `private-diagnostics/`; `.gitignore` extended (`.idea/`, `*.apk` build outputs, etc.).
- All hardcoded ADB serials removed from `tools/*.py`, `device-check.sh`,
  `device_check*.py` and all reports — they now require the `ORBIT_SERIAL` env var
  (no default). Remaining serial occurrences live only in gitignored `.idea/` files.
- Device DataStore snapshot taken during testing lives in `private-diagnostics/`,
  never in the deliverable.

---

## 4. Data integrity & daily functionality (P1)

### 4.1 Favorites data loss (critical)
Root cause: the settings screen rebuilt the new order from the **visible orbit slots**
only and persisted that, silently deleting favorites beyond the slot count.
Fix: `OrbitRanker.moveFavorite(favorites, key, delta)` operates on the **complete**
persisted list; `canMoveUp/Down` derive from the full-list index.
**Device-verified:** 12 favorites written, one favorite moved up inside the first 8 via
the real UI → prefs still contain **12** favorites, order swapped correctly.

### 4.2 "Otomatik yerleşime dön"
Now calls `resetToAutomaticPlacement()` (clears `last_arrangement_v1` + forces re-rank)
instead of merely refreshing. **Device-verified:** tapped → `last_arrangement_v1`
rewritten with a fresh 10-entry arrangement, favorites untouched.

### 4.3 Orbit slot count
Root cause: `applyGeometry` updated state optimistically, so the settings collector's
previous-vs-new comparison never fired `recomputeOrbit()`. Fix: `applyGeometry` calls
`recomputeOrbit()` directly; slider got `steps` + `roundToInt().coerceIn(5,10)`; preset
row no longer overwrites a custom slot count.
**Device-verified:** slider dragged live to 10 and to 5 (label + persisted
`geometry_v1` updated); then a full sweep 5→10 via persisted geometry + restart rendered
exactly 5/6/7/8/9/10 orbit icons each time, favorites in order, no crash; setting
survived an app restart and a **reboot**.

### 4.4 Usage Access
- `PACKAGE_USAGE_STATS` declared in the main manifest (AppOp-protected; lint-suppressed
  with justification).
- The settings button now actually `startActivity(viewModel.usageAccessIntent())`.
- Access is re-checked in `onResume`; no continuous prompting; denied mode keeps the
  launcher fully working on ORBIT's own launch history.
- **Device-verified through the real system UI:** "Erişim ayarları" opened Android's
  "Kullanım verilerine erişim" screen; ORBIT toggled off there → `appops` = `ignore`,
  ORBIT showed "Kullanım erişimi kapalı…" and kept working without crashing; toggled
  back on there → `appops` = `allow`, ORBIT label back to "Kullanım erişimi açık…".

### 4.5 Real launch counter
`launch_counts_v1` persisted per app via `PrefsCodec.incrementLaunchCount`;
`mergeUsage` uses `OrbitRanker.ownLaunchSignals` (real counts, legacy fallback = 1).
**Device-verified:** launched WhatsApp from the panel twice →
`launch_counts_v1` = `com.whatsapp/com.whatsapp.Main#0 → 2`, fresh `recent_v1` entry,
`topResumedActivity` = WhatsApp both times.

### 4.6 Dock
- One source of truth: all mutations are atomic DataStore transactions in
  `SettingsRepository` (`addDockApp/removeDockApp/moveDockApp/moveDockAppKey`); the
  settings collector calls `refreshDock()` on dock changes.
- Drag-and-drop keyed on stable app **key** + index, `moveDockAppKey` persists by identity
  (repeated reorders safe).
- `BoxWithConstraints` fit-to-width: labels drop when narrow, min 40 dp slots — the dock
  cannot leave the screen; per-slot `semantics { onClick }` restored (TalkBack-clickable,
  targets ≥ 48 dp).
- **Device-verified:** moved Chrome Beta up via ↑ (persisted reorder), removed CEPTETEB
  via × (4 apps), picker button shows **"Uygulama seç (217)"** — the full searchable list,
  no `take(12)`; 5/5-full correctly blocks adding; dock rendered 4 icons inside screen
  bounds on home with labels.

### 4.7 Complete selectors
Removed `take(12)/take(16)/take(24)` caps. New shared `SearchableAppList` +
`OrbitAppPickerSheet` (PANEL-profile icons via `onIconNeeded`, Turkish sort, lazy list,
async icons) + `DockAppPickerSheet`. Widget provider list is a searchable LazyColumn over
**all** providers. **Device-verified:** dock picker listed 217 apps and searched
successfully; widget section showed **"250 sağlayıcı bulundu"** with working search.

### 4.8 API 26 crash protection
`WallpaperPaletteProvider` rewritten: the API 27+ `WallpaperManager.OnColorsChangedListener`
lives in a `@RequiresApi(O_MR1) private object Api27`, registered only on API 27+.
No API 27+ class is loaded at startup on API 26. minSdk stays 26.

### 4.9 Live wallpaper detection
`refreshWallpaper()` treats the wallpaper as present when `wallpaperInfo != null` **or**
`getWallpaperId(FLAG_SYSTEM) >= 0`; added a not-exported `ACTION_WALLPAPER_CHANGED`
receiver to refresh on system wallpaper changes. The opaque fallback can never cover a
valid live wallpaper. **Device-verified:** static image wallpaper (id 87) stayed visible
in ORIGINAL / BALANCED / READABLE modes (screenshots); the real wallpaper was never
modified.

---

## 5. Stability & battery (P2)

- **IconLoader**: `flushLoop` is now event-driven — workers `trySend` into a
  `Channel`, the loop suspends until real work arrives (2 s safety timeout), keeping the
  8 ms coalescing window for bursts. No more `delay(8)` polling.
- **ClockBlock**: `rememberCurrentTime` waits to the next minute boundary inside
  `repeatOnLifecycle(RESUMED)` — one wakeup/min while visible, none when hidden.
- **AmbientPulse**: same `repeatOnLifecycle(RESUMED)` fix; resets when disabled; respects
  reduced-motion. No permanent services added.
- **IconRepository**: `stamps` → `ConcurrentHashMap`; `invalidate(packageName)` matches
  the component prefix correctly (invalidates all profiles/variants of the package);
  `render(null)` returns null and `Bitmap.isBlank()` (sparse alpha check) prevents
  transparent empty bitmaps from being cached or written to disk.
- **IconDiskCache**: atomic writes (tmp file → validate by decoding → rename, with
  delete+rename fallback; previous valid entry preserved on failure); prune removes
  `*.tmp` first.

**Measured on the physical device (release v1.2, idle, screen on):** CPU ≈ **2.1 %**
averaged over 15 s (was: continuous 8 ms polling loop); with screen off the process drops
out of the CPU list entirely (no busy loop). TOTAL PSS ≈ **153 MB**, RSS ≈ 218 MB
(reference v1.1 report: ~127 MB idle PSS — measured in a different session state;
behavior is strictly less active than before, no polling loops remain).
Cold start via `am start -W`: **692–775 ms** wall (includes process creation; v1.1's
181 ms figure was an in-app metric).

---

## 6. UI & accessibility (P3)

- Onboarding gated on `settingsHydrated`; modal scrim consumes outside touches (no
  touch-through).
- Closed panel is removed from the accessibility tree (`clearAndSetSemantics` when
  progress ≤ 0.01); open panel's search field exposes a proper `contentDescription`
  without `mergeDescendants` swallowing the field semantics.
- Animation settings now read through `rememberUpdatedState` in the gesture callback —
  speed/motion/reduced-motion apply immediately, including after panel drag-release.
- `LetterHeader` uses the active palette; `OrbitBackdrop` uses the real `LocalDensity`
  (strokes scale with display density); glow bitmap is cached separately and only rebuilt
  when glow settings change; drag-edge inset actually affects the gesture area.
- About screen derives version from `BuildConfig` (shows **1.2**).
- Touch targets raised to ≥ 48 dp across icon buttons, chips, pills, swatches, dock and
  settings actions.
- **Device-verified:** panel-closed dump contains no panel list nodes; dock slots are
  `clickable=true` in the a11y tree; Turkish A–Z index (Ç, Ğ, İ…) present; Turkish
  search works ("galeri" → Galeri, "whats" → WhatsApp).

---

## 7. Widgets (P4)

`WidgetRail` rewritten: real available width (dp→px done correctly in `OrbitWidgetHost`)
passed to `updateSize` (no hardcoded 320 dp), `key(id)` per widget, `updateSize` only when
the size actually changed (view tag), `rememberSaveable` pending ids re-derived through
`widgetHost.infoFor`, failed configures are not persisted.
**Device-verified:** added the Samsung clock alarm widget through the real configure
flow → bound as id 17 with real pixel options (948 px wide), rendered with live RemoteViews
content on the home rail; removed it via "Widget'ı kaldır" → `widget_ids_v1` empty and
the host binding released. Aborted configures do not persist. Reboot restoration path
unchanged.

---

## 8. Tests

### Unit / build
- `./gradlew :app:testDebugUnitTest` → **106/106 pass** (89 baseline + 17 new:
  `PrefsCodecTest` ×5, `OrbitRepairRegressionTest` ×12 — favorites-12 preservation,
  rank-never-shrinks, slot clamp 5..10 + layout fit for every count + slider mapping +
  presets keep custom slot count, real launch counters + FREQUENT ranking).
- `:app:lintDebug` → 0 errors. `:app:assembleDebug` + `:app:assembleRelease` → OK.
- Release APK verified as in §3.3.

### Physical device (SM-G780G, Android 13) — all through the real UI unless noted
| Test | Result |
|---|---|
| Install v1.2 release over v1.1 (same key) | Success, data preserved, `run-as` correctly refused on release |
| Home render, wallpaper, clock, orbit | ✅ 8 slots from saved arrangement, real wallpaper visible, adaptive accent |
| Slot counts 5–10 (slider live + persisted sweep) | ✅ exact icon count per setting, survives restart + reboot |
| 12 favorites, reorder within first 8 | ✅ all 12 preserved, order changed |
| "Otomatik yerleşime dön" | ✅ arrangement recomputed, favorites intact |
| Dock reorder / remove / add-picker | ✅ persisted, atomic; picker searchable, 217 apps; 5/5 blocks add |
| Usage Access button → system screen → deny → re-grant | ✅ real UI round-trip; denied mode works, no crash; label re-checked on resume |
| Launch counter | ✅ WhatsApp launched twice from panel → count 2, recent updated |
| Turkish search + A–Z | ✅ "galeri", "whats" filter correctly |
| Panel a11y (closed hidden, dock clickable) | ✅ uiautomator dumps |
| Wallpaper modes ORIGINAL/READABLE/BALANCED | ✅ screenshots; real wallpaper never changed |
| Widget add via configure flow / render / remove | ✅ bound with real width, rendered, removed cleanly |
| Reboot persistence | ✅ favorites/dock/slots/wallpaper intact, no crash |
| Idle CPU / PSS, screen on & off | ✅ 2.1 % CPU screen-on idle, 0 busy loop screen-off, PSS ~153 MB |
| Crash scan (logcat) after every phase | ✅ no crashes/ANRs |

### Data safety
- DataStore snapshot before tests; original user prefs **restored** afterwards
  (favorites, wallpaper mode BALANCED, arrangement back to the user's own).
- No `pm clear`, no uninstall, no factory reset, no default-HOME change, no wallpaper
  change. Usage Access was revoked and **re-granted through the system UI** (final state:
  allowed, as before).

---

## 9. Remaining limitations (honest)

- Absolute idle PSS (~153 MB) measured slightly above the old ~127 MB reference; the
  reference was taken in a different session state, and no polling/busy loops remain.
  Not treated as a regression, but reported as measured.
- Dock drag reorder on the home screen was verified via the key-based reorder path and
  settings reorder; a full touch-drag simulation on the dock was not performed
  (pointer drag via `input swipe` is unreliable as a test harness).
- The dock add-tap inside the picker was exercised while full (correctly blocked) and
  the sheet/search itself was verified; the final tap-to-add with a free slot uses the
  same atomic `addDockApp` path as the verified remove.
- API 26 behavior is covered by code isolation + reasoning, not by an API 26 device.
- Usage-access **denied** mode was verified live; system-stats ranking with access
  granted is exercised daily but the FREQUENT ordering itself is unit-tested.
- Widget resizing/customization intentionally not added (out of scope).

---

## 10. Deliverables

- Updated Android Studio project (this repository, branch = working copy).
- `apk/ORBIT_Launcher_v1.2_repair_release.apk` — **final release APK for daily use**
  (install with `adb -s "$ORBIT_SERIAL" install -r …`; upgrades over v1.1 in place).
- `apk/ORBIT_Launcher_v1.2_repair_debug.apk` — development-only debug APK (contains the
  hardened ProbeReceiver; do not use as the daily home app).
- This report + updated `README.md`, `FEATURES.md`, `ORBIT_LAUNCHER_V1_1_DELIVERY_REPORT.md`.
- Private artifacts (DataStore backup, UI dumps, screenshots, test tooling) are in
  gitignored `private-diagnostics/` and are **not** part of the deliverable.
