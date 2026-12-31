package com.lhacenmed.chessreview.ui.analysis

import androidx.compose.foundation.Canvas
import com.lhacenmed.chessreview.ui.board.spring
import com.lhacenmed.chessreview.ui.board.mix
import com.lhacenmed.chessreview.ui.board.easeOut
import com.lhacenmed.chessreview.ui.board.easeInOut
import com.lhacenmed.chessreview.ui.board.Motion
import com.lhacenmed.chessreview.ui.board.Held
import com.lhacenmed.chessreview.ui.board.HELD_SCALE
import com.lhacenmed.chessreview.ui.board.Flight
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette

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
 * A pasted FEN is put on the board; a PGN is a whole game, for `importGame` to open; it throws IllegalArgumentException if that cannot be read.
 * `done` gets the board by square (a1 = 0), the side to move and whether Black is at the bottom, and answers why it is not legal, or null.
 */
@Composable
fun SetupScreen(fen: String, flippedAtFirst: Boolean, settings: Settings, done: (List<Char?>, Char, Boolean) -> String?, importGame: suspend (String) -> Unit, back: () -> Unit) {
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
    fun Problem() = Text(error ?: "", style = Type.caption, color = Danger, textAlign = TextAlign.Center, minLines = 2, maxLines = 2,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) // as high with or without one, for the board to stay put
    @Composable
    fun Bar() = ControlBar(Modifier.padding(horizontal = 8.dp).padding(bottom = 8.dp)) {
        BarItem(R.drawable.ic_options, "Options") { options = true }
        BarItem(R.drawable.ic_flip, "Flip") { flipped = !flipped }
        BarItem(R.drawable.ic_done, "OK") {
            error = done(parsePlacement(board).toList(), toMove, flipped)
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
        "Paste PGN or FEN" to { importing = true },
    ))
    if (importing) {
        PasteDialog({ importing = false }) { text ->
            val fields = text.trim().split(Regex("\\s+"))
            val fen = runCatching { placement(parsePlacement(fields[0])) }.getOrNull()
            if (fen == null) { importGame(text); null }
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
    var over by remember { mutableStateOf<Int?>(null) } // the square it is held over
    // The board's own way of moving pieces: held, one follows the finger and swings; let go, it springs into its square.
    val motion = remember { Motion() }
    val sideways = if (flipped) -1 else 1
    var gone by remember { mutableStateOf(emptyList<Gone>()) }
    val last = remember { arrayOf(board) }
    val left = remember { arrayOfNulls<Int>(1) } // the square a piece was just taken from by hand: it is not gone, but elsewhere
    val came = remember { FloatArray(64) { -SPAWN } } // when each piece was put on its square
    val changed = remember(board.asList()) { // however it changed: by hand, or as a whole
        val before = last[0]
        last[0] = board
        for (square in 0 until 64) if (before[square] != board[square]) {
            val moved = motion.flights.any { it.to == square && motion.now - it.began < it.lasts }
            if (board[square] != null && !moved) came[square] = motion.now
            before[square]?.takeIf { square != left[0] }?.let { gone = gone + Gone(it, squareTopLeft(square, false, 1f), motion.now) }
        }
        left[0] = null
        motion.lasting(SPAWN)
        motion.now
    }
    // One clock for all of it, which nothing that happens meanwhile starts anew. It runs from the first touch, so that a piece
    // answers the finger at once, until the last piece is at rest.
    var stirred by remember { mutableIntStateOf(0) }
    LaunchedEffect(changed) { stirred++ }
    val turned by rememberUpdatedState(sideways)
    LaunchedEffect(Unit) {
        snapshotFlow { stirred }.collect {
            motion.run { turned }
            gone = emptyList()
        }
    }

    // Turned around with a piece in hand, the gesture is over: the piece stays where it was.
    LaunchedEffect(flipped, wide) { motion.endless = false; motion.held = null; dragged = null; dragFrom = null; over = null }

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
                    motion.endless = lifted != null
                    stirred++
                    // Places as squareTopLeft gives them for a board that is not turned around, in squares.
                    fun placeOf(at: Offset) = (at / side - Offset(0.5f, 0.5f)).let { if (flipped) Offset(7 - it.x, 7 - it.y) else it }
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (lifted != null && !dragging &&
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            dragging = true
                            // It comes from where it stands to under the finger, rather than jump there.
                            val corner = Offset((down.position.x / side).toInt() + 0.5f, (down.position.y / side).toInt() + 0.5f) * side
                            motion.held = Held(placeOf(corner))
                            dragged = lifted
                            dragFrom = square
                        }
                        if (dragging) {
                            motion.held?.finger = placeOf(change.position)
                            over = squareAt(change.position, flipped, side)
                            change.consume()
                        }
                    }
                    motion.endless = false
                    val held = motion.held
                    val target = over
                    motion.held = null
                    dragged = null
                    dragFrom = null
                    over = null
                    when {
                        dragging && held != null -> {
                            val piece = lifted!!
                            val to = if (target == null || fits(piece, target)) target else square // it cannot stand there: back where it was
                            if (to != null) motion.fly(listOf(Flight(held.at, to, motion.now, lean = held.angle))) { true }
                            else { motion.lasting(SPAWN); gone = gone + Gone(piece, held.at, motion.now, HELD_SCALE) } // off the board: taken off
                            left[0] = square.takeIf { it != to }
                            changeNow { edit ->
                                if (square != null) edit[square] = null
                                if (to != null) edit[to] = piece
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
        fun place(at: Offset) = (if (flipped) Offset(7 - at.x, 7 - at.y) else at) * side
        fun draw(piece: Char, at: Offset, size: Float, angle: Float = 0f, alpha: Float = 1f, pivot: Float = 0.5f) {
            val corner = place(at)
            withTransform({
                val middle = corner + Offset(side / 2, side * pivot)
                rotate(angle, middle)
                scale(size, size, middle)
            }) { drawPiece(look.pieces.getValue(piece), corner, side, alpha) }
        }
        val inHand = dragged
        val overNow = over
        if (inHand != null && overNow != null) // where it would go, or that it cannot
            drawRect((if (fits(inHand, overNow)) look.theme.highlight else Danger).copy(alpha = 0.6f), squareTopLeft(overNow, flipped, side), squareSize)
        val now = motion.now
        for (one in gone) {
            val t = ((now - one.began) / GONE).coerceIn(0f, 1f)
            if (t < 1) draw(one.piece, one.at, one.size * (1 - 0.6f * easeInOut(t)), alpha = 1 - t)
        }
        val flights = motion.flights.filter { now - it.began < it.lasts }.associateBy { it.to }
        for (square in (0 until 64).sortedBy { it in flights }) { // what still moves goes over the others
            val piece = board[square] ?: continue
            if (square == dragFrom) continue
            val flight = flights[square]
            if (flight != null) flight.pose(now - flight.began, sideways).let { draw(piece, it.at, it.scale, it.angle, pivot = it.pivot) }
            else draw(piece, squareTopLeft(square, false, 1f), mix(0.5f, 1f, spring(now - came[square], 0.7f, 900f)), alpha = ((now - came[square]) / 80f).coerceIn(0f, 1f))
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
        val held = motion.held
        // Under the finger; off the board it is paler, as letting go there takes it off.
        if (inHand != null && held != null) draw(inHand, held.at, mix(1f, HELD_SCALE, easeOut((held.clock / 120f).coerceIn(0f, 1f))), held.angle, if (over == null && dragFrom != null) 0.6f else 1f, 0f)
    }
}

/** A piece that was taken off, shrinking away from where it was. */
private class Gone(val piece: Char, val at: Offset, val began: Float, val size: Float = 1f)

// In milliseconds.
private const val SPAWN = 450f // for a piece put down to settle
private const val GONE = 180f
