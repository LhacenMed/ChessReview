package com.lhacenmed.chessreview.capture.reading

import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Finds a chessboard on a screen by what makes it one, whatever its colours, size and place: where four squares meet,
// those across from each other are alike and those beside each other are not, and such points lie on a grid.

/** A screenshot: 0xRRGGBB per pixel, row by row from the top left. */
class RgbImage(val width: Int, val height: Int, val pixels: IntArray)

/** x, y: the top left corner; size: the width of the whole board; tall: its height, another one only in a picture or a video
 *  that was stretched. All in pixels, and seldom whole ones. */
data class BoardRect(val x: Double, val y: Double, val size: Double, val tall: Double = size)

internal const val SMALLEST = 9 // pixels of a square, in the size the search is made at
private const val LEAST_NODES = 12 // of the 49 points where four squares meet
private const val LEAST_SQUARES = 42 // of the 64 that have the colour they should
private const val CUT = 0.4 // of a square, how much of the outer ones the screen may cut off

/** The largest clear board on the screen, or null. */
fun findBoard(image: RgbImage, knowledge: Knowledge): BoardRect? {
    val fitting = max(1, (min(image.width, image.height) / 540.0).roundToInt())
    var best: Found? = null
    // First at the size most boards show well at, then coarser for rough boards, then finer for tiny ones.
    for (scale in listOf(fitting, fitting * 2, fitting * 4, 1).distinct()) {
        val search = Search(shrink(image, scale), knowledge)
        for (stretched in listOf(false, true)) {
            for (found in search.boards(stretched)) {
                val full = Found(found.x * scale, found.y * scale, found.side * scale, found.squares, found.tall * scale)
                if (best == null || full.weight > best.weight) best = full
            }
            if (best != null && best.squares >= 54) break
        }
        if (best != null && best.squares >= 54) break
    }
    return best?.let { if (it.tall == it.side) refine(image, it) else BoardRect(it.x, it.y, it.side * 8, it.tall * 8) }
}

/** The picture made as much taller or lower as the board in it needs to be as tall as wide, and where the board is then. */
internal fun squared(image: RgbImage, rect: BoardRect): Pair<RgbImage, BoardRect> {
    val by = rect.size / rect.tall
    val height = (image.height * by).roundToInt()
    val pixels = IntArray(image.width * height)
    rows(height) { y ->
        val from = ((y + .5) / by - .5).coerceIn(0.0, image.height - 1.0)
        val above = from.toInt()
        val part = ((from - above) * 256).toInt()
        val below = min(above + 1, image.height - 1)
        for (x in 0 until image.width) {
            val p = image.pixels[above * image.width + x]
            val q = image.pixels[below * image.width + x]
            fun mix(shift: Int) = ((p shr shift and 0xFF) * (256 - part) + (q shr shift and 0xFF) * part shr 8) shl shift
            pixels[y * image.width + x] = mix(16) or mix(8) or mix(0)
        }
    }
    val made = RgbImage(image.width, height, pixels)
    return made to refine(made, Found(rect.x, rect.y * by, rect.size / 8, 0))
}

/** side: how wide one square is; tall: how tall; squares: how many have the colour they should. */
internal class Found(val x: Double, val y: Double, val side: Double, val squares: Int, val tall: Double = side) { val weight get() = side * squares * squares }

/** Three planes, 0 to 255. */
internal class Small(val width: Int, val height: Int, val planes: Array<IntArray>)

internal fun shrink(image: RgbImage, by: Int): Small {
    val width = image.width / by
    val height = image.height / by
    val red = IntArray(width * height); val green = IntArray(width * height); val blue = IntArray(width * height)
    val n = by * by
    rows(height) { y ->
        for (x in 0 until width) {
            var r = 0; var g = 0; var b = 0
            for (dy in 0 until by) {
                val row = (y * by + dy) * image.width + x * by
                for (at in row until row + by) { val p = image.pixels[at]; r += p shr 16 and 0xFF; g += p shr 8 and 0xFF; b += p and 0xFF }
            }
            val i = y * width + x
            red[i] = r / n; green[i] = g / n; blue[i] = b / n
        }
    }
    return Small(width, height, arrayOf(red, green, blue))
}

