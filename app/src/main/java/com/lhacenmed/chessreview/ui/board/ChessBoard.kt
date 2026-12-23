package com.lhacenmed.chessreview.ui.board

import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.atan2
import kotlin.math.hypot
import com.lhacenmed.chessreview.settings.PLAYFUL
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.settings.PIECE_ANIMATIONS
import com.lhacenmed.chessreview.settings.DYNAMIC
import com.lhacenmed.chessreview.review.Arrow
import com.lhacenmed.chessreview.ui.design.DrawnSquare
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.chess.squareName
import com.lhacenmed.chessreview.look.BoardLook
import com.lhacenmed.chessreview.review.ArrowKind
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.name
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.ui.design.color
import com.lhacenmed.chessreview.ui.design.look
import kotlin.math.abs

/** Where pieces come from when the board changes from `before` to `after` by a move or two: square now to square
 *  then. Empty for a bigger change, which is shown at once. */
internal fun slides(before: Array<Char?>, after: Array<Char?>): Map<Int, Int> {
    val changed = (0 until 64).filter { before[it] != after[it] }
    if (changed.size > 6) return emptyMap()
    val left = changed.filter { before[it] != null }.toMutableList()
    return buildMap {
        for (square in changed) {
            val piece = after[square] ?: continue
            val from = left.filter { before[it] == piece }.minByOrNull { abs(it % 8 - square % 8) + abs(it / 8 - square / 8) }
                ?: left.singleOrNull { before[it]!! in "Pp" && square / 8 in listOf(0, 7) && before[it]!!.isUpperCase() == piece.isUpperCase() }
                // a pawn that became a piece comes from where it stood, and goes back there from that piece
                ?: left.singleOrNull { piece in "Pp" && square / 8 in listOf(1, 6) && before[it]!!.isUpperCase() == piece.isUpperCase() &&
                    it / 8 in listOf(0, 7) && abs(it / 8 - square / 8) == 1 && abs(it % 8 - square % 8) <= 1 }
                ?: continue
            put(square, from)
            left -= from
        }
    }
}

/**
 * The position in `fen`, with `flipped` putting black at the bottom. Pieces of the side to move are moved by tapping
 * them and then a square, or by dragging; only `legalMoves` (UCI) are played. A promotion asks for the piece first, down
 * the file it happens on, with the pawn already gone from its square.
 */
