package com.lhacenmed.chessreview.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.chess.placement
import kotlin.math.roundToInt

// Not letters: B, N, P, ... are pieces in a FEN.
private const val WHITE_TURN = '+' // white to move
private const val BLACK_TURN = '-' // black to move
private const val NONE = ' ' // no piece picked: pieces are dragged
private val TURN_GREY = Color(0xFF666666)
private val PALETTE = listOf("PNBRQK", "pnbrqk") // under the board, one row per colour; whose turn in the last column

/** The palette item in column `col` of palette row `row` (0 white, 1 black), or null for the empty column. */
private fun paletteItem(col: Int, row: Int): Char? = when (col) {
    in 0..5 -> PALETTE[row][col]
    7 -> if (row == 0) WHITE_TURN else BLACK_TURN
    else -> null
}

/**
 * Setting up a position by hand: the board starts as `fen`, and pieces are dragged onto it from the two rows under
 * it, as many as wanted, or placed by picking one and tapping squares. A piece dragged off the board is taken off.
 * The last column says whose turn it is, white's row for white.
 * `done` gets the board by square (a1 = 0) and the side to move, and answers why it is not legal, or null.
 */
@Composable
fun SetupScreen(fen: String, flippedAtFirst: Boolean, done: (List<Char?>, Char) -> String?, back: () -> Unit) {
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

    Column(Modifier.fillMaxSize().background(Background).safeDrawingPadding()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
            IconButton(onClick = back, Modifier.align(Alignment.CenterStart)) {
                Icon(painterResource(R.drawable.ic_back), "Back", tint = TextSecondary)
            }
            Text("Custom Setup", fontSize = 17.sp, color = TextPrimary, modifier = Modifier.align(Alignment.Center))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SetupBoard(parsePlacement(board), flipped, toMove, tool, { item ->
                    when (item) {
                        WHITE_TURN -> toMove = 'w'
                        BLACK_TURN -> toMove = 'b'
                        else -> tool = if (tool == item) NONE else item // a second tap puts it back
                    }
                }, ::change)
                Text(error ?: "", fontSize = 13.sp, color = Danger, modifier = Modifier.padding(16.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            BarItem(R.drawable.ic_options, "Options", Modifier.weight(1f)) { options = true }
            BarItem(R.drawable.ic_flip, "Flip", Modifier.weight(1f)) { flipped = !flipped }
            BarItem(R.drawable.ic_done, "OK", Modifier.weight(1f)) {
                error = done(parsePlacement(board).toList(), toMove)
            }
        }
    }

    if (options) {
        Dialog(onDismissRequest = { options = false }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Raised).padding(vertical = 8.dp)) {
                @Composable
                fun Item(label: String, action: () -> Unit) {
                    Text(label, fontSize = 16.sp, color = TextPrimary, modifier = Modifier.fillMaxWidth()
                        .clickable { options = false; action() }.padding(horizontal = 24.dp, vertical = 18.dp))
                }
                Item("Reset Board") { board = START_FEN.substringBefore(' '); toMove = 'w'; error = null }
                Item("Clear Board") { change { it.fill(null) } }
                Item("Import FEN") { importing = true }
            }
        }
    }
    if (importing) {
        ImportFen({ importing = false }) { placementText, side ->
            board = placementText
            side?.let { toMove = it }
            error = null
            importing = false
        }
    }
}