/** Runs it for each row, on all cores: in bands, as a row alone is little work. */
internal inline fun rows(count: Int, crossinline of: (Int) -> Unit) {
    val band = 32
    IntStream.range(0, (count + band - 1) / band).parallel().forEach { for (y in it * band until min(count, (it + 1) * band)) of(y) }
}

internal class Search(private val image: Small, private val knowledge: Knowledge) {
    val width = image.width
    val height = image.height
    private val means = Array(3) { c -> mean3(image.planes[c]) } // of the 3 x 3 pixels around each
    val signs = ByteArray(width * height) // 1 or -1 where four squares may meet: which two of them are the light ones

    private fun mean3(plane: IntArray): IntArray {
        val out = IntArray(plane.size)
        rows(height) { y ->
            if (y == 0 || y == height - 1) return@rows
            val row = y * width
            fun column(x: Int) = plane[row - width + x] + plane[row + x] + plane[row + width + x]
            var left = column(0)
            var middle = column(1)
            for (x in 1 until width - 1) {
                val right = column(x + 1)
                out[row + x] = (left + middle + right) / 9
                left = middle; middle = right
            }
        }
        return out
    }

    private fun markNodes() {
        val strength = IntArray(width * height)
        rows(height) { y ->
            if (y < 4 || y >= height - 4) return@rows
            for (x in 4 until width - 4) {
                // The corner is between this pixel and the one up left of it; the pixels right at the edges are left out.
                val above = (y - 3) * width + x
                val below = (y + 2) * width + x
                var contrast = 0; var unlike = 0; var sum = 0
                for (c in 0..2) {
                    val m = means[c]
                    val a = m[above - 3]; val b = m[above + 2]; val d = m[below - 3]; val e = m[below + 2]
                    val u = a + e - b - d
                    contrast += abs(u); sum += u
                    unlike += abs(a - e) + abs(b - d)
                }
                if (contrast > 24 && contrast > unlike * 5 / 4) strength[y * width + x] = if (sum >= 0) contrast - unlike else unlike - contrast
            }
        }
        for (y in 4 until height - 4) for (x in 4 until width - 4) {
            val i = y * width + x
            val own = abs(strength[i])
            if (own != 0 && most(strength, i, own)) sign(i, if (strength[i] > 0) 1 else -1)
        }
    }

    /** Whether none of the 5 x 5 around is stronger. */
    private fun most(strength: IntArray, i: Int, own: Int): Boolean {
        for (dy in -2..2) for (dx in -2..2) {
            val other = abs(strength[i + dy * width + dx])
            if (other > own || other == own && (dy < 0 || dy == 0 && dx < 0)) return false
        }
        return true
    }

    private val close = ByteArray(width * height) // which signs there are within a pixel: 1 for the sign 1, 2 for -1

    private fun sign(i: Int, sign: Int) {
        signs[i] = sign.toByte()
        val bit = if (sign > 0) 1 else 2
        for (dy in -1..1) for (dx in -1..1) { val at = i + dy * width + dx; close[at] = (close[at].toInt() or bit).toByte() }
    }

    private fun isClose(x: Int, y: Int, sign: Int) = x in 0 until width && y in 0 until height && close[y * width + x].toInt() and (if (sign > 0) 1 else 2) != 0

    /** The marked point with that sign nearest to (x, y), as its index, or -1. */
    fun near(x: Double, y: Double, sign: Int, reach: Int): Int {
        val cx = x.roundToInt()
        val cy = y.roundToInt()
        var found = -1
        var least = Double.MAX_VALUE
        for (ny in max(0, cy - reach)..min(height - 1, cy + reach)) for (nx in max(0, cx - reach)..min(width - 1, cx + reach)) {
            if (signs[ny * width + nx].toInt() != sign) continue
            val off = (nx - x) * (nx - x) + (ny - y) * (ny - y)
            if (off < least) { least = off; found = ny * width + nx }
        }
        return found
    }

