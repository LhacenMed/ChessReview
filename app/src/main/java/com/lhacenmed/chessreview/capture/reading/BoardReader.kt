package com.lhacenmed.chessreview.capture.reading

import java.util.stream.Collectors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Reads the position off a board found on the screen. Each known set's pieces are drawn over the colour of each square and
// compared with what is there; a board has one set, so all its squares decide together which it is. Every square must
// then fit one piece, and no other nearly as well: else the read fails instead of guessing.

class ReadError(message: String) : Exception(message)

/** What one square on screen shows: a FEN letter or null, and whether the last move is marked there. */
data class Square(val symbol: Char?, val highlighted: Boolean)

/** squares: 64, row by row from the top left of the screen. labelsFlipped: true if black is at the bottom, null if
 *  nothing on the board tells. rect: where the board is, or was once a photo was straightened. set: the name of the pieces. */
class Reading(val squares: List<Square>, val labelsFlipped: Boolean?, val rect: BoardRect, val set: String)

internal const val BOARD = 8 * SIDE
internal const val ABOVE = SIDE // rows kept over the board, for the heads of tall pieces
internal const val MOST = 96 // of a pixel's difference, the three colours together: more tells no more

internal class Span(val first: Int, val weights: FloatArray)

/** Which of `limit` pixels each of `count` steps covers, and how much of them. */
internal fun spans(start: Double, step: Double, count: Int, limit: Int) = Array(count) { k ->
    val from = (start + k * step).coerceIn(0.0, limit - 1.0)
    val to = (start + (k + 1) * step).coerceIn(from + 1e-3, limit.toDouble())
    val first = floor(from).toInt()
    Span(first, FloatArray(min(ceil(to).toInt(), limit) - first) { i -> (min(to, first + i + 1.0) - max(from, first + i.toDouble())).toFloat() })
}

/** The colour of a square: the mean of the middle half near its border, where pieces seldom reach. at: of its pixel. */
internal fun groundOf(planes: List<IntArray>, at: (Int) -> Int): Int = planes.fold(0) { color, plane ->
    val values = IntArray(RING.size) { plane[at(RING[it])] }.sorted()
    (color shl 8) or values.subList(RING.size / 4, RING.size * 3 / 4).average().roundToInt()
}
private val RING = (0 until SIDE * SIDE).filter { minOf(it % SIDE, it / SIDE, SIDE - 1 - it % SIDE).coerceAtMost(SIDE - 1 - it / SIDE) in 2..3 }

/** The board BOARD x BOARD, whatever its size was, with ABOVE rows over it. */
internal class View(image: RgbImage, val rect: BoardRect, knowledge: Knowledge) {
    val red = IntArray(BOARD * (ABOVE + BOARD))
    val green = IntArray(red.size)
    val blue = IntArray(red.size)
    /** The rows over the board that are on the screen. */
    val firstRow: Int

    init {
        val step = rect.size / BOARD
        firstRow = max(0, ceil(ABOVE - rect.y / step).toInt())
        val across = spans(rect.x, step, BOARD, image.width)
        val down = spans(rect.y - ABOVE * step, step, ABOVE + BOARD, image.height)
        for (y in firstRow until ABOVE + BOARD) for (x in 0 until BOARD) {
            var r = 0f; var g = 0f; var b = 0f; var all = 0f
            for (i in 0 until down[y].weights.size) {
                val row = (down[y].first + i) * image.width + across[x].first
                for (j in across[x].weights.indices) {
                    val w = down[y].weights[i] * across[x].weights[j]
                    val p = image.pixels[row + j]
                    r += w * (p shr 16 and 0xFF); g += w * (p shr 8 and 0xFF); b += w * (p and 0xFF); all += w
                }
            }
            val at = y * BOARD + x
            red[at] = (r / all + .5f).toInt(); green[at] = (g / all + .5f).toInt(); blue[at] = (b / all + .5f).toInt()
        }
    }

    /** Blurs it a little, as the known pieces are: so the size that the board is shown at tells less. */
    private fun soften(plane: IntArray) {
        val from = plane.copyOf()
        for (y in firstRow until ABOVE + BOARD) for (x in 0 until BOARD) {
            fun at(dx: Int, dy: Int) = from[(y + dy).coerceIn(firstRow, ABOVE + BOARD - 1) * BOARD + (x + dx).coerceIn(0, BOARD - 1)]
            plane[y * BOARD + x] = (at(-1, -1) + at(1, -1) + at(-1, 1) + at(1, 1) + 2 * (at(0, -1) + at(0, 1) + at(-1, 0) + at(1, 0)) + 4 * at(0, 0) + 8) / 16
        }
    }

