package com.lhacenmed.chessreview.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.moveNumber
import com.lhacenmed.chessreview.data.Game
import com.lhacenmed.chessreview.data.Library
import com.lhacenmed.chessreview.data.Player
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.review.MoveClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.util.Locale
import kotlin.math.abs

// The parts every screen is made of.

/** A whole screen: the theme's background, clear of the system bars. */
@Composable
fun Screen(flat: Boolean = false, underTop: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    @Composable
    fun Inside() = Column(Modifier.fillMaxSize().windowInsetsPadding(if (underTop) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom) else WindowInsets.safeDrawing), content = content)
    if (LocalBackdrop.current) Inside() else Backdrop(flat) { Inside() }
}

private val LocalBackdrop = staticCompositionLocalOf { false } // there is one already

/** The theme's background, for the screens inside to share: they move over it. */
@Composable
fun Backdrop(flat: Boolean = false, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(if (flat) palette.bottom else palette.top, palette.bottom)))) {
        palette.image?.let { Image(painterResource(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        palette.picture?.let { picture ->
            val wash = palette.wash
            Image(picture, null, Modifier.fillMaxSize().drawWithContent { drawContent(); drawRect(wash) }, contentScale = ContentScale.Crop)
        }
        CompositionLocalProvider(LocalBackdrop provides true, content = content)
    }
}

/** title: null for the app's own name. */
@Composable
fun TopBar(title: String?, back: (() -> Unit)? = null, icon: Int? = null, actions: @Composable RowScope.() -> Unit = {}) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp)) {
        val fits = maxWidth > 320.dp // else the actions would be on top of it
        if (back != null) IconAction(R.drawable.ic_back, "Back", Modifier.align(Alignment.CenterStart), onClick = back)
        if (fits) Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Image(painterResource(icon), null, Modifier.padding(end = 6.dp).size(26.dp))
            if (title == null) Logo() else Text(title, style = Type.title, color = palette.textPrimary)
        }
        Row(Modifier.align(Alignment.CenterEnd), content = actions)
    }
}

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

/** disc: behind it, where it lies over a picture. */
@Composable
fun IconAction(icon: Int, label: String, modifier: Modifier = Modifier, disc: Color = Color.Transparent, onClick: () -> Unit) {
    IconButton(onClick, modifier, colors = IconButtonDefaults.iconButtonColors(containerColor = disc)) { Icon(painterResource(icon), label, Modifier.size(24.dp), tint = palette.icon) }
}

/** An arrow through the moves: held down, it goes on. */
@Composable
fun StepAction(icon: Int, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).repeating(onClick = onClick), Alignment.Center) {
        Icon(painterResource(icon), label, Modifier.size(24.dp), tint = palette.icon)
    }
}

/** Clickable; held down it clicks again and again, and is at full speed within a few. */
@Composable
fun Modifier.repeating(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val action by rememberUpdatedState(onClick)
    val touches = remember { MutableInteractionSource() }
    val held = remember { booleanArrayOf(false) } // then letting go is not a click of its own
    val longPress = LocalViewConfiguration.current.longPressTimeoutMillis
    LaunchedEffect(touches) {
        touches.interactions.collectLatest {
            if (it !is PressInteraction.Press) return@collectLatest
            held[0] = false
            delay(longPress * 5 / 8) // sooner than a long press, and still longer for those who set that longer
            held[0] = true
            var pause = 130L
            while (true) {
                action()
                delay(pause)
                pause = maxOf(55L, pause * 3 / 4)
            }
        }
    }
    return clickable(touches, LocalIndication.current, enabled, role = Role.Button) { if (!held[0]) action(); held[0] = false }
}

val GREEN = listOf(Color(0xFF85BA4F), Color(0xFF5F9A48)) to Color(0xFF457A34)

/** The green button of the one thing to do next: raised, and pressed in when touched. */
@Composable
fun PrimaryButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    RaisedButton(GREEN, modifier, enabled, onClick) { Text(label, style = Type.button, color = Color.White, maxLines = 1) }

