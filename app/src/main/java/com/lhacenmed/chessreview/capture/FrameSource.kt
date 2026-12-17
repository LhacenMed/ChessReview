package com.lhacenmed.chessreview.capture

import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.lhacenmed.chessreview.capture.reading.RgbImage
import java.io.Closeable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The screen, mirrored only while `mirrored` runs: in between Android draws nothing for it, so an idle capture
 *  button costs nothing. While mirrored, a frame arrives only when something on screen changes, so the latest one
 *  is the current screen, and no new frame means a still screen. */
class FrameSource(projection: MediaProjection, width: Int, height: Int, dpi: Int) : Closeable {
    private val thread = HandlerThread("screen-frames").apply { start() }
    private val handler = Handler(thread.looper)
    private val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
    private val lock = Any()
    private var latest: Image? = null // guarded by lock, like count
    private var count = 0L
    private val display: VirtualDisplay

    init {
        reader.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            synchronized(lock) {
                latest?.close()
                latest = image
                count++
            }
        }, handler)
        display = projection.createVirtualDisplay("chess-review", width, height, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, handler)
            ?: throw IllegalStateException("The screen capture could not start")
    }

    /** Runs `block` with the screen mirrored into the reader, then stops the mirror and drops its last frame. */
    suspend fun <T> mirrored(block: suspend () -> T): T {
        display.surface = reader.surface
        try {
            return block()
        } finally {
            display.surface = null
            synchronized(lock) {
                latest?.close()
                latest = null
            }
        }
    }

    /** How many frames have arrived so far. */
    val frames: Long get() = synchronized(lock) { count }

    /** The first frame after the `after`th, or null if the screen did not change within `timeoutMs`. */
    suspend fun frameAfter(after: Long, timeoutMs: Long): RgbImage? {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            if (frames > after) return current()
            delay(16)
        }
        return null
    }

    /** The screen as it is now. */
    suspend fun current(): RgbImage? = withContext(Dispatchers.Default) { synchronized(lock) { latest?.let(::toRgb) } }

    private fun toRgb(image: Image): RgbImage {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val (rowStride, pixelStride) = plane.rowStride to plane.pixelStride
        val (w, h) = image.width to image.height
        val pixels = IntArray(w * h)
        val row = ByteArray(rowStride)
        for (y in 0 until h) {
            buffer.position(y * rowStride)
            buffer.get(row, 0, minOf(rowStride, buffer.remaining()))
            for (x in 0 until w) {
                val at = x * pixelStride
                pixels[y * w + x] = (row[at].toInt() and 0xFF shl 16) or (row[at + 1].toInt() and 0xFF shl 8) or (row[at + 2].toInt() and 0xFF)
            }
        }
        return RgbImage(w, h, pixels)
    }

    override fun close() {
        display.release()
        reader.setOnImageAvailableListener(null, null)
        synchronized(lock) { latest?.close(); latest = null }
        reader.close()
        thread.quitSafely()
    }
}
