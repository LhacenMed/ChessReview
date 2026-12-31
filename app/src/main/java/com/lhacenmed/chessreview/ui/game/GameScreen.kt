package com.lhacenmed.chessreview.ui.game

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.moveNumber
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.OpenGame
import com.lhacenmed.chessreview.games.Player
import com.lhacenmed.chessreview.games.UNFINISHED
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.sound.Sound
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.ui.board.BoardLayout
import com.lhacenmed.chessreview.ui.board.BoardSpace
import com.lhacenmed.chessreview.ui.board.ChessBoard
import com.lhacenmed.chessreview.ui.board.Marks
import com.lhacenmed.chessreview.ui.board.figured
import com.lhacenmed.chessreview.ui.board.moveTint
import com.lhacenmed.chessreview.ui.design.BarItem
import com.lhacenmed.chessreview.ui.design.Beaten
import com.lhacenmed.chessreview.ui.design.ControlBar
import com.lhacenmed.chessreview.ui.design.Corners
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Hint
import com.lhacenmed.chessreview.ui.design.IconAction
import com.lhacenmed.chessreview.ui.design.Menu
import com.lhacenmed.chessreview.ui.design.ReviewButton
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.home.TimeIcon
import com.lhacenmed.chessreview.ui.player.Avatar
import com.lhacenmed.chessreview.ui.player.Flag
import com.lhacenmed.chessreview.ui.player.Flair
import com.lhacenmed.chessreview.ui.player.MemberBadge
import com.lhacenmed.chessreview.ui.player.countryName
import com.lhacenmed.chessreview.ui.player.rememberPlayer
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.delay

/** How a game is shown once opened: its last position, who won, the result in a dialog, then its moves to go through. */
private enum class Stage { ARRIVED, ENDING, OVER, MOVES }

private const val RESULT_AFTER = 450L // the screen has slid in by then
private const val DIALOG_AFTER = 1720L // from the result on

/** A finished game to step through before it is reviewed. onTop: no other screen is over it; reviewed: the position
 *  its review is at, null before there is one; coming back from there the game is at it too. analyse: opens the analysis
 *  board at a position; glance: has the engine take a quick look, for the result to show; calm: it is not needed after all. */
