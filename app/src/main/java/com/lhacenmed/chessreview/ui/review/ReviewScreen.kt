package com.lhacenmed.chessreview.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.OpenGame
import com.lhacenmed.chessreview.games.Player
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.review.GameReport
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.Skill
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.settings.strength
import com.lhacenmed.chessreview.sound.Sound
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.ui.analysis.EngineDownload
import com.lhacenmed.chessreview.ui.analysis.engineReady
import com.lhacenmed.chessreview.ui.board.Badge
import com.lhacenmed.chessreview.ui.board.BoardLayout
import com.lhacenmed.chessreview.ui.board.BoardSpace
import com.lhacenmed.chessreview.ui.board.ChessBoard
import com.lhacenmed.chessreview.ui.board.Marks
import com.lhacenmed.chessreview.ui.board.moveTint
import com.lhacenmed.chessreview.ui.coach.CoachBubble
import com.lhacenmed.chessreview.ui.coach.MARK
import com.lhacenmed.chessreview.ui.design.Backdrop
import com.lhacenmed.chessreview.ui.design.Barred
import com.lhacenmed.chessreview.ui.design.Beaten
import com.lhacenmed.chessreview.ui.design.BlackSide
import com.lhacenmed.chessreview.ui.design.Corners
import com.lhacenmed.chessreview.ui.design.Divider
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.IconAction
import com.lhacenmed.chessreview.ui.design.Ink
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.SecondaryButton
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.WhiteSide
import com.lhacenmed.chessreview.ui.design.color
import com.lhacenmed.chessreview.ui.design.look
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.game.Loading
import com.lhacenmed.chessreview.ui.game.share
import com.lhacenmed.chessreview.ui.player.Avatar
import com.lhacenmed.chessreview.ui.player.Flair
import com.lhacenmed.chessreview.ui.player.MemberBadge
import com.lhacenmed.chessreview.ui.player.rememberPlayer
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What a review needs from the app around it. */
class ReviewActions(
    val back: () -> Unit, val allGames: () -> Unit, val openSettings: () -> Unit,
    val review: (again: Boolean) -> Unit, val stop: () -> Unit, // see Reviews
    /** Opens the analysis board at a position of the game, or at the end of moves tried from there. */
    val analyse: (index: Int, flipped: Boolean, tried: List<Explored>) -> Unit,
    val evaluate: suspend (Explored) -> PositionEval, val warmUp: suspend () -> Unit, val release: () -> Unit,
    val say: (String) -> Unit, val quiet: () -> Unit,
    val openPlayer: (String) -> Unit, // their profile
)

/** A game's review: the engine going over it, then the report, then the moves one by one. index: the position the moves
 *  are at, also while the report shows; goTo: changes it. */
