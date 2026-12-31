package com.lhacenmed.chessreview.capture.reading

import java.util.stream.Collectors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// A board on another screen, seen through a camera: at an angle, in colours and light of its own. It is made into what a
// screenshot of that board would be, and then read like one.

private const val FINE = 64 // pixels of a square of the straightened board, and the room around it
private const val LEAST_OPAQUE = 250 // where nothing shows through a piece

/** Solves a * x = b, where a row of both is one of `rows`, by elimination. */
private fun solve(rows: Array<DoubleArray>): DoubleArray? {
    val n = rows.size
    for (i in 0 until n) {
        val pivot = (i until n).maxBy { abs(rows[it][i]) }
        if (abs(rows[pivot][i]) < 1e-9) return null
        rows[i] = rows[pivot].also { rows[pivot] = rows[i] }
        for (k in 0 until n) if (k != i) {
            val by = rows[k][i] / rows[i][i]
            for (j in i..n) rows[k][j] -= by * rows[i][j]
        }
    }
    return DoubleArray(n) { rows[it][n] / rows[it][it] }
}

/** Least squares over what is added. */
private class Fit(private val n: Int) {
    private val sums = Array(n) { DoubleArray(n + 1) }
    fun add(of: DoubleArray, to: Double, weight: Double = 1.0) {
        for (i in 0 until n) { for (j in 0 until n) sums[i][j] += weight * of[i] * of[j]; sums[i][n] += weight * of[i] * to }
    }
    fun solved() = solve(Array(n) { sums[it].copyOf() })
}

/** Where the points of a flat board are in a picture of it. */
internal class Plane(val h: DoubleArray) {
    fun at(x: Double, y: Double): Pair<Double, Double> {
        val w = h[6] * x + h[7] * y + 1
        return (h[0] * x + h[1] * y + h[2]) / w to (h[3] * x + h[4] * y + h[5]) / w
    }

    /** The same, with the points counted from (x, y) and the picture that much larger. */
    fun from(x: Double, y: Double, scale: Double): Plane {
        val w = h[6] * x + h[7] * y + 1
        return Plane(doubleArrayOf(h[0] * scale / w, h[1] * scale / w, (h[0] * x + h[1] * y + h[2]) * scale / w,
            h[3] * scale / w, h[4] * scale / w, (h[3] * x + h[4] * y + h[5]) * scale / w, h[6] / w, h[7] / w))
    }

    companion object {
        fun through(points: List<Pair<Pair<Int, Int>, Pair<Double, Double>>>): Plane? {
            val fit = Fit(8)
            for ((on, seen) in points) {
                val (u, v) = on.first.toDouble() to on.second.toDouble()
                val (x, y) = seen
                fit.add(doubleArrayOf(u, v, 1.0, 0.0, 0.0, 0.0, -u * x, -v * x), x)
                fit.add(doubleArrayOf(0.0, 0.0, 0.0, u, v, 1.0, -u * y, -v * y), y)
            }
            return fit.solved()?.let(::Plane)
        }
    }
}

private class Tilted(val plane: Plane, val squares: Int, val side: Double) { val weight get() = side * squares * squares }

/** The clearest board in a photo: its top left corner is at (0, 0) of the plane, the opposite one at (8, 8). */
internal fun findTilted(image: RgbImage, knowledge: Knowledge): Plane? {
    val fitting = max(1, (min(image.width, image.height) / 540.0).roundToInt())
    var best: Tilted? = null
    for (scale in listOf(fitting, fitting * 2)) {
        for (found in tilted(Search(shrink(image, scale), knowledge))) {
            val full = Tilted(found.plane.from(0.0, 0.0, scale.toDouble()), found.squares, found.side * scale)
            if (best == null || full.weight > best.weight) best = full
        }
        if (best != null && best.squares >= 54) break
    }
    return best?.plane
}