@Composable
fun GameScreen(open: OpenGame, onTop: Boolean, reviewed: Int?, settings: Settings, library: Library, sounds: Sounds,
               back: () -> Unit, review: () -> Unit, analyse: (index: Int, flipped: Boolean) -> Unit, openSettings: () -> Unit,
               glance: () -> Unit, calm: () -> Unit, openPlayer: (String) -> Unit) {
    val game = open.game
    val parsed = open.parsed
    if (game == null || parsed == null) return Loading(open.error, back)
    val context = LocalContext.current
    val look = rememberBoardLook(settings)
    val last = parsed.positions.lastIndex
    var stage by rememberSaveable(open.url) { mutableStateOf(Stage.ARRIVED) }
    var index by rememberSaveable(open.url) { mutableIntStateOf(last) }
    var moved by rememberSaveable(open.url) { mutableStateOf(false) } // then what was taken shows in place of the ratings
    val own = game.sideOf(settings.account)
    var flipped by rememberSaveable(open.url) { mutableStateOf(own == false) }
    var menu by remember { mutableStateOf(false) }
    var followed by rememberSaveable(open.url) { mutableStateOf(reviewed) }
    if (reviewed != followed) { // before anything is shown, so that the board is there from the first frame on
        followed = reviewed
        if (reviewed != null) { index = reviewed.coerceIn(0, last); moved = true }
    }
    // Left from the result for the review, it is not at its end once back.
    var resultLeft by rememberSaveable(open.url) { mutableStateOf(false) }
    val returned = resultLeft && onTop
    if (returned) index = reviewed?.coerceIn(0, last) ?: 0
    SideEffect { if (returned) { resultLeft = false; if (index == 0) sounds.play(Sound.START) } }
    val position = parsed.positions[index]
    LaunchedEffect(open.url, stage) { // by stage, for the user to be able to end it
        if (stage != Stage.MOVES) glance() // at once: it is to be ready with the dialog
        when (stage) {
            Stage.ARRIVED -> { delay(RESULT_AFTER); stage = Stage.ENDING }
            Stage.ENDING -> { sounds.play(Sound.END); delay(DIALOG_AFTER); stage = Stage.OVER }
            else -> {}
        }
    }
    DisposableEffect(Unit) { onDispose { calm() } }
    fun goTo(to: Int) {
        if (to !in parsed.positions.indices) return
        if (to != index) sounds.step(parsed.positions, to, finished = true)
        stage = Stage.MOVES
        moved = true
        index = to
    }
    /** From the result to the game's start, for going through its moves. */
    fun toStart() {
        stage = Stage.MOVES
        index = 0
        sounds.play(Sound.START)
    }
    fun startReview() {
        if (stage != Stage.MOVES) resultLeft = true
        stage = Stage.MOVES
        review()
    }
    val ending = stage != Stage.MOVES
    fun leave() { if (ending) { toStart(); calm() } else back() }
    BackHandler(ending) { leave() }

    @Composable
    fun PlayerRow(white: Boolean) {
        val name = if (white) game.white else game.black
        val player = rememberPlayer(library, name, game)
        PlayerBar(player, name, if (white) game.whiteRating else game.blackRating, parsed.clock(white, index), white, dim = position.whiteToMove != white, open = openPlayer,
            result = if (index == last && stage != Stage.ARRIVED && game.ending != UNFINISHED) Result.of(game.winner, white) else null) {
            if (moved) Taken(lost(parsed.positions[0].fen, position.fen, !white), lead(position.fen, white))
            else if ((if (white) game.whiteRating else game.blackRating) > 0) Rating(game.timeClass, if (white) game.whiteRating else game.blackRating, open.ratingChanges.let { if (white) it.first else it.second }, ending)
        }
    }
    BoardLayout(BoardSpace.PLAYERS,
        top = {
            TopBar(null, { leave() }) { IconAction(R.drawable.ic_analysis, "Analysis board") { stage = Stage.MOVES; analyse(index, flipped) } }
            GameStrip(parsed.positions, index) { goTo(it) }
        },
        note = { PlayerRow(white = flipped) },
        board = { ChessBoard(position.fen, flipped, look, marks = Marks(if (settings.highlightLastMove) moveTint(position.move, null, look.theme) else emptyMap(),
            endings = if (index == last && stage != Stage.ARRIVED) endings(game, position.fen) else emptyMap()), check = position.check) },
        below = { PlayerRow(white = !flipped) },
        bottom = {
            ControlBar(Modifier.padding(horizontal = 8.dp)) {
                BarItem(R.drawable.ic_options, "Options") { stage = Stage.MOVES; menu = true }
                Box(contentAlignment = Alignment.Center) { ReviewButton(56.dp, 25.dp, 10.dp, ::startReview) }
                BarItem(R.drawable.ic_previous, "Back", repeats = true) { goTo(index - 1) }
                BarItem(R.drawable.ic_next, "Forward", repeats = true) { goTo(index + 1) }
            }
        },
    )
    if (stage == Stage.OVER) GameOver(open, own, ::leave, { share(context, "${game.white} vs ${game.black}: ${game.url}") }, ::startReview)
    if (menu) Menu({ menu = false }, listOf(
        "Game Review" to ::startReview,
        "Analyse This Position" to { analyse(index, flipped) },
        "Share Game" to { share(context, "${game.white} vs ${game.black}: ${game.url}") },
        "Export PGN" to { share(context, open.pgn) },
        "Flip Board" to { flipped = !flipped },
        "Settings" to openSettings,
    ))
}

fun share(context: Context, text: String) {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}

@Composable
fun Loading(error: String?, back: () -> Unit) = Screen {
    TopBar(null, back)
    if (error != null) Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Text(error, style = Type.body, color = palette.textSecondary, textAlign = TextAlign.Center)
    }
}

