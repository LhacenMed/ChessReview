package com.lhacenmed.chessreview.analysis

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.GameMemory
import com.lhacenmed.chessreview.chess.Link
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.Tree
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.link
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.chess.placement
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.chess.screenIndexOf
import com.lhacenmed.chessreview.engine.Analyst
import com.lhacenmed.chessreview.engine.EngineNetwork
import com.lhacenmed.chessreview.engine.NetworkState
import com.lhacenmed.chessreview.engine.threadsFor
import com.lhacenmed.chessreview.review.Advice
import com.lhacenmed.chessreview.review.Openings
import com.lhacenmed.chessreview.review.Played
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.advise
import com.lhacenmed.chessreview.review.classify
import com.lhacenmed.chessreview.review.over
import com.lhacenmed.chessreview.settings.Saved
import com.lhacenmed.chessreview.settings.Store
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The board on screen. tree: the game, as opened or as read so far through the latest capture, with the moves tried;
 *  null if the capture is not a legal position. at: the position shown. captureAt: the capture's. */
data class BoardState(
    val capture: Capture?, // null: nothing captured, a game or the start position
    val resolved: Resolved?,
    val tree: Tree?,
    val at: Int,
    val captureAt: Int = at,
    val sideAssumed: Boolean = false, // neither a highlighted move nor the moves since the last capture told the side
    val kept: Int = 0, // how many positions at the start of history are the game from before the capture
    val title: String? = null, // what the game is called, if it is one
    val url: String? = null, // the chess platform game it is of
    val savedAs: Long? = null, // see Analyses
    val continues: Boolean = false, // the capture goes on with the game read before it
    val practice: Char? = null, // the colour the user plays against the engine, if they do
) {
    val current: Explored? get() = tree?.get(at)
}

/** A move's verdict on the analysis board, with the evaluation after it. */
class Verdict(val played: Played) {
    val verdict = classify(played)
    val eval = played.after.eval
    val advice: Advice by lazy { advise(played, verdict, if (played.book) Openings.nameOf(played.next.fen) else null) }
}

/** The board and everything that changes it: a new capture, a correction, a move, a step through the moves. Each
 *  change asks the engine for the position shown.
 *
 *  A capture that can follow the game read before it continues it: the moves between are found and added, so the
 *  game can be stepped back through. One that cannot is another game, and starts afresh. */
class Session(private val store: Store, private val analyst: Analyst, private val network: EngineNetwork, private val scope: CoroutineScope) {
    // These three change only on `linking`, one capture at a time, in the order they came.
    private val linking = Dispatchers.Default.limitedParallelism(1)
    private var earlier: GameMemory? = store.saved?.earlier // the memory of the capture before the current one
    private var gameBefore: List<Explored> = store.saved?.let { it.game.take(it.before) }.orEmpty() // before the capture
    private var game: List<Explored> = store.saved?.game.orEmpty() // through the capture, or gameBefore if it is not legal
    private var scan: Long? = store.saved?.scan // what the game read from the screen is kept as, see Analyses
    private val _state = MutableStateFlow(restored(store.saved))
    val state: StateFlow<BoardState> = _state

    /** Told of every move the engine makes when practising against it: from where, and to where. */
    var replied: (Explored, Explored) -> Unit = { _, _ -> }
    private var reply: Job? = null

    @Volatile private var visible = false // the engine only thinks while the analysis board is on screen

    private val found = ConcurrentHashMap<String, PositionEval>() // by FEN: the deepest view of each position seen
    private val judging = Dispatchers.Default.limitedParallelism(1)
    private val judged = HashMap<Triple<String, String, Boolean>, Pair<List<PositionEval?>, Verdict>>() // by the positions around the move, and whether it is book
    private val _verdicts = MutableStateFlow<Map<Int, Verdict>>(emptyMap())
    /** The verdict on every move whose position and the one before it have been looked at, by its place in the tree. */
    val verdicts: StateFlow<Map<Int, Verdict>> = _verdicts

    init {
        scope.launch {
            store.settings.map { Triple(it.seconds, it.power, it.engineOn) }.distinctUntilChanged().collect { analyse() }
        }
        scope.launch { network.ready(); analyse() }
        analyst.evaluated = { fen, eval -> if (eval.depth >= (found[fen]?.depth ?: 0)) { found[fen] = eval; judge() } }
    }

    /** The app came on screen, or left it: thinking about a board nobody sees only heats the phone. */
    fun setVisible(onScreen: Boolean) {
        visible = onScreen
        analyse()
    }

