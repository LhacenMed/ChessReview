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
import com.lhacenmed.chessreview.capture.reading.Profile
import com.lhacenmed.chessreview.capture.reading.ReadError
import com.lhacenmed.chessreview.capture.reading.RgbImage
import com.lhacenmed.chessreview.capture.reading.calibrate
import com.lhacenmed.chessreview.capture.reading.locate
import com.lhacenmed.chessreview.capture.reading.read
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STILL_MS = 300L // no change on screen for this long: nothing is moving
private const val STILL_ATTEMPTS = 8
private const val CHANNEL = "capture"
private const val NOTIFICATION = 1

/** Keeps the screen capture and the floating button while the user plays. A tap learns the board (the first time,
 *  or when asked to again) or reads the position on screen into the app's board. */
class CaptureService : Service() {
    private val scope = MainScope()
    private var projection: MediaProjection? = null
    private var frames: FrameSource? = null
    private var button: FloatingButton? = null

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
        val store = app.store
        button.working()
        scope.launch {
            val outcome = runCatching {
                val profile = store.profile.value
                val learning = profile == null || store.settings.value.learnNext
                var learned: Profile? = null
                // The board is found with the profile being learned, or the one learned before: only it must be still.
                val image = stillScreen { image ->
                    if (learning) calibrate(image).also { learned = it }.rect
                    else locate(image, profile!!.light, profile.dark)
                        ?: throw ReadError("Your learned board is not on the screen. If its colours changed, learn it again in the app")
                }
                withContext(Dispatchers.Default) {
                    if (learning) {
                        store.learned(learned ?: calibrate(image))
                        "Board learned. Tap the button on any position to read it"
                    } else {
                        val reading = read(image, profile!!)
                        app.session.captured(Capture(reading.squares.map { it.symbol }, reading.squares.map { it.highlighted },
                            reading.labelsFlipped))
                        null
                    }
                }
            }
            button.finished(outcome.isSuccess)
            val message = outcome.getOrElse { it.message ?: "The screen could not be read" }
            if (message != null) Toast.makeText(this@CaptureService, message, Toast.LENGTH_LONG).show()
        }
    }

    /** The screen without the button, once nothing on the board is moving: a piece caught mid-move is never read.
     *  boardOf finds the board in a frame, or throws why it can't. */
    private suspend fun stillScreen(boardOf: (RgbImage) -> BoardRect): RgbImage {
        val frames = frames ?: throw ReadError("The screen capture has stopped")
        val button = button ?: throw ReadError("The screen capture has stopped")
        // The mirror starts before the button hides: hiding it changes the screen, so a frame comes even when
        // nothing else moves.
        return frames.mirrored { stillFrame(frames, button, boardOf) }
    }

    private suspend fun stillFrame(frames: FrameSource, button: FloatingButton, boardOf: (RgbImage) -> BoardRect): RgbImage {
        button.setHidden(true)
        try {
            delay(48) // the button's disappearance reaches the screen
            var frame = frames.frameAfter(frames.frames, STILL_MS) ?: frames.current()
                ?: throw ReadError("The screen could not be captured")
            repeat(STILL_ATTEMPTS) {
                val next = frames.frameAfter(frames.frames, STILL_MS) ?: return frame // nothing changed
                val board = withContext(Dispatchers.Default) { boardOf(frame) }
                if (withContext(Dispatchers.Default) { sameBoard(frame, next, board) }) return next
                frame = next
            }
            throw ReadError("The board kept changing: tap again when nothing is moving")
        } finally {
            button.setHidden(false)
        }
    }

    private fun sameBoard(a: RgbImage, b: RgbImage, board: BoardRect): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        for (y in board.y until minOf(board.y + board.size, a.height)) {
            for (x in board.x until minOf(board.x + board.size, a.width)) {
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
