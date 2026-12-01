# ORBIT Launcher — Personal Daily-Use Audit & Final Stabilization

**Build audited:** `dev.orbit.launcher` · `versionName 1.2.1` (`versionCode 4`)
**Audit date:** 2026-11-24
**Device:** Samsung Galaxy S20 FE (SM‑G780G), Android 13 / API 33, 1080×2400 @ 120 Hz
**Role:** independent verification of the v1.2 repair cycle + final stabilization for personal daily use
**Scope:** verify, repair only what is broken, document honestly. No redesign, no new features, no
Play Store infrastructure, no new dependencies, no new permissions.

---

## 1. How this audit was performed

1. Read `README.md`, `FEATURES.md`, `ORBIT_LAUNCHER_V1_1_DELIVERY_REPORT.md` and
   `ORBIT_PERSONAL_USE_REPAIR_REPORT.md` first, as claims — not as facts.
2. Compared those claims against the **current** source (`app/src/main`), file by file, starting
   with the files named in the audit brief (manifest, `MainActivity`, `LauncherViewModel`,
   `SettingsRepository`, `OrbitSettings`, the whole icon pipeline, `DockBar`, `AppPanel`,
   `OrbitBackdrop`, `WallpaperPaletteProvider`, `OrbitWidgetHost`, `SettingsScreen`,
   `SettingsSections`).
3. Re-ran every automated check from a clean task state (`--rerun`, so nothing could pass by being
   "up-to-date").
4. Inspected the **built APKs** (aapt2 badging, merged manifest, `classes*.dex` string scan), not
   just the source.
5. Drove the real UI on the physical phone through `adb`/uiautomator (taps, long presses, text
   input, dumps), with the user's data backed up first and restored afterwards.
6. Measured battery/CPU/frame behaviour instead of trusting earlier numbers.
7. Only then fixed the defects that still existed, one at a time, each re-measured.

Nothing was deleted, uninstalled or wiped. The real wallpaper was never modified. The phone's
default HOME is still ORBIT at the end (see §8).

---

## 2. Documentation reconciliation: what was stale, and what is true now

| Claim in the old docs | Reality in the current code | Action |
| --- | --- | --- |
| "`IconLoader`: 4 decoders + an **8 ms publication loop**" (README §4, FEATURES §13) | The loop is **event-driven** since v1.2: it suspends on a signal and only waits the 8 ms window after real work arrives. The doc text was describing the pre-v1.2 implementation. | Docs corrected. |
| "Unit tests **80/80**" (README §6) vs "**106/106**" (README intro, repair report) | 106 tests exist and **106/106 pass** on a forced re-run. The 80/80 table is the v1.1 baseline. | Docs corrected to 106/106. |
| Cold start: **727 → 285 ms** (v1.1 performance report) vs **181 ms** (icon-memory report) vs **692–775 ms** (`am start -W`, repair report) | These measure different things: in-app first-frame vs `am start -W` wall clock including process creation. Re-measured now: **200–219 ms** `am start -W` on 1.2.1 release. | Docs label which metric is which. |
| Idle: "243 frames / 20 s ≈ 12 fps", "idle CPU ≈ 2.1 %" | The frame figure matches the design (12 fps ambient pulse). The **2.1 % CPU figure did not reproduce**: an untouched home screen measured **14 % of one core** in release. | Confirmed as a real defect, fixed; see §4.1. |
| "Panel icons released 10 s after close", "wheel: 4 decoders" | True in source, but the wake-up path silently defeated the 4-decoder design; see §4.2. | Confirmed and fixed. |
| UI/dock accessibility "complete" | Dock slots exposed **two** identical nodes; several settings rows did the same. | Confirmed and fixed; see §4.3. |

Historical defects from the earlier reports (ProbeReceiver, favourites truncation, Usage Access
button, slot-count recompute, dock races, selector caps, API 26 wallpaper listener, live-wallpaper
detection, clock ticking, icon concurrency/blank icons, non-atomic disk writes, widget width/keys)
were each re-checked in source and are genuinely resolved in this codebase. They were **not**
redone.

---

## 3. Verified current state (automated)

