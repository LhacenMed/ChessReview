package com.lhacenmed.chessreview.capture.reading

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** A square's side, in the size that everything is compared at. */
internal const val SIDE = 32
internal const val GLYPH = 16
internal const val GRAIN = 16 // pixels of a square, in the pictures of boards
internal const val LETTERS = "KQRBNPkqrbnp"

/** A picture of a piece as wide as its square, standing on the bottom of it; a tall one reaches into the square above.
 *  planes: red, green and blue, times its opacity, then the opacity, each SIDE x height. */
class Sprite(val height: Int, val planes: ByteArray) {
    private fun at(plane: Int, i: Int) = planes[plane * SIDE * height + i].toInt() and 0xFF
    fun red(i: Int) = at(0, i)
    fun green(i: Int) = at(1, i)
    fun blue(i: Int) = at(2, i)
    fun opacity(i: Int) = at(3, i)

    /** 0xAARRGGBB of each pixel, as they are compared: so one look tells all four. */
    internal val pixels by lazy(LazyThreadSafetyMode.PUBLICATION) { IntArray(SIDE * height) { (opacity(it) shl 24) or (red(it) shl 16) or (green(it) shl 8) or blue(it) } }
}

/** sprites: in the order of LETTERS. source: the address of its first picture, as a set may be drawn anew under its name. */
class PieceSet(val name: String, val source: String, val sprites: List<Sprite>) {
    /** Whether any reaches into the square above. */
    val tall = sprites.any { it.height > SIDE }
}

/** squares: the colour of each, from the top left; highlight: of the last move, which lies half over them; picture: the
 *  empty board, red then green then blue, each 8 * GRAIN square. */
class KnownBoard(val name: String, val source: String, val squares: IntArray, val highlight: Int, val picture: ByteArray)

/** A digit or letter cut to its edges and drawn GLYPH x GLYPH, 0 to 255. aspect: its width for a height of 1. */
class Glyph(val letter: Char, val aspect: Float, val ink: ByteArray) {
    private val drawn = arrayOfNulls<Drawn>(GLYPH)

    /** It at that height, less than GLYPH, kept for the next time. */
    internal fun drawn(height: Int) = drawn[height] ?: Drawn(this, height).also { drawn[height] = it }
}

/** A glyph of that height with a border around it, which has to be empty; less its mean. own: the sum of its squares. */
internal class Drawn(glyph: Glyph, tall: Int) {
    private val wide = max(1, Math.round(glyph.aspect * tall))
    val width = wide + 2
    val height = tall + 2
    val ink = FloatArray(width * height) { i ->
        val (x, y) = i % width - 1 to i / width - 1
        if (x !in 0 until wide || y !in 0 until tall) return@FloatArray 0f
        var sum = 0; var count = 0
        for (gy in y * GLYPH / tall..max(y * GLYPH / tall, (y + 1) * GLYPH / tall - 1)) for (gx in x * GLYPH / wide..max(x * GLYPH / wide, (x + 1) * GLYPH / wide - 1)) {
            sum += glyph.ink[gy * GLYPH + gx].toInt() and 0xFF; count++
        }
        sum / (255f * count)
    }
    val own: Float

    init {
        val mean = ink.average().toFloat()
        var sum = 0f
        for (i in ink.indices) { ink[i] -= mean; sum += ink[i] * ink[i] }
        own = sum
    }
}

/** What is known of boards before one is seen. pieces: tells those of other sets; null: they are not read. */
class Knowledge(val sets: List<PieceSet>, val boards: List<KnownBoard>, val glyphs: List<Glyph>, val pieces: Pieces? = null) {
    /** What the last board was read with. */
    @Volatile internal var lastSet: PieceSet? = null

    operator fun plus(more: Knowledge) = Knowledge(sets + more.sets, boards + more.boards, glyphs + more.glyphs, pieces)

    /** As [read] reads it, but for the glyphs: those are the app's own. */
    fun write(to: OutputStream) = DataOutputStream(to.buffered()).use { out ->
        fun color(it: Int) { out.writeByte(it shr 16); out.writeByte(it shr 8); out.writeByte(it) }
        out.writeShort(sets.size)
        for (set in sets) { out.writeUTF(set.name); out.writeUTF(set.source); for (sprite in set.sprites) { out.writeByte(sprite.height); out.write(sprite.planes) } }
        out.writeShort(boards.size)
        for (board in boards) { out.writeUTF(board.name); out.writeUTF(board.source); board.squares.forEach(::color); color(board.highlight); out.write(board.picture) }
        out.writeByte(0)
    }