@Composable
fun ChessBoard(
    fen: String, flipped: Boolean, look: BoardLook, modifier: Modifier = Modifier, marks: Marks = Marks(),
    check: Boolean = false, legalMoves: List<String> = emptyList(), turned: Boolean = false, onPraise: (MoveClass) -> Unit = {}, onMove: (String) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    val board = remember(fen) { parsePlacement(fen.substringBefore(' ')) }
    val white = fen.split(' ')[1] == "w"
    var selected by remember(fen) { mutableStateOf<Int?>(null) }
    var dragAt by remember(fen) { mutableStateOf<Offset?>(null) } // where a piece is dragged to, once the finger moves
    var pressed by remember(fen) { mutableStateOf(false) } // a piece is in hand, perhaps not dragged yet
    var promotions by remember(fen) { mutableStateOf<List<String>>(emptyList()) }
    // What was drawn on each position, there again when it comes back, as on chess.com.
    val notes = remember { mutableStateMapOf<String, Drawn>() }
    val position = fen.split(' ').take(4).joinToString(" ")
    val drawn = notes[position] ?: Drawn()
    val effects = remember { mutableStateListOf<Effect>() } // ripples and flashes, which outlive the position
    var pencil by remember(fen) { mutableStateOf<Mark?>(null) } // what is being drawn
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val taps = remember { longArrayOf(0, -1, 0) } // when the last tap ended, on which square, and how many came one after another
    val rubbing = remember { arrayOfNulls<Job>(1) } // a tap rubs out what was drawn, unless it leads into drawing in another colour
    val verdict = marks.badge?.second
    val badge = verdict?.let { painterResource(it.look.badge) }
    val praiseMark = painterResource(if (verdict == MoveClass.BRILLIANT) R.drawable.mark_brilliant else R.drawable.mark_great) // the badge's own glyph, so it lands as itself
    val endings = marks.endings.mapValues { (_, ending) -> ending to ending.icon?.let { painterResource(it) } }
    val motion = remember { Motion() }
    val sideways = if (flipped) -1 else 1
    val duration = PIECE_ANIMATIONS.toMap()[look.animation] ?: 180
    val tempo = if (duration == 0) 0f else TRAVEL / duration // how much faster than the usual pieces go
    val dynamic = look.animation == DYNAMIC // the trail, ripples, lean and the rest: chess.com's other animations only slide
    val playful = look.animation == PLAYFUL

    // The last position shown, for the pieces to come from, and what was dropped on it.
    val last = remember { arrayOf<Any?>(null, null, 0L) }
    @Suppress("UNCHECKED_CAST")
    val shown = remember(fen) { // when this position came, and whether it was the first or hot on the heels of the last
        val before = last[0] as Array<Char?>?
        val dropped = last[1] as Pair<Int, Held>?
        val clock = SystemClock.uptimeMillis()
        val quick = clock - (last[2] as Long) < 200
        val from = if (before == null) emptyMap() else slides(before, board)
        val taken = if (before == null || from.isEmpty()) null else (0 until 64).firstOrNull { before[it] != null && before[it] != board[it] && it !in from.values }
        if (tempo > 0) motion.fly(from.map { (to, square) ->
            val still = motion.flights.firstOrNull { it.to == square && motion.now - it.began < it.lasts }
            val what = taken?.takeIf { before!![it]!!.isUpperCase() != board[to]!!.isUpperCase() }?.let { it to before!![it]!! }
            val dusty = what != null || from.size == 2 && board[to]!!.lowercaseChar() == 'r' // a capture, or the rook of a castle
            if (dropped != null && dropped.first == square) Flight(dropped.second.at, to, motion.now, lean = dropped.second.angle, taken = what,
                plain = !dynamic && !playful, playful = playful, dusty = dusty)
            else Flight(still?.pose((motion.now - still.began) * tempo, sideways)?.at ?: squareTopLeft(square, false, 1f), to, motion.now, quick, taken = what,
                plain = !dynamic && !playful, springy = look.expressive, playful = playful, dusty = dusty)
        }) { board[it] == before?.get(it) }
        // Playful: where the other side lands, the pieces of the side at the bottom beside it wiggle, but a king in check.
        val ours = !flipped
        motion.wiggles = if (!playful || quick || tempo == 0f) emptyMap() else buildMap {
            for (to in from.keys) if (board[to]!!.isUpperCase() != ours) {
                val lands = motion.flights.firstOrNull { it.to == to }?.let { it.began + it.landing } ?: continue
                for (near in 0 until 64) if (board[near]?.isUpperCase() == ours && maxOf(abs(near % 8 - to % 8), abs(near / 8 - to / 8)) == 1 &&
                    !(check && board[near]!!.lowercaseChar() == 'k')) put(near, lands)
            }
        }
        if (motion.wiggles.isNotEmpty()) motion.lasting(800f)
        // Playful: a pawn that becomes a piece rises; ours sparkles and jolts the board.
        motion.promoted = if (!playful || quick || tempo == 0f || before == null) null
            else from.entries.firstOrNull { (to, square) -> before[square]!! in "Pp" && board[to]!! !in "Pp" }?.let { (to, _) ->
                Triple(to, motion.flights.firstOrNull { it.to == to }?.let { it.began + it.landing } ?: motion.now, board[to]!!.isUpperCase() == ours)
            }
        motion.promoted?.let { motion.lasting(it.second - motion.now + Playful.PROMOTED) }
        last[0] = board
        last[1] = null
        last[2] = clock
        motion.now to (quick || before == null)
    }
    fun since(then: Float) = motion.now - then
    // They come at once, and fade when the piece is put down: those, and the board they were on.
    val hints = if (look.legalMoves) selected?.let { from -> legalMoves.filter { it.startsWith(squareName(from)) }.map(::toSquare).toSet() }.orEmpty() else emptySet()
    val hinted = remember { arrayOf(emptySet<Int>() to board) }
    val fading = remember(hints) {
        val (before, on) = hinted[0]
        hinted[0] = hints to board
        if (hints.isEmpty() && before.isNotEmpty()) Triple(before, on, motion.now).also { motion.lasting(HINTS_FADE) } else null
    }
    val picked = remember(selected) { motion.lasting(if (playful) 600f else 300f); motion.now }
    // Playful: the pieces the picked one can take wiggle.
    val threatened = if (playful) selected?.let { from -> legalMoves.filter { it.startsWith(squareName(from)) }.map(::toSquare).filter { board[it] != null }.toSet() }.orEmpty() else emptySet()
    val alarmed = remember(fen, check) { if (check) motion.lasting(CHECK); motion.now }
    // When the verdict came, or null where it was there from the start.
    val judging = remember(fen) { booleanArrayOf(false) }
    val judgedAt = remember(fen, verdict) {
        if (marks.badge != null && verdict == null) judging[0] = true
        motion.lasting(JUDGED)
        motion.now.takeIf { judging[0] && verdict != null }
    }
    val celebrated = remember(fen) { booleanArrayOf(false) } // once, though the engine may change its mind
    val praised = remember(fen, verdict) {
        motion.now.takeIf { !celebrated[0] && (verdict == MoveClass.GREAT || verdict == MoveClass.BRILLIANT) && !shown.second }?.also { celebrated[0] = true; motion.lasting(Praise.LASTS) }
    }
    val undecided = remember(fen) { booleanArrayOf(false) } // the position stood here before its result
    val ended = remember(fen, marks.endings) {
        if (marks.endings.isEmpty()) { undecided[0] = true; return@remember null }
        val wait = if (undecided[0]) 0f else ENDING_AFTER
        (motion.now + wait).takeIf { tempo > 0 && (undecided[0] || !shown.second) }?.also { motion.lasting(wait + Praise.LASTS) }
    }
    LaunchedEffect(praised) { if (praised != null) onPraise(verdict!!) }
    var letGo by remember { mutableStateOf<Pair<Int, Float>?>(null) } // the square of the last drop, and when
    motion.endless = marks.badge != null && verdict == null || check && playful // Playful's check breathes while it lasts
    LaunchedEffect(fen, selected, check, verdict, marks.endings, motion.endless, dragAt != null, pressed, letGo, promotions, effects.lastOrNull()) { motion.run(sideways) }
    val rippling by rememberUpdatedState(dynamic) // read by the gesture, which outlives a composition
    val playfulNow by rememberUpdatedState(playful)
    fun flash(square: Int, kind: Vfx) {
        if (kind != Vfx.ILLEGAL && !rippling) return
        effects.removeAll { since(it.began) > ILLEGAL_LASTS }
        effects += Effect(square, kind, motion.now)
        motion.lasting(ILLEGAL_LASTS)
    }

    // The gesture outlives a composition: it reads these, not the values it started with.
    val legal by rememberUpdatedState(legalMoves)
    val play by rememberUpdatedState(onMove)
    fun movesFrom(square: Int) = legal.filter { it.startsWith(squareName(square)) }
    /** Plays from -> to if legal; false if it is not a move. */
    fun tryMove(from: Int, to: Int): Boolean {
        val candidates = legal.filter { it.startsWith(squareName(from) + squareName(to)) }
        when {
            candidates.size == 1 -> play(candidates[0])
            candidates.size > 1 -> promotions = candidates
        }
        return candidates.isNotEmpty()
    }

    /** The pawn goes back to where it stood. */
    fun dismiss() {
        val move = promotions.firstOrNull() ?: return
        promotions = emptyList()
        motion.fly(listOf(Flight(squareTopLeft(toSquare(move), false, 1f), fromSquare(move), motion.now))) { true }
    }
    BackHandler(promotions.isNotEmpty(), ::dismiss)

    val description = "Board, ${if (white) "white" else "black"} to move"
    BoxWithConstraints(modifier, propagateMinConstraints = true) {
    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            if (!playful) return@graphicsLayer
            val now = motion.now // read, for the board to shake as the clock runs
            val (x, y, turn) = motion.flights.firstNotNullOfOrNull { flight ->
                flight.taken?.takeIf { flight.playful && !flight.quick }?.let { (_, piece) -> board[flight.to]?.let { Playful.shake(now - flight.began - flight.landing, Playful.impact(piece, it)) } }
            } ?: Triple(0f, 0f, 0f)
            val jolt = motion.promoted?.takeIf { it.third }?.let { Playful.jolt(now - it.second - Playful.PROMOTED_IMPACT) } ?: Offset.Zero
            translationX = (x + jolt.x) * size.width / 8; translationY = (y + jolt.y) * size.width / 8; rotationZ = turn
        }.semantics { contentDescription = description }.pointerInput(fen, flipped) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (promotions.isNotEmpty()) return@awaitEachGesture dismiss()
                val side = size.width / 8f // read per gesture: the window can be resized
                val square = squareAt(down.position, flipped, side) ?: return@awaitEachGesture
                // A right click, or a finger held still, draws: as on chess.com's site, which its app does not have. Its colour is
                // chosen there by Shift, Ctrl or Alt; here as well by tapping the square once, twice or three times first.
                val drawing = currentEvent.buttons.isSecondaryPressed
                val keys = currentEvent.keyboardModifiers
                val tapped = if (taps[1] == square.toLong() && down.uptimeMillis - taps[0] <= viewConfiguration.doubleTapTimeoutMillis) taps[2].toInt() else 0
                val color = when {
                    keys.isShiftPressed -> 1
                    keys.isCtrlPressed -> 2
                    keys.isAltPressed -> 3
                    else -> minOf(tapped, 3)
                }
                val before = selected
                // A tap on where the chosen piece can go plays it once the finger is lifted: held, it draws there instead.
                val target = !drawing && before != null && before != square && legal.any { it.startsWith(squareName(before) + squareName(square)) }
                // Any piece of the side to move is picked up, though it may have nowhere to go, as on chess.com.
                val movable = !drawing && !target && legal.isNotEmpty() && board[square]?.isUpperCase() == white
                if (!drawing && !target) selected = square.takeIf { movable }
                if (tapped > 0) rubbing[0]?.cancel() // the taps go on: whether they rub out is for this one to say
                // The places of a board that is not turned around, in squares, as squareTopLeft gives them.
                fun fingerAt(at: Offset) = (at / side - Offset(0.5f, 0.5f)).let { if (flipped) Offset(7 - it.x, 7 - it.y) else it }
                if (movable) { // it comes under the finger at once
                    motion.held = Held(squareTopLeft(square, false, 1f), playfulNow).also { it.finger = fingerAt(down.position) }
                    pressed = true
                }
                /** The piece in hand goes back to its square. */
                fun putBack() {
                    val held = motion.held ?: return
                    motion.held = null
                    pressed = false
                    motion.fly(listOf(Flight(held.at, square, motion.now, lean = held.angle))) { true }
                }
                var moved = down.position
                val then = if (drawing) null else withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var lifted: Lifted? = null
                    while (lifted == null) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change != null && change.pressed) { moved = change.position; motion.held?.finger = fingerAt(moved) }
                        lifted = when {
                            change == null -> Lifted.GONE
                            !change.pressed -> Lifted.UP
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop -> Lifted.MOVED
                            else -> null
                        }
                    }
                    lifted
                }
                if (then != Lifted.MOVED) putBack()
                if (then == null) { // held: an arrow to where it is let go, or the square itself marked
                    rubbing[0]?.cancel()
                    taps[2] = 0
                    if (!drawing) { if (!target) selected = before.takeIf { it != square }; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                    pencil = Mark(square, square, color)
                    var end = square
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        end = squareAt(change.position, flipped, side) ?: end
                        pencil = Mark(square, end, color)
                        change.consume()
                    }
                    pencil = null
                    notes[position] = (notes[position] ?: Drawn()).toggled(Mark(square, end, color))
                    return@awaitEachGesture
                }
                if (then == Lifted.UP) { // perhaps the first of a few taps before drawing: rubbed out a moment later
                    taps[2] = if (taps[1] == square.toLong() && down.uptimeMillis - taps[0] <= viewConfiguration.doubleTapTimeoutMillis) taps[2] + 1 else 1
                    taps[0] = currentEvent.changes.first().uptimeMillis
                    taps[1] = square.toLong()
                    rubbing[0]?.cancel()
                    rubbing[0] = scope.launch { delay(viewConfiguration.doubleTapTimeoutMillis); notes.remove(position) }
                } else notes.remove(position) // anything else rubs it out at once
                if (then == Lifted.GONE) return@awaitEachGesture
                if (target) {
                    if (tryMove(before!!, square)) flash(square, Vfx.TAPPED)
                    selected = null
                    return@awaitEachGesture
                }
                if (then == Lifted.UP || !movable) {
                    if (then == Lifted.UP && before == square) selected = null // a second tap puts it down
                    // Somewhere the chosen piece cannot go: it is put down, and the square flashes red.
                    if (then == Lifted.UP && before != null && before != square && !movable) flash(square, Vfx.ILLEGAL)
                    return@awaitEachGesture
                }
                var end: Offset? = moved
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val at = fingerAt(change.position)
                    motion.held?.finger = at
                    if (motion.held == null) motion.held = Held(squareTopLeft(square, false, 1f), playfulNow).also { it.finger = at }
                    dragAt = change.position
                    end = change.position
                    change.consume()
                }
                val held = motion.held
                dragAt = null
                pressed = false
                motion.held = null
                if (end != null && held != null) {
                    val onto = squareAt(end, flipped, side)
                    letGo = (onto ?: square) to motion.now
                    motion.lasting(160f)
                    last[1] = square to held
                    if (onto != null && onto != square && tryMove(square, onto)) { selected = null; flash(onto, Vfx.DROPPED) }
                    else {
                        last[1] = null
                        motion.fly(listOf(Flight(held.at, square, motion.now, lean = held.angle))) { true } // back where it was
                    }
                }
            }
        },
    ) {
        val side = size.width / 8
        val squareSize = Size(side, side)
        fun place(at: Offset) = (if (flipped) Offset(7 - at.x, 7 - at.y) else at) * side
        fun draw(piece: Char, pose: Pose) {
            val at = place(pose.at)
            withTransform({
                val pivot = at + Offset(side / 2, side * pose.pivot)
                rotate(pose.angle, pivot)
                if (turned) rotate(180f, at + Offset(side / 2, side / 2)) // for the player across the table
                scale(pose.scale, pose.scale, pivot)
            }) { drawPiece(look.pieces.getValue(piece), at, side) }
        }
        val held = motion.held.takeIf { dragAt != null || pressed }

        // Playful waits for the move to land before it shows the check.
        val checkDelay = motion.flights.filter { it.playful && it.began == alarmed }.maxOfOrNull { it.landing } ?: 0f
        drawSquares(look.theme)
        for (square in 0 until 64) {
            val at = squareTopLeft(square, flipped, side)
            marks.squares[square]?.let { drawRect(it, at, squareSize) }
            drawn.squares[square]?.let { drawRect(SQUARE_COLORS[it], at, squareSize) }
            pencil?.takeIf { it.from == it.to && it.from == square }?.let { drawRect(SQUARE_COLORS[it.color].copy(alpha = 0.4f), at, squareSize) }
            if (square == selected) clipRect(at.x, at.y, at.x + side, at.y + side) { // it fills the square from under the piece
                drawCircle(look.theme.highlight, side * when {
                    dynamic -> mix(0.2f, 0.7071f, EASE_OUT.transform((since(picked) / 200f).coerceIn(0f, 1f)))
                    playful -> mix(0.375f, 0.71f, EASE_IN_OUT.transform((since(picked) / 360f).coerceIn(0f, 1f)))
                    else -> 0.7071f
                }, at + Offset(side / 2, side / 2))
            }
            if (check && board[square] == (if (white) 'K' else 'k')) {
                if (!playful) drawRect(CHECKED.copy(alpha = CHECKED.alpha * alarm(since(alarmed))), at, squareSize)
                else (since(alarmed) - checkDelay).takeIf { it >= 0f }?.let { t -> // the square pops, then its red breathes
                    scale(Playful.checkSquare(t), at + Offset(side / 2, side / 2)) {
                        clipRect(at.x, at.y, at.x + side, at.y + side) {
                            drawSquares(look.theme)
                            marks.squares[square]?.let { drawRect(it, at, squareSize) }
                            drawRect(ILLEGAL, at, squareSize, alpha = Playful.checkRed(t))
                        }
                    }
                }
            }
        }
        if (look.coordinates) drawCoordinates(look.theme, flipped, side, measurer)
        for (effect in effects) { // chess.com's: a ripple where a piece lands, a red flash where it cannot go
            val t = since(effect.began)
            if (t > ILLEGAL_LASTS) continue
            val at = squareTopLeft(effect.square, flipped, side)
            clipRect(at.x, at.y, at.x + side, at.y + side) {
                if (effect.kind == Vfx.ILLEGAL) drawRect(ILLEGAL, at, squareSize, alpha = 0.55f * (1 - SETTLE.transform((t / 700f).coerceIn(0f, 1f))))
                val (color, strength) = if (effect.kind == Vfx.DROPPED) Color.White to 0.25f else Color.Black to 0.07f
                val fading = (t / 300f).coerceIn(0f, 1f)
                if (fading < 1) drawCircle(color, side / 2 * mix(0.6f, 1.5f, SETTLE.transform((t / 400f).coerceIn(0f, 1f))), at + Offset(side / 2, side / 2),
                    alpha = strength * (1 - EASE_IN_OUT.transform(fading)))
            }
        }

        // The moving pieces and the nearer ones go over the others, and what is taken under them all.
        val flights = motion.flights.associateBy { it.to }.filterValues { since(it.began) * tempo < it.lasts }
        // Playful: the square a piece lands on pops, with a ripple in it, light on a light square and dark on a dark one.
        for (flight in flights.values) {
            val t = since(flight.began) - flight.landing
            if (!flight.playful || flight.quick || t <= 0f || t >= 360f) continue
            val at = squareTopLeft(flight.to, flipped, side)
            val middle = at + Offset(side / 2, side / 2)
            scale(Playful.pop(t), middle) {
                clipRect(at.x, at.y, at.x + side, at.y + side) {
                    drawSquares(look.theme)
                    marks.squares[flight.to]?.let { drawRect(it, at, squareSize) }
                    drawn.squares[flight.to]?.let { drawRect(SQUARE_COLORS[it], at, squareSize) }
                    val (color, strength) = if (isLight(flight.to)) Color.White to 0.25f else Color.Black to 0.07f
                    drawCircle(color, side * 0.375f * (1 + 0.8933f * t / 360f), middle, alpha = strength * (1 - CHECK_FADE.transform((t / 250f).coerceAtMost(1f))))
                }
            }
        }
        // Under the pieces, the trails of the ones that move, from the middle of the square each left to where it is.
        for ((square, flight) in flights) {
            val t = since(flight.began) * tempo
            if (flight.playful) { // a streak as long as the way it came in the last 150 ms, which catches up once it is there
                val lag = (t - flight.travel) / Playful.TRAIL
                if (flight.quick || flight.lean != null || t <= 0f || lag >= 1f) continue
                val now = minOf(t, flight.travel)
                val ahead = Playful.circ(now / flight.travel)
                val behind = Playful.circ(((now - minOf(now, Playful.TRAIL) * (1 - maxOf(0f, lag))) / flight.travel).coerceAtLeast(0f))
                val length = hypot(flight.way.x, flight.way.y)
                val cut = minOf(ahead - behind, 2.75f / length) // at most 2.75 squares
                val lift = Offset(side / 2, side * (0.5f + (Playful.swell(t, flight.travel) - 1) * (0.5f - Playful.PIVOT)))
                val white = board[square]?.isUpperCase() != false
                drawStreak(place(flight.from + flight.way * (ahead - cut)) + lift, place(flight.from + flight.way * ahead) + lift, 0.52f * side,
                    if (white) Color.White else Color.Black, (1 - maxOf(0f, lag)) * if (white) 1f else 0.4f)
                continue
            }
            val strength = flight.trail(t)
            if (strength <= 0) continue
            val start = place(flight.from) + Offset(side / 2, side / 2)
            val end = place(flight.from + flight.way) + Offset(side / 2, side / 2)
            val head = if (t < TRAVEL) place(flight.pose(t, sideways).at) + Offset(side / 2, side / 2) else end
            drawTrail(start, end, head, side, board[square]?.isUpperCase() != false, strength)
        }
        clipRect {
            for (flight in flights.values) flight.taken?.let { (square, piece) ->
                if (flight.playful && !flight.quick) { // until it is knocked away, above the pieces
                    if (since(flight.began) < flight.landing) drawPiece(look.pieces.getValue(piece), squareTopLeft(square, flipped, side), side)
                    return@let
                }
                val (size, strength) = if (flight.quick || flight.plain) 1f to 1f else burst(since(flight.began) * tempo)
                val at = squareTopLeft(square, flipped, side)
                scale(size, at + Offset(side / 2, side * 0.89f)) { drawPiece(look.pieces.getValue(piece), at, side, strength) }
            }
        }
        val promoting = promotions.firstOrNull()?.let(::fromSquare)
        for (square in (0 until 64).sortedWith(compareBy({ it in flights }, { if (flipped) it else -it }))) {
            val piece = board[square] ?: continue
            if (square == selected && held != null || square == promoting) continue
            val flight = flights[square]
            val rise = motion.promoted?.takeIf { it.first == square }?.let { Playful.promoted(since(it.second)) }
            if (flight != null) {
                val t = since(flight.began) * tempo
                val pose = flight.pose(t, sideways)
                draw(piece, if (rise == null) pose else Pose(pose.at - Offset(0f, rise.second * sideways), pose.scale * rise.first, pose.angle, pose.pivot))
            } else if (rise != null) draw(piece, Pose(squareTopLeft(square, false, 1f) - Offset(0f, rise.second * sideways), rise.first, pivot = 0.5f))
            else {
                val at = squareTopLeft(square, false, 1f)
                val way = if (square % 2 == 0) 1 else -1
                draw(piece, when {
                    square == selected && dynamic -> Pose(at, jolt(since(picked)))
                    square == selected && playful -> Pose(at, Playful.picked(since(picked)), pivot = 1f)
                    check && dynamic && piece == (if (white) 'K' else 'k') -> since(alarmed).let { Pose(at, jolt(it, NOTICED), shiver(it), 0.5f) }
                    check && playful && piece == (if (white) 'K' else 'k') -> Playful.checked(since(alarmed) - checkDelay, at, sideways)
                    square in threatened -> Playful.wiggle(since(picked), at, way, sideways)
                    else -> motion.wiggles[square]?.let { Playful.wiggle(since(it), at, way, sideways) } ?: Pose(at)
                })
            }
        }
        // Playful, over the pieces: dust where a piece takes or a rook castles, a king's surprise, and taken pieces knocked away.
        for (flight in flights.values) if (flight.playful && flight.dusty && !flight.quick)
            drawDust(squareTopLeft(flight.to, flipped, side), side, since(flight.began) - flight.landing, flight.to * 31 + flight.began.toInt(), !isLight(flight.to))
        motion.promoted?.takeIf { it.third }?.let { (square, landed) ->
            drawSparkles(squareTopLeft(square, flipped, side) + Offset(side / 2, side / 2), side, since(landed) - Playful.PROMOTED_IMPACT, square * 31 + landed.toInt())
        }
        if (check && playful) board.indexOf(if (white) 'K' else 'k').takeIf { it >= 0 }?.let { king ->
            drawCheckLines(squareTopLeft(king, flipped, side), side, since(alarmed) - checkDelay, white)
        }
        for (flight in flights.values) {
            val (square, piece) = flight.taken ?: continue
            val t = since(flight.began) - flight.landing
            if (!flight.playful || flight.quick || t < 0f || t >= Playful.TAKEN) continue
            val middle = squareTopLeft(square, flipped, side) + Offset(side / 2, side / 2)
            val way = (place(flight.from + flight.way) - place(flight.from)).let { if (it.getDistance() > 0f) it / it.getDistance() else Offset.Zero }
            val kicked = middle + way * (side / 2)
            // To the tray of the side that took it, by its name: over the board, or under it.
            val tray = Offset(side * 0.6f, if (piece.isUpperCase() != flipped) -side * 0.4f else size.height + side * 0.4f)
            fun aim(from: Offset, to: Offset) = atan2(to.y - from.y, to.x - from.x) - PI.toFloat() / 2
            fun turned(from: Float, to: Float, ms: Float) = from + atan2(sin(to - from), cos(to - from)) * (1 - 0.857375f.pow(ms / 1000 * 90))
            val knocked = turned(0f, aim(kicked, tray), Playful.KICK)
            val white = piece.isUpperCase()
            val (at, turn, grow) = if (t < Playful.KICK) Triple(middle + (kicked - middle) * SETTLE.transform(t / Playful.KICK), knocked * KICK_TURN.transform(t / Playful.KICK), 1f)
            else {
                fun gone(ms: Float) = if (ms <= 0f) 0f else 2f.pow(10 * (ms / Playful.FLIGHT - 1))
                val far = gone(t - Playful.KICK)
                val at = kicked + (tray - kicked) * far
                drawStreak(kicked + (tray - kicked) * gone(t - Playful.KICK - 250f), at, 0.8f * side * (1 - 0.8f * far), if (white) Color.White else Color.Black, if (white) 1f else 0.4f)
                Triple(at, turned(knocked, aim(Offset.Zero, tray - kicked), t - Playful.KICK), 1 - 0.8f * far) // down to the tray's size
            }
            withTransform({ rotate(turn * 180 / PI.toFloat(), at); scale(grow, grow, at) }) { drawPiece(look.pieces.getValue(piece), at - Offset(side / 2, side / 2), side) }
        }
        // chess.com's app: a dot on an empty square, the square darkened around a clear circle where a piece is taken.
        fun hint(square: Int, taking: Boolean, strength: Float) {
            val at = squareTopLeft(square, flipped, side)
            val center = at + Offset(side / 2, side / 2)
            val came = since(picked) // Playful's dots spring in
            val shade = Color.Black.copy(alpha = if (playful) 0.15f * strength * (if (taking) 1f else Playful.hintShown(came)) else 0.14f * strength)
            if (!taking) drawCircle(shade, side * 0.167f * if (playful && strength == 1f) Playful.hint(came) else 1f, center)
            else clipRect(at.x, at.y, at.x + side, at.y + side) {
                drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(at, squareSize))
                    addOval(Rect(center, side * if (playful) 0.45f * (0.5f + 0.5f * Playful.hintShown(came, clamp = false)) else 0.455f)) }, shade)
            }
        }
        for (square in hints) hint(square, board[square] != null, 1f)
        fading?.let { (squares, on, began) ->
            val left = 1 - since(began) / HINTS_FADE
            if (left > 0) for (square in squares) hint(square, on[square] != null, left)
        }
        marks.arrows.sortedBy { it.kind != ArrowKind.BEST }.forEach { drawArrow(it, flipped, side) }
        for (mark in drawn.arrows + listOfNotNull(pencil?.takeIf { it.from != it.to && it !in drawn.arrows })) drawArrow(Arrow(mark.from, mark.to, ArrowKind.IDEA), flipped, side, ARROW_COLORS[mark.color])
        marks.badge?.let { (square, _) ->
            val middle = badgeMiddle(square, flipped, side)
            val turn = motion.now * 0.45f
            val praise = praised?.takeIf { tempo > 0 }?.let(::since)
            if (verdict == null) drawRing(middle, side * BADGE * ringSize(since(shown.first)), turn)
            else if (praise != null && praise < Praise.LASTS) drawPraise(if (verdict == MoveClass.BRILLIANT) "Brilliant" else "Great Move", verdict.look.color, square, praise,
                flipped, side, measurer) { at, alpha -> drawBadge(praiseMark, at, side, alpha) }
            else {
                val came = judgedAt?.let { since(it) / JUDGED } ?: 1f
                if (came < 0.5f) drawRing(middle, side * BADGE * (1 - 2 * came) * ringSize(since(shown.first)), turn)
                drawBadge(badge!!, middle, side, came.coerceAtMost(1f))
            }
        }
        for ((square, ending) in endings) {
            val t = ended?.let(::since) ?: Praise.LASTS
            if (t < 0) continue
            val (how, icon) = ending
            drawPraise(how.label, how.color, square, t, flipped, side, measurer, 0.78f, if (icon == null) mark(measurer, "½", side, 0.36f) else { at, alpha ->
                val size = side * 0.37f
                fun stamp(down: Float, color: Color, alpha: Float) = translate(at.x - size / 2, at.y - size / 2 + down) { with(icon) { draw(Size(size, size), alpha, ColorFilter.tint(color)) } }
                if (how == Ending.MATED || how == Ending.LOST) drawOval(Color.Black.copy(alpha = 0.35f * alpha), at + Offset(-size * 0.42f, size * 0.34f), Size(size * 0.72f, size * 0.09f))
                else stamp(size * 0.04f, Color.Black, 0.25f * alpha)
                stamp(0f, if (how == Ending.MATED && board[square] == 'k') Color.Black else Color.White, alpha) // the fallen king is of its own colour
            })
        }
        // The square under the finger, and the piece on it.
        val under = dragAt?.let { squareAt(it, flipped, side) } ?: letGo?.first
        val gone = if (dragAt != null) 0f else letGo?.let { (since(it.second) / 160f).coerceIn(0f, 1f) } ?: 1f
        if (playful) { if (dragAt != null && under != null) drawCircle(Color.Black.copy(alpha = 0.1f), side * 0.75f, squareTopLeft(under, flipped, side) + Offset(side / 2, side / 2)) }
        else if (under != null && gone < 1) clipRect {
            drawCircle(Color.Black.copy(alpha = 0.2f * (1 - gone)), side * (1 + 0.2f * gone), squareTopLeft(under, flipped, side) + Offset(side / 2, side / 2))
        }
        val inHand = selected?.let { board[it] }
        if (playful && inHand != null && held != null) // a ribbon behind the dragged piece, from a quarter down it
            drawRibbon(held.ribbon.map { place(it) + Offset(side / 2, side / 4) }, 0.31f * side,
                if (inHand.isUpperCase()) Color.White else Color.Black.copy(alpha = 0.4f))
        if (inHand != null && held != null && motion.now >= 0)
            draw(inHand, if (held.playful) Pose(held.at, Playful.lifted(held.clock), held.angle, 1f) else Pose(held.at, HELD_SCALE, held.angle)) // reading the clock has it drawn again
    }

    Promotions(promotions, flipped, turned, look, maxWidth / 8) { move ->
        promotions = emptyList()
        last[1] = fromSquare(move) to Held(squareTopLeft(toSquare(move), false, 1f)) // it is there already
        onMove(move)
    }
    }
}

