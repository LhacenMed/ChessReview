package com.lhacenmed.chessreview.ui.board

import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.PI
import kotlin.math.atan2
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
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
    RESIGNED("Resign", Color(0xFFDE2729), R.drawable.end_flag),
    OUT_OF_TIME("Timeout", Color(0xFFDE2729), R.drawable.end_clock),
    LEFT("Abandon", Color(0xFFDE2729), R.drawable.end_door),
    LOST("Lost", Color(0xFFDE2729), R.drawable.end_mate),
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

/** An arrow: straight, or in an L for a knight, its tip in the middle of the square. */
fun DrawScope.drawArrow(arrow: Arrow, flipped: Boolean, side: Float, color: Color = arrow.kind.color) {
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
    }, color)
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

/**
 * Chess.com's Dynamic trail: a capsule 0.4 of a square high from the middle of the square a piece left towards the one it
 * goes to, stretched (its round ends too) as far as the piece has come, clear where it starts and strongest at the piece.
 */
internal fun DrawScope.drawTrail(start: Offset, end: Offset, head: Offset, side: Float, white: Boolean, strength: Float) {
    val length = (end - start).getDistance()
    if (length == 0f) return
    val along = (end - start) / length
    val stretch = ((head.x - start.x) * along.x + (head.y - start.y) * along.y).coerceIn(0f, length) / length
    if (stretch <= 0f) return
    val color = if (white) Color(0xFFF0F0F0) else Color(0xFF404040)
    withTransform({ rotate(atan2(along.y, along.x) * 180 / PI.toFloat(), start); scale(stretch, 1f, start) }) {
        val fill = Brush.horizontalGradient(0f to color.copy(alpha = 0f), 0.5f to color.copy(alpha = 0x10 / 255f), 1f to color.copy(alpha = 0x52 / 255f), startX = start.x, endX = start.x + length)
        drawRoundRect(fill, Offset(start.x, start.y - side * 0.2f), Size(length, side * 0.4f), CornerRadius(side * 0.2f), alpha = strength)
    }
}

/** Chess.com's Playful streak behind a piece: pointed at `tail`, as wide as `width` at `head` and round there, clear to strong. */
internal fun DrawScope.drawStreak(tail: Offset, head: Offset, width: Float, color: Color, strength: Float) {
    val length = (head - tail).getDistance()
    if (length < 1f || strength <= 0f) return
    val along = (head - tail) / length
    val across = Offset(-along.y, along.x) * (width / 2)
    val half = PI.toFloat() / 2
    val path = Path().apply {
        moveTo(tail.x, tail.y)
        for (i in 1..10) (tail + along * (length * i / 10) + across * sin(half * i / 10)).let { lineTo(it.x, it.y) }
        for (i in 1..9) (head + across * cos(half * i / 5) + along * (width / 2 * sin(half * i / 5))).let { lineTo(it.x, it.y) }
        for (i in 10 downTo 1) (tail + along * (length * i / 10) - across * sin(half * i / 10)).let { lineTo(it.x, it.y) }
        close()
    }
    drawPath(path, Brush.linearGradient(listOf(color.copy(alpha = 0f), color.copy(alpha = 0.44f * strength)), tail, head))
}

