package com.lhacenmed.chessreview.ui.analysis

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.analysis.Analyses
import com.lhacenmed.chessreview.analysis.BoardState
import com.lhacenmed.chessreview.analysis.SavedAnalysis
import com.lhacenmed.chessreview.analysis.Session
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.MoveRow
import com.lhacenmed.chessreview.chess.Tree
import com.lhacenmed.chessreview.chess.moveNumber
import com.lhacenmed.chessreview.chess.pgn
import com.lhacenmed.chessreview.chess.placement
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.chess.rows
import com.lhacenmed.chessreview.chess.screenIndexOf
import com.lhacenmed.chessreview.engine.Analysis
import com.lhacenmed.chessreview.engine.LINES
import com.lhacenmed.chessreview.engine.Line
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.review.Arrow
import com.lhacenmed.chessreview.review.ArrowKind
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.review.Openings
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.over
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.ui.board.ChessBoard
import com.lhacenmed.chessreview.ui.board.EvalBar
import com.lhacenmed.chessreview.ui.board.EvalColumn
import com.lhacenmed.chessreview.ui.board.Marks
import com.lhacenmed.chessreview.ui.board.MoveLabel
import com.lhacenmed.chessreview.ui.board.figured
import com.lhacenmed.chessreview.ui.board.moveTint
import com.lhacenmed.chessreview.ui.design.BarItem
import com.lhacenmed.chessreview.ui.design.BlackSide
import com.lhacenmed.chessreview.ui.design.Chip
import com.lhacenmed.chessreview.ui.design.ControlBar
import com.lhacenmed.chessreview.ui.design.GREEN
import com.lhacenmed.chessreview.ui.design.IconAction
import com.lhacenmed.chessreview.ui.design.Ink
import com.lhacenmed.chessreview.ui.design.Menu
import com.lhacenmed.chessreview.ui.design.RaisedButton
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.WhiteSide
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.game.share
import com.lhacenmed.chessreview.ui.settings.Change
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reading games from other apps' screens: how it stands, and what can be done about it. */
class CaptureControls(
    val capturing: Boolean, val canOverlay: Boolean, val learned: Boolean,
    val start: () -> Unit, val stop: () -> Unit, val allowOverlay: () -> Unit, val setUp: () -> Unit,
) {
    val label get() = if (capturing) "Stop Reading the Screen" else "Read From the Screen"
    fun toggle() = when { !canOverlay -> allowOverlay(); capturing -> stop(); else -> start() }
}

/** What the analysis board needs from the app around it. review: opens the review of a game by its url. */
class AnalysisActions(val change: Change, val openSettings: () -> Unit, val review: (String) -> Unit, val back: () -> Unit)

