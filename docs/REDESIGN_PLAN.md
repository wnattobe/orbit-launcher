# ORBIT Studio redesign — November 30, 2026

## Work plan

1. Inspect project architecture, current screens, persisted settings, assets, tests, and native Android guidance.
2. Build the Studio design system and redesign home, library, settings, sheets, and state feedback.
3. Build and run unit/lint/instrumentation checks; install and exercise every route on the Galaxy S22.
4. Fix verified issues, review device screenshots and runtime evidence, and document final results.

## Architecture and preservation boundary

MainActivity owns edge-to-edge and native wallpaper flags. LauncherViewModel coordinates DataStore, LauncherApps, usage stats, palettes, icon priority queues, and widgets. Pure domain classes implement Turkish grouping, ranking, geometry, and fling prediction. OrbitRoot composes the home, library gesture, settings, actions, and snackbars. UI modernization should reuse these data paths rather than replace them. The existing icon store and four-worker, bounded prefetch pipeline are particularly important to preserve.

## Audit

- A narrow side panel spends too much of its height on wrapped filters and squeezes search.
- Repeated colored borders and multiple gradients compete with the user's wallpaper and real app icons.
- Home's oversized unlabeled center control does not explain where it leads.
- Settings have weak grouping, an oversized placement editor before navigation, and scrolling back controls.
- Search-clear and several text actions have undersized visible/control bounds.
- Choice chips lack selected semantics; switch labels are not an integrated toggle target.
- Widget permission continuation tries to recover an unbound provider from its widget id; this needs a saved provider identity.
- No Android instrumentation source set exists; add focused behavior tests and execute them on the S22.

## Direction contract

Operate mode. Orbit Studio: an editorial home composed around a real clock and a precise orbit; graphite utility surfaces; off-white text; wallpaper/preset accents confined to intentional controls. Reusable vector symbols, consistent type roles, 8 dp spacing rhythm, generous controls, restrained surface outlines. Native Material components for decisions and state. The library keeps real icons, Turkish A–Z, every filter, and predictive icon loading. Settings become grouped, scannable destinations with a live personalized preview and pinned back navigation. Existing stored settings remain authoritative.

## References reviewed

- Android Compose accessibility defaults: minimum 48 dp targets, native semantics, integrated toggle controls.
- Android Compose performance best practices: stable lazy item keys, remembered expensive computations, deferred reads, derived state.
- Material 3 accessibility foundations and project Android design skill: color roles, clear hierarchy, safe system insets, motion accessibility.

## Verification policy

All adb commands name R5CT90ERNCD explicitly. Capture real device UI and inspect it. Exercise actual controls rather than debug broadcasts for feature checks. Record build, test, logcat, layout, font scaling, keyboard, persistence, and performance evidence. Restore temporary device/test preference changes. Do not count historical tests or the connected emulator as physical S22 verification.
