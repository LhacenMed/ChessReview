package com.lhacenmed.chessreview.ui

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.NavigationEventState
import androidx.navigationevent.compose.rememberNavigationEventState
import com.lhacenmed.chessreview.ui.design.Backdrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Where the app is: a stack of places, each a word and what it is about ("review https://..."). The first stays. */
class Nav(places: List<String>) {
    private val stack = mutableStateListOf<String>().apply { addAll(places) }
    val places: List<String> get() = stack
    val top get() = stack.last()

    fun open(place: String) { if (top != place) stack += place }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Back to `place` if it is open already, else on to it. */
    fun backTo(place: String) {
        val at = stack.lastIndexOf(place)
        if (at < 0) return open(place)
        while (stack.lastIndex > at) stack.removeAt(stack.lastIndex)
    }
}

@Composable
fun rememberNav(first: String) = rememberSaveable(saver = listSaver({ it.places.toList() }, ::Nav)) { Nav(listOf(first)) }

/**
 * Shows the place on top. Navigation 3 keeps the stack's entries and each one's saved state; one [Stage] draws them,
 * live, through every move: opening, going back, and the system's back gesture, during which the place shrinks and
 * follows the finger over the one below, as Android's own back preview does. The place below the top one stays
 * composed, unseen, so a gesture shows it at once. The theme's background is behind them all.
 * [rootBack]: what back does on the first place, when it has something to go back to of its own, as Home's first tab.
 */
@Composable
fun Places(nav: Nav, rootBack: (() -> Unit)? = null, content: @Composable (String) -> Unit) {
    val entries = rememberDecoratedNavEntries(
        // Numbered, as the same place can be open twice: a player's profile from a game of theirs, and so on.
        nav.places.mapIndexed { i, place -> "${i + 1} $place" },
        listOf(rememberSaveableStateHolderNavEntryDecorator(), remember(nav) { onTopOnly(nav) }),
    ) { key -> NavEntry(key) { content(key.substringAfter(' ')) } }
    val stage = remember { Stage() }
    stage.sync(entries)
    val motion = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val canGoBack = nav.places.size > 1
    val back = rememberNavigationEventState(Here, if (canGoBack || rootBack != null) listOf(Here) else emptyList())
    stage.state = back
    val view = LocalView.current
    val rounded = with(LocalDensity.current) { 32.dp.toPx() }
    LaunchedEffect(view) {
        // The window's own corner, which the page has from the moment it is pulled, as Android's preview does.
        stage.corner = (if (Build.VERSION.SDK_INT >= 31) view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() else null) ?: rounded
    }
    LaunchedEffect(back) {
        snapshotFlow { back.transitionState }.collect { now ->
            val event = (now as? NavigationEventTransitionState.InProgress)?.latestEvent ?: return@collect
            if (nav.places.size > 1) stage.held(event) // on the first place, back does what it does, with nothing drawn
        }
    }
    NavigationBackHandler(
        back,
        isBackEnabled = canGoBack || rootBack != null,
        onBackCancelled = { stage.cancel(scope) },
        onBackCompleted = {
            if (nav.places.size > 1) {
                stage.commit()
                nav.back()
            } else rootBack?.invoke()
        },
    )
    LaunchedEffect(stage.move) {
        val move = stage.move ?: return@LaunchedEffect
        if (move.kind == Kind.COMMIT) move.slide.animateTo(1f, tween(SETTLE_MS, easing = STANDARD))
        else {
            launch { move.fade.animateTo(1f, motion.fastEffectsSpec()) }
            move.slide.animateTo(1f, motion.fastSpatialSpec())
        }
        stage.done(move)
    }
    Backdrop(shared = false) {
        for (entry in stage.drawn(entries)) key(entry.contentKey) {
            Page(stage, entry.contentKey) { entry.Content() }
        }
    }
}

/** What the back gesture goes between: one stack, so one kind of place. */
private object Here : NavigationEventInfo()

private enum class Kind { OPEN, CLOSE, COMMIT }

