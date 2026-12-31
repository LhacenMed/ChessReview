# Changelog

All notable changes to Chess Review are listed here, newest first.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each release's full notes are on its [GitHub release page](https://github.com/LhacenMed/ChessReview/releases).

## [Unreleased]

## [1.7.0] - 2026-12-31

### Added

- Scanning reads many more boards: other designs and piece sets, stretched or partly cut off, and with arrows and highlights over the pieces.
- Search games by typing it as you would say it ("won against magnus last month"), or by tapping filters: result, how it ended, time, colour, dates, rating and order. It works on your own games and on any player's page.
- Boards scanned from the screen are saved by themselves, with the moves you try, under Load Previous.
- A Won, Lost or Draw tag beside each player's clock at the end of a game, and a green frame around the winner in a review.
- A second tap on Hint shows the arrow of the move, after the first marks its piece.

### Changed

- Move verdicts now match Chess.com's much more closely: the same moves are Brilliant and Book, and mistakes are weighed by the player's rating.
- Scanning a board from the screen is several times faster.
- Best goes on after the best move: the engine finds the next one and shows it, for as far as you like.
- Page transitions and the back gesture are smoother, and pages stay as you left them.
- Pieces in the board editor lift, follow the finger and settle as on the board.
- In a game list only the picture opens the profile, and the accuracy opens the review.
- Games are listed by month, and every page scrolls under the same top bar.

### Fixed

- The lit clock follows the side to move instead of staying dim for the player who lost.
- A board flipped in the editor stays flipped on the analysis board.
- Taps on the top bar no longer reach what is under it.
- No blank strip above the keyboard on Home's tabs.

## [1.6.0] - 2026-12-24

### Added

- Paste a Chess.com game link, also of a game against a bot, to analyse it.
- Share a game from the Chess.com app to Chess Review to open it on the analysis board.

### Fixed

- The app no longer closes when a review asks Maia-2 for the players' ratings.

## [1.5.1] - 2026-12-24

### Fixed

- The app no longer closes when a review asks Maia-2 for the players' ratings.

## [1.5.0] - 2026-12-23

### Added

- Verdicts know the players' ratings: Great is for moves few players at your level find, and Tricky for traps players at your opponent's level fall for.
- The coach names the tactic of a move (fork, pin, skewer, back-rank mate and more) and says when a move was hard to find, or what most players at that level play.
- All of Chess.com's piece animations: None, Slow, Medium, Fast, Dynamic and Playful.
- An "Expressive motion" setting for Material 3 Expressive springs on pages, transitions and pieces.

### Changed

- The reply arrow is blue on a green square when it shows your chance, and red when it shows the opponent's.
- The Great and Brilliant animation shows the badge itself from start to end.
- The board waiting for a review faces your side.
- The trail behind a moving piece starts at its square and scales with distance and speed, as on Chess.com.

### Fixed

- In a floating window, a band of empty space no longer hides the bottom of the page above the tabs.

## [1.4.0] - 2026-12-22

### Added

- A Play tab: play Stockfish bots, or a friend in person, with clocks, hints and an evaluation bar.
- Player profiles, opened from a name or a picture, and a search for players.
- Draw your own arrows and highlights on the board, as on Chess.com; each position keeps its own.
- The back gesture shows the page below as you swipe, as Android does.
- Back on another tab goes to Home, and tapping the open tab takes its page back to the top.

### Changed

- Move badges, board animations and capture hints now look and move as they do on Chess.com.
- Theme pictures unpack faster.

## [1.3.0] - 2026-12-18

### Added

- An Analysis tab: paste a PGN or FEN, set up a position, start anew, pick a game or go on with an earlier analysis.
- The board reader reads boards seen through the camera and in photos, also tilted.
- "Reviewing as" chooses whose key moves a review stops at: yours, White's, Black's or both.
- "Arrows" chooses the coach's arrows, the best move, both or none, and a button flips the board in a review.

### Changed

- One look for all screens, dialogs, buttons and texts.
- The game history holds only the linked account's games; pasted games are saved analyses.

### Fixed

- A pasted game between other players was reviewed as if you had played Black.
- Long titles and the actions next to them no longer get in each other's way.

## [1.2.1] - 2026-12-18

### Added

- Settings › Updates shows the version, the newest release and its changelog, and updates the app.
- Updates are found by themselves, announced in a notification, and installed while the app is not in use.
- An Artifact channel, for early builds.

## [1.2.0] - 2026-12-17

### Added

- Any Chess.com board and piece set is read at once, in every size and place on the screen, with nothing to learn first.
- New boards and pieces from Chess.com's events are downloaded by themselves.
- An abandoned game has its own icon, as on Chess.com.
- Mate and draws show on the kings on the analysis board too, and in moves tried in a review.

### Changed

- Levy is the coach to begin with, Finn is the other one, and their names are shown.
- The icons of a game's end are white, but for a checkmated black king, and the resignation flag is Chess.com's.
- In the game history the review star shows only for games without an accuracy.

### Fixed

- In a small window the player below was on top of the board, and in a wide one the names were missing.
- How an imported game ended was sometimes wrong or missing.

### Removed

- "Learn my board", which is no longer needed.
- The second picture of Levy.

## [1.1.0] - 2026-12-17

### Added

- All of Chess.com's boards, pieces, backgrounds and sounds, and more coaches.
- Apply Theme, next to the board, pieces, background or sounds you chose, sets everything that goes with it.
- Every sound can be tried on the board, with a move that makes it.
- The settings can be opened while a game is being reviewed.

### Changed

- The Theme screen has a larger board on top, and its choices in groups.
- On the analysis board the board stays in place while the moves scroll, and gets smaller in a small window.
- A pawn that reaches the last row asks what to become right there on the board.

### Removed

- The app's own boards, pieces, backgrounds and sounds that Chess.com does not have.

## [1.0.0] - 2026-12-17

### Added

- Every game you have played on Chess.com, with your profile, kept on the phone.
- Game Review: accuracy, a verdict on every move, and a coach who explains them.
- An analysis board with the engine's lines, variations, openings and practice.
- Import any game as PGN, or set up a position or FEN.
- Your board, pieces, background and sounds from Chess.com, followed as you change them.
- Light and dark themes, and Home and Settings a swipe apart.

### Changed

- The app is a small download. The engine's network, 79 MB, is downloaded once, when you first need it.