| Check | Command | Result |
| --- | --- | --- |
| Unit tests | `:app:testDebugUnitTest --rerun` | **106 / 106 pass**, 0 failures, 0 errors, 0 skipped |
| Lint | `:app:lintDebug` | **0 errors** (19 warnings, 2 information — pre-existing version/KTX/`allowBackup` suggestions) |
| Debug build | `:app:assembleDebug` | success |
| Release build | `:app:assembleRelease` | success, R8 + resource shrinking |
| Release APK size | — | 1.34 MB |
| Release permissions | `aapt2 dump badging` | `PACKAGE_USAGE_STATS` + AGP-injected `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` only. **No `SET_WALLPAPER`.** |
| Release components | merged manifest | `MainActivity` (exported, HOME + LAUNCHER), `androidx.startup.InitializationProvider` (not exported). **No ProbeReceiver, no ProfileInstallReceiver.** |
| Release dex | `strings classes.dex \| grep dev/orbit/launcher/debug` | **0** references |
| Debug APK | badging/manifest | still carries `ProbeReceiver` + `SET_WALLPAPER` (debug source set only, uid-allowlisted, `BuildConfig.DEBUG`-guarded) |

---

## 4. Defects confirmed in this audit and fixed

Each entry: root cause → file → smallest repair → measurement.

### 4.1 Idle home screen burned ~14 % of a core for a 12 fps decorative glow

* **Root cause.** `rememberAmbientClock` advanced its tick with `withFrameNanos`, which keeps the
  Compose frame clock subscribed **at the display refresh rate** (120 callbacks/s) even though only
  ~12 of those frames were drawn. Additionally each drawn frame is a full-window redraw
  (`dumpsys gfxinfo`: 1800 of 2346 frames hit "Slow issue draw commands", GPU p50 5 ms / p90 11 ms)
  for a 9-second fade that changes by ~1 % of its range per tick.
* **Files.** `ui/components/AmbientPulse.kt`.
* **Repair.** Tick from a `delay` with an absolute next-deadline (no drift, no per-vsync callback);
  interval 83 ms → 125 ms (12 fps → 8 fps). The picture, the fade and the "Ortam animasyonu" switch
  are unchanged.
* **Measurements (release, home screen visible, untouched, 20 s window).**
  | | frames / 20 s | CPU |
  |---|---|---|
  | before (12 fps, `withFrameNanos`) | 243 | 2800 ms → **14 %** of one core |
  | after (8 fps, `delay`) | 162 | 1260 ms → **6 %** |
  | ambient effect disabled (control) | 0 | 80 ms → **0.4 %** |
  Debug build: 20 % → 9.8 %. Cold start unaffected (200–219 ms).
* **Regression test.** Not a unit-testable path (Compose clock + lifecycle). Verified by the
  measurement above plus frame-count evidence that the pulse still animates (162 frames/20 s).

### 4.2 The four icon decoders silently behaved like one

* **Root cause.** Workers waited on a **conflated `Channel<Unit>`**; a channel hands one signal to
  *one* receiver. A burst enqueued 200 icons with one `trySend`, so a single worker drained them
  while the other three stayed parked behind the 2 s safety timeout.
* **Files.** `data/IconLoader.kt`.
* **Repair.** Replace the channel with a `MutableStateFlow<Long>` work counter. Each worker reads
  the counter *before* it looks for work and then waits for the counter to change, so one enqueue
  releases **every** idle worker and no wake-up can be lost.
* **Measurement.** Cold start with the icon disk cache deleted; count of cached icons over time:
  | | t=1 s | t=2 s | complete |
  |---|---|---|---|
  | before | 70 | 91 | ~3.2 s |
  | after | 70 | **185** | ~2.5 s |
  (220 icons total on this device.) Throughput in the burst window rose ~4.5×, completing the
  warm-up about a second earlier.
* **Regression test.** `IconLoader` depends on Compose `ImageBitmap` and `Dispatchers.Main`, so a
  JVM unit test would need new test dependencies and a fake main dispatcher; that was deliberately
  avoided. Verified by the measurement above.

### 4.3 Duplicate accessibility nodes on the dock and in settings rows

* **Root cause.** `DockBar` wrapped every slot in `.semantics { role; contentDescription; onClick }`
  while the tile inside already published its own node, so a two-app dock exposed **four** nodes:
  every dock app was announced and focusable twice. The same shape existed in `OptionChip`
  (settings chips), `HubRow` (settings navigation) and `ActionRow` (long-press sheet).
* **Files.** `ui/components/DockBar.kt`, `ui/settings/SettingsComponents.kt`,
  `ui/settings/SettingsScreen.kt`, `ui/components/AppActionSheet.kt`.
* **Repair.** `clearAndSetSemantics` for the dock slot (the pointer gesture stays invisible to a
  screen reader, so the slot still exposes its own button action); `mergeDescendants = true` for the
  chip/hub/action rows so each is one control instead of a label plus a stray text node.
