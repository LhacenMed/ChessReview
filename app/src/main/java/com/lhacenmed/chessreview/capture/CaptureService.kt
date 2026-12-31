package com.lhacenmed.chessreview.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Rect
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.IntentCompat
import com.lhacenmed.chessreview.MainActivity
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.analysis.Capture
import com.lhacenmed.chessreview.app
import com.lhacenmed.chessreview.capture.reading.BoardRect
import com.lhacenmed.chessreview.capture.reading.Knowledge
import com.lhacenmed.chessreview.capture.reading.ReadError
import com.lhacenmed.chessreview.capture.reading.Reading
import com.lhacenmed.chessreview.capture.reading.RgbImage
import com.lhacenmed.chessreview.capture.reading.findBoard
import com.lhacenmed.chessreview.capture.reading.read
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STILL_MS = 150L // no change on screen for this long: nothing is moving, as that changes each frame
private const val LIKELY_STILL_MS = 50L // for this long: it is worth reading already
private const val STILL_ATTEMPTS = 8
private const val MOVING_ATTEMPTS = 4
private const val CHANNEL = "capture"
private const val NOTIFICATION = 1

/** Keeps the screen capture and the floating button while the user plays. A tap reads the position on screen
 *  into the app's board. */
class CaptureService : Service() {
    private val scope = MainScope()
    private var projection: MediaProjection? = null
    private var frames: FrameSource? = null
    private var button: FloatingButton? = null
    private lateinit var knowledge: Deferred<Knowledge>

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
        if (projection != null || data == null) return START_NOT_STICKY
        startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val granted = getSystemService(MediaProjectionManager::class.java)
            .getMediaProjection(intent.getIntExtra(EXTRA_RESULT_CODE, 0), data)
        if (granted == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        granted.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = stopSelf() // stopped from the system's own capture controls
        }, Handler(Looper.getMainLooper()))
        projection = granted
        knowledge = scope.async(Dispatchers.IO) { knowledge(this@CaptureService) }
        scope.launch {
            // Without a connection there is nothing new, which is no reason to say anything.
            runCatching { withContext(Dispatchers.IO) { withNewcomers(this@CaptureService, knowledge.await()) } }.getOrNull()?.let { knowledge = CompletableDeferred(it) }
        }
        try {
            val screen = screenSize()
            frames = FrameSource(granted, screen.width(), screen.height(), resources.displayMetrics.densityDpi)
            button = FloatingButton(this, ::capture).also { it.show() }
            app.capturing.value = true
        } catch (error: RuntimeException) { // e.g. display over other apps was turned off meanwhile
            Toast.makeText(this, error.message ?: "The capture button could not start", Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun capture() {
        val button = button ?: return
        button.working()
        scope.launch {
            val outcome = runCatching {
                val known = knowledge.await()
                val reading = stillScreen(known)?.await() ?: movingScreen(known)
                app.session.captured(Capture(reading.squares.map { it.symbol }, reading.squares.map { it.highlighted }, reading.labelsFlipped))
            }
            button.finished(outcome.isSuccess)
            outcome.onFailure { Toast.makeText(this@CaptureService, it.message ?: "The screen could not be read", Toast.LENGTH_LONG).show() }
        }
    }

    /** Runs `block` while the button is off the screen and the screen mirrored. */
    private suspend fun <T> withoutButton(block: suspend (FrameSource) -> T): T {
        val frames = frames ?: throw ReadError("The screen capture has stopped")
        val button = button ?: throw ReadError("The screen capture has stopped")
        // The mirror starts before the button hides: hiding it changes the screen, so a frame comes even when
        // nothing else moves.
        return frames.mirrored {
            button.setHidden(true)
            try {
                delay(48) // the button's disappearance reaches the screen
                block(frames)
            } finally {
                button.setHidden(false)
            }
        }
    }

    private suspend fun nextFrame(frames: FrameSource) = frames.frameAfter(frames.frames, STILL_MS) ?: frames.current()
        ?: throw ReadError("The screen could not be captured")

    /** The position once nothing on the board is moving: a piece caught mid-move is never read. Only the board must be still,
     *  not what is around it. Null if it is never still, as what a camera sees. It is read while it is still being watched,
     *  and what was read is dropped if it moves after all. */
    private suspend fun stillScreen(known: Knowledge): Deferred<Reading>? = withoutButton { frames ->
        var seen = frames.frames
        var frame = frames.current() ?: nextFrame(frames)
        repeat(STILL_ATTEMPTS) {
            val board = scope.async(Dispatchers.Default) { findBoard(frame, known) }
            fun reading(image: RgbImage) = scope.async(Dispatchers.Default) { read(image, known, board.await()) }
            var early: Deferred<Reading>? = null
            val next = frames.frameAfter(seen, LIKELY_STILL_MS) ?: run {
                early = reading(frame)
                frames.frameAfter(seen, STILL_MS - LIKELY_STILL_MS) ?: return@withoutButton early // nothing changed
            }
            val rect = board.await()
            if (rect != null && withContext(Dispatchers.Default) { sameBoard(frame, next, rect) }) return@withoutButton early ?: reading(frame)
            early?.cancel()
            if (rect == null) return@withoutButton null
            seen = frames.frames // before the frame is taken: one that comes in between is not missed
            frame = frames.current() ?: next
        }
        null
    }

    /** The position on a screen that keeps changing, once two frames in a row show the same one. */
    private suspend fun movingScreen(known: Knowledge): Reading {
        var last: Reading? = null
        var error = ReadError("The board kept changing: tap again when nothing is moving")
        repeat(MOVING_ATTEMPTS) {
            val frame = withoutButton(::nextFrame)
            try {
                val before = last
                // The pieces stay of the set that they were of.
                val likely = if (before == null) known else Knowledge(known.sets.filter { it.name == before.set }.ifEmpty { known.sets }, known.boards, known.glyphs, known.pieces)
                val reading = withContext(Dispatchers.Default) { read(frame, likely) }
                if (before != null && reading.squares.map { it.symbol } == before.squares.map { it.symbol }) return reading
                last = reading
            } catch (unread: ReadError) {
                error = unread
            }
        }
        throw error
    }

    private fun sameBoard(a: RgbImage, b: RgbImage, board: BoardRect): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        for (y in board.y.toInt().coerceAtLeast(0) until (board.y + board.tall).toInt().coerceAtMost(a.height)) {
            for (x in board.x.toInt().coerceAtLeast(0) until (board.x + board.size).toInt().coerceAtMost(a.width)) {
                if (a.pixels[y * a.width + x] != b.pixels[y * b.width + x]) return false
            }
        }
        return true
    }

    private fun screenSize(): Rect {
        val windowManager = getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return windowManager.maximumWindowMetrics.bounds
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealMetrics(metrics)
        return Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Capture button", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_capture)
            .setContentTitle("Capture button is on")
            .setContentText("Tap it to read the position on screen into the app")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        button?.remove()
        frames?.close()
        projection?.stop()
        app.capturing.value = false
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "stop"
        private const val EXTRA_RESULT_CODE = "resultCode"
        private const val EXTRA_DATA = "data"

        /** Start with the user's permission to capture the screen, as the system's dialog returned it. */
        fun start(context: Context, resultCode: Int, data: Intent) {
            context.startForegroundService(Intent(context, CaptureService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode).putExtra(EXTRA_DATA, data))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, CaptureService::class.java).setAction(ACTION_STOP))
        }
    }
}
