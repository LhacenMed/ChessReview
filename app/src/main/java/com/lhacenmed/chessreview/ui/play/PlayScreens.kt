package com.lhacenmed.chessreview.ui.play

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.Tree
import com.lhacenmed.chessreview.chess.pgn
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.play.LEVELS
import com.lhacenmed.chessreview.play.Match
import com.lhacenmed.chessreview.play.MatchState
import com.lhacenmed.chessreview.play.Setup
import com.lhacenmed.chessreview.play.TIME_CONTROLS
import com.lhacenmed.chessreview.play.TimeControl
import com.lhacenmed.chessreview.play.clockText
import com.lhacenmed.chessreview.play.levelName
import com.lhacenmed.chessreview.review.Arrow
import com.lhacenmed.chessreview.review.ArrowKind
import com.lhacenmed.chessreview.review.Openings
import com.lhacenmed.chessreview.review.Played
import com.lhacenmed.chessreview.review.classify
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.over
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.sound.Sound
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.ui.analysis.EngineDownload
import com.lhacenmed.chessreview.ui.analysis.engineReady
import com.lhacenmed.chessreview.ui.board.BoardLayout
import com.lhacenmed.chessreview.ui.board.BoardSpace
import com.lhacenmed.chessreview.ui.board.ChessBoard
import com.lhacenmed.chessreview.ui.board.Ending
import com.lhacenmed.chessreview.ui.board.EvalColumn
import com.lhacenmed.chessreview.ui.board.Marks
import com.lhacenmed.chessreview.ui.board.drawPiece
import com.lhacenmed.chessreview.ui.board.moveTint
import com.lhacenmed.chessreview.ui.design.BarItem
import com.lhacenmed.chessreview.ui.design.ControlBar
import com.lhacenmed.chessreview.ui.design.Corners
import com.lhacenmed.chessreview.ui.design.Divider
import com.lhacenmed.chessreview.ui.design.Entry
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.IconAction
import com.lhacenmed.chessreview.ui.design.Menu
import com.lhacenmed.chessreview.ui.design.Page
import com.lhacenmed.chessreview.ui.design.Popup
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.ReplySquare
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.Section
import com.lhacenmed.chessreview.ui.design.StepAction
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.design.panel
import com.lhacenmed.chessreview.ui.game.GameStrip
import com.lhacenmed.chessreview.ui.game.PlayerBar
import com.lhacenmed.chessreview.ui.game.Result
import com.lhacenmed.chessreview.ui.game.endings
import com.lhacenmed.chessreview.ui.game.share
import com.lhacenmed.chessreview.ui.home.TimeIcon
import com.lhacenmed.chessreview.ui.settings.Change
import com.lhacenmed.chessreview.ui.settings.Toggle
import kotlinx.coroutines.delay

/** The ways to start a game, and the game against the engine still going on. */
@Composable
fun PlayHome(match: MatchState?, resume: () -> Unit, bots: () -> Unit, friend: () -> Unit) = Page("Play") {
    if (match != null && !match.over && match.setup.bot != null) Section("On the board") {
        Entry(R.drawable.ic_play, "Continue Game", "${match.setup.white} vs ${match.setup.black}", first = true, Green, resume)
    }
    Section("New Game") {
        Entry(R.drawable.ic_engine, "Play Bots", "Stockfish, from ${LEVELS.first()} to ${LEVELS.last()}", first = true, palette.icon, bots)
        Entry(R.drawable.ic_friend, "Play in Person", "Play with a friend offline", tint = palette.icon, onClick = friend)
    }
}

/** What there is to choose before a game against the engine, as chess.com's Bots has it: its level, then, behind Options,
 *  the time and the help, and beside that the side to play. */