@Composable
fun SecondaryButton(label: String, modifier: Modifier = Modifier, icon: Int? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = if (palette.light) listOf(Color(0xFFFFFFFF), Color(0xFFF3F1EF)) to Color(0xFFCFCBC7)
        else listOf(Color(0xFF42413F), Color(0xFF3A3635)) to Color(0xFF282523)
    RaisedButton(colors, modifier, enabled, onClick) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.padding(end = 10.dp).size(22.dp), tint = palette.textSecondary)
        Text(label, style = Type.smallButton, color = palette.textSecondary, maxLines = 1)
    }
}

@Composable
fun RaisedButton(colors: Pair<List<Color>, Color>, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit, edge: Dp = 3.dp, corners: Dp = 10.dp, content: @Composable RowScope.() -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val shape = RoundedCornerShape(corners)
    // Pressed, it goes down onto its edge: that is gone, with nothing left where the top was.
    Box(modifier.height(56.dp).alpha(if (enabled) 1f else 0.45f).clickable(touches, null, enabled, role = Role.Button, onClick = onClick)
        .padding(top = if (pressed) edge else 0.dp).clip(shape).background(colors.second)) {
        Row(Modifier.fillMaxSize().padding(bottom = if (pressed) 0.dp else edge).clip(shape)
            .background(Brush.verticalGradient(colors.first)).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

private val REVIEW = listOf(0xFF8ABE52, 0xFF7AB14B, 0xFF77AD4B, 0xFF73A94A, 0xFF6FA649, 0xFF6AA349, 0xFF66A049, 0xFF619C48, 0xFF589045).map { Color(it) } to Color(0xFF447639)

/** The square button with the star that leads to a game's review. */
@Composable
fun ReviewButton(size: Dp, star: Dp, corners: Dp, onClick: () -> Unit) = RaisedButton(REVIEW, Modifier.size(size), onClick = onClick, edge = 1.dp, corners = corners) {
    Box(Modifier.offset(y = 0.5.dp)) {
        Icon(painterResource(R.drawable.ic_star), null, Modifier.requiredSize(star).offset(y = 0.7.dp), tint = Color.Black.copy(alpha = 0.2f))
        Icon(painterResource(R.drawable.ic_star), "Game Review", Modifier.requiredSize(star), tint = Color.White)
    }
}

/** One of the app's tabs. Pressed, its icon gives way, and springs back. */
@Composable
fun TabItem(icon: Int, label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.8f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    val tint = if (selected) palette.textPrimary else palette.icon
    Column(modifier.heightIn(min = 56.dp).selectable(selected, touches, null, role = Role.Tab, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale }, tint = tint)
        Text(label, style = BAR_LABEL, color = tint, maxLines = 1)
    }
}

private val BAR_LABEL = Type.label.copy(fontWeight = FontWeight.Bold, fontSize = 12.6.sp)

/** The controls at the bottom of a screen, with the same room between all of them. */
@Composable
fun ControlBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically, content)

/** A labelled icon of a screen's controls. low: as low as it can be and still be hit. */
@Composable
fun BarItem(icon: Int, label: String, modifier: Modifier = Modifier, enabled: Boolean = true,
            repeats: Boolean = false, low: Boolean = false, onClick: () -> Unit) {
    val tint = palette.icon
    Column(modifier.widthIn(min = 56.dp).heightIn(min = if (low) 48.dp else 56.dp).clip(RoundedCornerShape(10.dp))
        .then(if (repeats) Modifier.repeating(enabled, onClick) else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick))
        .alpha(if (enabled) 1f else 0.4f).padding(horizontal = 4.dp, vertical = if (low) 2.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 1.dp else 3.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = tint)
        Text(label, style = BAR_LABEL, color = tint, maxLines = 1)
    }
}

/** A small choice that is on or off. */
@Composable
fun Chip(label: String, selected: Boolean, icon: Int? = null, onClick: () -> Unit) {
    val text = if (selected) Color.White else palette.textSecondary
    Row(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (selected) Green else palette.raised)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(15.dp), tint = text)
        Text(label, style = Type.label.copy(fontSize = 13.sp), color = text)
    }
}