private fun tilted(search: Search): List<Tilted> {
    search.leaveOutStripes()
    val (width, signs) = search.width to search.signs
    val rows = search.marks
    val used = BooleanArray(signs.size)
    val found = mutableListOf<Tilted>()
    var tries = 0
    // From the middle, where the camera is pointed, until there is a clear one.
    for (y in rows.indices.sortedBy { abs(it - rows.size / 2) }) for (x in rows[y]) {
        val start = y * width + x
        val sign = signs[start].toInt()
        next@ for (y2 in max(0, y - width / 28)..min(rows.size - 1, y + width / 28)) for (x2 in rows[y2]) {
            if (used[start]) break@next
            val dx = x2 - x
            val dy = y2 - y
            if (dx < SMALLEST || dx > width / 7 || abs(dy) * 4 > dx || signs[y2 * width + x2].toInt() != -sign) continue
            val reach = max(1, dx / 6)
            if (!search.square(x, y, x2, y2, 1, sign, reach) && !search.square(x, y, x2, y2, -1, sign, reach)) continue
            if (++tries > 4000) return found
            val nodes = followTilted(search, start, dx.toDouble(), dy.toDouble(), sign)
            if (nodes.size < 16) continue
            val board = window(search, nodes)
            if (board != null) found += board
            if (board != null && board.squares >= 58) return found
            if (board != null) nodes.values.forEach { used[it] = true } else if (nodes.size > 30) used[start] = true
        }
    }
    return found
}

/** Whether there is a whole square on the side of those two points that `to` tells. */
private fun Search.square(x: Int, y: Int, x2: Int, y2: Int, to: Int, sign: Int, reach: Int): Boolean {
    val dx = (x2 - x) * to.toDouble()
    val dy = (y2 - y) * to.toDouble()
    return near(x - dy, y + dx, -sign, reach) >= 0 && near(x2 - dy, y2 + dx, sign, reach) >= 0
}

/** The points of the grid, each looked for where those beside it say: so the lines may turn and the squares shrink. */
private fun followTilted(search: Search, start: Int, dx: Double, dy: Double, sign: Int): Map<Pair<Int, Int>, Int> {
    class Step(val ax: Double, val ay: Double, val bx: Double, val by: Double) // to the next column, to the next row
    val width = search.width
    val nodes = LinkedHashMap<Pair<Int, Int>, Int>()
    val steps = HashMap<Pair<Int, Int>, Step>()
    nodes[0 to 0] = start
    steps[0 to 0] = Step(dx, dy, -dy, dx)
    val queue = ArrayDeque(listOf(0 to 0))
    while (queue.isNotEmpty()) {
        val key = queue.removeFirst()
        val at = nodes.getValue(key)
        val step = steps.getValue(key)
        for ((dc, dr) in Search.STEPS) {
            val to = key.first + dc to key.second + dr
            if (to in nodes || abs(to.first) > 8 || abs(to.second) > 8) continue
            val (mx, my) = dc * step.ax + dr * step.bx to dc * step.ay + dr * step.by
            val side = sqrt(step.ax * step.ax + step.ay * step.ay)
            val hit = search.near(at % width + mx, at / width + my, if ((to.first + to.second) % 2 == 0) sign else -sign, max(1, (side / 10).roundToInt()))
            if (hit < 0) continue
            nodes[to] = hit
            // Half of what it was off by goes on to the next ones: a point is no better than a pixel.
            val (ox, oy) = (hit % width - at % width - mx) / 2 to (hit / width - at / width - my) / 2
            steps[to] = if (dr == 0) Step(step.ax + ox / dc, step.ay + oy / dc, step.bx, step.by) else if (dc == 0) Step(step.ax, step.ay, step.bx + ox / dr, step.by + oy / dr) else step
            queue += to
        }
    }
    return nodes
}

