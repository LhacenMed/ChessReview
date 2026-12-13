package com.lhacenmed.chessreview.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.chess.squareName
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

private val PIECES = mapOf(
    'K' to R.drawable.piece_wk, 'Q' to R.drawable.piece_wq, 'R' to R.drawable.piece_wr,
    'B' to R.drawable.piece_wb, 'N' to R.drawable.piece_wn, 'P' to R.drawable.piece_wp,
    'k' to R.drawable.piece_bk, 'q' to R.drawable.piece_bq, 'r' to R.drawable.piece_br,
    'b' to R.drawable.piece_bb, 'n' to R.drawable.piece_bn, 'p' to R.drawable.piece_bp,
)
private val CHECK = Color(0xFFE5675C)

/** The piece images by FEN letter. */
@Composable
fun pieceImages(): Map<Char, ImageBitmap> = PIECES.mapValues { ImageBitmap.imageResource(it.value) }

fun isLight(square: Int) = (square % 8 + square / 8) % 2 == 1

/** Where `square` is drawn: its top-left corner, with squares `side` wide. */
fun squareTopLeft(square: Int, flipped: Boolean, side: Float): Offset {
    val col = if (flipped) 7 - square % 8 else square % 8
    val row = if (flipped) square / 8 else 7 - square / 8
    return Offset(col * side, row * side)
}

/** The square under `at`, or null off the board. */
fun squareAt(at: Offset, flipped: Boolean, side: Float): Int? {
    if (at.x < 0 || at.y < 0) return null
    val col = (at.x / side).toInt()
    val row = (at.y / side).toInt()
    if (col !in 0..7 || row !in 0..7) return null
    return if (flipped) (7 - col) + 8 * row else col + 8 * (7 - row)
}

/** Rank numbers in the top-left of the left column and file letters in the bottom-right of the bottom row, turned
 *  with the board, each in the other square colour. */
fun DrawScope.drawCoordinates(flipped: Boolean, side: Float, measurer: TextMeasurer) {
    val style = TextStyle(fontSize = (side * 0.2f).toSp(), fontWeight = FontWeight.SemiBold)
    val pad = side * 0.05f
    for (i in 0 until 8) {
        val leftSquare = if (flipped) 7 + 8 * i else 8 * (7 - i) // the left column, row i from the top
        val rank = measurer.measure("${leftSquare / 8 + 1}", style)
        drawText(rank, if (isLight(leftSquare)) DarkSquare else LightSquare, Offset(pad, i * side + pad))
        val bottomSquare = if (flipped) 63 - i else i // the bottom row, column i from the left
        val file = measurer.measure("${'a' + bottomSquare % 8}", style)
        drawText(file, if (isLight(bottomSquare)) DarkSquare else LightSquare,
            Offset((i + 1) * side - file.size.width - pad, 8 * side - file.size.height - pad / 2))
    }
}

/**
 * The position in `fen`, with `flipped` putting black at the bottom. Pieces of the side to move are moved by tapping
 * them and then a square, or by dragging; only `legalMoves` (UCI) are played, a promotion asks for the piece first.
 * `marked`: the last move's squares; `arrow`: a move (UCI) to draw.
 */