    /** The columns of the marked points in each row. */
    val marks: Array<IntArray> by lazy {
        Array(height) { y ->
            val row = y * width
            var count = 0
            for (x in 0 until width) if (signs[row + x].toInt() != 0) count++
            val out = IntArray(count)
            count = 0
            for (x in 0 until width) if (signs[row + x].toInt() != 0) out[count++] = x
            out
        }
    }

    init { markNodes() }

    /** stretched: those whose squares are not as tall as wide. */
    fun boards(stretched: Boolean = false): List<Found> {
        val used = BooleanArray(width * height) // on a grid that was followed already
        val found = mutableListOf<Found>()
        for (y in 0 until height) for (x in marks[y]) {
            val start = y * width + x
            if (used[start]) continue
            val sign = signs[start].toInt()
            for (next in marks[y]) {
                val side = next - x
                if (side < SMALLEST) continue
                if (side > width / 7) break
                if (signs[y * width + next].toInt() != -sign) continue
                val tall = tall(x, next, y, sign, stretched)
                if (tall == 0) continue
                val nodes = follow(x, y, side.toDouble(), tall.toDouble(), sign)
                if (nodes.size < LEAST_NODES) continue
                val board = fit(nodes, stretched)
                if (board != null) found += board
                if (board != null || nodes.size > 30) nodes.each { _, _, at -> used[at] = true }
                if (used[start]) break
            }
        }
        return found
    }

    /** How tall the square between those two points is, up or down: one whole square of a board must be there. 0: none is. */
    private fun tall(x: Int, next: Int, y: Int, sign: Int, stretched: Boolean): Int {
        fun there(down: Int) = isClose(x, y + down, -sign) && isClose(next, y + down, sign)
        val side = next - x
        if (!stretched) return if (there(side) || there(-side)) side else 0
        for (off in side / 20 + 1..side * 3 / 5) { // from what is nearest to a square
            if (side - off >= side * 3 / 5 && (there(side - off) || there(off - side))) return side - off
            if (there(side + off) || there(-side - off)) return side + off
        }
        return 0
    }

    /** Points of a grid, by their column and row from the first one, -6 to 6 each. */
    private inner class Nodes {
        val at = IntArray(13 * 13) { -1 }
        var size = 0
        operator fun get(col: Int, row: Int) = at[(row + 6) * 13 + col + 6]
        operator fun set(col: Int, row: Int, to: Int) { at[(row + 6) * 13 + col + 6] = to; size++ }
        inline fun each(of: (col: Int, row: Int, at: Int) -> Unit) { for (i in at.indices) if (at[i] >= 0) of(i % 13 - 6, i / 13 - 6, at[i]) }
    }

    /** The points of the grid through (x, y): each looked for where the last says. */
    private fun follow(x: Int, y: Int, guess: Double, guessTall: Double, sign: Int): Nodes {
        val nodes = Nodes()
        nodes[0, 0] = y * width + x
        val queue = IntArray(13 * 13)
        var first = 0
        var last = 1
        queue[0] = 6 * 13 + 6
        var side = guess
        var tall = guessTall
        val even = guess == guessTall
        while (first < last) {
            val col = queue[first] % 13 - 6
            val row = queue[first++] / 13 - 6
            val at = nodes[col, row]
            for (k in 0 until STEPS.size) {
                val dc = ACROSS[k]
                val dr = DOWN[k]
                val c = col + dc
                val r = row + dr
                if (abs(c) > 6 || abs(r) > 6 || nodes[c, r] >= 0) continue
                val hit = near(at % width + dc * side, at / width + dr * tall, if ((c + r) % 2 == 0) sign else -sign, max(abs(dc), abs(dr)))
                if (hit < 0) continue
                nodes[c, r] = hit
                queue[last++] = (r + 6) * 13 + c + 6
                val far = max(abs(c), abs(r)) // the farther, the better it tells the side
                if (far < 2) continue
                val measured = if (abs(c) == far) (hit % width - x).toDouble() / c else (hit / width - y).toDouble() / r
                if (even) { if (abs(measured - side) < 1.5) { side = measured; tall = measured } }
                else if (abs(c) == far) { if (abs(measured - side) < 1.5) side = measured }
                else if (abs(measured - tall) < 1.5) tall = measured
            }
        }
        return nodes
    }

