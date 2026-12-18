package com.lhacenmed.chessreview.capture.reading

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Finds a chessboard on a screen by what makes it one, whatever its colours, size and place: where four squares meet,
// those across from each other are alike and those beside each other are not, and such points lie on a grid.

/** A screenshot: 0xRRGGBB per pixel, row by row from the top left. */
class RgbImage(val width: Int, val height: Int, val pixels: IntArray)

/** x, y: the top left corner; size: the side of the whole board. All in pixels, and seldom whole ones. */
data class BoardRect(val x: Double, val y: Double, val size: Double)

internal const val SMALLEST = 9 // pixels of a square, in the size the search is made at
private const val LEAST_NODES = 12 // of the 49 points where four squares meet
private const val LEAST_SQUARES = 42 // of the 64 that have the colour they should

/** The largest clear board on the screen, or null. */
fun findBoard(image: RgbImage, knowledge: Knowledge): BoardRect? {
    val fitting = max(1, (min(image.width, image.height) / 540.0).roundToInt())
    var best: Found? = null
    // First at the size most boards show well at, then coarser for rough boards, then finer for tiny ones.
    for (scale in listOf(fitting, fitting * 2, fitting * 4, 1).distinct()) {
        for (found in Search(shrink(image, scale), knowledge).boards()) {
            val full = Found(found.x * scale, found.y * scale, found.side * scale, found.squares)
            if (best == null || full.weight > best.weight) best = full
        }
        if (best != null && best.squares >= 54) break
    }
    return best?.let { refine(image, it) }
}

/** side: of one square; squares: how many have the colour they should. */
internal class Found(val x: Double, val y: Double, val side: Double, val squares: Int) { val weight get() = side * squares * squares }

/** Three planes, 0 to 255. */
internal class Small(val width: Int, val height: Int, val planes: Array<IntArray>)

internal fun shrink(image: RgbImage, by: Int): Small {
    val (width, height) = image.width / by to image.height / by
    val planes = Array(3) { IntArray(width * height) }
    for (y in 0 until height) for (x in 0 until width) {
        var r = 0; var g = 0; var b = 0
        for (dy in 0 until by) {
            val row = (y * by + dy) * image.width + x * by
            for (dx in 0 until by) { val p = image.pixels[row + dx]; r += p shr 16 and 0xFF; g += p shr 8 and 0xFF; b += p and 0xFF }
        }
        val (i, n) = y * width + x to by * by
        planes[0][i] = r / n; planes[1][i] = g / n; planes[2][i] = b / n
    }
    return Small(width, height, planes)
}

internal class Search(private val image: Small, private val knowledge: Knowledge) {
    val width = image.width
    val height = image.height
    private val means = Array(3) { c -> mean3(image.planes[c]) } // of the 3 x 3 pixels around each
    val signs = ByteArray(width * height) // 1 or -1 where four squares may meet: which two of them are the light ones

