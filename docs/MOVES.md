# How moves are judged

Every move is measured by one question: how much did it change your chances? Stockfish scores the position before and
after the move, the score becomes **expected points** (1 for a sure win, 0.5 for even, 0 for a sure loss), and the
difference decides the verdict.

## Verdicts

| Verdict | Rule |
| --- | --- |
| Brilliant | A sound sacrifice of a piece, in a game not won without it |
| Great | The only move that keeps the result; every other loses 0.10 more |
| Best | The engine's choice |
| Excellent | Up to 0.02 expected points lost |
| Good | Up to 0.05 lost |
| Book | The position is in the opening list, and the move loses less than 0.10 |
| Forced | The only legal move |
| Tricky | Not the best move, but a sacrifice or a threat that is hard to meet |
| Inaccuracy | Up to 0.10 lost |
| Mistake | Up to 0.20 lost |
| Miss | The opponent's mistake was not punished |
| Blunder | More than 0.20 lost |

The limits are [published ones](CREDITS.md) that many players know. There are none for Brilliant, Great, Miss, Tricky and
Forced: those are this app's own reading of the idea.

## Accuracy and rating

Accuracy was fitted to 154 public games with a published accuracy, and is 3.7 points off on average. The game rating is a
rough estimate: enjoy it, don't frame it.

## How a game ends

The engine is given the whole game, not just the position, so it sees a draw by repetition coming. A game ends by
checkmate, stalemate, the third repetition, 50 moves without a capture or pawn move, or insufficient material.
