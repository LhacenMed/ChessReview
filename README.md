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
   reviewed here or on Chess.com, or else a star that goes straight to its review. The magnifier finds games by opponent, time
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
   - A pawn that gets to the last row asks what to become right there, down its file; a tap elsewhere takes it back.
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

The app looks as Chess.com does when nothing was changed there: the Green board, the Neo pieces,
the Standard background and the Default sounds. With an account linked it takes over what that player has chosen there, and
does so again whenever they change it; what Chess.com has and the app does not is loaded once. What cannot be loaded is
tried again the next time the app opens. What you change in the app stays until then. **Use my Chess.com theme**, under
**More** in the theme settings, turns this off.

**Theme** in the settings has the boards, pieces, backgrounds and sounds of Chess.com, with a board on top to see them on. In
**Sounds** that has a position for the sound picked above the list, and plays its move. Where what you chose belongs to a
theme, **Apply Theme** next to its name offers the rest of it, each part to be taken or left.

The strength is in the review settings. Changing it reviews the open game again; **Cancel** goes back to the review it had.
Each strength's review is kept, so switching back is instant, and a stopped one goes on from where it was.

## Analysis board

The magnifier with a board in it, on top of **Home**, opens it. The evaluation and the engine's lines stay on top and the controls at the
bottom; the board stays too, smaller where the window is small, and the moves scroll under it. Pull a line aside to see the rest of it, tap it to play its move.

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
1. During a game, tap the button whenever you want the position. A check mark means it was read.
1. Open the app: the board shows the latest capture with the best move, the score and the two best lines. Tap or
   drag pieces to try moves, or tap a line to play its move; each new position is analysed as you go.

The board can be anywhere on the screen and of any size, in any of Chess.com's boards and piece sets, its events' too, and
in a few other common sets. There is nothing to learn first: the app comes with all of them, and once a day, when the
button is turned on, it asks Chess.com whether there are new ones and loads those. It sends nothing about you or the screen.

The board is read exactly or not at all. Every known set is drawn over the squares and compared with the screen; a square
that fits no piece, or two nearly as well, gives an error instead of a wrong position, as do a menu over the board and a
piece caught moving. Two of Chess.com's sets can't be read: Blindfold, which shows no pieces, and War is Over, whose White and
Black look the same. Which side is at the bottom is read from the board's coordinates, else from where the armies are; side to
move from the highlighted last move. Both can be corrected, and so can castling and en passant.

Castling rights lost earlier stay lost while captures continue the same game: a capture does if neither side gained
pieces and its pawns can have come from the previous capture's by moving forward.

## Layout

| Path | What it does |
| --- | --- |
| `capture/reading/` | Finding a board on the screen (`BoardFinder`), reading it (`BoardReader`), and the boards and pieces known (`Knowledge`) |
| `chess/Position.kt` | Read squares to a legal position, castling memory and same-game rule: `position.py` |
| `chess/Pgn.kt`, `chess/Tree.kt` | A game's PGN to its positions and clocks; a game with its variations, and back to PGN |
| `engine/` | Stockfish over UCI, and the analyst that has it think about the position on screen |
| `review/` | The verdicts (`MoveClass`), the coach's words and arrows (`Idea`, `Coach`), the report, the openings |
| `games/` | Chess.com's games and players (`ChessCom`, `Library`) and the open review (`Reviews`) |
| `analysis/` | The analysis board's game (`Session`) and the saved analyses |
| `look/` | Boards, pieces, backgrounds and themes (`Catalogue`, `Pictures`), and those of the linked account (`PlayerLook`) |
| `settings/` | What is kept between runs |
| `sound/` | Move sounds and the coach's voice |
| `capture/` | The foreground service, the screen capture, the floating button, and loading Chess.com's newest boards and pieces (`Newcomers`) |
| `ui/` | The screens, in Jetpack Compose, a folder for each: `home`, `game`, `review`, `analysis`, `settings`. `design`, `board`, `coach` and `player` are what they are made of, and `Nav` moves between them |
| `assets/looks/`, `assets/coaches/` | The pictures and sounds, see below |

