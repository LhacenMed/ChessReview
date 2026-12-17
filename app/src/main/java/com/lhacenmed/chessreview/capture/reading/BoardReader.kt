package com.lhacenmed.chessreview.capture.reading

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Read a chess position from a screenshot of a 2D board, using a profile learned from the start position.
// A port of the desktop chess-analyzer's vision.py: the same steps, constants and rounding, so both decide alike.
// Every reading is checked: a square that does not clearly match one template makes the read fail instead of guessing.

const val GRID = 48 // squares are compared at this resolution
private const val CORNER = 0.24 // coordinate labels sit in square corners; those areas are ignored
private const val FOREGROUND_DIFF = 60.0 // least summed RGB distance from a square's background that counts as piece
private const val NOISE_HEADROOM = 1.3 // textured boards: piece edges must stand out this much more than the texture
private const val EMPTY_BELOW = 0.02 // a square with less piece area than this is empty
private const val MATCH_MAX = 0.04 // a piece must be this close to its template
private const val MATCH_MARGIN = 0.03 // and this much closer than to any other piece
private const val COLOR_TOLERANCE = 40.0
private const val LOCATE_STRIDE = 4 // rows are scored on every 4th column and columns on every 4th row: edges stay exact
private val START_ROWS = listOf("rnbqkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR")

/** A screenshot: 0xRRGGBB per pixel, row by row from the top-left. */
class RgbImage(val width: Int, val height: Int, val pixels: IntArray)

class ReadError(message: String) : Exception(message)

/** What one square on screen shows: a FEN letter or null, and whether its background is a last-move highlight. */
data class Square(val symbol: Char?, val highlighted: Boolean)

data class BoardRect(val x: Int, val y: Int, val size: Int)

/** squares: 64, row by row from the top-left of the screen. labelsFlipped: true if black is at the bottom,
 *  null if the board shows no coordinates or they are unclear. */
class Reading(val squares: List<Square>, val labelsFlipped: Boolean?, val rect: BoardRect)

/** Python's round(): halves go to the even neighbour. */
internal fun pyRound(value: Double): Int = Math.rint(value).toInt()

private fun red(p: Int) = p shr 16 and 0xFF
private fun green(p: Int) = p shr 8 and 0xFF
private fun blue(p: Int) = p and 0xFF

private fun distance(p: Int, color: DoubleArray): Double =
    abs(red(p) - color[0]) + abs(green(p) - color[1]) + abs(blue(p) - color[2])

private fun near(p: Int, color: DoubleArray) = distance(p, color) < COLOR_TOLERANCE

/** The largest block of indices with a high score, allowing short gaps (pieces cover squares). */
private fun span(scores: DoubleArray): IntRange? {
    val top = scores.maxOrNull() ?: return null
    if (top <= 0) return null
    val hits = scores.indices.filter { scores[it] > 0.25 * top }
    if (hits.isEmpty()) return null
    val gap = max(4, scores.size / 40)
    val blocks = mutableListOf<IntRange>()
    var start = hits[0]
    for (i in 1 until hits.size) {
        if (hits[i] - hits[i - 1] > gap) {
            blocks += start..hits[i - 1]
            start = hits[i]
        }
    }
    blocks += start..hits.last()
    return blocks.maxBy { block -> block.sumOf { scores[it] } }
}

/** Find the square board drawn in the two square colours. */
fun locate(image: RgbImage, light: DoubleArray, dark: DoubleArray): BoardRect? {
    val (width, height, pixels) = Triple(image.width, image.height, image.pixels)
    val boardColored = { p: Int -> near(p, light) || near(p, dark) }
    val rowScores = DoubleArray(height) { y ->
        var count = 0
        var x = 0
        while (x < width) {
            if (boardColored(pixels[y * width + x])) count++
            x += LOCATE_STRIDE
        }
        count.toDouble()
    }
    val rows = span(rowScores) ?: return null
    val colScores = DoubleArray(width)
    var y = rows.first
    while (y <= rows.last) {
        for (x in 0 until width) if (boardColored(pixels[y * width + x])) colScores[x]++
        y += LOCATE_STRIDE
    }
    val cols = span(colScores) ?: return null
    val boardHeight = rows.last - rows.first + 1
    val boardWidth = cols.last - cols.first + 1
    if (abs(boardHeight - boardWidth) > 0.03 * boardWidth || boardWidth < 80) return null
    return BoardRect(cols.first, rows.first, pyRound((boardWidth + boardHeight) / 2.0))
}