@Composable
fun ReviewScreen(open: OpenGame, index: Int, goTo: (Int) -> Unit, settings: Settings, library: Library, sounds: Sounds, actions: ReviewActions) {
    val game = open.game
    val parsed = open.parsed
    if (game == null || parsed == null) return Loading(open.error, actions.back)
    var moves by rememberSaveable(open.url) { mutableStateOf(false) } // they show, not the report
    val report = open.report
    // Black is at the bottom in a game of theirs, or one that is reviewed for them; unless the board was turned since.
    val side = settings.reviewedSide(game)
    var turned by rememberSaveable(open.url) { mutableStateOf<String?>(null) } // the side it was turned for
    val flipped = ((game.sideOf(settings.account) ?: side) == false) != (turned == "$side")
    val heading = remember(open.url) { mutableStateOf<Int?>(null) } // the position the moves are being played on to
    LaunchedEffect(open.url, settings.depth) { actions.review(false) } // again when the strength was changed
    DisposableEffect(Unit) { onDispose { actions.release() } }
    // The board goes through the game as the engine does: `at` is the position it is at, one after the other.
    val last = parsed.positions.lastIndex
    var watched by remember(open.url) { mutableStateOf(false) } // the engine was seen at work, just now on this screen
    var at by remember(open.url) { mutableIntStateOf(0) }
    var done by remember(open.url) { mutableFloatStateOf(0f) }
    var landed by remember(open.url) { mutableStateOf(false) } // the last move too
    if (open.progress != null) {
        if (!watched) { watched = true; at = 0 }
        landed = false
        done = open.progress
    } else if (open.stopped != null) watched = false
    val goal = if (!watched) at else open.progress?.let { (it * (last + 1)).roundToInt() - 1 }?.coerceIn(0, last) ?: last
    val finished = open.progress == null
    LaunchedEffect(goal, finished) {
        if (at > goal) at = goal
        val pause = if (finished) minOf(STEP, CATCH_UP / maxOf(1, goal - at)) else STEP
        while (at < goal) { at++; delay(pause) }
        if (finished && watched) { delay(LANDING); landed = true }
    }
    val analysing = report == null || !finished || open.error != null || watched && !landed
    var fresh by remember(open.url) { mutableStateOf(false) } // the report comes right after the analysis
    LaunchedEffect(analysing, report) {
        if (analysing) { fresh = true; return@LaunchedEffect }
        if (watched && done > 0.99f) sounds.play(Sound.PROMOTE)
        watched = false
        withContext(Dispatchers.Default) { report!!.moves.forEach { it.advice } } // ready before its move is reached
    }

    val motion = MaterialTheme.motionScheme
    Backdrop {
        AnimatedContent(if (analysing) 0 else if (!moves) 1 else 2, label = "review", transitionSpec = {
            // The report pushes the board out, under a title that stays.
            if (initialState == 0 && targetState == 1) EnterTransition.None togetherWith slideOutHorizontally(motion.defaultSpatialSpec()) { -it } using null
            else fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec()) using null
        }) { stage ->
            when {
                stage == 0 || report == null -> Analysing(open, parsed.positions, at, done, flipped, settings, actions, leaving = transition.targetState == EnterExitState.PostExit)
                stage == 1 -> {
                    val drawn = remember { Animatable(if (fresh) 0f else 1f) }
                    LaunchedEffect(Unit) { drawn.animateTo(1f, spring(Spring.DampingRatioNoBouncy, GRAPH)) }
                    val push = if (remember { fresh }) Modifier.animateEnterExit(slideInHorizontally(motion.defaultSpatialSpec()) { it }, ExitTransition.None) else Modifier
                    LaunchedEffect(Unit) { fresh = false }
                    Summary(open, report, index, flipped, settings, library, actions, push, { drawn.value }, { heading.value = null; goTo(it); moves = true }) { goTo(it - 1); heading.value = it; moves = true }
                }
                else -> ReviewBoard(open, report, side, flipped, { turned = if (turned == "$side") null else "$side" }, settings, sounds, actions, index.coerceIn(0, report.positions.lastIndex), heading) { if (it == null) moves = false else goTo(it) }
            }
        }
    }
}

// In milliseconds.
private const val STEP = 45L // from one move to the next while the board is behind the engine
private const val CATCH_UP = 600L // at most, once the engine is done
private const val LANDING = 300L // for the last piece to get there
private const val GRAPH = 15f // the stiffness of the spring that draws the graph: it takes a second and a half
private const val QUOTE_AFTER = 500L // from coming in

/** What the coach says while the engine works: one of these, MARK standing for the mark of the kind of move. */
private val QUOTES = listOf(
    MoveClass.BRILLIANT to "A Brilliant move $MARK is when you find a great sacrifice.",
    MoveClass.GREAT to "A Great move $MARK is when you find the only good move in the position.",
    MoveClass.TRICKY to "A Tricky move $MARK is when you set a problem that is easy to get wrong.",
    MoveClass.BEST to "A Best move $MARK is when you find the engine's top choice.",
    MoveClass.EXCELLENT to "An Excellent move $MARK is when you play almost as well as the engine.",
    MoveClass.GOOD to "A Good move $MARK is a decent move, though there was something better.",
    MoveClass.BOOK to "A Book move $MARK is when you follow a known opening.",
    MoveClass.INACCURACY to "An Inaccuracy $MARK is a small slip. They add up!",
    MoveClass.MISTAKE to "A Mistake $MARK is when you make your position clearly worse.",
    MoveClass.MISS to "A Miss $MARK is when you let a good chance go by.",
    MoveClass.BLUNDER to "A Blunder $MARK is when you lose a piece, or the game. It happens to everyone!",
    MoveClass.FORCED to "A Forced move $MARK is when there is only one legal move.",
)

