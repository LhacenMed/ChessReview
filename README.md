# Chess Review

Load every game you have played on Chess.com, review any of them move by move as Chess.com's Game Review does, and try
anything on an analysis board. Stockfish does the thinking, on the phone. Positions can also be read straight from the
screen of another chess app.

Not affiliated with Chess.com.

## Install

Take the APK from the [latest release](https://github.com/LhacenMed/ChessReview/releases/latest). It needs Android 10 on a
64-bit ARM phone. The app is small because the network the engine judges positions with is not in it: the first review or
analysis offers to download that, 79 MB, once. Everything works without a connection from then on, but for loading games.

## Review a game

1. On **Home**, enter your Chess.com username. No password: finished games are public. The latest games show first
   while the rest load. All of it is kept on the phone and shows at once, also without a connection; what is new is looked
   for quietly, at most every five minutes, or when you pull the page down. On top is your page on Chess.com: location,
   badges, streak, puzzle tier and level, league and ratings. Each game under **Game History** shows how it went for you, how accurate you were if it was
   reviewed here or on Chess.com, and a star that goes straight to its review. The magnifier finds games by opponent, time
   control or result.
1. Any other game: the **+** on top imports a PGN, and so does **Options** in the custom setup of the analysis board, which
   takes a FEN too. It opens like one of yours and stays in Game History, without changing your ratings. Of several
   games in a text the first is taken.
1. Tap a game: it shows the last position, who won and what that did to both ratings, then the result with the best moves
   in it, from a quick look the engine takes meanwhile. Close that, or go back, to step through the game from its start,
   with both clocks and what was taken; tap a flag for its country, a flair for what it is. **Game Review**, or the green star, reviews it at the strength you have set.
1. While the engine works, the board plays through the game as far as it has got, under what the coach has to say about
   one of the kinds of moves. **Cancel** stops it, and keeps what was found for the next time.
1. When the engine has gone over it, the report appears: accuracy, how many moves of each kind, a graph and a rating
   for the game. Finished reviews are kept.
1. **Start Review** goes through the moves. **Next** plays on to the next key move; the arrows go one by one, faster while
   held down; sliding the row of moves goes through them too. Going back keeps your place: the game is at the same move,
   and **Continue Review** goes on from it. A count in the report opens that player's first such move.
   - The green arrow is the best move, the red one the opponent's answer, the orange one what the move threatens.
   - **Show** plays what could follow, **Best** the better line, **Retry** lets you find it yourself.
   - Play any move on the board to see what it is worth: it is judged, and the blue arrow is the best answer. Step back to
     where you started, or tap **Resume**, to go on with the game.
   - The magnifier opens the position, and what you tried, on the analysis board.

The evaluation bar goes above the board, down its side or away, in the review settings.

Players show with their picture, country and title, and with the badge and flair they have on Chess.com as members. Badge
and flair are not in Chess.com's public API: they come from the address its site uses for the card over a player's name.
Should that close, names show without them. The players of an imported game are not looked up: they need not be who has that name there. What is known of a player is asked for again after three days.

What your own page shows comes from the service Chess.com's site makes that page with, not from the public API, so it may
change or close. What cannot be read is left out, or stays as last seen; the games do not depend on it. Friends show only
if the player lets others see them. The flame of a streak is the picture Chess.com names for it, loaded once.

The app looks as Chess.com does when nothing was changed there: the Green board, the Neo pieces (here called Porcelain),
the plain background and the Default sounds. With an account linked it takes over what that player has chosen there, and
does so again whenever they change it; what Chess.com has and the app does not is loaded once. What cannot be loaded is
tried again the next time the app opens. What you change in the app stays until then. **Use my Chess.com theme**, under
**More** in the theme settings, turns this off.

The strength is in the review settings. Changing it reviews the open game again; **Cancel** goes back to the review it had.
Each strength's review is kept, so switching back is instant, and a stopped one goes on from where it was.

## Analysis board

The magnifier with a board in it, on top of **Home**, opens it. The evaluation and the engine's lines stay on top and the controls at the
bottom; the board and the moves scroll between them. Pull a line aside to see the rest of it, tap it to play its move.

Moves are listed with the variations under them. **Explorer** shows the opening and its known continuations, the chip the
engine's depth (a tap pauses it). **Options** has practice against the engine, saving, PGN with variations and FEN.

### How moves are judged

| Verdict | Rule |
| --- | --- |
| Forced | The only legal move |
| Book | The position is in the opening list, and the move loses less than 0.10 |
| Best, Excellent, Good | The engine's choice, or up to 0.02 and 0.05 expected points lost |
| Inaccuracy, Mistake, Blunder | Up to 0.10, up to 0.20 and more |
| Great | The only move that keeps the result; every other loses 0.10 more |
| Brilliant | A sound sacrifice of a piece, in a game not won without it |
| Miss | The opponent's mistake was not punished |
| Tricky | Not the best move, but a sacrifice or a threat that is hard to meet |

The limits and the ideas are the ones Chess.com publishes; its exact code is not public, and Great,
Brilliant, Miss, Tricky and Forced are this app's reading of them. The accuracy was fitted to 154 public games reviewed by Chess.com and is 3.7 points off on
average. The game rating is a rough estimate.

The engine is given the whole game, not just the position, so it sees a draw by repetition coming. A game ends by
checkmate, stalemate, the third repetition, 50 moves without a capture or pawn move, and insufficient material as
Chess.com counts it.

## Read a position from the screen

A floating button over another app reads the position on screen when tapped. It never shows anything about the position.

1. On the analysis board, tap the green capture button and allow the screen capture and display over other apps when asked.
1. Learn your board once: open a new game with White at the bottom and tap the floating button.
1. During a game, tap the button whenever you want the position. A check mark means it was read.
1. Open the app: the board shows the latest capture with the best move, the score and the two best lines. Tap or
   drag pieces to try moves, or tap a line to play its move; each new position is analysed as you go.

The board is read exactly or not at all, with the same method as the desktop chess-analyzer: an unknown piece set,
something drawn over the board or a piece caught moving gives an error instead of a wrong position. Which side is at
the bottom is read from the board's coordinates; side to move from the highlighted last move. Both can be corrected,
and so can castling and en passant.

Castling rights lost earlier stay lost while captures continue the same game: a capture does if neither side gained
pieces and its pawns can have come from the previous capture's by moving forward.

## Layout

| Path | What it does |
| --- | --- |
| `vision/BoardReader.kt` | Learning a board and reading positions: a port of the desktop `vision.py` |
| `chess/Position.kt` | Read squares to a legal position, castling memory and same-game rule: `position.py` |
| `chess/Pgn.kt`, `chess/Tree.kt` | A game's PGN to its positions and clocks; a game with its variations, and back to PGN |
| `engine/` | Stockfish over UCI, and the analyst that has it think about the position on screen |
| `review/` | The verdicts (`MoveClass`), the coach's words and arrows (`Idea`, `Coach`), the report, the openings |
| `data/` | The analysis board (`Session`), Chess.com's games (`ChessCom`, `Library`), the open review, settings |
| `sound/` | Move sounds and the coach's voice |
| `capture/` | The foreground service, the screen capture and the floating button |
| `ui/` | The screens, in Jetpack Compose: `Theme` and `Components` are what they are made of, `Nav` moves between them |

Stockfish 19 is in the app as `jniLibs/arm64-v8a/libstockfish.so`, so Android installs it where it may run: it runs no
program an app downloads. It is Stockfish's own Android build without the network, which is 98 of its 100 MB; make it with
`scripts/build-stockfish.sh`. `engine/EngineNetwork.kt` downloads the network from the Stockfish project, goes on where it
was cut off, and keeps it only if its SHA-256 is the right one.

### Releases

Releases are made on GitHub Actions with `./scripts/release.sh`: see [docs/RELEASING.md](docs/RELEASING.md). Work happens on
`dev`, and [CONTRIBUTING.md](CONTRIBUTING.md) says how commits are written, as the release notes come from them.

### More boards, pieces, backgrounds, sounds and coaches

What is in `app/src/main/assets/extra/` when the app is built shows under **More** in the theme settings, coaches in the
review settings. The folder is
not in git: art and sounds from Chess.com are theirs, so keep them, and an app built with them, to yourself.

| Path | Files |
| --- | --- |
| `boards/<name>.webp` | The whole board, the top left square light |
| `backgrounds/<name>.webp` | A picture to fill the screen, its middle on a phone; it is dimmed, or made pale in light mode, as far as the text over it needs |
| `pieces/<name>/` | `wk.webp`, `wq.webp` ... `bp.webp`, each as wide as a square |
| `sounds/<name>/` | `move-self`, and any of `capture`, `move-check`, `castle`, `promote`, `game-end`, `puzzle-correct`, `puzzle-wrong`, `game-start` |
| `sounds/brilliant.wav` | Plays over the sound of a brilliant move, whichever set is chosen |
| `coaches/<name>.webp` | A square picture |

Sounds are `.wav`, `.ogg` or `.mp3`. Use 48 kHz without silence at the start, or they play late.

## Licences

| What | From | Licence |
| --- | --- | --- |
| Stockfish | The Stockfish developers | GPLv3 (`STOCKFISH-COPYING.txt`) |
| Modern pieces | mpchess, Maxime Chupin, adapted | GPLv3+ |
| Classic pieces | cburnett | GPLv2+ |
| Book pieces | Merida, Armando Hernandez Marroquin | GPLv2+ |
| Marble and Fantasy pieces | Maurizio Monge | MIT |
| Club pieces | RhosGFX | CC0 |
| Piano and Arcade sounds | Enigmahack, from Lichess | AGPLv3+ |
| Opening names | lichess-org/chess-openings | CC0 |
| Flags | lipis/flag-icons | MIT (`FLAG-ICONS-LICENSE.txt`) |
| The pawn of the app's icon and name, and of players without a picture (`ic_launcher_*.xml`, `logo_pawn.xml`, `avatar_pawn.xml`) the membership badges (`member_*.xml`) and the profile's badges, puzzle tiers, leagues, rating icons and pin (`role_*.xml`, `tier_*.xml`, `league_*.xml`, `stat_*.xml`, `ic_place.xml`) | Chess.com's logo and icons | Theirs: for personal use only |
| Montserrat | The Montserrat Project Authors | OFL 1.1 (`MONTSERRAT-OFL.txt`) |

## Build and test

```bash
./gradlew :app:testDebugUnitTest   # reader on real screenshots, positions, moves, verdicts, engine
./gradlew :app:installDebug        # with the phone connected over USB
```