/** A change of place being drawn; [leaving]: the place gone back from, kept on until the move ends. */
private class Move(val kind: Kind, val leaving: NavEntry<String>?, val pose: Pose?) {
    val slide = Animatable(0f)
    val fade = Animatable(0f)
}

/** How far a back gesture is, eased as Android eases it ([q], 0 to 1), how far up or down the finger went, and from which edge. */
private class Pose(val q: Float, val dy: Float, val edge: Int)

/** How a place is drawn this frame. [shaped]: with the window's corners; [around]: its edges fill the screen round it. */
private class Paint(
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val alpha: Float = 1f,
    val scrim: Float = 0f,
    val shaped: Boolean = false,
    val around: Boolean = false,
)

private val Still = Paint()

private class Stage {
    var state: NavigationEventState<*>? = null
    var corner = 0f
    var move by mutableStateOf<Move?>(null)
        private set
    private var shown: List<NavEntry<String>> = emptyList()
    /** The first event of the gesture held now; null when none is. */
    private var start by mutableStateOf<NavigationEvent?>(null)
    private var last: NavigationEvent? = null
    /** A gesture let go short of going back, growing back as [returning] runs from 1 to 0. */
    private var cancelled by mutableStateOf<Pose?>(null)
    private val returning = Animatable(1f)
    /** The gesture just let go to go back, for the move the stack's change starts. */
    private var committed: Pose? = null

    private val top get() = shown.lastOrNull()?.contentKey
    private val below get() = shown.getOrNull(shown.size - 2)?.contentKey

    /** Starts the move the stack's change calls for, in the frame of the change. */
    fun sync(entries: List<NavEntry<String>>) {
        val before = shown
        if (before.map { it.contentKey } == entries.map { it.contentKey }) return
        shown = entries
        if (before.isEmpty()) return
        val wentBack = before.any { it.contentKey == entries.last().contentKey }
        move = when {
            !wentBack -> Move(Kind.OPEN, null, null)
            committed != null -> Move(Kind.COMMIT, before.last(), committed)
            else -> Move(Kind.CLOSE, before.last(), null)
        }
        committed = null
    }

    fun done(move: Move) { if (this.move === move) this.move = null }

    /** What is composed, bottom to top: the place below the top one too, unseen, once no move is going back. */
    fun drawn(entries: List<NavEntry<String>>): List<NavEntry<String>> {
        val move = move
        return when (move?.kind) {
            Kind.CLOSE, Kind.COMMIT -> listOfNotNull(entries.last(), move.leaving)
            else -> listOfNotNull(entries.getOrNull(entries.size - 2), entries.last())
        }
    }

    suspend fun held(event: NavigationEvent) {
        if (start == null) {
            // A new gesture ends what the last one, or a move, was still drawing, as Android does.
            move = null
            cancelled = null
            returning.snapTo(1f)
            start = event
        }
        last = event
    }

    private fun pose(event: NavigationEvent, first: NavigationEvent) =
        Pose(BACK_GESTURE.transform(event.progress), event.touchY - first.touchY, first.swipeEdge)

    /** The gesture held now, read where the page is drawn so it moves in the frame the finger does. */
    private val holding: Pose?
        get() {
            val first = start ?: return null
            val event = (state?.transitionState as? NavigationEventTransitionState.InProgress)?.latestEvent ?: return null
            return pose(event, first)
        }

    /** Let go short of going back: grows back in a quarter second, eased in and out, as the Claude app does. */
    fun cancel(scope: CoroutineScope) {
        val first = start ?: return
        val pose = last?.let { pose(it, first) }
        start = null
        if (pose == null) return
        cancelled = pose
        scope.launch {
            returning.snapTo(1f)
            returning.animateTo(0f, tween(CANCEL_MS, easing = FastOutSlowInEasing))
            if (cancelled === pose) cancelled = null
        }
    }

    fun commit() {
        val first = start ?: return
        committed = last?.let { pose(it, first) }
        start = null
    }

    // As the finger goes up or down, up to half the screen, eased; never nearer than 8dp to the screen's edge.
    private fun Density.lift(height: Float, scale: Float, dy: Float): Float {
        val half = height / 2
        val most = max(0f, height * (1 - scale) / 2 - 8.dp.toPx())
        return sign(dy) * most * DECELERATE.transform(min(abs(dy), half) / half)
    }

