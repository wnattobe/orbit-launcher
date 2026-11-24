# Changelog

All notable changes to ORBIT Launcher, newest first. Dates are local (TRT).

## 1.2.1 — 2026-11-24 — personal daily-use audit build

Verification-first pass over 1.2: every claim in the docs was checked against the source and the
built APKs, then three real defects were fixed. No new features, no new permissions, no new
dependencies. Details: `ORBIT_PERSONAL_USE_FINAL_AUDIT.md`.

### Fixed
- **Battery — idle home screen.** The ambient pulse advanced with `withFrameNanos`, which kept the
  Compose frame clock running at the display refresh rate (120 callbacks/s) for ~12 drawn frames.
  It now ticks from a `delay` at 8 fps. Measured on the S20 FE (release, untouched home screen,
  20 s): **14 % → 6 % of one core**; the pulse still animates (162 frames / 20 s), disabling the
  effect measures 0.4 %.
- **Icons — decoder pool.** The event-driven `IconLoader` woke its workers through a conflated
  channel, so one enqueue woke a single decoder and the other three waited behind the 2 s timeout;
  four decoders behaved like one during every burst. The wake-up is now a broadcast work counter.
  Cold warm-up of the icon disk cache: 91 icons by t=2 s before → **185 by t=2 s** after, finishing
  about a second sooner.
- **Accessibility — dock and settings rows.** Every dock slot exposed two identical nodes (its own
  semantics plus the tile's), so a screen reader announced and focused each dock app twice; the same
  pattern existed on settings chips, settings navigation rows and long-press sheet rows. Dock slots
  now use `clearAndSetSemantics` (4 nodes for 2 apps → **2**), the settings rows merge their
  descendants into a single control.

### Changed
- Ambient pulse tick 83 ms (12 fps) → 125 ms (8 fps). Same visuals, half the redraws.
- `versionCode 3 → 4`, `versionName 1.2 → 1.2.1`, so the audited build is identifiable on the phone.

### Docs
- Corrected stale claims: the icon pipeline's "8 ms publication loop" is event-driven, the unit-test
  baseline is 106/106 (not 80/80), and performance figures now state which metric they come from
  (in-app first frame vs `am start -W`).
- Added `ORBIT_PERSONAL_USE_FINAL_AUDIT.md` and this changelog.
- Minor copy fix ("arayın; ilk …") and a corrected cache-size comment in `IconRepository`.

### Verified
106/106 unit tests, 0 lint errors, debug + release builds, release APK has no debug classes and only
`PACKAGE_USAGE_STATS`, device flows (home, panel, search, launch, favorites, dock, settings, wallpaper
modes, usage access), background idleness (~0.9 % CPU, 0 frames), process restart and a **real
reboot** with data intact. Not re-verified: finger drag-and-drop on the dock, TalkBack speech,
work profile, landscape, widgets (see the audit's §7).

## 1.2 — 2026-11-24 — personal-use repair cycle

- Security: debug `ProbeReceiver` locked down; probes and `SET_WALLPAPER` removed from release;
  `proguard-rules.pro` added; personal dumps and hardcoded ADB serials removed from the repo.
- Data integrity: favorites no longer truncated by reordering inside the visible slots; orbit slot
  count applies immediately and persists; automatic-placement reset; real launch counters.
- Usage Access: permission declared and the settings button actually opens the system screen.
- Dock: atomic DataStore mutations, key-based reorder, fit-to-width, TalkBack clickable.
- Complete searchable app/widget selectors (no `take()` caps).
- API 26 wallpaper-listener isolation; live-wallpaper detection; wallpaper-changed receiver.
- Battery: event-driven icon publication, minute-based clock, lifecycle-aware ambient pulse,
  `ConcurrentHashMap` stamps + correct invalidation, blank-icon guard, atomic disk cache writes.
- UI: onboarding hydration gate, panel semantics, palette fixes, 48 dp touch targets.
- Widgets: real measured width, stable keys, no per-recomposition `updateSize`.

## 1.1 — 2026-11 — adaptive orbit and real launcher surface

Adaptive dial with 5–10 slots and live preview, 8 theme modes from wallpaper colours, dock (3–5),
real `AppWidgetHost` widgets, animation settings, 9-section settings, smart placement (`HYBRID`),
HOME role flow, real system wallpaper behind a transparent window. Performance pass: 120 fps panel
scrolling, 12 fps idle clock instead of infinite animations.

## 1.0 — 2026-11 — first working launcher

Orbit home screen, Niagara-style right panel, real `LauncherApps` discovery and launching,
favorites, hidden apps, search, Turkish sorting, A–Z index, DataStore persistence.