/** The board and the palette under it, on one grid of squares: 8 rows of board, then a row per colour. */
@Composable
private fun SetupBoard(board: Array<Char?>, flipped: Boolean, toMove: Char, tool: Char, pick: (Char) -> Unit,
                       change: ((Array<Char?>) -> Unit) -> Unit) {
    // The gesture outlives a composition: it reads these, not the values it started with.
    val boardNow by rememberUpdatedState(board)
    val toolNow by rememberUpdatedState(tool)
    val pickNow by rememberUpdatedState(pick)
    val changeNow by rememberUpdatedState(change)
    val images = pieceImages()
    val turn = painterResource(R.drawable.ic_turn)
    val measurer = rememberTextMeasurer()
    var dragged by remember { mutableStateOf<Char?>(null) }
    var dragFrom by remember { mutableStateOf<Int?>(null) } // the board square it was lifted from, null from the palette
    var dragAt by remember { mutableStateOf<Offset?>(null) }

    /** No pawn can stand on the first or last rank. */
    fun fits(piece: Char, square: Int) = piece !in "Pp" || square / 8 in 1..6
    fun put(piece: Char, square: Int, board: Array<Char?>) { if (fits(piece, square)) board[square] = piece }

    Canvas(
        Modifier.fillMaxWidth().aspectRatio(8f / 10f).semantics { contentDescription = "Board to set up" }
            .pointerInput(flipped) {
                val side = size.width / 8f
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val square = squareAt(down.position, flipped, side)
                    val col = (down.position.x / side).toInt().coerceIn(0, 7)
                    val item = if (square == null) paletteItem(col, (down.position.y / side).toInt() - 8) else null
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
        val side = size.width / 8
        val squareSize = Size(side, side)
        fun drawPiece(piece: Char, at: Offset) = drawImage(images.getValue(piece),
            dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()), dstSize = IntSize(side.roundToInt(), side.roundToInt()))
        fun drawIcon(icon: Painter, at: Offset, tint: Color) = translate(at.x + side * 0.08f, at.y + side * 0.08f) {
            with(icon) { draw(Size(side * 0.84f, side * 0.84f), colorFilter = ColorFilter.tint(tint)) }
        }

        for (square in 0 until 64) drawRect(if (isLight(square)) LightSquare else DarkSquare, squareTopLeft(square, flipped, side), squareSize)
        drawCoordinates(flipped, side, measurer)
        for (square in 0 until 64) {
            val piece = board[square] ?: continue
            if (square == dragFrom) continue
            drawPiece(piece, squareTopLeft(square, flipped, side))
        }
        for (row in 0..1) for (col in 0..7) {
            val item = paletteItem(col, row) ?: continue
            val at = Offset(col * side, (8 + row) * side)
            when (item) {
                // As in the design: the side to move's in white, the other in grey.
                WHITE_TURN -> drawIcon(turn, at, if (toMove == 'w') Color.White else TURN_GREY)
                BLACK_TURN -> drawIcon(turn, at, if (toMove == 'b') Color.White else TURN_GREY)
                else -> {
                    if (item == tool) drawRoundRect(Raised, at, squareSize, CornerRadius(side * 0.12f)) // picked
                    drawPiece(item, at)
                }
            }
            if (item == WHITE_TURN && toMove == 'w' || item == BLACK_TURN && toMove == 'b') { // amber chevron: whose turn
                val mid = at.y + side / 2
                val x = at.x - side * 0.2f // in the empty column before it
                drawPath(Path().apply {
                    moveTo(x, mid - side * 0.12f); lineTo(x + side * 0.1f, mid); lineTo(x, mid + side * 0.12f)
                }, Accent, style = Stroke(side * 0.05f, cap = StrokeCap.Round))
            }
        }
        val piece = dragged
        val at = dragAt
        if (piece != null && at != null) drawPiece(piece, Offset(at.x - side / 2, at.y - side / 2)) // under the finger
    }
}

@Composable
private fun BarItem(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(painterResource(icon), null, tint = TextSecondary)
        Text(label, fontSize = 13.sp, color = TextSecondary)
    }
}

/** Asks for a FEN; `import` gets its piece placement and side to move (null if it gave none). */
@Composable
private fun ImportFen(dismiss: () -> Unit, import: (String, Char?) -> Unit) {
    var text by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = dismiss) {
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Raised).padding(20.dp)) {
            Text("Import FEN", fontSize = 16.sp, color = TextPrimary)
            OutlinedTextField(text, { text = it; invalid = false }, Modifier.fillMaxWidth().padding(top = 12.dp),
                placeholder = { Text("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w") }, isError = invalid,
                supportingText = if (invalid) ({ Text("Not a FEN") }) else null, singleLine = true)
            Row(Modifier.align(Alignment.End).padding(top = 8.dp)) {
                TextButton(onClick = dismiss) { Text("Cancel") }
                TextButton(onClick = {
                    val fields = text.trim().split(Regex("\\s+"))
                    val placementText = runCatching { placement(parsePlacement(fields[0])) }.getOrNull()
                    val side = fields.getOrNull(1)?.takeIf { it == "w" || it == "b" }?.first()
                    if (placementText == null) invalid = true else import(placementText, side)
                }) { Text("Import") }
            }
        }
    }
}