/** A board to try anything on: the engine's lines, every move tried with its verdict, and the openings from here. */
@Composable
fun AnalysisScreen(board: BoardState, settings: Settings, analysis: Analysis?, session: Session, sounds: Sounds, analyses: Analyses,
                   capture: CaptureControls, actions: AnalysisActions) {
    val verdicts by session.verdicts.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) { // thinking about a board nobody sees only heats the phone
        session.setVisible(true)
        onStopOrDispose { session.setVisible(false) }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val look = rememberBoardLook(settings)
    val tree = board.tree
    val shown = board.current
    val flipped = settings.bottom == 'b'
    val practising = board.practice != null
    val current = analysis?.takeIf { shown != null && it.fen == shown.fen }
    val lines = current?.lines?.takeIf { it.isNotEmpty() && shown?.gameOver == null && !practising } // no hints in a game
    // The bar keeps the last position's score until the new one's first line: it moves, never jumps to the middle.
    val eval: Eval? = shown?.let(::over)?.eval ?: analysis?.eval?.eval
    val judged = if (settings.liveVerdicts && !practising) verdicts else emptyMap()
    val verdict = judged[board.at]?.verdict
    val ready = engineReady()
    val judging = ready && verdict == null && settings.liveVerdicts && !practising && settings.engineOn && shown?.move != null && shown.gameOver == null && analysis?.error == null
    var menu by remember { mutableStateOf(false) }
    var correcting by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) } // a saved analysis
    var exploring by rememberSaveable { mutableStateOf(false) }

    // The game's own last move, from when it was opened: more can be tried after it.
    val gameEnd = rememberSaveable(board.url) { if (board.url == null) -1 else tree?.line()?.last() ?: -1 }
    fun playMove(uci: String) {
        val from = shown ?: return
        val ends = tree?.next(board.at) == gameEnd && tree[gameEnd].move == uci
        session.play(uci)?.let { if (ends) sounds.end(it) else sounds.move(from, it) }
    }
    fun goTo(to: Int) {
        if (tree != null && to != board.at) {
            val path = tree.path(to)
            sounds.step(path.map(tree::get), path.lastIndex, finished = to == gameEnd)
        }
        session.goTo(to)
    }
    val before = tree?.nodes?.get(board.at)?.parent?.takeIf { it >= 0 }
    val after = tree?.next(board.at)
    val title = when {
        practising -> "Practice: you play ${if (board.practice == 'w') "White" else "Black"}"
        board.title != null -> board.title
        board.capture?.custom == true -> "Your position"
        board.capture != null -> "Position from the screen"
        else -> "New analysis"
    }
    fun pgn(): String {
        val players = board.title?.substringBeforeLast(' ')?.split(" – ")
        return tree?.pgn(mapOf("White" to (players?.getOrNull(0) ?: "?"), "Black" to (players?.getOrNull(1) ?: "?"),
            "Result" to (board.title?.substringAfterLast(' ') ?: "*"))).orEmpty()
    }

    val book = if (exploring && tree != null) rememberBook(tree, board.at) else null
    val opening = remember(tree, board.at) { tree?.let { openingAt(it, board.at) } }
    val rows = remember(tree) { tree?.takeIf { it.nodes.size > 1 }?.rows().orEmpty() }

    @Composable
    fun Title() = Row(Modifier.padding(horizontal = 12.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Type.strong, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = "Edit the position", onClick = capture.setUp), Alignment.CenterEnd) {
            Icon(painterResource(R.drawable.ic_setup), "Edit position", Modifier.size(20.dp), tint = palette.icon)
        }
    }

    @Composable
    fun Head() {
        TopBar("Analysis", actions.back, R.drawable.ic_magnifier) {
            EngineChip(current?.depth?.takeIf { it > 0 }, settings.engineOn) { actions.change { it.copy(engineOn = !it.engineOn) } }
            IconAction(R.drawable.ic_settings, "Settings", onClick = actions.openSettings)
        }
        Title()
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
            if (settings.evalBar && !settings.evalBeside) EvalBar(eval.takeIf { !practising }, flipped)
            if (!ready) EngineDownload(Modifier.padding(vertical = 8.dp))
            else if (settings.engineLines) Lines(lines, shown?.whiteToMove != false, when {
                practising -> "No hints while you practise"
                current?.error != null -> current.error
                !settings.engineOn -> "The engine is paused"
                else -> null
            }) { playMove(it) }
        }
    }

    @Composable
    fun Board(side: Dp) = Row {
        if (settings.evalBar && settings.evalBeside) Box(Modifier.size(GAUGE, side)) { EvalColumn(eval.takeIf { !practising }, flipped) }
        Box(Modifier.size(side), propagateMinConstraints = true) {
            if (shown == null) ChessBoard(readFen(board), false, look) // not a legal position: what was read
            else ChessBoard(shown.fen, flipped, look,
                marks = Marks(
                    moveTint(shown.move, verdict, look.theme).ifEmpty { if (settings.highlightLastMove) shown.marked.associateWith { look.theme.highlight } else emptyMap() },
                    listOfNotNull(lines?.firstOrNull()?.move?.takeIf { settings.bestArrows }?.let { Arrow(fromSquare(it), toSquare(it), ArrowKind.NEXT) }),
                    if (settings.badges && shown.move != null && (verdict != null || judging)) toSquare(shown.move) to verdict else null,
                ),
                check = shown.check, legalMoves = shown.legalMoves,
                onPraise = { if (it == MoveClass.BRILLIANT) sounds.brilliant() }, onMove = { playMove(it) })
        }
    }

    fun LazyListScope.rest() {
        item("notice") { Notice(board, settings, lines, capture) }
        if (book != null) explorer(book) { playMove(it) }
        else if (tree == null || rows.isEmpty()) item("hint") {
            Text("Tap or drag pieces to try moves", style = Type.body, color = palette.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
        } else {
            opening?.let { item("name") { Text(it, style = Type.strong, color = palette.textMuted, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) } }
            moves(tree, rows, board.at, { judged[it]?.verdict }) { goTo(it) }
        }
    }

    /** What scrolls: it keeps the move that is shown in sight. */
    @Composable
    fun Rest(modifier: Modifier) {
        val list = rememberLazyListState()
        val row = if (exploring) -1 else rows.indexOfFirst { board.at in it }
        val room by remember { derivedStateOf { list.layoutInfo.viewportSize.height } }
        LaunchedEffect(row, rows.size, room) { if (row >= 0) list.show(row + if (opening == null) 1 else 2) } // the notice and the opening's name come first
        LazyColumn(modifier, list, PaddingValues(bottom = 8.dp)) { rest() }
    }

    @Composable
    fun Controls() = ControlBar(Modifier.padding(vertical = 4.dp)) {
        BarItem(R.drawable.ic_options, "Options", low = true) { menu = true }
        BarItem(if (exploring) R.drawable.ic_moves else R.drawable.ic_explorer, if (exploring) "Moves" else "Explorer", low = true) { exploring = !exploring }
        Box(contentAlignment = Alignment.Center) {
            // The one thing to do next: review the game, or read a position where there is none.
            val url = board.url
            RaisedButton(GREEN, Modifier.width(60.dp).height(48.dp), onClick = { if (url != null) actions.review(url) else capture.toggle() }) {
                Icon(painterResource(if (url != null) R.drawable.ic_star else if (capture.capturing) R.drawable.ic_close else R.drawable.ic_capture),
                    if (url != null) "Game Review" else capture.label, Modifier.size(26.dp), tint = Color.White)
            }
        }
        BarItem(R.drawable.ic_previous, "Back", enabled = before != null, repeats = true, low = true) { before?.let(::goTo) }
        BarItem(R.drawable.ic_next, "Forward", enabled = after != null, repeats = true, low = true) { after?.let(::goTo) }
    }

    // Only what is under the board scrolls. The board gives way to it in a small window, as far as it can still be played on;
    // where the window is wider than tall they are beside each other.
    Screen {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gauge = if (settings.evalBar && settings.evalBeside) GAUGE else 0.dp
            val (width, height) = maxWidth to maxHeight
            if (width > height) Row {
                Box(Modifier.fillMaxHeight(), Alignment.Center) { Board(minOf(height, width - gauge - 260.dp)) }
                Column(Modifier.weight(1f)) {
                    Head()
                    Rest(Modifier.weight(1f))
                    Controls()
                }
            } else Column {
                Head()
                BoxWithConstraints(Modifier.weight(1f)) {
                    val side = minOf(width - gauge, maxOf(maxHeight - ROOM_BELOW, LEAST_BOARD))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Board(side)
                        Rest(Modifier.weight(1f))
                    }
                }
                Controls()
            }
        }
    }
    if (menu) Menu({ menu = false }, buildList {
        add("Flip Board" to { session.setBottom(if (flipped) 'w' else 'b') })
        add("New Analysis" to { session.reset() })
        add("Edit Position" to capture.setUp)
        if (shown != null && (practising || shown.gameOver == null)) add((if (practising) "Stop Practising" else "Practice vs Computer") to { session.practise(!practising) })
        if (tree != null) add("Save" to {
            val id = board.savedAs ?: System.currentTimeMillis()
            scope.launch {
                analyses.save(SavedAnalysis(id, board.title ?: "$title, ${tree.line().size - 1} moves", board.url, tree, board.at))
                session.savedAs(id)
                Toast.makeText(context, "Saved. Find it under Open Saved.", Toast.LENGTH_SHORT).show()
            }
        })
        add("Open Saved" to { choosing = true })
        if (tree != null) add("Share" to { share(context, pgn()) })
        if (tree != null) add("Copy PGN" to { copy(context, "PGN", pgn()) })
        if (shown != null) add("Copy FEN" to { copy(context, "FEN", shown.fen) })
        add(capture.label to capture::toggle)
        if (board.resolved != null) add("Correct What Was Read" to { correcting = true })
        if (capture.learned) add((if (settings.learnNext) "Cancel Learning the Board" else "Learn My Board Again") to { actions.change { it.copy(learnNext = !it.learnNext) } })
    })
    if (correcting) Dialog({ correcting = false }) { Corrections(board, session) }
    if (choosing) SavedList(analyses, { choosing = false }) { session.open(it.tree, it.at, title = it.title, url = it.url, savedAs = it.id) }
}