/** A list of things to do, over the screen. */
@Composable
fun Menu(close: () -> Unit, items: List<Pair<String, () -> Unit>>) {
    Dialog(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.bar)
            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp)).verticalScroll(rememberScrollState())) {
            for ((label, action) in items) {
                Text(label, style = Type.strong, color = palette.textSecondary, modifier = Modifier.fillMaxWidth()
                    .clickable { close(); action() }.padding(horizontal = 20.dp, vertical = 16.dp))
            }
        }
    }
}

/** An edge for what is white, where the theme is nearly that as well. */
@Composable
private fun Modifier.edged(shape: Shape) = if (palette.light) border(1.dp, palette.hairline, shape) else this

/** A verdict's mark. */
@Composable
fun Badge(verdict: MoveClass, size: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(verdict.look.badge), verdict.title, modifier.size(size))

/** White's part of the evaluation bar: half, and a ninth of it more for each pawn ahead, as on Chess.com. */
fun whiteShare(eval: Eval): Float = when {
    eval.mate != null -> if (eval.whiteAhead) 1f else 0f
    else -> (0.5f + 0.1125f * eval.cp / 100f).coerceIn(0.05f, 0.95f)
}

/** The evaluation across the screen, the bottom player's colour on the left, the score on the side ahead. */
@Composable
fun EvalBar(eval: Eval?, flipped: Boolean, modifier: Modifier = Modifier) {
    val white by animateFloatAsState(eval?.let(::whiteShare) ?: 0.5f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "evaluation")
    Box(modifier.fillMaxWidth().height(22.dp).edged(RectangleShape).semantics { contentDescription = eval?.let { "Evaluation ${it.text}" } ?: "No evaluation yet" }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(BlackSide)
            val width = size.width * white.coerceIn(0f, 1f)
            drawRect(WhiteSide, Offset(if (flipped) size.width - width else 0f, 0f), Size(width, size.height))
        }
        if (eval != null) {
            val left = eval.whiteAhead != flipped
            Text(eval.text, style = Type.label.copy(fontWeight = FontWeight.Bold), color = if (eval.whiteAhead) Ink else Color.White,
                modifier = Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 6.dp))
        }
    }
}

/** The same down the side of the board, the bottom player's colour at the bottom; without the score, which is told elsewhere. */
@Composable
fun EvalColumn(eval: Eval?, flipped: Boolean) {
    val white by animateFloatAsState(eval?.let(::whiteShare) ?: 0.5f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "evaluation")
    Canvas(Modifier.fillMaxSize().edged(RectangleShape).semantics { contentDescription = eval?.let { "Evaluation ${it.text}" } ?: "No evaluation yet" }) {
        drawRect(BlackSide)
        val height = size.height * white.coerceIn(0f, 1f)
        drawRect(WhiteSide, Offset(0f, if (flipped) 0f else size.height - height), Size(size.width, height))
    }
}

/** A score on the colour of the side ahead. */
@Composable
fun EvalChip(eval: Eval, modifier: Modifier = Modifier) {
    Text(eval.text, style = Type.strong.copy(fontSize = 14.sp), color = if (eval.whiteAhead) Ink else Color.White, maxLines = 1,
        textAlign = TextAlign.Center, modifier = modifier.clip(RoundedCornerShape(5.dp)).background(if (eval.whiteAhead) WhiteSide else BlackSide)
            .padding(horizontal = 9.dp, vertical = 3.dp))
}

/** The coach's picture as the settings have it, null for none. Set at the root of the app. */
val LocalCoach = staticCompositionLocalOf<Painter?> { null }

private data class Said(val text: String?, val verdict: MoveClass?, val title: AnnotatedString?, val eval: Eval?)

const val MARK = "\u0001"

/** What the coach says, next to their picture. Null: nothing yet. It grows up from the bottom as far as there is room,
 *  then scrolls. Without a title, the verdict's mark goes where the text has a MARK. Something new takes the place of the last at once: one may be sliding through the moves. */