/** The game's moves in a row under its name, kept around the one shown. */
@Composable
internal fun GameStrip(line: List<Explored>, index: Int, goTo: (Int) -> Unit) {
    // Each move has a cell; -i is the number before move i.
    val cells = remember(line) { (1..line.lastIndex).flatMap { i -> if (i == 1 || line[i - 1].whiteToMove) listOf(-i, i) else listOf(i) } }
    val list = rememberLazyListState(maxOf(0, cells.indexOf(index)))
    var placed by remember { mutableStateOf(false) }
    val roll = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(index, cells) {
        val cell = maxOf(0, cells.indexOf(index))
        fun off() = list.layoutInfo.run { visibleItemsInfo.firstOrNull { it.index == cell }?.let { it.offset + it.size / 2f - (viewportStartOffset + viewportEndOffset) / 2f } }
        if (off() == null) if (placed) list.animateScrollToItem(cell) else list.scrollToItem(cell)
        val off = off() ?: return@LaunchedEffect
        if (placed) list.animateScrollBy(off, roll) else list.scrollBy(off)
        placed = true
    }
    LazyRow(Modifier.fillMaxWidth().height(28.dp), list, verticalAlignment = Alignment.CenterVertically) {
        items(cells.size) { at ->
            val i = cells[at]
            if (i < 0) Text("${moveNumber(line[-i - 1])}" + if (line[-i - 1].whiteToMove) "." else "…", style = Type.body,
                color = palette.textPrimary.copy(alpha = 0.42f), modifier = Modifier.padding(start = if (at == 0) 26.3.dp else 24.1.dp, end = 7.2.dp))
            else Text(figured(line[i].san ?: "…", line[i - 1].whiteToMove), style = Type.strong, color = palette.textPrimary.copy(alpha = 0.8f), maxLines = 1,
                modifier = Modifier.padding(start = 3.6.dp, end = if (at == cells.lastIndex) 1.3.dp else 3.6.dp).clip(Corners.small)
                    .background(if (i == index) palette.textPrimary.copy(alpha = 0.2f) else Color.Transparent).clickable { goTo(i) }.padding(horizontal = 8.dp, vertical = 0.7.dp))
        }
    }
}

/** GM and the like. */
@Composable
fun TitleBadge(title: String) = Text(title, style = Type.tiny, color = Color.White,
    modifier = Modifier.padding(end = 5.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF8A2C2C)).padding(horizontal = 4.dp, vertical = 1.dp))

/** How a game ended for one of its players. */
internal enum class Result(val said: String, val color: Color) {
    WON("WON", Green), LOST("LOST", Beaten), DREW("DRAW", Beaten);
    companion object {
        /** winner: 'w', 'b', or null for a draw. */
        fun of(winner: Char?, white: Boolean) = if (winner == null) DREW else if ((winner == 'w') == white) WON else LOST
    }
}

/** A player beside the board: who, how strong, and the time they had left, with how it ended for them before it once it has.
 *  below: what there is to say under that. */
