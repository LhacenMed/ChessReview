package com.lhacenmed.chessreview.ui.board

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// How a board moves. Every effect is a function of the time since it began, in milliseconds, with lengths in squares and
// angles in degrees clockwise.

private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
internal fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
internal fun easeInOut(x: Float) = (1 - cos(PI.toFloat() * x)) / 2
internal fun mix(from: Float, to: Float, x: Float) = from + (to - from) * x

/** Where a piece is drawn: its square's top left corner, its size and lean, both about a point `pivot` of the way down the
 *  middle of the square. */
internal class Pose(val at: Offset, val scale: Float = 1f, val angle: Float = 0f, val pivot: Float = 0f, val tall: Float = 1f)

/** How far a spring of Material's motion scheme has gone after t ms: a little past 1, then back. */
internal fun spring(t: Float, damping: Float, stiffness: Float): Float {
    if (t <= 0) return 0f
    val pull = sqrt(stiffness)
    val swing = pull * sqrt(1 - damping * damping)
    val s = t / 1000
    return 1 - exp(-damping * pull * s) * (cos(swing * s) + damping * pull / swing * sin(swing * s))
}

internal const val TRAVEL = 200f // until it first gets there
private const val SETTLED = 450f
private const val TRAIL_ENDS = TRAVEL + 333f // chess.com's Dynamic trail fades for 300 ms once its 180 ms move is done
private const val QUICK = 200f // where moves follow each other fast, with nothing but the slide
private const val LEAN = 4.1f // for each column crossed
private const val MOST_LEAN = 12f
internal const val HELD_SCALE = 1.15f
private const val TAKEN_FROM = 240f
private const val TAKEN_TO = 470f

/**
 * A piece on its way to the square `to`, from a place as squareTopLeft gives it, White at the bottom. quick: without the
 * effects. lean: what it leant when it was dropped there, null for one that was not held. taken: what it takes, and where.
 * plain: a slide and nothing more, as chess.com's animations other than Dynamic. springy: Material's expressive spring,
 * not chess.com's ease-in-out. playful: chess.com's Playful, whose times are in milliseconds (its tempo is 1).
 */
internal class Flight(
    val from: Offset, val to: Int, val began: Float, val quick: Boolean = false, val lean: Float? = null, val taken: Pair<Int, Char>? = null,
    val plain: Boolean = false, private val springy: Boolean = false, val playful: Boolean = false, val dusty: Boolean = false,
) {
    private val end = squareTopLeft(to, false, 1f)
    val way = end - from
    private val trailed = !plain && !quick && lean == null && !playful
    val travel = Playful.travel(hypot(way.x, way.y))
    /** When a Playful piece lands, for its square to pop: at once for one put down by hand. */
    val landing = if (lean != null) 0f else travel
    val lasts = when {
        plain -> TRAVEL
        quick -> QUICK
        playful -> maxOf(if (lean != null) 500f else 8.5f * travel, landing + if (taken != null) Playful.TAKEN else Playful.DUST)
        else -> maxOf(if (taken != null) TAKEN_TO else SETTLED, if (trailed) TRAIL_ENDS else 0f)
    }

    /** sideways: 1, or -1 on a board turned around. */
    fun pose(t: Float, sideways: Int): Pose {
        // Material's springs: the fast one that hardly swings, and the expressive one; or chess.com's ease-in-out.
        val done = when {
            t >= lasts -> 1f
            quick || lean != null -> spring(t, 0.9f, 1400f)
            playful -> Playful.circ(part(t, 0f, travel))
            springy -> spring(t, 0.8f, 380f)
            else -> EASE_IN_OUT.transform(part(t, 0f, TRAVEL))
        }
        val at = from + way * done
        return when {
            quick || plain -> Pose(at)
            lean != null && playful -> Pose(at, Playful.dropped(t), if (taken != null) Playful.wobble(t) else 0f, 1f)
            lean != null -> Pose(at, mix(HELD_SCALE, 1f, done), swing(lean, t))
            playful -> Pose(at, Playful.swell(t, travel), Playful.tip(t, travel, way.x * sideways * 4) + if (taken != null) Playful.wobble(t - travel) else 0f, Playful.PIVOT)
            else -> Pose(at, swell(t), lean(t) * (way.x * sideways * LEAN).coerceIn(-MOST_LEAN, MOST_LEAN))
        }
    }

    /** How strong chess.com's Dynamic trail behind it is: whole while it travels, then fading out; 0 for none. */
    fun trail(t: Float) = if (!trailed || t >= TRAIL_ENDS) 0f else if (t < TRAVEL) 1f else 1 - TRAIL_FADE.transform(part(t, TRAVEL, TRAIL_ENDS))
}