    companion object {
        /** As scripts/build-reading.py writes it. */
        fun read(from: InputStream): Knowledge = DataInputStream(from.buffered(1 shl 16)).use { input ->
            fun bytes(count: Int) = ByteArray(count).also(input::readFully)
            val sets = List(input.readUnsignedShort()) {
                PieceSet(input.readUTF(), input.readUTF(), List(LETTERS.length) { input.readUnsignedByte().let { height -> Sprite(height, bytes(4 * SIDE * height)) } })
            }
            fun color() = (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 8) or input.readUnsignedByte()
            val boards = List(input.readUnsignedShort()) { KnownBoard(input.readUTF(), input.readUTF(), IntArray(64) { color() }, color(), bytes(3 * 64 * GRAIN * GRAIN)) }
            val glyphs = List(input.readUnsignedByte()) { "12345678abcdefgh".map { Glyph(it, input.readUnsignedByte() / 100f, bytes(GLYPH * GLYPH)) } }.flatten()
            Knowledge(sets, boards, glyphs)
        }
    }
}

/** A picture: 0xAARRGGBB per pixel. */
class Picture(val width: Int, val height: Int, val pixels: IntArray)

/** Four planes of that size: red, green and blue, times the opacity, then the opacity. */
private fun Picture.planes(across: Int, down: Int): List<FloatArray> {
    val (columns, rows) = spans(0.0, width / across.toDouble(), across, width) to spans(0.0, height / down.toDouble(), down, height)
    return List(4) { plane ->
        FloatArray(across * down) { i ->
            val (column, row) = columns[i % across] to rows[i / across]
            var sum = 0f
            for (dy in row.weights.indices) for (dx in column.weights.indices) {
                val pixel = pixels[(row.first + dy) * width + column.first + dx]
                val opacity = pixel ushr 24
                sum += row.weights[dy] * column.weights[dx] * if (plane == 3) opacity.toFloat() else (pixel shr 16 - 8 * plane and 0xFF) * opacity / 255f
            }
            sum / (row.weights.sum() * column.weights.sum())
        }
    }
}

// The same as scripts/build-reading.py does with those that came with the app.

/** images: in the order of LETTERS. */
fun pieceSet(name: String, source: String, images: List<Picture>) = PieceSet(name, source, images.map { image ->
    val height = (image.height * SIDE / image.width.toFloat()).roundToInt().coerceIn(1, 2 * SIDE)
    Sprite(height, image.planes(SIDE, height).flatMap { plane ->
        fun at(x: Int, y: Int) = if (x in 0 until SIDE && y in 0 until height) plane[y * SIDE + x] else 0f
        plane.indices.map { i ->
            val (x, y) = i % SIDE to i / SIDE
            ((at(x - 1, y - 1) + at(x + 1, y - 1) + at(x - 1, y + 1) + at(x + 1, y + 1) + 2 * (at(x, y - 1) + at(x, y + 1) + at(x - 1, y) + at(x + 1, y)) + 4 * at(x, y)) / 16)
                .roundToInt().toByte()
        }
    }.toByteArray())
})

private const val BEHIND = 0x302E2B // Chess platforms' background, which shows through some boards

fun knownBoard(name: String, source: String, image: Picture, highlight: Int): KnownBoard {
    fun at(side: Int) = image.planes(side, side).let { planes ->
        List(3) { c -> IntArray(side * side) { (planes[c][it] + (BEHIND shr 16 - 8 * c and 0xFF) * (1 - planes[3][it] / 255)).roundToInt().coerceIn(0, 255) } }
    }
    val planes = at(BOARD)
    return KnownBoard(name, source, IntArray(64) { square -> groundOf(planes) { (square / 8 * SIDE + it / SIDE) * BOARD + square % 8 * SIDE + it % SIDE } }, highlight,
        at(8 * GRAIN).flatMap { plane -> plane.map(Int::toByte) }.toByteArray())
}