private val GAUGE = 16.dp // how wide the evaluation is beside the board
private val ROOM_BELOW = 64.dp // under the board in a small window: the opening and a move
private val LEAST_BOARD = 200.dp

/** Brings an item in sight, if it is not. */
private suspend fun LazyListState.show(item: Int) {
    val seen = layoutInfo.visibleItemsInfo.firstOrNull { it.index == item }
    if (seen == null || seen.offset < 0 || seen.offset + seen.size > layoutInfo.viewportEndOffset) {
        val (room, row) = layoutInfo.viewportSize.height to (layoutInfo.visibleItemsInfo.maxOfOrNull { it.size } ?: 0)
        animateScrollToItem(item, -minOf(room / 3, maxOf(0, room - row)))
    }
}

private fun copy(context: Context, what: String, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(what, text))
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "$what copied", Toast.LENGTH_SHORT).show() // later ones say so themselves
}

/** The engine's depth, as a chip. A tap pauses the engine, and has it go on. */
@Composable
private fun EngineChip(depth: Int?, on: Boolean, toggle: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).toggleable(on, role = Role.Switch) { toggle() }.semantics { contentDescription = "Engine" }, Alignment.Center) {
        Icon(painterResource(R.drawable.ic_chip), null, Modifier.size(28.dp).alpha(if (on) 1f else 0.45f), tint = palette.icon)
        if (on) Text(depth?.toString() ?: "…", style = Type.label.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp), color = palette.top)
        else Icon(painterResource(R.drawable.ic_pause), "Paused", Modifier.size(12.dp), tint = palette.top)
    }
}