    /** The pulled place: shrunk to the middle when pulled from the right, toward the right edge, 8dp in, from the left. */
    private fun Density.pulled(pose: Pose, width: Float, height: Float): Paint {
        val scale = 1 - (1 - SCALE) * pose.q
        val x = if (pose.edge == NavigationEvent.EDGE_RIGHT) 0f else pose.q * max(0f, width * (1 - SCALE) / 2 - 8.dp.toPx())
        return Paint(scale, x, lift(height, scale, pose.dy), shaped = true)
    }

    /** The place below: shrunk with the pulled one, from a little to the left, rising half as far, under a scrim. */
    private fun Density.under(pose: Pose, width: Float, height: Float): Paint {
        val scale = 1 - (1 - SCALE) * pose.q
        return Paint(scale, -ENTER_SHIFT * width, lift(height, scale, pose.dy) * PARALLAX, scrim = SCRIM, shaped = true, around = true)
    }

    /** How the place [key] is drawn this frame; null: not at all. */
    fun Density.paint(key: Any, width: Float, height: Float): Paint? {
        val move = move
        when (move?.kind) {
            // The new place fades in quick as it slides in from a little to the right; the one under drifts left.
            Kind.OPEN -> return when (key) {
                top -> Paint(x = (1 - move.slide.value) * width / OPEN_FROM, alpha = move.fade.value)
                below -> Paint(x = -move.slide.value * width / UNDER)
                else -> null
            }
            // The place left fades off on top as it goes right; the one under drifts back from the left.
            Kind.CLOSE -> return when (key) {
                move.leaving?.contentKey -> Paint(x = move.slide.value * width / CLOSE_TO, alpha = 1 - move.fade.value)
                top -> Paint(x = -(1 - move.slide.value) * width / UNDER)
                else -> null
            }
            // From where the gesture let go: the place below comes up to fill the screen while the one left fades
            // off in the first half, drifting right.
            Kind.COMMIT -> {
                val pose = move.pose ?: return if (key == top) Still else null
                val t = move.slide.value
                return when (key) {
                    move.leaving?.contentKey -> pulled(pose, width, height).let {
                        Paint(it.scale, it.x + ENTER_SHIFT * width * t, it.y, alpha = max(0f, 1 - t / LEAVE_PART), shaped = true)
                    }
                    top -> under(pose, width, height).let {
                        Paint(lerp(it.scale, 1f, t), lerp(it.x, 0f, t), lerp(it.y, 0f, t), scrim = SCRIM * (1 - t), shaped = true, around = true)
                    }
                    else -> null
                }
            }
            null -> {}
        }
        val pose = holding ?: cancelled?.let { Pose(it.q * returning.value, it.dy * returning.value, it.edge) }
        return when {
            key == top -> pose?.let { pulled(it, width, height) } ?: Still
            key == below && pose != null -> under(pose, width, height)
            else -> null
        }
    }
}

@Composable
private fun Page(stage: Stage, key: Any, content: @Composable () -> Unit) {
    val edges = rememberGraphicsLayer()
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                val paint = with(stage) { paint(key, size.width, size.height) } ?: return@drawWithContent
                if (paint.around) {
                    // Its edges reach out to fill the screen round it, so it lies on the screen as one; inside its
                    // rounded corners, what it draws stays.
                    val (w, h) = size
                    val l = center.x - paint.scale * w / 2 + paint.x
                    val t = center.y - paint.scale * h / 2 + paint.y
                    val window = Path().apply { addRoundRect(RoundRect(l, t, l + paint.scale * w, t + paint.scale * h, CornerRadius(stage.corner))) }
                    clipPath(window, ClipOp.Difference) { surround(edges, paint) }
                }
                if (paint.scrim > 0) drawRect(Color.Black.copy(alpha = paint.scrim))
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    // Not placed is not drawn: the place below waits composed, unseen.
                    val paint = with(stage) { paint(key, placeable.width.toFloat(), placeable.height.toFloat()) } ?: return@layout
                    placeable.placeWithLayer(0, 0) {
                        scaleX = paint.scale
                        scaleY = paint.scale
                        translationX = paint.x
                        translationY = paint.y
                        alpha = paint.alpha
                        // The layer is scaled after it is clipped, so the corner is made larger to come out at the window's own.
                        if (paint.shaped) shape = RoundedCornerShape(stage.corner / paint.scale)
                        clip = paint.shaped
                    }
                }
            }
            .drawWithContent {
                if (with(stage) { paint(key, size.width, size.height) }?.around != true) return@drawWithContent drawContent()
                edges.record { this@drawWithContent.drawContent() }
                drawLayer(edges)
            },
    ) { content() }
}