private val EASE_IN_OUT = CubicBezierEasing(0.42f, 0f, 0.58f, 1f) // CSS's ease-in-out, chess.com's for a moving piece
private val TRAIL_FADE = CubicBezierEasing(0f, 0f, 0.58f, 1f) // CSS's ease-out

/** Chess.com's Playful animation, as its code has it. */
internal object Playful {
    const val PIVOT = 0.27f // what a moving piece grows and tips about, of the way down its square
    const val TRAIL = 150f // how long the streak behind a piece takes to catch up once it is there
    const val KICK = 200f // a taken piece is knocked half a square aside, then flies off
    const val FLIGHT = 450f
    const val TAKEN = KICK + FLIGHT
    const val DUST = 420f

    /** A move takes 15 ms a square, from 80 to 200. */
    fun travel(squares: Float) = (squares * 15f).coerceIn(80f, 200f)
    fun circ(x: Float) = sqrt(1 - (x - 1) * (x - 1))
    private fun elastic(x: Float, decay: Float, period: Float) =
        if (x <= 0f || x >= 1f) x.coerceIn(0f, 1f) else 1 - 2f.pow(-decay * x) * cos(2 * PI.toFloat() * x / period)
    private fun backOut(x: Float) = (x - 1).let { 1 + 2.70158f * it * it * it + 1.70158f * it * it }

    /** A moving piece grows by half on its way, then springs back. */
    fun swell(t: Float, travel: Float) = when {
        t <= 0f || t >= 8.5f * travel -> 1f
        t < travel -> 1 + 0.5f * easeOut(t / travel)
        else -> 1.5f - 0.5f * elastic((t - travel) / (7.5f * travel), 12f, 0.3f)
    }

    /** It tips by `peak`, 4 degrees for each file crossed, straightens, goes past upright and back. */
    fun tip(t: Float, travel: Float, peak: Float): Float {
        val e = t / (2 * travel)
        if (e <= 0f || e >= 1f) return 0f
        if (e < 0.5f) return (e / 0.5f).let { if (it < 0.8f) peak * (1 - it / 0.8f) else -peak * (it - 0.8f) / 0.2f }
        val n = (e - 0.5f) / 0.5f
        return -1.8f * peak * n * (1 - n) * (1 - n)
    }

    /** A picked piece pops up a quarter bigger and settles. */
    fun picked(t: Float) = when {
        t < 100f -> 1 + 0.25f * easeOut(part(t, 0f, 100f))
        t < 300f -> 1.25f - 0.25f * backOut((t - 100f) / 200f)
        else -> 1f
    }

    /** The piece that takes shakes for 300 ms from where it lands, about 4 degrees each way, and settles in 200. */
    fun wobble(t: Float): Float {
        if (t <= 0f || t >= 500f) return 0f
        val back = part(t, 300f, 500f).let { 1 - if (it < 0.5f) 4 * it * it * it else 1 - (2 - 2 * it).pow(3) / 2 }
        return -4f * sin(2 * PI.toFloat() * minOf(t, 300f) / 170f) * back
    }

    /** A piece it can take, or one beside where the other side landed: it stretches, hops and shakes. up: -1 on a board turned around. */
    fun wiggle(t: Float, at: Offset, way: Int, up: Int): Pose {
        if (t <= 0f || t >= 600f) return Pose(at)
        fun rise(up: Float, down: Float) = if (t >= up + down) 0f else if (t < up) 1 - (1 - t / up).pow(4) else 1 - backOut((t - up) / down)
        val turn = sin(minOf(t, 400f) / 1000 * 2 * PI.toFloat() * 4) * 4 * (1 - easeOut(part(t, 400f, 550f)))
        return Pose(at - Offset(0f, 0.125f * rise(250f, 150f) * up), 1f, turn * way, 1f, 1 + 0.1f * rise(150f, 450f))
    }