// --- Pillow's BOX resize, both passes, with its 8-bit fixed-point rounding ----------------------------------------

private const val PRECISION_BITS = 32 - 8 - 2

private class Coefficients(val start: IntArray, val weights: Array<DoubleArray>)

private fun coefficients(inSize: Int, outSize: Int): Coefficients {
    val scale = inSize.toDouble() / outSize
    val filterScale = max(scale, 1.0)
    val support = 0.5 * filterScale
    val start = IntArray(outSize)
    val weights = Array(outSize) { out ->
        val center = (out + 0.5) * scale
        val first = max((center - support + 0.5).toInt(), 0)
        val last = min((center + support + 0.5).toInt(), inSize)
        start[out] = first
        val k = DoubleArray(max(last - first, 0)) { i ->
            val x = (i + first - center + 0.5) / filterScale
            if (x > -0.5 && x <= 0.5) 1.0 else 0.0
        }
        val total = k.sum()
        if (total != 0.0) for (i in k.indices) k[i] /= total
        k
    }
    return Coefficients(start, weights)
}

private fun fixedPoint(k: DoubleArray) =
    IntArray(k.size) { (if (k[it] < 0) -0.5 else 0.5).let { half -> (half + k[it] * (1 shl PRECISION_BITS)).toInt() } }

private fun clip8(sum: Long): Int = when {
    sum >= (1L shl PRECISION_BITS shl 8) -> 255
    sum <= 0 -> 0
    else -> (sum shr PRECISION_BITS).toInt()
}

/** An RGB image (three ints per pixel, 0-255) resized like Pillow's Image.resize(size, Image.BOX). */
internal fun resize8(source: IntArray, width: Int, height: Int, outWidth: Int, outHeight: Int): IntArray {
    val across = coefficients(width, outWidth)
    val down = coefficients(height, outHeight)
    val acrossK = across.weights.map(::fixedPoint)
    val downK = down.weights.map(::fixedPoint)
    val half = 1L shl (PRECISION_BITS - 1)
    val wide = IntArray(outWidth * height * 3)
    for (y in 0 until height) for (out in 0 until outWidth) for (c in 0 until 3) {
        var sum = half
        val k = acrossK[out]
        for (i in k.indices) sum += source[(y * width + across.start[out] + i) * 3 + c].toLong() * k[i]
        wide[(y * outWidth + out) * 3 + c] = clip8(sum)
    }
    val result = IntArray(outWidth * outHeight * 3)
    for (out in 0 until outHeight) for (x in 0 until outWidth) for (c in 0 until 3) {
        var sum = half
        val k = downK[out]
        for (i in k.indices) sum += wide[((down.start[out] + i) * outWidth + x) * 3 + c].toLong() * k[i]
        result[(out * outWidth + x) * 3 + c] = clip8(sum)
    }
    return result
}

/** A one-channel float image resized like Pillow's BOX on mode "F". */
internal fun resizeFloat(source: FloatArray, width: Int, height: Int, outWidth: Int, outHeight: Int): FloatArray {
    val across = coefficients(width, outWidth)
    val down = coefficients(height, outHeight)
    val wide = FloatArray(outWidth * height)
    for (y in 0 until height) for (out in 0 until outWidth) {
        val k = across.weights[out]
        var sum = 0.0
        for (i in k.indices) sum += source[y * width + across.start[out] + i] * k[i]
        wide[y * outWidth + out] = sum.toFloat()
    }
    val result = FloatArray(outWidth * outHeight)
    for (out in 0 until outHeight) for (x in 0 until outWidth) {
        val k = down.weights[out]
        var sum = 0.0
        for (i in k.indices) sum += wide[(down.start[out] + i) * outWidth + x] * k[i]
        result[out * outWidth + x] = sum.toFloat()
    }
    return result
}