@Composable
fun BotSetup(settings: Settings, change: Change, you: String, start: (Setup) -> Unit, back: () -> Unit) = Screen {
    var side by rememberSaveable { mutableStateOf('?') }
    var open by rememberSaveable { mutableStateOf(false) }
    val time = TimeControl.of(settings.botTime)
    val rating = LEVELS[settings.botLevel - 1]
    TopBar("Bots", back)
    Column(Modifier.padding(horizontal = 12.dp)) {
        Level(settings.botLevel) { level -> change { it.copy(botLevel = level) } }
    }
    @Composable
    fun Header() = Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(48.dp).panel().clickable(onClickLabel = if (open) "Close options" else "Options") { open = !open }.padding(horizontal = 12.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            if (time != null) TimeIcon("rapid", 22.dp) else Icon(painterResource(R.drawable.ic_options), null, Modifier.size(22.dp), tint = palette.icon)
            Text(time?.text ?: "Options", style = Type.strong, color = palette.textPrimary, modifier = Modifier.weight(1f))
            Icon(painterResource(if (open) R.drawable.ic_up else R.drawable.ic_down), null, Modifier.size(18.dp), tint = palette.icon)
        }
        Row(Modifier.padding(start = 8.dp), Arrangement.spacedBy(8.dp)) { // room for the ring of the chosen one
            SideTile('w', side == 'w') { side = 'w' }
            SideTile('?', side == '?') { side = '?' }
            SideTile('b', side == 'b') { side = 'b' }
        }
    }
    Column(Modifier.weight(1f)) {
        if (open) {
            Header()
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                TimeButton("No Timer", time == null, Modifier.fillMaxWidth()) { change { it.copy(botTime = "") } }
                for ((kind, options) in TIME_CONTROLS) {
                    Row(Modifier.padding(top = 16.dp, bottom = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        TimeIcon(kind.lowercase(), 18.dp)
                        Text(kind, style = Type.strong, color = palette.textPrimary)
                    }
                    TimeGrid(options, time) { chosen -> change { it.copy(botTime = chosen.id) } }
                }
                Column(Modifier.padding(top = 16.dp).panel()) { HelpToggles(settings, change) }
            }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                Text("Engine", style = Type.label, color = palette.textSecondary, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                EngineTile(settings.botLevel)
                EngineDownload(Modifier.padding(top = 20.dp))
            }
            Header()
        }
    }
    PrimaryButton("Play", Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), enabled = engineReady()) {
        val white = if (side == '?') listOf(true, false).random() else side == 'w'
        val bot = levelName(rating)
        start(Setup(if (white) you else bot, if (white) bot else you, if (white) 'b' else 'w', settings.botLevel, time = time))
    }
}

/** The engine's level, by its name and rating, on a slider. */
@Composable
private fun Level(level: Int, choose: (Int) -> Unit) {
    val rating = LEVELS[level - 1]
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(levelName(rating), style = Type.title, color = palette.textPrimary)
        Text("$rating", style = Type.body, color = palette.textSecondary, modifier = Modifier.padding(start = 8.dp))
    }
    Slider(level.toFloat(), { choose(it.toInt()) }, Modifier.padding(top = 4.dp), valueRange = 1f..LEVELS.size.toFloat(), steps = LEVELS.size - 2,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Green, inactiveTrackColor = palette.selected,
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
}

/** The engine, as a chip with its level on it. */
@Composable
private fun EngineTile(level: Int) = Box(Modifier.size(68.dp).clip(Corners.medium).background(palette.raised).border(2.dp, Green, Corners.medium), Alignment.Center) {
    Icon(painterResource(R.drawable.ic_engine), null, Modifier.size(64.dp), tint = palette.textPrimary)
    Text("$level", style = Type.heading, color = palette.textPrimary)
}

/** White, at random, or Black: chess.com's tiles, traced from its app, a king's lines on light or dark, or a question mark
 *  across both, the chosen one ringed. */