    /** A new reading from the floating button: it replaces the board, its coordinates set the colour at the bottom. */
    fun captured(capture: Capture) {
        capture.labelsFlipped?.let { flipped -> store.changeSettings { it.copy(bottom = if (flipped) 'b' else 'w') } }
        show(capture, scanned = true) {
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

    /** A position set up by hand, `board` by square (a1 = 0), replacing the board, seen from the side it was set up from; or why
     *  it is not legal. */
    fun setUp(board: List<Char?>, side: Char, flipped: Boolean = store.settings.value.bottom == 'b'): String? {
        val bottom = if (flipped) 'b' else 'w'
        val symbols = MutableList<Char?>(64) { null }
        board.forEachIndexed { square, piece -> symbols[screenIndexOf(square, flipped)] = piece }
        val capture = Capture(symbols, List(64) { false }, labelsFlipped = null, side = side, custom = true)
        resolve(capture, bottom, null).error?.let { return it }
        store.changeSettings { it.copy(bottom = bottom) }
        show(capture) { earlier = null; gameBefore = emptyList() } // a game of its own
        return null
    }

    fun setSide(color: Char) = _state.value.capture?.let { show(it.copy(side = color, castling = null, enPassant = null)) }

    fun setCastling(rights: String) = _state.value.capture?.let { show(it.copy(castling = rights)) }

    fun setEnPassant(square: String) = _state.value.capture?.let { show(it.copy(enPassant = square)) }

    /** Plays a move in the position shown; gives the one after it, or null if it is not legal. */
    fun play(uci: String): Explored? {
        val board = _state.value
        val from = board.current ?: return null
        if (uci !in from.legalMoves) return null
        val next = play(from, uci)
        val (tree, at) = board.tree!!.add(board.at, next)
        _state.value = board.copy(tree = tree, at = at)
        analyse()
        if (board.practice != null && (board.practice == 'w') == from.whiteToMove) answer(next)
        return next
    }

    /** Has the engine play its move in `position`, once it has thought about it. */
    private fun answer(position: Explored) {
        if (position.gameOver != null) return
        fun waiting() = _state.value.let { it.current == position && it.practice != null }
        reply = scope.launch {
            delay(REPLY_MS) // not before the user's own move has landed
            val found = analyst.analysis.first { it?.fen == position.fen && it.lines.isNotEmpty() && (it.depth >= REPLY_DEPTH || !it.thinking) }!!
            withContext(Dispatchers.Main) { if (waiting()) play(found.lines[0].move)?.let { replied(position, it) } }
        }
    }

    /** Starts a game against the engine from the position shown, the user playing the side to move; or ends it. */
    fun practise(on: Boolean) {
        val board = _state.value
        _state.value = board.copy(practice = if (on) board.current?.let { if (it.whiteToMove) 'w' else 'b' } else null)
        analyse()
    }

    fun goTo(at: Int) {
        val board = _state.value
        if (board.tree == null || at !in board.tree.nodes.indices || at == board.at) return
        _state.value = board.copy(at = at)
        analyse()
    }

    /** Puts `capture` on the board, after `prepare`; in order, off the main thread, as finding the moves since the
     *  last capture can take a moment. */
    private fun show(capture: Capture, scanned: Boolean = false, prepare: () -> Unit = {}) {
        scope.launch(linking) {
            prepare()
            // Should the game before not lead to it after all, it starts a game of its own rather than fail.
            val board = runCatching { linked(capture) }.getOrElse { gameBefore = emptyList(); linked(capture) }
            // Another game than the one before is kept beside it; what goes on with it, or sets it right, in its place.
            scan = if (capture.custom) null else scan?.takeUnless { scanned && !board.continues } ?: System.currentTimeMillis()
            game = board.tree?.nodes?.map { it.position } ?: gameBefore
            // Not legal: the game before is kept whole, for the next capture to continue.
            store.save(Saved(capture, earlier, game, if (board.tree == null) game.size else board.kept, scan))
            _state.value = board.copy(savedAs = scan)
            analyse()
        }
    }

    /** The board after a restart, as it was: the game is kept, so nothing is looked for again. */
    private fun restored(saved: Saved?): BoardState {
        val capture = saved?.capture ?: return BoardState(null, null, Tree.of(listOf(explore(START_FEN))), 0)
        val resolved = resolve(capture, store.settings.value.bottom, earlier)
        if (resolved.position == null) return BoardState(capture, resolved, null, 0)
        if (saved.game.isEmpty()) return linked(capture) // saved before games were kept: nothing to look for
        return BoardState(capture, resolved, Tree.of(saved.game), saved.game.lastIndex, sideAssumed = resolved.sideAssumed,
            kept = saved.before, savedAs = saved.scan)
    }

    /** `capture` as a position, and the game it continues, if it continues gameBefore. */
    private fun linked(capture: Capture): BoardState {
        val resolved = resolve(capture, store.settings.value.bottom, earlier)
        val position = resolved.position ?: return BoardState(capture, resolved, null, 0)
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
        return BoardState(capture, resolved, Tree.of(line), line.lastIndex, sideAssumed = sideAssumed, kept = kept, continues = link != Link.NewGame)
    }

    private fun List<Explored>.playing(moves: List<String>) = moves.fold(this) { line, uci -> line + play(line.last(), uci) }

    /** `fen` numbered as following `previous` by at least a move: the moves between are not known. */
    private fun renumbered(fen: String, previous: String): String {
        val fields = fen.split(' ')
        val number = previous.split(' ')[5].toInt() + 1
        return (fields.take(4) + listOf("0", "$number")).joinToString(" ")
    }

    private fun analyse() {
        reply?.cancel()
        judge()
        val settings = store.settings.value
        val board = _state.value
        val position = board.current?.takeIf { it.gameOver == null }
        if (position == null || !(settings.engineOn || board.practice != null) || !visible || network.state.value != NetworkState.Ready) return analyst.stop()
        val before = board.tree!!.nodes[board.at].parent.takeIf { it >= 0 && position.move != null }?.let { board.tree[it] }
        analyst.want(position, settings.seconds, threadsFor(settings.power), before?.takeIf { evalAt(it) == null })
    }

    /** What is known of a position, once it is enough to judge a move by: a first look would change its mind. */
    private fun evalAt(position: Explored) = over(position) ?: found[position.fen]?.takeIf { it.depth >= SETTLED }

    /** Works out the verdicts on the moves shown again, those whose evaluations changed. */
    private fun judge() {
        scope.launch(judging) {
            val tree = _state.value.tree
            val nodes = tree?.nodes.orEmpty()
            // Book up to the last book position of a line: another order of moves can lead back to one.
            val inBook = BooleanArray(nodes.size) { nodes[it].position.move != null && Openings.isBook(nodes[it].position.fen) }
            for (i in nodes.indices.reversed()) if (inBook[i] && nodes[i].parent > 0) inBook[nodes[i].parent] = true
            _verdicts.value = (1..nodes.lastIndex).mapNotNull { i ->
                val parent = nodes[i].parent
                val (position, next) = nodes[parent].position to nodes[i].position
                if (next.move == null) return@mapNotNull null // the moves before it are not known
                val before = evalAt(position) ?: return@mapNotNull null
                val after = evalAt(next) ?: return@mapNotNull null
                val earlier = nodes.getOrNull(nodes[parent].parent)?.position?.takeIf { position.move != null }?.let(::evalAt)
                val key = Triple(position.fen, next.fen, inBook[i])
                val evals = listOf(before, after, earlier)
                val verdict = judged[key]?.takeIf { (known, _) -> known.zip(evals).all { (a, b) -> a === b } }?.second
                    ?: Verdict(Played(position, next, before, after, earlier, inBook[i])).also { judged[key] = evals to it }
                i to verdict
            }.toMap()
        }
    }

    /** Puts a game on the board to explore from `at`. evals: what a review already found, by position. */
    fun open(tree: Tree, at: Int, flipped: Boolean = store.settings.value.bottom == 'b', evals: Map<String, PositionEval> = emptyMap(),
             title: String? = null, url: String? = null, savedAs: Long? = null) {
        found += evals
        store.changeSettings { it.copy(bottom = if (flipped) 'b' else 'w') }
        _state.value = BoardState(null, null, tree, at, title = title, url = url, savedAs = savedAs)
        analyse()
    }

    /** The board was saved under this number: saving it again replaces that. Null: that was deleted. */
    fun savedAs(id: Long?) = _state.update { it.copy(savedAs = id) }

    /** Back to the start position, with nothing played. */
    fun reset() = open(Tree.of(listOf(explore(START_FEN))), 0)

    private companion object {
        const val SETTLED = 10 // plies
        const val REPLY_DEPTH = 14
        const val REPLY_MS = 500L
    }
}