// --- squares ---------------------------------------------------------------------------------------------------

/** The 64 squares, each at GRID x GRID, three ints per pixel. */
internal fun cells(image: RgbImage, rect: BoardRect): List<IntArray> = (0 until 64).map { index ->
    val (row, col) = index / 8 to index % 8
    val top = rect.y + pyRound(row * rect.size / 8.0)
    val bottom = rect.y + pyRound((row + 1) * rect.size / 8.0)
    val left = rect.x + pyRound(col * rect.size / 8.0)
    val right = rect.x + pyRound((col + 1) * rect.size / 8.0)
    val (w, h) = right - left to bottom - top
    val crop = IntArray(w * h * 3)
    for (y in 0 until h) for (x in 0 until w) {
        val p = image.pixels[(top + y) * image.width + left + x]
        val at = (y * w + x) * 3
        crop[at] = red(p); crop[at + 1] = green(p); crop[at + 2] = blue(p)
    }
    resize8(crop, w, h, GRID, GRID)
}

/** numpy's median: the mean of the two middle values when there is an even number. */
private fun median(values: DoubleArray): Double {
    val sorted = values.sortedArray()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
}

/** numpy's percentile with linear interpolation. */
private fun percentile(values: DoubleArray, q: Double): Double {
    val sorted = values.sortedArray()
    val position = q / 100 * (sorted.size - 1)
    val low = position.toInt()
    val high = min(low + 1, sorted.size - 1)
    return sorted[low] + (sorted[high] - sorted[low]) * (position - low)
}

private val RING: IntArray = run {
    val ring = mutableListOf<Int>()
    for (y in listOf(0, 1, GRID - 2, GRID - 1)) for (x in 0 until GRID) ring += y * GRID + x
    for (y in 0 until GRID) for (x in listOf(0, 1)) ring += y * GRID + x
    for (y in 0 until GRID) for (x in listOf(GRID - 2, GRID - 1)) ring += y * GRID + x
    ring.toIntArray()
}

/** The square's colour: the median of its two-pixel border, where pieces seldom reach. */
private fun background(cell: IntArray) = DoubleArray(3) { c -> median(DoubleArray(RING.size) { cell[RING[it] * 3 + c].toDouble() }) }

private val KEEP: BooleanArray = run {
    val c = pyRound(CORNER * GRID)
    BooleanArray(GRID * GRID) { i ->
        val (y, x) = i / GRID to i % GRID
        !((y < c || y >= GRID - c) && (x < c || x >= GRID - c))
    }
}

private fun difference(cell: IntArray, background: DoubleArray = background(cell)) = DoubleArray(GRID * GRID) { i ->
    abs(cell[i * 3] - background[0]) + abs(cell[i * 3 + 1] - background[1]) + abs(cell[i * 3 + 2] - background[2])
}

/** Everything inside the piece's outline: the same on any square colour, even when the piece's body is nearly the
 *  colour of the square. The background reachable from the border is outside; the rest is the piece. */
private fun silhouette(cell: IntArray, threshold: Double): BooleanArray {
    val open = difference(cell).map { it <= threshold }.toBooleanArray()
    val outside = BooleanArray(GRID * GRID)
    val queue = ArrayDeque<Int>()
    for (i in 0 until GRID * GRID) {
        val (y, x) = i / GRID to i % GRID
        if (open[i] && (y == 0 || y == GRID - 1 || x == 0 || x == GRID - 1)) {
            outside[i] = true
            queue += i
        }
    }
    while (queue.isNotEmpty()) {
        val i = queue.removeFirst()
        val (y, x) = i / GRID to i % GRID
        for ((dy, dx) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
            val (ny, nx) = y + dy to x + dx
            if (ny !in 0 until GRID || nx !in 0 until GRID) continue
            val n = ny * GRID + nx
            if (open[n] && !outside[n]) {
                outside[n] = true
                queue += n
            }
        }
    }
    return BooleanArray(GRID * GRID) { !outside[it] }
}

