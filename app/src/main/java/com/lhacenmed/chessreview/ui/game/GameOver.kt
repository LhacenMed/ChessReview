package com.lhacenmed.chessreview.ui.game

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.OpenGame
import com.lhacenmed.chessreview.games.UNFINISHED
import com.lhacenmed.chessreview.review.GameReport
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.ui.analysis.engineReady
import com.lhacenmed.chessreview.ui.board.Badge
import com.lhacenmed.chessreview.ui.board.Ending
import com.lhacenmed.chessreview.ui.board.easeOut
import com.lhacenmed.chessreview.ui.board.mix
import com.lhacenmed.chessreview.ui.coach.CoachBubble
import com.lhacenmed.chessreview.ui.design.IconAction
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.color
import com.lhacenmed.chessreview.ui.design.look
import com.lhacenmed.chessreview.ui.design.palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the end of the game was for each king, by its square in the last position. */
fun endings(game: Game, fen: String): Map<Int, Ending> {
    if (game.ending == UNFINISHED) return emptyMap()
    val lost = when (game.ending) {
        "checkmated" -> Ending.MATED
        "resigned" -> Ending.RESIGNED
        "timeout" -> Ending.OUT_OF_TIME
        "abandoned" -> Ending.LEFT
        else -> Ending.LOST
    }
    return endings(fen, game.winner, lost)
}

/** The same for a position that ends the game by itself: mate, or a draw by the rules. */
fun endings(position: Explored): Map<Int, Ending> = position.gameOver?.let {
    endings(position.fen, when (it.result) { "1-0" -> 'w'; "0-1" -> 'b'; else -> null }, Ending.MATED)
}.orEmpty()

private fun endings(fen: String, winner: Char?, lost: Ending): Map<Int, Ending> {
    val board = parsePlacement(fen.substringBefore(' '))
    return listOf('w' to 'K', 'b' to 'k').associate { (side, king) ->
        board.indexOf(king) to (if (winner == null) Ending.DREW else if (winner == side) Ending.WON else lost)
    }
}

// Chess.com's words for how a game of standard chess ends; "lose", which says nothing, is left out.
private val ENDED_BY = mapOf(
    "checkmated" to "by Checkmate", "resigned" to "by Resignation", "timeout" to "on Time", "abandoned" to "by Abandonment",
    "agreed" to "by Agreement", "repetition" to "by Repetition", "stalemate" to "by Stalemate", "insufficient" to "by Insufficient Material",
    "50move" to "by 50-Move Rule", "timevsinsufficient" to "by Timeout vs Insufficient Material",
)

/** Who won, and how. own: whether the user was White; termination: what the PGN says of it ("Someone won by resignation"),
 *  for an ending there is no word for here. */
internal fun outcome(game: Game, own: Boolean?, termination: String?): Pair<String, String> {
    val title = when (game.winner) {
        null -> if (game.ending == UNFINISHED) "Unfinished" else "Draw"
        'w' -> if (own == true) "You Won!" else "White Won"
        else -> if (own == false) "You Won!" else "Black Won"
    }
    val how = ENDED_BY[game.ending] ?: termination?.let { Regex(""" (?:won|drawn)(?: -)? (.+)$""").find(it) }?.groupValues?.get(1).orEmpty()
    return title to how
}

/** The result of a game over its last position, while the engine takes a first look. own: whether the user was White,
 *  null if neither. */
@Composable
fun GameOver(open: OpenGame, own: Boolean?, close: () -> Unit, share: () -> Unit, review: () -> Unit) {
    val game = open.game!!
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0.85f) }
        val shown = remember { Animatable(0f) }
        val report = open.report ?: open.glance
        val ready = engineReady()
        val motion = MaterialTheme.motionScheme
        LaunchedEffect(Unit) { shown.animateTo(1f, motion.defaultSpatialSpec()) }
        val shape = RoundedCornerShape(10.dp)
        Column(Modifier.padding(horizontal = 12.dp).widthIn(max = 480.dp).graphicsLayer { alpha = shown.value.coerceIn(0f, 1f); scaleX = mix(0.92f, 1f, shown.value); scaleY = scaleX }
            .clip(shape).background(palette.top).border(1.dp, palette.hairline, shape).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().background(palette.bottom).height(74.dp).padding(4.dp)) {
                IconAction(R.drawable.ic_share, "Share Game", Modifier.align(Alignment.TopStart), onClick = share)
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    val (title, how) = outcome(game, own, open.parsed?.headers?.get("Termination"))
                    Text(title, style = Type.title.copy(fontSize = 21.sp), color = palette.textPrimary)
                    if (how.isNotEmpty()) Text(how, style = Type.strong.copy(fontSize = 14.sp), color = palette.textSecondary)
                }
                IconAction(R.drawable.ic_close, "Close", Modifier.align(Alignment.TopEnd), onClick = close)
            }
            Box(Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 104.dp), Alignment.BottomCenter) {
                CoachBubble(open.error ?: report?.summary ?: if (ready) "Calculating best lines…" else "Download the engine to see how this game was played: tap Game Review.", Modifier.padding(horizontal = 4.dp))
            }
            Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(ready && report == null && open.error == null, enter = EnterTransition.None, exit = fadeOut(motion.fastEffectsSpec())) { Searching() }
                if (report != null) Found(report, own)
            }
            PrimaryButton("Game Review", Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 22.dp).fillMaxWidth(), onClick = review)
        }
    }
}

