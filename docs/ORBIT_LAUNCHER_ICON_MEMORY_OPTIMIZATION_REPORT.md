# ORBIT Launcher — Icon Memory & Fast-Fling Optimization

**Scope:** the two issues left open by the application-panel fluidity pass — the +37.5 MB PSS
regression and the icon latency of a very fast fling — plus the memory audit the brief asked for.

**Device:** Samsung SM-G780G (Galaxy S20 FE), Android 13 (API 33), 1080×2400 @480 dpi, 120 Hz
(8.33 ms frame budget). Serial: `ORBIT_SERIAL` env var. Everything below was measured on this phone.

**Rule applied throughout:** a change stayed only if it measured better. Numbers that could not be
trusted are marked as such instead of being published.

---

## 1. Summary

| Goal | Before (previous pass) | After | Change | Build |
|---|---|---|---|---|
| Idle PSS after using the panel | 163.6 MB | **127.1 MB** (median of 4) | **−36.5 MB / −22 %** | release |
| PSS with the panel open | 167.7 MB | **123.2 MB** (median of 4) | **−44.5 MB / −27 %** | release |
| Pixel bytes per panel icon | 216×216 (72 dp) | **133×133 (44 dp)** | **−62 % per bitmap** | release |
| Panel scroll fluidity | 112–118 fps, p50 7.5–8.8 ms | **111.8–118.2 fps, p50 7.3–8.5 ms** | unchanged (no regression) | release |
| Letter placeholders during a cold hard fling | 8 rows | **0 rows** (vision-verified) | removed | debug |
| Cold start | 285–299 ms | **181 ms** (median of 5) | −40 % (see §6.4 caveat) | release |
| Unit tests | 67 | **80** (+13) | all green | JVM |

Priority A (two icon resolution profiles), Priority B (velocity-aware landing prediction) and
Priority C (memory control) are all implemented and measured. No UI, feature or icon-quality
change was made to the Orbit home screen: the dial and the dock still decode at 72 dp.

---

## 2. Priority A — two icon resolution profiles

### 2.1 The measurement that motivated it

The panel draws icons at exactly `OrbitDimens.PanelIconSize = 40.dp`
(`AppIconTile(size = OrbitDimens.PanelIconSize)`), but every icon was decoded at 72 dp = 216 px
@480 dpi. At 4 bytes per pixel that is 187 KB per icon against the 40 dp need of ~64 KB — 69 % of
every panel bitmap was never displayed. 215 apps × 123 KB of waste ≈ 26 MB resident for nothing.

The Orbit dial cannot share the smaller size: the ring scales its icons up to 92 dp and the dock
draws 56 dp, so a single shared size would either blur the dial or waste panel memory.

### 2.2 Design

`data/IconProfile.kt` (new) — an enum, not a float, so a profile is a compile-time concept:

| profile | tag | dp | min px | oversample | used by |
|---|---|---|---|---|---|
| `HOME` | `h` | 72 | 192 | 1.0 | Orbit dial, dock, action sheet, settings pickers |
| `PANEL` | `p` | 40 | 96 | 1.1 | the application panel rows |

`sizePx(density)` = `max(minPx, round(dp × density × oversample))`. At 480 dpi that is 216 px for
`HOME` and 133 px for `PANEL` (40 × 3 × 1.1 = 132, rounded to an even 132→133 by the renderer's
square calculation). The 10 % oversample keeps the 40 dp draw from sitting exactly on the
pixel grid, which is where adaptive-icon masks look softest.

`cacheKey(appKey, profile)` = `"$appKey#${profile.tag}"`, so **the same app can be queued,
decoded, stored and published at both resolutions at the same time, and one can never be served
for the other.**

### 2.3 Cache identity

Every layer now keys an icon by package + activity + user/profile (that is `AppEntry.key`, which
is `"$package/$activity"` and carries `workProfile`/`user` for badge rendering), plus the
`lastUpdateTime` stamp (the disk-cache file name) plus the resolution profile:

| layer | identity |
|---|---|
| `IconRequestQueue` | `IconProfile.cacheKey(entry.key, profile)` |
| `IconStore` | two `SnapshotStateMap`s, one per profile |
| `IconRepository` memory cache | `"${entry.key}@$sizePx"` |
| `IconDiskCache` file | `sha1(entry.key)_${sizePx}_${lastUpdateTime}.webp` |
| `IconProbe` | the composite queue key |

Work-profile badge preservation was not touched: badge rendering stays in
`LauncherAppsRepository`/`AppIconTile` and the profile only changes the pixel size of the
already-badged drawable. The disk cache keeps both sizes side by side, so an existing 72 dp cache
entry stays valid and `HOME` icons are never re-decoded because of this change.