@Composable
fun CoachBubble(text: String?, modifier: Modifier = Modifier, verdict: MoveClass? = null, title: AnnotatedString? = null,
                eval: Eval? = null, margin: Dp = 8.dp, onClick: (() -> Unit)? = null) = BoxWithConstraints(modifier) {
    val roomy = maxWidth > 320.dp // a narrow column is for the words
    val coach = LocalCoach.current.takeIf { roomy }
    val appear = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    Row(Modifier.fillMaxWidth().padding(horizontal = margin), verticalAlignment = Alignment.Bottom) {
        if (coach != null) Image(coach, null, Modifier.size(76.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
        AnimatedContent(Said(text, verdict, title, eval), Modifier.weight(1f), contentAlignment = Alignment.BottomStart, label = "coach",
            contentKey = { if (it.text == null) null else it.title ?: it.text }, transitionSpec = {
                fadeIn(appear) togetherWith ExitTransition.KeepUntilTransitionsFinished using // over the last one, for the bubble to stay white
                    SizeTransform(clip = false) { _, _ -> snap() }
            }) { said ->
            if (said.text != null) Row(verticalAlignment = Alignment.Bottom) {
                if (coach != null) Canvas(Modifier.padding(bottom = 22.dp).size(10.dp, 20.dp)) { // the bubble's tail, pointing at the coach
                    drawPath(Path().apply {
                        moveTo(size.width + 1, 0f)
                        quadraticTo(size.width * 0.8f, size.height * 0.7f, 0f, size.height * 0.75f)
                        quadraticTo(size.width * 0.6f, size.height, size.width + 1, size.height)
                        close()
                    }, Color.White)
                }
                CompositionLocalProvider(LocalContentColor provides Ink) { // it is white in every theme
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White).edged(RoundedCornerShape(10.dp))
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).heightIn(min = 54.dp, max = 320.dp) // at least, for the tail to be clear of the corner
                        .verticalScroll(key(said.title, said.text) { rememberScrollState() }).padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.Center) {
                        if (said.title != null) {
                            Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (said.verdict != null) Badge(said.verdict, 25.dp, Modifier.padding(end = 8.dp))
                                Text(said.title, style = Type.strong, color = Ink, modifier = Modifier.weight(1f))
                                if (said.eval != null) EvalChip(said.eval, Modifier.padding(start = 8.dp))
                            }
                        }
                        Text(buildAnnotatedString {
                            append(said.text.substringBefore(MARK))
                            if (MARK in said.text) { appendInlineContent(MARK, said.verdict!!.title); append(said.text.substringAfter(MARK)) }
                        }, style = Type.body, color = Ink, inlineContent = if (MARK !in said.text) emptyMap() else mapOf(MARK to
                            InlineTextContent(Placeholder(17.sp, 17.sp, PlaceholderVerticalAlign.TextCenter)) { Image(painterResource(said.verdict!!.look.badge), null, Modifier.fillMaxSize()) }))
                    }
                }
            }
        }
    }
}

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

/** A player's picture, or a pawn until it is there. */
@Composable
fun Avatar(url: String?, size: Dp, corners: Dp = 4.dp) {
    val shown = rememberPicture(url)
    Box(Modifier.size(size).clip(RoundedCornerShape(corners)).background(Color(0xFFE6E5E3)), contentAlignment = Alignment.Center) {
        if (shown != null) Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Image(painterResource(R.drawable.avatar_pawn), null, Modifier.fillMaxSize(0.778f))
    }
}

/** Something small that says what it is when it is tapped. It keeps clear of what is beside it. */
@Composable
fun Hint(said: String, content: @Composable () -> Unit) = Tip(said) { show ->
    Box(Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(5.dp)).clickable(onClickLabel = said, onClick = show).padding(horizontal = 3.dp, vertical = 1.dp)
        .heightIn(min = 16.dp), Alignment.Center) { content() }
}

/** `content` with words over it once it calls `show`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tip(said: String, content: @Composable (show: () -> Unit) -> Unit) {
    val tip = rememberTooltipState()
    val scope = rememberCoroutineScope()
    TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        { PlainTooltip(containerColor = palette.bar, contentColor = palette.textPrimary) { Text(said, style = Type.caption) } }, tip) { content { scope.launch { tip.show() } } }
}

/** The picture a player chose to have by their name, if they did. */
@Composable
fun Flair(player: Player?) {
    val picture = rememberPicture(player?.flair ?: return) ?: return
    Hint(player.flairName ?: "Flair") { Image(picture.asImageBitmap(), null, Modifier.size(16.dp)) }
}

