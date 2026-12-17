package com.lhacenmed.chessreview.ui.analysis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.chess.placement
import com.lhacenmed.chessreview.look.BoardLook
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.ui.board.drawCoordinates
import com.lhacenmed.chessreview.ui.board.drawPiece
import com.lhacenmed.chessreview.ui.board.drawSquares
import com.lhacenmed.chessreview.ui.board.squareAt
import com.lhacenmed.chessreview.ui.board.squareTopLeft
import com.lhacenmed.chessreview.ui.design.BarItem
import com.lhacenmed.chessreview.ui.design.ControlBar
import com.lhacenmed.chessreview.ui.design.Danger
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Ink
import com.lhacenmed.chessreview.ui.design.Menu
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.home.ImportDialog
import com.lhacenmed.chessreview.ui.home.importProblem

// Not letters: B, N, P, ... are pieces in a FEN.
private const val WHITE_TURN = '+' // white to move
private const val BLACK_TURN = '-' // black to move
private const val NONE = ' ' // no piece picked: pieces are dragged
private val TURN_GREY = Color(0xFF666666)
private val PALETTE = listOf("PNBRQK", "pnbrqk") // one line per colour; whose turn in the last place

/** The palette item at `place` (0..7) of line `line` (0 white, 1 black), or null for the empty place. */
private fun paletteItem(place: Int, line: Int): Char? = when (place) {
    in 0..5 -> PALETTE[line][place]
    7 -> if (line == 0) WHITE_TURN else BLACK_TURN
    else -> null
}

/** The palette item under `at`, a point off the board: the lines are rows under it, or columns beside it if `wide`. */
internal fun paletteItemAt(at: Offset, side: Float, wide: Boolean): Char? {
    val (along, across) = if (wide) at.y to at.x else at.x to at.y
    // Coerced: the size is rounded to whole pixels, so the last one can be just past the grid.
    return paletteItem((along / side).toInt().coerceIn(0, 7), (across / side).toInt().coerceIn(8, 9) - 8)
}

/**
 * Setting up a position by hand: the board starts as `fen`, and pieces are dragged onto it from the two rows under
 * it (beside it in a window wider than tall), as many as wanted, or placed by picking one and tapping squares. A piece dragged off the board is taken off.
 * The last place says whose turn it is, white's line for white.
 * A pasted FEN is put on the board; a PGN is a whole game, for `importGame` to open.
 * `done` gets the board by square (a1 = 0) and the side to move, and answers why it is not legal, or null.
 */
@Composable
fun SetupScreen(fen: String, flippedAtFirst: Boolean, settings: Settings, done: (List<Char?>, Char) -> String?, importGame: suspend (String) -> Unit, back: () -> Unit) {
    val look = rememberBoardLook(settings)
    var board by rememberSaveable { mutableStateOf(fen.substringBefore(' ')) } // the placement, to survive rotation
    val side = fen.split(' ').getOrNull(1)?.firstOrNull() ?: 'w'
    var toMove by rememberSaveable { mutableStateOf(side) }
    var flipped by rememberSaveable { mutableStateOf(flippedAtFirst) }
    var tool by rememberSaveable { mutableStateOf(NONE) } // the piece a tap puts down
    var options by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun change(edit: (Array<Char?>) -> Unit) {
        board = placement(parsePlacement(board).also(edit))
        error = null
    }

    @Composable
    fun BoardAndPalette(wide: Boolean, modifier: Modifier = Modifier) =
        SetupBoard(parsePlacement(board), look, flipped, toMove, tool, wide, { item ->
            when (item) {
                WHITE_TURN -> toMove = 'w'
                BLACK_TURN -> toMove = 'b'
                else -> tool = if (tool == item) NONE else item // a second tap puts it back
            }
        }, ::change, modifier)
    @Composable
    fun Problem() = Text(error ?: "", fontSize = 13.sp, color = Danger, textAlign = TextAlign.Center, minLines = 2, maxLines = 2,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) // as high with or without one, for the board to stay put
    @Composable
    fun Bar() = ControlBar(Modifier.padding(horizontal = 8.dp).padding(bottom = 8.dp)) {
        BarItem(R.drawable.ic_options, "Options") { options = true }
        BarItem(R.drawable.ic_flip, "Flip") { flipped = !flipped }
        BarItem(R.drawable.ic_done, "OK") {
            error = done(parsePlacement(board).toList(), toMove)
        }
    }

    Screen { BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { BoardAndPalette(wide = true) }
            Column(Modifier.width(220.dp).fillMaxHeight()) {
                TopBar("Custom Setup", back)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Problem() }
                Bar()
            }
        } else Column(Modifier.fillMaxSize()) {
            TopBar("Custom Setup", back)
            Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                BoardAndPalette(wide = false, Modifier.weight(1f, fill = false)) // gets what the text leaves
                Problem()
            }
            Bar()
        }
    } }

    if (options) Menu({ options = false }, listOf(
        "Reset Board" to { board = START_FEN.substringBefore(' '); toMove = 'w'; error = null },
        "Clear Board" to { change { it.fill(null) } },
        "Import FEN or PGN" to { importing = true },
    ))
    if (importing) {
        ImportDialog("Import FEN or PGN", { importing = false }) { text ->
            val fields = text.trim().split(Regex("\\s+"))
            val fen = runCatching { placement(parsePlacement(fields[0])) }.getOrNull()
            if (fen == null) importProblem { importGame(text) }
            else {
                board = fen
                fields.getOrNull(1)?.takeIf { it == "w" || it == "b" }?.let { toMove = it.first() }
                error = null
                importing = false
                null
            }
        }
    }
}

