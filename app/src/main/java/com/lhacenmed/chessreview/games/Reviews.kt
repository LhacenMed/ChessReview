package com.lhacenmed.chessreview.games

import android.util.Log
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.ParsedGame
import com.lhacenmed.chessreview.chess.parsePgn
import com.lhacenmed.chessreview.engine.EngineNetwork
import com.lhacenmed.chessreview.engine.Maia
import com.lhacenmed.chessreview.engine.NetworkState
import com.lhacenmed.chessreview.engine.threadsFor
import com.lhacenmed.chessreview.review.GameReport
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.Reviewer
import com.lhacenmed.chessreview.review.report
import com.lhacenmed.chessreview.settings.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The game opened from the list. parsed: null while it loads; progress: 0 to 1 while the engine goes over it;
 *  ratingChanges: White's and Black's, null where not known; glance: a quick look at a game that has no report yet;
 *  depth: the strength `report` was made with; stopped: the one the user did not want to wait for. */
data class OpenGame(
    val url: String, val game: Game? = null, val parsed: ParsedGame? = null, val pgn: String = "",
    val ratingChanges: Pair<Int?, Int?> = null to null, val report: GameReport? = null, val glance: GameReport? = null, val depth: Int? = null,
    val progress: Float? = null, val stopped: Int? = null, val error: String? = null,
)

