package com.lhacenmed.chessreview.data

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.GameMemory
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.engine.Analyst
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The board on screen. history: the read position (or the start position) and the moves played from it;
 *  empty if the capture is not a legal position. index: the position shown. */
data class BoardState(
    val capture: Capture?, // null: nothing captured yet, the start position
    val resolved: Resolved?,
    val history: List<Explored>,
    val index: Int,
) {
    val current: Explored? get() = history.getOrNull(index)
}

/** The board and everything that changes it: a new capture, a correction, a move, a step through the moves. Each
 *  change asks the engine for the position shown; it has usually predicted it already. */
class Session(private val store: Store, private val analyst: Analyst, private val scope: CoroutineScope) {
    private val inOrder = Dispatchers.Default.limitedParallelism(1) // the newest request reaches the engine last
    private var earlier: GameMemory? = store.saved?.earlier // the memory of the capture before the current one
    private val _state = MutableStateFlow(fromCapture(store.saved?.capture))
    val state: StateFlow<BoardState> = _state

    init {
        scope.launch { store.settings.map { it.seconds }.distinctUntilChanged().collect { analyse() } }
    }

    /** A new reading from the floating button: it replaces the board, its coordinates set the colour at the bottom. */
    fun captured(capture: Capture) {
        earlier = _state.value.resolved?.position?.memory ?: earlier
        capture.labelsFlipped?.let { flipped -> store.changeSettings { it.copy(bottom = if (flipped) 'b' else 'w') } }
        show(capture)
    }

    fun setBottom(color: Char) {
        store.changeSettings { it.copy(bottom = color) }
        val capture = _state.value.capture ?: return // nothing read: only this board turns around
        earlier = null // learned from readings the other way up, so wrong
        show(capture.copy(castling = null, enPassant = null))
    }

    fun setSide(color: Char) = _state.value.capture?.let { show(it.copy(side = color, castling = null, enPassant = null)) }

    fun setCastling(rights: String) = _state.value.capture?.let { show(it.copy(castling = rights)) }

    fun setEnPassant(square: String) = _state.value.capture?.let { show(it.copy(enPassant = square)) }

    fun play(uci: String) {
        val board = _state.value
        val from = board.current ?: return
        if (uci !in from.legalMoves) return
        _state.value = board.copy(history = board.history.take(board.index + 1) + play(from, uci), index = board.index + 1)
        analyse()
    }

    fun goTo(index: Int) {
        val board = _state.value
        if (index !in board.history.indices || index == board.index) return
        _state.value = board.copy(index = index)
        analyse()
    }

    private fun show(capture: Capture) {
        store.save(Saved(capture, earlier))
        _state.value = fromCapture(capture)
        analyse()
    }

    private fun fromCapture(capture: Capture?): BoardState {
        if (capture == null) return BoardState(null, null, listOf(explore(START_FEN)), 0)
        val resolved = resolve(capture, store.settings.value.bottom, earlier)
        val start = resolved.position?.let { explore(it.fen, marked = it.marked) }
        return BoardState(capture, resolved, listOfNotNull(start), 0)
    }

    private fun analyse() {
        val position = _state.value.current?.takeIf { it.gameOver == null } ?: return
        val seconds = store.settings.value.seconds
        scope.launch(inOrder) { analyst.want(position.fen, seconds) } // works out predictions: kept off the main thread
    }
}