    /** The colour of each square. */
    val grounds = IntArray(64) { square -> groundOf(listOf(red, green, blue)) { origin(square) + it / SIDE * BOARD + it % SIDE } }

    init {
        listOf(red, green, blue).forEach(::soften)
    }

    /** The board this is, if it is one of the known. */
    val board: KnownBoard? = knowledge.boards.map { board ->
        board to (0 until 64).sumOf { min(60, min(apart(grounds[it], board.squares[it]), apart(grounds[it], between(board.squares[it], board.highlight)))) } / 64.0
    }.minByOrNull { it.second }?.takeIf { it.second < 14 }?.first

    /** Which squares are not the colour that their board has there. */
    val marked: List<Boolean> = board?.let { known ->
        List(64) { apart(grounds[it], known.squares[it]) > max(24, apart(known.squares[it], between(known.squares[it], known.highlight)) / 2) }
    } ?: run {
        fun kind(i: Int) = (i / 8 + i % 8) % 2
        val usual = List(2) { k -> listOf(16, 8, 0).sumOf { shift -> (0 until 64).filter { kind(it) == k }.map { grounds[it] shr shift and 0xFF }.sorted()[16] shl shift } }
        val off = IntArray(64) { apart(grounds[it], usual[kind(it)]) }
        val rough = off.sorted()[48] // squares of a textured board differ by themselves
        List(64) { off[it] > max(36, rough * 3) }
    }

    /** The empty board: of every pixel here, what it would be without a piece. */
    val groundRed = IntArray(red.size)
    val groundGreen = IntArray(red.size)
    val groundBlue = IntArray(red.size)

    init {
        for ((plane, to) in listOf(groundRed, groundGreen, groundBlue).withIndex()) {
            val shift = 16 - 8 * plane
            for (square in 0 until 64) {
                val own = grounds[square] shr shift and 0xFF
                val usual = board?.let { it.squares[square] shr shift and 0xFF } ?: 0
                for (i in 0 until SIDE * SIDE) {
                    val (x, y) = square % 8 * SIDE + i % SIDE to square / 8 * SIDE + i / SIDE
                    val grain = if (board == null) 0 else (board.grain(plane, x, y) - usual).let { if (marked[square]) it / 2 else it }
                    to[(ABOVE + y) * BOARD + x] = (own + grain).coerceIn(0, 255)
                }
            }
            for (i in 0 until ABOVE * BOARD) to[i] = to[ABOVE * BOARD + i % BOARD]
            soften(to)
        }
    }

    /** Where the board is by its known picture: raised edges or a frame may have led the finder a little off. */
    fun aligned(): BoardRect {
        if (board == null) return rect
        /** How far this is from the picture moved by dx, dy and grown by that much, all in pixels of this view. */
        fun off(dx: Int, dy: Int, grown: Int): Int {
            val from = IntArray(BOARD) { it + ((it - BOARD / 2) * -grown / BOARD.toFloat()).roundToInt() }
            var sum = 0
            for (y in 8 until BOARD - 8 step 2) for (x in 8 until BOARD - 8) {
                val (here, there) = (ABOVE + y) * BOARD + x to (ABOVE + from[y] - dy) * BOARD + from[x] - dx
                sum += min(MOST, abs(red[here] - groundRed[there]) + abs(green[here] - groundGreen[there]) + abs(blue[here] - groundBlue[there]))
            }
            return sum
        }
        val now = off(0, 0, 0)
        val (dx, dy) = (-5..5).flatMap { x -> (-5..5).map { x to it } }.minBy { (x, y) -> off(x, y, 0) }
        val grown = (-4..4).minBy { off(dx, dy, it) }
        if (off(dx, dy, grown) * 10 > now * 9) return rect // half a pixel either way is the fit's own error
        val step = rect.size / BOARD
        return BoardRect(rect.x + (dx - grown / 2.0) * step, rect.y + (dy - grown / 2.0) * step, rect.size + grown * step)
    }