/** One opened game and its review. It lives with the app, so turning the phone does not stop a review. */
class Reviews(
    private val library: Library, private val store: Store, private val reviewer: Reviewer, private val network: EngineNetwork, private val scope: CoroutineScope,
    private val maiaNetwork: EngineNetwork, // Maia-2's, loaded the first time a game is opened or reviewed
) {
    private var maia: Maia? = null
    private var humansOf: Pair<String, List<Map<String, Float>>>? = null // the last game's, by its address
    private val _open = MutableStateFlow<OpenGame?>(null)
    val open: StateFlow<OpenGame?> = _open
    private var work: Job? = null
    private var glancing: Job? = null
    private var running = 0 // the strength of the review being made
    private class Partial(val url: String, val depth: Int, val found: Array<PositionEval?>)
    private var partial: Partial? = null // what a stopped review had found, to go on from

    /** Opens a game, with its review if it has one. */
    fun open(url: String) {
        if (_open.value?.url == url && _open.value?.error == null) return
        work?.cancel()
        glancing?.cancel()
        _open.value = OpenGame(url)
        work = scope.launch {
            try {
                val (game, pgn) = library.game(url) ?: error("This game is no longer on the phone")
                val parsed = parsePgn(pgn)
                val made = library.review(url, store.settings.value.depth)?.takeIf { it.second.size == parsed.positions.size }
                _open.value = OpenGame(url, game, parsed, pgn, library.ratingChange(game, true, ask = false) to library.ratingChange(game, false, ask = false), made?.let { report(parsed.positions, it.second, game.result, ratings = game.ratings) }, depth = made?.first)
                // Then the verdicts that need Maia-2, which takes a moment more.
                if (made != null) humans(url, parsed.positions, game).takeIf { it.isNotEmpty() }?.let { humans ->
                    _open.update { if (it?.url == url && it.depth == made.first) it.copy(report = report(parsed.positions, made.second, game.result, humans, game.ratings)) else it }
                }
                // Not part of this work, which a review cancels: it may have to be asked for.
                scope.launch {
                    val changes = library.ratingChange(game, true) to library.ratingChange(game, false)
                    _open.update { if (it?.url == url) it.copy(ratingChanges = changes) else it }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _open.value = OpenGame(url, error = error.message ?: "This game cannot be read")
            }
        }
    }

    /** Takes a quick look at the opened game, for its result to say how it was played. A review there is says it better. */
    fun glance() {
        val open = _open.value ?: return
        val (game, parsed) = (open.game ?: return) to (open.parsed ?: return)
        if (open.report != null || open.glance != null || open.progress != null || glancing?.isActive == true) return
        fun change(to: (OpenGame) -> OpenGame) = _open.update { if (it?.url == open.url) to(it) else it }
        glancing = scope.launch {
            try {
                network.ready()
                val found = report(parsed.positions, reviewer.evaluate(parsed.positions, GLANCE, threadsFor(store.settings.value.power)), game.result, ratings = game.ratings)
                change { it.copy(glance = found) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                change { it.copy(error = "Stockfish failed: ${error.message}") }
            }
        }
    }

    /** Sees to it that the opened game has a review of the strength in the settings: the one it has, one made before, or a
     *  new one. again: even if the user stopped that. The review there is stays until the other is ready. */
    fun review(again: Boolean = false) {
        val open = _open.value ?: return
        val (game, parsed) = (open.game ?: return) to (open.parsed ?: return)
        val settings = store.settings.value
        val depth = settings.depth
        if (open.progress != null && running == depth) return
        if (!again && open.report != null && open.stopped == depth) return
        work?.cancel()
        glancing?.cancel()
        _open.value = open.copy(progress = null, error = null, stopped = null)
        if (open.depth == depth) return
        running = depth
        fun change(to: (OpenGame) -> OpenGame) = _open.update { if (it?.url == open.url) to(it) else it }
        work = scope.launch {
            try {
                val total = parsed.positions.size
                val evals = library.review(open.url, depth)?.takeIf { it.first == depth && it.second.size == total }?.second ?: run {
                    val found = partial?.takeIf { it.url == open.url && it.depth == depth }?.found ?: arrayOfNulls(total)
                    partial = Partial(open.url, depth, found)
                    ensureActive()
                    change { it.copy(progress = found.count { one -> one != null }.toFloat() / total) }
                    network.ready()
                    reviewer.evaluate(parsed.positions, depth, threadsFor(settings.power), found) { done ->
                        if (isActive) change { it.copy(progress = done.toFloat() / total) }
                    }.also { evals ->
                        val accuracy = report(parsed.positions, evals, game.result).let { it.white.accuracy to it.black.accuracy }
                        library.saveReview(open.url, depth, evals, accuracy)
                        partial = null
                    }
                }
                val report = report(parsed.positions, evals, game.result, humans(open.url, parsed.positions, game), game.ratings)
                ensureActive()
                change { it.copy(report = report, depth = depth, progress = null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                change { it.copy(progress = null, error = "Stockfish failed: ${error.message}") }
            }
        }
    }

    /** The engine's view of one position, for a move tried in place of the one played. */
    suspend fun evaluate(position: Explored): PositionEval {
        check(network.state.value == NetworkState.Ready) { "The engine is not here yet" }
        val settings = store.settings.value
        return reviewer.evaluate(listOf(position), minOf(settings.depth, TRIED_MOST), threadsFor(settings.power)).single()
    }

    /** Starts the engine, for the first move tried not to wait for it. */
    suspend fun warmUp() { if (network.state.value == NetworkState.Ready) reviewer.evaluate(emptyList(), 0, threadsFor(store.settings.value.power)) }

    /** What players of the game's ratings play in each of its positions, as Maia-2 has it; empty while its network is not
     *  here, which this starts loading. */
    private suspend fun humans(url: String, positions: List<Explored>, game: Game): List<Map<String, Float>> {
        humansOf?.takeIf { it.first == url }?.let { return it.second }
        if (maiaNetwork.state.value != NetworkState.Ready) { maiaNetwork.load(); return emptyList() }
        return withContext(Dispatchers.Default) {
            val began = System.nanoTime()
            runCatching { // a review goes on by the engine alone rather than fail with Maia-2
                val maia = maia ?: Maia(maiaNetwork.file).also { maia = it }
                maia.chances(positions.map { val white = it.whiteToMove
                    Maia.Asked(it, if (white) game.whiteRating else game.blackRating, if (white) game.blackRating else game.whiteRating) })
            }.onSuccess { Log.i("Maia", "${positions.size} positions in ${(System.nanoTime() - began) / 1_000_000} ms") }
                .getOrElse { if (it is CancellationException) throw it else emptyList<Map<String, Float>>().also { _ -> Log.w("Maia", "Maia-2 failed", it) } }
        }.also { if (it.isNotEmpty()) humansOf = url to it }
    }

    /** No review is on screen: the engine goes, after what it is doing. */
    fun release() = reviewer.release()

    /** Stops a review that is running, or lets go of one that failed. What it found so far is kept, for going on later. */
    fun stop() {
        val open = _open.value ?: return
        if (open.progress == null && open.error == null) return
        work?.cancel()
        _open.value = open.copy(progress = null, error = null, stopped = running)
    }

    private companion object {
        const val GLANCE = 10_000 // nodes a position: a whole game within a second or two
        const val TRIED_MOST = 1_000_000 // nodes for a move tried in a review: the user is waiting for it
    }
}
