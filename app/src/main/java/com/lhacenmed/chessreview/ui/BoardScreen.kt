package com.lhacenmed.chessreview.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.data.BoardState
import com.lhacenmed.chessreview.data.Session
import com.lhacenmed.chessreview.data.Settings
import com.lhacenmed.chessreview.engine.Analysis
import com.lhacenmed.chessreview.engine.LINES
import com.lhacenmed.chessreview.engine.Line
import java.util.Locale

/** The capture button's state and what can be asked of it. */
class CaptureControls(
    val capturing: Boolean,
    val canOverlay: Boolean,
    val learned: Boolean,
    val start: () -> Unit,
    val stop: () -> Unit,
    val allowOverlay: () -> Unit,
    val setUp: () -> Unit, // opens setting up a position by hand
)

private fun colorName(color: Char) = if (color == 'w') "White" else "Black"

/** The one screen: the latest capture on a board to explore, with Stockfish's best lines for the position shown. */
@Composable
fun BoardScreen(
    board: BoardState,
    settings: Settings,
    analysis: Analysis?,
    session: Session,
    capture: CaptureControls,
    changeSettings: ((Settings) -> Settings) -> Unit,
) {
    val shown = board.current
    val current = analysis?.takeIf { shown != null && it.fen == shown.fen }
    val lines = current?.lines?.takeIf { it.isNotEmpty() }
    val flipped = settings.bottom == 'b'
    // The bar keeps the last position's score until the new one's first line: it moves, never jumps to the middle.
    val score = shown?.gameOver?.result ?: analysis?.lines?.firstOrNull()?.score

    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header(capture, settings, board)
        if (!capture.learned || settings.learnNext) Learn(capture, settings.learnNext && capture.learned, changeSettings)

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val boardSize = maxWidth - 20.dp
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EvalBar(score, flipped, Modifier.width(12.dp).height(boardSize))
                if (shown != null) {
                    ChessBoard(shown.fen, flipped, shown.marked, shown.check, shown.legalMoves,
                        lines?.firstOrNull()?.move?.takeIf { shown.gameOver == null }, session::play,
                        Modifier.size(boardSize).clip(RoundedCornerShape(4.dp)))
                } else { // the capture is not a legal position: show what was read
                    ChessBoard(readFen(board), false, emptySet(), false, emptyList(), null, {},
                        Modifier.size(boardSize).clip(RoundedCornerShape(4.dp)))
                }
            }
        }

        Moves(board, session)
        Status(board, current, settings.engineOn) { changeSettings { it.copy(engineOn = !it.engineOn) } }
        Lines(lines.takeIf { shown?.gameOver == null }, session::play)
        Corrections(board, settings, session)
        Section("Settings") {
            Choice("Keep thinking", listOf(10 to "10 s", 30 to "30 s", 120 to "2 min", 0 to "No limit"), settings.seconds,
                { seconds -> changeSettings { it.copy(seconds = seconds) } })
            Choice("Engine power", listOf(1 to "Light", 2 to "Balanced", 0 to "Full"), settings.power,
                { power -> changeSettings { it.copy(power = power) } })
            Text("More power thinks deeper and warms the phone more. The engine only runs while this app is open",
                fontSize = 12.sp, color = TextMuted, modifier = Modifier.padding(top = 4.dp))
            if (capture.learned) {
                TextButton(onClick = { changeSettings { it.copy(learnNext = !it.learnNext) } }, Modifier.padding(top = 4.dp)) {
                    Text(if (settings.learnNext) "Cancel learning the board" else "Learn the board again")
                }
            }
        }
    }
}

/** An unreadable capture as it was on screen, top-left first: shown unflipped so it looks like the phone did. */
private fun readFen(board: BoardState): String {
    val symbols = board.capture?.symbols ?: List(64) { null }
    val placement = (0 until 8).joinToString("/") { row ->
        buildString {
            var empty = 0
            for (col in 0 until 8) {
                val piece = symbols[row * 8 + col]
                if (piece == null) empty++ else { if (empty > 0) append(empty); empty = 0; append(piece) }
            }
            if (empty > 0) append(empty)
        }
    }
    return "$placement w - - 0 1"
}

@Composable
private fun Header(capture: CaptureControls, settings: Settings, board: BoardState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Chess Review", fontSize = 20.sp, color = TextPrimary)
            Text(
                when {
                    !capture.learned || settings.learnNext -> "Learning your board"
                    board.capture == null -> "Tap the capture button during a game to bring its position here"
                    else -> "Latest capture"
                },
                fontSize = 12.sp, color = TextMuted, modifier = Modifier.padding(top = 2.dp),
            )
        }
        IconButton(onClick = capture.setUp) {
            Icon(painterResource(R.drawable.ic_setup), "Set up a position", tint = TextSecondary)
        }
        when {
            !capture.canOverlay -> Button(onClick = capture.allowOverlay) { Text("Allow overlay") }
            capture.capturing -> OutlinedButton(onClick = capture.stop) { Text("Stop capture") }
            else -> Button(onClick = capture.start) { Text("Capture") }
        }
    }
}

