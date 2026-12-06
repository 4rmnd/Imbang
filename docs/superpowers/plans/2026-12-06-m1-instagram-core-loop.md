# M1: Instagram Reels Core Loop — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a working, on-device-testable Instagram-only Reels blocker:
detect the Reels tab, track a daily watch count, and lock the feed with a
scroll-to-unlock overlay once the configured daily limit is hit.

**Architecture:** An `AccessibilityService` watches Instagram
(`com.instagram.android`) only, maps each event's node tree into a small
framework-independent `NodeSnapshot`, and asks a pure `InstagramReelsDetector`
whether the snapshot is the Reels tab. A Room-backed repository records one
timestamped row per reel/short watched and answers whether today's count has
hit the user-configured limit (DataStore). When both "on Reels tab" and
"limit reached" are true, a `SYSTEM_ALERT_WINDOW` overlay locks the screen;
scrolling it a configured number of times grants a small additional
allowance and dismisses it.

**Tech Stack:** Kotlin, Jetpack Compose (overlay UI), Room (watch-event log),
Jetpack DataStore Preferences (daily limit setting), Robolectric + JUnit
(local unit tests), manual on-device verification for anything that needs a
real `AccessibilityService`/overlay/Instagram install.

**Spec:**
`docs/product/PRD-reels-blocker-v1.md` (FR-1, FR-4, FR-5, FR-6, FR-7, FR-8,
FR-9, FR-10, FR-23 — Instagram-only slice of these; FR-2/3 TikTok/YouTube,
FR-11–22 other unlock methods/modes/streak/OEM-handling are **out of scope
for this plan**, scheduled as M2–M6 in the PRD's Timeline, each to get its
own plan once this one is built and validated on a real device).
Also: `docs/superpowers/specs/2026-12-03-reels-blocker-design.md`,
`spike-accessibility-dump/FINDINGS.md` (Instagram signature: resource IDs
`clips_viewer_view_pager`, `clips_expanded_touch_view`).

## Global Constraints

- Android only, no root (PRD Constraints).
- Kotlin + Jetpack Compose (PRD/design doc decision).
- `minSdk = 26`, matching the already-built spike project (author's call —
  not pinned elsewhere; carry forward unless Arm overrides).