* **Measurement.** Accessibility dump on the dock: **4 nodes for 2 apps → 2 nodes**, one per app,
  with the app name and the "aç" action on it. Settings hub titles no longer appear twice.
* **Note.** `mergeDescendants` is what TalkBack uses to treat a row as one focusable node; a raw
  `uiautomator` dump can still list the inner TextView. TalkBack itself was not enabled during this
  audit (see §7).

### 4.4 Minor text/comment drift

* `SettingsSections` dock subtitle read "arayın;ilk" (missing space) → fixed.
* `IconRepository` comment claimed a 32 MB bitmap cache while `CACHE_BYTES` is 24 MB → comment
  corrected to describe the real bound.

---

## 5. Functional verification on the physical device

Release 1.2.1 unless noted; every item was driven through the real UI, not by calling internals.

| Area | Check | Result |
| --- | --- | --- |
| HOME role | `cmd shortcut get-default-launcher` | ORBIT is the default launcher |
| HOME role | `KEYCODE_HOME` from another app | returns to ORBIT, panel closed, orbit intact |
| Home | clock + Turkish long date ("24 Kasım Salı"), 8-slot orbit | real icons and names, minute-accurate clock |
| Panel | handle tap | opens, `Tümü / Favoriler / Son` chips, close button |
| Panel | Turkish A–Z index | 33 letters (A B C Ç D E F G Ğ H I İ J K L M N O Ö P Q R S Ş T U Ü V W X Y Z #) |
| Panel | letter jump (tap **S**) | list jumps to "S Wallet / Saat / sahibinden" |
| Panel | search "whats" | filters to WhatsApp, clear button works |
| Launch | tap WhatsApp row | WhatsApp opens (foreground = `com.whatsapp`) |
| Long press | app row → sheet | Aç · Favorilere ekle/çıkar · Dock'a ekle/çıkar · Uygulama bilgisi · Gizle |
| Favorites | add → count, remove → count | 1 → **2** → **1** favorite; nothing lost |
| Dock | enable switch (real switch, not the label) | dock appears on home |
| Dock | add 2 apps from the searchable picker | "2/5 yuva dolu", both tiles render on home |
| Dock | reorder with ↓ in settings | order changes, persists, home reflects it |
| Dock | long press a slot | app options sheet opens (incl. "Dock'tan çıkar") |
| Dock | remove both + disable | restored to the owner's original state (0 apps, off) |
| Settings | theme PURPLE → TEAL → PURPLE | persisted each time, whole UI re-coloured |
| Settings | wallpaper BALANCED → ORIGINAL → BALANCED | persisted; measured overlay difference (mean luma 87.4 vs 72.7 in the lower band) |
| Settings | usage access | "Kullanım erişimi açık…" (grant was already present), 7/30-day options present |
| Settings | Widget section | opens, provider list builds, no crash (no widget configured on the device) |
| Appearance | original vs balanced vs readable | original really removes scrim/tint/waves/glow/vignette |
| Wallpaper | system wallpaper | never modified; window shows the real wallpaper (`FLAG_SHOW_WALLPAPER`) |
| Lifecycle | ORBIT in background (Settings app in front) | 180 ms CPU / 20 s (**~0.9 %**), **no frames** |
| Restart | `force-stop` ×3 → cold start | data intact, 200–219 ms |
| **Reboot** | real `adb reboot` | ORBIT auto-returns as HOME, no keyguard, favorites/theme/orbit order intact, 0 fatal entries in logcat |
| Update path | debug → release install over the installed app (same debug keystore) | favorites, theme, orbit order, usage grant all preserved |

---

## 6. Security & privacy assessment

* **Release APK contains no debug code.** `ProbeReceiver` and every probe call site live behind
  `BuildConfig.DEBUG` / the debug source set; the release dex has **0** `dev/orbit/launcher/debug`
  references, and the manifest removes the receiver explicitly (`tools:node="remove"`).
* **Release permissions are minimal:** `PACKAGE_USAGE_STATS` (an AppOp: declaring it only makes
  ORBIT *eligible* in Settings → Usage Access; the user still grants it) and the AGP-generated
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. No `SET_WALLPAPER`, no `BIND_APPWIDGET`, no
  `QUERY_ALL_PACKAGES`, no internet permission.
* **Exported components:** only `MainActivity` (required for HOME). The `androidx.startup` provider
  is not exported; the unused `ProfileInstallReceiver` is removed from the merged manifest.
* **Debug receiver hardening** (kept, still correct): UID allowlist (own app / shell 2000 / root),
  wallpaper paths restricted to media directories with extension + size caps and canonical-path
  re-check, appearance extras validated and clamped.
* **No telemetry, analytics, network or background services.** No new permissions were added by
  this audit.
* **Personal data kept out of the repo:** device dumps and the prefs snapshot live in the gitignored
  `private-diagnostics/` directory; no ADB serial is written into reports.

---

## 7. Remaining limitations and things NOT verified by this audit

Stated plainly, so nothing here is claimed as tested when it was not.

1. **Dock drag-and-drop with a real finger was not re-verified.** The gesture is "hold, then drag";
   `adb`'s `input` cannot inject one continuous press‑move‑release stream (`motionevent` calls are
   separate streams, and `input draganddrop` starts moving before the long-press timeout, which the
   gesture handler correctly rejects). Long-press on a slot (opens options) and settings-based
   reordering (persists, renders) **were** verified. The code path itself is unchanged from the
   version whose device test is recorded in `ORBIT_PERSONAL_USE_REPAIR_REPORT.md`.