/** Playful's surprise over a king in check: three drops flying up and out from over its head. at: its square's corner. */
internal fun DrawScope.drawCheckLines(at: Offset, side: Float, t: Float, white: Boolean) {
    if (t <= 0f || t >= 500f) return
    val rise = 0.3f * CHECK_LINE.transform((t / 250f).coerceAtMost(1f)) * side
    val alpha = 1 - CHECK_LINE.transform(t / 500f)
    val length = 1 - CHECK_LINE_SHRINK.transform((t / 333.3f).coerceAtMost(1f))
    if (length <= 0f) return
    val drop = Path().apply { // a round top and a point below, a tenth of a square across
        moveTo(0.05f * side, 0.22f * side)
        cubicTo(0.035f * side, 0.22f * side, 0f, 0.07f * side, 0f, 0.05f * side)
        arcTo(androidx.compose.ui.geometry.Rect(0f, 0f, 0.1f * side, 0.1f * side), 180f, 180f, false)
        cubicTo(0.1f * side, 0.07f * side, 0.065f * side, 0.22f * side, 0.05f * side, 0.22f * side)
        close()
    }
    for ((x, turn) in listOf(0.15f to -45f, 0.5f to 0f, 0.85f to 45f)) {
        val from = at + Offset(x * side, -0.26f * side)
        withTransform({ rotate(turn, from); translate(from.x - 0.05f * side, from.y - rise); scale(1f, length, Offset(0.05f * side, 0f)) }) {
            drawPath(drop, if (white) Color.White else Color(0xFF555555), alpha)
            drawPath(drop, Color(0x40000000), alpha, Stroke(0.008f * side))
        }
    }
}
private val CHECK_LINE = androidx.compose.animation.core.CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private val CHECK_LINE_SHRINK = androidx.compose.animation.core.CubicBezierEasing(0.3333f, 0f, 0.6667f, -0.5672f)

/** Playful's puff where a piece takes or a rook castles: eight specks, the colour of the squares they are over, drifting up and gone. */
internal fun DrawScope.drawDust(at: Offset, side: Float, t: Float, seed: Int, dark: Boolean) {
    if (t <= 0f || t >= 420f) return
    val p = t / 420f
    var i = 2
    while (DUST_SIZE[i] < p) i += 2
    val size = DUST_SIZE[i - 1] + (DUST_SIZE[i + 1] - DUST_SIZE[i - 1]) * (p - DUST_SIZE[i - 2]) / (DUST_SIZE[i] - DUST_SIZE[i - 2])
    if (size <= 0f) return
    val random = java.util.Random(seed.toLong())
    fun between(from: Float, to: Float) = from + random.nextFloat() * (to - from)
    repeat(8) {
        val x = 0.5f + between(-0.415f, 0.415f) + 1.8f * between(-0.16f, 0.16f) * p
        val y = 2f / 3 + between(-0.3525f, 0.3525f) - 1.8f * between(0.02f, 0.2f) * p + 0.06615f * p * p
        val across = between(0.32f, 0.38f) * (1 - between(0.03f, 0.12f)) * size * side
        val round = random.nextFloat() < 0.5f
        val turn = between(-180f, 180f) + between(-90f, 90f) * p
        val same = Math.floorMod(kotlin.math.floor(x).toInt() + kotlin.math.floor(y).toInt(), 2) == 0
        val color = if (same == dark) Color.White else Color(0xFFC2C2C2)
        val middle = at + Offset(x, y) * side
        if (round) drawCircle(color, across / 2, middle, 0.3f)
        else rotate(turn, middle) { drawRoundRect(color, middle - Offset(across / 2, across / 2), Size(across, across), CornerRadius(0.12f * across), alpha = 0.3f) }
    }
}
private val DUST_SIZE = floatArrayOf(0f, 1f, 0.142857f, 1f, 0.282143f, 0.9943f, 0.376857f, 0.9452f, 0.449286f, 0.8318f, 0.516143f, 0.6391f,
    0.577429f, 0.3931f, 0.627571f, 0.1782f, 0.666571f, 0.0463f, 0.7f, 0f, 1.01f, 0f)

/** The tint of a move's two squares: its verdict's colour, or the board's own. */
fun moveTint(uci: String?, verdict: MoveClass?, theme: BoardTheme): Map<Int, Color> {
    if (uci == null) return emptyMap()
    val color = verdict?.look?.color?.copy(alpha = 0.5f) ?: theme.highlight
    return mapOf(fromSquare(uci) to color, toSquare(uci) to color)
}

