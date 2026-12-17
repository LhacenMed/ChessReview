package com.lhacenmed.chessreview.ui.board

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.look.BoardTheme
import com.lhacenmed.chessreview.review.Arrow
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.name
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.WhiteSide
import com.lhacenmed.chessreview.ui.design.color
import com.lhacenmed.chessreview.ui.design.look
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

// What a board is drawn of.

/** A piece on the square whose top left corner is at `at`. One taller than it is wide stands out above it. */
fun DrawScope.drawPiece(image: ImageBitmap, at: Offset, side: Float, alpha: Float = 1f) {
    val height = side * image.height / image.width
    drawImage(image, dstOffset = IntOffset(at.x.roundToInt(), (at.y + side - height).roundToInt()),
        dstSize = IntSize(side.roundToInt(), height.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Medium)
}

/** The empty squares. */
fun DrawScope.drawSquares(theme: BoardTheme, side: Float = size.width / 8) {
    if (theme.image != null) return drawImage(theme.image, dstSize = IntSize((side * 8).roundToInt(), (side * 8).roundToInt()), filterQuality = FilterQuality.Medium)
    for (square in 0 until 64) drawRect(if (isLight(square)) theme.light else theme.dark, squareTopLeft(square, false, side), Size(side, side))
}

/** What is shown on top of a position. squares: tints; badge: a verdict at the corner of a square, or null for one still
 *  being worked out; endings: what the game's end was for the kings on these squares. */
class Marks(val squares: Map<Int, Color> = emptyMap(), val arrows: List<Arrow> = emptyList(), val badge: Pair<Int, MoveClass?>? = null,
            val endings: Map<Int, Ending> = emptyMap())

/** How the game ended for a side. icon: null for the half point of a draw. */
enum class Ending(val label: String, val color: Color, val icon: Int?) {
    WON("Winner", Color(0xFF7EB84B), R.drawable.end_crown),
    MATED("Checkmate", Color(0xFFDE2729), R.drawable.end_mate),
    RESIGNED("Resigned", Color(0xFFDE2729), R.drawable.end_flag),
    OUT_OF_TIME("Timeout", Color(0xFFDE2729), R.drawable.end_clock),
    LEFT("Abandoned", Color(0xFFDE2729), R.drawable.end_flag),
    LOST("Lost", Color(0xFFDE2729), R.drawable.end_flag),
    DREW("Draw", Color(0xFF484843), null),
}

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
fun DrawScope.drawCoordinates(theme: BoardTheme, flipped: Boolean, side: Float, measurer: TextMeasurer) {
    val style = TextStyle(fontSize = (side * 0.2f).toSp(), fontWeight = FontWeight.SemiBold)
    val pad = side * 0.05f
    for (i in 0 until 8) {
        val leftSquare = if (flipped) 7 + 8 * i else 8 * (7 - i) // the left column, row i from the top
        val rank = measurer.measure("${leftSquare / 8 + 1}", style)
        drawText(rank, if (isLight(leftSquare)) theme.dark else theme.light, Offset(pad, i * side + pad / 2))
        val bottomSquare = if (flipped) 7 - i else i // the bottom row, column i from the left
        val corner = if (flipped) bottomSquare + 56 else bottomSquare
        val file = measurer.measure("${'a' + bottomSquare}", style)
        drawText(file, if (isLight(corner)) theme.dark else theme.light,
            Offset((i + 1) * side - file.size.width - pad, 8 * side - file.size.height - pad / 4))
    }
}

/** An arrow as Chess.com draws them: straight, or in an L for a knight, its tip in the middle of the square. */
fun DrawScope.drawArrow(arrow: Arrow, flipped: Boolean, side: Float) {
    val middle = Offset(side / 2, side / 2)
    val start = squareTopLeft(arrow.from, flipped, side) + middle
    val end = squareTopLeft(arrow.to, flipped, side) + middle
    val across = abs(end.x - start.x)
    val down = abs(end.y - start.y)
    val knight = (across - 2 * down).let(::abs) < 1 || (down - 2 * across).let(::abs) < 1
    val corner = if (!knight) null else if (down > across) Offset(start.x, end.y) else Offset(end.x, start.y)
    fun unit(from: Offset, to: Offset) = (to - from).let { it / hypot(it.x, it.y) }

    val (half, headHalf, head) = Triple(side * 0.105f, side * 0.25f, side * 0.36f)
    val first = unit(start, corner ?: end)
    val last = unit(corner ?: start, end)
    fun side(of: Offset) = Offset(-of.y, of.x)
    val (a, b) = side(first) to side(last)
    val tail = start + first * (side * 0.34f)
    val neck = end - last * head
    drawPath(Path().apply {
        fun move(at: Offset) = moveTo(at.x, at.y)
        fun line(at: Offset) = lineTo(at.x, at.y)
        move(tail + a * half)
        if (corner != null) line(corner + a * half + b * half)
        line(neck + b * half)
        line(neck + b * headHalf)
        line(end)
        line(neck - b * headHalf)
        line(neck - b * half)
        if (corner != null) line(corner - a * half - b * half)
        line(tail - a * half)
        close()
    }, arrow.kind.color)
}

internal const val BADGE = 0.5f // a badge's width

/** The middle of a square's badge: on its top right corner, and in from the edges of the board as far as it takes to be whole. */
internal fun badgeMiddle(square: Int, flipped: Boolean, side: Float, width: Float = BADGE): Offset {
    val corner = squareTopLeft(square, flipped, 1f)
    return Offset((corner.x + 0.95f).coerceIn(width / 2, 8 - width / 2), (corner.y + 0.055f).coerceAtLeast(BADGE / 2)) * side
}

fun DrawScope.drawBadge(badge: Painter, middle: Offset, side: Float, alpha: Float = 1f) {
    val size = side * BADGE
    translate(middle.x - size / 2, middle.y - size / 2) { with(badge) { draw(Size(size, size), alpha) } }
}

/** The ring that turns while a move is being judged. */
internal fun DrawScope.drawRing(middle: Offset, size: Float, turn: Float) {
    drawCircle(Color(0x40000000), size * 0.48f, middle + Offset(0f, size * 0.04f))
    drawCircle(WhiteSide, size * 0.48f, middle)
    drawCircle(Color(0xFFCFCFCF), size * 0.26f, middle, style = Stroke(size * 0.12f))
    drawArc(Color(0xFF666563), turn, 80f, false, middle - Offset(size * 0.26f, size * 0.26f), Size(size * 0.52f, size * 0.52f), style = Stroke(size * 0.12f))
}

/** A name and a mark over a square, `t` into their show (see Praise). cover: how much of the piece the colour hides. mark: draws it around a point, this visible. */
internal fun DrawScope.drawPraise(label: String, color: Color, square: Int, t: Float, flipped: Boolean, side: Float, measurer: TextMeasurer, cover: Float = 0.9f, mark: DrawScope.(Offset, Float) -> Unit) {
    val (shown, gathered) = Praise.shown(t) to Praise.gathered(t)
    val corner = squareTopLeft(square, flipped, side)
    drawRect(color.copy(alpha = cover * shown * (1 - gathered)), corner, Size(side, side))

    val middle = badgeMiddle(square, flipped, side)
    val place = lerp(corner + Offset(side * 0.5f, side * 0.58f), middle, gathered)
    fun stamp() = scale(mix(1.6f, 1f, gathered), place) { mark(place, shown) }
    if (gathered == 0f) stamp() // under the name, until it sets off to become the badge

    val name = measurer.measure(label, Type.button.copy(fontSize = (side * 0.257f).toSp()), maxLines = 1)
    val full = name.size.width + side * 0.33f
    val width = mix(full, side * BADGE, gathered)
    val over = badgeMiddle(square, flipped, side, full / side).let { Offset(mix(it.x, middle.x, gathered), it.y + side * 0.235f * (1 - shown)) }
    val size = Size(width, side * BADGE)
    val at = over - Offset(width / 2, side * BADGE / 2)
    val round = CornerRadius(side * BADGE / 2)
    drawRoundRect(Color.Black.copy(alpha = 0.25f * shown), at + Offset(0f, side * 0.03f), size, round)
    drawRoundRect(lerp(Color.White, color, gathered).copy(alpha = shown), at, size, round)
    val ink = shown * (1 - 2 * gathered)
    if (ink > 0) drawText(name, color, over - Offset(name.size.width / 2f, name.size.height / 2f), ink)
    if (gathered > 0f) stamp()
}

/** White text as the mark, this many squares high. */
internal fun mark(measurer: TextMeasurer, text: String, side: Float, height: Float): DrawScope.(Offset, Float) -> Unit = { at, alpha ->
    val drawn = measurer.measure(text, Type.button.copy(fontSize = (side * height).toSp()))
    drawText(drawn, Color.White, at - Offset(drawn.size.width / 2f, drawn.size.height / 2f), alpha)
}

/** The streak behind a piece on its way: from its middle, with a pointed tip, back to where it fades out. */
internal fun DrawScope.drawTrail(middle: Offset, back: Offset, length: Float, side: Float, color: Color) {
    val across = Offset(-back.y, back.x) * (side * 0.2225f)
    val tail = middle + back * length
    val neck = middle + back * minOf(side * 0.2225f, length)
    drawPath(Path().apply {
        listOf(middle, neck + across, tail + across, tail - across, neck - across).forEachIndexed { i, at -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
        close()
    }, Brush.linearGradient(listOf(color.copy(alpha = 0.47f), color.copy(alpha = 0f)), neck, tail))
}

/** The tint of a move's two squares: its verdict's colour, or the board's own. */
fun moveTint(uci: String?, verdict: MoveClass?, theme: BoardTheme): Map<Int, Color> {
    if (uci == null) return emptyMap()
    val color = verdict?.look?.color?.copy(alpha = 0.5f) ?: theme.highlight
    return mapOf(fromSquare(uci) to color, toSquare(uci) to color)
}
