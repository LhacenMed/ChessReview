package com.lhacenmed.chessreview.analysis

import com.lhacenmed.chessreview.chess.GameMemory
import com.lhacenmed.chessreview.chess.Position
import com.lhacenmed.chessreview.chess.PositionError
import com.lhacenmed.chessreview.chess.build
import com.lhacenmed.chessreview.chess.lastMoverIsWhite

/** What the screen showed when the floating button was tapped, and the user's corrections of it. */
data class Capture(
    val symbols: List<Char?>, // 64, row by row from the top-left of the screen
    val highlighted: List<Boolean>,
    val labelsFlipped: Boolean?, // what the coordinates said: true for black at the bottom, null if none
    val side: Char? = null, // 'w' or 'b' if the user set the side to move
    val castling: String? = null, // null: automatic, else the rights the user set
    val enPassant: String? = null, // null: automatic, "" none, else the square the user set
    val custom: Boolean = false, // set up by hand, not read: its squares stay put when the board turns
)

/** A capture as a position. sideAssumed: no highlighted last move told the side to move. */
data class Resolved(val side: Char, val sideAssumed: Boolean, val position: Position?, val error: String?)

/** The capture as a legal position, with `bottom` the colour at the bottom, and `earlier` the memory of the capture
 *  before it, which only counts if this one continues the same game. */
fun resolve(capture: Capture, bottom: Char, earlier: GameMemory?): Resolved {
    val whiteMoved = lastMoverIsWhite(capture.symbols, capture.highlighted)
    val side = capture.side ?: whiteMoved?.let { if (it) 'b' else 'w' } ?: bottom // no highlight: the player at the bottom
    val sideAssumed = capture.side == null && whiteMoved == null
    return try {
        val position = build(capture.symbols, capture.highlighted, bottom == 'b', side == 'w', capture.castling,
            capture.enPassant, earlier)
        Resolved(side, sideAssumed, position, null)
    } catch (error: PositionError) {
        Resolved(side, sideAssumed, null, error.message)
    }
}