/** The pieces a pawn can become, the queen on the square it gets to and the others on from there. */
@Composable
private fun Promotions(moves: List<String>, flipped: Boolean, turned: Boolean, look: BoardLook, side: Dp, choose: (String) -> Unit) {
    val shown = remember { arrayOf(moves) } // they stay while it closes
    if (moves.isNotEmpty()) shown[0] = moves
    val to = toSquare(shown[0].firstOrNull() ?: return)
    val white = to >= 56
    val down = white != flipped
    val order = shown[0].sortedBy { "qnrb".indexOf(it[4]) }.let { if (down) it else it.reversed() }
    val (edge, motion) = (if (down) Alignment.Top else Alignment.Bottom) to MaterialTheme.motionScheme
    Box(Modifier.fillMaxSize(), if (down) AbsoluteAlignment.TopLeft else AbsoluteAlignment.BottomLeft) {
        AnimatedVisibility(moves.isNotEmpty(), Modifier.absoluteOffset(x = side * (if (flipped) 7 - to % 8 else to % 8)),
            enter = expandVertically(motion.fastEffectsSpec(), edge) + fadeIn(motion.fastEffectsSpec()), exit = shrinkVertically(motion.fastEffectsSpec(), edge) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.shadow(6.dp).background(Color.White)) {
                for (move in order) Canvas(Modifier.size(side).graphicsLayer { rotationZ = if (turned) 180f else 0f }.clickable(moves.isNotEmpty(), role = Role.Button) { choose(move) }
                    .semantics { contentDescription = "Promote to ${name(move[4])}" }) {
                    drawPiece(look.pieces.getValue(if (white) move[4].uppercaseChar() else move[4]), Offset.Zero, size.width)
                }
            }
        }
    }
}