/** How to teach the app the board's colours and pieces: one tap of the floating button on a new game. */
@Composable
private fun Learn(capture: CaptureControls, again: Boolean, changeSettings: ((Settings) -> Settings) -> Unit) {
    Section(if (again) "Learn the board again" else "Learn your board first") {
        val steps = listOf(
            "Tap Capture above and allow it" to capture.capturing,
            "In your chess app, start a new game with White at the bottom" to false,
            "Tap the floating button once, with nothing moving on the board" to false,
        )
        steps.forEachIndexed { i, (step, done) ->
            Row(Modifier.padding(top = if (i == 0) 0.dp else 8.dp)) {
                Text(if (done) "✓" else "${i + 1}", fontSize = 14.sp, color = if (done) Accent else TextMuted,
                    modifier = Modifier.width(24.dp))
                Text(step, fontSize = 14.sp, color = if (done) TextMuted else TextPrimary)
            }
        }
        Text("The app learns the board's colours and pieces from the start position. Learn again after changing the " +
            "board or pieces in your chess app", fontSize = 12.sp, color = TextMuted, modifier = Modifier.padding(top = 12.dp))
        if (again) {
            TextButton(onClick = { changeSettings { it.copy(learnNext = false) } }, Modifier.padding(top = 4.dp)) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun Moves(board: BoardState, session: Session) {
    val scroll = rememberScrollState()
    LaunchedEffect(board.index, board.history.size) { scroll.animateScrollTo(scroll.maxValue) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { session.goTo(0) }, enabled = board.index > 0) {
            Icon(painterResource(R.drawable.ic_first), "First position", tint = if (board.index > 0) TextPrimary else TextMuted)
        }
        IconButton(onClick = { session.goTo(board.index - 1) }, enabled = board.index > 0) {
            Icon(painterResource(R.drawable.ic_previous), "Back", tint = if (board.index > 0) TextPrimary else TextMuted)
        }
        val more = board.index < board.history.lastIndex
        IconButton(onClick = { session.goTo(board.index + 1) }, enabled = more) {
            Icon(painterResource(R.drawable.ic_next), "Forward", tint = if (more) TextPrimary else TextMuted)
        }
        Row(Modifier.weight(1f).horizontalScroll(scroll).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (board.history.size <= 1) {
                Text(if (board.history.isEmpty()) "" else "Tap or drag pieces to try moves", fontSize = 13.sp, color = TextMuted)
            } else {
                board.history.drop(1).forEachIndexed { i, position ->
                    val before = board.history[i] // each move is numbered from the position it was played in
                    val gap = position.move == null // moves that could not be worked out, between two captures
                    if (!gap && (before.whiteToMove || i == 0 || before.move == null)) {
                        val number = before.fen.split(' ')[5]
                        Text(if (before.whiteToMove) "$number." else "$number…", fontSize = 13.sp, color = TextMuted,
                            modifier = Modifier.padding(start = 6.dp))
                    }
                    val current = board.index == i + 1
                    Text(position.san ?: "", fontSize = 14.sp, color = if (current) TextPrimary else TextSecondary,
                        modifier = Modifier.padding(start = 2.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (current) Raised else Background).clickable { session.goTo(i + 1) }
                            .padding(horizontal = 6.dp, vertical = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun Status(board: BoardState, analysis: Analysis?, engineOn: Boolean, toggleEngine: () -> Unit) {
    val shown = board.current
    val lines = analysis?.lines.orEmpty()
    Section {
        val who = shown?.let { "${if (it.whiteToMove) "White" else "Black"} to move" }
        when {
            shown == null -> {
                Text("Not a legal position", fontSize = 17.sp, color = TextPrimary)
                Text(board.resolved?.error ?: "", fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(top = 4.dp))
                Text("Correct it below, or capture again", fontSize = 12.sp, color = TextMuted, modifier = Modifier.padding(top = 8.dp))
            }
            shown.gameOver != null -> {
                Text("Game over", fontSize = 17.sp, color = TextPrimary)
                Text("${shown.gameOver.result} by ${shown.gameOver.reason}", fontSize = 14.sp, color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp))
            }
            lines.isNotEmpty() -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(lines[0].san, fontSize = 22.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    Text(lines[0].score, fontSize = 17.sp, color = Accent, fontFamily = FontFamily.Monospace)
                }
                Text("$who · depth ${analysis!!.depth}", fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(top = 2.dp))
                // A puzzle takes only one winning move: when others win too, its answer may be one of these.
                val alsoWinning = lines.drop(1).filter { winning(it.score, shown.whiteToMove) }.map { it.san }
                if (winning(lines[0].score, shown.whiteToMove) && alsoWinning.isNotEmpty()) {
                    Text("Also winning: ${alsoWinning.joinToString(", ")}", fontSize = 13.sp, color = Accent,
                        modifier = Modifier.padding(top = 2.dp))
                }
                val speed = analysis.nodesPerSecond.takeIf { it > 0 }?.let { " · ${speed(it)}" }.orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val state = when { analysis.thinking -> "Thinking"; !engineOn -> "Paused"; else -> "Done" }
                    Text("$state$speed", fontSize = 12.sp, color = TextMuted, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f))
                    EngineButton(engineOn, toggleEngine)
                }
                // Thin and always there, so the card keeps its height when the search ends.
                if (analysis.thinking) {
                    LinearProgressIndicator(Modifier.padding(top = 8.dp).fillMaxWidth().height(2.dp), color = Accent, trackColor = Raised)
                } else {
                    Spacer(Modifier.height(10.dp))
                }
                analysis.error?.let { Text(it, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(top = 4.dp)) }
            }
            analysis?.error != null -> {
                Text("No evaluation", fontSize = 17.sp, color = TextPrimary)
                Text(analysis.error, fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(top = 4.dp))
            }
            !engineOn -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Engine paused", fontSize = 17.sp, color = TextPrimary)
                        Text("$who · tap play to analyse", fontSize = 14.sp, color = TextSecondary,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                    EngineButton(false, toggleEngine)
                }
            }
            else -> {
                Text("Thinking", fontSize = 17.sp, color = TextPrimary)
                Text(who!!, fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(top = 4.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp), color = Accent, trackColor = Raised)
            }
        }
        if (board.index == board.captureIndex && board.sideAssumed && shown != null) {
            Text("${colorName(if (shown.whiteToMove) 'w' else 'b')} to move assumed: no last move was highlighted", fontSize = 12.sp, color = TextMuted,
                modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Always three rows, so the screen keeps its layout while the engine thinks. A tap plays the line's move. */
@Composable
private fun Lines(lines: List<Line>?, play: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(LINES) { i ->
            val line = lines?.getOrNull(i)
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(Surface)
                    .clickable(enabled = line != null) { line?.let { play(it.move) } }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (line != null) {
                    Text(line.score, fontSize = 13.sp, color = TextSecondary, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(56.dp))
                    Text(line.text, fontSize = 13.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Pauses the engine while it is on, starts it while it is off. */
@Composable
private fun EngineButton(on: Boolean, toggle: () -> Unit) {
    IconButton(onClick = toggle) {
        Icon(painterResource(if (on) R.drawable.ic_pause else R.drawable.ic_play),
            if (on) "Pause the engine" else "Start the engine", tint = if (on) TextSecondary else Accent)
    }
}

/** Whether `score` (white's view: +2.40, #3, #-2) wins for the side to move: a mate, or two pawns or more ahead. */
internal fun winning(score: String, whiteToMove: Boolean): Boolean {
    val sign = if (whiteToMove) 1 else -1
    if (score.startsWith("#")) return score.drop(1).toInt() * sign > 0
    return (score.toDoubleOrNull() ?: return false) * sign >= 2.0
}

/** Search speed as a person reads it: 850 k nodes/s, 1.4 M nodes/s. */
private fun speed(nodesPerSecond: Long) =
    if (nodesPerSecond >= 1_000_000) String.format(Locale.US, "%.1f M nodes/s", nodesPerSecond / 1e6)
    else "${nodesPerSecond / 1000} k nodes/s"

private val RIGHTS = listOf('K' to "White O-O", 'Q' to "White O-O-O", 'k' to "Black O-O", 'q' to "Black O-O-O")

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Corrections(board: BoardState, settings: Settings, session: Session) {
    Section("Position") {
        Choice("At the bottom", listOf('w' to "White", 'b' to "Black"), settings.bottom, session::setBottom)
        val resolved = board.resolved ?: return@Section // the start position: nothing read to correct
        // The captured position as the game has it: the moves since the last capture can settle what the screen could not.
        val captured = board.history.getOrNull(board.captureIndex)
        Choice("To move", listOf('w' to "White", 'b' to "Black"), captured?.fen?.split(' ')?.get(1)?.first() ?: resolved.side,
            session::setSide)
        val position = resolved.position ?: return@Section
        val fen = captured?.fen ?: position.fen
        val rights = fen.split(' ')[2].replace("-", "")
        Text("Castling still allowed", fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((right, name) in RIGHTS) {
                FilterChip(
                    selected = right in rights, enabled = right in position.castlingOptions, label = { Text(name) },
                    onClick = { session.setCastling(RIGHTS.map { it.first }.filter { (it in rights) != (it == right) }.joinToString("")) },
                )
            }
        }
        if (position.enPassantOptions.isNotEmpty()) {
            val passing = fen.split(' ')[3]
            Text("En passant capture on", fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(top = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = passing == "-", onClick = { session.setEnPassant("") }, label = { Text("None") })
                for (square in position.enPassantOptions) {
                    FilterChip(selected = passing == square, onClick = { session.setEnPassant(square) }, label = { Text(square) })
                }
            }
        }
        if (board.index != board.captureIndex) {
            Spacer(Modifier.height(8.dp))
            Text("Corrections apply to the captured position and restart the moves from it", fontSize = 12.sp, color = TextMuted)
        }
    }
}