/** The engine at work: the game going by on the board, and how far it is. leaving: the report's own title is there. */
@Composable
private fun Analysing(open: OpenGame, positions: List<Explored>, at: Int, done: Float, flipped: Boolean, settings: Settings, actions: ReviewActions, leaving: Boolean) {
    // Left, a review goes on for the next time; but one that was to replace another is stopped, and that shows again.
    fun leave() = if (open.report != null) actions.stop() else actions.back()
    BackHandler(enabled = !leaving, onBack = ::leave)
    if (open.error != null) return Screen {
        TopBar("Game Review", ::leave) { IconAction(R.drawable.ic_settings, "Review settings", onClick = actions.openSettings) }
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            CoachBubble(open.error, Modifier.widthIn(max = 560.dp))
            PrimaryButton("Try Again", Modifier.padding(8.dp, 24.dp).widthIn(max = 560.dp).fillMaxWidth(), onClick = { actions.review(true) })
        }
    }
    val position = positions[at]
    val look = rememberBoardLook(settings)
    val quote = rememberSaveable(open.url) { QUOTES.indices.random() }
    var speaking by rememberSaveable(open.url) { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(QUOTE_AFTER); speaking = true }
    BoardLayout(BoardSpace.COACH,
        top = {
            if (leaving) Spacer(Modifier.height(56.dp))
            else TopBar("Game Review", ::leave) {
                IconAction(R.drawable.ic_analysis, "Analysis board") { actions.analyse(0, flipped, emptyList()) }
                IconAction(R.drawable.ic_settings, "Review settings", onClick = actions.openSettings)
            }
        },
        note = { QUOTES[quote].let { (kind, text) -> CoachBubble(text.takeIf { speaking }, verdict = kind) } },
        board = { ChessBoard(position.fen, flipped, look, marks = Marks(if (settings.highlightLastMove) moveTint(position.move, null, look.theme) else emptyMap()), check = position.check) },
        below = {},
        bottom = {
            if (engineReady()) Progress(done) { actions.stop(); if (open.report == null) actions.back() }
            else EngineDownload(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) // the review goes on by itself after it
        },
    )
}

