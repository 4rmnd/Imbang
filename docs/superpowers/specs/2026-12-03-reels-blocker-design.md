# Reels/Shorts Blocker — Design Doc

Status: approved by Arm & Doni on 2026-12-03.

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
- Enforce a single daily limit, user-configurable (no fixed default
  baked into the design — the user picks the number), on how many
  reels/shorts may be watched before the feed is locked with a full-screen
  overlay. The limit is **one combined count shared across
  Instagram+TikTok+YouTube**, not a separate budget per app — e.g.
  watching 30 Reels and 20 Shorts against a limit of 50 locks TikTok too,
  even if the user hasn't opened it yet that day. This counts individual
  reels/shorts watched (matching BrainPal's own counters, e.g. "X reel
  bloqueado"), not time spent in the feed — a swipe-to-next-item is a
  discrete, countable event the detection logic must recognize, in
  addition to recognizing the screen itself.
- Offer multiple unlock mechanisms once the daily limit is hit. Two are
  universally available (no special hardware needed) and must work on
  every device:
  - forced scroll-to-unlock (scroll N times through a friction screen)
  - timed cooldown (wait out a pause before the feed reopens)

  Two more are offered only when the device has the matching hardware,
  auto-detected at runtime — never assumed present:
  - walk a configurable number of steps (pedometer — needs
    `TYPE_STEP_COUNTER`/`TYPE_STEP_DETECTOR`)
  - tap a paired NFC card/tag (needs NFC hardware)

  The user picks which of the available methods they want as their
  default; the app never requires a method the device can't support.
- **Two modes, user-switchable: Mode Biasa (default on first install) and
  Mode Ketat.** Both modes share one "pause blocking" action (user picks a
  duration — e.g. 3 jam or 1 hari). In Mode Biasa this runs immediately.
  In Mode Ketat, triggering it is gated behind completing one of the same
  unlock methods above (scroll-to-unlock / cooldown / steps / NFC,
  whichever the user picked as their Mode Ketat gate) — not a plain
  confirmation popup (too easy to tap through while craving) and not a
  next-day delay (blocks genuinely urgent access). This reuses the same
  mechanisms already built for daily-limit unlock, so it's no extra
  surface area, and the user controls how much friction they want by
  which method they pick.
- Track daily usage and a day-streak of staying under the limit. Store a
  **timestamp per reel/short watched**, not just a daily counter — cheap
  to store locally, and keeps the door open for richer Wrapped insights
  (time-of-day patterns, etc.) without a later data-model migration.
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
- Any data (reel counts, timestamps, unlock history, settings) leaving the
  device. `AccessibilityService` is a highly sensitive permission that can
  technically see anything on screen, not just the target apps — this is
  an open-source project that strangers will eventually install and grant
  that same permission to, so **no telemetry, no analytics, no network
  calls of any kind**; everything stays in local storage. Being open
  source is what makes this claim checkable, not just a stated policy.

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
  not a one-time build. All three apps have a distinct, selectable
  feed tab in their bottom navigation (Instagram: Reels tab; YouTube:
  Shorts tab; TikTok: Home tab, which carries the For You/Following feed)
  — so detection is architecturally the same approach (detect which
  bottom-nav tab is active) across all three; TikTok does not need a
  different, whole-app-blocking approach.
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
- Local storage: Room (SQLite) — standard choice for this kind of local
  usage/streak data. Schema needs just one shared daily-count row (not one
  per app), per the combined-limit decision above.
- Step-counting unlock: Android `Sensor.TYPE_STEP_COUNTER` /
  `TYPE_STEP_DETECTOR`, offered only if the sensor is present.
- NFC unlock: `NfcAdapter` (tag read, not HCE), offered only if the
  device has NFC hardware.
- Target apps, in order: Instagram Reels, TikTok, YouTube Shorts.
- **Build/validation order**: validate detection + one unlock mechanism
  end-to-end on Instagram first (real device, real app build) before
  expanding to TikTok and YouTube and the remaining unlock methods. The
  shipped v1 still needs every feature in Goals — this only sequences the
  *order of building and proving it works*, to avoid sinking effort into
  all three apps before the core detection assumption is confirmed at
  all. See `validate-before-build`.
- Distribution: GitHub (source + Releases APK), not Play Store, v1.
- Onboarding: a clear README covering manual permission setup (no
  in-app guided permission screens for v1 — those are worth building once
  this is a public release for strangers to install, not for v1 where
  Arm & Doni are the only install target).
- **OEM battery-killing of the AccessibilityService is in scope for v1**,
  not just upstream UI changes: this is the most common real-world failure
  mode for long-running accessibility services (Samsung/Xiaomi/etc.
  battery managers kill them), and the anti-goal of "fail visibly, not
  silently" only holds if this is handled. v1 needs a persistent
  foreground-service notification and a user-facing flow to request
  battery-optimization exemption / re-enable accessibility when it's been
  revoked.

## What's left to the builder

- **Detection signatures — validated via spike (2026-12-06), see
  `spike-accessibility-dump/FINDINGS.md`:**
  - Instagram Reels: resource IDs `clips_viewer_view_pager` and
    `clips_expanded_touch_view` — reliable, never seen outside Reels.
  - YouTube Shorts: resource ID `reel_time_bar` — reliable, never seen
    outside Shorts.
  - TikTok Home/For You: resource IDs are **not usable** (obfuscated,
    change per build/code-shrinking pass). Instead, use a **text/
    content-description chip-label match**: the combination of
    `"Mengikuti"` + `"Komunitas"` + `"Saran"` appearing together (labels
    in the top chip-row shown only on the Home tab) reliably separated
    Home from Profile/Search/Inbox across 471 captured events on the
    tested device. This is **locale-dependent** — needs a per-locale
    label set (Indonesian confirmed; other locales show different chip
    text and are unconfirmed) — and is a different *kind* of fragility
    than resource-id churn: it breaks when TikTok visibly redesigns that
    chip row (rarer, user-visible when it happens) rather than on every
    obfuscated rebuild. Tested on one device/account/session only — not
    yet confirmed across devices or TikTok versions.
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