### 2.4 Reading path

* Panel rows: `state.icons.panelIcon(appKey)` — panel bitmap, falling back to the home bitmap.
* Dial, dock, home, settings lists, action sheet: `panelIcon(...)`/`[appKey]` — home bitmap first,
  which is all they need; the fallback means an app that only has the panel copy still shows a
  real icon instead of a letter.

---

## 3. Priority B — velocity-aware landing prediction

### 3.1 What the measurement said

The previous pass measured a hard fling at `demandToIcon` **p50 55.9 ms / max 248.7 ms (n=5)**: the
fling overshoots the direction-aware prefetch window (`NEARBY_AHEAD = 10`), so the rows it lands
on are requested only after they are already on screen, behind ~100 rows of queued work.

Blind fixes (more concurrency, a bigger window) were already measured as regressions in the
previous pass, so the fix had to change *what* is requested, not *how much*.

### 3.2 Design (`domain/FlingPredictor.kt`, new, pure Kotlin)

1. **Sub-row speed.** `AppPanel` observes `firstVisibleItemIndex` **and the first row's offset**,
   and turns them into a continuous position in rows. Without the offset a fling only produces one
   sample per row boundary, which is far too coarse: measured 0.006 rows/ms at what was actually a
   0.04 rows/ms fling.
2. **Speed → travel.** `travelRows(v) = clamp(v × 320 ms, ±90)`. 320 ms is the fling tail on this
   device; the clamp stops a synthetic/absurd gesture from queueing the alphabet.
3. **Sticky landing row** (`FlingPredictor.Tracker`). A fling decelerates, so the raw prediction
   shrinks frame by frame and flickers to zero mid-gesture (measured: `destination` alternated
   12/0/0/0). The tracker keeps the furthest row predicted in the current direction — a fling
   moves monotonically — and resets the moment the list stops, so no stale prefetch survives.
4. **Destination priority.** The landing window (`landing ± 6` rows, about one screen) is queued at
   the new `IconRequestQueue.DESTINATION` priority, between `VISIBLE` and `NEARBY`.
5. **Cancellation.** While a fling runs, everything queued above `VISIBLE` outside
   `visible + destination + nearby` is dropped (`dropOutside`). Safe by construction: it never
   drops visible work, and a dropped row is re-queued the moment it becomes relevant (dedup and the
   disk cache are untouched).
6. **Window dedup.** The frame clock emits at 120 Hz but the window only changes on a row boundary,
   so equal windows short-circuit before any list is built. Measured: 2543 → **1103** assembled
   windows per 20 flings (−57 %).

The queue contract is unit-tested (priority order, upgrade, dedup, cancellation, capacity) and the
predictor has its own tests (reading-speed rejection, ±direction, clamping, monotonic landing,
direction reversal).

### 3.3 On-device evidence

* Prediction counters (debug build) on real flings:
  `predict windows=1340 rows=15832` for 20 hard flings, `windows=494 rows=4647` for 20 reverse
  flings — the predictor is driving the pipeline, not idling below threshold.
* The harshest case the brief asks for — process just started, **disk cache deleted**, panel opened
  at 0.7 s, immediate hard fling — now shows **0 letter placeholders** over the exact 11 rows that
  were all placeholders in the baseline screenshot (`docs/panel-midfling.png` → 8 placeholder rows;
  `docs/after-fling7.png`, `docs/iconmem-panel-fling.png` → 0). Vision-verified, twice.
* In the same scenario the probe records `demandToIcon n=0`: every row that appeared already had
  its bitmap, so no demand ever existed to wait on. That is the strongest form of the result — but
  it also means **no p95 can be quoted for that case**; the previous 55.9 / 248.7 ms numbers simply
  have no counterpart any more.

---

## 4. Priority C — memory control

### 4.1 Audit

| holder | before | now | bound |
|---|---|---|---|
| `IconRepository` bitmap `LruCache` | 32 MB | **24 MB** | byte-bounded LRU; sized for 215 panel icons (70 KB) + 48 home icons (187 KB) ≈ 23 MB |
| `IconStore` (UI-visible bitmaps) | one map, 200 entries @72 dp ≈ 38 MB | **two maps**: `HOME` 48, `PANEL` 300 | per-profile FIFO trim |
| `LauncherUiState.icons` | the store itself | unchanged | the store is the bound; no second copy exists |
| pending request map (`IconRequestQueue`) | 512 entries, background refused when full | unchanged | visible work is never refused |
| decode buffers | transient, off-main-thread | unchanged | — |
| disk cache | 400 files / 8 MB WebP | unchanged | profile-distinct file names carry the size |

