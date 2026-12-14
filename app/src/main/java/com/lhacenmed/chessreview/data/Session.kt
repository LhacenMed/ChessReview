package com.lhacenmed.chessreview.data

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.GameMemory
import com.lhacenmed.chessreview.chess.Link
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.link
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.chess.placement
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.chess.screenIndexOf
import com.lhacenmed.chessreview.engine.Analyst
import com.lhacenmed.chessreview.engine.threadsFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The board on screen. history: the game as read so far, through the latest capture, then any moves tried from
 *  it; empty if the capture is not a legal position. index: the position shown. captureIndex: the capture's. */
data class BoardState(
    val capture: Capture?, // null: nothing captured yet, the start position
    val resolved: Resolved?,
    val history: List<Explored>,
    val index: Int,
    val captureIndex: Int = index,
    val sideAssumed: Boolean = false, // neither a highlighted move nor the moves since the last capture told the side
    val kept: Int = 0, // how many positions at the start of history are the game from before the capture
) {
    val current: Explored? get() = history.getOrNull(index)
}

/** The board and everything that changes it: a new capture, a correction, a move, a step through the moves. Each
 *  change asks the engine for the position shown.
 *
 *  A capture that can follow the game read before it continues it: the moves between are found and added, so the
 *  game can be stepped back through. One that cannot is another game, and starts afresh. */
class Session(private val store: Store, private val analyst: Analyst, private val scope: CoroutineScope) {
    // These three change only on `linking`, one capture at a time, in the order they came.
    private val linking = Dispatchers.Default.limitedParallelism(1)
    private var earlier: GameMemory? = store.saved?.earlier // the memory of the capture before the current one
    private var gameBefore: List<Explored> = store.saved?.let { it.game.take(it.before) }.orEmpty() // before the capture
    private var game: List<Explored> = store.saved?.game.orEmpty() // through the capture, or gameBefore if it is not legal
    private val _state = MutableStateFlow(restored(store.saved))
    val state: StateFlow<BoardState> = _state

    @Volatile private var visible = false // the engine only thinks while the app is on screen

    init {
        scope.launch {
            store.settings.map { Triple(it.seconds, it.power, it.engineOn) }.distinctUntilChanged().collect { analyse() }
        }
    }

    /** The app came on screen, or left it: thinking about a board nobody sees only heats the phone. */
    fun setVisible(onScreen: Boolean) {
        visible = onScreen
        analyse()
    }

    /** A new reading from the floating button: it replaces the board, its coordinates set the colour at the bottom. */
    fun captured(capture: Capture) {
        capture.labelsFlipped?.let { flipped -> store.changeSettings { it.copy(bottom = if (flipped) 'b' else 'w') } }
        show(capture) {
            earlier = _state.value.resolved?.position?.memory ?: earlier
            gameBefore = game // the last capture, and what led to it, is now the game this one may continue
        }
    }

    fun setBottom(color: Char) {
        if (color == store.settings.value.bottom) return
        store.changeSettings { it.copy(bottom = color) }
        val capture = _state.value.capture ?: return // nothing read: only this board turns around
        // Set up by hand: the same position seen from the other side, which is the screen turned half a circle.
        if (capture.custom) return show(capture.copy(symbols = capture.symbols.reversed()))
        show(capture.copy(castling = null, enPassant = null)) { earlier = null } // learned the other way up, so wrong
    }

    /** Where setting up by hand starts, as a FEN's first two fields: the position shown, else what was read. */
    fun setupStart(): String {
        val board = _state.value
        board.current?.let { return it.fen }
        val symbols = board.capture?.symbols ?: return START_FEN
        val flipped = store.settings.value.bottom == 'b'
        return placement(Array(64) { symbols[screenIndexOf(it, flipped)] }) + " ${board.resolved?.side ?: 'w'}"
    }

    /** A position set up by hand, `board` by square (a1 = 0), replacing the board; or why it is not legal. */
    fun setUp(board: List<Char?>, side: Char): String? {
        val flipped = store.settings.value.bottom == 'b'
        val symbols = MutableList<Char?>(64) { null }
        board.forEachIndexed { square, piece -> symbols[screenIndexOf(square, flipped)] = piece }
        val capture = Capture(symbols, List(64) { false }, labelsFlipped = null, side = side, custom = true)
        resolve(capture, store.settings.value.bottom, null).error?.let { return it }
        show(capture) { earlier = null; gameBefore = emptyList() } // a game of its own
        return null
    }

    fun setSide(color: Char) = _state.value.capture?.let { show(it.copy(side = color, castling = null, enPassant = null)) }

    fun setCastling(rights: String) = _state.value.capture?.let { show(it.copy(castling = rights)) }

