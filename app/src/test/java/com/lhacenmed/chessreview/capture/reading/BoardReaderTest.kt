package com.lhacenmed.chessreview.capture.reading

import com.lhacenmed.chessreview.chess.build
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"
private val knowledge = File("src/main/assets/reading.bin").inputStream().use(Knowledge::read)
    .let { Knowledge(it.sets, it.boards, it.glyphs, File("src/main/assets/pieces.bin").inputStream().use(Pieces::read)) }

private fun Reading.text() = squares.joinToString("") { "${it.symbol ?: '.'}" }

private fun screenshot(name: String): RgbImage {
    val image = ImageIO.read(BoardReaderTest::class.java.classLoader!!.getResource(name))
    val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width).map { it and 0xFFFFFF }.toIntArray()
    return RgbImage(image.width, image.height, pixels)
}

private fun placement(reading: Reading, flipped: Boolean) = build(
    reading.squares.map { it.symbol }, reading.squares.map { it.highlighted }, flipped, true, "", "", null,
).fen.substringBefore(' ')

private const val MIDDLEGAME = "r..qk..r" + "pp...ppp" + "..n.bn.." + "..bpp..." + "....P..." + "..NP.N.." + "PPP..PPP" + "R.BQKB.R"

/** A screen with that board on it, each square 32 pixels, its top left at (x, y). */
private fun drawn(set: PieceSet, board: KnownBoard, x: Int, y: Int, position: String = MIDDLEGAME, marked: Set<Int> = emptySet()): RgbImage {
    val (width, height) = 360 to 640
    val screen = RgbImage(width, height, IntArray(width * height) { 0x262421 })
    for (i in 0 until BOARD * BOARD) {
        val (bx, by) = i % BOARD to i / BOARD
        val at = by / 2 * 8 * GRAIN + bx / 2
        var color = (0..2).fold(0) { all, plane -> (all shl 8) or (board.picture[plane * 64 * GRAIN * GRAIN + at].toInt() and 0xFF) }
        if (by / SIDE * 8 + bx / SIDE in marked) color = between(color, board.highlight)
        screen.pixels[(y + by) * width + x + bx] = color
    }
    for (square in 0 until 64) {
        val sprite = set.sprites.getOrNull(LETTERS.indexOf(position[square])) ?: continue
        for (i in 0 until SIDE * sprite.height) {
            val at = (y + (square / 8 + 1) * SIDE - sprite.height + i / SIDE) * width + x + square % 8 * SIDE + i % SIDE
            val through = 255 - sprite.opacity(i)
            fun mix(own: Int, shift: Int) = minOf(255, own + (screen.pixels[at] shr shift and 0xFF) * through / 255) shl shift
            screen.pixels[at] = mix(sprite.red(i), 16) or mix(sprite.green(i), 8) or mix(sprite.blue(i), 0)
        }
    }
    return screen
}

/** That screen as a camera sees it: larger, turned, from the side, black turned grey, reddish and brighter to the right. */
private fun photographed(screen: RgbImage): RgbImage {
    val (width, height) = 1000 to 1500
    return RgbImage(width, height, IntArray(width * height) {
        val (x, y) = (it % width - 500) / 2.6 to (it / width - 750) / 2.6
        val far = 1 + x * 0.0003 - y * 0.0002
        val (sx, sy) = ((x + y * 0.06) / far + 178).toInt() to ((y - x * 0.06) / far + 228).toInt()
        val pixel = if (sx in 0 until screen.width && sy in 0 until screen.height) screen.pixels[sy * screen.width + sx] else 0
        fun seen(shift: Int, cast: Double) = (50 + (pixel shr shift and 0xFF) * cast * (0.75 + x * 0.0003)).toInt().coerceIn(0, 255) shl shift
        seen(16, 1.05) or seen(8, 0.95) or seen(0, 0.92)
    })
}

