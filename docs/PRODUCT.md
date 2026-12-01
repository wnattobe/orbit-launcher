# ORBIT Launcher

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

An existing Turkish-language personal Android launcher. The requested evaluation device is the Samsung Galaxy S22 (SM-S901E). Audience beyond the existing owner is unspecified; this redesign assumes everyday phone use, quick app access, and extensive personalization.

## Product Purpose

Make the phone's home screen a calm, personal starting point while keeping installed applications immediately accessible.

## Positioning

A stable circular arrangement of favorite and intelligently selected apps, paired with a gesture-driven alphabetical app library.

## Capabilities and Constraints

Native Kotlin, Jetpack Compose, Material 3, one HOME activity, API 26 minimum and target API 35. Preserve LauncherApps discovery, real icon decoding and caching, Turkish search and alphabetical navigation, work-profile awareness, usage ranking and permissions, stable orbit membership, favorites and hiding, dock reordering, real AppWidgetHost widgets, wallpaper appearance, theme palettes, motion settings, and DataStore persistence. No new network permission or external service is needed. Never replace the user's wallpaper or reset stored preferences to stage a screenshot.

## Operating Context

Repeated short sessions, usually one-handed. The home screen should remain unobstructed; search, long-press actions, system Back, keyboard, widget binding, app information, and the Android HOME role must work as native Android flows. Connected S22 serial R5CT90ERNCD is the primary test target; another phone and an emulator are present and must not receive test commands.

## Brand Commitments

Retain the ORBIT name and orbital interaction. The user explicitly delegates creative decisions and authorizes substantial UI redesign while preserving functionality. Existing design-kit mockups establish product history, not a requirement to keep the old neon treatment.

## Evidence on Hand

Source, feature catalog, unit tests, previous performance reports, original design kit, and an installed application. Baseline screenshots live under docs/review/redesign/before. Prior S20 FE test reports are historical evidence only, not validation of this redesign.

## Product Principles

- Familiar Android behavior with a distinctive, useful orbital home.
- One clear route to every existing capability.
- The user's content and wallpaper are the visual focus.
- Feedback should explain state without slowing frequent actions.
- Report only tests actually executed on the named device.

## Accessibility & Inclusion

Minimum 48 dp primary touch targets, descriptive semantics, selectable state, legible contrast, system font scaling, scrollable compact layouts, reduced motion, safe system and IME insets. Full spoken TalkBack verification needs a human listening pass and must not be inferred from semantics inspection alone.