/** Piece shape and shading, independent of the square's colour or highlight: 2 x GRID x GRID values. */
private fun describe(cell: IntArray, threshold: Double): DoubleArray {
    val shape = silhouette(cell, threshold)
    val descriptor = DoubleArray(2 * GRID * GRID)
    for (i in 0 until GRID * GRID) {
        if (!(shape[i] && KEEP[i])) continue
        descriptor[i] = 1.0
        descriptor[GRID * GRID + i] = (cell[i * 3] + cell[i * 3 + 1] + cell[i * 3 + 2]) / 3.0 / 255
    }
    return descriptor
}

private fun pieceArea(descriptor: DoubleArray): Double {
    var sum = 0.0
    for (i in 0 until GRID * GRID) sum += descriptor[i]
    return sum / (GRID * GRID)
}

private fun colorDistance(a: DoubleArray, b: DoubleArray) = abs(a[0] - b[0]) + abs(a[1] - b[1]) + abs(a[2] - b[2])

// --- learning and reading ------------------------------------------------------------------------------------------

/** Learn a board from a screenshot of the standard start position, white at the bottom. */
fun calibrate(image: RgbImage): Profile {
    val counts = IntArray(4096)
    for (y in 0 until image.height step 4) for (x in 0 until image.width step 4) {
        val p = image.pixels[y * image.width + x]
        counts[red(p) / 16 * 256 + green(p) / 16 * 16 + blue(p) / 16]++
    }
    val common = (0 until 4096).sortedWith(compareBy({ -counts[it] }, { it })).take(8).map { code ->
        doubleArrayOf((code / 256) * 16 + 8.0, (code / 16 % 16) * 16 + 8.0, (code % 16) * 16 + 8.0)
    }
    for (i in common.indices) for (j in i + 1 until common.size) {
        val (first, second) = common[i] to common[j]
        val (lightGuess, darkGuess) = if (second.sum() > first.sum()) second to first else first to second
        val light = refine(image, lightGuess)
        val dark = refine(image, darkGuess)
        val rect = locate(image, light, dark) ?: continue
        val cells = cells(image, rect)
        val empty = cells.subList(16, 48).flatMap { cell ->
            val diff = difference(cell)
            (0 until GRID * GRID).filter { KEEP[it] }.map { diff[it] }
        }.toDoubleArray()
        val threshold = max(FOREGROUND_DIFF, NOISE_HEADROOM * percentile(empty, 99.9))
        if (!isStartPosition(cells, light, dark, threshold)) continue
        val samples = mutableMapOf<Char, MutableList<DoubleArray>>()
        cells.forEachIndexed { index, cell ->
            START_ROWS[index / 8].getOrNull(index % 8)?.let { samples.getOrPut(it) { mutableListOf() } += describe(cell, threshold) }
        }
        val templates = samples.mapValues { (_, found) ->
            DoubleArray(found[0].size) { i -> found.sumOf { it[i] } / found.size }
        }
        return Profile(light, dark, rect, templates, threshold, learnLabels(image, rect, light, dark))
    }
    throw ReadError("The screen doesn't show a new game's start position with white at the bottom. " +
        "Learning needs exactly that; it's only needed once per app or board theme.")
}

/** Exact colour from the quantized guess: the median of the pixels near it. */
private fun refine(image: RgbImage, color: DoubleArray): DoubleArray {
    val histograms = Array(3) { IntArray(256) }
    var count = 0
    for (p in image.pixels) {
        if (distance(p, color) >= 48) continue
        histograms[0][red(p)]++; histograms[1][green(p)]++; histograms[2][blue(p)]++
        count++
    }
    if (count == 0) return color
    return DoubleArray(3) { c ->
        fun nth(n: Int): Int {
            var seen = 0
            for (v in 0 until 256) {
                seen += histograms[c][v]
                if (seen > n) return v
            }
            return 255
        }
        if (count % 2 == 1) nth(count / 2).toDouble() else (nth(count / 2 - 1) + nth(count / 2)) / 2.0
    }
}