class BoardReaderTest {
    @Test
    fun phoneScreenshotsReadBackExactly() {
        for (name in listOf("phone-start.jpg", "phone-wood-start.png")) {
            val reading = read(screenshot(name), knowledge)
            assertEquals(name, START, placement(reading, false))
            assertEquals(name, false, reading.labelsFlipped)
        }
    }

    @Test
    fun blackAtTheBottomIsRecognisedFromTheCoordinates() {
        val reading = read(screenshot("phone-wood-black.png"), knowledge)
        assertEquals(true, reading.labelsFlipped)
        assertEquals("rnbqr1k1/ppp1pp1p/6pb/3n4/2P1P1P1/1P3P1N/P2P3P/R1BQKB1R", placement(reading, true))
    }

    @Test
    fun everySetIsReadWhereverTheBoardIs() {
        for ((i, set) in knowledge.sets.withIndex()) {
            if (set.name == "War is Over") continue // its White and Black look the same
            val board = knowledge.boards.first { it.name == listOf("Green", "Blue", "Brown")[i % 3] }
            val (x, y) = i * 7 % 104 to 64 + i * 29 % 300
            val reading = read(drawn(set, board, x, y, marked = setOf(36, 52)), knowledge)
            assertEquals(set.name, MIDDLEGAME, reading.squares.joinToString("") { "${it.symbol ?: '.'}" })
            assertEquals(set.name, listOf(36, 52), reading.squares.indices.filter { reading.squares[it].highlighted })
            assertTrue(set.name, abs(reading.rect.x - x) < 1 && abs(reading.rect.y - y) < 1)
        }
    }

    @Test
    fun boardsInPostsAndVideosAreRead() {
        for ((name, position, marked) in listOf(
            Triple("arrow-glow", "3rn1Qk/p5pn/1p3p2/P7/2N5/1B4P1/2P1q2P/6K1", listOf(6, 27)),
            Triple("arrow-badge", "k1n5/8/PP6/3B4/N7/6K1/5P2/7q", listOf(27, 48)),
            Triple("stretched", "4r1k1/p1q2p2/1p1R2p1/5N2/1P2n1QP/P5P1/5P2/6K1", listOf(14, 22)),
            Triple("cut", "r3k1nr/1p3pQp/p7/3p4/3Np3/4P3/PqP2PPP/R3KB1R", listOf(17, 35, 49)),
        )) {
            val reading = readShown(screenshot("board-$name.jpg"), knowledge)
            assertEquals(name, position.replace("/", "").replace(Regex("\\d")) { ".".repeat(it.value.toInt()) }, reading.text())
            assertEquals(name, marked, reading.squares.indices.filter { reading.squares[it].highlighted })
        }
    }

    /** Each pixel three times as wide and `tall` times as high, as a video that was made to fit. */
    private fun stretched(screen: RgbImage, tall: Double): RgbImage {
        val (width, height) = screen.width * 3 to (screen.height * tall).toInt()
        return RgbImage(width, height, IntArray(width * height) { screen.pixels[(it / width / tall).toInt() * screen.width + it % width / 3] })
    }

    @Test
    fun aStretchedBoardIsRead() {
        val screen = drawn(knowledge.sets.first { it.name == "Neo" }, knowledge.boards.first { it.name == "Brown" }, 50, 200)
        for (tall in listOf(2.5, 3.7)) assertEquals("$tall", MIDDLEGAME, readShown(stretched(screen, tall), knowledge).text())
    }

    @Test
    fun aBoardCutAtItsEdgesIsRead() {
        val screen = drawn(knowledge.sets.first { it.name == "Neo" }, knowledge.boards.first { it.name == "Green" }, 50, 100)
        for (y in 0 until screen.height) for (x in 0 until screen.width) if (x < 55 || y < 105) screen.pixels[y * screen.width + x] = 0
        assertEquals(MIDDLEGAME, readShown(screen, knowledge).text())
    }

