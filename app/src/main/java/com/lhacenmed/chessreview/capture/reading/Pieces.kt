package com.lhacenmed.chessreview.capture.reading

import java.io.DataInputStream
import java.io.InputStream
import java.util.stream.IntStream
import kotlin.math.exp
import kotlin.math.max

// Tells pieces by their shape, of sets that are not known too, and with arrows, marks or cut edges over them: a small
// network, trained by scripts/train-pieces.py. Slower and less exact than drawing the known sets, so it has the second say.

private const val ROOM = 4 // pixels around a square that it is shown with
private const val SEEN = SIDE + 2 * ROOM
private const val KINDS = 13 // LETTERS, then none

/** weights: for a convolution, of each of the 3 x 3 places, then of each input, then of each output; for the last layer of
 *  each input, then of each output. So what adds up is one long row, which processors do many at a time. */
private class Layer(val outputs: Int, val inputs: Int, val weights: FloatArray, val biases: FloatArray)

/** What a square may show: how likely each of LETTERS is, then none. */
class Likely(private val chances: FloatArray) {
    operator fun get(kind: Int) = chances[kind]
    fun best(besides: Set<Int> = emptySet()) = chances.indices.filter { it !in besides }.maxBy { chances[it] }
}

class Pieces private constructor(private val convolutions: List<Layer>, private val last: Layer) {
    /** The 64 squares of the board there, from the top left. bare: whether nothing at all is on a square. */
    fun seen(image: RgbImage, rect: BoardRect, bare: (Int) -> Boolean = { false }): List<Likely> {
        val step = rect.size / BOARD
        val size = BOARD + 2 * ROOM
        val across = spans(rect.x - ROOM * step, step, size, image.width)
        val down = spans(rect.y - ROOM * step, step, size, image.height)
        val board = FloatArray(3 * size * size) // red, green and blue of each pixel
        rows(size) { y ->
            val row = down[y]
            for (x in 0 until size) {
                val column = across[x]
                var r = 0f; var g = 0f; var b = 0f; var all = 0f
                for (i in row.weights.indices) for (j in column.weights.indices) {
                    val w = row.weights[i] * column.weights[j]
                    val p = image.pixels[(row.first + i) * image.width + column.first + j]
                    r += w * (p shr 16 and 0xFF); g += w * (p shr 8 and 0xFF); b += w * (p and 0xFF); all += w
                }
                val at = 3 * (y * size + x)
                board[at] = (r / all - 128) / 64; board[at + 1] = (g / all - 128) / 64; board[at + 2] = (b / all - 128) / 64
            }
        }
        val seen = arrayOfNulls<Likely>(64)
        IntStream.range(0, 64).parallel().forEach { square ->
            seen[square] = if (bare(square)) NOTHING else {
                val input = FloatArray(3 * SEEN * SEEN)
                for (y in 0 until SEEN) System.arraycopy(board, 3 * ((square / 8 * SIDE + y) * size + square % 8 * SIDE), input, 3 * y * SEEN, 3 * SEEN)
                likely(input)
            }
        }
        return seen.map { it!! }
    }

    private fun likely(input: FloatArray): Likely {
        var now = input
        var side = SEEN
        for (layer in convolutions) { now = halved(convolved(layer, now, side), layer.outputs, side); side /= 2 }
        val out = last.biases.copyOf()
        for (i in now.indices) for (k in 0 until KINDS) out[k] += last.weights[i * KINDS + k] * now[i]
        val most = out.max()
        for (k in out.indices) out[k] = exp(out[k] - most)
        val all = out.sum()
        return Likely(FloatArray(KINDS) { out[it] / all })
    }

