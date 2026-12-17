package com.lhacenmed.chessreview

import android.app.Application
import android.content.Context
import android.os.Process
import com.lhacenmed.chessreview.analysis.Analyses
import com.lhacenmed.chessreview.analysis.Session
import com.lhacenmed.chessreview.engine.Analyst
import com.lhacenmed.chessreview.engine.EngineNetwork
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.Reviews
import com.lhacenmed.chessreview.review.Reviewer
import com.lhacenmed.chessreview.settings.Store
import com.lhacenmed.chessreview.sound.Sounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** The app's shared parts, for the screens and the capture service alike. */
class ChessReviewApp : Application() {
    lateinit var store: Store
    lateinit var network: EngineNetwork
    lateinit var analyst: Analyst
    lateinit var session: Session
    lateinit var library: Library
    lateinit var reviews: Reviews
    lateinit var sounds: Sounds
    lateinit var analyses: Analyses
    val capturing = MutableStateFlow(false) // the floating button is showing

    override fun onCreate() {
        super.onCreate()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        store = Store(this)
        // Android installs native files where they may be run; Stockfish is packaged as one for that reason.
        val stockfish = "${applicationInfo.nativeLibraryDir}/libstockfish.so"
        val lowerPriority = { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) } // below the screen, yet not starved
        network = EngineNetwork(noBackupFilesDir.resolve("engine"), scope)
        analyst = Analyst(stockfish, network.file.path, lowerPriority)
        session = Session(store, analyst, network, scope)
        library = Library(this, store, scope)
        reviews = Reviews(library, store, Reviewer(stockfish, network.file.path, lowerPriority), network, scope)
        sounds = Sounds(this, store.settings)
        session.replied = sounds::move
        analyses = Analyses(filesDir.resolve("analyses"))
    }
}

val Context.app get() = applicationContext as ChessReviewApp