private fun isStartPosition(cells: List<IntArray>, light: DoubleArray, dark: DoubleArray, threshold: Double): Boolean {
    cells.forEachIndexed { index, cell ->
        val (row, col) = index / 8 to index % 8
        val expected = if ((row + col) % 2 == 0) light else dark
        if (colorDistance(background(cell), expected) > COLOR_TOLERANCE) return false
        val hasPiece = pieceArea(describe(cell, threshold)) >= EMPTY_BELOW
        if (hasPiece != (row in listOf(0, 1, 6, 7))) return false
    }
    return true
}

fun read(image: RgbImage, profile: Profile): Reading {
    val rect = locate(image, profile.light, profile.dark) ?: profile.rect
    if (rect.x + rect.size > image.width || rect.y + rect.size > image.height) throw ReadError("No board found on the screen")
    val squares = cells(image, rect).mapIndexed { index, cell ->
        val background = background(cell)
        val highlighted = min(colorDistance(background, profile.light), colorDistance(background, profile.dark)) > COLOR_TOLERANCE
        val descriptor = describe(cell, profile.threshold)
        if (pieceArea(descriptor) < EMPTY_BELOW) return@mapIndexed Square(null, highlighted)
        val distances = profile.templates.map { (symbol, template) ->
            var sum = 0.0
            for (i in descriptor.indices) sum += abs(descriptor[i] - template[i])
            sum / descriptor.size to symbol
        }.sortedBy { it.first }
        val (best, symbol) = distances[0]
        if (best > MATCH_MAX || distances[1].first - best < MATCH_MARGIN) {
            val name = "${'a' + index % 8}${8 - index / 8}"
            throw ReadError("Unsure about the piece on the screen square $name (as if white were at the bottom): " +
                "is something drawn over the board?")
        }
        Square(symbol, highlighted)
    }
    return Reading(squares, labelsFlipped(image, rect, profile), rect)
}

// --- coordinate labels ---------------------------------------------------------------------------------------------
// The rank numbers in the top-left corner of the left column's squares tell which side is at the bottom. They can be
// faint (on wood about as strong as the grain), so they are found by their own colour, learned from the empty middle
// rows of the start position, and compared as shapes.

private const val LABEL_REGION = 0.3 // the labels lie in this top-left part of a square
const val LABEL_SIZE = 24
private const val FLIP_MARGIN = 0.15 // mean evidence needed to call the orientation; less and the user's setting decides
private val MIDDLE_ROWS = 2..5 // empty at the start, so their labels are learned clean

private class Patch(val width: Int, val height: Int, val rgb: DoubleArray)

private fun cornerPatch(image: RgbImage, rect: BoardRect, row: Int): Patch {
    val square = rect.size / 8.0
    val top = pyRound(rect.y + row * square)
    val bottom = pyRound(rect.y + (row + LABEL_REGION) * square)
    val left = pyRound(rect.x.toDouble())
    val right = pyRound(rect.x + LABEL_REGION * square)
    val (w, h) = right - left to bottom - top
    val rgb = DoubleArray(w * h * 3)
    for (y in 0 until h) for (x in 0 until w) {
        val p = image.pixels[(top + y) * image.width + left + x]
        val at = (y * w + x) * 3
        rgb[at] = red(p).toDouble(); rgb[at + 1] = green(p).toDouble(); rgb[at + 2] = blue(p).toDouble()
    }
    return Patch(w, h, rgb)
}

private fun squareColor(light: DoubleArray, dark: DoubleArray, row: Int) = if (row % 2 == 0) light else dark // light at the top-left either way

private fun patchDistance(patch: Patch, i: Int, color: DoubleArray) =
    abs(patch.rgb[i * 3] - color[0]) + abs(patch.rgb[i * 3 + 1] - color[1]) + abs(patch.rgb[i * 3 + 2] - color[2])

