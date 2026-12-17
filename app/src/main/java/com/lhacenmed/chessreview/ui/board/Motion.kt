package com.lhacenmed.chessreview.ui.board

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
import kotlin.math.sin
import kotlin.math.sqrt

// How a board moves. Every effect is a function of the time since it began, in milliseconds, with lengths in squares and
// angles in degrees clockwise. The numbers were measured frame by frame on Chess.com's app.

private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
internal fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
internal fun easeInOut(x: Float) = (1 - cos(PI.toFloat() * x)) / 2
internal fun mix(from: Float, to: Float, x: Float) = from + (to - from) * x

/** Where a piece is drawn: its square's top left corner, its size and lean, both about a point `pivot` of the way down the
 *  middle of the square. */
internal class Pose(val at: Offset, val scale: Float = 1f, val angle: Float = 0f, val pivot: Float = 0f)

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
private const val QUICK = 200f // where moves follow each other fast, with nothing but the slide
private const val LEAN = 4.1f // for each column crossed
private const val MOST_LEAN = 12f
internal const val HELD_SCALE = 1.15f
private const val TAKEN_FROM = 240f
private const val TAKEN_TO = 470f

/**
 * A piece on its way to the square `to`, from a place as squareTopLeft gives it, White at the bottom. quick: without the
 * effects. lean: what it leant when it was dropped there, null for one that was not held. taken: what it takes, and where.
 */
internal class Flight(val from: Offset, val to: Int, val began: Float, val quick: Boolean = false, val lean: Float? = null, val taken: Pair<Int, Char>? = null) {
    private val end = squareTopLeft(to, false, 1f)
    val way = end - from
    val lasts = if (taken != null && !quick) TAKEN_TO else if (quick) QUICK else SETTLED

    /** sideways: 1, or -1 on a board turned around. */
    fun pose(t: Float, sideways: Int): Pose {
        // Material's springs: the expressive one, and the fast one that hardly swings.
        val done = if (t >= lasts) 1f else if (quick || lean != null) spring(t, 0.9f, 1400f) else spring(t, 0.8f, 380f)
        val at = from + way * done
        return when {
            quick -> Pose(at)
            lean != null -> Pose(at, mix(HELD_SCALE, 1f, done), swing(lean, t))
            else -> Pose(at, swell(t), lean(t) * (way.x * sideways * LEAN).coerceIn(-MOST_LEAN, MOST_LEAN))
        }
    }

    /** The length of the streak behind it. */
    fun trail(t: Float) = if (quick || lean != null || t >= 155f) 0f else (0.72f + 0.48f * hypot(way.x, way.y)) * sin(PI.toFloat() * t / 155f)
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
private fun swing(angle: Float, t: Float) = (t / 1000).let { angle * exp(-DAMPING / 2 * it) * cos(19f * it) }

/** The piece under the finger. It follows the finger closely, rather than being stuck to it. */
internal class Held(var at: Offset) {
    var finger = at
    var angle = 0f; private set
    private var turning = 0f

    fun advance(ms: Float, sideways: Int) {
        var left = ms.coerceAtMost(64f)
        while (left > 0) { // in small steps, for the spring to stay true at any frame rate
            val step = minOf(left, 4f)
            val by = (finger - at) * (1 - exp(-step / 22f))
            at += by
            val rest = (-DRAG * sideways * by.x / step * 1000).coerceIn(-16f, 16f)
            turning += (STIFFNESS * (rest - angle) - DAMPING * turning) * step / 1000
            angle += turning * step / 1000
            left -= step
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
    var endless = false // a ring is turning
    private var end = 0f

    fun lasting(ms: Float) { end = maxOf(end, now + ms) }

    /** Sets pieces off. Those still on their way to other squares go on. */
    fun fly(next: List<Flight>, stays: (Int) -> Boolean) {
        flights = flights.filter { now - it.began < it.lasts && stays(it.to) && next.none { other -> other.to == it.to } } + next
        next.forEach { lasting(it.lasts) }
    }

    /** Runs the clock, as fast as the phone's setting for animations has it. */
    suspend fun run(sideways: Int) {
        val slower = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        var last = withFrameMillis { it }
        while (endless || held != null || now < end) withFrameMillis {
            val passed = (it - last).toFloat()
            last = it
            held?.advance(passed, sideways)
            now = if (slower > 0) now + passed / slower else if (endless || held != null) maxOf(end, now + passed) else end
        }
    }
}