    fun KnownBoard.grain(plane: Int, x: Int, y: Int): Int {
        val by = SIDE / GRAIN
        return picture[(plane * 8 * GRAIN + y / by) * 8 * GRAIN + x / by].toInt() and 0xFF
    }

    companion object {
        fun origin(square: Int) = (ABOVE + square / 8 * SIDE) * BOARD + square % 8 * SIDE
    }
}

internal fun view(image: RgbImage, rect: BoardRect, knowledge: Knowledge): View {
    val found = aligned(image, rect, knowledge)
    // A whole row or column at the edge that is not like the board may be beside it, when that is as dark or as light.
    val (right, down) = found.beside() ?: return found
    val step = rect.size / 8
    val moved = found.rect.run { copy(x = x + right * step, y = y + down * step) }
    if (moved.x < -step / 4 || moved.y < -step / 4 || moved.x + moved.size > image.width + step / 4 || moved.y + moved.size > image.height + step / 4) return found
    return aligned(image, moved, knowledge).takeIf { it.beside() == null } ?: found
}

private fun aligned(image: RgbImage, rect: BoardRect, knowledge: Knowledge): View {
    var view = View(image, rect, knowledge)
    repeat(2) {
        val aligned = view.aligned()
        if (aligned == view.rect) return view
        view = View(image, aligned, knowledge)
    }
    return view
}

/** Where to the board should move to leave out the edge that is not like the rest of it, if there is one. */
internal fun View.beside(): Pair<Int, Int>? = listOf((1 to 0) to { i: Int -> i * 8 }, (-1 to 0) to { i: Int -> i * 8 + 7 }, (0 to 1) to { i: Int -> i }, (0 to -1) to { i: Int -> 56 + i })
    .firstOrNull { (_, square) -> (0..7).count { marked[square(it)] } >= 7 }?.first

/** One square as a set reads it. off: how far the best piece is from what is there, of 1 for every pixel being wrong;
 *  margin: how much farther the next best is; empty: how far an empty square is; kings: how much farther White's king and
 *  Black's are. */
internal class Seen(val symbol: Char?, val off: Double, val margin: Double, val empty: Double, val kings: List<Double>)

internal class Match(val set: PieceSet, val seen: List<Seen>) { val off = seen.sumOf { it.off } }

private val KINGS = listOf(LETTERS.indexOf('K'), LETTERS.indexOf('k'))

/** The board as if its pieces were of that set. step: 2 looks at every other pixel each way. */
internal fun match(view: View, set: PieceSet, step: Int): Match {
    val covered = BooleanArray(view.red.size) // by the heads of tall pieces in the row below
    val seen = arrayOfNulls<Seen>(64)
    for (square in 63 downTo 0) { // from the bottom: what stands there is in front
        val origin = View.origin(square)
        fun emptyOff(at: Int) = min(MOST, abs(view.red[at] - view.groundRed[at]) + abs(view.green[at] - view.groundGreen[at]) + abs(view.blue[at] - view.groundBlue[at]))
        var pixels = 0
        var empty = 0
        for (y in 0 until SIDE step step) for (x in 0 until SIDE step step) {
            val at = origin + y * BOARD + x
            if (covered[at]) continue
            pixels++
            empty += emptyOff(at)
        }
        val all = (pixels * MOST).toDouble().coerceAtLeast(1.0)
        if (empty / all < 0.004) { seen[square] = Seen(null, 0.0, 1.0, 0.0, listOf(1.0, 1.0)); continue }
        val off = IntArray(LETTERS.length + 1) // of each piece, then of none
        off[LETTERS.length] = empty
        for (k in LETTERS.indices) {
            val sprite = set.sprites[k]
            var sum = 0
            for (y in min(0, SIDE - sprite.height) until SIDE step step) {
                val line = origin + y * BOARD
                if (line < view.firstRow * BOARD) continue
                val row = (y - SIDE + sprite.height) * SIDE
                for (x in 0 until SIDE step step) {
                    val at = line + x
                    if (covered[at]) continue
                    if (row < 0) { // a low one leaves the top of its square as it is
                        sum += emptyOff(at)
                        continue
                    }
                    val i = row + x
                    val opacity = sprite.opacity(i)
                    if (y < 0 && opacity < 128) continue
                    val through = 255 - opacity
                    val here = min(MOST, abs(view.red[at] - sprite.red(i) - view.groundRed[at] * through / 255) +
                        abs(view.green[at] - sprite.green(i) - view.groundGreen[at] * through / 255) +
                        abs(view.blue[at] - sprite.blue(i) - view.groundBlue[at] * through / 255))
                    // Over the square there may be another piece: what fits there speaks for this one, what does not against.
                    sum += if (y < 0) here - MOST / 3 else here
                }
            }
            off[k] = sum
        }
        val piece = off.indices.minBy { off[it] }
        val best = off[piece]
        val next = off.indices.filter { it != piece }.minOf { off[it] }
        seen[square] = Seen(LETTERS.getOrNull(piece), best / all, (next - best) / all, empty / all, KINGS.map { (off[it] - best) / all })
        if (piece == LETTERS.length) continue
        val sprite = set.sprites[piece]
        for (y in 0 until sprite.height - SIDE) for (x in 0 until SIDE) {
            val at = origin + (y + SIDE - sprite.height) * BOARD + x
            if (at >= 0 && sprite.opacity(y * SIDE + x) > 24) covered[at] = true
        }
    }
    return Match(set, seen.map { it!! })
}