    /** 3 x 3, with nothing around the edges, then what is below nothing taken away. Both have all planes of a pixel together. */
    private fun convolved(layer: Layer, from: FloatArray, side: Int): FloatArray {
        val outputs = layer.outputs
        val inputs = layer.inputs
        val weights = layer.weights
        val out = FloatArray(outputs * side * side)
        val sum = FloatArray(outputs)
        val values = FloatArray(9 * inputs + 3)
        val rows = IntArray(9 * inputs + 3)
        for (y in 0 until side) for (x in 0 until side) {
            // What is not zero, about a third: the rest adds nothing.
            var count = 0
            for (k in 0 until 9) {
                val sx = x + k % 3 - 1
                val sy = y + k / 3 - 1
                if (sx < 0 || sy < 0 || sx >= side || sy >= side) continue
                val source = (sy * side + sx) * inputs
                for (i in 0 until inputs) {
                    val v = from[source + i]
                    if (v != 0f) { values[count] = v; rows[count++] = (k * inputs + i) * outputs }
                }
            }
            for (i in count until count + 3) values[i] = 0f // of any row
            System.arraycopy(layer.biases, 0, sum, 0, outputs)
            for (n in 0 until count step 4) add(sum, weights, values, rows, n, outputs)
            val to = (y * side + x) * outputs
            for (o in 0 until outputs) out[to + o] = max(0f, sum[o])
        }
        return out
    }

    /** Four rows of weights at once. */
    private fun add(sum: FloatArray, weights: FloatArray, values: FloatArray, rows: IntArray, n: Int, outputs: Int) {
        val a = values[n]; val b = values[n + 1]; val c = values[n + 2]; val d = values[n + 3]
        val ra = rows[n]; val rb = rows[n + 1]; val rc = rows[n + 2]; val rd = rows[n + 3]
        for (o in 0 until outputs) sum[o] += a * weights[ra + o] + b * weights[rb + o] + c * weights[rc + o] + d * weights[rd + o]
    }

    /** The most of every 2 x 2. */
    private fun halved(from: FloatArray, planes: Int, side: Int): FloatArray {
        val half = side / 2
        val out = FloatArray(planes * half * half)
        val row = side * planes
        for (y in 0 until half) for (x in 0 until half) {
            val at = (2 * y * side + 2 * x) * planes
            val to = (y * half + x) * planes
            for (p in 0 until planes) out[to + p] = max(max(from[at + p], from[at + planes + p]), max(from[at + row + p], from[at + row + planes + p]))
        }
        return out
    }

    companion object {
        private val NOTHING = Likely(FloatArray(KINDS) { if (it == KINDS - 1) 1f else 0f })

        /** As scripts/train-pieces.py writes it. */
        fun read(from: InputStream): Pieces = DataInputStream(from.buffered(1 shl 16)).use { input ->
            fun floats(count: Int) = FloatArray(count) { half(input.readUnsignedShort()) }
            // They come of each output, then of each input, then of each place.
            fun layer(places: Int): Layer {
                val outputs = input.readUnsignedShort()
                val inputs = input.readUnsignedShort()
                val own = floats(outputs * inputs * places)
                val weights = FloatArray(own.size) { to -> own[(to % outputs * inputs + to / outputs % inputs) * places + to / outputs / inputs] }
                return Layer(outputs, inputs, weights, floats(outputs))
            }
            // The last one takes its input plane by plane, and has it here pixel by pixel.
            Pieces(List(4) { layer(9) }, layer(1).let { all ->
                val planes = all.inputs / 4
                Layer(all.outputs, all.inputs, FloatArray(all.weights.size) { to -> val i = to / all.outputs; all.weights[(i % planes * 4 + i / planes) * all.outputs + to % all.outputs] }, all.biases)
            })
        }

        /** A half-precision float; none here is infinite. */
        private fun half(bits: Int): Float {
            val (power, rest) = (bits shr 10 and 0x1F) to (bits and 0x3FF)
            val size = if (power == 0) rest / 16_777_216f else Float.fromBits((power + 112 shl 23) or (rest shl 13))
            return if (bits and 0x8000 == 0) size else -size
        }
    }
}