@Composable
private fun Progress(done: Float, cancel: () -> Unit) {
    // The last bit is for the report; critically damped, it follows what comes in without ever going back.
    val shown by animateFloatAsState(minOf(done, 0.99f), spring(Spring.DampingRatioNoBouncy, 160f, 0.0005f), label = "progress")
    val percent = (shown * 100).roundToInt()
    val tint = if (palette.light) Color.Black else Color.White
    val shape = Corners.large
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 2.5.dp, bottom = 16.dp).fillMaxWidth().clip(shape).background(tint.copy(alpha = 0.075f))
        .drawBehind { drawRect(tint.copy(alpha = 0.1f), size = Size(size.width, 1.dp.toPx())) }.padding(horizontal = 16.dp)) {
        Box(Modifier.fillMaxWidth().height(37.dp)) {
            Text("$percent%", style = Type.strong, color = palette.textPrimary, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.4.dp))
            Text("Cancel", style = Type.strong, color = palette.textSecondary, modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 3.dp)
                .clip(Corners.small).clickable(role = Role.Button, onClick = cancel).padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Box(Modifier.fillMaxWidth().height(24.dp).clip(Corners.small).background(tint.copy(alpha = 0.1f))
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f) }) {
            Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(if (palette.light) Green else Color.White))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Summary(open: OpenGame, report: GameReport, index: Int, flipped: Boolean, settings: Settings, library: Library, actions: ReviewActions,
                    body: Modifier, drawn: () -> Float, goTo: (Int) -> Unit, playTo: (Int) -> Unit) = Screen(underTop = true) {
    val game = open.game!!
    val context = LocalContext.current
    fun frame(side: Char) = if (game.winner == side) Green else Beaten // who won
    var all by rememberSaveable { mutableStateOf(true) }
    val scroll = rememberScrollState()
    Barred({ scroll.value > 0 }, Modifier.weight(1f), bar = {
        TopBar("Game Review", actions.back) {
            IconAction(R.drawable.ic_analysis, "Analysis board") { actions.analyse(0, flipped, emptyList()) }
            IconAction(R.drawable.ic_settings, "Review settings", onClick = actions.openSettings)
        }
    }) { room ->
        Column(body.fillMaxSize().verticalScroll(scroll).padding(room), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 600.dp).padding(horizontal = 12.dp).padding(bottom = 16.dp)) {
                CoachBubble(report.summary, Modifier.padding(top = 4.dp), margin = 0.dp)
                EvalGraph(report, Modifier.padding(top = 16.dp), drawn, goTo)
                Sides({ Name(library, game, game.white, actions.openPlayer) }, { Name(library, game, game.black, actions.openPlayer) }, top = 14)
                Sides({ Portrait(library, game, game.white, frame('w'), actions.openPlayer) }, { Portrait(library, game, game.black, frame('b'), actions.openPlayer) }, "Players", top = 6)
                Sides({ Figure("%.1f".format(report.white.accuracy), true) }, { Figure("%.1f".format(report.black.accuracy), false) }, "Accuracy", top = 12)
                Divider(Modifier.padding(vertical = 14.dp))
                for (verdict in MoveClass.entries) {
                    val counts = listOf(report.white, report.black).map { it.counts[verdict] ?: 0 }
                    if ((!all || verdict == MoveClass.FORCED) && counts.sum() == 0) continue
                    @Composable
                    fun Count(white: Boolean) {
                        val count = counts[if (white) 0 else 1]
                        val first = report.moves.indexOfFirst { it.verdict == verdict && it.played.white == white }
                        Text("$count", style = Type.score, color = verdict.look.color, textAlign = TextAlign.Center,
                            modifier = Modifier.clip(Corners.medium).clickable(first >= 0, "Show the first", Role.Button) { playTo(first + 1) }
                                .widthIn(min = 72.dp).padding(vertical = 7.dp))
                    }
                    Sides({ Count(true) }, { Count(false) }, verdict.title) { Badge(verdict, 26.dp) }
                }
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    IconAction(if (all) R.drawable.ic_up else R.drawable.ic_down, if (all) "Show only what was played" else "Show all") { all = !all }
                }
                Divider(Modifier.padding(bottom = 14.dp))
                Sides({ Figure("${report.white.rating}", true) }, { Figure("${report.black.rating}", false) }, "Game Rating")
                for (skill in Skill.entries) {
                    Sides({ SkillMark(report.white.phases[skill]) }, { SkillMark(report.black.phases[skill]) }, skill.title, top = 12)
                }
                report.opening?.let { Text(it, style = Type.caption, color = palette.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) }
                Text("Reviewed at strength ${strength(open.depth ?: settings.depth)}", style = Type.caption, color = palette.textMuted, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                if (open.depth != settings.depth) SecondaryButton("Review at ${strength(settings.depth)}", Modifier.padding(top = 12.dp).fillMaxWidth()) { actions.review(true) }
                Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
                    SecondaryButton("Share", Modifier.weight(1f)) {
                        share(context, "${game.white} (${"%.1f".format(report.white.accuracy)}) vs ${game.black} (${"%.1f".format(report.black.accuracy)})${if (game.imported) "" else ": ${game.url}"}")
                    }
                    SecondaryButton("All Games", Modifier.weight(1f), onClick = actions.allGames)
                }
            }
        }
    }
    val begun = index in 1 until report.positions.lastIndex
    PrimaryButton(if (begun) "Continue Review" else "Start Review", body.align(Alignment.CenterHorizontally).widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) { goTo(if (begun) index else 1) }
}

