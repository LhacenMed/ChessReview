package com.lhacenmed.chessreview.play

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.engine.EngineLine
import com.lhacenmed.chessreview.engine.EngineNetwork
import com.lhacenmed.chessreview.engine.Line
import com.lhacenmed.chessreview.engine.Stockfish
import com.lhacenmed.chessreview.engine.describe
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.positionEval
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The engine's levels, 1 to 25, by their rating. */
val LEVELS = listOf(250, 400, 550, 700, 850, 1000, 1100, 1200, 1300, 1400, 1500, 1600, 1700, 1800, 1900, 2000, 2100, 2200, 2300, 2400, 2500, 2600, 2750, 2900, 3200)

/** What a rating is called. */
fun levelName(rating: Int) = when {
    rating < 1000 -> "Beginner"
    rating < 1600 -> "Intermediate"
    rating < 2000 -> "Advanced"
    rating < 2400 -> "Expert"
    rating < 2600 -> "Master"
    rating < 2900 -> "Grandmaster"
    rating < 3200 -> "Super Grandmaster"
    else -> "Maximum"
}

/** Minutes each, and seconds added after every move. */
data class TimeControl(val minutes: Int, val increment: Int) {
    val text get() = if (increment == 0) "$minutes min" else "$minutes + $increment"
    val id get() = "$minutes+$increment"
    companion object {
        /** From its id, "15+10"; null for none. */
        fun of(id: String) = id.split('+').takeIf { it.size == 2 }?.let { (m, i) -> m.toIntOrNull()?.let { minutes -> TimeControl(minutes, i.toIntOrNull() ?: 0) } }
    }
}

/** chess.com's, by kind, as its bots offer them. */
val TIME_CONTROLS = listOf(
    "Bullet" to listOf(TimeControl(1, 0), TimeControl(1, 1), TimeControl(2, 1)),
    "Blitz" to listOf(TimeControl(3, 2), TimeControl(5, 0), TimeControl(5, 5)),
    "Rapid" to listOf(TimeControl(10, 0), TimeControl(15, 10), TimeControl(30, 0), TimeControl(10, 5), TimeControl(20, 0), TimeControl(60, 0)),
)

/** As a clock shows it: 14:55, and tenths in the last 20 seconds. */
fun clockText(ms: Long): String {
    val left = ms.coerceAtLeast(0)
    return if (left < 20_000) String.format(Locale.US, "0:%04.1f", left / 1000.0) else "%d:%02d".format(left / 60_000, left / 1000 % 60)
}

/** Who plays. bot: the side the engine has, 'w' or 'b', or null for two people on this phone; level: its level, 1 to 25;
 *  rotates: between two people the board turns to the side to move, else the pieces do, for the one across the table. */
data class Setup(val white: String, val black: String, val bot: Char? = null, val level: Int = 1, val rotates: Boolean = false, val time: TimeControl? = null)

/** What the engine makes of a position, for the help a player may have: its evaluation, its best line, and the threat there,
 *  what the side not to move would play if it were their turn. */
data class Help(val eval: PositionEval, val line: Line?, val threat: String?)

/**
 * A game being played. at: the position shown, which may be an earlier one; resigned / flagged: the side that gave up, or
 * whose time ran out. clocks: each side's time left, in ms, after each position; since: when the side to move's clock
 * started, null while it stands. help: by position, once the engine has looked.
 */
data class MatchState(
    val setup: Setup, val line: List<Explored>, val at: Int, val resigned: Char? = null, val flagged: Char? = null,
    val clocks: List<Pair<Long, Long>> = emptyList(), val since: Long? = null, val help: Map<String, Help> = emptyMap(),
) {
    val last get() = line.last()
    val over get() = resigned != null || flagged != null || last.gameOver != null
    val lost get() = resigned ?: flagged
    /** 'w', 'b', or null for a draw; only once it is over. */
    val winner get() = lost?.let { if (it == 'w') 'b' else 'w' } ?: last.gameOver?.result?.let { if (it == "1-0") 'w' else if (it == "0-1") 'b' else null }
    val toMove get() = if (last.whiteToMove) 'w' else 'b'
    /** The side to move is a person, on the latest position, and it is not over. */
    val yourMove get() = !over && at == line.lastIndex && setup.bot != toMove

    /** The time a side has left at `now`, or null without a clock. */
    fun left(white: Boolean, now: Long): Long? {
        val (w, b) = clocks.lastOrNull() ?: return null
        val running = if (since != null && last.whiteToMove == white) now - since else 0
        return (if (white) w else b) - running
    }
}