    // How a king in check is lifted: per cent of the time and its size, its rise two thirds of what it grows.
    private val LIFT = floatArrayOf(0f, 1f, 3.2f, 1.1076f, 5.36f, 1.19f, 7.69f, 1.2267f, 9.99f, 1.2049f, 12.47f, 1.1533f, 15.97f, 1.1118f,
        19.86f, 1.1374f, 24.45f, 1.1691f, 29.88f, 1.1481f, 33.25f, 1.1404f, 41.89f, 1.1548f, 49.87f, 1.1476f, 56.88f, 1.151f, 84.21f, 1.15f, 92.1f, 1.075f, 100f, 1f)
    const val CHECKED = 950f

    /** A king in check is lifted and trembles. */
    fun checked(t: Float, at: Offset, up: Int): Pose {
        if (t <= 0f || t >= CHECKED) return Pose(at)
        val p = t / CHECKED * 100
        var i = 2
        while (LIFT[i] < p) i += 2
        val size = mix(LIFT[i - 1], LIFT[i + 1], (p - LIFT[i - 2]) / (LIFT[i] - LIFT[i - 2]))
        val tremble = if (t < 800f) 3.1f * sin(2 * PI.toFloat() * t / 160f) else 0f
        return Pose(at - Offset(0f, 0.6667f * (size - 1) * up), size, tremble, 0.5f)
    }

    const val HELD = 1.3f // a dragged piece's size
    /** A dragged piece grows to HELD, a little past it first. */
    fun lifted(t: Float) = 1 + (HELD - 1) * elastic((t / 500f).coerceAtMost(1f), 10f, 0.3f)
    /** A dropped piece springs back from HELD to its size in 500 ms. */
    fun dropped(t: Float) = HELD - (HELD - 1) * elastic((t / 500f).coerceAtMost(1f), 11f, 0.35f)

    // A hint dot's size over its first 500 ms, every 3.3 per cent: a spring past full and back.
    private val HINT = floatArrayOf(0f, 0.3126f, 0.685f, 1f, 1.1984f, 1.2728f, 1.25f, 1.1718f, 1.0787f, 1f, 0.9504f, 0.9318f, 0.9375f, 0.957f, 0.9803f, 1f,
        1.0124f, 1.017f, 1.0156f, 1.0107f, 1.0049f, 1f, 0.9969f, 0.9957f, 0.9961f, 0.9973f, 0.9988f, 1f, 1.0008f, 1.0011f, 1f)
    fun hint(t: Float): Float {
        if (t >= 500f) return 1f
        val at = (t / 500f * 30).coerceAtLeast(0f)
        return mix(HINT[at.toInt()], HINT[minOf(at.toInt() + 1, 30)], at - at.toInt())
    }
    fun hintShown(t: Float, clamp: Boolean = true) = HINT_IN.transform((t / 150f).coerceIn(0f, 1f)).let { if (clamp) it.coerceIn(0f, 1f) else it }
    private val HINT_IN = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

    const val PROMOTED = 870f
    const val PROMOTED_IMPACT = 437.37f // when the promoted piece comes down past its size: the sparkles and the board's jolt
    /** A promoted piece, 120 ms after it lands, grows a quarter and rises a tenth of a square in 250 ms, then springs back in 500: its size and rise. */
    fun promoted(t: Float): Pair<Float, Float> {
        val up = (t - 120f) / 250f
        val back = (t - 370f) / 500f
        val n = if (up <= 0f || back >= 1f) 0f else if (up < 1f) 1 - 2f.pow(-10 * up) else 1 - elastic(back, 10f, 0.3f)
        return 1 + 0.25f * n to 0.1f * n
    }
    /** The board's jolt as a promoted piece of ours comes down: 300 ms, in squares. */
    fun jolt(t: Float): Offset {
        if (t <= 0f || t >= 300f) return Offset.Zero
        val a = t / 1000
        val fade = (1 - t / 300f).pow(3) * 0.05f
        return Offset((sin(95 * a) + 0.45f * sin(41 * a)) * fade, (0.65f * cos(113 * a) + 0.3f * sin(71 * a)) * fade)
    }

