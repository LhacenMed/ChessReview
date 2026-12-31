package com.lhacenmed.chessreview.ui.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.ui.nav.pageArtwork

// The parts every screen is made of.

/** A whole screen: the theme's background, clear of the system bars, or but for the one at the top or the bottom. */
@Composable
fun Screen(flat: Boolean = false, underTop: Boolean = false, underBottom: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    @Composable
    fun Inside() = Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(
        if (underTop) WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom else if (underBottom) WindowInsetsSides.Horizontal + WindowInsetsSides.Top else WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical)), content = content)
    if (LocalBackdrop.current) Inside() else Backdrop(flat) { Inside() }
}

private val LocalBackdrop = staticCompositionLocalOf { false } // there is one already

/** The theme's background, for the screens inside to share: they move over it. Not [shared], it is only behind them. */
@Composable
fun Backdrop(flat: Boolean = false, shared: Boolean = true, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().pageArtwork().background(Brush.verticalGradient(listOf(if (flat) palette.bottom else palette.top, palette.bottom)))) {
            palette.picture?.let { picture ->
                val wash = palette.wash
                Image(picture, null, Modifier.fillMaxSize().drawWithContent { drawContent(); drawRect(wash) }, contentScale = ContentScale.Crop)
            }
        }
        if (shared) CompositionLocalProvider(LocalBackdrop provides true, content = content) else content()
    }
}

/** title: null for the app's own name. In the middle, or as near to it as the actions let it; left out where there is no room.
 *  titled: how much of it shows; disc: behind the arrow, where it lies over a picture. */
@Composable
fun TopBar(title: String?, back: (() -> Unit)? = null, icon: Int? = null, titled: () -> Float = { 1f }, disc: Color = Color.Transparent, actions: @Composable RowScope.() -> Unit = {}) {
    Layout({
        Row { if (back != null) IconAction(R.drawable.ic_back, "Back", disc = disc, onClick = back) }
        Row(Modifier.graphicsLayer { alpha = titled(); compositingStrategy = CompositingStrategy.ModulateAlpha }, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Image(painterResource(icon), null, Modifier.padding(end = 8.dp).size(24.dp))
            if (title == null) Logo() else Swapped(title) { Text(it, style = Type.title, color = palette.textPrimary) }
        }
        Row(content = actions)
    }, Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp)) { parts, limits ->
        val (start, name, end) = parts.map { it.measure(Constraints()) }
        layout(limits.maxWidth, limits.maxHeight) {
            fun Placeable.at(x: Int) = placeRelative(x, (limits.maxHeight - height) / 2)
            val last = limits.maxWidth - end.width - name.width
            start.at(0)
            if (last >= start.width) name.at(((limits.maxWidth - name.width) / 2).coerceIn(start.width, last))
            end.at(limits.maxWidth - end.width)
        }
    }
}

/**
 * What scrolls, with its bar over it: the one way the app has of doing that. The rows go under the bar and on to the top of the
 * screen, blurred through it, and once they do it is a surface of its own, with an edge, that takes the touches. To be in a
 * Screen with underTop.
 * under: some rows are under the bar; solid: how much of a surface it is, where that is not just about them; edged: a line
 * ends it. The content is given
 * the room the bar takes, which changes with the bar, so it is to be read in the layout.
 */
@Composable
fun Barred(under: () -> Boolean, modifier: Modifier = Modifier, solid: (() -> Float)? = null, edged: Boolean = true, bar: @Composable ColumnScope.() -> Unit, content: @Composable BoxScope.(PaddingValues) -> Unit) {
    val density = LocalDensity.current
    val first = barHeight()
    val height = remember(first) { mutableStateOf(first) }
    val room = remember(height) { object : PaddingValues by PaddingValues() { override fun calculateTopPadding() = height.value } }
    val rows = rememberGraphicsLayer()
    val covers by remember(under) { derivedStateOf(under) }
    val covered by animateFloatAsState(if (covers) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "bar")
    val surface by rememberUpdatedState(solid ?: { covered })
    val firm by remember { derivedStateOf { surface() > 0.5f } }
    val edge = palette.hairline
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawWithContent { rows.record { this@drawWithContent.drawContent() }; drawLayer(rows) }) { content(room) }
        Box(Modifier.fillMaxWidth().onSizeChanged { height.value = with(density) { it.height.toDp() } }) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = surface() }.blurring(rows, under = under)
                .drawBehind { if (edged) drawRect(edge, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()), alpha = covered) })
            Column(Modifier.fillMaxWidth().then(if (firm) Modifier.pointerInput(Unit) { detectTapGestures {} } else Modifier)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)), content = bar)
        }
    }
}

/** Of a bar with nothing but its title, and the status bar over it. */
@Composable
fun barHeight(): Dp = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() } + 56.dp

private const val APP_NAME = "Chess Review"

/** The app's name, its first letter in front of the pawn. What surrounds the letters is cut out of the pawn, so it has
 *  the colour of whatever is behind. In dp, as a picture would be: it does not grow with the text. */
@Composable
private fun Logo() {
    val pawn = painterResource(R.drawable.logo_pawn)
    val color = palette.textPrimary
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val name = remember(density) { measurer.measure(APP_NAME, TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = with(density) { 21.7.dp.toSp() })) }
    Canvas(Modifier.size(with(density) { name.size.width.toDp() } + 12.dp, 28.dp).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .semantics { contentDescription = APP_NAME }) {
        with(pawn) { draw(Size(18.36.dp.toPx(), size.height)) }
        val at = Offset(12.dp.toPx(), 23.5.dp.toPx() - name.firstBaseline)
        drawText(name, Color.Black, at, drawStyle = Stroke(3.dp.toPx(), join = StrokeJoin.Round), blendMode = BlendMode.Clear)
        drawText(name, color, at, drawStyle = Fill) // said, or it is stroked as well
    }
}