/**
 * The game against a friend or the engine. It lives with the app. moved: told of each move played, the position before and
 * after, for its sound. The engine is a Stockfish of its own, so analysis goes on beside it. clock: milliseconds that only go
 * forward.
 */
class Match(private val executable: String, private val network: EngineNetwork, private val scope: CoroutineScope,
            val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    var moved: (Explored, Explored) -> Unit = { _, _ -> }
    private val _state = MutableStateFlow<MatchState?>(null)
    val state: StateFlow<MatchState?> = _state
    private var thinking: Job? = null
    private var ticking: Job? = null
    private var helping: Job? = null
    private val engineLock = Mutex()
    private var engine: Stockfish? = null
    private var helped = false // the player wants the engine's help: see help()
    private var shown = true

    fun start(setup: Setup) {
        thinking?.cancel()
        val time = setup.time?.let { it.minutes * 60_000L }
        _state.value = MatchState(setup, listOf(explore(START_FEN)), 0, clocks = listOfNotNull(time?.let { it to it }), since = clock().takeIf { time != null && shown })
        changed()
    }

    /** A person's move, if it is theirs to play. */
    fun play(uci: String) {
        val now = _state.value ?: return
        if (!now.yourMove || uci !in now.last.legalMoves) return
        add(now, uci)
    }

    fun goTo(at: Int) = _state.update { it?.copy(at = at.coerceIn(0, it.line.lastIndex)) }

    /** Takes back the last move; against the engine, back to the person's own move. The clocks go back with it. */
    fun undo() {
        val now = _state.value ?: return
        thinking?.cancel()
        var line = now.line
        do line = line.dropLast(1)
        while (line.size > 1 && now.setup.bot == (if (line.last().whiteToMove) 'w' else 'b'))
        if (line.isEmpty() || now.setup.bot == (if (line.last().whiteToMove) 'w' else 'b')) line = now.line.take(1) // the engine opened
        _state.value = now.copy(line = line, at = line.lastIndex, resigned = null, flagged = null, clocks = now.clocks.take(line.size),
            since = clock().takeIf { now.clocks.isNotEmpty() && shown })
        changed()
    }

    fun resign() = _state.update { now ->
        if (now == null || now.over) now
        else stopped(now).copy(resigned = now.setup.bot?.let { if (it == 'w') 'b' else 'w' } ?: now.toMove, at = now.line.lastIndex)
    }

    /** Between two people: whether the board turns to the side to move, or the pieces do. */
    fun setRotates(on: Boolean) = _state.update { it?.copy(setup = it.setup.copy(rotates = on)) }

    /** The engine's level, from the next move on. */
    fun setLevel(level: Int) = _state.update { it?.copy(setup = it.setup.copy(level = level)) }

    /** Whether the player wants the engine's help: an evaluation, arrows, feedback, hints. */
    fun setHelped(on: Boolean) {
        helped = on
        help()
    }

    /** The clocks stand while the game is not on screen. */
    fun setVisible(visible: Boolean) {
        shown = visible
        _state.update { now ->
            when {
                now == null || now.over || now.clocks.isEmpty() -> now
                visible -> now.copy(since = now.since ?: clock())
                else -> stopped(now)
            }
        }
        changed()
    }

    /** The game is left for good. */
    fun end() {
        thinking?.cancel()
        ticking?.cancel()
        helping?.cancel()
        _state.value = null
    }

    /** The clock of the side to move stopped, with the time it used. */
    private fun stopped(now: MatchState): MatchState {
        val since = now.since ?: return now
        val (w, b) = now.clocks.last()
        val used = clock() - since
        return now.copy(clocks = now.clocks.dropLast(1) + (if (now.last.whiteToMove) (w - used) to b else w to (b - used)), since = null)
    }

    private fun add(now: MatchState, uci: String) {
        val next = play(now.last, uci)
        val time = clock()
        val clocks = now.since?.let { since ->
            val (w, b) = now.clocks.last()
            val gained = (now.setup.time?.increment ?: 0) * 1000L - (time - since)
            now.clocks + (if (now.last.whiteToMove) (w + gained) to b else w to (b + gained))
        } ?: now.clocks.lastOrNull()?.let { now.clocks + it } ?: now.clocks
        val after = now.copy(line = now.line + next, at = now.line.size, clocks = clocks, since = now.since?.let { time })
        _state.value = if (after.over) stopped(after) else after
        moved(now.last, next)
        changed()
    }

    private fun changed() {
        answer()
        tick()
        help()
    }

    /** Waits for the time of the side to move to run out. */
    private fun tick() {
        ticking?.cancel()
        val now = _state.value ?: return
        if (now.over || now.since == null) return
        val white = now.last.whiteToMove
        ticking = scope.launch {
            delay(now.left(white, clock())!!.coerceAtLeast(0))
            _state.update { still -> if (still === now) stopped(now).copy(flagged = now.toMove, at = now.line.lastIndex) else still }
            // shortcut: a fall of the flag always loses; chess.com draws it where the other side cannot mate, which is rare
        }
    }

    /** The engine's move, if it is its turn. */
    private fun answer() {
        val now = _state.value ?: return
        if (now.over || now.setup.bot != now.toMove) return
        thinking?.cancel()
        thinking = scope.launch {
            val began = clock()
            val uci = try { reply(now.last, LEVELS[now.setup.level - 1]) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
                ?: now.last.legalMoves.random() // the engine failed: the game goes on all the same
            delay(maxOf(0L, THINK_MS - (clock() - began))) // not at once, as a person would not
            val still = _state.value
            if (still?.line == now.line && !still.over) add(still, uci)
        }
    }

    /** Has the engine look at the positions of the game it has not seen yet, the newest first, for the player's help. */
    private fun help() {
        val now = _state.value ?: return
        if (!helped || now.setup.bot == null || helping?.isActive == true) return
        val position = now.line.lastOrNull { it.fen !in now.help && it.gameOver == null } ?: return
        helping = scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { look(position) }
                _state.update { it?.copy(help = it.help + (position.fen to found)) }
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { return@launch }
            help()
        }
    }

    private suspend fun look(position: Explored): Help {
        network.ready()
        return engineLock.withLock {
            withEngine { stockfish ->
                stockfish.set("UCI_LimitStrength", false)
                var lines = emptyList<EngineLine>()
                stockfish.analyse(position.setup, 2, "depth $HELP_DEPTH", 1, { true }) { lines = it }
                // The same position with the other side to move, as if this one passed, unless that would leave it in check.
                val fields = position.fen.split(' ').toMutableList()
                var threat: String? = null
                if (!position.check) {
                    fields[1] = if (fields[1] == "w") "b" else "w"
                    fields[3] = "-"
                    stockfish.analyse("fen ${fields.joinToString(" ")}", 1, "depth $THREAT_DEPTH", 1, { true }) { threat = it.firstOrNull()?.moves?.firstOrNull() }
                }
                Help(positionEval(position.fen, lines), describe(position.fen, lines).firstOrNull(), threat)
            }
        }
    }

    private suspend fun reply(position: Explored, rating: Int): String? = withContext(Dispatchers.IO) {
        network.ready()
        engineLock.withLock {
            withEngine { stockfish ->
                var best: String? = null
                when {
                    rating >= LEVELS.last() -> {
                        stockfish.set("UCI_LimitStrength", false)
                        stockfish.analyse(position.setup, 1, "movetime 1500", 1, { true }, { best = it }) {}
                    }
                    rating >= LEAST_ELO -> { // Stockfish's own weakening, as strong as it says
                        stockfish.set("UCI_LimitStrength", true)
                        stockfish.set("UCI_Elo", rating)
                        stockfish.analyse(position.setup, 1, "movetime 600", 1, { true }, { best = it }) {}
                    }
                    else -> { // below what Stockfish can be: a shallow look, and now and then not the best of what it saw
                        stockfish.set("UCI_LimitStrength", false)
                        var lines = emptyList<EngineLine>()
                        stockfish.analyse(position.setup, 4, "depth ${1 + rating / 400}", 1, { true }) { lines = it }
                        best = weaker(lines.map { it.moves.first() }, rating, Random)
                    }
                }
                best
            }
        }
    }

    private fun <T> withEngine(use: (Stockfish) -> T): T {
        val stockfish = engine ?: Stockfish(executable, network.file.path, 1, HASH_MB).also { engine = it }
        return try { use(stockfish) } catch (error: Exception) {
            engine?.close()
            engine = null // crashed: the next search starts a fresh one
            throw error
        }
    }

    private companion object {
        const val THINK_MS = 450L
        const val HASH_MB = 16
        const val LEAST_ELO = 1320 // the weakest Stockfish plays by itself
        const val HELP_DEPTH = 14
        const val THREAT_DEPTH = 10
    }
}

/** Of the moves best first, the best, or by chance one of the others: the more often the lower the rating. */
internal fun weaker(moves: List<String>, rating: Int, random: Random): String? {
    if (moves.size < 2) return moves.firstOrNull()
    val wild = (1320 - rating).coerceAtLeast(0) / 1320f * 0.8f // shortcut: a fixed curve, not tuned against real games
    return if (random.nextFloat() < wild) moves[1 + random.nextInt(moves.size - 1)] else moves.first()
}
