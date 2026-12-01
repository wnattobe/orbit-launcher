# ORBIT Studio

The orbital home is the product signature. The library and settings are calm tools around it.

## Visual system

- Graphite background #101116–#14151B; utility surfaces #1C1D25 and #272832.
- Warm white #F4F2F7 for primary text, #C4C2CE secondary, #AAA8B6 muted text.
- Wallpaper, preset, and custom palette identities remain live. Accents are softened for readable dark-surface controls; filled accent controls use dark ink #16131E.
- One 24-unit stroked symbol family. Real app icons retain their own colors and the existing two-resolution loading pipeline.
- Device-native sans serif, tabular time numerals, a 72sp clock that fits within the available width at large font scales, 28sp page titles, 16sp app labels, 12–14sp supporting labels.
- 8dp spacing rhythm; 20–24dp screen gutters; 22–28dp grouped surface corners. Outlines establish boundaries without colored neon frames.

## Surfaces and hierarchy

Home: small orbit wordmark and settings action, clock/date, adaptive dial, a live placement summary, optional real widgets and dock, search. The actual saved wallpaper and all stored geometry remain authoritative. A constrained height or large font scale makes the home scroll instead of crushing the orbit.

Library: a 94%-width sheet with a 480dp maximum, a clear heading and app count, 56dp search, horizontally scrollable filters, stable-key application rows, and a Turkish alphabet rail. The rail thins its printed labels in short spaces and exposes letter jumps as accessibility actions. Empty search states remain scrollable above the keyboard.

Settings: a pinned heading and back control, a live personalized summary, then grouped navigation for personalization, home-screen content, interaction, and app information. Individual destinations reuse native switches, sliders, selectable choices and grouped controls. Every original destination remains accessible.

## Motion and input

The existing continuous panel drag keeps its velocity and release behavior. Settings use a restrained fade-through; control feedback changes color or scale without shifting neighboring content. The icon cache, bounded workers, demand tracking and fling prefetch are preserved. System animation settings take priority. Touch and accessibility targets are at least 48dp for primary controls. Choices expose selected state, switch labels toggle their control, and content behind settings is removed from the accessibility tree.

## Boundaries

No wallpaper replacement, preference reset, network service, icon-pipeline rewrite, or mock data in the real launcher. Screenshots and runtime checks use the physical Galaxy S22, serial R5CT90ERNCD. The existing design kit is product history; the implementation in ui/theme and shared Compose components is the current design source.