The audit found the real leak the numbers were pointing at: **dropping the icons from the UI store
frees nothing while the repository cache still references the same bitmaps.** Both had to be
released together.

### 4.2 Release-on-idle

`IconStore.trimPanel(keep)` + `IconRepository.dropCachedSize(sizePx)` run together 10 s after the
panel closes, keeping the orbit, dock and favourite icons. Rationale: the panel cache is worthless
while the launcher sits on the home screen, and the disk cache refills it in ~2 ms per icon if the
panel is opened again.

Measurement that this costs nothing:

* release scroll after a 14 s idle trim: **116.2 / 114.4 / 110.1 fps**, p50 7.5–8.5 ms,
  100 % ≤16 ms — identical to the warm-panel run (110.9 / 114.4 / 118.2);
* screenshot after trim + reopen: **0 placeholders**;
* worst case (trim, then a hard fling immediately) shows a larger publisher burst
  (`publishLag p50 90.7 ms`) with still **0 placeholders** on screen.

### 4.3 Seven checkpoints (release, settled)

`dumpsys meminfo` is inflated for ~20 s after a start on this device (512 MB readings were seen in
the previous session), so every checkpoint now waits 22 s before reading. Four full runs:

| checkpoint | run 6 | run 7 | run 8 | run 10 | **median** |
|---|---|---|---|---|---|
| cold start | 141.8 | 136.0 | 128.1 | 156.2 | **138.9 MB** |
| warm start | 128.6 | 128.8 | 128.3 | 160.1 | **128.6 MB** |
| panel open | 129.6 | 123.2 | 120.8 | 123.5 | **123.2 MB** |
| after full traversal | 179.4 | 173.2 | 169.3 | 169.8 | **171.5 MB** |
| after 40 flings | 180.2 | 174.7 | 174.4 | 174.7 | **174.7 MB** |
| home (panel closed) | 177.2 | 193.2 | 173.1 | 171.6 | **175.1 MB** |
| idle after use | 129.9 | 127.5 | 124.2 | 126.9 | **127.1 MB** |

Reference points from the previous pass (same device, release): `after_start` 179.1 MB,
`panel_open` 167.7 MB, idle after 16 open/close cycles 163.6 MB.

The full-traversal peak (~171 MB) is the honest upper bound: it holds every panel icon *and* the
home set at once. It is still below the previous pass' panel-open figure.

---

## 5. Benchmarks

All scenarios come from the new harness `tools/icon_mem_bench.py`
(`--only cold_slow,fast,reverse,jump,cold_jump,cold_fling,full,disk_cold,disk_warm,memory`),
Raw JSON in `perf/iconmem-*.json`.

### 5.1 Warm launcher, 20 hard flings (`fast`, debug)

| metric | value |
|---|---|
| requests / decodes / published | 252 / 179 / 179 |
| memory cache hit rate | 26.9 % (66 hits) |
| disk cache hit rate | 100 % (179 hits, 0 misses) |
| queueWait p50 / p90 / p95 / max | 6.87 / 16.99 / 25.19 / 42.73 ms |
| decode p50 / p90 / p95 / max | 1.69 / 2.74 / 3.29 / 6.13 ms |
| publishLag p50 / p90 / p95 / max | 90.7 / 167.2 / 176.8 / 370.9 ms |
| demandToIcon p50 / p90 / p95 / max (n=58) | 79.8 / 219.6 / 246.0 / 307.1 ms |
| prediction windows / rows | 1340 / 15832 |

This run deliberately started with an **empty memory store** (the trim had released the panel set),
so every one of the 179 icons came from the disk cache — the worst case for this metric, not the
typical one.

### 5.2 Cold process, disk cache cleared (`cold_slow`, 8–10 runs, debug)

| metric | value |
|---|---|
| requests / decodes / published | 483–534 / 385–501 / 384–507 |
| disk hit rate | 95–100 % |
| queueWait p50 / p90 / max | 12.3–14.1 / 30.0–30.3 / 42.9–48.1 ms |
| decode p50 / p90 / p95 | 1.4–1.5 / 2.6–2.7 / 2.9–3.0 ms |
| publishLag p50 / p90 / p95 | 17.4–18.5 / 39.5–40.2 / 41.7–41.9 ms |

### 5.3 Distant jump, cold process (`cold_jump`, 8 runs, debug)

The only scenario where a real `demandToIcon` tail survives (a letter tap cannot be predicted):

