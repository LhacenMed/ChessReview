# How moves are judged

Every move is measured by one question: how much did it change your chances? Stockfish scores the position before and
after the move, the score becomes **expected points** (1 for a sure win, 0.5 for even, 0 for a sure loss), and the
difference decides the verdict.

## Verdicts

| Verdict | Rule |
| --- | --- |
| Brilliant | A sound sacrifice of a piece; where the game is won anyway, one that wins it much sooner |
| Great | The only good move: every other loses 0.10 more. Not for taking back or picking up a loose piece |
| Best | The engine's choice |
| Excellent | Up to 0.02 expected points lost |
| Good | Up to 0.05 lost |
| Book | Up to the last position in the opening list, where the move loses less than 0.10 |
| Forced | The only legal move |
| Tricky | Not the best move, but a sacrifice that is hard to meet |
| Inaccuracy | Up to 0.10 lost |
| Mistake | Up to 0.20 lost |
| Miss | The opponent's mistake gave an advantage, and it was let go |
| Blunder | More than 0.20 lost |

The limits are [published ones](CREDITS.md) that many players know. There are none for Brilliant, Great, Miss, Tricky and
Forced: those are this app's own reading of the idea.

Points rise more slowly for weaker players, as an advantage is worth less to them: the same slip can be a mistake at 700
and a blunder at 1700. The analysis board, which knows no ratings, uses a curve near the slower end.

The rules are held against Chess.com's own verdicts on 136 moves of one video and on one rated game
(`VerdictsTest`). Which moves are brilliant or book agrees on all of them. About three quarters of all verdicts agree;
the rest are mostly one step apart, as Chess.com's engine scores the positions a little differently.

## Accuracy and rating

Accuracy was fitted to 154 public games with a published accuracy, and is 3.7 points off on average. The game rating is a
rough estimate: enjoy it, don't frame it.

## How a game ends

The engine is given the whole game, not just the position, so it sees a draw by repetition coming. A game ends by
checkmate, stalemate, the third repetition, 50 moves without a capture or pawn move, or insufficient material.