2. **TalkBack speech was not listened to.** No accessibility service was enabled during the audit.
   The semantics tree was inspected via dumps; labels, roles, duplicate removal and 48 dp targets
   are verified there, focus order and pronunciation are not.
3. **Work profile icons** — code path preserved, no work profile exists on this device.
4. **Landscape/rotation** was not re-run in this pass (deliberately: the owner's rotation and
   animation settings were left untouched).
5. **Widgets** — the real `AppWidgetHost` path is intact and its settings screen builds the provider
   list, but no widget is currently configured on the phone, so widget rendering/restore was not
   re-exercised in this pass (it was verified across a real reboot in the previous cycle).
6. **60 Hz** behaviour not measured; every number here is at 120 Hz.
7. **~6 % of one core at idle remains by design** while the ambient pulse is on: 8 fps of full-window
   GPU work for the glow. Turning the effect off ("Görünüm → Ortam animasyonu") measures 0.4 %.
   This is the honest cost of the visual identity, not a leak or a loop.
8. `UsageStatsManager`-based ranking is only as complete as the system grant allows; without it the
   launcher keeps working on its own launch history.

---

## 8. Device state at the end of the audit

* Default HOME: **ORBIT** (`dev.orbit.launcher/dev.orbit.launcher.MainActivity`), installed as
  `1.2.1 (versionCode 4)`.
* Owner data preserved: favorites (1 pinned app), orbit order (8 slots), theme **Mor**, wallpaper
  appearance **Dengeli**, usage-access grant, recents and launch counts.
* Real system wallpaper: unchanged (only read for the palette; the debug wallpaper test hook was
  never used).
* Dock: back to the owner's setting (disabled, no apps).
* System settings: `window_animation_scale` and `transition_animation_scale` were already `0.0`
  and `animator_duration_scale` `1.0` before the audit; `animator_duration_scale` was temporarily
  set to `0` for one measurement and **restored to 1** immediately (verified). `user_rotation` and
  display size/density were never touched.
* No app data cleared, nothing uninstalled.

---

## 9. Recommended next steps (optional, not done here)

1. Try the dock drag once with a finger and report whether it feels right — that is the one gesture
   automation could not cover.
2. If idle battery ever matters more than the glow, leave "Ortam animasyonu" off (0.4 % vs 6 %).
3. If widgets are wanted later, add one and reboot once; the restore path is unchanged since the
   last cycle's verified reboot.
4. A baseline profile (macrobenchmark module) is still the only obvious remaining cold-start win
   (~200 ms today); it needs a new module, so it was out of scope.

---

## 10. Deliverables

| Artefact | Path |
| --- | --- |
| Daily-use release APK | `apk/ORBIT_Launcher_v1.2.1_audit_release.apk` |
| Debug APK (probes) | `apk/ORBIT_Launcher_v1.2.1_audit_debug.apk` |
| This report | `ORBIT_PERSONAL_USE_FINAL_AUDIT.md` |
| Changelog | `CHANGELOG.md` |
| Updated docs | `README.md`, `FEATURES.md`, `ORBIT_LAUNCHER_V1_1_DELIVERY_REPORT.md` |
| Test evidence | Gradle test XML (`app/build/test-results/testDebugUnitTest/`), lint XML (`app/build/reports/lint-results-debug.xml`), measurement commands in §3–§4 |
| Private diagnostics (not distributed) | `private-diagnostics/` (device dumps, prefs snapshot, UI driver) |

Signing continuity: the release APK is still signed with the same local debug keystore
(`~/.android/debug.keystore`, alias `androiddebugkey`), so it installs over 1.2 without losing data
— demonstrated on the device during this audit (debug → release → reboot, data intact).