/** The badge of a paying member. */
@Composable
fun MemberBadge(player: Player?, modifier: Modifier = Modifier) {
    val (badge, said) = when (player?.membership) {
        "gold" -> R.drawable.member_gold to "Gold member"
        "platinum" -> R.drawable.member_platinum to "Platinum member"
        "diamond" -> R.drawable.member_diamond to "Diamond member"
        else -> return
    }
    Image(painterResource(badge), said, modifier.size(16.dp))
}

@Composable
fun rememberPlayer(library: Library, name: String, game: Game? = null): Player? =
    if (game?.imported == true && !library.isLinked(name)) null // someone on Chess.com with that name need not be them
    else produceState(library.knownPlayer(name), name) { library.player(name).collect { value = it } }.value

/** A picture from the web, kept on the phone; null until it is there. */
@Composable
fun rememberPicture(url: String?): Bitmap? {
    val cache = LocalContext.current.cacheDir
    return produceState(url?.let(pictures::get), url) { value = url?.let { picture(it, cache) } }.value
}

private val pictures = LruCache<String, Bitmap>(120)

/** Reads those of the pictures that are on the phone, for showing them from the first frame on. */
suspend fun readPictures(urls: List<String>, cache: File) = urls.forEach { if (pictures.get(it) == null && pictureFile(it, cache).exists()) picture(it, cache) }

private fun pictureFile(url: String, cache: File) = File(cache, "avatar-${url.hashCode()}")

/** The picture at `url`, from the cache folder once it has been loaded; null if it cannot be. */
private suspend fun picture(url: String, cache: File): Bitmap? = withContext(Dispatchers.IO) {
    val file = pictureFile(url, cache)
    runCatching {
        if (!file.exists()) {
            val partial = File.createTempFile("avatar", null, cache)
            URL(url).openStream().use { from -> partial.outputStream().use(from::copyTo) }
            partial.renameTo(file)
        }
        BitmapFactory.decodeFile(file.path).also { it.setHasMipMap(true); pictures.put(url, it) } // smooth where it is shown small
    }.getOrNull()
}

/** The flag of one of Chess.com's country codes; nothing for the few that have none. */
@Composable
fun Flag(country: String, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val image = remember(country) { runCatching { assets.open("flags/${country.uppercase()}.webp").use(BitmapFactory::decodeStream).asImageBitmap() }.getOrNull() }
    if (image != null) Image(image, null, modifier.size(16.dp, 12.dp))
}

// The codes that are Chess.com's own.
private val OWN_COUNTRIES = mapOf("XA" to "Canary Islands", "XB" to "Basque Country", "XC" to "Catalonia", "XE" to "England", "XG" to "Galicia", "XK" to "Kosovo",
    "XO" to "Olympic", "XP" to "Paralympic", "XS" to "Scotland", "XT" to "Chinese Taipei", "XW" to "Wales", "XX" to "International")

fun countryName(code: String): String = OWN_COUNTRIES[code.uppercase()] ?: Locale.forLanguageTag("und-$code").getDisplayCountry(Locale.ENGLISH)

/** How a screen shares out the room its board leaves. */
enum class BoardSpace {
    COACH, // most of it over the board, for what the coach says; below sits in the middle of the rest
    PLAYERS, // the board in the middle, with note and below in the middle of the rest
}

/**
 * A screen around a board, for any window: one above the other, or the board beside the rest where the window is wider
 * than tall. Where everything is depends on the window and on top, below and bottom, which must keep their heights; never on
 * note, which gets the room there is, so nothing moves when what it says changes. note: ends right above the board.
 * gauge: a narrow strip along the board's left edge, as tall as the board.
 */