internal fun bestMatch(view: View, knowledge: Knowledge): Match =
    knowledge.sets.parallelStream().map { match(view, it, 2) }.collect(Collectors.toList()).sortedBy { it.off }.take(4).map { match(view, it.set, 1) }.minBy { it.off }

// --- what is sure, and the rest of what a board shows ---------------------------------------------------------------

// Measured on thousands of drawn boards: no known set was read wrong with these.
private const val CLEAR = 0.012 // how much farther the next best piece must be, over the whole square
private const val CLEARER = 0.05 // and how much more when the set as a whole fits badly
private const val EXPLAINED = 0.92 // of what an empty square would leave unexplained, the most a piece may

/** The position on the screen: of a board shown on it, or else of one that a camera sees. */
fun read(image: RgbImage, knowledge: Knowledge): Reading = try {
    readShown(image, knowledge)
} catch (error: ReadError) {
    runCatching { readPhoto(image, knowledge) }.getOrElse { throw if (it is ReadError) error else it }
}

internal fun readShown(image: RgbImage, knowledge: Knowledge): Reading {
    val rect = findBoard(image, knowledge) ?: throw ReadError("No whole chessboard found on the screen")
    val view = view(image, rect, knowledge)
    if (view.beside() != null) throw ReadError("No whole chessboard found on the screen")
    val match = bestMatch(view, knowledge)
    match.doubt()?.let { square ->
        throw ReadError("Unsure about the square ${square / 8 + 1} from the top, ${square % 8 + 1} from the left: is something drawn over the board?")
    }
    val symbols = match.seen.map { it.symbol }
    if (!possible(symbols)) throw ReadError("These pieces can't be told apart for sure")
    return Reading(highlights(view.marked(match), symbols).mapIndexed { i, marked -> Square(symbols[i], marked) },
        flipped(image, view.rect, knowledge) ?: flippedByPlay(symbols), view.rect, match.set.name)
}

/** The square this set is least sure of, if that is not sure enough; null if all are. */
internal fun Match.doubt(): Int? {
    val pieces = seen.filter { it.symbol != null }
    val unexplained = pieces.sumOf { it.off } / pieces.sumOf { it.empty }.coerceAtLeast(1e-6)
    val clear = CLEAR + CLEARER * max(0.0, unexplained - 0.3)
    // There is one king a side: it is another piece only if another square has the king.
    fun margin(square: Int): Double {
        val king = "Kk".indexOf(seen[square].symbol ?: ' ')
        return seen[square].margin + if (king < 0) 0.0 else seen.indices.filter { it != square }.minOf { seen[it].kings[king] }
    }
    return (0 until 64).filter { margin(it) < clear || seen[it].symbol?.lowercaseChar() !in setOf(null, 'k') && seen[it].off > EXPLAINED * seen[it].empty }.minByOrNull { seen[it].margin }
}

/** Whether a game can have these: one king each, no more than 16 pieces and 8 pawns a side, no pawn on the last rows. */
internal fun possible(symbols: List<Char?>) = listOf(symbols.map { it?.takeIf(Char::isUpperCase)?.lowercaseChar() }, symbols.map { it?.takeIf(Char::isLowerCase) }).all { side ->
    side.count { it == 'k' } == 1 && side.count { it == 'p' } <= 8 && side.count { it != null } <= 16 && side.withIndex().none { (i, it) -> it == 'p' && i / 8 in setOf(0, 7) }
}