/**
 * Fills the screen round a place drawn as [paint] with its own edges, mirrored out from them: its top bar's colour goes
 * on above it, its bottom's below, its sides' beside it, whatever its colours. Its corners are drawn square under it.
 */
private fun DrawScope.surround(layer: GraphicsLayer, paint: Paint) {
    val (w, h) = size
    val left = center.x - paint.scale * w / 2 + paint.x
    val right = center.x + paint.scale * w / 2 + paint.x
    val top = center.y - paint.scale * h / 2 + paint.y
    val bottom = center.y + paint.scale * h / 2 + paint.y
    fun place(mx: Float, my: Float, pivot: Offset) = withTransform({
        translate(paint.x, paint.y)
        scale(paint.scale, paint.scale, center)
        scale(mx, my, pivot)
    }) { drawLayer(layer) }
    // Mirrored about the edge at [pivot] and stretched [MIRROR] times, so the outermost pixels fill the band.
    fun band(l: Float, t: Float, r: Float, b: Float, mx: Float, my: Float, pivot: Offset) {
        if (r > l && b > t) clipRect(l, t, r, b) { place(mx, my, pivot) }
    }
    place(1f, 1f, center)
    band(left, 0f, right, top, 1f, -MIRROR, Offset.Zero)
    band(left, bottom, right, h, 1f, -MIRROR, Offset(0f, h))
    band(0f, top, left, bottom, -MIRROR, 1f, Offset.Zero)
    band(right, top, w, bottom, -MIRROR, 1f, Offset(w, 0f))
    band(0f, 0f, left, top, -MIRROR, -MIRROR, Offset.Zero)
    band(right, 0f, w, top, -MIRROR, -MIRROR, Offset(w, 0f))
    band(0f, bottom, left, h, -MIRROR, -MIRROR, Offset(0f, h))
    band(right, bottom, w, h, -MIRROR, -MIRROR, Offset(w, h))
}

/**
 * Lets a place's own back handlers hear only while it is on top: the place below stays composed and one gone back from
 * is drawn until it is off, and their handlers would take the gesture. Each place gets a dispatcher of its own under
 * the app's, off from the start unless the place is on top.
 */
private fun onTopOnly(nav: Nav) = NavEntryDecorator<String> { entry ->
    val on = entry.contentKey == "${nav.places.size} ${nav.top}"
    val parent = LocalNavigationEventDispatcherOwner.current
    val owner = remember(parent) {
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher =
                (parent?.let { NavigationEventDispatcher(it.navigationEventDispatcher) } ?: NavigationEventDispatcher()).also { it.isEnabled = on }
        }
    }
    SideEffect { owner.navigationEventDispatcher.isEnabled = on }
    DisposableEffect(owner) { onDispose { owner.navigationEventDispatcher.dispose() } }
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) { entry.Content() }
}

private const val OPEN_FROM = 16
private const val CLOSE_TO = 20
private const val UNDER = 30
private const val SCALE = 0.9f
private const val ENTER_SHIFT = 0.2f
private const val SCRIM = 0.35f
private const val LEAVE_PART = 0.5f
private const val MIRROR = 48f
private const val PARALLAX = 0.5f // how much of the finger's rise and fall the place below follows: half, so it lies deeper
private const val SETTLE_MS = 160
private const val CANCEL_MS = 250
private val STANDARD = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val BACK_GESTURE = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
private val DECELERATE = Easing { 1 - (1 - it) * (1 - it) }