    @Test
    fun aSetThatIsNotKnownIsReadWithAnArrowOverIt() {
        for (name in listOf("cburnett", "Classic", "Neo", "Club")) {
            val screen = drawn(knowledge.sets.first { it.name == name }, knowledge.boards.first { it.name == "Blue" }, 50, 100)
            for (i in 0..1100) for (w in -4..4) { // from b6 to f2
                val at = 50 + 48 + i * 128 / 1100
                screen.pixels[(100 + 80 + i * 128 / 1100) * screen.width + at + w] = 0xE03030
            }
            // Another set of that name would do as well.
            val others = Knowledge(knowledge.sets.filter { it.name.take(3) != name.take(3) }, knowledge.boards, knowledge.glyphs, knowledge.pieces)
            assertEquals(name, MIDDLEGAME, readShown(screen, others).text())
        }
    }

    @Test
    fun aBoardThatACameraSeesIsRead() {
        for (name in listOf("Endgame Heroes", "Neo", "Alpha")) {
            val screen = drawn(knowledge.sets.first { it.name == name }, knowledge.boards.first { it.name == "Green" }, 50, 100)
            assertEquals(name, MIDDLEGAME, read(photographed(screen), knowledge).squares.joinToString("") { "${it.symbol ?: '.'}" })
        }
    }

    @Test
    fun aSetThatIsNotKnownIsReadThroughACamera() {
        val screen = drawn(knowledge.sets.first { it.name == "cburnett" }, knowledge.boards.first { it.name == "Green" }, 50, 100)
        val others = Knowledge(knowledge.sets.filter { it.name != "cburnett" }, knowledge.boards, knowledge.glyphs, knowledge.pieces)
        assertEquals(MIDDLEGAME, read(photographed(screen), others).text())
    }

    @Test
    fun whatCannotBeToldApartIsRefused() {
        val set = knowledge.sets.first { it.name == "War is Over" }
        assertThrows(ReadError::class.java) { read(drawn(set, knowledge.boards.first { it.name == "Green" }, 50, 100), knowledge) }
    }

    @Test
    fun somethingOverTheBoardIsRefused() {
        val screen = drawn(knowledge.sets.first { it.name == "Neo" }, knowledge.boards.first { it.name == "Green" }, 50, 100)
        for (panel in listOf(0x3A3835, 0x000000, 0xFFFFFF)) {
            for (y in 170 until 290) for (x in 60 until 250) screen.pixels[y * screen.width + x] = panel
            assertThrows("$panel", ReadError::class.java) { read(screen, knowledge) }
        }
    }

    @Test
    fun aScreenWithoutABoardHasNone() {
        assertNull(findBoard(RgbImage(360, 640, IntArray(360 * 640) { (it % 360 / 45 + it / 360 / 9) * 5 }), knowledge))
    }

    @Test
    fun newcomersAreKeptAsTheyWere() {
        val image = Picture(150, 150, IntArray(150 * 150) { if (it % 150 in 40..110 && it / 150 > 30) 0xFF2060C0.toInt() else 0 })
        val set = pieceSet("New", "https://new/wk.png", LETTERS.map { image })
        val board = knownBoard("New", "https://new/board.png", Picture(400, 400, IntArray(400 * 400) { if ((it % 400 / 50 + it / 400 / 50) % 2 == 0) 0xFFEEEED2.toInt() else 0xFF769656.toInt() }), 0xFFFF33)
        assertEquals(listOf(0xEEEED2, 0x769656), board.squares.take(2))
        assertEquals(255, set.sprites[0].opacity(16 * SIDE + 16))
        assertEquals(0, set.sprites[0].opacity(0))
        val kept = Knowledge.read(ByteArrayOutputStream().also { Knowledge(listOf(set), listOf(board), emptyList()).write(it) }.toByteArray().inputStream())
        assertEquals(set.sprites.map { it.planes.asList() }, kept.sets.single().sprites.map { it.planes.asList() })
        assertEquals(board.picture.asList(), kept.boards.single().picture.asList())
        assertEquals("https://new/wk.png" to "https://new/board.png", kept.sets.single().source to kept.boards.single().source)
        assertEquals(0xFFFF33, kept.boards.single().highlight)
    }
}