    /** The board those points are of: the 8 x 8 squares around them that have the two colours in turn. */
    private fun fit(nodes: Nodes, stretched: Boolean): Found? {
        var best: Found? = null
        var inside = nodes
        // Points that only happen to be in line with the board are left out the second time.
        repeat(2) {
            val grid = Grid(inside, stretched)
            if (!(min(grid.side, grid.tall) >= SMALLEST)) return null
            var firstCol = 6; var lastCol = -6; var firstRow = 6; var lastRow = -6
            inside.each { col, row, _ -> firstCol = min(firstCol, col); lastCol = max(lastCol, col); firstRow = min(firstRow, row); lastRow = max(lastRow, row) }
            var left = 0
            var top = 0
            best = null
            // The windows overlap: the colour of each square is worked out once. They start at -7 to 5 and are 8 squares wide.
            val known = BooleanArray(20 * 20)
            val all = IntArray(3 * 20 * 20)
            val colors = IntArray(3 * 64)
            val pixels = IntArray(4)
            for (col in min(lastCol - 7, firstCol - 1)..max(lastCol - 7, firstCol - 1)) for (row in min(lastRow - 7, firstRow - 1)..max(lastRow - 7, firstRow - 1)) {
                val x = grid.left + col * grid.side
                val y = grid.top + row * grid.tall
                val slack = grid.side * CUT
                if (x < -slack || y < -slack || x + 8 * grid.side > width + slack || y + 8 * grid.tall > height + slack) continue
                for (i in 0 until 64) {
                    val across = col + i % 8
                    val down = row + i / 8
                    val at = (down + 7) * 20 + across + 7
                    if (!known[at]) {
                        for (k in 0..3) pixels[k] = pixel(grid.left + (across + CORNERS[2 * k]) * grid.side, grid.top + (down + CORNERS[2 * k + 1]) * grid.tall)
                        middles(pixels, all, at)
                        known[at] = true
                    }
                    for (c in 0..2) colors[3 * i + c] = all[3 * at + c]
                }
                val squares = alike(false, colors)
                if (squares > (best?.squares ?: 0)) { best = Found(x, y, grid.side, squares, grid.tall); left = col; top = row }
            }
            if (best == null) return null
            val kept = Nodes()
            inside.each { col, row, at -> if (col in left + 1..left + 7 && row in top + 1..top + 7) kept[col, row] = at }
            inside = kept
            if (inside.size < LEAST_NODES) return null
        }
        return best?.takeIf { it.squares >= LEAST_SQUARES }
    }

    /** Least squares of x = left + col * side and y = top + row * tall, which are one unless it is stretched. */
    private inner class Grid(nodes: Nodes, stretched: Boolean) {
        val side: Double
        val tall: Double
        val left: Double
        val top: Double

        init {
            val n = nodes.size.toDouble()
            var cols = 0.0; var rows = 0.0; var xs = 0.0; var ys = 0.0
            nodes.each { col, row, at -> cols += col; rows += row; xs += at % width; ys += at / width }
            cols /= n; rows /= n; xs /= n; ys /= n
            var overX = 0.0; var overY = 0.0; var underX = 0.0; var underY = 0.0
            nodes.each { col, row, at ->
                overX += (col - cols) * (at % width - xs); overY += (row - rows) * (at / width - ys)
                underX += (col - cols) * (col - cols); underY += (row - rows) * (row - rows)
            }
            side = if (stretched) overX / underX else (overX + overY) / (underX + underY)
            tall = if (stretched) overY / underY else side
            left = xs - cols * side
            top = ys - rows * tall
        }
    }

