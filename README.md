# 🪐 ORBIT Launcher — the Android home screen that orbits around your apps

**A real, hand-built Android launcher (HOME app) in Kotlin + Jetpack Compose + Material 3.**
One screen, two states: a calm **Orbit** dial of your apps in the middle, and a Niagara-style
**app panel** that slides in from the right edge.

`dev.orbit.launcher` · version **1.2.1** (`versionCode 4`) · minSdk **26** · target/compileSdk **35**
· single activity · **no network access** · ~1.3 MB release APK

---

## ✨ What it is

ORBIT replaces the phone's home screen with a circular arrangement of the apps you actually use,
plus a gesture-driven, alphabetical app library. Icons are the real system icons, decoding is
cached, and nothing is mocked: no fake weather, no placeholder app lists, no bundled stock images.

Everything is one continuous interaction — you drag the panel open from the right edge and the
Orbit dial slides and scales away behind it. A single `openProgress` value (0f…1f) drives panel
position, dial offset, scale, dimming and text fade, so the two states can never disagree.

## 🎛️ Feature highlights

| Area | What you get |
| --- | --- |
| 🪐 Orbit dial | 5–10 app slots (default 8), chord-based non-overlapping placement, adaptive diameter / icon size / centre / ring thickness / gap, 4 presets (**Compact, Balanced, Wide, Minimal**) plus fine tuning, live preview, no overflow at extreme values |
| 🧠 Smart membership | Hybrid / Favourites-only / Most-used / Recent modes, 7–30 day window, deterministic weighted ranking. The rule only decides **membership**: slots stay put, only the app that dropped out is replaced, and in Hybrid the most recently opened app always owns a slot |
| 📚 App panel | Niagara-style sheet with a search field (searches *all* apps, independent of the filter), filters **All / Favourites / Frequent / Recent / Hidden**, letter headers, Turkish A–Z rail, long-press action sheet, per-row 56 dp / 40 dp icon geometry |
| 🕰 Clock & date | Real device clock refreshed on the minute boundary (no idle wake-ups), long Turkish date (`tr-TR`), tabular numerals |
| 🧩 Real widgets | Actual `AppWidgetHost` — provider list, add, configure, delete, restore after reboot. System owns the bind confirmation |
| 🚀 Dock | 3–5 slots, long-press drag to reorder, icon size, optional labels, persisted |
| 🎨 Theme | Palette derived from the live wallpaper (`WallpaperColors`) + 7 manual modes (Purple, Electric blue, Cyan, Turquoise, Pink, Neutral grey, Custom) |
| 🖼 Wallpaper | Your real wallpaper shows through via `FLAG_SHOW_WALLPAPER` + transparent window; ORBIT never copies or replaces it, and falls back to its own gradient when there is no wallpaper |
| 🎬 Motion | Speed (slow / normal / fast), motion style (fluid / natural spring), effect toggles (ring glow, icon entrance, ambient pulse, press feedback), honours the system "remove animations" setting |
| ♿ Accessibility | `contentDescription` on every actionable node, ≥ 48 dp touch targets, no fixed pixels (tokens + `BoxWithConstraints`), system font scaling, scrollable compact layouts |
| 🏠 HOME role | Asks for `RoleManager.ROLE_HOME` through Android's own dialog, never forces it; a card on the home screen disappears once ORBIT is the default |

## 🔒 Permissions (deliberately minimal)

| Permission | Why |
| --- | --- |
| *(none for app list)* | Discovery uses `LauncherApps`; **`QUERY_ALL_PACKAGES` is not declared** — only a narrow `<queries>` intent for launcher activities |
| `PACKAGE_USAGE_STATS` | Optional usage ranking. Declared so the grant can stick; without it ORBIT ranks by its own launch history |
| `REQUEST_DELETE_PACKAGES` | So the long-press "Uninstall" row can open **Android's own** confirmation dialog. ORBIT never deletes anything silently |

Debug-only probe classes and `SET_WALLPAPER` are stripped from the release manifest and dex
(verified on the merged manifest and the built APK).

## 🏗 Architecture

```
app/src/main/java/dev/orbit/launcher/
  MainActivity.kt            single activity, edge-to-edge, ViewModel + theme
  data/                      LauncherApps discovery, icon pipeline (queue → loader → disk cache),
                             settings + DataStore, usage stats, wallpaper palette
  domain/                    pure Kotlin: layout geometry, ranker, fling prediction,
                             Turkish collation, palette generation
  state/                     UI state + ViewModel (load, filter, launch, favourites, dock, widgets, role)
  ui/theme/                  design tokens, palette model, M3 scheme
  ui/components/             Orbit dial, icons, dock, clock, panel, A–Z rail, action sheet, widgets
  ui/screen/                 home screen, single `openProgress` panel state, gesture/back root
  ui/settings/               grouped settings hub and its section screens
  widget/                    AppWidgetHost wrapper (allocate / bind / delete / restore)
  debug/                     counters for probes (debug builds only)
```

Performance choices that matter:

- **One ambient clock** instead of endless per-item animations — 8 fps, `delay`-based, values read
  only inside `graphicsLayer` / `drawWithCache`, so composition is never triggered.