internal fun apart(a: Int, b: Int) = abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
internal fun between(a: Int, b: Int): Int = listOf(16, 8, 0).sumOf { (((a shr it and 0xFF) + (b shr it and 0xFF)) / 2) shl it }

/** Which squares are not as their board has them, judged by what the pieces leave free. */
internal fun View.marked(match: Match): List<Boolean> {
    val board = board ?: return marked
    val plain = IntArray(64)
    val lit = IntArray(64)
    for (square in 0 until 64) {
        val sprite = match.seen[square].symbol?.let { match.set.sprites[LETTERS.indexOf(it)] }
        val front = match.seen.getOrNull(square + 8)?.symbol?.let { match.set.sprites[LETTERS.indexOf(it)] } // its head may reach in here
        val asPlain = mutableListOf<Int>()
        val asLit = mutableListOf<Int>()
        for (i in 0 until SIDE * SIDE) {
            val (x, y) = i % SIDE to i / SIDE
            if (x !in 2..29 || y !in 2..29) continue // the next square's colour runs into this one
            fun Sprite.covers(row: Int) = row >= 0 && opacity(row * SIDE + x) > 4
            if (sprite?.covers(y - SIDE + sprite.height) == true || front?.covers(y - 2 * SIDE + front.height) == true) continue
            val at = View.origin(square) + y * BOARD + x
            var (toPlain, toLit) = 0 to 0
            for ((plane, seen) in listOf(red, green, blue).withIndex()) {
                val there = board.grain(plane, square % 8 * SIDE + x, square / 8 * SIDE + y)
                toPlain += abs(seen[at] - there)
                toLit += abs(seen[at] - (there + (board.highlight shr 16 - 8 * plane and 0xFF)) / 2)
            }
            asPlain += toPlain; asLit += toLit
        }
        // The middle one: an arrow across the square does not count.
        plain[square] = asPlain.apply { sort() }.getOrElse(asPlain.size / 2) { 0 }
        lit[square] = asLit.apply { sort() }.getOrElse(asLit.size / 2) { 0 }
    }
    val rough = List(2) { kind -> (0 until 64).filter { (it / 8 + it % 8) % 2 == kind }.map { plain[it] }.sorted()[12] }
    // Another colour than the board's own also marks.
    return List(64) { lit[it] < plain[it] * 0.8 && plain[it] > rough[(it / 8 + it % 8) % 2] * 1.3 || plain[it] > max(45, 3 * rough[(it / 8 + it % 8) % 2]) }
}

/** The squares of the last move. */
internal fun highlights(marked: List<Boolean>, symbols: List<Char?>): List<Boolean> {
    // A king in check is red: that is no move.
    val squares = marked.indices.filter { marked[it] }
    val kings = squares.filter { symbols[it]?.lowercaseChar() == 'k' }
    return if (squares.size == 3 && kings.size == 1) marked.mapIndexed { i, it -> it && i != kings[0] } else marked
}

// --- which side is at the bottom -------------------------------------------------------------------------------------

private const val CORNER = 20 // pixels that the corner of a square is looked at with
private const val PART = 0.36 // how much of the square that is

/** From the coordinates: the digits up the left or right side, or the letters along the bottom, each in the same corner of
 *  its square and of the same size. All eight are compared together, so each may be faint. */
