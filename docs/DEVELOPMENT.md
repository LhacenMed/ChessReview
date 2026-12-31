# Development

How Chess Review is built, for whoever wants to change it. How to propose a change is in
[CONTRIBUTING.md](../CONTRIBUTING.md), and how a version is published in [RELEASING.md](RELEASING.md).

## Build and test

You need JDK 21 and the Android SDK. Stockfish runs on 64-bit ARM only, so use a phone or an ARM emulator.

```bash
./gradlew :app:testDebugUnitTest   # reader on real screenshots, positions, moves, verdicts, engine
./gradlew :app:installDebug        # with the phone connected over USB
```

## Layout

The code is in `app/src/main/java/com/lhacenmed/chessreview/`, in Kotlin and Jetpack Compose.

| Path | What it does |
| --- | --- |
| `capture/reading/` | Finding a board on the screen (`BoardFinder`), reading it (`BoardReader`), making a camera's picture of one readable (`Photo`), the boards and pieces known (`Knowledge`), and telling pieces that are not (`Pieces`) |
| `chess/Position.kt` | Read squares to a legal position, castling memory and same-game rule: `position.py` |
| `chess/Pgn.kt`, `chess/Tree.kt` | A game's PGN to its positions and clocks; a game with its variations, and back to PGN |
| `engine/` | Stockfish over UCI, and the analyst that has it think about the position on screen |
| `review/` | The verdicts (`MoveClass`), the coach's words and arrows (`Idea`, `Coach`), the report, the openings |
| `platform/` | The sites whose players can be linked: what the app wants of one (`Platform`), how it is asked (`Web`), and a package for each, such as `chesscom`. See [Platforms](#platforms) |
| `games/` | Games and players whatever their platform (`Game`, `Player`), the linked player's on the phone (`Library`, `Database`), looking for games by words or filters (`Search`), pasted PGNs (`Import`) and the open review (`Reviews`) |
| `analysis/` | The analysis board's game (`Session`) and the saved analyses, which boards read from the screen join by themselves |
| `look/` | Boards, pieces, backgrounds and themes (`Catalogue`, `Pictures`), and those of the linked account (`PlayerLook`) |
| `settings/` | What is kept between runs |
| `sound/` | Move sounds and the coach's voice |
| `capture/` | The foreground service, the screen capture, the floating button, and loading the platforms' newest boards and pieces (`Newcomers`) |
| `ui/` | The screens, in Jetpack Compose, a folder for each: `home`, `game`, `review`, `analysis`, `settings`. `design`, `board`, `coach` and `player` are what they are made of, and `nav` moves between them, see [NAVIGATION.md](NAVIGATION.md) |
| `update/` | The in-app updater |
| `assets/looks/`, `assets/coaches/` | The pictures and sounds, see below |

## The engine

Stockfish 19 is in the app as `jniLibs/arm64-v8a/libstockfish.so`, so Android installs it where it may run: it runs no
program an app downloads. It is Stockfish's own Android build without the network, which is 98 of its 100 MB; make it with
`scripts/build-stockfish.sh`. `engine/EngineNetwork.kt` downloads the network from the Stockfish project, goes on where it
was cut off, and keeps it only if its SHA-256 is the right one.

## Boards, pieces, backgrounds and sounds

`app/src/main/assets/looks/` holds all there is to choose from, made from their originals, see [Credits](CREDITS.md), by
`scripts/build-looks.py`. The lists at its top say what there is and in which order; run it again after a change to them.
It needs Python with Pillow and numpy, `ffmpeg`, and a folder to keep the downloads in.

| Path | What it is |
| --- | --- |
| `catalogue.json` | Names, order, colours, each set's sounds, and the themes: what goes together |
| `boards/<id>.webp` | The whole board, for those that are more than two colours |
| `pieces/<id>.webp` | A set as one picture: king, queen, rook, bishop, knight, pawn, White's above Black's |
| `backgrounds/<id>.webp` | A picture to fill the screen; it is dimmed, or made pale in light mode, as far as the text over it needs |
| `sounds/<id>/` | Opus, without silence at the start. What sets share is there once |

They stay packed on the phone and are only unpacked in memory, when they are shown or played. The coach Levy is
`app/src/main/assets/coaches/levy.webp`, the other one, Finn, the app's own `coach.xml`.

## The board reader

Every known set is drawn over the squares and compared with the screen. A square that fits no piece, or two nearly as well,
is an error, not a guess. Which side is at the bottom comes from the board's coordinates, else from where the armies are;
the side to move from the highlighted last move. A camera's picture is first straightened, and its colours worked out from
the pieces themselves.

A board may be stretched, as in a video made to fit, or lack up to 0.4 of its outer squares. When no known set explains
every square, for its pieces are of another one or arrows, badges or glows lie over them, a small network in
`app/src/main/assets/pieces.bin` looks at each square. Its answer counts only if it is sure of all 64 and a game can have
them; else the read fails. `scripts/train-pieces.py` trains it on boards drawn from `reading.bin` and spoilt at random; it
needs Python with torch, Pillow and numpy.

Reading has to be quick on a phone, so the loops over pixels make no objects, run on all cores, and stop once the outcome is
settled: a set is given up when it can't be among the best any more, starting from the one that was read last, and the network
skips squares with nothing on them. The capture button reads while it still watches whether the board moves.
`app/src/main/baseline-prof.txt` has Android compile all this when the app is installed.

`app/src/main/assets/reading.bin` holds every board and piece set in small, and the shapes of the coordinates. It is made by
`scripts/build-reading.py`, which needs Python with Pillow and numpy, and takes a folder to keep the downloads in, a folder
with further sets (`<set>/wk.png` and so on) and further fonts. What has been withdrawn or drawn anew stays in the file as it
was, so keep the file when running it again.

Once a day, when the floating button is turned on, the app asks the platforms whether there are new boards and pieces and loads
those. It sends nothing about the player or the screen.

## Platforms

Nothing outside `platform/` knows which platform a player is from: the rest of the app sees a `Platform` and gets games and
players in its own terms. One account is linked at a time, and unlinking forgets its data, so the database does not tell
platforms apart.

To add one:

1. Make a package in `platform/` with an object that is a `Platform`. A player, their months and the games of a month are all
   it needs. Profile pages, looks and new boards are there for the platforms that have them, and what is missing is not
   shown.
1. Put its words into the app's: `Game` and `Player` say which those are. `Web` does the asking.
1. Add it to `PLATFORMS`, and test its answers like those in `AboutTest` and `ThemesTest`.
1. With the second one, let the player choose on the screen that links an account, `LinkAccount` in `ui/home/GamesScreen.kt`.

Whatever a platform does not answer is left out, and the games never depend on it. What is known of a player is asked for
again after three days. The players of an imported game are not looked up, as they need not be who has that name there.

### Chess.com

Games and players come from its public API. Badges, flairs, themes and parts of the profile page are not in that API: they
come from the addresses its site uses, and may change or close.