/** Playful's burst as a promoted piece of ours comes down: twelve four-point stars thrown out all round, falling and spinning, gone in 400 ms. */
internal fun DrawScope.drawSparkles(center: Offset, side: Float, t: Float, seed: Int) {
    if (t <= 0f || t >= 400f) return
    val random = java.util.Random(seed.toLong())
    fun between(from: Float, to: Float) = from + random.nextFloat() * (to - from)
    val s = t / 1000
    val went = (1 - kotlin.math.exp(-4 * s)) / 4 // how far, with drag
    val fell = 9.8f / 4 * (s - went)
    val spun = (1 - kotlin.math.exp(-3 * s)) / 3
    val p = t / 400f
    val shrink = 1 - if (p < 0.5f) 4 * p * p * p else 1 - (2 - 2 * p).let { it * it * it } / 2
    val alpha = 0.8f * 2f.pow(-10 * t / 1200f)
    val start = between(0f, 2 * PI.toFloat())
    repeat(12) { i ->
        val way = start + 2 * PI.toFloat() / 12 * (i + 0.5f + between(-0.5f, 0.5f) * 0.7f)
        val speed = between(0.5f, 1f)
        val size = between(0.35f, 0.45f)
        val spin = between(360f, 720f).let { if (cos(way) < 0) it else -it }
        val at = center + Offset(cos(way) * 8 * speed * went, fell - sin(way) * 6 * speed * went) * side
        withTransform({ translate(at.x, at.y); rotate(spin * spun, Offset.Zero); scale(size * shrink * side, size * shrink * side, Offset.Zero) }) {
            drawPath(SPARKLE, Color(0xFFF4F4FF), alpha, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
        }
    }
}
private val SPARKLE by lazy { Path().apply {
    moveTo(0f, -0.5f); cubicTo(0.12f, -0.18f, 0.18f, -0.12f, 0.5f, 0f); cubicTo(0.18f, 0.12f, 0.12f, 0.18f, 0f, 0.5f)
    cubicTo(-0.12f, 0.18f, -0.18f, 0.12f, -0.5f, 0f); cubicTo(-0.18f, -0.12f, -0.12f, -0.18f, 0f, -0.5f); close()
} }

/**
 * Playful's ribbon behind a dragged piece, chess.com's way: along the way it came, widening from nothing at its tail by the
 * power 0.75 to `width` (or 1.4 times its length, if shorter), round at its head, and as clear at its tail as it is solid
 * at its head (by the power 0.85).
 */
internal fun DrawScope.drawRibbon(way: List<Offset>, width: Float, color: Color) {
    val points = way.filterIndexed { i, it -> i == 0 || (it - way[i - 1]).getDistance() > 0.1f }
    if (points.size < 2) return
    val along = points.indices.runningFold(0f) { far, i -> if (i == 0) far else far + (points[i] - points[i - 1]).getDistance() }.drop(1) // how far along, at each point
    val length = along.last()
    if (length <= 0.5f) return
    val widest = minOf(width, length * 1.4f) / 2
    // Square to the way, at each point: the mean of the segments on either side.
    val across = points.indices.map { i ->
        fun normal(a: Int, b: Int) = (points[b] - points[a]).let { d -> Offset(-d.y, d.x) / d.getDistance() }
        when (i) { 0 -> normal(0, 1); points.lastIndex -> normal(i - 1, i); else -> (normal(i - 1, i) + normal(i, i + 1)) / 2f }
    }
    fun half(i: Int): Float {
        val part = along[i] / length
        val full = widest * part.pow(0.75f)
        val left = length - along[i] // a round head
        return if (left < full) kotlin.math.sqrt(left * (2 * full - left)) else full
    }
    for (i in 0 until points.lastIndex) {
        val a = points[i]; val b = points[i + 1]
        val quad = Path().apply {
            moveTo(a.x + across[i].x * half(i), a.y + across[i].y * half(i)); lineTo(b.x + across[i + 1].x * half(i + 1), b.y + across[i + 1].y * half(i + 1))
            lineTo(b.x - across[i + 1].x * half(i + 1), b.y - across[i + 1].y * half(i + 1)); lineTo(a.x - across[i].x * half(i), a.y - across[i].y * half(i)); close()
        }
        fun shade(j: Int) = color.copy(alpha = color.alpha * (along[j] / length).pow(0.85f))
        drawPath(quad, Brush.linearGradient(listOf(shade(i), shade(i + 1)), a, b))
    }
}
