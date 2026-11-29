# Changelog

All notable changes to ORBIT Launcher, newest first. Dates are local (TRT).

## Unreleased — settings UI polish + motion, panel "Sık Kullanılan" + reliable recents
### Added
- **App panel — "Sık Kullanılan" chip.** A new list between Favoriler and Son ranks apps by launch
  count (ties broken by the more recent launch, top 12). Favoriler stays exactly what the user added
  with *Favorilere ekle*; frequency is no longer conflated with it.
- **"Sık Kullanılan listesi" setting** (Ayarlar > Uygulamalar): 6 / 12 / 18 / 24 apps, persisted as
  `frequent_limit_v1` and clamped to 6..24 by `OrbitSettings.sanitizeFrequentLimit`.
- Empty-state copy for the new list and for an empty "Son" list.
- **Ayarlar > Uygulamalar > "Yörüngede ne gösterilsin"** kartı yeniden yazıldı: dört modun ne yaptığı
  açıkça yazıyor ve altında canlı dağılım görünüyor ("Şu an: 1 favori · 0 sık kullanılan · 8 son
  açılan · 0 otomatik"), böylece seçilen kuralı ekrandan ayrılmadan doğrulayabiliyorsun.
- **Ayarlar > Uygulamalar > "Durum" kartı:** kullanım erişimi açık/kapalı rozeti, sıklık verisinin
  kaynağı (ORBIT geçmişi · ya da ORBIT + sistem, son 7/30 gün), favori / sık kullanılan (dolu/limit) /
  son açılan / gizli / toplam uygulama sayıları. Sayılar panel listeleriyle aynı fonksiyonlardan
  üretiliyor (`AppLibraryStats`), yani ekranda görünenle çelişemez.
- **Ayarlar ana sayfası satırları** artık canlı özet taşıyor: Uygulamalar (favori/sık kullanılan/izin),
  Dock (dolu yuva, açık/kapalı), Widget'lar (widget sayısı).
- **A-Z strip while a search has no results.** "Sonuç bulunamadı" now keeps the index; tapping or
  dragging a letter clears the query and jumps to that section (no need to reopen the panel).

### Added
- **Uninstall from the long-press sheet.** `Uygulamayı sil` (red, last row) opens the platform's own
  confirmation dialog; ORBIT never deletes silently. Works from the panel and from the orbit. Needs
  `REQUEST_DELETE_PACKAGES` (normal permission) — without it the system closes the dialog instantly
  with `Unid ... does not have android.permission.REQUEST_DELETE_PACKAGES` (measured). After a real
  uninstall, ORBIT clears that package's dock slot, favourite, hidden flag, recents and launch
  counter, so a reinstall starts clean.

### Fixed
- **Opening an app that was not on the dial did nothing.** In Hibrit mode the long-term usage score
  of a single fresh launch never beat established apps, so the newly opened app silently stayed off
  the home screen. The most recently opened app now always owns one of the automatic slots
  (`anchorInHybrid`), so it shows up immediately; favourites are never displaced and a dial with a
  free slot is left untouched. Combined with the stable-slot rule this means: one icon changes, at
  the position of the app that dropped out.
- **The home-screen rule was hard to find.** Ayarlar now opens with a card titled **"Ana ekranda ne
  gösterilsin"** (Hibrit / Favoriler / Sık kullanılan / Son açılan) and a live breakdown, instead of
  hiding the same setting two levels down in Ayarlar › Uygulamalar.
- **The dial no longer reshuffles when you tap an app.** The ranking now decides only which apps
  belong on the ring; an app that is already there keeps its exact slot, and only the slot of an app
  that dropped out is refilled (`OrbitRanker.preserveSlots`). A launch that does not change the set
  moves nothing at all; a launch that does change it swaps one icon, at the vacated position.
  Changing the rule (mode, favourites, slot count), "Yenile" and "Otomatik yerleşime dön" still
  rank from scratch, because those are explicit requests for a new arrangement.
- **The dial ignored usage and mode changes.** Every recompute re-applied `lastArrangement`, so the
  previously shown order won over the ranking: "Son açılan" kept yesterday's order and a newly
  opened app was appended to the end instead of the first slot, and switching the placement mode did
  nothing visible. The ranking is now used directly (`OrbitRanker.applyPreviousArrangement` and its
  write path were removed); favourites stay stable because their order comes from the saved favourite
  list, and the mode card states explicitly that FREQUENT/RECENT do not pin favourites.
- **A-Z strip letter colours.** Letters whose section had no apps (in practice Ğ, Ö, Ş, Ü) were drawn
  at 35 % opacity and read as a different colour; every letter now uses the same colour, and only the
  active section is highlighted with the accent pill.
- **"Son" list lagged behind the last launch.** The dial rebuilt its usage map only when the
  5-minute system-statistics cache expired, so an app opened a moment ago was missing from
  "Son"/"Sık kullanılan" until the cache aged out. ORBIT's own launch history and counters are now
  merged on every pass, and the panel lists rank from the same merged signals.
- **Recents now include apps opened outside ORBIT.** With Usage Access granted, the system's last
  foreground time is merged into the recent list, so an app opened from a notification or another
  app is the first row in "Son".

- Opening A101 from the panel and returning home put A101 first in "Son"; "Sık Kullanılan" ordered
  Instagram/NexaTunnel above it (higher launch counts), and Favoriler showed only the app that was
  long-pressed and added.
- Setting the length to 6 cut the "Sık Kullanılan" list to exactly six rows, and the value survived a
  reinstall (DataStore had `frequent_limit_v1 = 6`).
- A search for "zzqqq" showed "Sonuç bulunamadı" with the A-Z strip still present; tapping K cleared
  the search field and scrolled the full list to the K section.
- Mode check on the same device: **Son açılan** put the just-opened A101 in slot 1, **Sık kullanılan**
  put Instagram (highest count) first, **Hibrit** pinned the A101 favourite at slot 1 — all three read
  from the numbered "Yörünge yerleşimi" rows and confirmed on the dial itself.

### UI polish
- **Settings buttons.** Every pill button was rebuilt on one shared `PillButton` (filled / outlined,
  48 dp tall, label centred). The old inline implementations applied `padding` before
  `heightIn(min = 48.dp)` inside a `Box` without content alignment, so pills rendered ~66 dp tall
  with the label pinned to the top; short labels ("Yenile") turned into near-square blobs. Measured
  after the fix on the device: pill height 48 dp, label centre delta 0 px.
- **Choice chips** (`OptionChip`) use the same 48 dp geometry and cross-fade their fill, border and
  label when the selection changes instead of swapping colours instantly.
- **Settings hub rows** put the leading dot, title and chevron on one line, so the dot and chevron
  stay on the title line for rows with a third status line (they used to drop to the card centre).
  Subtitles and status lines are indented to the title.
- **Slider track** keeps a visible inactive tone; the near-invisible unfilled part read as a
  detached thumb and a stray dot at the end of the control.
- Removed the unlabelled accent dot that floated in the header of every settings page.

### Motion
- Fade-through transition between settings pages (fade + 0.985 scale, no size animation, no
  choreography), plus press-scale feedback on hub rows and pill buttons. Every animation snaps when
  the system turns animations off (`ValueAnimator.areAnimatorsEnabled`) and follows the user's
  animation-speed setting through `OrbitMotion.durationMillis`.

### Verified on the device (Galaxy S22, release build)
- **Calm dial, "Son açılan" mode.** Opening A101 (already in slot 3) and returning left the ring
  identical (NexaTunnel, Firsty, A101, Obtainium, Claude, NetMod, Kamera, Airvoy); opening Adobe
  Photoshop Mix (not on the ring) changed only slot 8, from Airvoy to Adobe Photoshop Mix.
- **Uninstall.** Removed `Temp Mail` (`vn.mail.box`) through the platform dialog: package gone from
  the device, `0` stale keys left in DataStore, panel search for "temp" now shows
  "Sonuç bulunamadı". Then opened the same action for `A101` and cancelled it with `İptal` — A101
  still installed, 0 crashes.
- **Calm dial, Hibrit mode.** Opening the A101 favourite kept every slot in place; opening Adobe
  Photoshop Mix (not on the ring) replaced only slot 8 (AnTuTu Benchmark → Adobe Photoshop Mix),
  with slots 1–7 unchanged.
- All ten settings pages open with content, 0 FATAL/ANR in logcat during the sweep.
- Pill geometry measured from the accessibility dump: 48 dp height, label centre = pill centre (0 px).
- Mid-transition frame captured with `animator_duration_scale=10` shows both pages blended, proving the
  fade-through animates (the device has animations disabled by default, so it normally snaps).
- Panel regression: 4 chips, "Sonuç bulunamadı" keeps the A-Z strip, tapping a letter clears the
  search and jumps to that section.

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