private val CHECKED = Color(0x8FE43845)
private val ILLEGAL = Color(0xFFE63946)
private const val ILLEGAL_LASTS = 700f

// chess.com's timing functions.
private val EASE_OUT = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val EASE_IN_OUT = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val SETTLE = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
private val KICK_TURN = CubicBezierEasing(0.256f, 0.761f, 0.598f, 0.922f)
private val CHECK_FADE = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private const val HINTS_FADE = 100f

/** TAPPED and DROPPED: a ripple where a piece was played by a tap, dark, or dropped, light. */
private enum class Vfx { TAPPED, DROPPED, ILLEGAL }
private class Effect(val square: Int, val kind: Vfx, val began: Float)

private enum class Lifted { UP, MOVED, GONE }

/** A square marked, where from is to, or an arrow, in one of four colours: see SQUARE_COLORS and ARROW_COLORS. */
internal data class Mark(val from: Int, val to: Int, val color: Int = 0)

/** What the user drew on a position: marked squares by their colour, and arrows. Drawn again in its colour it is rubbed out;
 *  in another it takes that one, as on chess.com. */
internal data class Drawn(val squares: Map<Int, Int> = emptyMap(), val arrows: List<Mark> = emptyList()) {
    fun toggled(mark: Mark): Drawn {
        if (mark.from == mark.to) return copy(squares = if (squares[mark.from] == mark.color) squares - mark.from else squares + (mark.from to mark.color))
        val same = arrows.firstOrNull { it.from == mark.from && it.to == mark.to }
        return copy(arrows = if (same == mark) arrows - mark else arrows - listOfNotNull(same) + mark)
    }
}

// chess.com's: plain, then with Shift, Ctrl and Alt.
private val SQUARE_COLORS = listOf(DrawnSquare, Color(0xCCACCE59), Color(0xCCFFAA00), Color(0xCC52B0DC))
private val ARROW_COLORS = listOf(Color(0xCCFFAA00), Color(0xCC9FCF3F), Color(0xCCF8553F), Color(0xCC48C1F9))