    private fun mean3(plane: IntArray): IntArray {
        val out = IntArray(plane.size)
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            val i = y * width + x
            out[i] = (plane[i - width - 1] + plane[i - width] + plane[i - width + 1] + plane[i - 1] + plane[i] + plane[i + 1] +
                plane[i + width - 1] + plane[i + width] + plane[i + width + 1]) / 9
        }
        return out
    }

    fun markNodes() {
        val strength = IntArray(width * height)
        for (y in 4 until height - 4) for (x in 4 until width - 4) {
            // The corner is between this pixel and the one up left of it; the pixels right at the edges are left out.
            val (above, below) = (y - 3) * width + x to (y + 2) * width + x
            var contrast = 0; var unlike = 0; var sum = 0
            for (c in 0..2) {
                val m = means[c]
                val (a, b) = m[above - 3] to m[above + 2]
                val (d, e) = m[below - 3] to m[below + 2]
                val u = a + e - b - d
                contrast += abs(u); sum += u
                unlike += abs(a - e) + abs(b - d)
            }
            if (contrast > 24 && contrast > unlike * 5 / 4) strength[y * width + x] = if (sum >= 0) contrast - unlike else unlike - contrast
        }
        for (y in 4 until height - 4) for (x in 4 until width - 4) {
            val i = y * width + x
            val own = abs(strength[i])
            if (own == 0) continue
            var most = true
            for (dy in -2..2) for (dx in -2..2) {
                val other = abs(strength[i + dy * width + dx])
                if (other > own || other == own && (dy < 0 || dy == 0 && dx < 0)) most = false
            }
            if (most) signs[i] = if (strength[i] > 0) 1 else -1
        }
    }

    /** The marked point with that sign nearest to (x, y), as its index, or -1. */
    fun near(x: Double, y: Double, sign: Int, reach: Int): Int {
        val (cx, cy) = x.roundToInt() to y.roundToInt()
        var found = -1
        var least = Double.MAX_VALUE
        for (ny in max(0, cy - reach)..min(height - 1, cy + reach)) for (nx in max(0, cx - reach)..min(width - 1, cx + reach)) {
            if (signs[ny * width + nx].toInt() != sign) continue
            val off = (nx - x) * (nx - x) + (ny - y) * (ny - y)
            if (off < least) { least = off; found = ny * width + nx }
        }
        return found
    }

    fun boards(): List<Found> {
        markNodes()
        val rows = Array(height) { y -> (0 until width).filter { signs[y * width + it].toInt() != 0 }.toIntArray() }
        val used = BooleanArray(width * height) // on a grid that was followed already
        val found = mutableListOf<Found>()
        for (y in 0 until height) for (x in rows[y]) {
            val start = y * width + x
            if (used[start]) continue
            val sign = signs[start].toInt()
            for (next in rows[y]) {
                val side = next - x
                if (side < SMALLEST || side > width / 7 || signs[y * width + next].toInt() != -sign) continue
                // One whole square of it must be there, up or down.
                val down = listOf(side, -side).firstOrNull {
                    near(x.toDouble(), (y + it).toDouble(), -sign, 1) >= 0 && near(next.toDouble(), (y + it).toDouble(), sign, 1) >= 0
                } ?: continue
                val nodes = follow(x, y, side.toDouble(), sign)
                if (nodes.size < LEAST_NODES) continue
                val board = fit(nodes)
                if (board != null) found += board
                if (board != null || nodes.size > 30) nodes.values.forEach { used[it] = true }
                if (used[start] || down == 0) break
            }
        }
        return found
    }

    /** The points of the grid through (x, y), by their column and row from there: each looked for where the last says. */
    private fun follow(x: Int, y: Int, guess: Double, sign: Int): Map<Pair<Int, Int>, Int> {
        val nodes = LinkedHashMap<Pair<Int, Int>, Int>()
        nodes[0 to 0] = y * width + x
        val queue = ArrayDeque(listOf(0 to 0))
        var side = guess
        while (queue.isNotEmpty()) {
            val (col, row) = queue.removeFirst()
            val at = nodes.getValue(col to row)
            for ((dc, dr) in STEPS) {
                val to = col + dc to row + dr
                if (to in nodes || abs(to.first) > 6 || abs(to.second) > 6) continue
                val distance = max(abs(dc), abs(dr))
                val hit = near(at % width + dc * side, at / width + dr * side, if ((to.first + to.second) % 2 == 0) sign else -sign, if (distance == 1) 1 else 2)
                if (hit < 0) continue
                nodes[to] = hit
                queue += to
                val far = max(abs(to.first), abs(to.second)) // the farther, the better it tells the side
                val measured = if (abs(to.first) == far) (hit % width - x).toDouble() / to.first else (hit / width - y).toDouble() / to.second
                if (far >= 2 && abs(measured - side) < 1.5) side = measured
            }
        }
        return nodes
    }

    /** The board those points are of: the 8 x 8 squares around them that have the two colours in turn. */
    private fun fit(nodes: Map<Pair<Int, Int>, Int>): Found? {
        var best: Found? = null
        var inside = nodes
        // Points that only happen to be in line with the board are left out the second time.
        repeat(2) {
            val grid = Grid(inside)
            if (grid.side < SMALLEST) return null
            val (firstCol, lastCol) = inside.keys.minOf { it.first } to inside.keys.maxOf { it.first }
            val (firstRow, lastRow) = inside.keys.minOf { it.second } to inside.keys.maxOf { it.second }
            var window = 0 to 0
            best = null
            for (col in min(lastCol - 7, firstCol - 1)..max(lastCol - 7, firstCol - 1)) for (row in min(lastRow - 7, firstRow - 1)..max(lastRow - 7, firstRow - 1)) {
                val (x, y) = grid.left + col * grid.side to grid.top + row * grid.side
                val slack = grid.side / 4
                if (x < -slack || y < -slack || x + 8 * grid.side > width + slack || y + 8 * grid.side > height + slack) continue
                val squares = alike { across, down -> x + across * grid.side to y + down * grid.side }
                if (squares > (best?.squares ?: 0)) { best = Found(x, y, grid.side, squares); window = col to row }
            }
            if (best == null) return null
            inside = inside.filterKeys { (col, row) -> col in window.first + 1..window.first + 7 && row in window.second + 1..window.second + 7 }
            if (inside.size < LEAST_NODES) return null
        }
        return best?.takeIf { it.squares >= LEAST_SQUARES }
    }

    /** Least squares of x = left + col * side and y = top + row * side, the side being one. */
    private inner class Grid(nodes: Map<Pair<Int, Int>, Int>) {
        val side: Double
        val left: Double
        val top: Double

        init {
            val n = nodes.size.toDouble()
            val (cols, rows) = nodes.keys.sumOf { it.first } / n to nodes.keys.sumOf { it.second } / n
            val (xs, ys) = nodes.values.sumOf { (it % width).toDouble() } / n to nodes.values.sumOf { (it / width).toDouble() } / n
            var over = 0.0
            var under = 0.0
            for ((key, at) in nodes) {
                over += (key.first - cols) * (at % width - xs) + (key.second - rows) * (at / width - ys)
                under += (key.first - cols) * (key.first - cols) + (key.second - rows) * (key.second - rows)
            }
            side = over / under
            left = xs - cols * side
            top = ys - rows * side
        }
    }

    /** Takes away the marks that are on the stripes a camera sees on a screen: around a corner of squares the colours stay
     *  the same farther away. */
    fun leaveOutStripes() {
        for (i in signs.indices) {
            if (signs[i].toInt() == 0) continue
            val (x, y) = i % width to i / width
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

    /** How many of the 64 squares have the colour of the others of their kind, and not of the other kind.
     *  at: where a point of the board is in the image, in squares from its top left. strict: they differ clearly. */
    fun alike(strict: Boolean = false, at: (Double, Double) -> Pair<Double, Double>): Int {
        val colors = Array(64) { i -> // of its four corners, where pieces seldom reach, those in the middle
            val places = (if (strict) MORE else CORNERS).map { (dx, dy) ->
                val (px, py) = at(i % 8 + dx, i / 8 + dy)
                py.roundToInt().coerceIn(1, height - 2) * width + px.roundToInt().coerceIn(1, width - 2)
            }
            IntArray(3) { c -> places.map { means[c][it] }.sorted().let { it.subList(it.size / 4, it.size * 3 / 4).sum() * 2 / it.size } }
        }
        val kinds = Array(2) { kind -> IntArray(3) { c -> (0 until 64).filter { (it / 8 + it % 8) % 2 == kind }.map { colors[it][c] }.sorted()[16] } }
        fun off(i: Int, kind: Int) = (0..2).sumOf { abs(colors[i][it] - kinds[kind][it]) }
        val apart = (0..2).sumOf { abs(kinds[0][it] - kinds[1][it]) }
        if (apart < 12) return 0
        if (strict) return if (apart < 30) 0 else (0 until 64).count { off(it, (it / 8 + it % 8) % 2) * 2 < apart }
        val regular = (0 until 64).count { i -> val kind = (i / 8 + i % 8) % 2; off(i, kind) < off(i, 1 - kind) && off(i, kind) < max(40, apart) }
        if (regular !in 20 until LEAST_SQUARES) return regular
        // Some known boards have more colours than two.
        val known = knowledge.boards.maxOf { board -> (0 until 64).count { i -> (0..2).sumOf { abs(colors[i][it] - (board.squares[i] shr 16 - 8 * it and 0xFF)) } < 40 } }
        return if (known >= 50) known else regular
    }

    companion object {
        val STEPS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, -1 to 1, 1 to -1, -1 to -1, 2 to 0, -2 to 0, 0 to 2, 0 to -2)
        val CORNERS = listOf(0.12 to 0.12, 0.88 to 0.12, 0.12 to 0.88, 0.88 to 0.88)
        val MORE = CORNERS + CORNERS.flatMap { (x, y) -> listOf(x to (y - 0.5) * 0.8 + 0.5, (x - 0.5) * 0.8 + 0.5 to y) } // stripes over a photo are not at all of them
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
        fun start(of: Array<DoubleArray>, start: Double) = (-steps..steps).map { start - grown / 8.0 + it / 4.0 }.map { score(of, start, it, side) to it }.maxBy { it.first }
        val (x, y) = start(columns, found.x) to start(rows, found.y)
        if (x.first + y.first > most) { most = x.first + y.first; best = BoardRect(x.second, y.second, side * 8) }
    }
    return best
}

private val PARTS = listOf(0.05..0.18, 0.82..0.95)