/** The 8 x 8 squares around those points that have the two colours in turn. */
private fun window(search: Search, nodes: Map<Pair<Int, Int>, Int>): Tilted? {
    var inside = nodes
    var best: Tilted? = null
    repeat(3) { round ->
        fun points() = inside.map { (key, at) -> key to ((at % search.width).toDouble() to (at / search.width).toDouble()) }
        var plane = Plane.through(points()) ?: return null
        fun side() = plane.at(1.0, 0.0).let { (x, y) -> plane.at(0.0, 0.0).let { (x0, y0) -> sqrt((x - x0) * (x - x0) + (y - y0) * (y - y0)) } }
        for (part in if (round == 0) listOf(2.5, 5.0, 12.0) else listOf(12.0)) { // the ones far off lead the rest astray less each time
            val most = max(0.8, side() / part)
            inside = inside.filter { (key, at) -> plane.at(key.first.toDouble(), key.second.toDouble()).let { (x, y) -> abs(x - at % search.width) < most && abs(y - at / search.width) < most } }
            if (inside.size < 16) return null
            plane = Plane.through(points()) ?: return null
        }
        val (cols, rows) = inside.keys.map { it.first } to inside.keys.map { it.second }
        var corner = 0 to 0
        best = null
        for (col in min(cols.max() - 7, cols.min() - 1)..max(cols.max() - 7, cols.min() - 1)) for (row in min(rows.max() - 7, rows.min() - 1)..max(rows.max() - 7, rows.min() - 1)) {
            val moved = plane.from(col.toDouble(), row.toDouble(), 1.0)
            val edges = listOf(0.0 to 0.0, 8.0 to 0.0, 0.0 to 8.0, 8.0 to 8.0).map { (x, y) -> moved.at(x, y) }
            val slack = side() / 4
            if (edges.any { (x, y) -> x < -slack || y < -slack || x > search.width + slack || y > search.height + slack }) continue
            val squares = search.clearlyAlike { x, y -> moved.at(x, y).let { (px, py) -> search.pixel(px, py) } }
            if (squares > (best?.squares ?: 0)) { best = Tilted(moved, squares, side()); corner = col to row }
        }
        if (best == null) return null
        if (round == 2) return@repeat
        // Now that it is known about where the whole board is, all of its crossings.
        val sign = search.signs[inside.values.first()] * inside.keys.first().let { (col, row) -> if ((col + row) % 2 == 0) 1 else -1 }
        inside = (0 until 49).map { corner.first + 1 + it % 7 to corner.second + 1 + it / 7 }.associateWith { (col, row) ->
            val (x, y) = plane.at(col.toDouble(), row.toDouble())
            search.near(x, y, if ((col + row) % 2 == 0) sign else -sign, max(1, (side() / 10).roundToInt()))
        }.filterValues { it >= 0 }
        if (inside.size < 16) return null
    }
    return best?.takeIf { it.squares >= 46 }
}

/** The board seen straight on, each square `room` pixels wide and as much around it all. */
internal fun straightened(image: RgbImage, plane: Plane, room: Int): RgbImage {
    val size = 10 * room
    val (x0, y0) = plane.at(0.0, 0.0)
    val (x1, y1) = plane.at(8.0, 8.0)
    val fine = ceil(max(abs(x1 - x0), abs(y1 - y0)) / (8 * room) - 0.1).toInt().coerceIn(1, 4) // points taken of each pixel, each way
    val middle = if (fine > 2) 0.0 else 0.5
    val h = plane.h
    if (h[6] == 0.0 && h[7] == 0.0 && fine <= 2) return moved(image, h, room, fine)
    val out = IntArray(size * size)
    rows(size) { y -> for (x in 0 until size) {
        var r = 0.0; var g = 0.0; var b = 0.0
        for (sy in 0 until fine) for (sx in 0 until fine) {
            val u = (x + (sx + .5) / fine) / room - 1
            val v = (y + (sy + .5) / fine) / room - 1
            val w = 1 / (h[6] * u + h[7] * v + 1)
            val px = ((h[0] * u + h[1] * v + h[2]) * w - middle).coerceIn(0.0, image.width - 1.001)
            val py = ((h[3] * u + h[4] * v + h[5]) * w - middle).coerceIn(0.0, image.height - 1.001)
            val at = py.toInt() * image.width + px.toInt()
            if (fine > 2) { // so many that those between the pixels add nothing
                val p = image.pixels[at]
                r += p shr 16 and 0xFF; g += p shr 8 and 0xFF; b += p and 0xFF
                continue
            }
            val right = px - px.toInt()
            val down = py - py.toInt()
            val left = 1 - right
            val a = image.pixels[at]; val c = image.pixels[at + 1]; val d = image.pixels[at + image.width]; val e = image.pixels[at + image.width + 1]
            fun mix(shift: Int) = (1 - down) * (left * (a shr shift and 0xFF) + right * (c shr shift and 0xFF)) + down * (left * (d shr shift and 0xFF) + right * (e shr shift and 0xFF))
            r += mix(16); g += mix(8); b += mix(0)
        }
        val n = fine * fine
        out[y * size + x] = ((r / n).roundToInt() shl 16) or ((g / n).roundToInt() shl 8) or (b / n).roundToInt()
    } }
    return RgbImage(size, size, out)
}