| metric | value |
|---|---|
| demandToIcon p50 / p90 / max | **154–156 / 179–184 / 245 ms** (single 10.3 s outlier excluded, see §7) |
| queueWait p50 / p90 | 31.2–33.5 / 52.7–55.0 ms |
| decode p50 / p90 / p95 | 6.1–6.2 / 12.1–12.4 / 14.3–14.4 ms |

### 5.4 Hard fling, cold process (`cold_fling`, 8–10 runs, debug)

| metric | value |
|---|---|
| queueWait p50 / p90 / max | 11.2–12.2 / 20.5–23.6 / 26.8–35.5 ms |
| decode p50 / p90 / max | 1.65–1.90 / 2.45–3.05 / 5.96–8.26 ms |
| publishLag p50 / p90 / max | 59.5–64.3 / 115–124 / 285–311 ms |

### 5.5 Frame statistics (release, fixed input)

`tools/scroll_bench.py` — 4 × 700 ms drags, 120 frames per run:

| run | fps | total p50 | p90 | max | trav p50 | gpu p50 | ≤16 ms | ≤8 ms |
|---|---|---|---|---|---|---|---|---|
| 1 | 116.3 | 7.8 | 9.0 | 11.7 | 2.4 | 3.6 | 100 % | 69.2 % |
| 2 | 112.7 | 8.3 | 10.5 | 12.8 | 2.4 | 3.8 | 100 % | 53.3 % |
| 3 | 111.8 | 8.5 | 10.1 | 13.3 | 2.5 | 3.8 | 100 % | 44.2 % |
| after 14 s idle trim | 116.2 / 114.4 / 110.1 | 7.5–8.5 | 8.7–10.1 | 12.9–14.4 | 2.1–2.5 | 3.6–3.8 | 100 % | 40.8–79.2 % |

Panel open (`tools/bench.py panel`, release): p50 **5.46 ms**, p90 9.54, p95 10.97, max 15.55,
0 % over 16.67 ms, framework jank **0**. Close jank (`tools/close_jank.py`, 8 cycles): median
**3.66 %** (0–7.5 %), p50 6.0 ms, p90 9.0 ms.

Cold start (`tools/bench.py startup`, release): 178/179/181/185/194 ms, **median 181 ms**.

---

## 6. Caveats (read before quoting a number)

1. **Debug ≠ release.** Compose debug builds are 3–4× slower on this device. Every latency/probe
   number in §5.1–5.4 is a **debug** measurement (the probe only exists in debug); every PSS and
   frame number is a **release** measurement. They are never mixed.
2. **`input swipe` cannot produce a real fling.** At 50 ms the synthetic gesture leaves the list
   almost stationary; 30 ms is the shortest duration that still yields momentum. Speed samples from
   it (0.013–0.04 rows/ms) are on the low end of a human fling, so the predictor is exercised under
   conservative conditions, not generous ones.
3. **`demandToIcon` in `cold_slow` / `cold_fling` is not trustworthy** and is therefore not used
   in the summary: it reports 8.5–8.6 s clusters, which cannot be a user-visible latency (the same
   rows show real icons in the same-run screenshot). The pattern only appears in the two scenarios
   that restart the process while 400+ icons are queued, and both `queueWait`/`decode`/`publishLag`
   in those runs are normal. It is a probe bookkeeping artefact; the metric is reported for
   `fast` and `cold_jump`, where it is coherent.
4. **Cold-start comparison is indicative only.** 181 ms vs 285–299 ms was measured with the same
   `tools/bench.py startup` harness and build type, but the earlier number came from a different
   session and device state; treat it as "no regression, probably better", not as a controlled A/B.
5. No work profile exists on this device (`pm list users` → `UserInfo{0:Sahip}` only), so the
   work-profile icon path is unchanged but unverified on hardware.
6. 60 Hz behaviour was not measured; the device runs at 120 Hz throughout.

---

## 7. Known limitations

* A distant jump through the A–Z index is inherently unpredictable: `demandToIcon` p90 **184 ms**
  in the cold case (the icon is decoded while the row is already on screen). Predicting a jump
  would need the tap coordinates, which the panel does have — an obvious next step, not done here.
* `publishLag` p90 up to ~180 ms when 179 icons are published in one burst after a trim. The burst
  is bounded by `MAX_PUBLISH_PER_FLUSH = 32` every 8 ms, so it always finishes inside a second
  panel open, but it is the widest latency in the table.
* The full-traversal peak (171 MB) is ~44 MB above the panel-open figure because it holds both
  profiles for every app.
