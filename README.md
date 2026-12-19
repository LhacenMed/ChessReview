<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/logo-dark.svg">
  <img src="docs/images/logo-light.svg" alt="Chess Review" width="420">
</picture>

# Every game deserves a review

Free, unlimited game reviews on your phone. No ads, no subscription, no daily limit.

[**Download**](https://github.com/LhacenMed/ChessReview/releases/latest) · [Guide](docs/GUIDE.md) · [Roadmap](#roadmap) · [Contribute](CONTRIBUTING.md)

[![Latest release](https://img.shields.io/github/v/release/LhacenMed/ChessReview?label=release&color=81B64C)](https://github.com/LhacenMed/ChessReview/releases/latest) [![Downloads](https://img.shields.io/github/downloads/LhacenMed/ChessReview/total?label=downloads&color=81B64C)](https://github.com/LhacenMed/ChessReview/releases) ![Android 10 and later](https://img.shields.io/badge/Android-10%2B-81B64C)

<img src="docs/images/report.webp" alt="A game's report: accuracy and the number of moves of each kind" width="24%">
<img src="docs/images/brilliant.webp" alt="The coach explains a brilliant queen sacrifice" width="24%">
<img src="docs/images/mistake.webp" alt="The coach explains a mistake, with an arrow for the better move" width="24%">
<img src="docs/images/analysis.webp" alt="The analysis board with the engine's line and the moves" width="24%">

<sub>Paul Morphy's Opera Game, Paris 1858, reviewed in the app.</sub>

</div>

## Why

The best chess lesson you will get today is in the game you just played. It shows the move you missed, the plan that
worked, and the moment it all turned.

Yet a full review is often limited to one a day, or sold as a subscription. So most games are played, lost and forgotten,
along with what they could teach.

Chess Review opens that lesson to everyone. Review every game you play, as deep as you like, as often as you like.

**Play. Review. Improve.**

## Features

- **Review any game.** Accuracy, a rating for the game, a graph of how it went, and a verdict on every move, from
  Brilliant to Blunder.
- **Understand your mistakes.** A coach explains the moment in plain words, arrows show the idea, and **Retry** lets you
  find the better move yourself.
- **Ask "what if?"** Play any move during a review and see at once what it is worth.
- **Explore on the analysis board.** Engine lines, openings, variations, and practice against Stockfish.
- **Study from anywhere.** Read a position from another app, a photo, or a board on another screen through the camera.
- **Make it yours.** Boards, pieces, backgrounds and sounds, in light and dark.
- **Keep it yours.** Stockfish runs on your phone, so your games stay there and reviews work offline.

## Get started

1. Download the APK from the [latest release](https://github.com/LhacenMed/ChessReview/releases/latest) and open it. It
   needs Android 10 or later on a 64-bit ARM phone, which nearly all are.
1. Link your account by its username, Chess.com for now, no password needed. Or tap **Analyse a Game** and
   paste a PGN from any platform.
1. Open a game and tap **Game Review**, or the green star on the analysis board. The first
   time, the app offers to download the engine's network: 79 MB, once.

The app keeps itself up to date from there. The [guide](docs/GUIDE.md) shows everything else.

> [!NOTE]
> Chess Review is for learning from your games. Please don't use it, or any engine, during a live one.

## Roadmap

The goal is one home for all your games, wherever you play.

- [x] Link an account, from Chess.com to begin with
- [x] Import a game from any platform as PGN
- [ ] Link a Lichess account
- [ ] Link accounts from the other popular chess platforms

Is yours missing? [Tell us where you play](https://github.com/LhacenMed/ChessReview/issues/new).

## Documentation

| Page | What is in it |
| --- | --- |
| [Guide](docs/GUIDE.md) | Every feature, step by step |
| [How moves are judged](docs/MOVES.md) | What each verdict means, and where accuracy comes from |
| [Development](docs/DEVELOPMENT.md) | Building the app and how it is put together |
| [Releasing](docs/RELEASING.md) | How a version is published |
| [Brand](docs/BRAND.md) | The idea, the voice and the logo |
| [Changelog](CHANGELOG.md) | What is new in each version |

## Contributing

Report a bug, suggest an idea or improve the code: [CONTRIBUTING.md](CONTRIBUTING.md) shows how. If Chess Review helped your
game, a star or a word to a chess friend helps another player find it.

## Credits

The analysis is the work of [Stockfish](https://stockfishchess.org), the free chess engine. Everything else we build on, with
its licence, is in [Credits and licences](docs/CREDITS.md).

## Licence

The code is free software under the [GNU GPL, version 3](LICENSE): use it, change it and share it under the same terms.
Artwork that belongs to others is not part of that, see [Credits and licences](docs/CREDITS.md).