    fun setEnPassant(square: String) = _state.value.capture?.let { show(it.copy(enPassant = square)) }

    fun play(uci: String) {
        val board = _state.value
        val from = board.current ?: return
        if (uci !in from.legalMoves) return
        _state.value = board.copy(history = board.history.take(board.index + 1) + play(from, uci), index = board.index + 1,
            captureIndex = board.captureIndex.takeIf { it <= board.index } ?: -1) // tried from before it: it is gone
        analyse()
    }

    fun goTo(index: Int) {
        val board = _state.value
        if (index !in board.history.indices || index == board.index) return
        _state.value = board.copy(index = index)
        analyse()
    }

    /** Puts `capture` on the board, after `prepare`; in order, off the main thread, as finding the moves since the
     *  last capture can take a moment. */
    private fun show(capture: Capture, prepare: () -> Unit = {}) {
        scope.launch(linking) {
            prepare()
            // Should the game before not lead to it after all, it starts a game of its own rather than fail.
            val board = runCatching { linked(capture) }.getOrElse { gameBefore = emptyList(); linked(capture) }
            game = board.history.ifEmpty { gameBefore }
            // Not legal: the game before is kept whole, for the next capture to continue.
            store.save(Saved(capture, earlier, game, if (board.history.isEmpty()) game.size else board.kept))
            _state.value = board
            analyse()
        }
    }

    /** The board after a restart, as it was: the game is kept, so nothing is looked for again. */
    private fun restored(saved: Saved?): BoardState {
        val capture = saved?.capture ?: return BoardState(null, null, listOf(explore(START_FEN)), 0)
        val resolved = resolve(capture, store.settings.value.bottom, earlier)
        if (resolved.position == null) return BoardState(capture, resolved, emptyList(), 0)
        if (saved.game.isEmpty()) return linked(capture) // saved before games were kept: nothing to look for
        return BoardState(capture, resolved, saved.game, saved.game.lastIndex, sideAssumed = resolved.sideAssumed,
            kept = saved.before)
    }

    /** `capture` as a position, and the game it continues, if it continues gameBefore. */
    private fun linked(capture: Capture): BoardState {
        val resolved = resolve(capture, store.settings.value.bottom, earlier)
        val position = resolved.position ?: return BoardState(capture, resolved, emptyList(), 0)
        val read = explore(position.fen, marked = position.marked)
        val base = gameBefore.lastOrNull()
        val link = if (base == null) Link.NewGame else link(base.fen, parsePlacement(position.fen.substringBefore(' ')),
            resolved.side.takeUnless { resolved.sideAssumed }, position.marked)
        var line = when (link) {
            Link.NewGame -> listOf(read)
            is Link.Moves -> gameBefore.playing(link.moves)
            is Link.Gap -> {
                val certain = gameBefore.playing(link.before)
                val gapEnd = link.fen ?: renumbered(position.fen, certain.last().fen)
                (certain + explore(gapEnd, san = "…", marked = position.marked.takeIf { link.after.isEmpty() }.orEmpty()))
                    .playing(link.after)
            }
        }
        if (link != Link.NewGame && (capture.castling != null || capture.enPassant != null)) { // the user's corrections
            val fields = line.last().fen.split(' ').toMutableList()
            val corrected = position.fen.split(' ')
            fields[2] = corrected[2]
            fields[3] = corrected[3]
            line = line.dropLast(1) + line.last().let { explore(fields.joinToString(" "), it.move, it.san, it.marked) }
        }
        // Moves found since the last capture say whose turn it is, where the screen could not.
        val sideAssumed = resolved.sideAssumed && (link == Link.NewGame || (link is Link.Gap && link.fen == null))
        // The same position again is the last capture itself: what came before that one is the game before it.
        val kept = if (link == Link.NewGame) 0 else minOf(gameBefore.size, line.lastIndex)
        return BoardState(capture, resolved, line, line.lastIndex, sideAssumed = sideAssumed, kept = kept)
    }

    private fun List<Explored>.playing(moves: List<String>) = moves.fold(this) { line, uci -> line + play(line.last(), uci) }

    /** `fen` numbered as following `previous` by at least a move: the moves between are not known. */
    private fun renumbered(fen: String, previous: String): String {
        val fields = fen.split(' ')
        val number = previous.split(' ')[5].toInt() + 1
        return (fields.take(4) + listOf("0", "$number")).joinToString(" ")
    }

    private fun analyse() {
        val settings = store.settings.value
        val position = _state.value.current?.takeIf { it.gameOver == null }
        if (position == null || !settings.engineOn || !visible) return analyst.stop()
        analyst.want(position.fen, settings.seconds, threadsFor(settings.power))
    }
}
