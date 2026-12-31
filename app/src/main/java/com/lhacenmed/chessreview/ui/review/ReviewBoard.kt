package com.lhacenmed.chessreview.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.analysis.Verdict
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.games.OpenGame
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.review.Advice
import com.lhacenmed.chessreview.review.Arrow
import com.lhacenmed.chessreview.review.ArrowKind
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.review.GameReport
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.review.Openings
import com.lhacenmed.chessreview.review.Played
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.ReviewedMove
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.ideaOf
import com.lhacenmed.chessreview.review.line as written
import com.lhacenmed.chessreview.review.over
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.settings.PIECE_ANIMATIONS
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.sound.Sound
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.ui.analysis.engineReady
import com.lhacenmed.chessreview.ui.board.BoardLayout
import com.lhacenmed.chessreview.ui.board.BoardSpace
import com.lhacenmed.chessreview.ui.board.ChessBoard
import com.lhacenmed.chessreview.ui.board.EvalBar
import com.lhacenmed.chessreview.ui.board.EvalColumn
import com.lhacenmed.chessreview.ui.board.Marks
import com.lhacenmed.chessreview.ui.board.MoveStrip
import com.lhacenmed.chessreview.ui.board.figured
import com.lhacenmed.chessreview.ui.board.moveTint
import com.lhacenmed.chessreview.ui.coach.CoachBubble
import com.lhacenmed.chessreview.ui.design.BarItem
import com.lhacenmed.chessreview.ui.design.IconAction
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.ReplySquare
import com.lhacenmed.chessreview.ui.design.ChanceSquare
import com.lhacenmed.chessreview.ui.design.StepAction
import com.lhacenmed.chessreview.ui.design.TargetSquare
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.game.endings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Moves beside the game: ones the user tries, or a line the engine had in mind. positions[0] is the game's, at `base`.
 * quiz: where a better move than the one played there is to be found; hints: 1 shows the piece it is, 2 where to as well.
 * told: the engine's line, if this is one.
 */
private data class Beside(val base: Int, val positions: List<Explored>, val at: Int = 0, val quiz: Int? = null, val hints: Int = 0, val told: Told? = null) {
    val asking get() = quiz == at && told == null
    /** The move shown is the user's own. */
    val tried get() = told == null && at > 0
}

/** A line of the engine's, from positions[from] on. since: where the best moves begin, if it is of what should have been
 *  played, each asked for after the last; null for what could follow. */
private class Told(val from: Int, val since: Int?, val eval: Eval, val text: String) { val best get() = since != null }

private const val LINE = 6 // moves of the engine's told at once
private const val PLAY_ON_MS = 1800 // for the moves on the way to the next key move, however many, within the limits below
private const val STEP_LEAST_MS = 110
private const val STEP_MOST_MS = 320

/**
 * The moves of a reviewed game, each with the coach's view of it. Any move can be tried from any of them, and is judged
 * too; going back to where that started is back in the game. side: whose key moves Next stops at, true for
 * White, null for both. show: goes to a position, null to the report. heading: the
 * position the game is being played on to, move by move.
 */