/** The same of a picture that is straight already, only a little off: without a side view, each point is as far from the last
 *  as that from the one before. In whole numbers, 1 / 65536 of a pixel for the places and 1 / 256 for the colours. */
private fun moved(image: RgbImage, h: DoubleArray, room: Int, fine: Int): RgbImage {
    val size = 10 * room
    val pixels = image.pixels
    val width = image.width
    val mostX = ((width - 1.001) * 65536).toInt()
    val mostY = ((image.height - 1.001) * 65536).toInt()
    val stepX = (h[0] / room * 65536).roundToInt()
    val stepY = (h[3] / room * 65536).roundToInt()
    val out = IntArray(size * size)
    rows(size) { y ->
        val sums = IntArray(3 * size)
        for (s in 0 until fine * fine) {
            val u = (s % fine + .5) / fine / room - 1
            val v = (y + (s / fine + .5) / fine) / room - 1
            var atX = ((h[0] * u + h[1] * v + h[2] - .5) * 65536).roundToInt()
            var atY = ((h[3] * u + h[4] * v + h[5] - .5) * 65536).roundToInt()
            for (x in 0 until size) {
                val px = max(0, min(mostX, atX))
                val py = max(0, min(mostY, atY))
                val right = px shr 8 and 0xFF
                val down = py shr 8 and 0xFF
                val at = (py shr 16) * width + (px shr 16)
                val a = pixels[at]; val b = pixels[at + 1]; val c = pixels[at + width]; val d = pixels[at + width + 1]
                val wa = (256 - right) * (256 - down); val wb = right * (256 - down); val wc = (256 - right) * down; val wd = right * down
                sums[3 * x] += (wa * (a shr 16 and 0xFF) + wb * (b shr 16 and 0xFF) + wc * (c shr 16 and 0xFF) + wd * (d shr 16 and 0xFF)) shr 8
                sums[3 * x + 1] += (wa * (a shr 8 and 0xFF) + wb * (b shr 8 and 0xFF) + wc * (c shr 8 and 0xFF) + wd * (d shr 8 and 0xFF)) shr 8
                sums[3 * x + 2] += (wa * (a and 0xFF) + wb * (b and 0xFF) + wc * (c and 0xFF) + wd * (d and 0xFF)) shr 8
                atX += stepX; atY += stepY
            }
        }
        val n = 256 * fine * fine
        for (x in 0 until size) out[y * size + x] = ((sums[3 * x] + n / 2) / n shl 16) or ((sums[3 * x + 1] + n / 2) / n shl 8) or (sums[3 * x + 2] + n / 2) / n
    }
    return RgbImage(size, size, out)
}

/** Where the board is in a straightened picture. */
private fun straight(room: Int) = BoardRect(room.toDouble(), room.toDouble(), 8.0 * room)

/** What the camera and the light made of each colour: for each of red, green and blue, how much of it is left and what was
 *  added, both changing evenly over the board. */
internal class Tone(private val by: List<DoubleArray>) {
    /** x, y: from -1 to 1 over the board. */
    fun undone(plane: Int, seen: Double, x: Double, y: Double): Double {
        val t = by[plane]
        val steep = (t[0] + t[2] * x + t[3] * y).coerceAtLeast(0.15)
        val rest = seen - t[1] - t[4] * x - t[5] * y
        // The smaller of the two that a curve has; past its top, the top.
        return if (abs(t[6]) < 1e-6) rest / steep else (sqrt((steep * steep + 4 * t[6] * rest).coerceAtLeast(0.0)) - steep) / (2 * t[6])
    }