@Composable
fun BoardLayout(space: BoardSpace, top: @Composable () -> Unit, board: @Composable () -> Unit, below: @Composable () -> Unit,
                bottom: @Composable () -> Unit, gauge: (@Composable () -> Unit)? = null, note: @Composable () -> Unit = {}) = Screen(flat = space == BoardSpace.PLAYERS) {
    val bar = palette.bar
    val behind = if (space != BoardSpace.PLAYERS || palette.pictured) Modifier
        else Modifier.drawBehind { drawRect(bar, Offset(0f, -size.height), Size(size.width, size.height * 2)) } // the status bar's part too
    Layout(listOf({ Column(behind) { top() } }, { Box(contentAlignment = Alignment.BottomCenter) { note() } }, { Box(propagateMinConstraints = true) { board() } },
        { Box(propagateMinConstraints = true) { below() } }, { Column { bottom() } },
        { Box(propagateMinConstraints = true) { gauge?.invoke() } }), Modifier.fillMaxSize()) { measurables, window ->
        val (tops, notes, boards, belows, bottoms) = measurables
        val (width, height) = window.maxWidth to window.maxHeight
        val wide = width > height
        // Beside the board the rest keeps a readable width.
        val strip = if (gauge == null) 0 else 16.dp.roundToPx()
        val beside = minOf(height + strip, width - 260.dp.roundToPx())
        val column = Constraints.fixedWidth(if (wide) width - beside else width)
        val over = tops[0].measure(column)
        val under = bottoms[0].measure(column)
        val low = belows[0].measure(column)
        val players = space == BoardSpace.PLAYERS && !wide // then the rest is for both of them
        val free = maxOf(0, height - over.height - under.height - if (players) 0 else low.height)
        val least = if (players) minOf(2 * low.height, free / 2)
            else minOf((if (space == BoardSpace.COACH) 112.dp else 56.dp).roundToPx(), free * 3 / 10)
        val side = if (wide) beside - strip else minOf(width - strip, free - least)
        val spare = if (wide) free else free - side
        val gap = if (players) 0 else 8.dp.roundToPx()
        val noteRoom = when {
            wide -> spare
            space == BoardSpace.COACH -> maxOf(least, spare * 2 / 3)
            else -> maxOf(least, spare / 2)
        }
        val said = notes[0].measure(Constraints(column.minWidth, column.maxWidth, 0, maxOf(0, noteRoom - 2 * gap)))
        val squares = boards[0].measure(Constraints.fixed(side, side))
        val gauged = measurables[5][0].measure(Constraints.fixed(strip, side))
        layout(width, height) {
            val x = if (wide) beside else 0
            over.place(x, 0)
            under.place(x, height - under.height)
            val left = if (wide) 0 else (width - side - strip) / 2
            val boardTop = if (wide) (height - side) / 2 else over.height + noteRoom
            gauged.place(left, boardTop)
            squares.place(left + strip, boardTop)
            said.place(x, over.height + if (players) (noteRoom - said.height) / 2 else noteRoom - gap - said.height)
            val belowAt = over.height + noteRoom + if (wide) 0 else side
            low.place(x, belowAt + if (players) (spare - noteRoom - low.height) / 2 else if (space == BoardSpace.COACH && !wide) (spare - noteRoom) / 2 else 0)
        }
    }
}

/** A group of settings or facts with a title. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(title, style = Type.label, color = palette.textMuted, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.raised), content = content)
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

/** The app's text input, Material's. submit: what the keyboard's action does; without it there can be several lines. */
@Composable
fun Input(text: TextFieldState, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, problem: String? = null,
          action: ImeAction = ImeAction.Default, icon: Int? = null, submit: (() -> Unit)? = null) =
    OutlinedTextField(text, modifier, textStyle = Type.body, label = label?.let { { Text(it) } }, placeholder = hint?.let { { Text(it) } },
        leadingIcon = icon?.let { { Icon(painterResource(it), null, Modifier.size(20.dp)) } },
        trailingIcon = if (submit != null && text.text.isNotEmpty()) ({ IconAction(R.drawable.ic_close, "Clear") { text.clearText() } }) else null,
        supportingText = problem?.let { { Text(it) } }, isError = problem != null,
        keyboardOptions = if (submit != null) KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = action) else KeyboardOptions.Default,
        onKeyboardAction = submit?.let { done -> KeyboardActionHandler { done() } },
        lineLimits = if (submit != null) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(4, 8),
        shape = RoundedCornerShape(16.dp))