Stockfish 19 is in the app as `jniLibs/arm64-v8a/libstockfish.so`, so Android installs it where it may run: it runs no
program an app downloads. It is Stockfish's own Android build without the network, which is 98 of its 100 MB; make it with
`scripts/build-stockfish.sh`. `engine/EngineNetwork.kt` downloads the network from the Stockfish project, goes on where it
was cut off, and keeps it only if its SHA-256 is the right one.

### Releases

Releases are made on GitHub Actions with `./scripts/release.sh`: see [docs/RELEASING.md](docs/RELEASING.md). Work happens on
`dev`, and [CONTRIBUTING.md](CONTRIBUTING.md) says how commits are written, as the release notes come from them.

### Boards, pieces, backgrounds and sounds

`app/src/main/assets/looks/` holds all there is to choose from, made from Chess.com's originals by
`scripts/build-looks.py`. The lists at its top say what there is and in which order; run it again after a change to them.
It needs Python with Pillow and numpy, `ffmpeg`, and a folder to keep the downloads in.

| Path | What it is |
| --- | --- |
| `catalogue.json` | Names, order, colours, each set's sounds, and the themes: what goes together on Chess.com |
| `boards/<id>.webp` | The whole board, for those that are more than two colours |
| `pieces/<id>.webp` | A set as one picture: king, queen, rook, bishop, knight, pawn, White's above Black's |
| `backgrounds/<id>.webp` | A picture to fill the screen; it is dimmed, or made pale in light mode, as far as the text over it needs |
| `sounds/<id>/` | Opus, without silence at the start. What sets share is there once |

They stay packed on the phone and are only unpacked in memory, when they are shown or played. The coach Levy is
`app/src/main/assets/coaches/levy.webp`, the other one, Finn, the app's own `coach.xml`.

### What the reader knows

`app/src/main/assets/reading.bin` holds every board and piece set in small, and the shapes of the coordinates. It is made by
`scripts/build-reading.py`, which needs Python with Pillow and numpy, and takes a folder to keep the downloads in, a folder
with further sets (`<set>/wk.png` and so on) and further fonts. What Chess.com has withdrawn or drawn anew stays in the file as it
was, so keep the file when running it again.

## Licences

| What | From | Licence |
| --- | --- | --- |
| Stockfish | The Stockfish developers | GPLv3 (`licenses/stockfish.txt`) |
| Boards, pieces, backgrounds, sounds and the coach Levy | Chess.com | Theirs: for personal use only |
| Further sets the reader knows, in `reading.bin` only | cburnett and Merida (Armando Hernandez Marroquin); Modern, adapted from Maxime Chupin's mpchess; Celtic and Fantasy (Maurizio Monge); RhosGFX | GPLv2+; GPLv3+; MIT; CC0 |
| Opening names | lichess-org/chess-openings | CC0 |
| Flags | lipis/flag-icons | MIT (`licenses/flag-icons.txt`) |
| The pawn of the app's icon and name, and of players without a picture (`ic_launcher_*.xml`, `logo_pawn.xml`, `avatar_pawn.xml`) the membership badges (`member_*.xml`) and the profile's badges, puzzle tiers, leagues, rating icons and pin (`role_*.xml`, `tier_*.xml`, `league_*.xml`, `stat_*.xml`, `ic_place.xml`) | Chess.com's logo and icons | Theirs: for personal use only |
| Montserrat | The Montserrat Project Authors | OFL 1.1 (`licenses/montserrat.txt`) |

## Build and test

```bash
./gradlew :app:testDebugUnitTest   # reader on real screenshots, positions, moves, verdicts, engine
./gradlew :app:installDebug        # with the phone connected over USB
```