@Composable
fun ChessBoard(
    fen: String, flipped: Boolean, marked: Set<Int>, check: Boolean, legalMoves: List<String>, arrow: String?,
    onMove: (String) -> Unit, modifier: Modifier = Modifier,
) {
    val images = pieceImages()
    val measurer = rememberTextMeasurer()
    val board = remember(fen) { parsePlacement(fen.substringBefore(' ')) }
    val white = fen.split(' ')[1] == "w"
    var selected by remember(fen) { mutableStateOf<Int?>(null) }
    var dragAt by remember(fen) { mutableStateOf<Offset?>(null) }
    var promotions by remember(fen) { mutableStateOf<List<String>>(emptyList()) }

    fun movesFrom(square: Int) = legalMoves.filter { it.startsWith(squareName(square)) }
    /** Plays from -> to if legal; false if it is not a move. */
    fun tryMove(from: Int, to: Int): Boolean {
        val candidates = legalMoves.filter { it.startsWith(squareName(from) + squareName(to)) }
        when {
            candidates.size == 1 -> onMove(candidates[0])
            candidates.size > 1 -> promotions = candidates
        }
        return candidates.isNotEmpty()
    }

    val description = "Board, ${if (white) "white" else "black"} to move"
    Canvas(
        modifier.semantics { contentDescription = description }.pointerInput(fen, flipped, legalMoves) {
            val side = size.width / 8f
            fun squareAt(at: Offset) = squareAt(at, flipped, side)
            awaitEachGesture {
                val down = awaitFirstDown()
                val square = squareAt(down.position) ?: return@awaitEachGesture
                val before = selected
                if (before != null && before != square && tryMove(before, square)) {
                    selected = null
                    return@awaitEachGesture
                }
                if (movesFrom(square).isEmpty()) {
                    selected = null
                    return@awaitEachGesture
                }
                selected = square
                var dragging = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (!dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                    if (dragging) {
                        dragAt = change.position
                        change.consume()
                    }
                }
                val end = dragAt
                dragAt = null
                if (dragging && end != null) {
                    val target = squareAt(end)
                    if (target != null && target != square && tryMove(square, target)) selected = null
                } else if (before == square) {
                    selected = null // a second tap puts it down
                }
            }
        },
    ) {
        val side = size.width / 8
        fun topLeft(square: Int) = squareTopLeft(square, flipped, side)
        val squareSize = Size(side, side)
        val targets = selected?.let { from -> movesFrom(from).map { (it[2] - 'a') + (it[3] - '1') * 8 }.toSet() }.orEmpty()
        for (square in 0 until 64) {
            val at = topLeft(square)
            drawRect(if (isLight(square)) LightSquare else DarkSquare, at, squareSize)
            if (square in marked) drawRect(Accent.copy(alpha = 0.35f), at, squareSize)
            if (square == selected) drawRect(Accent.copy(alpha = 0.5f), at, squareSize)
            if (check && board[square] == (if (white) 'K' else 'k')) drawRect(CHECK.copy(alpha = 0.55f), at, squareSize)
        }
        drawCoordinates(flipped, side, measurer)
        for (square in 0 until 64) {
            val piece = board[square] ?: continue
            if (square == selected && dragAt != null) continue
            val at = topLeft(square)
            drawImage(images.getValue(piece), dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()),
                dstSize = IntSize(side.roundToInt(), side.roundToInt()))
        }
        for (square in targets) {
            val center = topLeft(square) + Offset(side / 2, side / 2)
            if (board[square] == null) drawCircle(Color.Black.copy(alpha = 0.22f), side * 0.15f, center)
            else drawCircle(Color.Black.copy(alpha = 0.22f), side * 0.46f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(side * 0.08f))
        }
        arrow?.let { move ->
            val center = { name: String -> topLeft((name[0] - 'a') + (name[1] - '1') * 8) + Offset(side / 2, side / 2) }
            val (start, end) = center(move.substring(0, 2)) to center(move.substring(2, 4))
            val angle = atan2(end.y - start.y, end.x - start.x)
            val head = side * 0.42f
            val shaftEnd = Offset(end.x - cos(angle) * head * 0.8f, end.y - sin(angle) * head * 0.8f)
            val color = Accent.copy(alpha = 0.85f)
            drawLine(color, start, shaftEnd, strokeWidth = side * 0.16f, cap = StrokeCap.Round)
            val wing = { turn: Float -> Offset(end.x - cos(angle + turn) * head, end.y - sin(angle + turn) * head) }
            drawPath(Path().apply {
                moveTo(end.x, end.y)
                wing(0.5f).let { lineTo(it.x, it.y) }
                wing(-0.5f).let { lineTo(it.x, it.y) }
                close()
            }, color)
        }
        val dragged = selected?.let { board[it] }
        val at = dragAt
        if (dragged != null && at != null) { // under the finger, at its own size
            drawImage(images.getValue(dragged), dstOffset = IntOffset((at.x - side / 2).roundToInt(), (at.y - side / 2).roundToInt()),
                dstSize = IntSize(side.roundToInt(), side.roundToInt()))
        }
    }

    if (promotions.isNotEmpty()) {
        Dialog(onDismissRequest = { promotions = emptyList() }) {
            Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Surface).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Promote to", color = TextPrimary, fontSize = 15.sp)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (move in promotions.sortedBy { "qrbn".indexOf(it[4]) }) {
                        val piece = if (white) move[4].uppercaseChar() else move[4]
                        Image(images.getValue(piece), contentDescription = "Promote to ${pieceName(move[4])}",
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Raised)
                                .clickable { promotions = emptyList(); onMove(move) })
                    }
                }
                TextButton(onClick = { promotions = emptyList() }, modifier = Modifier.padding(top = 4.dp)) { Text("Cancel") }
            }
        }
    }
}

private fun pieceName(letter: Char) = when (letter) { 'q' -> "queen"; 'r' -> "rook"; 'b' -> "bishop"; else -> "knight" }

/** White's share of the bar: 1 is winning for white. As on the desktop page. */
fun whiteShare(score: String?): Float? = when {
    score == null -> null
    score == "1-0" -> 1f
    score == "0-1" -> 0f
    score == "1/2-1/2" -> 0.5f
    score.startsWith("#-") -> 0f
    score.startsWith("#") -> 1f
    else -> score.toFloatOrNull()?.let { 0.5f + 0.5f * tanh(it / 4f) }
}

/** The score as the bar shows it: 1.4, M3, ½. */
fun barScore(score: String): String = when {
    score == "1/2-1/2" -> "½"
    score.matches(Regex("\\d-\\d")) -> score
    score.startsWith("#") -> "M${abs(score.drop(1).toInt())}"
    else -> abs(score.toFloat()).let { if (it >= 10) "%.0f".format(it) else "%.1f".format(it) }
}

/** The evaluation bar beside the board: white's part grows from white's side. score: null while thinking. */
@Composable
fun EvalBar(score: String?, flipped: Boolean, modifier: Modifier = Modifier) {
    val share by animateFloatAsState(whiteShare(score) ?: 0.5f, label = "evaluation")
    val whiteAhead = share >= 0.5f
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF2A2A2C))
        .semantics { contentDescription = score?.let { "Evaluation $it" } ?: "No evaluation yet" }) {
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            val whiteHeight = size.height * share
            drawRect(Color(0xFFEDEDEF), Offset(0f, if (flipped) 0f else size.height - whiteHeight), Size(size.width, whiteHeight))
        }
        if (score != null) {
            val atBottom = whiteAhead != flipped
            Text(barScore(score), fontSize = 8.sp, color = if (whiteAhead) Color(0xFF141415) else Color(0xFFEDEDEF),
                modifier = Modifier.align(if (atBottom) Alignment.BottomCenter else Alignment.TopCenter).padding(vertical = 3.dp))
        }
    }
}
