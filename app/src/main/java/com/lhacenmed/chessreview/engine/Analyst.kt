package com.lhacenmed.chessreview.engine

import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveList
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.positionEval
import java.util.Locale
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

// One Stockfish on half the cores, analysing only the position on screen. Its lines stream in from the first depth,
// so a best move shows at once and improves while it thinks; a newer position stops it.

/** One of the best lines, ready to show. score is from white's view: +0.36, -1.20, #3, #-2. moves: the line in UCI. */
data class Line(val move: String, val san: String, val score: String, val text: String, val depth: Int, val moves: List<String>)

/** The engine's view of `fen` so far. thinking: still searching. */
data class Analysis(
    val fen: String,
    val lines: List<Line> = emptyList(),
    val nodesPerSecond: Long = 0,
    val thinking: Boolean = true,
    val error: String? = null,
    val eval: PositionEval? = null, // the same lines as numbers, to judge moves by
) {
    val depth get() = lines.firstOrNull()?.depth ?: 0
}

const val LINES = 2
/** Stockfish's threads for an engine power: 1 light, 2 balanced, 0 full (half the cores; the rest stay the phone's). */
fun threadsFor(power: Int) = if (power > 0) power else maxOf(2, Runtime.getRuntime().availableProcessors() / 2)
private const val HASH_MB = 64
private const val UPDATE_MS = 150L // the screen is told at most this often while it thinks

private const val BEFORE = "depth 12" // enough to judge the move that led away from a position

private class Job(val position: Explored, val limit: String, val threads: Int, val before: Explored?, val generation: Int)

/** lowerPriority runs first on the engine thread: the Stockfish process it starts inherits its priority.
 *  evaluated is told, on that thread, of every position looked at. */
class Analyst(private val executable: String, private val network: String, private val lowerPriority: () -> Unit = {}) {
    @Volatile var evaluated: (fen: String, PositionEval) -> Unit = { _, _ -> }
    private val lock = Object() // guards job and generation; the engine thread waits on it for work
    private var job: Job? = null
    @Volatile private var generation = 0 // the newest request's number
    @Volatile private var engine: Stockfish? = null // started and replaced on the engine thread only
    private var started = false

    private val _analysis = MutableStateFlow<Analysis?>(null)
    /** The latest position asked for and what is known of it. The previous one's stays until the first line arrives. */
    val analysis: StateFlow<Analysis?> = _analysis

    /** Analyse `position` for `seconds` (0: until the next request) on `threads`, stopping whatever was being analysed.
     *  before: the position the last move was played in, if it was never looked at: it gets a short look first. */
    fun want(position: Explored, seconds: Int, threads: Int, before: Explored? = null) {
        synchronized(lock) {
            if (!started) {
                started = true
                thread(isDaemon = true, name = "stockfish") { lowerPriority(); serve() }
            }
            generation += 1
            job = Job(position, if (seconds > 0) "movetime ${seconds * 1000L}" else "infinite", threads, before, generation)
            lock.notifyAll()
        }
        engine?.stop()
    }

    /** Stops thinking, keeping what was found so far on screen. */
    fun stop() {
        synchronized(lock) {
            generation += 1
            job = null
            _analysis.update { it?.copy(thinking = false) } // with the lock: no line still on its way can undo it
        }
        engine?.stop()
    }

    private fun serve() {
        while (true) {
            val next = synchronized(lock) {
                while (job == null) lock.wait()
                job!!.also { job = null }
            }
            val wanted = { next.generation == generation }
            val fen = next.position.fen
            var last = Analysis(fen, thinking = true)
            var told = 0L
            // The previous position's lines stay on screen (and in the eval bar) until this one's first arrive.
            fun tell(analysis: Analysis) = synchronized(lock) { if (wanted()) _analysis.value = analysis }
            try {
                val stockfish = engine ?: Stockfish(executable, network, next.threads, HASH_MB).also { engine = it }
                next.before?.let { before ->
                    var found = emptyList<EngineLine>()
                    stockfish.analyse(before.setup, LINES, BEFORE, next.threads, wanted) { found = it }
                    if (found.isNotEmpty()) evaluated(before.fen, positionEval(before.fen, found))
                }
                stockfish.analyse(next.position.setup, LINES, next.limit, next.threads, wanted) { found ->
                    val eval = positionEval(fen, found)
                    last = Analysis(fen, describe(fen, found), found.first().nodesPerSecond, eval = eval)
                    val now = System.currentTimeMillis()
                    if (now - told >= UPDATE_MS) { told = now; tell(last); evaluated(fen, eval) }
                }
                last.eval?.let { evaluated(fen, it) }
                tell(last.copy(thinking = false))
            } catch (error: Exception) { // an engine line that cannot be read fails this position, not the app
                engine?.close()
                engine = null // crashed: the next search starts a fresh one
                tell(last.copy(thinking = false, error = error.message ?: "Stockfish failed"))
            }
        }
    }
}

/** Engine lines as moves in SAN, with the score from white's view. */
fun describe(fen: String, found: List<EngineLine>): List<Line> {
    val whiteToMove = fen.split(' ')[1] == "w"
    val fullMove = fen.split(' ')[5].toInt()
    return found.filter { it.moves.isNotEmpty() }.map { line ->
        val moves = line.moves
        val list = MoveList(fen)
        moves.forEachIndexed { ply, uci ->
            list += Move(uci, if (whiteToMove == (ply % 2 == 0)) Side.WHITE else Side.BLACK)
        }
        val san = list.toSanArray().toList()
        val text = buildString {
            san.forEachIndexed { ply, move ->
                val white = whiteToMove == (ply % 2 == 0)
                val number = fullMove + (ply + if (whiteToMove) 0 else 1) / 2
                if (white) append("$number. ") else if (ply == 0) append("$number... ")
                append(move).append(' ')
            }
        }.trim()
        val sign = if (whiteToMove) 1 else -1
        val score = line.mate?.let { "#${it * sign}" } ?: String.format(Locale.US, "%+.2f", (line.centipawns ?: 0) * sign / 100.0)
        Line(moves[0], san[0], score, text, line.depth, moves)
    }
}