/** Pixels nearer the label colour than the square colour, at a fixed size, without isolated texture specks. */
private fun labelShape(image: RgbImage, rect: BoardRect, row: Int, light: DoubleArray, dark: DoubleArray,
                       labelColors: Array<DoubleArray>): BooleanArray {
    val patch = cornerPatch(image, rect, row)
    val own = squareColor(light, dark, row)
    val label = labelColors[row % 2]
    val near = FloatArray(patch.width * patch.height) { i -> if (patchDistance(patch, i, label) < patchDistance(patch, i, own)) 1f else 0f }
    val small = resizeFloat(near, patch.width, patch.height, LABEL_SIZE, LABEL_SIZE)
    val shape = BooleanArray(small.size) { small[it] > 0.5f }
    return BooleanArray(shape.size) { i ->
        if (!shape[i]) return@BooleanArray false
        val (y, x) = i / LABEL_SIZE to i % LABEL_SIZE
        var neighbours = 0
        for (dy in -1..1) for (dx in -1..1) {
            val (ny, nx) = y + dy to x + dx
            if (ny in 0 until LABEL_SIZE && nx in 0 until LABEL_SIZE && shape[ny * LABEL_SIZE + nx]) neighbours++
        }
        neighbours - 1 >= 2 // strokes keep their neighbours; specks have none
    }
}

/** Label colours, the eight rank shapes and the digits' box, or null if the board draws no coordinates. */
private fun learnLabels(image: RgbImage, rect: BoardRect, light: DoubleArray, dark: DoubleArray): Labels? {
    val byParity = mapOf(0 to mutableListOf<DoubleArray>(), 1 to mutableListOf())
    for (row in MIDDLE_ROWS) {
        val patch = cornerPatch(image, rect, row)
        val own = squareColor(light, dark, row)
        val distances = DoubleArray(patch.width * patch.height) { patchDistance(patch, it, own) }
        val cut = percentile(distances, 95.0)
        for (i in distances.indices) if (distances[i] >= cut) byParity.getValue(row % 2) += patch.rgb.copyOfRange(i * 3, i * 3 + 3)
    }
    val colors = Array(2) { parity ->
        val pixels = byParity.getValue(parity)
        DoubleArray(3) { c -> median(DoubleArray(pixels.size) { pixels[it][c] }) }
    }
    // A label must differ from its square: otherwise these are just the most textured pixels.
    for (parity in 0..1) if (colorDistance(colors[parity], squareColor(light, dark, parity)) < COLOR_TOLERANCE) return null
    val shapes = Array(8) { row -> labelShape(image, rect, row, light, dark, colors) }
    val ys = mutableListOf<Int>()
    val xs = mutableListOf<Int>()
    for (i in 0 until LABEL_SIZE * LABEL_SIZE) {
        if (MIDDLE_ROWS.count { shapes[it][i] } >= 2) { // where digits are; stray texture is not shared
            ys += i / LABEL_SIZE
            xs += i % LABEL_SIZE
        }
    }
    if (ys.size < 10) return null
    val box = intArrayOf(max(ys.min() - 2, 0), ys.max() + 3, max(xs.min() - 2, 0), xs.max() + 3)
    return Labels(colors, shapes, box)
}

private fun labelsFlipped(image: RgbImage, rect: BoardRect, profile: Profile): Boolean? {
    val labels = profile.labels ?: return null
    val (top, bottom, left, right) = labels.box.map { min(it, LABEL_SIZE) }
    fun overlap(a: BooleanArray, b: BooleanArray): Double {
        var both = 0
        var either = 0
        for (y in top until bottom) for (x in left until right) {
            val (p, q) = a[y * LABEL_SIZE + x] to b[y * LABEL_SIZE + x]
            if (p && q) both++
            if (p || q) either++
        }
        return both.toDouble() / max(either, 1)
    }
    val evidence = MIDDLE_ROWS.map { row -> // a label shows its own rank, or the mirrored one when the board is turned
        val seen = labelShape(image, rect, row, profile.light, profile.dark, labels.colors)
        overlap(seen, labels.ranks[row]) - overlap(seen, labels.ranks[7 - row])
    }
    val score = evidence.average() // positive: white at the bottom
    if (abs(score) < FLIP_MARGIN) return null
    return score < 0
}
