package com.lhacenmed.chessreview.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.data.Settings
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.review.square
import com.lhacenmed.chessreview.sound.Sound
import com.lhacenmed.chessreview.sound.Sounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TABS = listOf("Board", "Pieces", "Background", "Sounds", "More")

/** How everything looks and sounds, with a board on top that shows each choice as it is made. */
@Composable
fun ThemeSettings(settings: Settings, change: Change, sounds: Sounds, follow: (Boolean) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    @Composable
    fun Preview(modifier: Modifier) {
        val look = rememberBoardLook(settings)
        ChessBoard("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2N2N2/PPPP1PPP/R1BQK2R w KQkq - 6 5", false, look, modifier,
            Marks(if (settings.highlightLastMove) moveTint("f8c5", MoveClass.BEST, look.theme) else emptyMap(), badge = (square("c5") to MoveClass.BEST).takeIf { settings.badges }))
    }

    @Composable
    fun Choices(modifier: Modifier) = Column(modifier) {
        Tabs(tab) { tab = it }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> Boards(settings, change)
                1 -> Pieces(settings, change)
                2 -> Backgrounds(settings, change)
                3 -> SoundList(settings, change, sounds)
                else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                    if (settings.account != null) Section("Chess.com") {
                        Toggle("Use my Chess.com theme", settings.followLook, "Board, pieces, background and sounds, as ${settings.account} has them there. They change here when they do there",
                            change = follow)
                    }
                    Section("Board") {
                        Toggle("Coordinates", settings.coordinates) { on -> change { it.copy(coordinates = on) } }
                        Toggle("Legal moves", settings.legalMoves, "Dots where a picked piece can go") { on -> change { it.copy(legalMoves = on) } }
                        Toggle("Last move", settings.highlightLastMove, "Tint the squares it went between") { on -> change { it.copy(highlightLastMove = on) } }
                        Choice("Piece animation", listOf(0 to "None", 120 to "Fast", 200 to "Normal", 350 to "Slow"), settings.animation) { value -> change { it.copy(animation = value) } }
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val (width, height) = maxWidth to maxHeight
        if (width > height) Row(Modifier.fillMaxSize().padding(start = 12.dp, bottom = 12.dp)) {
            Preview(Modifier.size(minOf(height - 12.dp, width / 2)))
            Choices(Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Preview(Modifier.size(minOf(width - 24.dp, height / 2)))
            Choices(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun Tabs(selected: Int, choose: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            TABS.forEachIndexed { i, title ->
                val on = i == selected
                // Each as wide as its word: "Background" needs more than "More".
                Column(Modifier.weight(title.length + 3f).selectable(on, role = Role.Tab) { choose(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = Type.strong.copy(fontSize = 14.sp), color = if (on) palette.textPrimary else palette.textSecondary, maxLines = 1,
                        modifier = Modifier.padding(vertical = 14.dp))
                    Spacer(Modifier.fillMaxWidth().height(3.dp).background(if (on) palette.textMuted else Color.Transparent))
                }
            }
        }
        Divider()
    }
}

@Composable
private fun Boards(settings: Settings, change: Change) {
    val context = LocalContext.current
    Gallery(remember { boardThemes(context) }, settings.boardTheme, { id -> change { it.copy(boardTheme = id) } }) { id, modifier ->
        val theme by produceState<BoardTheme?>(null, id) { value = withContext(Dispatchers.IO) { boardTheme(context, id, smaller = 4) } }
        Canvas(modifier) {
            val shown = theme ?: return@Canvas
            if (shown.image != null) { // its top left corner, two squares each way
                val part = shown.image.width / 4
                drawImage(shown.image, srcSize = IntSize(part, part), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            } else for (i in 0..3) drawRect(if (i == 0 || i == 3) shown.light else shown.dark, Offset(i % 2 * size.width / 2, i / 2 * size.height / 2), size / 2f)
        }
    }
}

@Composable
private fun Pieces(settings: Settings, change: Change) {
    val context = LocalContext.current
    val sets = remember { pieceSets(context) }
    Gallery(sets.map { it.id to it.title }, settings.pieces, { id -> change { it.copy(pieces = id) } }) { id, modifier ->
        val knight by produceState<ImageBitmap?>(null, id) { value = withContext(Dispatchers.IO) { sets.first { it.id == id }.piece(context, 'N') } }
        Box(modifier.background(Color(0x33000000)).padding(6.dp), Alignment.Center) {
            knight?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }
    }
}

@Composable
private fun Backgrounds(settings: Settings, change: Change) {
    val dark = isDark(settings.mode)
    val context = LocalContext.current
    Column {
        Choice("Appearance", listOf("system" to "System", "light" to "Light", "dark" to "Dark"), settings.mode) { value -> change { it.copy(mode = value) } }
        Gallery(remember { THEMES.map { it.id to it.title } + backgrounds(context) }, settings.theme, { id -> change { it.copy(theme = id) } }) { id, modifier ->
            if (':' in id) {
                val picture by produceState<ImageBitmap?>(null, id) { value = withContext(Dispatchers.IO) { background(context, id, smaller = 8) } }
                return@Gallery Box(modifier) { picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
            }
            val shown = THEMES.first { it.id == id }.let { if (dark) it.dark else it.light }
            Box(modifier.background(Brush.verticalGradient(listOf(shown.top, shown.bottom))).border(1.dp, palette.hairline, RoundedCornerShape(5.dp))) {
                shown.image?.let { Image(painterResource(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
}

/** Pictures to choose from, by id and title: the app's own, then the added ones. The chosen one is named at the bottom. */
@Composable
private fun Gallery(all: List<Pair<String, String>>, chosen: String, choose: (String) -> Unit, picture: @Composable (String, Modifier) -> Unit) {
    val (added, own) = all.partition { ':' in it.first }
    val shown = all.firstOrNull { it.first == chosen } ?: all.first()
    Column {
        LazyVerticalGrid(GridCells.Adaptive(68.dp), Modifier.weight(1f), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((title, group) in listOf("Standard" to own, "More" to added)) {
                if (group.isEmpty()) continue
                if (added.isNotEmpty()) item(title, { GridItemSpan(maxLineSpan) }) { GroupTitle(title) }
                items(group, { it.first }) { (id, name) ->
                    val on = id == shown.first
                    picture(id, Modifier.semantics { contentDescription = name }.border(3.dp, if (on) Green else Color.Transparent, RoundedCornerShape(10.dp))
                        .selectable(on, role = Role.RadioButton) { choose(id) }.padding(6.dp).aspectRatio(1f).clip(RoundedCornerShape(5.dp)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(palette.bar).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            picture(shown.first, Modifier.size(44.dp).clip(RoundedCornerShape(5.dp)))
            Text(shown.second, style = Type.strong, color = palette.textPrimary, modifier = Modifier.padding(start = 16.dp))
        }
    }
}

@Composable
private fun GroupTitle(title: String) = Text(title, style = Type.strong.copy(fontSize = 13.sp), color = palette.textMuted, textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))

/** The sound sets. The row on top says which sound the play buttons play. */
@Composable
private fun SoundList(settings: Settings, change: Change, sounds: Sounds) {
    var sample by rememberSaveable { mutableStateOf(Sound.MOVE) }
    var choosing by remember { mutableStateOf(false) }
    val sets = remember { sounds.sets }
    val chosen = remember(settings.sounds) { sounds.chosen().id }
    Column {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(palette.raised)
            .clickable(onClickLabel = "Choose the sound to listen to") { choosing = true }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titled(sample.name.lowercase()), style = Type.strong, color = palette.textPrimary, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_down), null, Modifier.size(20.dp), tint = palette.icon)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            for ((title, group) in sets.groupBy { if (':' in it.id) "More" else "Standard" }) {
                item(title) { GroupTitle(title) }
                items(group, { it.id }) { set ->
                    Row(Modifier.fillMaxWidth().selectable(set.id == chosen, role = Role.RadioButton) {
                        change { it.copy(sounds = set.id) }
                        sounds.tryOut(set, sample)
                    }.heightIn(min = 56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(36.dp)) { if (set.id == chosen) Icon(painterResource(R.drawable.ic_done), "Chosen", Modifier.size(22.dp), tint = Green) }
                        Text(set.title, style = Type.body, color = palette.textSecondary, modifier = Modifier.weight(1f))
                        if (set.id.isNotEmpty()) Box(Modifier.size(48.dp).clickable(onClickLabel = "Listen to ${set.title}") { sounds.tryOut(set, sample) }, Alignment.Center) {
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(5.dp)).background(palette.raised), Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_play), "Play", Modifier.size(18.dp), tint = palette.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
    if (choosing) Menu({ choosing = false }, Sound.entries.map { sound -> titled(sound.name.lowercase()) to { sample = sound } })
}