- Application ID `com.armdoni.reelsblocker` (author's call — PRD Open
  Questions leaves the final package ID undecided; this is provisional and
  must not collide with BrainPal's `com.brainrot.android`).
- No network calls of any kind; no analytics/telemetry library of any kind
  (PRD FR-23). This task set must not add an HTTP client, analytics SDK, or
  crash-reporter dependency.
- Detection logic for Instagram must be isolated from any other app's
  detection logic (PRD Technical Considerations — "logic deteksi terpisah &
  independen per app"); do not write a "generic" detector that tries to
  also handle TikTok/YouTube shapes.
- Must not copy or derive code from a decompiled BrainPal (anti-goal, design
  doc + PRD Agent Execution Contract). All code here is written fresh
  against `FINDINGS.md`'s conclusions only.
- Unlock-mechanism semantics (not pinned elsewhere — author's call,
  documented here since the PRD/design doc left the exact granularity
  open): completing scroll-to-unlock grants **+1 additional reel allowance**
  for the rest of today, not an unlimited pass. The user must unlock again
  for each reel watched past the configured limit. This matches the
  "friction per extra reel" spirit already agreed for Mode Ketat/Biasa in
  the design doc, applied here to the one unlock method M1 ships.

## Review Focus

- A Reel embedded outside the main Reels tab (e.g. shared in a DM thread,
  or previewed inline in Explore) matches the same resource IDs and
  triggers a false-positive block outside the real Reels tab. `FINDINGS.md`
  has no spike data for this case (the spike only walked Home/Reels/
  Profile/Search/Inbox), so it cannot be pinned with a unit test the way
  the others below can — it is a manual on-device check added to Task 3's
  verification step instead, and if it misfires there, that is new
  evidence to fold back into `FINDINGS.md` and the detector, not a bug in
  this plan's tests.
- Accessibility event storms (multiple `onAccessibilityEvent` calls for the
  same screen state) cause the same reel to be counted more than once. —
  Task 3.
- The overlay stays visible after the user leaves Instagram entirely (press
  Home / switch app), because `SYSTEM_ALERT_WINDOW` floats above everything
  and isn't tied to Instagram's own lifecycle. — Task 5.
- Daily limit configured to `0` blocks from the very first reel instead of
  crashing or silently allowing unlimited reels. — Task 2.
- A reel watched at 23:59 and another at 00:01 land in different daily
  buckets (local-midnight boundary), per PRD FR-9. — Task 2.

---

## File Structure

```
app/src/main/java/com/armdoni/reelsblocker/
  detection/
    NodeSnapshot.kt                 # framework-independent tree model
    InstagramReelsDetector.kt       # pure function: NodeSnapshot -> Boolean
  accessibility/
    NodeSnapshotMapper.kt           # AccessibilityNodeInfo -> NodeSnapshot
    ReelsAccessibilityService.kt    # wires detector + repository + overlay
  data/
    ReelWatchEvent.kt               # Room entity
    ReelWatchDao.kt                 # Room DAO
    ReelsDatabase.kt                # Room database
    DailyLimitSettings.kt           # DataStore wrapper for the limit value
    DailyLimitRepository.kt         # business logic: count today, isLimitReached, recordWatch, grantUnlock
  overlay/
    BlockOverlayController.kt       # WindowManager add/remove of the overlay
    BlockOverlayContent.kt          # Compose content: message + scroll-to-unlock
app/src/main/res/xml/
  accessibility_service_config.xml  # restrict to com.instagram.android
app/src/main/AndroidManifest.xml    # modify: service + permissions
```

---

### Task 1: Instagram Reels detector (pure logic)

**Files:**
- Create: `app/src/main/java/com/armdoni/reelsblocker/detection/NodeSnapshot.kt`
- Create: `app/src/main/java/com/armdoni/reelsblocker/detection/InstagramReelsDetector.kt`
- Test: `app/src/test/java/com/armdoni/reelsblocker/detection/InstagramReelsDetectorTest.kt`

**Interfaces:**
- Produces: `data class NodeSnapshot(val className: String, val resourceId: String?, val text: String?, val contentDescription: String?, val children: List<NodeSnapshot>)`
- Produces: `object InstagramReelsDetector { fun isReelsScreen(root: NodeSnapshot): Boolean }`

- [ ] **Step 1: Write the failing tests**

```kotlin
fun leaf(resourceId: String? = null, className: String = "android.view.View") =
    NodeSnapshot(className, resourceId, null, null, emptyList())

@Test
fun `detects reels when clips_viewer_view_pager is present`() {
    val root = NodeSnapshot("android.widget.FrameLayout", null, null, null,
        listOf(leaf(resourceId = "com.instagram.android:id/clips_viewer_view_pager")))
    assertTrue(InstagramReelsDetector.isReelsScreen(root))
}

@Test
fun `detects reels when clips_expanded_touch_view is present, nested deeper`() {
    val root = NodeSnapshot("android.widget.FrameLayout", null, null, null,
        listOf(leaf(), NodeSnapshot("android.view.ViewGroup", null, null, null,
            listOf(leaf(resourceId = "com.instagram.android:id/clips_expanded_touch_view")))))
    assertTrue(InstagramReelsDetector.isReelsScreen(root))
}

@Test
fun `does not detect reels on a tree with no matching ids`() {
    val root = NodeSnapshot("android.widget.FrameLayout", null, null, null,
        listOf(leaf(resourceId = "com.instagram.android:id/row_feed_profile_header")))
    assertFalse(InstagramReelsDetector.isReelsScreen(root))
}

@Test
fun `does not detect reels on an empty tree`() {
    val root = NodeSnapshot("android.widget.FrameLayout", null, null, null, emptyList())
    assertFalse(InstagramReelsDetector.isReelsScreen(root))
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "*.InstagramReelsDetectorTest"`
Expected: FAIL (compile error — `InstagramReelsDetector`/`NodeSnapshot` don't exist yet)

- [ ] **Step 3: Implement `NodeSnapshot` and `InstagramReelsDetector.isReelsScreen`**

Walk the tree (any traversal order) checking each node's `resourceId`
against the two known IDs from `FINDINGS.md`:
`"com.instagram.android:id/clips_viewer_view_pager"` and
`"com.instagram.android:id/clips_expanded_touch_view"`. Return `true` if
either is found anywhere in the tree, `false` otherwise.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests "*.InstagramReelsDetectorTest"`
Expected: PASS (4/4)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/armdoni/reelsblocker/detection app/src/test/java/com/armdoni/reelsblocker/detection
git commit -m "feat: add Instagram Reels detector (pure logic)"
```

---

### Task 2: Daily limit data layer

**Files:**
- Create: `app/src/main/java/com/armdoni/reelsblocker/data/ReelWatchEvent.kt`
- Create: `app/src/main/java/com/armdoni/reelsblocker/data/ReelWatchDao.kt`
- Create: `app/src/main/java/com/armdoni/reelsblocker/data/ReelsDatabase.kt`
- Create: `app/src/main/java/com/armdoni/reelsblocker/data/DailyLimitSettings.kt`
- Create: `app/src/main/java/com/armdoni/reelsblocker/data/DailyLimitRepository.kt`
- Test: `app/src/test/java/com/armdoni/reelsblocker/data/DailyLimitRepositoryTest.kt` (Robolectric)

**Interfaces:**
- Consumes: nothing from Task 1.
- Produces:
  - `@Entity data class ReelWatchEvent(@PrimaryKey(autoGenerate = true) val id: Long = 0, val timestampMillis: Long, val source: String)`
  - `interface ReelWatchDao { suspend fun insert(event: ReelWatchEvent); suspend fun countBetween(startMillis: Long, endMillis: Long): Int }`
  - `class DailyLimitRepository(private val dao: ReelWatchDao, private val settings: DailyLimitSettings, private val clock: () -> Long = System::currentTimeMillis) { suspend fun recordWatch(source: String); suspend fun todayCount(): Int; suspend fun isLimitReached(): Boolean; suspend fun grantExtraAllowance(count: Int = 1) }`
  - `class DailyLimitSettings(context: Context) { suspend fun getLimit(): Int; suspend fun setLimit(limit: Int); suspend fun getExtraAllowance(): Int; suspend fun setExtraAllowance(count: Int) }`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test
fun `isLimitReached is false when today count is below limit`() = runTest {
    settings.setLimit(5)
    repeat(3) { repo.recordWatch("instagram") }
    assertFalse(repo.isLimitReached())
}

@Test
fun `isLimitReached is true once today count reaches limit`() = runTest {
    settings.setLimit(2)
    repeat(2) { repo.recordWatch("instagram") }
    assertTrue(repo.isLimitReached())
}

@Test
fun `limit of zero blocks from the first reel`() = runTest {
    settings.setLimit(0)
    assertTrue(repo.isLimitReached())
}

@Test
fun `events on different local days are counted in separate daily buckets`() = runTest {
    settings.setLimit(1)
    val day1 = localMidnightMillis(2026, 12, 6) + 23.hoursToMillis() + 59.minutesToMillis()
    val day2 = localMidnightMillis(2026, 12, 7) + 1.minutesToMillis()
    fakeClock.set(day1)
    repo.recordWatch("instagram")
    assertTrue(repo.isLimitReached())
    fakeClock.set(day2)
    assertFalse(repo.isLimitReached()) // new day, count reset
}

@Test
fun `grantExtraAllowance raises the effective limit for today only`() = runTest {
    settings.setLimit(1)
    repo.recordWatch("instagram")
    assertTrue(repo.isLimitReached())
    repo.grantExtraAllowance(1)
    assertFalse(repo.isLimitReached())
}
```

(`fakeClock`, `localMidnightMillis`, `hoursToMillis`/`minutesToMillis` are
small test-local helpers the implementer writes; `isLimitReached` computes
"start of today" from the injected `clock`, so the test controls time via
`fakeClock.set(...)` without touching real wall-clock time.)

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew testDebugUnitTest --tests "*.DailyLimitRepositoryTest"`
Expected: FAIL (classes don't exist yet)

- [ ] **Step 3: Implement the Room entity/DAO/database, `DailyLimitSettings`
  (DataStore Preferences, one `Int` key for limit, one `Int` key for
  today's extra-allowance total), and `DailyLimitRepository`**

`isLimitReached()` = `todayCount() >= (getLimit() + getExtraAllowance())`.
`todayCount()` queries `countBetween(startOfLocalDay(clock()), clock())`.
Extra allowance is a plain counter that the implementer resets whenever
`todayCount()` is computed for a new local day (store the day it was
granted for, alongside the count, so a previous day's allowance doesn't
carry over).

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew testDebugUnitTest --tests "*.DailyLimitRepositoryTest"`
Expected: PASS (5/5)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/armdoni/reelsblocker/data app/src/test/java/com/armdoni/reelsblocker/data
git commit -m "feat: add daily limit data layer (Room + DataStore)"
```

---

### Task 3: Accessibility service wiring (node mapping + debounce)

**Files:**
- Create: `app/src/main/java/com/armdoni/reelsblocker/accessibility/NodeSnapshotMapper.kt`
- Create: `app/src/main/java/com/armdoni/reelsblocker/accessibility/ReelsAccessibilityService.kt`
- Create: `app/src/main/res/xml/accessibility_service_config.xml`
- Modify: `app/src/main/AndroidManifest.xml` — register the service, request
  `BIND_ACCESSIBILITY_SERVICE`, point at the config XML (same shape as
  `spike-accessibility-dump/app/src/main/AndroidManifest.xml` — do not
  copy that file's Kotlin code, only this manifest *pattern*, per the
  Do-Not-Touch note in the PRD).
- Test: `app/src/test/java/com/armdoni/reelsblocker/accessibility/ReelsStateDebouncerTest.kt`

**Interfaces:**
- Consumes: `InstagramReelsDetector.isReelsScreen` (Task 1),
  `DailyLimitRepository` (Task 2).
- Produces:
  - `fun AccessibilityNodeInfo.toSnapshot(maxDepth: Int = 40): NodeSnapshot`
  - `class ReelsStateDebouncer(private val onScreenChanged: (isReelsScreen: Boolean) -> Unit) { fun onDetectionResult(isReelsScreen: Boolean) }` — collapses repeated identical results from rapid-fire events into a single call, so Task 5's overlay isn't added/removed/re-added on every event storm tick.
  - `class ReelsAccessibilityService : AccessibilityService()` — on each
    event for `com.instagram.android`, maps `rootInActiveWindow` to a
    `NodeSnapshot`, runs the detector, feeds the debouncer; when the
    debounced state becomes "on Reels screen", records a watch via
    `DailyLimitRepository.recordWatch("instagram")` **at most once per
    distinct Reels-viewing session** (entering the tab counts as one
    "reel", matching the per-swipe-is-one-reel intent is deferred —
    scroll-level per-item counting is **out of scope for this plan**; this
    plan counts "entered the Reels tab" as the unit, documented here since
    the PRD/design doc's "per swipe" detail was never built or tested and
    this plan does not invent new unvalidated detection logic beyond what
    `FINDINGS.md` confirms).

- [ ] **Step 1: Write the failing test** (for `ReelsStateDebouncer` only —
  the mapper and the service itself need a real `AccessibilityNodeInfo`/
  Android service lifecycle and are verified manually in Step 6, not
  unit-tested)

```kotlin
@Test
fun `collapses repeated identical results into one callback`() {
    val calls = mutableListOf<Boolean>()
    val debouncer = ReelsStateDebouncer { calls.add(it) }
    debouncer.onDetectionResult(true)
    debouncer.onDetectionResult(true)
    debouncer.onDetectionResult(true)
    assertEquals(listOf(true), calls)
}

@Test
fun `calls back again when the result changes`() {
    val calls = mutableListOf<Boolean>()
    val debouncer = ReelsStateDebouncer { calls.add(it) }
    debouncer.onDetectionResult(true)
    debouncer.onDetectionResult(false)
    debouncer.onDetectionResult(false)
    debouncer.onDetectionResult(true)
    assertEquals(listOf(true, false, true), calls)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew testDebugUnitTest --tests "*.ReelsStateDebouncerTest"`
Expected: FAIL (class doesn't exist yet)

- [ ] **Step 3: Implement `ReelsStateDebouncer`**

Keep the last emitted value; only invoke `onScreenChanged` when the new
result differs from it.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew testDebugUnitTest --tests "*.ReelsStateDebouncerTest"`
Expected: PASS (2/2)

- [ ] **Step 5: Implement `toSnapshot()`, `ReelsAccessibilityService`, and
  the config XML/manifest registration**

`toSnapshot()` recurses over `getChild(i)`, copying `className`,
`viewIdResourceName`, `text`, `contentDescription`, stopping at
`maxDepth`, and must `recycle()` each child node after use (same pattern
as the spike's dumper — do not reuse its file, re-derive it here). The
service registers interest in `TYPE_WINDOW_STATE_CHANGED` and
`TYPE_WINDOW_CONTENT_CHANGED` for `com.instagram.android` only (config XML
`android:packageNames="com.instagram.android"`), builds a snapshot per
event, and wires detector → debouncer → (Task 2 repository call on
Reels-entered) → (Task 5 overlay controller call, added in that task).

- [ ] **Step 6: Manual on-device verification**

Install on a real device with Instagram installed, enable the
accessibility service, open the Reels tab and confirm (via a temporary
`Log.d`) that exactly one state-change log line appears on entry and one
on exit, not a flood. Then, separately, open a DM thread containing a
shared Reel and an Explore grid with an inline Reel preview, and confirm
the detector does *not* fire outside the real Reels tab (Review Focus
item 1) — if it does, note exactly which resource ID matched and bring
it back to `FINDINGS.md` before continuing, since that would mean the
signature is less specific than the Dec 6 2026 spike data suggested.
Record both results in this plan's checkboxes as done/not-done; this
step has no automated pass/fail output, only a human observation.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/armdoni/reelsblocker/accessibility app/src/main/res/xml/accessibility_service_config.xml app/src/main/AndroidManifest.xml app/src/test/java/com/armdoni/reelsblocker/accessibility
git commit -m "feat: wire Accessibility Service to detector and debouncer"
```

---

### Task 4: Overlay — lock screen with scroll-to-unlock

**Files:**
- Create: `app/src/main/java/com/armdoni/reelsblocker/overlay/BlockOverlayController.kt`
- Create: `app/src/main/java/com/armdoni/reelsblocker/overlay/BlockOverlayContent.kt`
- Test: `app/src/test/java/com/armdoni/reelsblocker/overlay/ScrollUnlockCounterTest.kt`

**Interfaces:**
- Consumes: `DailyLimitRepository.grantExtraAllowance` (Task 2).
- Produces:
  - `class ScrollUnlockCounter(private val requiredScrolls: Int = 10, private val onUnlocked: () -> Unit) { fun onScroll() }`
  - `class BlockOverlayController(private val context: Context) { fun show(onUnlockConfirmed: () -> Unit); fun hide() }` — adds/removes a `WindowManager` view hosting `BlockOverlayContent`, type `TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_FOCUSABLE` off (it must capture touches — this is the lock screen), full-screen size.
  - `@Composable fun BlockOverlayContent(onScroll: () -> Unit)` — shows a
    message ("Limit reel harian tercapai") and a scrollable area whose
    scroll events call `onScroll()`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test
fun `does not unlock before reaching required scroll count`() {
    var unlocked = false
    val counter = ScrollUnlockCounter(requiredScrolls = 3) { unlocked = true }
    counter.onScroll(); counter.onScroll()
    assertFalse(unlocked)
}

@Test
fun `unlocks exactly at the required scroll count`() {
    var unlockedCount = 0
    val counter = ScrollUnlockCounter(requiredScrolls = 3) { unlockedCount++ }
    counter.onScroll(); counter.onScroll(); counter.onScroll()
    assertEquals(1, unlockedCount)
}

@Test
fun `does not fire again on further scrolls after unlocking once`() {
    var unlockedCount = 0
    val counter = ScrollUnlockCounter(requiredScrolls = 2) { unlockedCount++ }
    counter.onScroll(); counter.onScroll(); counter.onScroll(); counter.onScroll()
    assertEquals(1, unlockedCount)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew testDebugUnitTest --tests "*.ScrollUnlockCounterTest"`
Expected: FAIL (class doesn't exist yet)

- [ ] **Step 3: Implement `ScrollUnlockCounter`**

Plain incrementing counter; call `onUnlocked()` once when the count first
reaches `requiredScrolls`, never again until a new `ScrollUnlockCounter`
instance is created (one instance per overlay showing).

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew testDebugUnitTest --tests "*.ScrollUnlockCounterTest"`
Expected: PASS (3/3)

- [ ] **Step 5: Implement `BlockOverlayController` and
  `BlockOverlayContent`**

On unlock, the controller calls `DailyLimitRepository.grantExtraAllowance(1)`
then `hide()`.

- [ ] **Step 6: Manual on-device verification**

With the daily limit set to 1 and one reel already watched, open
Instagram's Reels tab on a real device and confirm the overlay appears,
blocks interaction with the feed underneath, and disappears after
scrolling the required number of times inside the overlay — and that
leaving Instagram (press Home) while the overlay is showing does not
leave the overlay stuck on top of the home screen (Review Focus item 3).

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/armdoni/reelsblocker/overlay app/src/test/java/com/armdoni/reelsblocker/overlay
git commit -m "feat: add block overlay with scroll-to-unlock"
```

---

### Task 5: End-to-end wiring and settings entry point

**Files:**
- Create: `app/src/main/java/com/armdoni/reelsblocker/MainActivity.kt`
- Modify: `app/src/main/java/com/armdoni/reelsblocker/accessibility/ReelsAccessibilityService.kt:` wire in `BlockOverlayController.show/hide` on the debounced state + `isLimitReached()` result from Task 2/3/4.

**Interfaces:**
- Consumes: everything from Tasks 1–4.
- Produces: a runnable app — no further task depends on this one.

- [ ] **Step 1: Implement `MainActivity`**

One screen: a numeric field bound to `DailyLimitSettings.setLimit`/
`getLimit`, and a button that opens `Settings.ACTION_ACCESSIBILITY_SETTINGS`
(same pattern as the spike's `MainActivity`, re-derived not copied).

- [ ] **Step 2: Wire `ReelsAccessibilityService` to call
  `BlockOverlayController.show()` when the debounced state is "on Reels
  screen" **and** `DailyLimitRepository.isLimitReached()` is true, and
  `hide()` when the debounced state leaves the Reels screen (Review Focus
  item 3 — this is what stops the overlay sticking around once the user
  leaves Instagram)**

- [ ] **Step 3: Manual full walkthrough on a real device**

Set a low limit (e.g. 2), watch that many Reels normally (no overlay
until the limit), confirm the overlay appears on the next Reels view,
confirm scroll-to-unlock grants exactly one more reel (Task 2's
`grantExtraAllowance` test already proves the data layer; this proves the
whole chain end to end), and confirm closing/reopening the app preserves
today's count (Room persistence).

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/armdoni/reelsblocker/MainActivity.kt app/src/main/java/com/armdoni/reelsblocker/accessibility/ReelsAccessibilityService.kt
git commit -m "feat: wire end-to-end Instagram Reels blocking loop (M1)"
```