    /** The square of a king in check grows 15 per cent in 50 ms and settles in 250. */
    fun checkSquare(t: Float) = when {
        t <= 0f || t >= 300f -> 1f
        t < 50f -> 1 + 0.15f * t / 50f
        else -> 1.15f - 0.15f * CHECK_SETTLE.transform((t - 50f) / 250f)
    }
    private val CHECK_SETTLE = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    /** Then its red, at 0.55, breathes down to 0.25 and back every 2 s, for as long as the check lasts. */
    fun checkRed(t: Float): Float {
        val cycle = ((t - 400f) / 2000f).let { if (it <= 0f) return 0.55f else it - it.toInt() }
        return if (cycle < 0.5f) 0.55f - 0.3f * BREATH.transform(cycle * 2) else 0.25f + 0.3f * BREATH.transform(cycle * 2 - 1)
    }
    private val BREATH = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

    /** The square a piece lands on pops a tenth bigger. */
    fun pop(t: Float) = when {
        t <= 0f || t >= 350f -> 1f
        t < 100f -> 1 + 0.1f * POP_UP.transform(t / 100f)
        t < 150f -> 1.1f
        else -> 1.1f - 0.1f * POP_DOWN.transform((t - 150f) / 200f)
    }
    private val POP_UP = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    private val POP_DOWN = CubicBezierEasing(0f, 0.55f, 0.45f, 1f)

    /** How the board shakes as a piece is taken, harder for a bigger catch: across, down, and its turn. */
    fun shake(t: Float, impact: Float): Triple<Float, Float, Float> {
        if (t <= 0f || t >= 250f) return Triple(0f, 0f, 0f)
        val c = minOf(t, 150f) / 1000 * 8 * impact
        val fade = (1 - part(t, 150f, 250f)).let { it * it * it } * -0.5f
        fun noise(seed: Float) = 0.6f * sin(2.1f * c + seed) + 0.4f * sin(3.7f * c + 1.7f * seed)
        return Triple(0.035f * impact * noise(13.37f) * fade, 0.035f * impact * noise(800.85f) * fade, 0.35f * impact * noise(101f) * fade)
    }

    /** How hard the board shakes: the more the taken piece is worth than the one taking it. */
    fun impact(taken: Char, taking: Char): Float {
        fun worth(piece: Char) = when (piece.lowercaseChar()) { 'p' -> 1; 'r' -> 4; 'q' -> 5; else -> 3 }
        return when (val more = worth(taken) - worth(taking)) { 1 -> 1.5f; 2 -> 2f; 3 -> 3f; else -> if (more >= 4) 4f else 1f }
    }
}

/** It leans into its move, swings past upright where it stops, and comes to rest. */
internal fun lean(t: Float) = when {
    t < 130f -> 1 - part(t, 0f, 130f).let { (1 - it) * (1 - it) }
    t < 175f -> cos(PI.toFloat() * part(t, 130f, 175f))
    else -> easeInOut(part(t, 175f, 275f)) - 1
}

/** It comes up from the board, and goes back down once it is there. */
internal fun swell(t: Float) = 1 + 0.115f * (if (t < 170f) easeOut(part(t, 0f, 120f)) else 1 - easeInOut(part(t, 170f, 262f)))

/** The size and the strength of what was taken: it is there until the other has settled, then bursts. */
internal fun burst(t: Float): Pair<Float, Float> = easeInOut(part(t, TAKEN_FROM, TAKEN_TO)).let { 1 + 0.9f * it to 1 - it }

/** The jolt of a piece that is picked, and of a king in check, who takes a moment to see it. */
internal fun jolt(t: Float, peak: Float = 0f) = 1 + 0.16f * part(t, peak - 25, peak) * (1 - easeOut(part(t, peak, peak + 110)))
internal const val NOTICED = 65f

internal const val CHECK = 1600f
internal fun shiver(t: Float) = if (t > CHECK) 0f else 2f * sin(2 * PI.toFloat() * t / 200f) * (1 - part(t, 1400f, CHECK))

/** The strength of the red under a king in check, which goes in two steps. */
internal fun alarm(t: Float) = 1 - 0.53f * easeInOut(part(t, 250f, 920f)) - 0.47f * easeInOut(part(t, 1200f, CHECK))

