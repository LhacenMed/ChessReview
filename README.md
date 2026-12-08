# Chess Review

Read positions from bot games and finished games on your phone and explore them with Stockfish, all on the phone. A
floating button over your game reads the position on screen when tapped; it never shows anything about the position.
Open the app when you choose: its board shows the latest capture, analysed.

## Use

1. Tap **Capture** and allow the screen capture and display over other apps when asked.
1. Learn your board once: open a new game with White at the bottom and tap the floating button.
1. During a game, tap the button whenever you want the position. A check mark means it was read.
1. Open the app: the board shows the latest capture with the best move, the score and the three best lines. Tap or
   drag pieces to try moves, or tap a line to play its move; each new position is analysed as you go.

The board is read exactly or not at all, with the same method as the desktop chess-analyzer: an unknown piece set,
something drawn over the board or a piece caught moving gives an error instead of a wrong position. Which side is at
the bottom is read from the board's coordinates; side to move from the highlighted last move. Both can be corrected,
and so can castling and en passant.

Castling rights lost earlier stay lost while captures continue the same game: a capture does if neither side gained
pieces and its pawns can have come from the previous capture's by moving forward.

While you look at a position, smaller engines analyse the positions one move ahead, starting with the best lines and
the replies to them, so the next move you try is usually answered at once.

## Layout

| Path | What it does |
| --- | --- |
| `vision/BoardReader.kt` | Learning a board and reading positions: a port of the desktop `vision.py` |
| `chess/Position.kt` | Read squares to a legal position, castling memory and same-game rule: `position.py` |
| `engine/` | Stockfish over UCI; the analyst with its prediction pool and memory: `engine.py` |
| `data/` | The board on screen and every change to it (`Session`), the latest capture and settings |
| `capture/` | The foreground service, the screen capture and the floating button |
| `ui/` | The screens, in Jetpack Compose |

Stockfish 19 (`stockfish-android-arm64-universal`) is bundled as `jniLibs/arm64-v8a/libstockfish.so`, so Android
installs it where it may run. Stockfish is GPLv3 (`STOCKFISH-COPYING.txt`); the pieces are cburnett's, GPLv2+.

## Build and test

```bash
./gradlew :app:testDebugUnitTest   # reader on real screenshots, positions, moves, engine
./gradlew :app:installDebug        # with the phone connected over USB
```
