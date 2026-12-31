package com.lhacenmed.chessreview

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import android.app.Application
import android.content.Context
import android.os.Process
import com.lhacenmed.chessreview.analysis.Analyses
import com.lhacenmed.chessreview.analysis.SavedAnalysis
import com.lhacenmed.chessreview.analysis.Session
import com.lhacenmed.chessreview.chess.Tree
import com.lhacenmed.chessreview.chess.parsePgn
import com.lhacenmed.chessreview.engine.Analyst
import com.lhacenmed.chessreview.engine.EngineNetwork
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.Reviews
import com.lhacenmed.chessreview.play.Match
import com.lhacenmed.chessreview.review.Reviewer
import com.lhacenmed.chessreview.settings.Store
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.update.UpdateMonitor
import com.lhacenmed.chessreview.update.UpdateSettings
import com.lhacenmed.chessreview.update.support.NetworkMonitor
import com.lhacenmed.chessreview.update.support.UpdateNotifications
import kotlinx.coroutines.CoroutineScope
import com.lhacenmed.chessreview.look.unpackLooks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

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
    lateinit var match: Match
    lateinit var networkMonitor: NetworkMonitor
    lateinit var updateSettings: UpdateSettings
    lateinit var updateMonitor: UpdateMonitor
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
        reviews = Reviews(library, store, Reviewer(stockfish, network.file.path, lowerPriority), network, scope, EngineNetwork.maia(noBackupFilesDir.resolve("maia"), scope))
        sounds = Sounds(this, store.settings)
        session.replied = sounds::move
        analyses = Analyses(filesDir.resolve("analyses"))
        // What is read from the screen is kept by itself, with the moves tried on it.
        val before = session.state.value // kept already, or deleted since
        scope.launch {
            session.state.collectLatest { board ->
                if (board === before || board.capture == null || board.savedAs == null || board.tree == null) return@collectLatest
                delay(KEEP_AFTER)
                val tree = board.tree
                val moves = tree.line().size - 1
                analyses.save(SavedAnalysis(board.savedAs, if (moves == 0) "Position from the screen" else "Game from the screen, $moves ${if (moves == 1) "move" else "moves"}", null, tree, board.at))
            }
        }
        match = Match(stockfish, network, scope).also { it.moved = sounds::move }
        scope.launch(Dispatchers.IO) { store.settings.collect { unpackLooks(this@ChessReviewApp, it) } }
        if (!store.importsSaved) scope.launch {
            library.imported().forEachIndexed { i, (game, pgn) ->
                val line = runCatching { parsePgn(pgn).positions }.getOrNull() ?: return@forEachIndexed
                analyses.save(SavedAnalysis(game.endTime * 1000 + i, game.title, game.url, Tree.of(line), line.lastIndex))
            }
            store.importsSaved = true
        }
        // The in-app updater - Sona's: keeps the latest release in view while the app is open, and the work
        // that checks, delivers and installs one while it is closed scheduled as the Updates settings ask.
        UpdateNotifications.createChannels(this)
        networkMonitor = NetworkMonitor(this, scope)
        updateSettings = UpdateSettings(this)
        updateMonitor = UpdateMonitor(this, scope, networkMonitor, updateSettings)
        updateMonitor.start()
    }
}

private const val KEEP_AFTER = 300L // milliseconds: the board may still be changing

val Context.app get() = applicationContext as ChessReviewApp