internal fun flipped(image: RgbImage, rect: BoardRect, knowledge: Knowledge): Boolean? {
    for ((cells, names) in listOf(List(8) { it * 8 } to "87654321", List(8) { it * 8 + 7 } to "87654321", List(8) { 56 + it } to "abcdefgh")) {
        var best = 0.0
        var other = 0.0
        var turned = false
        for (corner in 0..3) {
            val corners = cells.map { corner(image, rect, it, corner % 2 == 1, corner / 2 == 1) }
            for (font in knowledge.glyphs.chunked(16)) {
                val glyphs = font.associateBy { it.letter }
                for (height in 6..14) {
                    val straight = names.mapIndexed { i, name -> likeness(corners[i], glyphs.getValue(name), height) }
                    val reversed = names.reversed().mapIndexed { i, name -> likeness(corners[i], glyphs.getValue(name), height) }
                    for (place in 0 until CORNER * CORNER) {
                        fun sum(all: List<FloatArray>): Double { // dark on light squares and light on dark ones, or the other way round
                            var even = 0f; var odd = 0f
                            for (i in 0..7) if (i % 2 == 0) even += all[i][place] else odd += all[i][place]
                            return (abs(even) + abs(odd)) / 8.0
                        }
                        val (a, b) = sum(straight) to sum(reversed)
                        if (a > best) { if (turned) other = best; best = a; turned = false } else if (turned && a > other) other = a
                        if (b > best) { if (!turned) other = best; best = b; turned = true } else if (!turned && b > other) other = b
                    }
                }
            }
        }
        if (best > 0.5 && best - other > 0.08) return turned
    }
    return null
}

/** A corner of a square, CORNER x CORNER, as its brightness. */
private fun corner(image: RgbImage, rect: BoardRect, square: Int, right: Boolean, bottom: Boolean): FloatArray {
    val side = rect.size / 8
    val (x, y) = rect.x + (square % 8 + if (right) 1 - PART else 0.0) * side to rect.y + (square / 8 + if (bottom) 1 - PART else 0.0) * side
    val step = PART * side / CORNER
    return FloatArray(CORNER * CORNER) { i ->
        val (x0, y0) = (x + i % CORNER * step).toInt().coerceIn(0, image.width - 1) to (y + i / CORNER * step).toInt().coerceIn(0, image.height - 1)
        val (x1, y1) = max(x0, min(image.width, (x + (i % CORNER + 1) * step).toInt()) - 1) to max(y0, min(image.height, (y + (i / CORNER + 1) * step).toInt()) - 1)
        var sum = 0
        for (py in y0..y1) for (px in x0..x1) image.pixels[py * image.width + px].let { sum += (it shr 16 and 0xFF) + (it shr 8 and 0xFF) + (it and 0xFF) }
        sum.toFloat() / ((x1 - x0 + 1) * (y1 - y0 + 1))
    }
}

/** How a glyph of that height correlates with each place of a corner, by the place of its top left: from -1 to 1. */
private fun likeness(corner: FloatArray, glyph: Glyph, height: Int): FloatArray {
    val width = max(1, Math.round(glyph.aspect * height))
    val out = FloatArray(CORNER * CORNER)
    val (w, h) = width + 2 to height + 2 // with a border, which has to be empty
    val ink = FloatArray(w * h) { i ->
        val (x, y) = i % w - 1 to i / w - 1
        if (x !in 0 until width || y !in 0 until height) return@FloatArray 0f
        var sum = 0; var count = 0
        for (gy in y * GLYPH / height..max(y * GLYPH / height, (y + 1) * GLYPH / height - 1)) for (gx in x * GLYPH / width..max(x * GLYPH / width, (x + 1) * GLYPH / width - 1)) {
            sum += glyph.ink[gy * GLYPH + gx].toInt() and 0xFF; count++
        }
        sum / (255f * count)
    }
    val mean = ink.average().toFloat()
    var own = 0f
    for (i in ink.indices) { ink[i] -= mean; own += ink[i] * ink[i] }
    for (y in 0..CORNER - h) for (x in 0..CORNER - w) {
        var sum = 0f; var squares = 0f; var product = 0f
        for (gy in 0 until h) for (gx in 0 until w) {
            val v = corner[(y + gy) * CORNER + x + gx]
            sum += v; squares += v * v; product += v * ink[gy * w + gx]
        }
        val spread = squares - sum * sum / (w * h)
        if (spread > 40f * w * h / 10) out[y * CORNER + x] = product / kotlin.math.sqrt(own * spread)
    }
    return out
}

/** From where the pieces are, if that leaves no doubt: most pawns, and the armies far on their own sides. */
internal fun flippedByPlay(symbols: List<Char?>): Boolean? {
    fun rows(white: Boolean) = symbols.indices.filter { symbols[it]?.isUpperCase() == white && symbols[it] != null }.map { it / 8 }
    if (symbols.count { it?.lowercaseChar() == 'p' } < 8) return null
    val apart = rows(true).average() - rows(false).average()
    return if (abs(apart) > 2.5) apart < 0 else null
}