    /** The pixel there, or the nearest that has others around it. */
    fun pixel(x: Double, y: Double) = y.roundToInt().coerceIn(1, height - 2) * width + x.roundToInt().coerceIn(1, width - 2)

    /** Takes away the marks that are on the stripes a camera sees on a screen: around a corner of squares the colours stay
     *  the same farther away. */
    fun leaveOutStripes() {
        for (i in signs.indices) {
            if (signs[i].toInt() == 0) continue
            val x = i % width
            val y = i / width
            var contrast = 0; var change = 0
            if (x in 7 until width - 7 && y in 7 until height - 7) for (m in means) {
                val (a, b) = m[i - 3 * width - 3] to m[i - 3 * width + 2]
                val (d, e) = m[i + 2 * width - 3] to m[i + 2 * width + 2]
                contrast += abs(a + e - b - d)
                change += abs(a - m[i - 6 * width - 6]) + abs(b - m[i - 6 * width + 5]) + abs(d - m[i + 5 * width - 6]) + abs(e - m[i + 5 * width + 5])
            }
            if (change >= contrast) signs[i] = 0
        }
    }

    /** How many of the 64 squares clearly have the colour of the others of their kind, and not of the other kind.
     *  at: the pixel where a point of the board is, in squares from its top left. */
    inline fun clearlyAlike(at: (Double, Double) -> Int): Int {
        val n = MORE.size / 2
        val colors = IntArray(3 * 64)
        val pixels = IntArray(n)
        for (i in 0 until 64) {
            for (k in 0 until n) pixels[k] = at(i % 8 + MORE[2 * k], i / 8 + MORE[2 * k + 1])
            middles(pixels, colors, i)
        }
        return alike(true, colors)
    }

    /** The colour of a square: of those pixels, near its corners, where pieces seldom reach, those in the middle. */
    fun middles(pixels: IntArray, colors: IntArray, square: Int) {
        val values = IntArray(pixels.size)
        for (c in 0..2) {
            for (k in values.indices) values[k] = means[c][pixels[k]]
            values.sort()
            var sum = 0
            for (k in values.size / 4 until values.size * 3 / 4) sum += values[k]
            colors[3 * square + c] = sum * 2 / values.size
        }
    }

    /** How many of the 64 squares, with these colours, have that of the others of their kind, and not of the other kind. */
    fun alike(strict: Boolean, colors: IntArray): Int {
        fun kind(i: Int) = (i / 8 + i % 8) % 2
        val kinds = IntArray(6)
        val values = IntArray(32)
        for (kind in 0..1) for (c in 0..2) {
            for (k in 0 until 32) { val row = k / 4; values[k] = colors[3 * (row * 8 + k % 4 * 2 + (row + kind) % 2) + c] }
            values.sort()
            kinds[3 * kind + c] = values[16]
        }
        fun off(i: Int, kind: Int) = abs(colors[3 * i] - kinds[3 * kind]) + abs(colors[3 * i + 1] - kinds[3 * kind + 1]) + abs(colors[3 * i + 2] - kinds[3 * kind + 2])
        val apart = abs(kinds[0] - kinds[3]) + abs(kinds[1] - kinds[4]) + abs(kinds[2] - kinds[5])
        if (apart < 12) return 0
        if (strict) return if (apart < 30) 0 else (0 until 64).count { off(it, kind(it)) * 2 < apart }
        val regular = (0 until 64).count { i -> val kind = kind(i); off(i, kind) < off(i, 1 - kind) && off(i, kind) < max(40, apart) }
        if (regular !in 20 until LEAST_SQUARES) return regular
        // Some known boards have more colours than two.
        val known = knowledge.boards.maxOfOrNull { board ->
            (0 until 64).count { i -> val own = board.squares[i]; abs(colors[3 * i] - (own shr 16 and 0xFF)) + abs(colors[3 * i + 1] - (own shr 8 and 0xFF)) + abs(colors[3 * i + 2] - (own and 0xFF)) < 40 }
        } ?: 0
        return if (known >= 50) known else regular
    }

