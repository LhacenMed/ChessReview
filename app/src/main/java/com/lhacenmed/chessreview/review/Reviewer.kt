package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.engine.EngineLine
import com.lhacenmed.chessreview.engine.Stockfish
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Runs Stockfish over whole games. lowerPriority runs first on its thread: the process it starts inherits it. */
class Reviewer(private val executable: String, private val network: String, private val lowerPriority: () -> Unit = {}) {
    private val executor = Executors.newSingleThreadExecutor { run -> Thread({ lowerPriority(); run.run() }, "reviewer").apply { isDaemon = true } }
    private val thread = executor.asCoroutineDispatcher()
    private var engine: Stockfish? = null // on that thread only; kept between calls, as starting it takes a moment

    /**
     * Evaluates every position, searching `nodes` nodes in each, and tells `progress` how many are done. Cancelling
     * stops the engine. It works from the last position back: what it remembers of the positions after one makes the
     * search of it deeper, and the verdict on the move between them consistent.
     * `found` is filled on the way: what is in it already is not searched again, so a stopped review can go on.
     */
    suspend fun evaluate(positions: List<Explored>, nodes: Int, threads: Int, found: Array<PositionEval?> = arrayOfNulls(positions.size),
                         progress: (Int) -> Unit = {}): List<PositionEval> =
        withContext(thread) {
            val running = coroutineContext
            val stockfish = engine ?: Stockfish(executable, network, threads, HASH_MB).also { engine = it }
            // This thread is busy with the search, so another one waits for the cancelling.
            val stop = launch(Dispatchers.Default) { try { awaitCancellation() } finally { runCatching { stockfish.stop() } } }
            try {
                for (i in positions.indices.reversed()) {
                    running.ensureActive()
                    if (found[i] == null) found[i] = over(positions[i]) ?: run {
                        var last = emptyList<EngineLine>()
                        stockfish.analyse(positions[i].setup, LINES, "nodes $nodes", threads, { running.isActive }) { last = it }
                        running.ensureActive()
                        positionEval(positions[i].fen, last)
                    }
                    progress(positions.size - i)
                }
                found.map { it!! }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) { // crashed: the next call starts a fresh one
                close()
                throw error
            } finally {
                stop.cancel()
            }
        }

    /** Ends the engine once it is done with what it was asked. */
    fun release() = executor.execute(::close)

    private fun close() {
        engine?.close()
        engine = null
    }

    private companion object {
        const val HASH_MB = 128
        const val LINES = 2 // the second best tells a great move from a merely good one
    }
}

/** The evaluation of a position where the game is over, which the engine is not asked about. */
fun over(position: Explored): PositionEval? = position.gameOver?.let {
    PositionEval(if (it.result == "1/2-1/2") Eval.EVEN else Eval.mate(0, byWhite = it.result == "1-0"), emptyList(), 0)
}
