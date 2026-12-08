package com.lhacenmed.chessreview

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.capture.CaptureService
import com.lhacenmed.chessreview.ui.Background
import com.lhacenmed.chessreview.ui.BoardScreen
import com.lhacenmed.chessreview.ui.CaptureControls
import com.lhacenmed.chessreview.ui.ChessReviewTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = app
        setContent {
            ChessReviewTheme {
                val board by app.session.state.collectAsStateWithLifecycle()
                val settings by app.store.settings.collectAsStateWithLifecycle()
                val known by app.analyst.known.collectAsStateWithLifecycle()
                val failures by app.analyst.failures.collectAsStateWithLifecycle()
                val profile by app.store.profile.collectAsStateWithLifecycle()
                val capturing by app.capturing.collectAsStateWithLifecycle()
                var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(this)) }
                LifecycleResumeEffect(Unit) {
                    canOverlay = Settings.canDrawOverlays(this@MainActivity) // back from the system's settings
                    onPauseOrDispose {}
                }

                val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    result.data?.takeIf { result.resultCode == RESULT_OK }?.let { CaptureService.start(this, result.resultCode, it) }
                }
                val startCapture = { projection.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
                val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    startCapture() // the button works either way; the permission only shows its notification
                }

                Box(Modifier.fillMaxSize().background(Background)) {
                    BoardScreen(
                        board, settings, known, failures, app.session,
                        CaptureControls(
                            capturing = capturing,
                            canOverlay = canOverlay,
                            learned = profile != null,
                            start = { if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else startCapture() },
                            stop = { CaptureService.stop(this@MainActivity) },
                            allowOverlay = { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
                        ),
                        app.store::changeSettings,
                    )
                }
            }
        }
    }
}