    companion object {
        val STEPS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, -1 to 1, 1 to -1, -1 to -1, 2 to 0, -2 to 0, 0 to 2, 0 to -2)
        private val ACROSS = IntArray(STEPS.size) { STEPS[it].first }
        private val DOWN = IntArray(STEPS.size) { STEPS[it].second }
        /** Places in a square: x, then y. */
        val CORNERS = doubleArrayOf(0.12, 0.12, 0.88, 0.12, 0.12, 0.88, 0.88, 0.88)
        val MORE = CORNERS + CORNERS.toList().chunked(2).flatMap { (x, y) -> listOf(x, (y - 0.5) * 0.8 + 0.5, (x - 0.5) * 0.8 + 0.5, y) } // stripes over a photo are not at all of them
    }
}

/** The board to a fraction of a pixel: where its nine lines each way are sharpest. */
private fun refine(image: RgbImage, found: Found): BoardRect {
    val reach = max(3, (found.side / 12).roundToInt())
    /** How sharp the change is at each whole place around the nine lines, next to the corners of the squares. */
    fun lines(across: Boolean): Array<DoubleArray> = Array(9) { line ->
        val (start, along) = if (across) found.x to found.y else found.y to found.x
        val middle = (start + line * found.side).roundToInt()
        val limit = if (across) image.width else image.height
        val strength = DoubleArray(2 * reach + 1) { k ->
            val at = middle - reach + k
            if (at < 1 || at >= limit) return@DoubleArray 0.0
            var sum = 0.0
            for (square in 0 until 8) for (part in PARTS) {
                val (from, to) = (along + (square + part.start) * found.side).roundToInt() to (along + (square + part.endInclusive) * found.side).roundToInt()
                var r = 0; var g = 0; var b = 0
                for (i in max(0, from)..min(to, (if (across) image.height else image.width) - 1)) {
                    val p = if (across) image.pixels[i * image.width + at] else image.pixels[at * image.width + i]
                    val q = if (across) image.pixels[i * image.width + at - 1] else image.pixels[(at - 1) * image.width + i]
                    r += (p shr 16 and 0xFF) - (q shr 16 and 0xFF); g += (p shr 8 and 0xFF) - (q shr 8 and 0xFF); b += (p and 0xFF) - (q and 0xFF)
                }
                sum += abs(r) + abs(g) + abs(b)
            }
            sum
        }
        val most = strength.max()
        if (most > 0) for (k in strength.indices) strength[k] /= most
        strength
    }
    val (columns, rows) = lines(true) to lines(false)
    fun score(of: Array<DoubleArray>, start: Double, from: Double, side: Double): Double {
        var sum = 0.0
        for (line in 0..8) {
            val at = from + line * side - ((start + line * found.side).roundToInt() - reach)
            val low = kotlin.math.floor(at).toInt()
            if (low < 0 || low + 1 > 2 * reach) continue
            sum += of[line][low] * (low + 1 - at) + of[line][low + 1] * (at - low)
        }
        return sum
    }
    var best = BoardRect(found.x, found.y, found.side * 8)
    var most = -1.0
    val steps = reach * 4
    for (grown in -steps..steps) {
        val side = found.side + grown / 32.0
        fun start(of: Array<DoubleArray>, start: Double): Pair<Double, Double> {
            var most = -1.0
            var at = start
            for (step in -steps..steps) {
                val from = start - grown / 8.0 + step / 4.0
                val score = score(of, start, from, side)
                if (score > most) { most = score; at = from }
            }
            return most to at
        }
        val (x, y) = start(columns, found.x) to start(rows, found.y)
        if (x.first + y.first > most) { most = x.first + y.first; best = BoardRect(x.second, y.second, side * 8) }
    }
    return best
}

private val PARTS = listOf(0.05..0.18, 0.82..0.95)