@Composable
private fun SideTile(side: Char, selected: Boolean, choose: () -> Unit) {
    val mark = painterResource(if (side == '?') R.drawable.ic_side_random else R.drawable.ic_side_king)
    Canvas(Modifier.size(40.dp).selectable(selected, role = Role.RadioButton, onClick = choose)
        .semantics { contentDescription = when (side) { 'w' -> "Play as White"; 'b' -> "Play as Black"; else -> "Random side" } }) {
        val unit = size.width / 120 // the tile is 120 of the screenshot's pixels across
        fun tile(light: Boolean) {
            drawRoundRect(if (light) TILE_LIGHT_EDGE else TILE_DARK_EDGE, cornerRadius = CornerRadius(11.5f * unit))
            drawRoundRect(if (light) TILE_LIGHT else TILE_DARK, Offset(5 * unit, 5 * unit), Size(110 * unit, 110 * unit), CornerRadius(6.5f * unit))
        }
        if (selected) drawRoundRect(Green, Offset(-10.5f * unit, -10.5f * unit), Size(141 * unit, 141 * unit), CornerRadius(21 * unit), style = Stroke(9 * unit))
        if (side == '?') {
            clipRect(right = size.width / 2) { tile(true) }
            clipRect(left = size.width / 2) { tile(false) }
        } else tile(side == 'w')
        with(mark) { draw(size) }
    }
}

// chess.com's side tiles.
private val TILE_LIGHT = Color(0xFFE7E6E5)
private val TILE_LIGHT_EDGE = Color(0xFFCFCECD)
private val TILE_DARK = Color(0xFF302E2B)
private val TILE_DARK_EDGE = Color(0xFF454340)

@Composable
private fun TimeButton(label: String, selected: Boolean, modifier: Modifier = Modifier, choose: () -> Unit) {
    Box(modifier.height(44.dp).clip(Corners.medium).background(palette.raised).then(if (selected) Modifier.border(2.dp, Green, Corners.medium) else Modifier)
        .selectable(selected, role = Role.RadioButton, onClick = choose), Alignment.Center) {
        Text(label, style = Type.strong, color = palette.textPrimary, maxLines = 1)
    }
}

/** Time controls three to a row. */
@Composable
private fun TimeGrid(options: List<TimeControl>, chosen: TimeControl?, choose: (TimeControl) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (row in options.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in row) TimeButton(option.text, option == chosen, Modifier.weight(1f)) { choose(option) }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** What the engine may show a player while they play it. */
@Composable
private fun ColumnScope.HelpToggles(settings: Settings, change: Change) {
    Toggle("Evaluation Bar", settings.playEvalBar) { on -> change { it.copy(playEvalBar = on) } }
    Toggle("Threat Arrows", settings.playThreats) { on -> change { it.copy(playThreats = on) } }
    Toggle("Suggestion Arrows", settings.playSuggestions) { on -> change { it.copy(playSuggestions = on) } }
    Toggle("Move Feedback", settings.playFeedback) { on -> change { it.copy(playFeedback = on) } }
    Toggle("Engine", settings.playEngine) { on -> change { it.copy(playEngine = on) } }
    Toggle("Hints", settings.playHints) { on -> change { it.copy(playHints = on) } }
    Toggle("Takebacks", settings.playTakebacks) { on -> change { it.copy(playTakebacks = on) } }
}

/** A game on this phone between two people, as chess.com's Play in Person sets it up. */
@Composable
fun FriendSetup(settings: Settings, change: Change, you: String, start: (Setup) -> Unit, back: () -> Unit) {
    val white = rememberTextFieldState(you)
    val black = rememberTextFieldState("Opponent")
    var timing by rememberSaveable { mutableStateOf(false) }
    val time = TimeControl.of(settings.friendTime)
    Page("Play in Person", back, foot = {
        PrimaryButton("Play", Modifier.fillMaxWidth().padding(12.dp)) {
            start(Setup(white.text.toString().trim().ifEmpty { "White" }, black.text.toString().trim().ifEmpty { "Black" }, rotates = settings.rotates, time = time))
        }
    }) {
        Text("Play with a friend offline", style = Type.body, color = palette.textSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        Box {
            Column {
                Field("White") { Name(white) }
                Field("Black") { Name(black) }
            }
            IconAction(R.drawable.ic_shuffle, "Swap sides", Modifier.align(Alignment.Center)) {
                val was = white.text.toString()
                white.setTextAndPlaceCursorAtEnd(black.text.toString())
                black.setTextAndPlaceCursorAtEnd(was)
            }
        }
        Field("Type") { Text("Standard", style = Type.strong, color = palette.textPrimary) }
        Field("Time Control", { timing = !timing }) { Text(time?.text ?: "No Timer", style = Type.strong, color = palette.textPrimary) }
        if (timing) Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            TimeGrid(FRIEND_TIMES, time) { chosen -> change { it.copy(friendTime = chosen.id) } }
            TimeButton("No Timer", time == null, Modifier.fillMaxWidth()) { change { it.copy(friendTime = "") } }
        }
        Toggle("Board Rotates", settings.rotates) { on -> change { it.copy(rotates = on) } }
    }
}

private val FRIEND_TIMES = listOf(TimeControl(30, 0), TimeControl(15, 10), TimeControl(10, 0), TimeControl(5, 5), TimeControl(3, 2), TimeControl(2, 1),
    TimeControl(5, 0), TimeControl(3, 0), TimeControl(1, 0))

/** A row of a setup: what it is, and its value at the end. */
@Composable
private fun Field(label: String, onClick: (() -> Unit)? = null, value: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Text(label, style = Type.body, color = palette.textSecondary)
        Spacer(Modifier.weight(1f))
        value()
    }
}