private val KINDS = listOf(MoveClass.EXCELLENT, MoveClass.BEST, MoveClass.GREAT, MoveClass.BRILLIANT, MoveClass.BLUNDER, MoveClass.BOOK, MoveClass.GOOD)

/** The kinds of moves going by, three at a time, while the engine looks for them. */
@Composable
private fun Searching() {
    var at by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(120); at++ } }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, Arrangement.SpaceEvenly) {
        for (i in 0..2) Badge(KINDS[(at + i) % KINDS.size], 25.dp)
    }
}

private val TOLD = listOf(MoveClass.BRILLIANT, MoveClass.GREAT, MoveClass.BEST, MoveClass.EXCELLENT, MoveClass.MISS, MoveClass.GOOD,
    MoveClass.BOOK, MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.BLUNDER)

/** How often the user, or else both players, made the best three kinds of moves there were, one after the other. */
@Composable
private fun Found(report: GameReport, own: Boolean?) {
    val sides = if (own == null) listOf(report.white, report.black) else listOf(if (own) report.white else report.black)
    val counts = remember(report) { TOLD.map { kind -> kind to sides.sumOf { it.counts[kind] ?: 0 } }.filter { it.second > 0 }.take(3) }
    Row(Modifier.fillMaxWidth()) {
        counts.forEachIndexed { i, (kind, count) -> Box(Modifier.weight(1f), Alignment.Center) { Count(kind, count, 300 + i * 190) } }
    }
}

/** A kind and its count, which pop up after `wait` ms. */
@Composable
private fun Count(kind: MoveClass, count: Int, wait: Int) {
    val time = remember { Animatable(0f) } // ms since it came up
    val size = remember { Animatable(0.4f) }
    val pop = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        delay(wait.toLong())
        launch { size.animateTo(1f, pop) }
        time.animateTo(900f, tween(900, easing = LinearEasing)) // the clock of what goes with it
    }
    val t = time.value
    fun part(from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
    val color = kind.look.color
    Column(Modifier.graphicsLayer { alpha = part(0f, 50f) }.clearAndSetSemantics { contentDescription = "$count ${kind.title}" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(kind, 25.dp, Modifier.drawBehind {
                val spread = part(230f, 900f)
                if (spread > 0) drawCircle(color.copy(alpha = 0.35f * (1 - spread)), this.size.width * mix(0.5f, 1.05f, easeOut(spread)))
            }.drawWithContent {
                drawContent()
                if (kind == MoveClass.GREAT || kind == MoveClass.BRILLIANT) for ((x, y) in STARS)
                    drawStar(center + Offset(x, y) * this.size.width, this.size.width * 0.17f, part(90f, 200f) * (1 - part(450f, 800f)))
            }.graphicsLayer { scaleX = size.value; scaleY = size.value })
            Text("${maxOf(1, (count * part(0f, 450f)).toInt())}", style = Type.score, color = color, modifier = Modifier.padding(start = 8.dp))
        }
        Text(kind.title, style = Type.strong.copy(fontSize = 13.sp), color = color, modifier = Modifier.padding(top = 3.dp).graphicsLayer { alpha = part(150f, 280f) })
    }
}

private val STARS = listOf(-0.6f to -0.35f, 0.55f to -0.5f, -0.15f to 0.6f)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStar(at: Offset, size: Float, alpha: Float) {
    if (alpha <= 0) return
    drawPath(Path().apply {
        moveTo(at.x, at.y - size)
        quadraticTo(at.x, at.y, at.x + size, at.y)
        quadraticTo(at.x, at.y, at.x, at.y + size)
        quadraticTo(at.x, at.y, at.x - size, at.y)
        quadraticTo(at.x, at.y, at.x, at.y - size)
    }, Color.White, alpha)
}

private const val TAKEN = "PBNRQ"
private val WORTH = listOf(1, 3, 3, 5, 9)

/** What a side has lost since `start`, as its FEN letters, the cheapest first. A pawn that was promoted is not lost. */
internal fun lost(start: String, now: String, white: Boolean): List<Char> {
    val letters = TAKEN.map { if (white) it else it.lowercaseChar() }
    val gone = letters.map { letter -> start.substringBefore(' ').count { it == letter } - now.substringBefore(' ').count { it == letter } }
    val promoted = gone.drop(1).sumOf { maxOf(0, -it) }
    return letters.flatMapIndexed { i, letter -> List(maxOf(0, gone[i] - if (i == 0) promoted else 0)) { letter } }
}

/** How much more a side has on the board than the other, in pawns. */
internal fun lead(fen: String, white: Boolean): Int = fen.substringBefore(' ').sumOf { letter ->
    val worth = TAKEN.indexOf(letter.uppercaseChar()).let { if (it < 0) 0 else WORTH[it] }
    if (letter.isUpperCase() == white) worth else -worth
}