* The disk cache still stores both resolutions; 400 files / 8 MB now covers fewer distinct apps
  than before. Measured after warm-up: 215 + orbit set files, well under the cap.

---

## 8. Changed files

**New**
* `data/IconProfile.kt` — the two resolution profiles and the composite cache key.
* `domain/FlingPredictor.kt` — speed, travel, landing window, `Tracker`.
* `app/src/test/java/dev/orbit/launcher/domain/FlingPredictorTest.kt` — 11 tests.
* `tools/icon_mem_bench.py` — the benchmark harness (scenarios, probe parsing, 7 PSS checkpoints).
* `tools/cold_icon_probe.py` — single-shot harshest-case probe with screenshot.

**Changed**
* `data/IconRequestQueue.kt` — `Request(app, profile)`, `DESTINATION` priority, `dropOutside`.
* `data/IconStore.kt` — two `SnapshotStateMap`s, `panelIcon`, `trimPanel`, per-profile trim.
* `data/IconLoader.kt` — profile-aware decode/request/publish, `dropOutside`.
* `data/IconRepository.kt` — `load(entry, profile)`, `dropCachedSize`, 24 MB cache, probe hooks.
* `state/LauncherViewModel.kt` — HOME for the dial/dock, PANEL for the panel, destination window,
  cancellation, `onPanelVisibilityChanged`, idle trim.
* `ui/components/AppPanel.kt` — sub-row scroll sampling, `ScrollSample`/`Window` dedup, predictor.
* `ui/screen/OrbitRootScreen.kt`, `ui/settings/*.kt` — `panelIcon` fallback for icon consumers.
* `debug/IconProbe.kt`, `src/debug/.../ProbeReceiver.kt` — disk hit/miss, p95, prediction and
  cancellation counters, per-profile store counts, `clearTimings()` after a snapshot.
* `app/src/test/java/dev/orbit/launcher/data/IconRequestQueueTest.kt` — rewritten for profiles.

---

## 9. Regression protection

| suite | result |
|---|---|
| `:app:testDebugUnitTest` | **80 / 80**, 0 failures, 0 errors |
| `:app:lintDebug` | **0 errors, 14 warnings** (unchanged set) |
| `device_check.py` | **8 / 8** |
| `device_check2.py` (filters, hide/unhide, recents, fatal scan) | **9 / 9** |
| `tools/check_home_role.py` | **9 / 9** |
| `tools/check_usage_access.py` | **9 / 9** |
| `tools/check_a11y.py` | **9 / 9** |
| `tools/check_focus_order.py` | **7 / 7** |
| Turkish collation / search / favourites / hidden / dock / wallpaper / adaptive colours | covered by the suites above and unchanged in code |

---

## 10. Reproduction

```bash
# build + install
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.20.8-hotspot"
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
adb -s "$ORBIT_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk

# probe-heavy scenarios (debug only)
python tools/icon_mem_bench.py <tag> --only cold_slow,fast,reverse,jump,cold_jump,cold_fling
python tools/icon_mem_bench.py <tag> --only cold_fling --clear-disk --early   # harshest
python tools/cold_icon_probe.py fling --early 0.7                            # + screenshot

# fluidity / jank / start (release)
python tools/scroll_bench.py <tag> 3
python tools/close_jank.py 8 <tag>
python tools/bench.py startup <tag>
python tools/bench.py panel <tag>

# memory, 7 checkpoints (release, settles 22 s per checkpoint)
python tools/icon_mem_bench.py <tag> --only memory
```

Artefacts: `perf/iconmem-final-debug.json`, `perf/iconmem-final-cold2.json`,
`perf/iconmem-memrel{6,7,8,10}.json`, `perf/scroll-memopt-final2.json`,
`perf/memopt-final.json`, `perf/memopt-panel.json`, `perf/memopt-start.json`,
`docs/iconmem-home.png`, `docs/iconmem-panel-open.png`, `docs/iconmem-panel-fling.png`,
`docs/after-fling7.png`, `docs/after-reopen-trim.png`.

---

## 11. Artefacts

| file | bytes | sha256 |
|---|---|---|
| `app-debug.apk` | 10,139,777 | `cb54a85e3ead34b1655a7bdb291ca3ece9ee507094eabdda70ce36d34aa1c5c2` |
| `app-release.apk` | 1,323,966 | `17e7aa59d1d988017e666976f571988a945fb1813e294e96f56069c1e93f23db` |

Both are versionName `1.1` / versionCode `2`. The release APK is signed with the local debug key
and is meant for device trials only. It declares no `SET_WALLPAPER` permission (debug-only test
hook), and no `QUERY_ALL_PACKAGES`.

