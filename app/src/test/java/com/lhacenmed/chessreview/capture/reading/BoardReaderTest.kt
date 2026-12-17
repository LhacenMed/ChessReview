package com.lhacenmed.chessreview.capture.reading

import com.lhacenmed.chessreview.chess.build
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"

private fun screenshot(name: String): RgbImage {
    val image = ImageIO.read(BoardReaderTest::class.java.classLoader!!.getResource(name))
    val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width).map { it and 0xFFFFFF }.toIntArray()
    return RgbImage(image.width, image.height, pixels)
}

private fun placement(reading: Reading, flipped: Boolean) = build(
    reading.squares.map { it.symbol }, reading.squares.map { it.highlighted }, flipped, true, "", "", null,
).fen.substringBefore(' ')

class BoardReaderTest {
    @Test
    fun phoneScreenshotsReadBackExactly() {
        for (name in listOf("phone-start.jpg", "phone-wood-start.png")) {
            val image = screenshot(name)
            val reading = read(image, calibrate(image))
            assertEquals(name, START, placement(reading, false))
            assertEquals(name, false, reading.labelsFlipped)
        }
    }

    @Test
    fun blackAtTheBottomIsRecognisedFromTheCoordinates() {
        val profile = calibrate(screenshot("phone-wood-start.png"))
        val reading = read(screenshot("phone-wood-black.png"), profile)
        assertEquals(true, reading.labelsFlipped)
        assertEquals("rnbqr1k1/ppp1pp1p/6pb/3n4/2P1P1P1/1P3P1N/P2P3P/R1BQKB1R", placement(reading, true))
    }

    @Test
    fun anotherThemeIsRefusedNotMisread() {
        val green = calibrate(screenshot("phone-start.jpg"))
        assertThrows(ReadError::class.java) { read(screenshot("phone-wood-start.png"), green) }
    }

    @Test
    fun aScreenWithoutAStartPositionCannotBeLearned() {
        assertThrows(ReadError::class.java) { calibrate(screenshot("phone-wood-black.png")) }
    }

    @Test
    fun profileSurvivesSavingAndLoading() {
        val image = screenshot("phone-wood-start.png")
        val file = File.createTempFile("profile", ".bin").apply { deleteOnExit() }
        calibrate(image).save(file)
        val loaded = Profile.load(file)!!
        assertEquals(START, placement(read(image, loaded), false))
        assertEquals(true, read(screenshot("phone-wood-black.png"), loaded).labelsFlipped)
    }
}
