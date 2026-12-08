package com.lhacenmed.chessreview.engine

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.concurrent.thread

// The desktop analyzer's engine.py on the phone. The position asked for is searched on its own engine, and a newer
// request stops it. Stockfish runs at the lowest priority on half the cores, so the phone never waits for it. Meanwhile a pool of smaller engines analyses every position one move ahead,
// and the engine's expected reply along each best line, so the next request is usually answered from memory at once.

/** One of the best lines, ready to show. score is from white's view: +0.36, -1.20, #3, #-2. moves: the line in UCI. */
data class Line(val move: String, val san: String, val score: String, val text: String, val depth: Int, val moves: List<String>)

const val LINES = 3
private val CORES = Runtime.getRuntime().availableProcessors()
private val BUDGET = maxOf(1, CORES / 2) // Stockfish's threads at once: the other cores stay the phone's
private const val PREDICTOR_THREADS = 2
private val PREDICTORS = maxOf(1, BUDGET / PREDICTOR_THREADS) // together as many threads as the main engine
private const val REMEMBERED = 2048 // analyses kept, the least recently used dropped first

fun analysisKey(fen: String, seconds: Int) = "$seconds|$fen" // a result only answers the same question

private class Job(val fen: String, val seconds: Int, val generation: Int) {
    val key = analysisKey(fen, seconds)
}

/** One Stockfish process, started when first needed and again after a crash. */
private class Engine(private val executable: String, private val threads: Int, private val hashMb: Int) {
    @Volatile var key: String? = null // what it is searching
    @Volatile private var process: Stockfish? = null

    fun search(job: Job, wanted: () -> Boolean): List<EngineLine>? {
        val engine = process ?: Stockfish(executable, threads, hashMb).also { process = it }
        try {
            return engine.analyse(job.fen, LINES, job.seconds * 1000L, wanted)
        } catch (error: Exception) {
            engine.close()
            process = null // crashed: the next search starts a fresh one
            throw error
        }
    }

    fun stop() = process?.stop()
}

/** lowerPriority runs first on each engine thread: the Stockfish processes they start inherit its priority. */
class Analyst(executable: String, private val lowerPriority: () -> Unit = {}) {
    private val main = Engine(executable, BUDGET, 64)
    private val predictors = List(PREDICTORS) { Engine(executable, PREDICTOR_THREADS, 16) }
    private val lock = Object() // guards everything below; the engines' threads wait on it for work
    private var generation = 0 // the newest request's number
    private var asked: String? = null // the newest request: a prediction of it keeps running
    private var mainJob: Job? = null
    private var queue = ArrayDeque<Job>() // predictions to make, most likely first
    private val predicting = mutableSetOf<String>()
    private val remembered = object : LinkedHashMap<String, List<Line>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Line>>) = size > REMEMBERED
    }
    private var started = false

    private val _known = MutableStateFlow<Map<String, List<Line>>>(emptyMap())
    /** Every remembered analysis, by analysisKey. */
    val known: StateFlow<Map<String, List<Line>>> = _known
    private val _failures = MutableStateFlow<Map<String, String>>(emptyMap())
    val failures: StateFlow<Map<String, String>> = _failures

    /** The position on screen: its analysis arrives in `known`, first from memory if it was predicted. */
    fun want(fen: String, seconds: Int) {
        val job: Job
        val found: List<Line>?
        synchronized(lock) {
            startThreads()
            generation += 1
            job = Job(fen, seconds, generation)
            asked = job.key
            queue.clear() // predictions from the last position: most are off the path now
            _failures.update { it - job.key }
            found = remembered[job.key]
            // A prediction of it under way is cheaper to finish than to start over: its engine picks up from there.
            mainJob = job.takeIf { found == null && job.key !in predicting }
            lock.notifyAll()
        }
        main.stop()
        predictors.filter { it.key != job.key }.forEach { it.stop() }
        if (found != null) predict(job, found)
    }

    private fun startThreads() {
        if (started) return
        started = true
        thread(isDaemon = true, name = "stockfish-main") { lowerPriority(); serveMain() }
        predictors.forEachIndexed { i, engine ->
            thread(isDaemon = true, name = "stockfish-predictor-$i") { lowerPriority(); serve(engine) }
        }
    }

    private fun serveMain() {
        while (true) {
            val job = synchronized(lock) {
                while (mainJob == null) lock.wait()
                mainJob!!.also { mainJob = null }
            }
            // An engine line that cannot be read fails this position, not the app.
            val found = runCatching { main.search(job) { job.generation == generation }?.let { describe(job.fen, it) } }
            found.onSuccess { lines -> lines?.let { finished(job, it) } }
            found.onFailure { error -> if (job.generation == generation) _failures.update { it + (job.key to (error.message ?: "Stockfish failed")) } }
        }
    }

    private fun serve(engine: Engine) {
        while (true) {
            val job = synchronized(lock) {
                var next: Job? = null
                while (next == null) {
                    while (queue.isEmpty()) lock.wait()
                    next = queue.removeFirst().takeIf { it.key !in remembered && it.key !in predicting }
                }
                predicting += next.key
                engine.key = next.key
                next
            }
            val lines = runCatching {
                engine.search(job) { job.generation == generation || job.key == asked }?.let { describe(job.fen, it) }
            }.getOrNull()
            synchronized(lock) {
                predicting -= job.key
                engine.key = null
                // The position asked for, if this prediction could not finish after all: the main engine takes over.
                if (lines == null && job.key == asked && job.key !in remembered) mainJob = Job(job.fen, job.seconds, generation)
                lock.notifyAll()
            }
            lines?.let { finished(job, it) }
        }
    }

    private fun finished(job: Job, lines: List<Line>) {
        val isAsked = synchronized(lock) {
            remembered[job.key] = lines
            _known.value = HashMap(remembered)
            job.key == asked
        }
        if (isAsked) predict(Job(job.fen, job.seconds, synchronized(lock) { generation }), lines)
    }

    /** Queue the positions the user is likely to go to next: each best line's move and the reply to it, then every
     *  other move. */
    private fun predict(from: Job, lines: List<Line>) {
        val ahead = mutableListOf<String>()
        val board = Board().apply { loadFromFen(from.fen) }
        for (line in lines) {
            val child = Board().apply { loadFromFen(from.fen) }
            for (uci in line.moves.take(2)) {
                child.legalMoves().find { it.toString() == uci }?.let { child.doMove(it) } ?: break
                ahead += child.fen
            }
        }
        for (move in board.legalMoves()) {
            val child = Board().apply { loadFromFen(from.fen) }
            child.doMove(move)
            ahead += child.fen
        }
        val open = ahead.distinct().filter { fen -> Board().apply { loadFromFen(fen) }.let { !it.isMated && !it.isStaleMate } }
        synchronized(lock) {
            if (from.generation != generation) return
            queue = ArrayDeque(open.map { Job(it, from.seconds, generation) }.filter { it.key !in remembered && it.key !in predicting })
            lock.notifyAll()
        }
    }
}

/** Engine lines as moves in SAN, with the score from white's view. */
fun describe(fen: String, found: List<EngineLine>): List<Line> {
    val whiteToMove = fen.split(' ')[1] == "w"
    val fullMove = fen.split(' ')[5].toInt()
    return found.filter { it.moves.isNotEmpty() }.map { line ->
        val moves = line.moves.take(12)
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
