package com.lhacenmed.chessreview.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.look.BoardLook
import com.lhacenmed.chessreview.look.BoardTheme
import com.lhacenmed.chessreview.look.Catalogue
import com.lhacenmed.chessreview.look.Group
import com.lhacenmed.chessreview.look.Item
import com.lhacenmed.chessreview.look.Part
import com.lhacenmed.chessreview.look.Theme
import com.lhacenmed.chessreview.look.boardTheme
import com.lhacenmed.chessreview.look.choices
import com.lhacenmed.chessreview.look.piece
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.review.Arrow
import com.lhacenmed.chessreview.review.ArrowKind
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.sound.Sound
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.ui.board.ChessBoard
import com.lhacenmed.chessreview.ui.board.Marks
import com.lhacenmed.chessreview.ui.board.moveTint
import com.lhacenmed.chessreview.ui.design.GREEN
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Menu
import com.lhacenmed.chessreview.ui.design.Palette
import com.lhacenmed.chessreview.ui.design.RaisedButton
import com.lhacenmed.chessreview.ui.design.Section
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.blurring
import com.lhacenmed.chessreview.ui.design.isDark
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.design.paletteOf
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val TABS = Part.entries.map { it.title } + "More"
private val TILE = RoundedCornerShape(3.dp)

/** A position to hear a sound in: the move that makes it, none for the start of a game. All but the promotion are from
 *  Morphy's game at the opera. */
private enum class Sample(val title: String, val sound: Sound, val fen: String, val move: String?) {
    MOVE("Move", Sound.MOVE, "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", "e2e4"),
    CAPTURE("Capture", Sound.CAPTURE, "3rkb1r/p2nqppp/5n2/1B2p1B1/4P3/1Q6/PPP2PPP/2KR3R w k - 3 13", "d1d7"),
    CHECK("Check", Sound.CHECK, "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4 w k - 0 16", "b3b8"),
    CASTLE("Castle", Sound.CASTLE, "r3kb1r/p2nqppp/5n2/1B2p1B1/4P3/1Q6/PPP2PPP/R3K2R w KQkq - 1 12", "e1c1"),
    PROMOTE("Promote", Sound.PROMOTE, "8/4P1k1/6p1/7p/7P/5KP1/8/8 w - - 0 60", "e7e8q"),
    END("Game End", Sound.END, "1n2kb1r/p4ppp/4q3/4p1B1/4P3/8/PPP2PPP/2KR4 w k - 0 17", "d1d8"),
    CORRECT("Correct", Sound.CORRECT, "rn2kb1r/p3qppp/2p2n2/1N2p1B1/2B1P3/1Q6/PPP2PPP/R3K2R b KQkq - 0 10", "c6b5"),
    WRONG("Incorrect", Sound.WRONG, "rnbqkbnr/ppp2ppp/3p4/4p3/3PP3/5N2/PPP2PPP/RNBQKB1R b KQkq - 0 3", "c8g4"),
    START("Game Start", Sound.START, "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", null),
}