- **Two icon resolution profiles** (dial/dock 72 dp, panel 44 dp) with a WebP disk cache keyed by
  package + size + `lastUpdateTime`.
- **Demand-driven icon queue** (visible → landing → neighbour → background) plus a fling predictor
  that prefetches the landing region and cancels speculative requests.
- Panel icon set released 10 s after the panel closes; R8 + resource shrinking for release.

Measured on a Galaxy S20 FE (API 33, 120 Hz): cold start **~181 ms**, panel scroll
**111–118 fps** (p50 7.3–8.5 ms), idle **~8 fps / ~6 % CPU** (0.4 % with ambient effects off),
release APK **1.31 MB**, settled PSS **~127 MB**. Details in `docs/`.

## 🛠 Build & run

```bash
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.20.8-hotspot"   # JDK 17
./gradlew :app:assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # 106 unit tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Requirements: JDK 17 + Android SDK (build-tools 35, platform android-35). No other services,
keys or network calls. A locally signed release build is produced with the debug keystore purely
so it can be installed for performance measurement.

**Make it your home screen:** open the app and tap *Set as home screen* (top-left). On Android 10+
this opens the `RoleManager.ROLE_HOME` request dialog; on Android 8–9 it opens
*Settings → Default apps → Home*.

## 🧪 Tests

- **106/106 unit tests** across 11 classes (`:app:testDebugUnitTest`) — Turkish collation and
  folding, orbit geometry limits, ranker modes, icon queue priorities, fling prediction, palette
  contrast, prefs codec, wallpaper appearance, and the v1.2 repair regressions.
- **Device scripts** in `tools/` (Python + adb): home role, usage-access on/off, frame timings,
  accessibility tree, focus order, icon pipeline counters, fling/scroll benchmarks, memory.
- Full report history, including what was **not** verified, lives in `docs/`.

## 📁 Documentation

Everything in [`docs/`](docs/) — feature catalogue, design system, changelog, review notes and the
engineering reports:

| Document | Content |
| --- | --- |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Feature catalogue: what exists, what does not, measured numbers, known limits |
| [`docs/DESIGN.md`](docs/DESIGN.md) | Design system: colour, type, surfaces, motion, input rules |
| [`docs/PRODUCT.md`](docs/PRODUCT.md) | Product brief: users, positioning, constraints, principles |
| [`docs/CHANGELOG.md`](docs/CHANGELOG.md) | Release-by-release change list |
| [`docs/ORBIT_PERSONAL_USE_FINAL_AUDIT.md`](docs/ORBIT_PERSONAL_USE_FINAL_AUDIT.md) | 1.2.1 audit: verified claims, the three bugs found and fixed, measurements |
| [`docs/ORBIT_PERSONAL_USE_REPAIR_REPORT.md`](docs/ORBIT_PERSONAL_USE_REPAIR_REPORT.md) | v1.2 repair cycle: bugs, security, battery, device tests |
| [`docs/ORBIT_LAUNCHER_V1_1_DELIVERY_REPORT.md`](docs/ORBIT_LAUNCHER_V1_1_DELIVERY_REPORT.md) | v1.1 delivery report |
| [`docs/ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md`](docs/ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md) | Performance pass: launch, panel, idle, memory |
| [`docs/ORBIT_LAUNCHER_APP_PANEL_FLUIDITY_REPORT.md`](docs/ORBIT_LAUNCHER_APP_PANEL_FLUIDITY_REPORT.md) | Panel fluidity: the icon pipeline rewrite |
| [`docs/ORBIT_LAUNCHER_ICON_MEMORY_OPTIMIZATION_REPORT.md`](docs/ORBIT_LAUNCHER_ICON_MEMORY_OPTIMIZATION_REPORT.md) | Icon memory + hard-fling pass |
| [`docs/ORBIT_LAUNCHER_WALLPAPER_HOME_FIX_REPORT.md`](docs/ORBIT_LAUNCHER_WALLPAPER_HOME_FIX_REPORT.md) | Wallpaper + default-home fix |
| [`docs/ORBIT_LAUNCHER_WALLPAPER_CLARITY_REPORT.md`](docs/ORBIT_LAUNCHER_WALLPAPER_CLARITY_REPORT.md) | Wallpaper clarity / legibility matrix |
| [`docs/ORBIT_SORUNLAR_VE_COZUMLER.md`](docs/ORBIT_SORUNLAR_VE_COZUMLER.md) | Problems and solutions log (Turkish) |
| [`docs/review/`](docs/review/) | Independent code-review notes and answers (Turkish) |

> Screenshots that older reports reference were removed during the documentation cleanup; the
> reports keep their measurements and conclusions. New captures are written to
> `docs/review/redesign/` (git-ignored) by the scripts in `tools/`.

## 🚧 Known gaps (honest list)

- No folders, icon packs or wallpaper picker (wallpaper is read only, as a palette source).
- No weather — there is no data source, and inventing one was not an option.
- Widgets cannot be resized and are shown full width.
- Work-profile code paths exist but no work profile was available to test them.
- TalkBack: focus order and labels were verified from the semantics tree; pronunciation was not
  recorded and re-listened to.
- No baseline profile (would need a macrobenchmark module).

## 📄 License

Personal project, no license file yet — treat it as all rights reserved unless a licence is added.