@Composable
private fun RowScope.Name(state: TextFieldState) =
    BasicTextField(state, Modifier.weight(1f).widthIn(max = 220.dp), textStyle = Type.strong.copy(color = palette.textPrimary, textAlign = TextAlign.End),
        lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(Green))

/** The game being played. analyse: puts it on the analysis board; save: keeps it with the analyses. */
@Composable
fun PlayScreen(state: MatchState?, match: Match, settings: Settings, change: Change, sounds: Sounds, analyse: (Tree, Int, Boolean) -> Unit,
               save: (Tree) -> Unit, back: () -> Unit) {
    if (state == null) return Screen { TopBar("Play", back) }
    val context = LocalContext.current
    val look = rememberBoardLook(settings)
    val setup = state.setup
    val bot = setup.bot != null
    val position = state.line[state.at]
    DisposableEffect(Unit) { match.setVisible(true); onDispose { match.setVisible(false) } }
    // Against the engine the person is at the bottom. Between two people the board turns to the side to move where it
    // rotates; else White stays at the bottom and the pieces turn for Black, who sits across the table.
    var turnedOver by rememberSaveable { mutableStateOf(false) }
    val flipped = turnedOver != when {
        bot -> setup.bot == 'w'
        setup.rotates -> !position.whiteToMove
        else -> false
    }
    val upsideDown = !bot && !setup.rotates && !position.whiteToMove
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) } // what is to be confirmed: "resign" or "leave"
    var options by remember { mutableStateOf(false) }
    var hints by remember(state.line.size) { mutableIntStateOf(0) } // 1: the piece to move, 2: where to as well
    var result by rememberSaveable(state.line.size, state.lost) { mutableStateOf(state.over) }
    LaunchedEffect(state.lost) { if (state.lost != null) sounds.play(Sound.END) }
    val now by produceState(match.clock(), state.since) { while (state.since != null) { value = match.clock(); delay(100) } }
    val help = state.help[position.fen]
    val yours = state.yourMove
    fun pgn() = Tree.of(state.line).pgn(mapOf("White" to setup.white, "Black" to setup.black,
        "Result" to (state.winner?.let { if (it == 'w') "1-0" else "0-1" } ?: if (state.over) "1/2-1/2" else "*")))
    fun step(to: Int) {
        if (to !in state.line.indices || to == state.at) return
        sounds.step(state.line, to)
        match.goTo(to)
    }
    fun leave() {
        if (!bot && !state.over && state.line.size > 1) confirm = "leave"
        else { if (!bot) match.end(); back() }
    }
    BackHandler(!bot && !state.over && state.line.size > 1) { leave() }

    @Composable
    fun PlayerRow(white: Boolean) {
        val engine = setup.bot == (if (white) 'w' else 'b')
        val left = state.left(white, now)
        PlayerBar(null, if (white) setup.white else setup.black, if (engine) LEVELS[setup.level - 1] else 0, left?.let(::clockText), white,
            dim = left != null && (if (state.over) position.whiteToMove else state.toMove == 'w') != white, result = if (state.over) Result.of(state.winner, white) else null) {}
    }
    // What the engine shows, where the player asked for it: only on the latest position, while it is theirs to play.
    val arrows = buildList {
        if (yours && (settings.playSuggestions || hints > 1)) help?.eval?.best?.let { add(Arrow(fromSquare(it), toSquare(it), ArrowKind.BEST)) }
        if (yours && settings.playThreats) help?.threat?.let { add(Arrow(fromSquare(it), toSquare(it), ArrowKind.THREAT)) }
    }
    val feedback = if (!bot || !settings.playFeedback || state.at == 0 || setup.bot == (if (state.line[state.at - 1].whiteToMove) 'w' else 'b')) null
        else position.move?.let { move ->
            fun evalOf(at: Int) = state.line.getOrNull(at)?.let { over(it) ?: state.help[it.fen]?.eval }
            val (before, after) = evalOf(state.at - 1) to evalOf(state.at)
            toSquare(move) to if (before == null || after == null) null
                else classify(Played(state.line[state.at - 1], position, before, after, evalOf(state.at - 2), Openings.isBook(position.fen)))
        }
    BoardLayout(BoardSpace.PLAYERS,
        top = {
            TopBar(if (bot) "Play Bots" else "Play in Person", ::leave) { if (bot) IconAction(R.drawable.ic_settings, "Settings") { options = true } }
            if (!bot) GameStrip(state.line, state.at, ::step)
        },
        note = { PlayerRow(white = flipped) },
        board = {
            val squares = (if (settings.highlightLastMove) moveTint(position.move, null, look.theme) else emptyMap()) +
                (if (hints > 0 && yours) help?.eval?.best?.let { mapOf(fromSquare(it) to ReplySquare) }.orEmpty() else emptyMap())
            ChessBoard(position.fen, flipped, look, marks = Marks(squares, arrows, feedback,
                endings = if (state.over && state.at == state.line.lastIndex) ends(state) else emptyMap()),
                check = position.check, legalMoves = if (yours) position.legalMoves else emptyList(), turned = upsideDown, onMove = match::play)
        },
        gauge = if (bot && settings.playEvalBar) ({ EvalColumn(help?.eval?.eval, flipped) }) else null,
        below = { PlayerRow(white = !flipped) },
        bottom = {
            if (bot) {
                if (settings.playEngine) Text(help?.line?.let { "${it.score}  ${it.text}" } ?: "…", style = Type.caption, color = palette.textSecondary, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    StepAction(R.drawable.ic_previous, "Back") { step(state.at - 1) }
                    Box(Modifier.weight(1f)) { GameStrip(state.line, state.at, ::step) }
                    StepAction(R.drawable.ic_next, "Forward") { step(state.at + 1) }
                }
                ControlBar(Modifier.padding(horizontal = 8.dp)) {
                    BarItem(R.drawable.ic_options, "Options") { menu = true }
                    val aborts = state.line.size < 3
                    BarItem(R.drawable.ic_flag, if (aborts) "Abort" else "Resign", enabled = !state.over) {
                        if (aborts) { match.end(); back() } else confirm = "resign"
                    }
                    if (settings.playHints) BarItem(R.drawable.ic_hint, "Hint", enabled = yours && help != null && hints < 2) { hints++ }
                    if (settings.playTakebacks) BarItem(R.drawable.ic_undo, "Undo", enabled = state.line.size > 1) { match.undo() }
                }
            } else ControlBar(Modifier.padding(horizontal = 8.dp)) {
                BarItem(R.drawable.ic_options, "Options") { menu = true }
                BarItem(R.drawable.ic_previous, "Back", repeats = true) { step(state.at - 1) }
                BarItem(R.drawable.ic_next, "Forward", repeats = true) { step(state.at + 1) }
            }
        },
    )
    if (menu) Menu({ menu = false }, buildList {
        if (state.over) {
            add("New Game" to { match.start(setup) })
            add("Analyse Game" to { analyse(Tree.of(state.line), state.at, flipped) })
        }
        if (bot) {
            add("Flip Board" to { turnedOver = !turnedOver })
            add("Share Game" to { share(context, pgn()) })
            add("Save Game" to { save(Tree.of(state.line)); Toast.makeText(context, "Saved with your analyses", Toast.LENGTH_SHORT).show() })
            add("Settings" to { options = true })
        } else {
            if (!state.over) add("Resign" to { confirm = "resign" })
            add((if (setup.rotates) "Disable Board Rotates" else "Enable Board Rotates") to { match.setRotates(!setup.rotates) })
            add("Copy PGN" to { copy(context, pgn()) })
        }
    })
    when (confirm) {
        "resign" -> Popup("Resign?", { confirm = null }, "Resign" to { confirm = null; match.resign() }, danger = true) {
            Text("The game ends as a loss for ${if (bot) "you" else if (state.last.whiteToMove) setup.white else setup.black}.", style = Type.body, color = palette.textSecondary)
        }
        "leave" -> Popup("Are you sure?", { confirm = null }, "OK" to { confirm = null; match.end(); back() }) {
            Text("The game will reset when you leave the screen", style = Type.body, color = palette.textSecondary)
        }
    }
    if (options) BotOptions(setup.level, settings, { options = false }) { level, chosen -> change { chosen }; match.setLevel(level); options = false }
    if (result && state.over) Popup(when (state.winner) { 'w' -> "White Won"; 'b' -> "Black Won"; else -> "Draw" }, { result = false },
        "Rematch" to { result = false; match.start(setup) }, "Analyse" to { result = false; analyse(Tree.of(state.line), state.line.lastIndex, flipped) }) {
        Text(when {
            state.resigned != null -> "by Resignation"
            state.flagged != null -> "on Time"
            else -> "by ${state.last.gameOver?.reason?.replaceFirstChar { it.uppercase() }}"
        }, style = Type.body, color = palette.textSecondary)
    }
}

/** The engine's level and the help, changed during a game, kept with Save. */
@Composable
private fun BotOptions(level: Int, settings: Settings, close: () -> Unit, save: (Int, Settings) -> Unit) {
    var chosen by remember { mutableIntStateOf(level) }
    var shown by remember { mutableStateOf(settings) }
    Popup("Settings", close, "Save" to { save(chosen, shown.copy(botLevel = chosen)) }, cancel = null) {
        Level(chosen) { chosen = it }
        Divider()
        Column { HelpToggles(shown) { edit -> shown = edit(shown) } }
    }
}

/** How it ended, over each king. */
private fun ends(state: MatchState) = when {
    state.resigned != null -> endings(state.last.fen, state.winner, Ending.RESIGNED)
    state.flagged != null -> endings(state.last.fen, state.winner, Ending.OUT_OF_TIME)
    else -> endings(state.last)
}

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("PGN", text))
    Toast.makeText(context, "PGN copied", Toast.LENGTH_SHORT).show()
}