    fun undo(image: RgbImage): RgbImage {
        val room = image.width / 10
        val half = 4.0 * room
        val out = IntArray(image.pixels.size)
        rows(image.height) { row -> for (i in row * image.width until (row + 1) * image.width) {
            val x = (i % image.width - room - half) / half
            val y = (row - room - half) / half
            var color = 0
            for (c in 0..2) color = (color shl 8) or undone(c, (image.pixels[i] shr 16 - 8 * c and 0xFF).toDouble(), x, y).roundToInt().coerceIn(0, 255)
            out[i] = color
        } }
        return RgbImage(image.width, image.height, out)
    }

    companion object {
        /** known, seen: the colour of point i, in each plane; where: its x, then its y. off: how far apart two may be. */
        fun of(count: Int, known: (Int, Int) -> Double, seen: (Int, Int) -> Double, where: (Int) -> Pair<Double, Double>): Tone {
            var weights = DoubleArray(count) { 1.0 }
            var tone: Tone? = null
            repeat(4) {
                tone = Tone(List(3) { c ->
                    val fit = Fit(7)
                    for (i in 0 until count) {
                        val (x, y) = where(i)
                        val k = known(c, i)
                        fit.add(doubleArrayOf(k, 1.0, k * x, k * y, x, y, k * k), seen(c, i), weights[i] / count)
                    }
                    // Where the colours alone can't tell, as little was changed as can be.
                    val firm = listOf(60.0 * 60 * .02, .02, 2000.0, 2000.0, .1, .1, 1e5)
                    for (j in 0..6) fit.add(DoubleArray(7) { if (it == j) 1.0 else 0.0 }, if (j == 0) 1.0 else 0.0, firm[j])
                    fit.solved() ?: doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
                })
                // What is marked, or not as it was taken to be, has less say each time.
                weights = DoubleArray(count) { i ->
                    val (x, y) = where(i)
                    val off = (0..2).sumOf { abs(tone.undone(it, seen(it, i), x, y) - known(it, i)) }
                    1 / (1 + off * off / 900)
                }
            }
            return tone!!
        }
    }
}

internal class PhotoRead(val image: RgbImage, val view: View, val match: Match) {
    /** How much of what is on the board the pieces leave unexplained. */
    val off get() = match.off / match.seen.sumOf { it.empty }.coerceAtLeast(1e-6)
}

private val NOTHING = Knowledge(emptyList(), emptyList(), emptyList())

/** How much of what is on the board the pieces leave. */
private fun unexplained(match: Match) = match.off / match.seen.sumOf { it.empty }.coerceAtLeast(1e-6)

/** A photo read with one set. plane: the board in the straightened photo; seen: it as it was; view: in its own colours. */
internal class Guess(val plane: Plane, val seen: View, val tone: Tone, val view: View, val match: Match) {
    val off = unexplained(match)

    private inline fun each(square: Int, use: (sprite: Sprite, i: Int, x: Int, y: Int) -> Unit) {
        val sprite = match.seen[square].symbol?.let { match.set.sprites[LETTERS.indexOf(it)] } ?: return
        for (i in 0 until SIDE * sprite.height) use(sprite, i, square % 8 * SIDE + i % SIDE, ABOVE + (square / 8 + 1) * SIDE - sprite.height + i / SIDE)
    }

    /** The tone that makes the pieces, where nothing shows through them, what is seen there. */
    fun toned(): Tone {
        val colors = mutableListOf<Int>() // of the set, then the place where it is seen
        for (square in 0 until 64) each(square) { sprite, i, x, y ->
            if ((x + 2 * y) % 5 == 0 && sprite.opacity(i) >= LEAST_OPAQUE && y >= seen.firstRow) { colors += (sprite.red(i) shl 16) or (sprite.green(i) shl 8) or sprite.blue(i); colors += y * BOARD + x }
        }
        val planes = listOf(seen.red, seen.green, seen.blue)
        return Tone.of(colors.size / 2, { c, i -> (colors[2 * i] shr 16 - 8 * c and 0xFF).toDouble() }, { c, i -> planes[c][colors[2 * i + 1]].toDouble() }) {
            val at = colors[2 * it + 1]
            (at % BOARD + .5) / (BOARD / 2) - 1 to (at / BOARD - ABOVE + .5) / (BOARD / 2) - 1
        }
    }

