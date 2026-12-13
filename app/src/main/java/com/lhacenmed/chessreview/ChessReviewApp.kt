package com.lhacenmed.chessreview

import android.app.Application
import android.content.Context
import android.os.Process
import com.lhacenmed.chessreview.data.Session
import com.lhacenmed.chessreview.data.Store
import com.lhacenmed.chessreview.engine.Analyst
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** The app's shared parts, for the screen and the capture service alike. */
class ChessReviewApp : Application() {
    lateinit var store: Store
    lateinit var analyst: Analyst
    lateinit var session: Session
    val capturing = MutableStateFlow(false) // the floating button is showing

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        // Android installs native files where they may be run; Stockfish is packaged as one for that reason.
        analyst = Analyst("${applicationInfo.nativeLibraryDir}/libstockfish.so") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) // below the game and the screen, yet not starved
        }
        session = Session(store, analyst, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
}

val Context.app get() = applicationContext as ChessReviewApp
