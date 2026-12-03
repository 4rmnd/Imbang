# Reels/Shorts Blocker — Design Doc

Status: approved by Arm & Doni on 2026-12-03 (approach + scope); handed to
builder check before implementation plan.

## Intent & why

Arm and Doni want to cut down their own consumption of short-form video
feeds ("brainrot") — Instagram Reels, TikTok's For You feed, and YouTube
Shorts. They found an existing commercial app, BrainPal, that does this
well on Android (Accessibility-Service-based detection, daily limits,
gamified unlock, streak stats, a "Wrapped"-style recap), and want to build
an open-source equivalent: start by using it themselves, then publish the
repo on GitHub for anyone to install and, if it goes well, for others to
contribute to.

This is inspired by BrainPal's *concept and feature set*, not a copy of its
code or assets — see Constraints.

## Goals (v1)

- Detect, on-device, when the user is viewing the short-form feed inside
  Instagram (Reels), TikTok (For You), or YouTube (Shorts).
- Enforce a configurable daily limit on how many reels/shorts the user may
  watch before the feed is locked with a full-screen overlay. This counts
  individual reels/shorts watched (matching BrainPal's own counters, e.g.
  "X reel bloqueado"), not time spent in the feed — a swipe-to-next-item
  is a discrete, countable event the detection logic must recognize, in
  addition to recognizing the screen itself.
- Offer multiple unlock mechanisms once the daily limit is hit, all
  present from v1:
  - walk a configurable number of steps (pedometer)
  - tap a paired NFC card/tag
  - forced scroll-to-unlock (scroll N times through a friction screen)
  - timed cooldown (wait out a pause before the feed reopens)
- Track daily usage and a day-streak of staying under the limit.
- Produce a periodic ("Wrapped"-style) personal recap of usage the user can
  view and optionally share as an image.
- Ship as free, open source, no account required.

## Non-goals (v1)

- Facebook and Snapchat support (BrainPal has these; out of scope for now,
  may follow once Instagram/TikTok/YouTube are solid).
- Any paid tier, subscription, or in-app purchase.
- Referral / "invite a friend" growth mechanics.
- iOS support (see Constraints — not feasible for feature parity).

## Anti-goals

Would count as failure even if "technically working":

- Detection logic copied or derived from decompiling/disassembling
  BrainPal's own code or assets, rather than built independently against
  Instagram/TikTok/YouTube's own UI. (BrainPal is prior art for the
  *concept*; its implementation is not a source to copy from.)
- A design that requires root, a VPN/MITM certificate, or any other
  invasive setup a normal user shouldn't have to do.
- Detection so brittle that one Instagram/TikTok/YouTube update silently
  breaks blocking with no way to notice or recover — it should fail
  visibly (e.g. "detection may be out of date") rather than silently stop
  working.

## Constraints