/** The board and the palette on one grid of squares, as large as fits: 8 rows of board, then a row per colour; if
 *  `wide`, 8 columns of board, then a column per colour. */
@Composable
private fun SetupBoard(board: Array<Char?>, look: BoardLook, flipped: Boolean, toMove: Char, tool: Char, wide: Boolean, pick: (Char) -> Unit,
                       change: ((Array<Char?>) -> Unit) -> Unit, modifier: Modifier = Modifier) {
    // The gesture outlives a composition: it reads these, not the values it started with.
    val boardNow by rememberUpdatedState(board)
    val toolNow by rememberUpdatedState(tool)
    val pickNow by rememberUpdatedState(pick)
    val changeNow by rememberUpdatedState(change)
    val columns = if (wide) 10 else 8
    val picked = palette.selected
    val turnTint = if (palette.light) Ink else Color.White
    val turn = painterResource(R.drawable.ic_turn)
    val measurer = rememberTextMeasurer()
    var dragged by remember { mutableStateOf<Char?>(null) }
    var dragFrom by remember { mutableStateOf<Int?>(null) } // the board square it was lifted from, null from the palette
    var dragAt by remember { mutableStateOf<Offset?>(null) }

    /** No pawn can stand on the first or last rank. */
    fun fits(piece: Char, square: Int) = piece !in "Pp" || square / 8 in 1..6
    fun put(piece: Char, square: Int, board: Array<Char?>) { if (fits(piece, square)) board[square] = piece }

    Canvas(
        // No fillMaxWidth: a fixed width keeps aspectRatio from shrinking to the height there is.
        modifier.aspectRatio(columns / (18f - columns)).semantics { contentDescription = "Board to set up" }
            .pointerInput(flipped, wide) {
                awaitEachGesture {
                    val side = size.width / columns.toFloat() // read per gesture: the window can be resized
                    val down = awaitFirstDown()
                    val square = squareAt(down.position, flipped, side)
                    val item = if (square == null) paletteItemAt(down.position, side, wide) else null
                    val lifted = when {
                        square != null -> boardNow[square]
                        item != null && item != WHITE_TURN && item != BLACK_TURN -> item
                        else -> null
                    }
                    var dragging = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (lifted != null && !dragging &&
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            dragging = true
                            dragged = lifted
                            dragFrom = square
                        }
                        if (dragging) {
                            dragAt = change.position
                            change.consume()
                        }
                    }
                    val end = dragAt
                    dragged = null
                    dragFrom = null
                    dragAt = null
                    when {
                        dragging && end != null -> changeNow { edit ->
                            val target = squareAt(end, flipped, side)
                            if (target == null || fits(lifted!!, target)) { // else it stays where it was
                                if (square != null) edit[square] = null // dropped off the board: taken off
                                if (target != null) edit[target] = lifted
                            }
                        }
                        item != null -> pickNow(item)
                        square == null -> {}
                        toolNow != NONE -> changeNow { edit -> if (edit[square] == toolNow) edit[square] = null else put(toolNow, square, edit) }
                    }
                }
            },
    ) {
        val side = size.width / columns
        val squareSize = Size(side, side)
        fun drawPiece(piece: Char, at: Offset) = drawPiece(look.pieces.getValue(piece), at, side)
        fun drawIcon(icon: Painter, at: Offset, tint: Color) = translate(at.x + side * 0.08f, at.y + side * 0.08f) {
            with(icon) { draw(Size(side * 0.84f, side * 0.84f), colorFilter = ColorFilter.tint(tint)) }
        }

        drawSquares(look.theme, side)
        if (look.coordinates) drawCoordinates(look.theme, flipped, side, measurer)
        for (square in 0 until 64) {
            val piece = board[square] ?: continue
            if (square == dragFrom) continue
            drawPiece(piece, squareTopLeft(square, flipped, side))
        }
        for (line in 0..1) for (place in 0..7) {
            val item = paletteItem(place, line) ?: continue
            val at = if (wide) Offset((8 + line) * side, place * side) else Offset(place * side, (8 + line) * side)
            when (item) {
                // As in the design: the side to move's in white, the other in grey.
                WHITE_TURN -> drawIcon(turn, at, if (toMove == 'w') turnTint else TURN_GREY)
                BLACK_TURN -> drawIcon(turn, at, if (toMove == 'b') turnTint else TURN_GREY)
                else -> {
                    if (item == tool) drawRoundRect(picked, at, squareSize, CornerRadius(side * 0.12f)) // picked
                    drawPiece(item, at)
                }
            }
            if (item == WHITE_TURN && toMove == 'w' || item == BLACK_TURN && toMove == 'b') { // a chevron: whose turn
                // In the empty place before it, pointing at it: from the left, or from above if wide.
                fun point(along: Float, across: Float) =
                    at + if (wide) Offset(across * side, along * side) else Offset(along * side, across * side)
                val (start, tip, end) = listOf(point(-0.2f, 0.38f), point(-0.1f, 0.5f), point(-0.2f, 0.62f))
                drawPath(Path().apply {
                    moveTo(start.x, start.y); lineTo(tip.x, tip.y); lineTo(end.x, end.y)
                }, Green, style = Stroke(side * 0.05f, cap = StrokeCap.Round))
            }
        }
        val piece = dragged
        val at = dragAt
        if (piece != null && at != null) drawPiece(piece, Offset(at.x - side / 2, at.y - side / 2)) // under the finger
    }
}