/** How everything looks and sounds, with a board on top that shows each choice as it is made. */
@Composable
fun ThemeSettings(settings: Settings, change: Change, sounds: Sounds, follow: (Boolean) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sample by rememberSaveable { mutableStateOf(Sample.CASTLE) }
    var round by remember(sample, tab) { mutableIntStateOf(0) } // how many times its move was played
    val part = Part.entries.getOrNull(tab)

    @Composable
    fun Preview(modifier: Modifier) {
        val look = rememberBoardLook(settings)
        when (part) {
            Part.SOUNDS -> key(sample, settings.sounds, round) { // each time from the start
                val before = remember { explore(sample.fen) }
                var now by remember { mutableStateOf(before) }
                LaunchedEffect(Unit) {
                    if (round == 0) return@LaunchedEffect
                    delay(SETTING_UP)
                    sample.move?.let { now = play(before, it) }
                    sounds.tryOut(settings.sounds, sample.sound)
                }
                ChessBoard(now.fen, false, look.bare(), modifier, Marks(arrows = listOfNotNull(sample.move?.takeIf { now == before }?.let { Arrow(fromSquare(it), toSquare(it), ArrowKind.TEST) })))
            }
            null -> ChessBoard(OPENED.fen, false, look, modifier, Marks(if (settings.highlightLastMove) moveTint(OPENED.move, null, look.theme) else emptyMap()))
            else -> ChessBoard(Sample.START.fen, false, look.bare(), modifier)
        }
    }

    @Composable
    fun Choices(modifier: Modifier) = Column(modifier) {
        Tabs(tab) { tab = it }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (part) {
                null -> More(settings, change, follow)
                Part.SOUNDS -> SoundList(settings, change, sample, { sample = it }) { round++ }
                else -> key(part) { Gallery(part, settings, change) }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val (width, height) = maxWidth to maxHeight
        if (width > height) Row(Modifier.fillMaxSize().padding(start = 12.dp)) {
            Preview(Modifier.padding(bottom = 12.dp).size(minOf(height - 12.dp, width / 2)))
            Choices(Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Preview(Modifier.size(minOf(width - 24.dp, height / 2)))
            Choices(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

private const val SETTING_UP = 250L // milliseconds the position stands before its move
private val OPENED by lazy { play(explore(Sample.START.fen), "e2e4") }
private fun BoardLook.bare() = BoardLook(theme, pieces, coordinates = false, legalMoves = false, animation = animation)

/** Each tab is as wide as its word, over a line that the chosen one's stands on. */
@Composable
private fun Tabs(selected: Int, choose: (Int) -> Unit) {
    val line = palette.textMuted
    Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(57.dp).drawBehind { drawRect(line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
        .horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.SpaceBetween) {
        TABS.forEachIndexed { i, title ->
            val on = i == selected
            Box(Modifier.fillMaxHeight().selectable(on, role = Role.Tab) { choose(i) }.drawBehind { if (on) drawRect(line, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 2.dp.toPx())) }
                .padding(horizontal = 16.dp).padding(bottom = 3.dp), Alignment.Center) {
                Text(title, style = Type.strong.copy(fontSize = 14.sp), color = if (on) palette.textPrimary else palette.textSecondary, maxLines = 1)
            }
        }
    }
}

/** What there is for a part, as pictures. The chosen one is named in the bar at the bottom, which they go under. */
@Composable
private fun Gallery(part: Part, settings: Settings, change: Change) {
    val context = LocalContext.current
    val groups = remember(part) { choices(context, part) }
    val chosen = groups.flatMap { it.items }.let { all -> all.firstOrNull { it.id == settings[part] } ?: all.first() }
    val rows = rememberGraphicsLayer()
    val list = rememberLazyGridState(remember { groups.positionOf(chosen) })
    var bar by remember { mutableFloatStateOf(0f) } // where it starts
    Box(Modifier.fillMaxSize()) {
        val (below, density) = WindowInsets.navigationBars to LocalDensity.current
        LazyVerticalGrid(GridCells.Adaptive(68.dp), Modifier.fillMaxSize().drawWithContent { rows.record { this@drawWithContent.drawContent() }; drawLayer(rows) }, list,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 72.dp + 16.dp + with(density) { below.getBottom(density).toDp() }),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            groups.forEachIndexed { i, group ->
                item(group.title, { GridItemSpan(maxLineSpan) }) { GroupTitle(group.title, if (i == 0) 13.dp else 19.5.dp, 4.dp) }
                items(group.items, { it.id }) { item ->
                    val on = item.id == chosen.id
                    Picture(part, item.id, settings.mode, Modifier.semantics { contentDescription = item.name }.border(2.dp, if (on) Green else Color.Transparent, RoundedCornerShape(10.dp))
                        .selectable(on, role = Role.RadioButton) { change { it.with(part, item.id) } }.padding(6.dp).aspectRatio(1f).clip(TILE))
                }
            }
        }
        Chosen(part, chosen, settings, change, Modifier.align(Alignment.BottomCenter).onPlaced { bar = it.positionInParent().y }.blurring(rows, { bar }) { true })
    }
}

/** The place of an item among all that the grid shows, for opening at it: 0 while it is in the first rows. */
private fun List<Group>.positionOf(chosen: Item): Int {
    var at = 0
    for (group in this) {
        val i = group.items.indexOf(chosen)
        if (i >= 0) return (at + 1 + i).takeIf { it > 10 } ?: 0
        at += 1 + group.items.size
    }
    return 0
}

/** The chosen item by its name, and the way to the rest of its theme if there is one that is not all applied. */
@Composable
private fun Chosen(part: Part, chosen: Item, settings: Settings, change: Change, modifier: Modifier) {
    val context = LocalContext.current
    val themes = remember(part, chosen.id) { Catalogue.of(context).themesWith(part, chosen.id) }
    var applying by remember(chosen.id) { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures {} }.navigationBarsPadding().padding(12.dp).heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Picture(part, chosen.id, settings.mode, Modifier.size(48.dp).clip(TILE))
        Text(chosen.name, style = Type.strong, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (themes.any { theme -> theme.parts.any { (part, id) -> settings[part] != id } }) RaisedButton(GREEN, Modifier.width(IntrinsicSize.Max).height(40.dp), onClick = { applying = true }) {
            Text("Apply Theme", style = Type.smallButton.copy(fontSize = 14.sp), color = Color.White, modifier = Modifier.padding(horizontal = 14.dp))
        }
    }
    if (applying) ApplyTheme(themes, settings, change) { applying = false }
}

/** Offers everything that goes with what was chosen, each part to be taken or left. */
@Composable
private fun ApplyTheme(themes: List<Theme>, settings: Settings, change: Change, close: () -> Unit) {
    val context = LocalContext.current
    var theme by remember { mutableStateOf(themes.first()) }
    var left by remember { mutableStateOf(emptySet<Part>()) }
    AlertDialog(close, containerColor = palette.bar, title = { Text("Apply the ${theme.name} theme", style = Type.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (themes.size > 1) Choice("It goes with more than one", themes.map { it to it.name }, theme) { theme = it }
                for ((part, id) in theme.parts) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .toggleable(part !in left, role = Role.Checkbox) { left = if (it) left - part else left + part }.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Picture(part, id, settings.mode, Modifier.size(44.dp).clip(TILE))
                    Column(Modifier.weight(1f)) {
                        Text(part.title, style = Type.caption, color = palette.textMuted)
                        Text(Catalogue.of(context).item(part, id)!!.name, style = Type.strong, color = palette.textPrimary)
                    }
                    Checkbox(part !in left, null, colors = CheckboxDefaults.colors(checkedColor = Green, checkmarkColor = Color.White))
                }
            }
        },
        confirmButton = { TextButton({ close(); change { theme.parts.filterKeys { it !in left }.entries.fold(it) { now, (part, id) -> now.with(part, id) } } }, enabled = theme.parts.keys.any { it !in left }) { Text("Apply") } },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}

/** What an item looks like: a board's corner, a set's knight, a background. mode: "light", "dark" or "system". */
@Composable
private fun Picture(part: Part, id: String, mode: String, modifier: Modifier) {
    val context = LocalContext.current
    when (part) {
        Part.BOARD -> {
            val theme by produceState<BoardTheme?>(null, id) { value = withContext(Dispatchers.IO) { boardTheme(context, id, smaller = 2) } }
            Canvas(modifier) {
                val shown = theme ?: return@Canvas
                if (shown.image != null) { // its top left corner, two squares each way
                    val part = shown.image.width / 4
                    drawImage(shown.image, srcSize = IntSize(part, part), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                } else for (i in 0..3) drawRect(if (i == 0 || i == 3) shown.light else shown.dark, Offset(i % 2 * size.width / 2, i / 2 * size.height / 2), size / 2f)
            }
        }
        Part.PIECES -> {
            val knight by produceState<ImageBitmap?>(null, id) { value = withContext(Dispatchers.IO) { piece(context, id, 'N') } }
            Box(modifier.background(Color(0x33000000)).padding(4.dp), Alignment.Center) { knight?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.Medium) } }
        }
        Part.BACKGROUND -> {
            val dark = isDark(mode)
            val shown by produceState<Palette?>(null, id, dark) { value = withContext(Dispatchers.IO) { paletteOf(context, id, dark, smaller = 8) } }
            Box(modifier.background(Brush.verticalGradient(listOf(shown?.top ?: Color.Transparent, shown?.bottom ?: Color.Transparent))).border(1.dp, palette.hairline, TILE)) {
                shown?.picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
        Part.SOUNDS -> Box(modifier.background(palette.raised), Alignment.Center) { Icon(painterResource(R.drawable.ic_listen), null, Modifier.size(16.dp), tint = palette.textPrimary) }
    }
}

@Composable
private fun GroupTitle(title: String, above: Dp, below: Dp) {
    if (title.isEmpty()) Spacer(Modifier.height(above))
    else Text(title.uppercase(), style = Type.strong.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp), color = palette.textMuted, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = above, bottom = below))
}

/** The sound sets. The row on top says which sound the play buttons play, on the board as well. */
@Composable
private fun SoundList(settings: Settings, change: Change, sample: Sample, choose: (Sample) -> Unit, play: () -> Unit) {
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    val groups = remember { choices(context, Part.SOUNDS) }
    val chosen = groups.flatMap { it.items }.let { all -> all.firstOrNull { it.id == settings.sounds } ?: all.first() }
    fun hear(id: String) { change { it.copy(sounds = id) }; play() }
    Column {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item("sample") {
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 17.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(5.dp)).background(palette.raised)
                    .clickable(onClickLabel = "Choose the sound to listen to") { choosing = true }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(sample.title, style = Type.strong.copy(fontSize = 14.sp), color = palette.textPrimary, modifier = Modifier.weight(1f))
                    Icon(painterResource(R.drawable.ic_down), null, Modifier.size(14.dp), tint = palette.icon)
                }
            }
            for (group in groups) {
                item(group.title) { GroupTitle(group.title, 19.5.dp, 4.dp) }
                items(group.items, { it.id }) { set ->
                    val on = set.id == chosen.id
                    Row(Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton) { hear(set.id) }.height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(32.dp)) { if (on) Icon(painterResource(R.drawable.ic_chosen), "Chosen", Modifier.size(21.dp), tint = Green) }
                        Text(set.name, style = Type.body, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Box(Modifier.size(width = 48.dp, height = 56.dp).clickable(onClickLabel = "Listen to ${set.name}") { hear(set.id) }, Alignment.CenterEnd) {
                            Picture(Part.SOUNDS, set.id, settings.mode, Modifier.size(32.dp).clip(RoundedCornerShape(5.dp)))
                        }
                    }
                }
            }
        }
        if (Catalogue.of(context).themesWith(Part.SOUNDS, chosen.id).isNotEmpty()) Chosen(Part.SOUNDS, chosen, settings, change, Modifier.background(palette.bar))
        else Spacer(Modifier.navigationBarsPadding())
    }
    if (choosing) Menu({ choosing = false }, Sample.entries.map { it.title to { choose(it) } })
}

@Composable
private fun More(settings: Settings, change: Change, follow: (Boolean) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
        if (settings.account != null) Section("Chess.com") {
            Toggle("Use my Chess.com theme", settings.followLook, "Board, pieces, background and sounds, as ${settings.account} has them there. They change here when they do there", change = follow)
        }
        Section("App") {
            Choice("Appearance", listOf("system" to "System", "light" to "Light", "dark" to "Dark"), settings.mode) { value -> change { it.copy(mode = value) } }
            Toggle("Sounds", settings.soundOn) { on -> change { it.copy(soundOn = on) } }
        }
        Section("Board") {
            Toggle("Coordinates", settings.coordinates) { on -> change { it.copy(coordinates = on) } }
            Toggle("Legal moves", settings.legalMoves, "Dots where a picked piece can go") { on -> change { it.copy(legalMoves = on) } }
            Toggle("Last move", settings.highlightLastMove, "Tint the squares it went between") { on -> change { it.copy(highlightLastMove = on) } }
            Choice("Piece animation", listOf(0 to "None", 120 to "Fast", 200 to "Normal", 350 to "Slow"), settings.animation) { value -> change { it.copy(animation = value) } }
        }
    }
}