/** What has to be said about a position read from the screen, on top of the moves. */
@Composable
private fun Notice(board: BoardState, settings: Settings, lines: List<Line>?, capture: CaptureControls) {
    val shown = board.current
    val (title, text) = when {
        settings.learnNext || (capture.capturing && !capture.learned) -> "First, show me your board" to
            "In your chess app, start a new game with White at the bottom. Then tap the floating button once, with nothing moving on the board."
        shown == null -> "That position is not legal" to "${board.resolved?.error ?: ""}. Correct it from Options, or capture again."
        shown.gameOver != null -> "Game over" to "${shown.gameOver.result} by ${shown.gameOver.reason}."
        board.capture != null && board.at == board.captureAt && board.sideAssumed -> "${if (shown.whiteToMove) "White" else "Black"} to move?" to
            "Whose turn it is was not shown on screen. Correct it from Options if this is wrong."
        // A puzzle takes only one winning move: when another wins too, its answer may be that one.
        board.capture != null && lines != null && lines.size > 1 && lines.all { winning(it.score, shown.whiteToMove) } ->
            "More than one move wins" to lines.map { figured(it.san, shown.whiteToMove) }.reduce { all, move -> all + AnnotatedString(" and ") + move } + AnnotatedString(" both do.")
        else -> return
    }
    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(palette.raised).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(title, style = Type.strong, color = palette.textPrimary)
        Text(text as? AnnotatedString ?: AnnotatedString("$text"), style = Type.caption, color = palette.textSecondary)
    }
}

/** The engine's best lines, always as many rows, so the screen keeps its layout. A tap plays the line's move; what does not
 *  fit is reached by pulling the line aside. */