// A hanging piece's swing, as that of a spring: it lags behind the hand, and overshoots.
private const val STIFFNESS = 475f
private const val DAMPING = 21.5f
private const val DRAG = 0.82f // degrees for a speed of one square a second
private const val PLAYFUL_LEAN = 0.4526f // chess.com's 0.0062 degrees a pixel a second, on its 73-pixel squares
private fun swing(angle: Float, t: Float) = (t / 1000).let { angle * exp(-DAMPING / 2 * it) * cos(19f * it) }

/** The piece under the finger. It follows the finger closely, rather than being stuck to it. */
internal class Held(var at: Offset, val playful: Boolean = false) {
    var finger = at
    var clock = 0f // how long it has been held
    private val path = ArrayDeque<Pair<Float, Offset>>() // Playful: where it was over the last 220 ms, for its ribbon
    /** Its ribbon: the way it came over the last 220 ms, oldest first, so the ribbon pulls in when it stops. */
    val ribbon: List<Offset> get() {
        val (time, at) = path.firstOrNull() ?: return emptyList()
        val next = path.getOrNull(1) ?: return emptyList()
        return listOf(at + (next.second - at) * ((clock - 220f - time) / (next.first - time)).coerceIn(0f, 1f)) + path.drop(1).map { it.second }
    }
    var angle = 0f; private set
    private var turning = 0f

    fun advance(ms: Float, sideways: Int) {
        var left = ms.coerceAtMost(64f)
        while (left > 0) { // in small steps, for the spring to stay true at any frame rate
            val step = minOf(left, 4f)
            val by = (finger - at) * (1 - exp(-step / 22f))
            at += by
            if (playful) { // chess.com's: it leans into the way it goes, 0.45 degrees for a square a second, catching up in 90 ms
                val lean = (PLAYFUL_LEAN * sideways * by.x / step * 1000).coerceIn(-20f, 20f)
                angle = lean + (angle - lean) * exp(-step / 90f)
            } else {
                val rest = (-DRAG * sideways * by.x / step * 1000).coerceIn(-16f, 16f)
                turning += (STIFFNESS * (rest - angle) - DAMPING * turning) * step / 1000
                angle += turning * step / 1000
            }
            left -= step
        }
        clock += ms
        if (playful) {
            path.addLast(clock to at)
            while (path.size > 2 && path[1].first <= clock - 220f) path.removeFirst()
        }
    }
}

/** A name and a mark over a square, which then become its badge: for a great move, and for how the game ended. */
internal object Praise {
    const val LASTS = 1080f
    fun shown(t: Float) = easeOut(part(t, 20f, 200f))
    /** How far it has become the badge. */
    fun gathered(t: Float) = easeInOut(part(t, 800f, LASTS))
}

internal const val ENDING_AFTER = 130f // the game's last move comes first

internal const val RING_AFTER = 300f // the ring of a move being judged waits for the piece to settle
internal fun ringSize(t: Float) = easeOut(part(t, RING_AFTER, RING_AFTER + 280f))
internal const val JUDGED = 220f

/** What moves on a board, all on one clock, which only runs while something does. */
internal class Motion {
    var now by mutableFloatStateOf(0f); private set
    var flights = emptyList<Flight>(); private set
    var held: Held? = null
    var wiggles = emptyMap<Int, Float>() // Playful: the pieces beside where the other side landed, and when they start
    var promoted: Triple<Int, Float, Boolean>? = null // Playful: the square a pawn was promoted on, when it landed, and whether it is ours
    var endless = false // a ring is turning
    private var end = 0f

    fun lasting(ms: Float) { end = maxOf(end, now + ms) }

    /** Sets pieces off. Those still on their way to other squares go on. */
    fun fly(next: List<Flight>, stays: (Int) -> Boolean) {
        flights = flights.filter { now - it.began < it.lasts && stays(it.to) && next.none { other -> other.to == it.to } } + next
        next.forEach { lasting(it.lasts) }
    }

    /** Runs the clock, as fast as the phone's setting for animations has it. */
    suspend fun run(sideways: Int) = run { sideways }

    suspend fun run(sideways: () -> Int) {
        val slower = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        var last = withFrameMillis { it }
        while (endless || held != null || now < end) withFrameMillis {
            val passed = (it - last).toFloat()
            last = it
            held?.advance(passed, sideways())
            now = if (slower > 0) now + passed / slower else if (endless || held != null) maxOf(end, now + passed) else end
        }
    }
}
