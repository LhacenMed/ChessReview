package com.lhacenmed.chessreview.capture.reading

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.stream.Collectors
import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Reads the position off a board found on the screen. Each known set's pieces are drawn over the colour of each square and
// compared with what is there; a board has one set, so all its squares decide together which it is. Every square must
// then fit one piece, and no other nearly as well: else the read fails instead of guessing.

/** shown: it was a board on this screen for sure, not one that a camera sees. */
class ReadError(message: String, val shown: Boolean = false) : Exception(message)

/** What one square on screen shows: a FEN letter or null, and whether the last move is marked there. */
data class Square(val symbol: Char?, val highlighted: Boolean)

/** squares: 64, row by row from the top left of the screen. labelsFlipped: true if black is at the bottom, null if
 *  nothing on the board tells. rect: where the board is, or was once a photo was straightened. set: the name of the pieces, "" for one that is not known. */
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
internal inline fun groundOf(planes: List<IntArray>, at: (Int) -> Int): Int {
    var color = 0
    val values = IntArray(RING.size)
    for (plane in planes) {
        for (i in values.indices) values[i] = plane[at(RING[i])]
        values.sort()
        var sum = 0
        for (i in RING.size / 4 until RING.size * 3 / 4) sum += values[i]
        color = (color shl 8) or (sum / (RING.size * 3 / 4 - RING.size / 4).toDouble()).roundToInt()
    }
    return color
}
internal val RING = (0 until SIDE * SIDE).filter { minOf(it % SIDE, it / SIDE, SIDE - 1 - it % SIDE).coerceAtMost(SIDE - 1 - it / SIDE) in 2..3 }.toIntArray()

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
        // Each row of the screen is made as wide as this first, then those that a row here covers are added up.
        rows(ABOVE + BOARD - firstRow) { k ->
            val y = firstRow + k
            val row = down[y]
            val sums = FloatArray(3 * BOARD)
            for (i in row.weights.indices) {
                val line = (row.first + i) * image.width
                val much = row.weights[i]
                for (x in 0 until BOARD) {
                    val column = across[x]
                    var r = 0f; var g = 0f; var b = 0f
                    for (j in column.weights.indices) {
                        val w = column.weights[j]
                        val p = image.pixels[line + column.first + j]
                        r += w * (p shr 16 and 0xFF); g += w * (p shr 8 and 0xFF); b += w * (p and 0xFF)
                    }
                    sums[3 * x] += much * r; sums[3 * x + 1] += much * g; sums[3 * x + 2] += much * b
                }
            }
            val tall = row.weights.sum()
            for (x in 0 until BOARD) {
                val all = tall * across[x].weights.sum()
                val at = y * BOARD + x
                red[at] = (sums[3 * x] / all + .5f).toInt(); green[at] = (sums[3 * x + 1] / all + .5f).toInt(); blue[at] = (sums[3 * x + 2] / all + .5f).toInt()
            }
        }
    }

    /** Blurs it a little, as the known pieces are: so the size that the board is shown at tells less. */
    private fun soften(plane: IntArray) {
        val from = IntArray(plane.size) // each pixel twice, and those beside it
        for (y in firstRow until ABOVE + BOARD) {
            val row = y * BOARD
            for (x in 1 until BOARD - 1) from[row + x] = plane[row + x - 1] + 2 * plane[row + x] + plane[row + x + 1]
            from[row] = 3 * plane[row] + plane[row + 1]
            from[row + BOARD - 1] = 3 * plane[row + BOARD - 1] + plane[row + BOARD - 2]
        }
        for (y in firstRow until ABOVE + BOARD) {
            val row = y * BOARD
            val above = max(firstRow, y - 1) * BOARD
            val below = min(ABOVE + BOARD - 1, y + 1) * BOARD
            for (x in 0 until BOARD) plane[row + x] = (from[above + x] + 2 * from[row + x] + from[below + x] + 8) / 16
        }
    }

    /** The colour of each square. */
    val grounds = listOf(red, green, blue).let { planes -> IntArray(64) { square -> groundOf(planes) { origin(square) + it / SIDE * BOARD + it % SIDE } } }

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
                    val x = square % 8 * SIDE + i % SIDE
                    val y = square / 8 * SIDE + i / SIDE
                    val grain = if (board == null) 0 else (board.grain(plane, x, y) - usual).let { if (marked[square]) it / 2 else it }
                    to[(ABOVE + y) * BOARD + x] = (own + grain).coerceIn(0, 255)
                }
            }
            for (i in 0 until ABOVE * BOARD) to[i] = to[ABOVE * BOARD + i % BOARD]
            soften(to)
        }
    }

    /** How far each pixel is from an empty board. */
    private val unlike: IntArray by lazy {
        IntArray(red.size) { min(MOST, abs(red[it] - groundRed[it]) + abs(green[it] - groundGreen[it]) + abs(blue[it] - groundBlue[it])) }
    }
    fun emptyOff(at: Int) = unlike[at]

    /** Whether nothing is inside that square but what a picture's compression leaves: no piece is so faint. */
    fun bare(square: Int): Boolean {
        var sum = 0
        for (y in INSIDE) for (x in INSIDE) sum += unlike[origin(square) + y * BOARD + x]
        return sum < 0.03 * INSIDE.count() * INSIDE.count() * MOST
    }

    /** Where the board is by its known picture: raised edges or a frame may have led the finder a little off. */
    fun aligned(): BoardRect {
        if (board == null) return rect
        /** How far this is from the picture moved by dx, dy and grown by that much, all in pixels of this view; or more than
         *  `most`, once it is that. */
        fun off(dx: Int, dy: Int, grown: Int, most: Int = Int.MAX_VALUE): Int {
            val from = IntArray(BOARD) { it + ((it - BOARD / 2) * -grown / BOARD.toFloat()).roundToInt() }
            var sum = 0
            for (y in 8 until BOARD - 8 step 2) {
                val row = (ABOVE + y) * BOARD
                val there = (ABOVE + from[y] - dy) * BOARD - dx
                for (x in 8 until BOARD - 8) {
                    val here = row + x
                    val at = there + from[x]
                    sum += min(MOST, abs(red[here] - groundRed[at]) + abs(green[here] - groundGreen[at]) + abs(blue[here] - groundBlue[at]))
                }
                if (sum > most) return sum
            }
            return sum
        }
        val now = off(0, 0, 0)
        var least = now
        var dx = 0
        var dy = 0
        for (x in -5..5) for (y in -5..5) { val sum = off(x, y, 0, least); if (sum < least) { least = sum; dx = x; dy = y } }
        var grown = 0
        for (by in -4..4) { val sum = off(dx, dy, by, least); if (sum < least) { least = sum; grown = by } }
        if (least * 10 > now * 9) return rect // half a pixel either way is the fit's own error
        val step = rect.size / BOARD
        return BoardRect(rect.x + (dx - grown / 2.0) * step, rect.y + (dy - grown / 2.0) * step, rect.size + grown * step)
    }

    fun KnownBoard.grain(plane: Int, x: Int, y: Int): Int {
        val by = SIDE / GRAIN
        return picture[(plane * 8 * GRAIN + y / by) * 8 * GRAIN + x / by].toInt() and 0xFF
    }

    companion object {
        private val INSIDE = 6..25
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

/** What the board looks like as if its pieces were of that set. step: 2 looks at every other pixel each way. rough: only
 *  which pieces there are and how far off they are is told, not by how much. limit: null once it is farther off than that. */
internal fun match(view: View, set: PieceSet, step: Int, rough: Boolean = false, limit: () -> Double = { Double.MAX_VALUE }): Match? {
    val covered = BooleanArray(view.red.size) // by the heads of tall pieces in the row below
    val seen = arrayOfNulls<Seen>(64)
    val off = IntArray(LETTERS.length + 1) // of each piece, then of none
    var sum = 0.0
    for (square in 63 downTo 0) { // from the bottom: what stands there is in front
        val origin = View.origin(square)
        var pixels = 0
        var empty = 0
        for (y in 0 until SIDE step step) for (x in 0 until SIDE step step) {
            val at = origin + y * BOARD + x
            if (covered[at]) continue
            pixels++
            empty += view.emptyOff(at)
        }
        val all = (pixels * MOST).toDouble().coerceAtLeast(1.0)
        if (empty / all < BARE) { seen[square] = CLEAN; continue }
        off[LETTERS.length] = empty
        var piece = LETTERS.length
        for (k in LETTERS.indices) {
            off[k] = view.off(set.sprites[k], origin, step, covered, if (rough) off[piece] else Int.MAX_VALUE)
            if (off[k] < off[piece] || off[k] == off[piece] && piece == LETTERS.length) piece = k
        }
        val best = off[piece]
        seen[square] = if (rough) Seen(LETTERS.getOrNull(piece), best / all, 0.0, empty / all, UNTOLD) else {
            var next = Int.MAX_VALUE
            for (k in off.indices) if (k != piece) next = min(next, off[k])
            Seen(LETTERS.getOrNull(piece), best / all, (next - best) / all, empty / all, KINGS.map { (off[it] - best) / all })
        }
        sum += best / all
        // The heads of tall pieces may take away from it again.
        if (!set.tall && sum > limit()) return null
        if (piece == LETTERS.length) continue
        val sprite = set.sprites[piece]
        for (y in 0 until sprite.height - SIDE) for (x in 0 until SIDE) {
            val at = origin + (y + SIDE - sprite.height) * BOARD + x
            if (at >= 0 && sprite.opacity(y * SIDE + x) > 24) covered[at] = true
        }
    }
    return Match(set, seen.map { it!! })
}
private const val BARE = 0.004 // the most that an empty square may be off
private val CLEAN = Seen(null, 0.0, 1.0, 0.0, listOf(1.0, 1.0))
private val UNTOLD = listOf(0.0, 0.0)

/** How far that piece is from what is on the square at `origin`, or more than `most` once it is that. */
private fun View.off(sprite: Sprite, origin: Int, step: Int, covered: BooleanArray, most: Int): Int {
    val pixels = sprite.pixels
    var sum = 0
    for (y in min(0, SIDE - sprite.height) until SIDE step step) {
        val line = origin + y * BOARD
        if (line < firstRow * BOARD) continue
        val row = (y - SIDE + sprite.height) * SIDE
        for (x in 0 until SIDE step step) {
            val at = line + x
            if (covered[at]) continue
            if (row < 0) { // a low one leaves the top of its square as it is
                sum += emptyOff(at)
                continue
            }
            val pixel = pixels[row + x]
            val through = 255 - (pixel ushr 24)
            if (y < 0 && through > 127) continue
            val here = when (through) {
                255 -> emptyOff(at)
                0 -> min(MOST, abs(red[at] - (pixel shr 16 and 0xFF)) + abs(green[at] - (pixel shr 8 and 0xFF)) + abs(blue[at] - (pixel and 0xFF)))
                else -> min(MOST, abs(red[at] - (pixel shr 16 and 0xFF) - groundRed[at] * through / 255) +
                    abs(green[at] - (pixel shr 8 and 0xFF) - groundGreen[at] * through / 255) +
                    abs(blue[at] - (pixel and 0xFF) - groundBlue[at] * through / 255))
            }
            // Over the square there may be another piece: what fits there speaks for this one, what does not against.
            sum += if (y < 0) here - MOST / 3 else here
        }
        if (y >= 0 && sum > most) return sum
    }
    return sum
}

/** The sets that fit best, at most `count`, the best first. Those that can't be among them any more are given up early. */
internal fun closest(view: View, sets: List<PieceSet>, step: Int, count: Int, off: (Match) -> Double = { it.off }): List<Match> {
    val best = DoubleArray(count) { Double.MAX_VALUE }
    val worst = AtomicReference(Double.MAX_VALUE) // of the best so far
    val next = AtomicInteger()
    return IntStream.range(0, sets.size).parallel().mapToObj { match(view, sets[next.getAndIncrement()], step, rough = true) { worst.get() }?.also { found ->
        if (!found.set.tall) synchronized(best) {
            if (found.off < best[count - 1]) { best[count - 1] = found.off; best.sort(); worst.set(min(best[count - 1], 2 * best[0] + 1)) } // farther than that, it never wins
        }
    } }.collect(Collectors.toList()).filterNotNull().sortedBy(off).take(count)
}

internal fun bestMatch(view: View, knowledge: Knowledge): Match {
    // The set of the last read first: it is most often the same again, and the closer the first, the sooner the rest give up.
    val last = knowledge.lastSet
    val sets = if (last == null) knowledge.sets else listOf(last) + (knowledge.sets - last)
    val likely = closest(view, closest(view, sets, 4, 24).map { it.set }, 2, 4)
    return likely.parallelStream().map { match(view, it.set, 1)!! }.collect(Collectors.toList()).minBy { it.off }.also { knowledge.lastSet = it.set }
}

// --- what is sure, and the rest of what a board shows ---------------------------------------------------------------

// Measured on thousands of drawn boards: no known set was read wrong with these.
private const val CLEAR = 0.012 // how much farther the next best piece must be, over the whole square
private const val CLEARER = 0.05 // and how much more when the set as a whole fits badly
private const val SURE = 0.8f // of the two likeliest pieces, how much the network must give the first: of heavily spoilt boards with unknown sets, some 4% of those read are wrong
private const val EXPLAINED = 0.92 // of what an empty square would leave unexplained, the most a piece may

/** The position on the screen: of a board shown on it, or else of one that a camera sees. rect: what [findBoard] found. */
fun read(image: RgbImage, knowledge: Knowledge, rect: BoardRect? = findBoard(image, knowledge)): Reading = try {
    readShown(image, knowledge, rect)
} catch (error: ReadError) {
    if (error.shown) throw error
    runCatching { readPhoto(image, knowledge) }.getOrElse { throw if (it is ReadError) error else it }
}

internal fun readShown(image: RgbImage, knowledge: Knowledge, rect: BoardRect? = findBoard(image, knowledge)): Reading {
    if (rect == null) throw ReadError("No whole chessboard found on the screen")
    if (rect.tall == rect.size) return readShown(image, rect, knowledge)
    val (made, there) = squared(image, rect)
    return readShown(made, there, knowledge).let { Reading(it.squares, it.labelsFlipped, rect, it.set) }
}

private fun readShown(image: RgbImage, rect: BoardRect, knowledge: Knowledge): Reading {
    val view = view(image, rect, knowledge)
    if (view.beside() != null) throw ReadError("No whole chessboard found on the screen")
    val match = bestMatch(view, knowledge)
    var symbols = match.seen.map { it.symbol }
    var set = match.set.name
    val doubt = match.doubt() ?: if (possible(symbols)) null else -1
    if (doubt != null) knowledge.pieces?.let { sure(it.seen(image, view.rect, view::bare)) }?.takeUnless(view::hidden)?.let { symbols = it; set = "" } ?: doubt.takeIf { it >= 0 }?.let { square ->
        throw ReadError("Unsure about the square ${square / 8 + 1} from the top, ${square % 8 + 1} from the left: is something drawn over the board?", view.board != null)
    }
    if (!possible(symbols)) throw ReadError("These pieces can't be told apart for sure", view.board != null)
    return Reading(highlights(if (view.board == null) view.markedAnew() else view.marked(match), symbols).mapIndexed { i, marked -> Square(symbols[i], marked) },
        flipped(image, view.rect, knowledge) ?: flippedByPlay(symbols), view.rect, set)
}

/** Whether something lies over the board: two squares beside each other seem empty and have one colour. */
internal fun View.hidden(symbols: List<Char?>): Boolean {
    val usual = List(2) { k -> listOf(16, 8, 0).sumOf { shift -> (0 until 64).filter { (it / 8 + it % 8) % 2 == k }.map { grounds[it] shr shift and 0xFF }.sorted()[16] shl shift } }
    val same = min(12, apart(usual[0], usual[1]) / 3)
    fun alike(a: Int, b: Int) = symbols[a] == null && symbols[b] == null && apart(grounds[a], grounds[b]) < same
    return (0 until 64).any { it % 8 < 7 && alike(it, it + 1) || it < 56 && alike(it, it + 8) }
}

/** What the network makes of the squares, if it is sure of every one and a game can have them; else null. */
internal fun sure(seen: List<Likely>): List<Char?>? {
    val kinds = seen.map { it.best(KINGS.toSet()) }.toMutableList()
    // Each side has one king, where it stands out most from what else would be there.
    fun asKing(square: Int, king: Int) = seen[square][king] / seen[square][seen[square].best(setOf(king))].coerceAtLeast(1e-6f)
    val doubts = mutableListOf<Float>() // how likely another reading is, for each that this one has a likelihood of 1
    val kings = KINGS.map { king ->
        val (there, next) = seen.indices.sortedByDescending { asKing(it, king) }
        doubts += asKing(next, king) / asKing(there, king).coerceAtLeast(1e-6f)
        there to king
    }
    for (square in seen.indices) if (kings.none { it.first == square }) doubts += seen[square][seen[square].best(KINGS.toSet() + kinds[square])] / seen[square][kinds[square]].coerceAtLeast(1e-6f)
    for ((square, king) in kings) kinds[square] = king
    return kinds.map { LETTERS.getOrNull(it) }.takeIf { doubts.max() < (1 - SURE) / SURE && possible(it) }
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
    val planes = arrayOf(red, green, blue)
    val plain = IntArray(64)
    val lit = IntArray(64)
    for (square in 0 until 64) {
        val sprite = match.seen[square].symbol?.let { match.set.sprites[LETTERS.indexOf(it)] }
        val front = match.seen.getOrNull(square + 8)?.symbol?.let { match.set.sprites[LETTERS.indexOf(it)] } // its head may reach in here
        val asPlain = IntArray(SIDE * SIDE)
        val asLit = IntArray(SIDE * SIDE)
        var count = 0
        for (i in 0 until SIDE * SIDE) {
            val x = i % SIDE
            val y = i / SIDE
            if (x !in 2..29 || y !in 2..29) continue // the next square's colour runs into this one
            fun Sprite.covers(row: Int) = row >= 0 && opacity(row * SIDE + x) > 4
            if (sprite?.covers(y - SIDE + sprite.height) == true || front?.covers(y - 2 * SIDE + front.height) == true) continue
            val at = View.origin(square) + y * BOARD + x
            var toPlain = 0
            var toLit = 0
            for (plane in 0..2) {
                val seen = planes[plane]
                val there = board.grain(plane, square % 8 * SIDE + x, square / 8 * SIDE + y)
                toPlain += abs(seen[at] - there)
                toLit += abs(seen[at] - (there + (board.highlight shr 16 - 8 * plane and 0xFF)) / 2)
            }
            asPlain[count] = toPlain; asLit[count++] = toLit
        }
        // The middle one: an arrow across the square does not count.
        asPlain.sort(0, count); asLit.sort(0, count)
        plain[square] = if (count == 0) 0 else asPlain[count / 2]
        lit[square] = if (count == 0) 0 else asLit[count / 2]
    }
    val rough = List(2) { kind -> (0 until 64).filter { (it / 8 + it % 8) % 2 == kind }.map { plain[it] }.sorted()[12] }
    // Another colour than the board's own also marks.
    return List(64) { lit[it] < plain[it] * 0.8 && plain[it] > rough[(it / 8 + it % 8) % 2] * 1.3 || plain[it] > max(45, 3 * rough[(it / 8 + it % 8) % 2]) }
}

/** Which squares are marked, on a board that is not known: little near the border of one, where pieces seldom reach, has the
 *  colour that others of its kind have, lighter or darker as it may be. So an arrow across a square is no mark. */
internal fun View.markedAnew(): List<Boolean> {
    fun kind(i: Int) = (i / 8 + i % 8) % 2
    val planes = listOf(red, green, blue)
    val usual = List(2) { k -> IntArray(3) { c -> (0 until 64).filter { kind(it) == k }.map { grounds[it] shr 16 - 8 * c and 0xFF }.sorted()[16].coerceAtLeast(1) } }
    return List(64) { square ->
        val own = usual[kind(square)]
        var like = 0; var all = 0
        for (i in BORDER) {
            val at = View.origin(square) + i / SIDE * BOARD + i % SIDE
            val light = planes.sumOf { it[at] }
            if (light < BLACK) continue // cut off there
            all++
            val shade = (light.toDouble() / own.sum()).coerceIn(0.4, 1.3) // an edge that is cut off runs into black
            if (planes.indices.sumOf { abs(planes[it][at] - own[it] * shade) } < LIKE) like++
        }
        all >= BORDER.size / 3 && like < all * 0.42
    }
}
private val BORDER = (0 until SIDE * SIDE).filter { minOf(it % SIDE, it / SIDE, SIDE - 1 - it % SIDE).coerceAtMost(SIDE - 1 - it / SIDE) in 2..4 }
private const val LIKE = 36 // the three colours together
private const val BLACK = 90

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
            val corners = cells.map { Corner(corner(image, rect, it, corner % 2 == 1, corner / 2 == 1)) }
            val fonts = knowledge.glyphs.chunked(16).map { font -> names.map { name -> font.first { it.letter == name } } }
            // Every font at every height: how well each place fits the letters as they are, then turned.
            val fits = IntStream.range(0, 9 * fonts.size).parallel().mapToObj { k ->
                val glyphs = fonts[k / 9].map { it.drawn(6 + k % 9) }
                fun sums(of: (Int) -> Drawn): FloatArray { // dark on light squares and light on dark ones, or the other way round
                    val all = Array(2) { FloatArray(CORNER * CORNER) }
                    for (i in 0..7) corners[i].addLikeness(of(i), all[i % 2])
                    return FloatArray(CORNER * CORNER) { (abs(all[0][it]) + abs(all[1][it])) / 8 }
                }
                sums { glyphs[it] } to sums { glyphs[7 - it] }
            }.collect(Collectors.toList())
            for ((straight, reversed) in fits) for (place in 0 until CORNER * CORNER) {
                val a = straight[place].toDouble()
                val b = reversed[place].toDouble()
                if (a > best) { if (turned) other = best; best = a; turned = false } else if (turned && a > other) other = a
                if (b > best) { if (!turned) other = best; best = b; turned = true } else if (!turned && b > other) other = b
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

/** A corner of a square, with the sums of what is above and left of each pixel, and of its squares: so that of any part is known at once. */
private class Corner(val light: FloatArray) {
    private val sums = DoubleArray((CORNER + 1) * (CORNER + 1))
    private val squares = DoubleArray(sums.size)

    init {
        for (y in 0 until CORNER) for (x in 0 until CORNER) {
            val at = (y + 1) * (CORNER + 1) + x + 1
            val v = light[y * CORNER + x].toDouble()
            sums[at] = v + sums[at - 1] + sums[at - CORNER - 1] - sums[at - CORNER - 2]
            squares[at] = v * v + squares[at - 1] + squares[at - CORNER - 1] - squares[at - CORNER - 2]
        }
    }

    private fun of(all: DoubleArray, x: Int, y: Int, w: Int, h: Int): Double {
        val top = y * (CORNER + 1) + x
        val bottom = top + h * (CORNER + 1)
        return all[bottom + w] - all[bottom] - all[top + w] + all[top]
    }

    /** Adds how that glyph correlates with each place here, by the place of its top left: from -1 to 1. */
    fun addLikeness(glyph: Drawn, out: FloatArray) {
        val w = glyph.width
        val h = glyph.height
        for (y in 0..CORNER - h) for (x in 0..CORNER - w) {
            val sum = of(sums, x, y, w, h)
            val spread = of(squares, x, y, w, h) - sum * sum / (w * h)
            if (spread <= 4.0 * w * h) continue
            var product = 0f
            for (gy in 0 until h) {
                val row = (y + gy) * CORNER + x
                val own = gy * w
                for (gx in 0 until w) product += light[row + gx] * glyph.ink[own + gx]
            }
            out[y * CORNER + x] += (product / kotlin.math.sqrt(glyph.own * spread)).toFloat()
        }
    }
}

/** From where the pieces are, if that leaves no doubt: most pawns, and the armies far on their own sides. */
internal fun flippedByPlay(symbols: List<Char?>): Boolean? {
    fun rows(white: Boolean) = symbols.indices.filter { symbols[it]?.isUpperCase() == white && symbols[it] != null }.map { it / 8 }
    if (symbols.count { it?.lowercaseChar() == 'p' } < 8) return null
    val apart = rows(true).average() - rows(false).average()
    return if (abs(apart) > 2.5) apart < 0 else null
}