@Composable
private fun Lines(lines: List<Line>?, whiteToMove: Boolean, instead: String?, play: (String) -> Unit) {
    Column(Modifier.padding(top = 4.dp)) {
        repeat(LINES) { i ->
            val line = lines?.getOrNull(i)
            Row(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(5.dp)).clickable(enabled = line != null) { line?.let { play(it.move) } },
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                if (line != null) {
                    val ahead = !line.score.contains('-')
                    Text(line.score.replace("#-", "-M").replace("#", "+M"), style = Type.strong.copy(fontSize = 13.sp), color = if (ahead) Ink else Color.White, maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(54.dp).clip(RoundedCornerShape(5.dp)).background(if (ahead) WhiteSide else BlackSide).padding(vertical = 2.dp))
                    val (numbers, moves) = palette.textMuted to palette.textPrimary
                    val text = remember(line.text, numbers) { written(line.text, whiteToMove, numbers, moves) }
                    val along = key(line.move, whiteToMove) { rememberScrollState() } // it stays where it was pulled while the line grows
                    Text(text, style = Type.body, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).fading(along).horizontalScroll(along))
                } else if (i == 0 && instead != null) Text(instead, style = Type.caption, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Fades out towards where there is more. */
private fun Modifier.fading(along: ScrollState) = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent()
    if (along.canScrollForward) drawRect(Brush.horizontalGradient(0.9f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    if (along.canScrollBackward) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.1f to Color.Black), blendMode = BlendMode.DstIn)
}

/** A line's moves with figures, the numbers less strong than the moves. */
private fun written(line: String, whiteToMove: Boolean, numbers: Color, moves: Color) = buildAnnotatedString {
    var white = whiteToMove
    for (word in line.split(' ')) {
        if (word.first().isDigit()) withStyle(SpanStyle(numbers)) { append("$word ") }
        else withStyle(SpanStyle(moves, fontWeight = FontWeight.Bold)) { append(figured(word, white)); append("  "); white = !white }
    }
}

/** The game's moves in pairs, with what was tried under them. */
@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.moves(tree: Tree, rows: List<MoveRow>, at: Int, verdict: (Int) -> MoveClass?, goTo: (Int) -> Unit) {
    @Composable
    fun Move(i: Int) = MoveLabel(tree[i], tree[tree.nodes[i].parent].whiteToMove, verdict(i), i == at) { goTo(i) }
    itemsIndexed(rows, { _, row -> row.white ?: row.black!! }) { i, row ->
        Column(Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (i % 2 == 0) palette.textPrimary.copy(alpha = 0.035f) else Color.Transparent)) {
            Row(Modifier.heightIn(min = 38.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${row.number}.", style = Type.body, color = palette.textMuted, modifier = Modifier.padding(start = 10.dp).width(32.dp))
                Box(Modifier.weight(1f)) { if (row.white != null) Move(row.white) else Text("…", style = Type.strong, color = palette.textMuted, modifier = Modifier.padding(start = 9.dp)) }
                Box(Modifier.weight(1f)) { row.black?.let { Move(it) } }
            }
            for (variation in row.variations) {
                val bar = palette.textMuted.copy(alpha = 0.4f)
                FlowRow(Modifier.padding(start = (12 + 14 * minOf(variation.depth, 5)).dp, bottom = 6.dp).fillMaxWidth()
                    .drawBehind { drawRect(bar, size = Size(2.dp.toPx(), size.height)) }.padding(start = 24.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    variation.moves.forEachIndexed { place, move ->
                        val from = tree[tree.nodes[move].parent]
                        Row(verticalAlignment = Alignment.CenterVertically) { // a number never parts from its move
                            if (place == 0 || from.whiteToMove) Text("${moveNumber(from)}${if (from.whiteToMove) "." else "…"}", style = Type.body,
                                color = palette.textMuted, modifier = Modifier.padding(start = 4.dp))
                            Move(move)
                        }
                    }
                }
            }
        }
    }
}

/** The opening the moves make, and the known ways on from here; null until they are found. */
private class Book(val name: String, val from: Explored, val moves: List<Explored>?)

/** The name of the opening that led there. */
private fun openingAt(tree: Tree, at: Int): String? = tree.path(at).asReversed().firstNotNullOfOrNull { Openings.nameOf(tree[it].fen) }

@Composable
private fun rememberBook(tree: Tree, at: Int): Book {
    val position = tree[at]
    val name = remember(tree, at) { openingAt(tree, at) } ?: if (at == 0) "Starting Position" else "Unknown Opening"
    var known by remember(position) { mutableStateOf<List<Explored>?>(null) }
    LaunchedEffect(position) {
        known = withContext(Dispatchers.Default) { position.legalMoves.map { play(position, it) }.filter { Openings.isBook(it.fen) } }
    }
    return Book(name, position, known)
}

private fun LazyListScope.explorer(book: Book, play: (String) -> Unit) {
    item("opening") {
        Text(book.name, style = Type.strong, color = palette.textSecondary, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().background(palette.bar).padding(horizontal = 12.dp, vertical = 8.dp))
    }
    if (book.moves?.isEmpty() == true) item("none") {
        Text("No Results", style = Type.body, color = palette.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
    }
    items(book.moves.orEmpty(), { it.move!! }) { next ->
        Row(Modifier.fillMaxWidth().clickable { play(next.move!!) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(figured(next.san!!, book.from.whiteToMove), style = Type.strong, color = palette.textPrimary, modifier = Modifier.width(72.dp))
            Text(Openings.nameOf(next.fen).orEmpty(), style = Type.caption, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The saved analyses: a tap opens one. */
@Composable
private fun SavedList(analyses: Analyses, close: () -> Unit, open: (SavedAnalysis) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<Pair<Long, String>>?>(null) }
    LaunchedEffect(Unit) { all = analyses.all() }
    val shown = all ?: return
    Dialog(close) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.bar).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            Text(if (shown.isEmpty()) "Nothing saved yet" else "Saved", style = Type.title, color = palette.textPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            for ((id, title) in shown) Row(Modifier.fillMaxWidth().clickable {
                scope.launch {
                    val saved = analyses.open(id)
                    if (saved != null) open(saved) else Toast.makeText(context, "This one cannot be read", Toast.LENGTH_SHORT).show()
                    close()
                }
            }.padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(title, style = Type.strong, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(id)), style = Type.caption, color = palette.textMuted)
                }
                IconAction(R.drawable.ic_close, "Delete $title") { scope.launch { analyses.delete(id); all = analyses.all() } }
            }
        }
    }
}

/** An unreadable capture as it was on screen, top-left first: shown unflipped so it looks like the phone did. */
private fun readFen(board: BoardState): String {
    val symbols = board.capture?.symbols ?: List(64) { null }
    return placement(Array(64) { symbols[screenIndexOf(it, false)] }) + " w - - 0 1"
}

/** Whether `score` (white's view: +2.40, #3, #-2) wins for the side to move: a mate, or two pawns or more ahead. */
internal fun winning(score: String, whiteToMove: Boolean): Boolean {
    val sign = if (whiteToMove) 1 else -1
    if (score.startsWith("#")) return score.drop(1).toInt() * sign > 0
    return (score.toDoubleOrNull() ?: return false) * sign >= 2.0
}

private val RIGHTS = listOf('K' to "White O-O", 'Q' to "White O-O-O", 'k' to "Black O-O", 'q' to "Black O-O-O")

/** What one screenshot cannot show for certain, to set right. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Corrections(board: BoardState, session: Session) {
    val resolved = board.resolved ?: return
    // The captured position as the game has it: the moves since the last capture can settle what the screen could not.
    val captured = board.tree?.get(board.captureAt)
    val fen = captured?.fen ?: resolved.position?.fen
    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(palette.bar).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(10.dp)) {
        Text("To move", style = Type.strong, color = palette.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val side = captured?.fen?.split(' ')?.get(1)?.first() ?: resolved.side
            for ((color, name) in listOf('w' to "White", 'b' to "Black")) Chip(name, side == color) { session.setSide(color) }
        }
        val position = resolved.position
        if (position != null && fen != null) {
            val rights = fen.split(' ')[2].replace("-", "")
            val possible = RIGHTS.filter { it.first in position.castlingOptions }
            if (possible.isNotEmpty()) {
                Text("Castling still allowed", style = Type.strong, color = palette.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((right, name) in possible) Chip(name, right in rights) {
                        session.setCastling(RIGHTS.map { it.first }.filter { (it in rights) != (it == right) }.joinToString(""))
                    }
                }
            }
            if (position.enPassantOptions.isNotEmpty()) {
                val passing = fen.split(' ')[3]
                Text("En passant capture on", style = Type.strong, color = palette.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("None", passing == "-") { session.setEnPassant("") }
                    for (square in position.enPassantOptions) Chip(square, passing == square) { session.setEnPassant(square) }
                }
            }
        }
        if (board.at != board.captureAt) {
            Text("Corrections apply to the captured position and restart the moves from it.", style = Type.caption, color = palette.textMuted)
        }
    }
}