    /** How far the piece of that square is from what is there, moved by dx, dy; or more than `most` once it is that. */
    private fun off(square: Int, dx: Int, dy: Int, most: Int): Int {
        val sprite = match.set.sprites[LETTERS.indexOf(match.seen[square].symbol!!)]
        val left = square % 8 * SIDE + dx
        val top = ABOVE + (square / 8 + 1) * SIDE - sprite.height + dy
        var off = 0
        for (row in max(0, view.firstRow - top) until min(sprite.height, ABOVE + BOARD - top)) {
            for (x in max(0, -left) until min(SIDE, BOARD - left)) {
                val pixel = sprite.pixels[row * SIDE + x]
                val opacity = pixel ushr 24
                if (opacity < 64) continue
                val at = (top + row) * BOARD + left + x
                val through = 255 - opacity
                off += min(MOST, abs(view.red[at] - (pixel shr 16 and 0xFF) - view.groundRed[at] * through / 255) +
                    abs(view.green[at] - (pixel shr 8 and 0xFF) - view.groundGreen[at] * through / 255) +
                    abs(view.blue[at] - (pixel and 0xFF) - view.groundBlue[at] * through / 255))
            }
            if (off >= most) return off
        }
        return off
    }

    /** The plane on which the pieces are right where they are seen: the crossings it came from are all inside the board. */
    fun moved(): Plane {
        val (across, down) = Fit(3) to Fit(3)
        for (square in 0 until 64) {
            if (match.seen[square].symbol == null) continue
            var least = Int.MAX_VALUE
            var dx = 0
            var dy = 0
            for ((x, y) in PLACES) { val off = off(square, x, y, least); if (off < least) { least = off; dx = x; dy = y } }
            val of = doubleArrayOf(1.0, square % 8 - 3.5, square / 8 - 3.5)
            across.add(of, dx / SIDE.toDouble()); down.add(of, dy / SIDE.toDouble())
        }
        for (fit in listOf(across, down)) for (j in 0..2) fit.add(DoubleArray(3) { if (it == j) 1.0 else 0.0 }, 0.0, if (j == 0) 1.0 else 10.0)
        val (a, d) = (across.solved() ?: return plane) to (down.solved() ?: return plane)
        // Of a point of the board, where it was taken to be.
        val m = arrayOf(doubleArrayOf(1 + a[1], a[2], a[0] - 4 * (a[1] + a[2])), doubleArrayOf(d[1], 1 + d[2], d[0] - 4 * (d[1] + d[2])), doubleArrayOf(0.0, 0.0, 1.0))
        val h = plane.h + 1.0
        val all = DoubleArray(9) { (0..2).sumOf { k -> h[it / 3 * 3 + k] * m[k][it % 3] } }
        return Plane(DoubleArray(8) { all[it] / all[8] })
    }

    private companion object { val PLACES = (-3..3).flatMap { x -> (-3..3).map { x to it } }.sortedBy { (x, y) -> x * x + y * y } }
}

/** Takes what the empty squares of each colour have in common, such as a bevel, for what is under the pieces too. */
private fun View.grained(match: Match) = apply {
    for (kind in 0..1) {
        val empty = (0 until 64).filter { (it / 8 + it % 8) % 2 == kind && match.seen[it].symbol == null && match.seen.getOrNull(it + 8)?.symbol == null }
        if (empty.size < 4) continue
        for ((seen, ground) in listOf(red to groundRed, green to groundGreen, blue to groundBlue)) for (i in 0 until SIDE * SIDE) {
            fun at(square: Int) = View.origin(square) + i / SIDE * BOARD + i % SIDE
            val grain = IntArray(empty.size) { seen[at(empty[it])] - ground[at(empty[it])] }.apply { sort() }[empty.size / 2]
            for (square in 0 until 64) if ((square / 8 + square % 8) % 2 == kind) ground[at(square)] = (ground[at(square)] + grain).coerceIn(0, 255)
        }
    }
}

