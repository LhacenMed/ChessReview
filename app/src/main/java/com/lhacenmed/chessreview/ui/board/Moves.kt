package com.lhacenmed.chessreview.ui.board

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.moveNumber
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.ui.design.Figures
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.color
import com.lhacenmed.chessreview.ui.design.look
import com.lhacenmed.chessreview.ui.design.palette
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** A verdict's mark. */
@Composable
fun Badge(verdict: MoveClass, size: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(verdict.look.badge), verdict.title, modifier.size(size))

/** A move as the move list writes it, with the pieces as figures: full for White, outlined for Black. */
fun figured(san: String, white: Boolean) = buildAnnotatedString {
    for (letter in san) {
        val figure = "KQRBN".indexOf(letter)
        if (figure < 0) append(letter)
        else withStyle(SpanStyle(fontFamily = Figures)) { append((if (white) "♚♛♜♝♞" else "♔♕♖♗♘")[figure]) }
    }
}

/** A move in a list of moves, with its mark if it is a notable one. */
@Composable
fun MoveLabel(position: Explored, byWhite: Boolean, verdict: MoveClass?, shown: Boolean, onClick: () -> Unit) {
    val of = verdict?.takeIf { it.notable }
    val mark = palette.textMuted
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (of != null) Badge(of, 21.dp, Modifier.padding(start = 2.dp))
        Text(figured(position.san ?: "…", byWhite), style = Type.strong, color = of?.look?.color ?: palette.textPrimary, maxLines = 1,
            modifier = Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(4.dp)).background(if (shown) palette.selected else Color.Transparent)
                .clickable(onClick = onClick).drawWithContent {
                    drawContent()
                    if (shown) drawRect(mark, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
                }.padding(horizontal = 7.dp, vertical = 6.dp))
    }
}

/**
 * The game's moves in a row, the one shown always in the middle, fading out at the edges. Sliding the row goes through
 * the moves as they pass the middle. verdict: a move's, by its place in the history.
 */
@Composable
fun MoveStrip(history: List<Explored>, index: Int, verdict: (Int) -> MoveClass?, modifier: Modifier = Modifier, goTo: (Int) -> Unit) {
    // Each move has a cell, the start too; -i is the number before move i, in a cell of its own so that the move is what is centred.
    val cells = remember(history) {
        listOf(0) + (1..history.lastIndex).flatMap { i -> if (i == 1 || history[i - 1].whiteToMove) listOf(-i, i) else listOf(i) }
    }
    val list = rememberLazyListState(cells.indexOf(index))
    val cellsNow by rememberUpdatedState(cells)
    val shown by rememberUpdatedState(index)
    val go by rememberUpdatedState(goTo)
    var byHand by remember { mutableStateOf(false) } // the user is sliding it, or it is still rolling

    fun LazyListItemInfo.off() = offset + size / 2 - (list.layoutInfo.viewportStartOffset + list.layoutInfo.viewportEndOffset) / 2
    LaunchedEffect(list) { list.interactionSource.interactions.collect { if (it is DragInteraction.Start) byHand = true } }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.collectLatest { moving ->
            if (moving) return@collectLatest
            delay(60) // between letting go and rolling on it stands still for a moment
            byHand = false
        }
    }
    LaunchedEffect(list) {
        snapshotFlow {
            if (!byHand) null else list.layoutInfo.visibleItemsInfo.filter { (cellsNow.getOrNull(it.index) ?: -1) >= 0 }.minByOrNull { abs(it.off()) }?.let { cellsNow[it.index] }
        }.collect { if (it != null && it != shown) go(it) }
    }
    var placed by remember { mutableStateOf(false) }
    val roll = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(index, cells, byHand) {
        if (byHand) return@LaunchedEffect
        val cell = cells.indexOf(index)
        fun off() = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == cell }?.off()?.toFloat()
        if (placed && off() == null) list.animateScrollToItem(cell) else if (!placed) list.scrollToItem(cell)
        val off = off() ?: return@LaunchedEffect
        if (placed) list.animateScrollBy(off, roll) else list.scrollBy(off)
        placed = true
    }
    BoxWithConstraints(modifier.height(44.dp)) {
        LazyRow(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.88f to Color.Black, 1f to Color.Transparent),
                blendMode = BlendMode.DstIn)
        }, list, verticalAlignment = Alignment.CenterVertically, contentPadding = PaddingValues(horizontal = maxWidth / 2)) { // so the first and last reach the middle
            items(cells.size) { at ->
                val i = cells[at]
                when {
                    i == 0 -> Spacer(Modifier.size(1.dp))
                    i < 0 -> history[-i - 1].let { before ->
                        Text("${moveNumber(before)}" + if (before.whiteToMove) "." else "…", style = Type.body, color = palette.textMuted,
                            modifier = Modifier.padding(start = 12.dp, end = 2.dp))
                    }
                    else -> MoveLabel(history[i], history[i - 1].whiteToMove, verdict(i), i == index) { goTo(i) }
                }
            }
        }
    }
}