- **Android only.** Real-time, per-feed detection (knowing the user is
  specifically on the Reels/Shorts/For-You tab, not just "Instagram is
  open") requires reading another app's on-screen UI tree. Android exposes
  this through `AccessibilityService`. iOS has no equivalent for
  third-party apps (Screen Time/Family Controls only gates at the whole-app
  level), so iOS cannot reach feature parity and is out of scope for v1.
- **No root.**
- **Native Kotlin + Jetpack Compose** (decided over Flutter/React Native —
  every core feature needs platform-native code regardless of framework,
  so cross-platform tooling would add a bridge layer for no benefit on an
  Android-only app).
- **Each target app needs its own, independently maintained detection
  logic.** Instagram, TikTok, and YouTube each have different internal UI
  structure (resource IDs / view hierarchies), and that structure can
  change when those apps update. This is an ongoing maintenance surface,
  not a one-time build.
- **IP boundary on reverse engineering:** any reverse-engineering effort
  (e.g. using the REA tool Arm linked) is aimed at understanding
  Instagram/TikTok/YouTube's *own* UI structure well enough to detect their
  Reels/Shorts/For-You screens — a standard interoperability technique
  that existing accessibility-based blockers all rely on. It is not aimed
  at BrainPal, and must not reproduce BrainPal's protected code or assets.

## Approaches considered

1. **Accessibility Service + UI-tree matching (chosen).** Request
   `AccessibilityService` access; walk the `AccessibilityNodeInfo` tree of
   the foreground app in real time to identify when the user has entered
   the Reels/Shorts/For-You screen; draw a `SYSTEM_ALERT_WINDOW` overlay to
   lock the feed once the daily limit is hit. This is the only one of the
   three that can see *which screen inside the app* the user is on, which
   every target feature (per-reel counting, mid-scroll locking) depends on.
   Trade-off: fragile to upstream UI changes, needs per-app maintenance.

2. **Network-level (VPN service) blocking.** Rejected — traffic is HTTPS;
   telling a "load a reel" request apart from any other request in the
   same app isn't possible without a MITM certificate, which is invasive
   and likely to get the app flagged as unsafe.

3. **Whole-app blocking only** (Screen-Time-style, no feed awareness).
   Rejected — can't deliver per-reel limits or scroll/step-based unlock,
   which are the features that make this product distinct from a generic
   app-time-limiter.

## Decided "how" (Arm & Doni's calls, recorded here)

- Platform: Android only, v1.
- Language/framework: Kotlin, Jetpack Compose.
- Detection: `AccessibilityService`.
- Blocking UI: full-screen overlay via `SYSTEM_ALERT_WINDOW`.
- Local storage: to be Room (SQLite) — standard choice for this kind of
  local usage/streak data; flagged below for the builder to confirm scope.
- Step-counting unlock: Android `Sensor.TYPE_STEP_COUNTER` /
  `TYPE_STEP_DETECTOR`.
- NFC unlock: `NfcAdapter` (tag read, not HCE).
- Target apps, in order: Instagram Reels, TikTok, YouTube Shorts.
- Distribution: GitHub (source + Releases APK), not Play Store, v1.
- **OEM battery-killing of the AccessibilityService is in scope for v1**,
  not just upstream UI changes: this is the most common real-world failure
  mode for long-running accessibility services (Samsung/Xiaomi/etc.
  battery managers kill them), and the anti-goal of "fail visibly, not
  silently" only holds if this is handled. v1 needs a persistent
  foreground-service notification and a user-facing flow to request
  battery-optimization exemption / re-enable accessibility when it's been
  revoked.

## What's left to the builder

- **Open question for Arm & Doni (not yet answered): is the daily limit
  one shared count across Instagram+TikTok+YouTube combined, or a
  separate limit per app?** This decides the Room schema (one counter vs.
  three), the settings UI, and whether watching TikToks counts against the
  Instagram budget. BrainPal's own strings suggest a single combined
  config ("Pilih aplikasi" / choose-apps screen feeding one shared limit),
  but this hasn't been confirmed with Arm & Doni and must be before the
  data model is built.
- **Riskiest unvalidated assumption:** the exact view-hierarchy signatures
  (resource IDs, content descriptions, or structural patterns) that mark
  "user is on the Reels/For-You/Shorts screen" in the *current* published
  builds of Instagram, TikTok, and YouTube. This can only be confirmed by
  empirical testing against real devices/app builds, not from this doc.
  This is exactly the kind of assumption `validate-before-build` exists to
  de-risk with a small spike before full build, and should be done per
  target app before committing to the detection architecture for that app.
- Whether a device lacking a hardware step-counter sensor should fall back
  to another unlock method or be excluded from that option.
- NFC card pairing flow (how a user registers which physical tag/card
  unlocks their install).
- Exact content and share format for the periodic recap (e.g. which stats,
  what time period, image vs. deep link when shared).
- Whether unlock methods are all offered every time a limit is hit (user
  picks in the moment) or the user pre-selects a default method in
  settings — not yet decided.
- Minimum supported Android version / API level.
- Repo name and Android package ID (cannot reuse BrainPal's
  `com.brainrot.android` — that identifier belongs to BrainPal).
- Project license for the GitHub release.