/** A row of the report: what it is, White's and Black's, and a mark between them. */
@Composable
private fun Sides(white: @Composable () -> Unit, black: @Composable () -> Unit, title: String = "", top: Int = 0, mark: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = top.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Type.strong, color = palette.textPrimary, modifier = Modifier.weight(0.9f))
        Box(Modifier.weight(1f), Alignment.Center) { white() }
        Box(Modifier.width(26.dp), Alignment.Center) { mark() }
        Box(Modifier.weight(1f), Alignment.Center) { black() }
    }
}

@Composable
private fun Name(library: Library, game: Game, name: String, open: (String) -> Unit) {
    val player = rememberPlayer(library, name, game)
    Row(Modifier.profile(player, open), verticalAlignment = Alignment.CenterVertically) {
        MemberBadge(player, Modifier.padding(end = 4.dp))
        Text(name, style = Type.strong, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Flair(player)
    }
}

@Composable
private fun Portrait(library: Library, game: Game, name: String, frame: Color, open: (String) -> Unit) {
    val player = rememberPlayer(library, name, game)
    Box(Modifier.clip(Corners.large).profile(player, open).background(frame).padding(4.dp)) { Avatar(player?.avatar, 72.dp) }
}

/** Leads to the player's profile, as tapping a player does on chess.com: only for someone there is one of. */
private fun Modifier.profile(player: Player?, open: (String) -> Unit) =
    if (player == null) this else clickable(onClickLabel = "Profile") { open(player.username) }

@Composable
private fun Figure(text: String, white: Boolean) {
    Text(text, style = Type.score, color = if (white) Ink else Color.White, textAlign = TextAlign.Center, maxLines = 1,
        modifier = Modifier.width(90.dp).clip(Corners.small).background(if (white) WhiteSide else BlackSide)
            .then(if (white && palette.light) Modifier.border(1.dp, palette.hairline, Corners.small) else Modifier).padding(vertical = 12.dp))
}

@Composable
private fun SkillMark(verdict: MoveClass?) {
    if (verdict != null) Badge(verdict, 26.dp) else Text("–", style = Type.score, color = palette.textMuted)
}

/** White's height in the graph: a pawn is a twelfth of it, and only mate reaches the edge. */
private fun height(eval: Eval): Float =
    if (eval.mate != null) (if (eval.whiteAhead) 1f else 0f) else (0.5f + 0.0855f * eval.cp / 100f).coerceIn(0.085f, 0.915f)

/** How the evaluation went, with the notable moves marked. drawn: how much of it there is yet, from the left. A tap goes to the move there. */
@Composable
fun EvalGraph(report: GameReport, modifier: Modifier = Modifier, drawn: () -> Float = { 1f }, goTo: (Int) -> Unit) {
    val heights = remember(report) { report.evals.map { height(it.eval) } }
    val lastBook = remember(report) { report.moves.indexOfLast { it.verdict == MoveClass.BOOK } }
    Canvas(modifier.fillMaxWidth().height(74.dp).clip(Corners.medium).background(BlackSide)
        .semantics { contentDescription = "Evaluation graph. ${report.summary}" }
        .pointerInput(report) { detectTapGestures { goTo((it.x / size.width * heights.lastIndex + 0.5f).toInt().coerceIn(0, heights.lastIndex)) } }) {
        val step = size.width / maxOf(1, heights.lastIndex)
        fun at(i: Int) = Offset(i * step, size.height * (1 - heights[i]))
        val area = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, at(0).y)
            for (i in 1..heights.lastIndex) { // level at every move, so the curve never goes past one
                val (a, b) = at(i - 1) to at(i)
                cubicTo(a.x + step / 2, a.y, b.x - step / 2, b.y, b.x, b.y)
            }
            lineTo(size.width, size.height)
            close()
        }
        val right = size.width * drawn()
        clipRect(right = right) { drawPath(area, WhiteSide) }
        drawRect(Color(0x80898784), Offset(0f, size.height / 2), Size(size.width, 1.dp.toPx()))
        clipRect(right = right) {
            report.moves.forEachIndexed { i, move ->
                if (i == lastBook || move.verdict.notable) drawCircle(move.verdict.look.color, 4.dp.toPx(), at(i + 1))
            }
        }
    }
}