@Composable
fun ReviewBoard(open: OpenGame, report: GameReport, side: Boolean?, flipped: Boolean, flip: () -> Unit, settings: Settings, sounds: Sounds, actions: ReviewActions, index: Int,
                heading: MutableState<Int?>, show: (Int?) -> Unit) {
    val game = open.game!!
    val look = rememberBoardLook(settings)
    val move: ReviewedMove? = report.moves.getOrNull(index - 1)
    var explained by remember(index) { mutableStateOf(false) }
    var beside by remember(index) { mutableStateOf<Beside?>(null) }
    var playing by remember(index) { mutableStateOf<Told?>(null) } // the line that is playing by itself
    val keyMoves = remember(report, side) { report.keyMoves(if (side == null) setOf(true, false) else setOf(side)) }
    LaunchedEffect(Unit) { runCatching { actions.warmUp() }.onFailure { if (it is CancellationException) throw it } }

    // What is known of the positions tried: the game's own ones from the review, the others as the engine gets to them.
    val known = remember(report) { mutableStateMapOf<String, PositionEval>().apply { report.positions.zip(report.evals).forEach { (position, eval) -> put(position.fen, eval) } } }
    fun evalOf(position: Explored) = over(position) ?: known[position.fen]
    val aside = beside
    val pair = aside?.takeIf { it.tried }?.let { it.positions[it.at - 1] to it.positions[it.at] }
    val pairKey = pair?.let { (from, to) -> from.fen to to.fen }
    var judged by remember(pairKey) { mutableStateOf<Verdict?>(null) }
    var failed by remember(pairKey) { mutableStateOf(false) }
    val heard = remember(index) { mutableSetOf<String>() } // the answers that had their sound
    LaunchedEffect(pairKey) {
        val (from, to) = pair ?: return@LaunchedEffect
        val on = aside!!
        val answer = on.quiz == on.at - 1
        try {
            for (position in listOf(from, to)) if (evalOf(position) == null) known[position.fen] = actions.evaluate(position)
            judged = withContext(Dispatchers.Default) {
                val earlier = if (on.at > 1) evalOf(on.positions[on.at - 2]) else report.evals.getOrNull(on.base - 1)
                Verdict(Played(from, to, evalOf(from)!!, evalOf(to)!!, earlier, book = !answer && Openings.isBook(to.fen),
                    rating = open.game?.ratings?.let { if (from.whiteToMove) it.first else it.second } ?: 0)).also { it.advice }
            }
            if (answer && heard.add(to.fen)) sounds.play(if (judged!!.verdict.bad) Sound.WRONG else Sound.CORRECT)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true // the engine; the board stays free to go on
        }
    }

    fun goTo(to: Int, silent: Boolean = false) {
        if (to !in report.positions.indices) return
        beside = null
        playing = null
        if (to == index) return
        if (!silent) sounds.step(report.positions, to, finished = true)
        show(to)
    }
    fun step(by: Int) {
        heading.value = null
        val on = beside ?: return goTo(index + by)
        val at = on.at + by
        if (at == 0) sounds.step(report.positions, on.base, finished = true) else if (at in on.positions.indices) sounds.step(on.positions, at)
        when {
            at in 1..on.positions.lastIndex -> beside = on.copy(at = at)
            at > 0 -> if (on.at == 0) goTo(on.base + 1) // an answer not given: on with the game
            else -> goTo(on.base + at, silent = at == 0) // back in the game
        }
    }
    fun playOut(from: Beside, moves: List<String>, since: Int?, eval: Eval, text: String) {
        val positions = moves.fold(from.positions) { all, uci -> if (uci in all.last().legalMoves) all + play(all.last(), uci) else all }
        if (positions.size == from.positions.size) return
        val told = Told(from.positions.lastIndex, since, eval, text)
        beside = Beside(from.base, positions, told.from, told = told)
        playing = told
    }
    fun ask(of: Beside) { playing = null; beside = of.copy(positions = of.positions.take(of.at + 1), quiz = of.at, hints = 0, told = null) }
    fun askAgain() = ask(Beside(index - 1, listOf(move!!.played.position)))

    val shown = aside?.let { it.positions[it.at] } ?: report.positions[index]
    // On from a best move the engine finds the next one, however far that goes; and what a hint is about, where that is not known.
    val sought = shown.takeIf { aside != null && (aside.told?.best == true || aside.asking && !aside.tried) && evalOf(it) == null }
    LaunchedEffect(sought?.fen) {
        if (sought == null) return@LaunchedEffect
        try { known[sought.fen] = actions.evaluate(sought) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {} // without the engine there is the line it had in mind before
    }
    fun attempt(uci: String) {
        heading.value = null
        playing = null
        val on = beside ?: Beside(index, listOf(shown))
        // The move that was played anyway goes on with the game, or with what was tried.
        if (!on.asking && beside == null && report.positions.getOrNull(index + 1)?.move == uci) return goTo(index + 1)
        if (on.told == null && on.positions.getOrNull(on.at + 1)?.move == uci) return step(1)
        val next = play(shown, uci)
        sounds.move(shown, next)
        beside = Beside(on.base, on.positions.take(on.at + 1) + next, on.at + 1, quiz = on.at.takeIf { on.asking })
    }

    // Next plays the moves on the way there, one by one.
    LaunchedEffect(heading.value, index) {
        val to = heading.value ?: return@LaunchedEffect
        if (to <= index) { heading.value = null; return@LaunchedEffect }
        // Quick while there is far to go, and slower as it arrives.
        delay((PLAY_ON_MS / (to - index)).coerceIn(STEP_LEAST_MS, maxOf(STEP_LEAST_MS, minOf(STEP_MOST_MS, (PIECE_ANIMATIONS.toMap()[settings.animation] ?: 180) + 60))).toLong())
        goTo(index + 1)
    }
    val onTheWay = heading.value.let { it != null && it > index }
    // A line plays by itself, or just its first move where that is turned off.
    LaunchedEffect(playing, settings.autoplay) {
        val told = playing ?: return@LaunchedEffect
        repeat(if (settings.autoplay && !told.best) beside!!.positions.lastIndex - told.from else 1) {
            delay(if (it == 0) 250L else settings.autoplayDelay.toLong())
            step(1)
        }
        playing = null
    }

    // The move the buttons are about: the game's, or the one tried.
    val played = if (aside == null) move?.played else judged?.played
    val verdict = if (aside == null) move?.verdict else judged?.verdict
    val advice = if (onTheWay) null else if (aside == null) move?.advice else judged?.advice
    val spoken = advice?.text.takeIf { settings.voice && !(aside?.asking ?: false) }
    LaunchedEffect(spoken, shown.fen) { if (spoken != null) actions.say("${shown.san.orEmpty()} ${verdict?.said.orEmpty()}. $spoken") else actions.quiet() }
    DisposableEffect(Unit) { onDispose { actions.quiet() } }
    BackHandler { heading.value = null; if (beside != null) goTo(index) else show(null) }

    var lastEval by remember { mutableStateOf<Eval?>(null) } // the bar waits there for the next
    val eval = (aside?.told?.let { if (it.best) evalOf(shown)?.eval ?: it.eval else it.eval } ?: evalOf(shown)?.eval ?: lastEval).also { SideEffect { lastEval = it } }
    val marks = when {
        aside?.told != null -> {
            val best = MoveClass.BEST.takeIf { aside.told.since != null && aside.at > aside.told.since }
            val next = evalOf(shown)?.best?.takeIf { best != null && settings.bestArrows }?.let { Arrow(fromSquare(it), toSquare(it), ArrowKind.NEXT) }
            Marks(moveTint(shown.move, best, look.theme), listOfNotNull(next), badge = best?.takeIf { settings.badges }?.let { toSquare(shown.move!!) to it }, endings = endings(shown))
        }
        aside?.asking == true -> evalOf(shown)?.best?.takeIf { aside.hints > 0 }?.let {
            Marks(mapOf(fromSquare(it) to ReplySquare), if (aside.hints > 1) listOf(Arrow(fromSquare(it), toSquare(it), ArrowKind.BEST)) else emptyList())
        } ?: Marks()
        aside == null && move == null -> Marks()
        else -> { // a move has the same arrows whether it was played or is tried, and one that is tried the answer to it too
            val wrong = aside != null && aside.quiz == aside.at - 1 && verdict?.bad == true // what was better is still asked for
            val yours = shown.whiteToMove != (side ?: !flipped) // the user made this move: an answer that punishes it threatens them
            val arrows = advice?.arrows.orEmpty().filter { if (it.kind == ArrowKind.BEST) settings.bestArrows && !wrong else settings.coachArrows }
                .map { if (it.kind == ArrowKind.REPLY && yours) it.copy(kind = ArrowKind.THREAT) else it }
            val answer = evalOf(shown)?.best?.takeIf { aside != null && judged != null && settings.bestArrows }?.let { Arrow(fromSquare(it), toSquare(it), ArrowKind.NEXT) }
            Marks(
                moveTint(shown.move, verdict, look.theme) + advice?.takeIf { settings.coachArrows }?.let { said ->
                    said.targets.associateWith { TargetSquare } + listOfNotNull(said.replySquare).associateWith { if (yours) ReplySquare else ChanceSquare }
                }.orEmpty(),
                arrows + listOfNotNull(answer?.takeIf { arrows.none { arrow -> arrow.from == it.from && arrow.to == it.to } }),
                (toSquare(shown.move!!) to verdict).takeIf { settings.badges && !failed },
                if (aside != null) endings(shown) else if (index == report.positions.lastIndex) endings(game, shown.fen) else emptyMap(),
            )
        }
    }

    BoardLayout(BoardSpace.COACH,
        top = {
            TopBar("Game Review", { show(null) }) {
                IconAction(R.drawable.ic_flip, "Flip board", onClick = flip)
                IconAction(R.drawable.ic_analysis, "Analysis board") {
                    if (aside == null) actions.analyse(index, flipped, emptyList()) else actions.analyse(aside.base, flipped, aside.positions.subList(1, aside.at + 1))
                }
                IconAction(R.drawable.ic_settings, "Review settings", onClick = actions.openSettings)
            }
            if (settings.evalBar && !settings.evalBeside) EvalBar(eval, flipped)
        },
        gauge = if (settings.evalBar && settings.evalBeside) ({ EvalColumn(eval, flipped) }) else null,
        note = {
            val title = shown.san?.let { figured(it, !shown.whiteToMove) + AnnotatedString(" ${verdict?.said.orEmpty()}") }
            when {
                onTheWay -> CoachBubble(null)
                aside?.told != null -> {
                    // Along the best moves, the one shown; its line is what comes after it.
                    val since = aside.told.since
                    val on = if (since == null) aside.told.from + 1 else maxOf(aside.at, since + 1)
                    val best = aside.positions[on]
                    val text = if (since == null || on == aside.told.from + 1) aside.told.text else written(aside.positions[on - 1], aside.positions.drop(on).take(LINE).map { it.move!! })
                    CoachBubble(text, verdict = MoveClass.BEST.takeIf { since != null }, eval = if (since == null) aside.told.eval else eval,
                        title = if (since != null) figured(best.san!!, !best.whiteToMove) + AnnotatedString(" is best") else AnnotatedString("Here is what could follow"))
                }
                aside?.asking == true -> CoachBubble(if (aside.hints > 1) "That is the move. Play it to see why." else if (aside.hints > 0) "Look at the marked piece. Where does it belong?" else "Find a better move for ${if (shown.whiteToMove) "White" else "Black"}.", title = AnnotatedString("Your turn"))
                failed -> CoachBubble(if (engineReady()) "The engine did not answer. Try another move, or resume the game." else "I need the engine to judge that. You can download it in the settings.", title = figured(shown.san!!, !shown.whiteToMove))
                aside != null -> CoachBubble(when {
                    verdict == null -> null // thinking: the ring on the board says so
                    aside.quiz != aside.at - 1 || !verdict.bad -> explained(advice, explained)
                    verdict == MoveClass.BLUNDER -> "That loses too much. Try something else."
                    else -> "There is still something better. Try again."
                }, verdict = verdict, title = title, eval = eval) { explained = !explained }
                move == null -> CoachBubble("The game starts here. Tap Next to go to the first key move.")
                else -> CoachBubble(explained(advice, explained), verdict = verdict, title = title, eval = eval) { explained = !explained }
            }
        },
        board = { ChessBoard(shown.fen, flipped, look, marks = marks, check = shown.check, legalMoves = shown.legalMoves,
            onPraise = { if (it == MoveClass.BRILLIANT) sounds.brilliant() }, onMove = { attempt(it) }) },
        below = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                StepAction(R.drawable.ic_previous, "Previous move") { playing = null; step(-1) }
                // It stays with the game: what is tried shows on the board only.
                MoveStrip(report.positions, index, { report.moves.getOrNull(it - 1)?.verdict }, Modifier.weight(1f)) { heading.value = null; goTo(it) }
                StepAction(R.drawable.ic_next, "Next move") { playing = null; step(1) }
            }
        },
        bottom = {
            Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val part = Modifier.weight(1f)
                val line = advice?.show.orEmpty().take(LINE)
                when {
                    aside?.told != null -> BarItem(R.drawable.ic_play, "Replay", part) {
                        val again = Told(aside.told.from, aside.told.since, aside.told.eval, aside.told.text) // another one, to start over
                        beside = aside.copy(at = again.from, told = again)
                        playing = again
                    }
                    aside?.asking == true -> BarItem(R.drawable.ic_explain, "Hint", part, enabled = aside.hints < 2 && evalOf(shown)?.best != null) { beside = aside.copy(hints = aside.hints + 1) }
                    verdict?.bad == true && line.isNotEmpty() -> BarItem(R.drawable.ic_turn, "Show", part) {
                        playOut(aside?.run { copy(positions = positions.take(at + 1)) } ?: Beside(index, listOf(shown)), line, null, played!!.after.eval, written(shown, line))
                    }
                    else -> BarItem(R.drawable.ic_explain, if (explained) "Less" else "Explain", part, enabled = advice != null) { explained = !explained }
                }
                // Where to find the move the Best button plays: before the move shown, or here while it is being asked for, or
                // on from the best move it played last.
                val here = aside?.asking == true || aside?.told?.best == true
                val from = if (here) aside!!.run { copy(positions = positions.take(at + 1)) } else aside?.run { copy(positions = positions.take(at)) } ?: Beside(index - 1, listOfNotNull(played?.position))
                val best = if (here) evalOf(shown)?.lines?.firstOrNull()
                    else played?.before?.lines?.firstOrNull()?.takeIf { aside?.told == null && !played.isBest && verdict != MoveClass.BOOK }
                BarItem(R.drawable.ic_best, "Best", part, enabled = best != null) {
                    val before = from.positions.last()
                    val idea = ideaOf(before, best!!)?.second
                    val why = if (idea != null && idea.weight > 0) "This ${idea.present}. " else ""
                    playOut(from, best.moves.take(LINE), aside?.told?.since ?: from.positions.lastIndex, best.eval, why + written(before, best.moves.take(LINE)))
                }
                BarItem(R.drawable.ic_retry, "Retry", part, enabled = if (aside == null) move != null else !aside.asking) {
                    heading.value = null
                    val told = aside?.told
                    val at = if (told == null) aside?.at?.minus(1) else if (told.best) told.from else told.from - 1
                    if (aside == null || at == null || at < 0) askAgain() else ask(aside.copy(at = at))
                }
                if (aside != null) PrimaryButton("Resume", Modifier.weight(2.2f)) { goTo(index) }
                else {
                    // While on the way to one, it is about the one after it.
                    val next = keyMoves.firstOrNull { it + 1 > (heading.value ?: index) }
                    PrimaryButton(if (next == null) "Finish" else "Next", Modifier.weight(2.2f)) {
                        if (next == null) { heading.value = null; show(null) } else heading.value = next + 1
                    }
                }
            }
        },
    )
}

private fun explained(advice: Advice?, more: Boolean) = advice?.text.orEmpty() + if (more) "\n\n" + advice?.more.orEmpty() else ""