@Composable
internal fun PlayerBar(player: Player?, name: String, rating: Int, clock: String?, white: Boolean, dim: Boolean, open: ((String) -> Unit)? = null, result: Result? = null,
                       below: @Composable () -> Unit) = BoxWithConstraints {
    val roomy = maxWidth > 300.dp // beside the board, the name comes first
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        // Who they are, with their profile behind it, as on chess.com: only for someone there is a profile of.
        val profile = if (player != null && open != null) Modifier.clip(Corners.small).clickable(onClickLabel = "Profile") { open(player.username) } else Modifier
        Box(profile) { Avatar(player?.avatar, 32.dp, corners = 0.dp) }
        Column(Modifier.weight(1f)) {
            Row(Modifier.height(18.4.dp).then(profile), verticalAlignment = Alignment.CenterVertically) { // as high before the flag has loaded
                MemberBadge(player, Modifier.padding(end = 4.dp))
                player?.title?.let { TitleBadge(it) }
                Text(name, style = Type.strong, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (rating > 0) Text("($rating)", style = Type.body, color = palette.textMuted, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
                if (roomy) {
                    player?.country?.let { Hint(countryName(it)) { Flag(it) } }
                    if (result == null) Flair(player) // else the name needs the room
                }
            }
            Row(Modifier.height(18.4.dp), verticalAlignment = Alignment.CenterVertically) { below() }
        }
        Row(Modifier.height(34.dp).clip(Corners.small)) {
            val motion = MaterialTheme.motionScheme
            // It opens out of the clock, which gives it some of its room.
            val shown = remember { mutableStateOf(result) }
            if (result != null) shown.value = result // as it was, while it goes
            AnimatedVisibility(result != null, enter = expandHorizontally(motion.defaultSpatialSpec(), Alignment.Start) + fadeIn(motion.defaultEffectsSpec()),
                exit = shrinkHorizontally(motion.fastSpatialSpec(), Alignment.Start) + fadeOut(motion.fastEffectsSpec())) {
                shown.value?.let {
                    Box(Modifier.fillMaxHeight().background(it.color).padding(horizontal = if (roomy) 10.dp else 6.dp), Alignment.Center) {
                        Text(it.said, style = Type.label, color = Color.White, maxLines = 1)
                    }
                }
            }
            // Each side's own colour, all along; dimmed while it is the other's turn.
            val lit by animateFloatAsState(if (dim) 0.45f else 1f, motion.defaultEffectsSpec(), label = "turn")
            val width by animateDpAsState(if (!roomy) 72.dp else if (result != null) 64.dp else 106.dp, motion.defaultSpatialSpec(), label = "clock")
            val end by animateDpAsState(if (roomy && result == null) 22.dp else 12.dp, motion.defaultSpatialSpec(), label = "clock")
            if (clock != null) Box(Modifier.width(width).fillMaxHeight().graphicsLayer { alpha = lit }.background(if (white) Color.White else Color(0xFF1C1B19)).padding(end = end.coerceAtLeast(0.dp)), Alignment.CenterEnd) {
                Text(clock, style = Type.body, maxLines = 1, color = if (white) Color(0xFF2F2D2A) else Color.White)
            }
        }
    }
}

/** The rating the game left a player with, and how much it changed. counts: it goes there from the one before, point by point. */
@Composable
private fun Rating(timeClass: String, rating: Int, change: Int?, counts: Boolean) {
    var shown by remember(rating, change) { mutableIntStateOf(if (counts) rating - (change ?: 0) else rating) }
    LaunchedEffect(rating, change) {
        if (shown == rating) return@LaunchedEffect
        val step = minOf(45L, 1500L / abs(rating - shown))
        delay(RESULT_AFTER)
        while (shown != rating) { delay(step); shown += (rating - shown).sign }
    }
    TimeIcon(timeClass, 16.dp)
    Text("$shown", style = Type.strong, color = palette.textPrimary.copy(alpha = 0.86f), modifier = Modifier.padding(start = 4.dp))
    if (change != null && change != 0) Text("%+d".format(change), style = Type.strong, color = if (change > 0) Green else palette.textSecondary, modifier = Modifier.padding(start = 4.dp))
}

/** By kind, "pnbrq": the drawables for White and Black, and how far apart two in a pile stand. */
private val PILES = mapOf(
    'p' to Triple(R.drawable.taken_wp, R.drawable.taken_bp, 5.6.dp), 'n' to Triple(R.drawable.taken_wn, R.drawable.taken_bn, 5.6.dp),
    'b' to Triple(R.drawable.taken_wb, R.drawable.taken_bb, 6.3.dp), 'r' to Triple(R.drawable.taken_wr, R.drawable.taken_br, 6.3.dp),
    'q' to Triple(R.drawable.taken_wq, R.drawable.taken_bq, 6.3.dp),
)

/** The pieces a player has taken, each kind in a pile, and how far ahead that puts them. */
@Composable
private fun Taken(pieces: List<Char>, lead: Int) {
    Row(verticalAlignment = Alignment.Bottom) {
        pieces.forEachIndexed { i, piece ->
            val (white, black, apart) = PILES.getValue(piece.lowercaseChar())
            val covered = pieces.getOrNull(i + 1) == piece // in part, by the next one of its kind
            Image(painterResource(if (piece.isUpperCase()) white else black), null, Modifier
                .then(if (covered) Modifier.width(apart).wrapContentWidth(Alignment.Start, unbounded = true) else Modifier.padding(end = 3.1.dp)))
        }
    }
    if (lead > 0) Text("+$lead", style = Type.tiny, color = palette.textSecondary)
}
