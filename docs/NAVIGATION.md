# Navigation

How Chess Review moves between pages: the back stack, the transitions, the back gesture's live preview, and what keeps it
fast and steady. It is Sona's screen stack, taken over as it is, less what only Sona needs: the player and the video over
its screens. The code is in [`ui/nav/`](../app/src/main/java/com/lhacenmed/chessreview/ui/nav), and its one caller is
[`MainActivity.kt`](../app/src/main/java/com/lhacenmed/chessreview/MainActivity.kt).

## At a glance

```text
Nav (a list of openings, saved)         0 "home", 1 "settings THEME", ...
  │
  ▼
Places(nav) ─ rememberDecoratedNavEntries ─ one entry per opening, with its saved state
  │
  ├─ Stage.sync(entries)       sees the stack change in the same frame, picks the move
  ├─ BackGestureHandler        the system back: button, gesture, its progress
  │
  ▼
Backdrop (theme background, behind everything)
  └─ for each entry Stage.drawn() returns:  Page(stage, stage.paint(key)) { entry.Content() }
        the paint is read in layout and draw only: scale, x, y, alpha, scrim, corners
```

Four ideas carry it:

1. **One stack, one drawer.** Navigation 3 keeps the entries and their saved state; a single `Stage` decides how every
   entry is drawn in every frame, for every kind of move. No two animations ever draw the same page.
1. **Pages stay.** Every page opened stays composed, unplaced, under what covers it. Going back builds nothing, and a
   gesture shows the page below in its first frame.
1. **Covered is stopped.** Each page has a lifecycle of its own. Covered, it stops as an activity would: it follows
   nothing, thinks about nothing, and its back handlers hear nothing.
1. **Motion outside composition.** Positions are read in the layout and draw phases. Nothing recomposes while the finger
   moves.

## The pieces

| File | What it does |
| --- | --- |
| `Nav.kt` | The back stack: a saved list of places such as `"review https://..."`. `open`, `back`, `backTo`, `arriveAt`. |
| `Places.kt` | Turns the stack into Navigation 3 entries, hosts the `Stage`, and runs each move. |
| `Stage.kt` | Knows the current move, which pages are composed, and how each is painted. |
| `BackGesture.kt` | The gesture held now, from the finger down to its release, and how it pulls the pages. |
| `Page.kt` | One page's box: places it with a graphics layer, fills the window round it, gives it its lifecycle. |
| `PageLifecycle.kt` | A lifecycle that follows the window's, but never past what the page is allowed. |
| `PageBackdrop.kt` | Shares a page's own background with the window round it while it is pulled aside. |

## The back stack

- A place is a plain string: a word, then what it is about (`"player hikaru"`, `"settings THEME"`). `MainActivity` maps the
  word to a screen in one `when`.
- Each opening has an id of its own, which it keeps while those under it close. The same profile opened twice is two pages.
- `open` does not stack a place on itself, so a double tap opens once.
- `arriveAt` is for coming from outside the app: a shared game, an update's notification. The page is there at once,
  over Home alone, with nothing sliding in.

## The moves

`stage.sync(entries)` runs in composition and compares the stack with the last one, so the first frame of a move is already
drawn right.

| Move | The top page | The page under | Timing |
| --- | --- | --- | --- |
| `OPEN` | fades in, slides in from 1/16 of the width | drifts 1/30 of the width aside | `motionScheme.fastEffectsSpec()` for the fade, `fastSpatialSpec()` for the slide |
| `CLOSE` | the page left fades out on top, slides 1/20 off | drifts back from 1/30 | the same two specs |
| `COMMIT`, a released gesture | goes on from the gesture's pose, drifts 20% off, gone in the first half | grows from its pose to the full screen as its scrim lifts | 160 ms, easing `(0.2, 0, 0, 1)` |
| cancelled | grows back to full size | shrinks and dims with it | 250 ms, `FastOutSlowInEasing` |

Every distance follows the reading direction: in a right-to-left language pages come from the left.

## The back gesture

- Its progress is eased by Android's own back curve, `(0.1, 0.1, 0, 1)`: most of the shrink comes early, so the page answers
  at once.
- The top page shrinks to 90%, follows the finger up and down, and keeps 8 dp from the screen's edge. The page below lies
  20% aside, follows at half the height, under a 35% scrim. Both have the window's own corners.
- A new gesture ends any move still running, as Android does.
- The last event is kept: Android can report the gesture as over just before it calls back, and the pose must not jump.
- Round the shrunken page below, its own background goes on (`pageArtwork`), so page and window are one, whatever the theme.

## Lifecycles

| The page | Its state |
| --- | --- |
| on top | `RESUMED` |
| below, while a gesture shows it | `STARTED` |
| covered | `CREATED` |

- The change is made in the frame that covers the page (`SideEffect`). A moment later, and it could still take a back press
  that is not its own.
- `collectAsStateWithLifecycle` and `LifecycleStartEffect` do the rest: the engine pauses under another page, by itself.
- **Mind this:** a covered page is not disposed. What it must do again as it is come back to belongs in a
  `LifecycleStartEffect`, not in a `LaunchedEffect(Unit)`. The opened game is read that way, as only one is open at a time.

## Tabs and the first place

- Home's four tabs are one place holding a `HorizontalPager` over one `Backdrop`. Switching tabs is not navigation.
- Back on another tab goes to the first tab: `Places(nav, rootBack = ...)`. On the first place it draws no preview.
- Tapping the open tab scrolls its page to the top, through `LocalTabTapped`.

## Using it elsewhere

1. Add `androidx.navigation3:navigation3-ui`, `androidx.activity:activity-compose` 1.13 or later, and
   `androidx.lifecycle:lifecycle-runtime-compose`. Set `android:enableOnBackInvokedCallback="true"` in the manifest.
1. Copy `ui/nav/`. In `Places`, replace `Backdrop` with the app's own background.
1. Put `Modifier.pageArtwork()` on each page's background, and keep that background opaque.
1. Load heavy images off the main thread, in work tied to the page, and unpack once what every page shares.

The constants at the end of `BackGesture.kt` and `Stage.kt` hold every distance, scale and timing.