/** What the set that fits best makes of the board. flat: straightened, FINE. */
internal fun matchPhoto(flat: RgbImage, knowledge: Knowledge): Guess {
    fun of(plane: Plane, room: Int) = straightened(flat, plane, room)
    fun seen(image: RgbImage) = View(image, straight(image.width / 10), NOTHING)
    val whole = Plane(doubleArrayOf(FINE.toDouble(), 0.0, FINE.toDouble(), 0.0, FINE.toDouble(), FINE.toDouble(), 0.0, 0.0))
    val small = of(whole, SIDE)
    val raw = seen(small)
    // The brightest is taken to be about white; how dark black became is tried.
    val white = listOf(raw.red, raw.green, raw.blue).map { it.copyOfRange(ABOVE * BOARD, it.size).apply { sort() }.let { all -> all[all.size * 98 / 100] } }
    val starts = listOf(1.0, 0.75, 0.55, 0.4).flatMap { left ->
        val tone = Tone(white.map { doubleArrayOf(left, it - 250 * left, 0.0, 0.0, 0.0, 0.0, 0.0) })
        val view = seen(tone.undo(small))
        closest(view, knowledge.sets, 3, 6, ::unexplained).map { Guess(whole, raw, tone, view, it) }
    }.sortedBy { it.off }.distinctBy { it.match.set }.take(6)
    /** Puts the pieces where they are seen and gives them their colours, in turns. step: as match has it. */
    fun refined(start: Guess, rounds: Int, step: Int): Guess {
        var best = start
        var now = start
        repeat(rounds) {
            val moved = now.moved()
            val there = of(moved, SIDE)
            val tone = now.toned()
            val view = seen(tone.undo(there)).grained(now.match)
            now = Guess(moved, seen(there), tone, view, match(view, start.match.set, step, rough = true)!!)
            if (now.off < best.off) best = now
        }
        return best
    }
    // Those that are far behind once they are where they fit are not refined further.
    val first = starts.parallelStream().map { refined(it, 1, 2) }.collect(Collectors.toList())
    val behind = first.minOf { it.off } * 1.3
    val likeliest = first.filter { it.off <= behind }.parallelStream().map { refined(it, 3, 2) }.collect(Collectors.toList()).minBy { it.off }
    val best = refined(likeliest, 3, 1)
    val there = of(best.plane, FINE)
    val view = seen(best.tone.undo(there)).grained(best.match)
    return Guess(best.plane, seen(there), best.tone, view, match(view, best.match.set, 1)!!)
}

/** The two squares whose colour stands out, as those of the last move do. A single one, or more, tells nothing here. */
private fun View.lastMove(symbols: List<Char?>): List<Boolean> {
    fun kind(i: Int) = (i / 8 + i % 8) % 2
    val usual = List(2) { k -> listOf(16, 8, 0).sumOf { shift -> (0 until 64).filter { kind(it) == k }.map { grounds[it] shr shift and 0xFF }.sorted()[16] shl shift } }
    val off = List(64) { apart(grounds[it], usual[kind(it)]) }
    val most = off.indices.sortedByDescending { off[it] }
    val clear = off[most[1]] > max(24, 2 * off[most[2]]) && most.take(2).any { symbols[it] == null }
    return List(64) { clear && it in most.take(2) }
}

/** The position on a board that a camera sees. */
internal fun readPhoto(image: RgbImage, knowledge: Knowledge): Reading {
    val plane = findTilted(image, knowledge) ?: throw ReadError("No whole chessboard found on the screen")
    val flat = straightened(image, plane, FINE)
    val best = matchPhoto(flat, knowledge)
    val known = best.match.seen.map { it.symbol }.takeIf { best.match.doubt() == null && possible(it) }
    val symbols = if (best.view.beside() != null) null else known ?: knowledge.pieces?.let { sure(it.seen(flat, straight(FINE), best.view::bare)) }?.takeUnless(best.view::hidden)
    if (symbols == null) throw ReadError("The board is not clear enough: hold the camera still, straight in front of it")
    return Reading(best.view.lastMove(symbols).mapIndexed { i, marked -> Square(symbols[i], marked) }, flipped(best.tone.undo(flat), straight(FINE), knowledge) ?: flippedByPlay(symbols), straight(FINE), if (known == null) "" else best.match.set.name)
}
