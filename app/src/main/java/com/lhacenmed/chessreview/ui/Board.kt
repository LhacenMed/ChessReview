package com.lhacenmed.chessreview.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.parsePlacement
import com.lhacenmed.chessreview.chess.squareName
import com.lhacenmed.chessreview.data.LOADED
import com.lhacenmed.chessreview.data.Settings
import com.lhacenmed.chessreview.data.loaded
import com.lhacenmed.chessreview.review.Arrow
import com.lhacenmed.chessreview.review.ArrowKind
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.name
import com.lhacenmed.chessreview.review.toSquare
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** image: the whole board as a picture, for a theme that is more than two colours. */
class BoardTheme(val id: String, val title: String, val light: Color, val dark: Color, val image: ImageBitmap? = null) {
    val highlight by lazy { highlightOn(dark) }
}

/**
 * The colour over a move's squares. On Chess.com each board has its own: the ones of its green and wood boards are known,
 * and go for boards like them; the cool ones get a bright shade of their own colour.
 */
private fun highlightOn(dark: Color): Color {
    val (hue, saturation) = FloatArray(3).also { android.graphics.Color.colorToHSV(dark.toArgb(), it) }
    val yellow = Color(0x80F6F669)
    val own = when {
        saturation < 0.15f || hue in 50f..170f -> yellow
        hue < 50 || hue > 330 -> Color(0x80CB8F20)
        else -> Color.hsv(hue, 0.65f, 1f, 0.5f)
    }
    val apart = abs(own.red - dark.red) + abs(own.green - dark.green) + abs(own.blue - dark.blue)
    return if (apart < 0.4f) yellow else own // else it would not show on the dark squares
}

private val BOARD_THEMES = listOf(
    BoardTheme("green", "Green", Color(0xFFEEEED2), Color(0xFF769656)),
    BoardTheme("wood", "Maple", Color(0xFFE6D2B0), Color(0xFFA8805C)),
    BoardTheme("blue", "Blue", Color(0xFFEAE9D2), Color(0xFF4B7399)),
    BoardTheme("slate", "Slate", Color(0xFFD9DCE1), Color(0xFF7B8794)),
    BoardTheme("purple", "Purple", Color(0xFFF0F1F0), Color(0xFF8476BA)),
    BoardTheme("sand", "Sand", Color(0xFFF2E6CF), Color(0xFFC9A26B)),
    BoardTheme("coral", "Coral", Color(0xFFF5E9DC), Color(0xFFC6705B)),
    BoardTheme("night", "Night", Color(0xFF7D8796), Color(0xFF49515F)),
)

/** A piece set by the name its setting keeps; files in the order KQRBNP, White's first. */
class PieceSet(val id: String, val title: String, private val files: List<Int> = emptyList(), private val folder: String? = null) {
    fun load(context: Context): Map<Char, ImageBitmap> = PIECE_LETTERS.associateWith { piece(context, it) }

    fun piece(context: Context, letter: Char): ImageBitmap =
        if (folder == null) ImageBitmap.imageResource(context.resources, files[PIECE_LETTERS.indexOf(letter)])
        else asset(context, "$folder/${if (letter.isUpperCase()) 'w' else 'b'}${letter.lowercaseChar()}.webp")
}

/** path: in the assets, or of a file if it starts with a slash. smaller: how many times smaller to read it. */
private fun asset(context: Context, path: String, smaller: Int = 1): ImageBitmap {
    val options = BitmapFactory.Options().apply { inSampleSize = smaller }
    if (!path.startsWith("/")) return context.assets.open(path).use { BitmapFactory.decodeStream(it, null, options)!! }.asImageBitmap()
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
    while (minOf(size.outWidth, size.outHeight) / options.inSampleSize > 2500) options.inSampleSize *= 2 // a player's own can be of any size
    return BitmapFactory.decodeFile(path, options)!!.asImageBitmap()
}

// More boards and pieces can be put in assets/extra (see the README), and some may have been loaded from Chess.com;
// whatever is there is offered too.
private const val EXTRA = "extra"
private fun extra(context: Context, kind: String) = context.assets.list("$EXTRA/$kind").orEmpty().sorted()
/** The ids of what was added, each with where it is. */
private fun added(context: Context, kind: String): List<Pair<String, String>> =
    extra(context, kind).map { "extra:${it.substringBeforeLast('.')}" to "$EXTRA/$kind/$it" } +
        loaded(context, kind).list().orEmpty().sorted().map { "$LOADED${it.substringBeforeLast('.')}" to loaded(context, kind, it).path }
private fun path(context: Context, kind: String, id: String) =
    if (id.startsWith(LOADED)) loaded(context, kind, "${id.removePrefix(LOADED)}.webp").path else "$EXTRA/$kind/${id.removePrefix("extra:")}.webp"
fun titled(name: String) = name.split('_', ' ', '-').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

fun pieceSets(context: Context): List<PieceSet> =
    PIECE_SETS + added(context, "pieces").map { (id, path) -> PieceSet(id, titled(id.substringAfter(':')), folder = path) }

/** The ids and titles of the added backgrounds. */
fun backgrounds(context: Context): List<Pair<String, String>> = added(context, "backgrounds").map { (id) -> id to if (id.startsWith("${LOADED}custom_")) "Custom" else titled(id.substringAfter(':')) }

/** An added background's picture, null if it is not there. */
fun background(context: Context, id: String, smaller: Int = 1): ImageBitmap? =
    if (':' !in id) null else runCatching { asset(context, path(context, "backgrounds", id), smaller) }.getOrNull()

/** The ids and titles of every board there is; their pictures are only read by boardTheme. */
fun boardThemes(context: Context): List<Pair<String, String>> = BOARD_THEMES.map { it.id to it.title } +
    added(context, "boards").map { (id) -> id to titled(id.substringAfter(':')) }

fun boardTheme(context: Context, id: String, smaller: Int = 1): BoardTheme {
    if (':' !in id) return BOARD_THEMES.firstOrNull { it.id == id } ?: BOARD_THEMES[0]
    val image = runCatching { asset(context, path(context, "boards", id), smaller) }.getOrNull() ?: return BOARD_THEMES[0]
    val side = image.width / 8
    fun color(col: Int) = Color(image.asAndroidBitmap().getPixel(col * side + side / 2, side / 2)) // of the top row, whose first square is light
    return BoardTheme(id, titled(id.substringAfter(':')), color(0), color(1), image)
}

private val PIECE_SETS = listOf(
    PieceSet("modern", "Modern", listOf(R.drawable.piece_modern_wk, R.drawable.piece_modern_wq, R.drawable.piece_modern_wr, R.drawable.piece_modern_wb, R.drawable.piece_modern_wn, R.drawable.piece_modern_wp,
        R.drawable.piece_modern_bk, R.drawable.piece_modern_bq, R.drawable.piece_modern_br, R.drawable.piece_modern_bb, R.drawable.piece_modern_bn, R.drawable.piece_modern_bp)),
    PieceSet("cburnett", "Classic", listOf(R.drawable.piece_cburnett_wk, R.drawable.piece_cburnett_wq, R.drawable.piece_cburnett_wr, R.drawable.piece_cburnett_wb, R.drawable.piece_cburnett_wn, R.drawable.piece_cburnett_wp,
        R.drawable.piece_cburnett_bk, R.drawable.piece_cburnett_bq, R.drawable.piece_cburnett_br, R.drawable.piece_cburnett_bb, R.drawable.piece_cburnett_bn, R.drawable.piece_cburnett_bp)),
    PieceSet("merida", "Book", listOf(R.drawable.piece_merida_wk, R.drawable.piece_merida_wq, R.drawable.piece_merida_wr, R.drawable.piece_merida_wb, R.drawable.piece_merida_wn, R.drawable.piece_merida_wp,
        R.drawable.piece_merida_bk, R.drawable.piece_merida_bq, R.drawable.piece_merida_br, R.drawable.piece_merida_bb, R.drawable.piece_merida_bn, R.drawable.piece_merida_bp)),
    PieceSet("celtic", "Marble", listOf(R.drawable.piece_celtic_wk, R.drawable.piece_celtic_wq, R.drawable.piece_celtic_wr, R.drawable.piece_celtic_wb, R.drawable.piece_celtic_wn, R.drawable.piece_celtic_wp,
        R.drawable.piece_celtic_bk, R.drawable.piece_celtic_bq, R.drawable.piece_celtic_br, R.drawable.piece_celtic_bb, R.drawable.piece_celtic_bn, R.drawable.piece_celtic_bp)),
    PieceSet("fantasy", "Fantasy", listOf(R.drawable.piece_fantasy_wk, R.drawable.piece_fantasy_wq, R.drawable.piece_fantasy_wr, R.drawable.piece_fantasy_wb, R.drawable.piece_fantasy_wn, R.drawable.piece_fantasy_wp,
        R.drawable.piece_fantasy_bk, R.drawable.piece_fantasy_bq, R.drawable.piece_fantasy_br, R.drawable.piece_fantasy_bb, R.drawable.piece_fantasy_bn, R.drawable.piece_fantasy_bp)),
    PieceSet("rhosgfx", "Club", listOf(R.drawable.piece_rhosgfx_wk, R.drawable.piece_rhosgfx_wq, R.drawable.piece_rhosgfx_wr, R.drawable.piece_rhosgfx_wb, R.drawable.piece_rhosgfx_wn, R.drawable.piece_rhosgfx_wp,
        R.drawable.piece_rhosgfx_bk, R.drawable.piece_rhosgfx_bq, R.drawable.piece_rhosgfx_br, R.drawable.piece_rhosgfx_bb, R.drawable.piece_rhosgfx_bn, R.drawable.piece_rhosgfx_bp)),
)
private const val PIECE_LETTERS = "KQRBNPkqrbnp"

/** How boards look, from the settings. pieces: the images by FEN letter. */
class BoardLook(val theme: BoardTheme, val pieces: Map<Char, ImageBitmap>, val coordinates: Boolean, val legalMoves: Boolean, val animation: Int)

@Composable
fun rememberBoardLook(settings: Settings): BoardLook {
    val context = LocalContext.current
    val theme = remember(settings.boardTheme) { boardTheme(context, settings.boardTheme) }
    val pieces = remember(settings.pieces) {
        (pieceSets(context).firstOrNull { it.id == settings.pieces } ?: PIECE_SETS[0]).load(context)
    }
    return remember(theme, pieces, settings.coordinates, settings.legalMoves, settings.animation) {
        BoardLook(theme, pieces, settings.coordinates, settings.legalMoves, settings.animation)
    }
}

/** A piece on the square whose top left corner is at `at`. One taller than it is wide stands out above it. */
fun DrawScope.drawPiece(image: ImageBitmap, at: Offset, side: Float, alpha: Float = 1f) {
    val height = side * image.height / image.width
    drawImage(image, dstOffset = IntOffset(at.x.roundToInt(), (at.y + side - height).roundToInt()),
        dstSize = IntSize(side.roundToInt(), height.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Medium)
}

/** The empty squares. */
fun DrawScope.drawSquares(theme: BoardTheme, side: Float = size.width / 8) {
    if (theme.image != null) return drawImage(theme.image, dstSize = IntSize((side * 8).roundToInt(), (side * 8).roundToInt()), filterQuality = FilterQuality.Medium)
    for (square in 0 until 64) drawRect(if (isLight(square)) theme.light else theme.dark, squareTopLeft(square, false, side), Size(side, side))
}

/** What is shown on top of a position. squares: tints; badge: a verdict at the corner of a square, or null for one still
 *  being worked out; endings: what the game's end was for the kings on these squares. */
class Marks(val squares: Map<Int, Color> = emptyMap(), val arrows: List<Arrow> = emptyList(), val badge: Pair<Int, MoveClass?>? = null,
            val endings: Map<Int, Ending> = emptyMap())

/** How the game ended for a side. icon: null for the half point of a draw. */
enum class Ending(val label: String, val color: Color, val icon: Int?) {
    WON("Winner", Color(0xFF7EB84B), R.drawable.end_crown),
    MATED("Checkmate", Color(0xFFDE2729), R.drawable.end_mate),
    RESIGNED("Resigned", Color(0xFFDE2729), R.drawable.end_flag),
    OUT_OF_TIME("Timeout", Color(0xFFDE2729), R.drawable.end_clock),
    LEFT("Abandoned", Color(0xFFDE2729), R.drawable.end_flag),
    LOST("Lost", Color(0xFFDE2729), R.drawable.end_flag),
    DREW("Draw", Color(0xFF484843), null),
}

fun isLight(square: Int) = (square % 8 + square / 8) % 2 == 1

/** Where `square` is drawn: its top-left corner, with squares `side` wide. */
fun squareTopLeft(square: Int, flipped: Boolean, side: Float): Offset {
    val col = if (flipped) 7 - square % 8 else square % 8
    val row = if (flipped) square / 8 else 7 - square / 8
    return Offset(col * side, row * side)
}

/** The square under `at`, or null off the board. */
fun squareAt(at: Offset, flipped: Boolean, side: Float): Int? {
    if (at.x < 0 || at.y < 0) return null
    val col = (at.x / side).toInt()
    val row = (at.y / side).toInt()
    if (col !in 0..7 || row !in 0..7) return null
    return if (flipped) (7 - col) + 8 * row else col + 8 * (7 - row)
}

/** Rank numbers in the top-left of the left column and file letters in the bottom-right of the bottom row, turned
 *  with the board, each in the other square colour. */
fun DrawScope.drawCoordinates(theme: BoardTheme, flipped: Boolean, side: Float, measurer: TextMeasurer) {
    val style = TextStyle(fontSize = (side * 0.2f).toSp(), fontWeight = FontWeight.SemiBold)
    val pad = side * 0.05f
    for (i in 0 until 8) {
        val leftSquare = if (flipped) 7 + 8 * i else 8 * (7 - i) // the left column, row i from the top
        val rank = measurer.measure("${leftSquare / 8 + 1}", style)
        drawText(rank, if (isLight(leftSquare)) theme.dark else theme.light, Offset(pad, i * side + pad / 2))
        val bottomSquare = if (flipped) 7 - i else i // the bottom row, column i from the left
        val corner = if (flipped) bottomSquare + 56 else bottomSquare
        val file = measurer.measure("${'a' + bottomSquare}", style)
        drawText(file, if (isLight(corner)) theme.dark else theme.light,
            Offset((i + 1) * side - file.size.width - pad, 8 * side - file.size.height - pad / 4))
    }
}

/** An arrow as Chess.com draws them: straight, or in an L for a knight, its tip in the middle of the square. */
fun DrawScope.drawArrow(arrow: Arrow, flipped: Boolean, side: Float) {
    val middle = Offset(side / 2, side / 2)
    val start = squareTopLeft(arrow.from, flipped, side) + middle
    val end = squareTopLeft(arrow.to, flipped, side) + middle
    val across = abs(end.x - start.x)
    val down = abs(end.y - start.y)
    val knight = (across - 2 * down).let(::abs) < 1 || (down - 2 * across).let(::abs) < 1
    val corner = if (!knight) null else if (down > across) Offset(start.x, end.y) else Offset(end.x, start.y)
    fun unit(from: Offset, to: Offset) = (to - from).let { it / hypot(it.x, it.y) }

    val (half, headHalf, head) = Triple(side * 0.105f, side * 0.25f, side * 0.36f)
    val first = unit(start, corner ?: end)
    val last = unit(corner ?: start, end)
    fun side(of: Offset) = Offset(-of.y, of.x)
    val (a, b) = side(first) to side(last)
    val tail = start + first * (side * 0.34f)
    val neck = end - last * head
    drawPath(Path().apply {
        fun move(at: Offset) = moveTo(at.x, at.y)
        fun line(at: Offset) = lineTo(at.x, at.y)
        move(tail + a * half)
        if (corner != null) line(corner + a * half + b * half)
        line(neck + b * half)
        line(neck + b * headHalf)
        line(end)
        line(neck - b * headHalf)
        line(neck - b * half)
        if (corner != null) line(corner - a * half - b * half)
        line(tail - a * half)
        close()
    }, arrow.kind.color)
}

private const val BADGE = 0.5f // a badge's width

/** The middle of a square's badge: on its top right corner, and in from the edges of the board as far as it takes to be whole. */
internal fun badgeMiddle(square: Int, flipped: Boolean, side: Float, width: Float = BADGE): Offset {
    val corner = squareTopLeft(square, flipped, 1f)
    return Offset((corner.x + 0.95f).coerceIn(width / 2, 8 - width / 2), (corner.y + 0.055f).coerceAtLeast(BADGE / 2)) * side
}

fun DrawScope.drawBadge(badge: Painter, middle: Offset, side: Float, alpha: Float = 1f) {
    val size = side * BADGE
    translate(middle.x - size / 2, middle.y - size / 2) { with(badge) { draw(Size(size, size), alpha) } }
}

/** The ring that turns while a move is being judged. */
private fun DrawScope.drawRing(middle: Offset, size: Float, turn: Float) {
    drawCircle(Color(0x40000000), size * 0.48f, middle + Offset(0f, size * 0.04f))
    drawCircle(WhiteSide, size * 0.48f, middle)
    drawCircle(Color(0xFFCFCFCF), size * 0.26f, middle, style = Stroke(size * 0.12f))
    drawArc(Color(0xFF666563), turn, 80f, false, middle - Offset(size * 0.26f, size * 0.26f), Size(size * 0.52f, size * 0.52f), style = Stroke(size * 0.12f))
}

/** A name and a mark over a square, `t` into their show (see Praise). cover: how much of the piece the colour hides. mark: draws it around a point, this visible. */
private fun DrawScope.drawPraise(label: String, color: Color, square: Int, t: Float, flipped: Boolean, side: Float, measurer: TextMeasurer, cover: Float = 0.9f, mark: DrawScope.(Offset, Float) -> Unit) {
    val (shown, gathered) = Praise.shown(t) to Praise.gathered(t)
    val corner = squareTopLeft(square, flipped, side)
    drawRect(color.copy(alpha = cover * shown * (1 - gathered)), corner, Size(side, side))

    val middle = badgeMiddle(square, flipped, side)
    val place = lerp(corner + Offset(side * 0.5f, side * 0.58f), middle, gathered)
    fun stamp() = scale(mix(1.6f, 1f, gathered), place) { mark(place, shown) }
    if (gathered == 0f) stamp() // under the name, until it sets off to become the badge

    val name = measurer.measure(label, Type.button.copy(fontSize = (side * 0.257f).toSp()), maxLines = 1)
    val full = name.size.width + side * 0.33f
    val width = mix(full, side * BADGE, gathered)
    val over = badgeMiddle(square, flipped, side, full / side).let { Offset(mix(it.x, middle.x, gathered), it.y + side * 0.235f * (1 - shown)) }
    val size = Size(width, side * BADGE)
    val at = over - Offset(width / 2, side * BADGE / 2)
    val round = CornerRadius(side * BADGE / 2)
    drawRoundRect(Color.Black.copy(alpha = 0.25f * shown), at + Offset(0f, side * 0.03f), size, round)
    drawRoundRect(lerp(Color.White, color, gathered).copy(alpha = shown), at, size, round)
    val ink = shown * (1 - 2 * gathered)
    if (ink > 0) drawText(name, color, over - Offset(name.size.width / 2f, name.size.height / 2f), ink)
    if (gathered > 0f) stamp()
}

/** White text as the mark, this many squares high. */
private fun mark(measurer: TextMeasurer, text: String, side: Float, height: Float): DrawScope.(Offset, Float) -> Unit = { at, alpha ->
    val drawn = measurer.measure(text, Type.button.copy(fontSize = (side * height).toSp()))
    drawText(drawn, Color.White, at - Offset(drawn.size.width / 2f, drawn.size.height / 2f), alpha)
}

/** The streak behind a piece on its way: from its middle, with a pointed tip, back to where it fades out. */
private fun DrawScope.drawTrail(middle: Offset, back: Offset, length: Float, side: Float, color: Color) {
    val across = Offset(-back.y, back.x) * (side * 0.2225f)
    val tail = middle + back * length
    val neck = middle + back * minOf(side * 0.2225f, length)
    drawPath(Path().apply {
        listOf(middle, neck + across, tail + across, tail - across, neck - across).forEachIndexed { i, at -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
        close()
    }, Brush.linearGradient(listOf(color.copy(alpha = 0.47f), color.copy(alpha = 0f)), neck, tail))
}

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
 * them and then a square, or by dragging; only `legalMoves` (UCI) are played, a promotion asks for the piece first.
 */
@Composable
fun ChessBoard(
    fen: String, flipped: Boolean, look: BoardLook, modifier: Modifier = Modifier, marks: Marks = Marks(),
    check: Boolean = false, legalMoves: List<String> = emptyList(), scrolls: Boolean = false, onPraise: (MoveClass) -> Unit = {}, onMove: (String) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    val board = remember(fen) { parsePlacement(fen.substringBefore(' ')) }
    val white = fen.split(' ')[1] == "w"
    var selected by remember(fen) { mutableStateOf<Int?>(null) }
    var dragAt by remember(fen) { mutableStateOf<Offset?>(null) }
    var promotions by remember(fen) { mutableStateOf<List<String>>(emptyList()) }
    val verdict = marks.badge?.second
    val badge = verdict?.let { painterResource(it.look.badge) }
    val endings = marks.endings.mapValues { (_, ending) -> ending to ending.icon?.let { painterResource(it) } }
    val motion = remember { Motion() }
    val sideways = if (flipped) -1 else 1
    val tempo = if (look.animation == 0) 0f else TRAVEL / look.animation // how much faster than the usual pieces go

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
            if (dropped != null && dropped.first == square) Flight(dropped.second.at, to, motion.now, lean = dropped.second.angle, taken = what)
            else Flight(still?.pose((motion.now - still.began) * tempo, sideways)?.at ?: squareTopLeft(square, false, 1f), to, motion.now, quick, taken = what)
        }) { board[it] == before?.get(it) }
        last[0] = board
        last[1] = null
        last[2] = clock
        motion.now to (quick || before == null)
    }
    fun since(then: Float) = motion.now - then
    val picked = remember(selected) { motion.lasting(300f); motion.now }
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
    motion.endless = marks.badge != null && verdict == null
    LaunchedEffect(fen, selected, check, verdict, marks.endings, motion.endless, dragAt != null, letGo) { motion.run(sideways) }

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

    val description = "Board, ${if (white) "white" else "black"} to move"
    Canvas(
        modifier.semantics { contentDescription = description }.pointerInput(fen, flipped) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val side = size.width / 8f // read per gesture: the window can be resized
                val square = squareAt(down.position, flipped, side) ?: return@awaitEachGesture
                val before = selected
                if (before != null && before != square && legal.any { it.startsWith(squareName(before) + squareName(square)) }) {
                    // Where the board scrolls the finger may be there for that: then it is no move.
                    if (scrolls && waitForUpOrCancellation() == null) return@awaitEachGesture
                    tryMove(before, square)
                    selected = null
                    return@awaitEachGesture
                }
                if (movesFrom(square).isEmpty()) {
                    selected = null
                    return@awaitEachGesture
                }
                selected = square
                var dragging = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (!dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                    if (dragging) {
                        // The places of a board that is not turned around, in squares, as squareTopLeft gives them.
                        val at = (change.position / side - Offset(0.5f, 0.5f)).let { if (flipped) Offset(7 - it.x, 7 - it.y) else it }
                        motion.held?.finger = at
                        if (motion.held == null) motion.held = Held(squareTopLeft(square, false, 1f)).also { it.finger = at }
                        dragAt = change.position
                        change.consume()
                    }
                }
                val end = dragAt
                val held = motion.held
                dragAt = null
                motion.held = null
                if (dragging && end != null && held != null) {
                    val target = squareAt(end, flipped, side)
                    letGo = (target ?: square) to motion.now
                    motion.lasting(160f)
                    last[1] = square to held
                    if (target != null && target != square && tryMove(square, target)) selected = null
                    else {
                        last[1] = null
                        motion.fly(listOf(Flight(held.at, square, motion.now, lean = held.angle))) { true } // back where it was
                    }
                } else if (before == square) {
                    selected = null // a second tap puts it down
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
                scale(pose.scale, pose.scale, pivot)
            }) { drawPiece(look.pieces.getValue(piece), at, side) }
        }
        val held = motion.held.takeIf { dragAt != null }

        drawSquares(look.theme)
        for (square in 0 until 64) {
            val at = squareTopLeft(square, flipped, side)
            marks.squares[square]?.let { drawRect(it, at, squareSize) }
            if (square == selected) clipRect(at.x, at.y, at.x + side, at.y + side) { // it fills the square from under the piece
                drawCircle(look.theme.highlight, side * mix(0.36f, 0.72f, (since(picked) / 290f).coerceIn(0f, 1f)), at + Offset(side / 2, side / 2))
            }
            if (check && board[square] == (if (white) 'K' else 'k')) drawRect(CHECKED.copy(alpha = CHECKED.alpha * alarm(since(alarmed))), at, squareSize)
        }
        if (look.coordinates) drawCoordinates(look.theme, flipped, side, measurer)

        // The moving pieces and the nearer ones go over the others, and what is taken under them all.
        val flights = motion.flights.associateBy { it.to }.filterValues { since(it.began) * tempo < it.lasts }
        clipRect {
            for (flight in flights.values) flight.taken?.let { (square, piece) ->
                val (size, strength) = if (flight.quick) 1f to 1f else burst(since(flight.began) * tempo)
                val at = squareTopLeft(square, flipped, side)
                scale(size, at + Offset(side / 2, side * 0.89f)) { drawPiece(look.pieces.getValue(piece), at, side, strength) }
            }
        }
        for (square in (0 until 64).sortedWith(compareBy({ it in flights }, { if (flipped) it else -it }))) {
            val piece = board[square] ?: continue
            if (square == selected && held != null) continue
            val flight = flights[square]
            if (flight != null) {
                val t = since(flight.began) * tempo
                val pose = flight.pose(t, sideways)
                val length = flight.trail(t)
                if (length > 0) {
                    val back = place(flight.from) - place(flight.from + flight.way)
                    clipRect { drawTrail(place(pose.at) + Offset(side / 2, side / 2), back / back.getDistance(), length * side, side, if (piece.isUpperCase()) Color.White else Color.Black) }
                }
                draw(piece, pose)
            } else {
                val at = squareTopLeft(square, false, 1f)
                draw(piece, when {
                    square == selected && tempo > 0 -> Pose(at, jolt(since(picked)))
                    check && tempo > 0 && piece == (if (white) 'K' else 'k') -> since(alarmed).let { Pose(at, jolt(it, NOTICED), shiver(it), 0.5f) }
                    else -> Pose(at)
                })
            }
        }
        if (look.legalMoves) selected?.let { from -> movesFrom(from).map(::toSquare).toSet() }.orEmpty().forEach { square ->
            val center = squareTopLeft(square, flipped, side) + Offset(side / 2, side / 2)
            val size = side * easeOut((since(picked) / 110f).coerceIn(0f, 1f))
            if (board[square] == null) drawCircle(Color.Black.copy(alpha = 0.15f), size * 0.2f, center)
            else drawCircle(Color.Black.copy(alpha = 0.15f), size * 0.45f, center, style = Stroke(size * 0.09f))
        }
        marks.arrows.sortedBy { it.kind != ArrowKind.BEST }.forEach { drawArrow(it, flipped, side) }
        marks.badge?.let { (square, _) ->
            val middle = badgeMiddle(square, flipped, side)
            val turn = motion.now * 0.45f
            val praise = praised?.takeIf { tempo > 0 }?.let(::since)
            if (verdict == null) drawRing(middle, side * BADGE * ringSize(since(shown.first)), turn)
            else if (praise != null && praise < Praise.LASTS) drawPraise(if (verdict == MoveClass.BRILLIANT) "Brilliant" else "Great Move", verdict.look.color, square, praise,
                flipped, side, measurer, mark = mark(measurer, if (verdict == MoveClass.BRILLIANT) "!!" else "!", side, 0.46f))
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
            // The loser's is of the king's colour.
            val color = if (how == Ending.WON || board[square] == 'K') Color.White else Color.Black
            drawPraise(how.label, how.color, square, t, flipped, side, measurer, 0.78f, if (icon == null) mark(measurer, "½", side, 0.36f) else { at, alpha ->
                val size = side * 0.37f
                fun stamp(down: Float, color: Color, alpha: Float) = translate(at.x - size / 2, at.y - size / 2 + down) { with(icon) { draw(Size(size, size), alpha, ColorFilter.tint(color)) } }
                if (how == Ending.MATED) drawOval(Color.Black.copy(alpha = 0.35f * alpha), at + Offset(-size * 0.42f, size * 0.34f), Size(size * 0.72f, size * 0.09f))
                else stamp(size * 0.04f, Color.Black, 0.25f * alpha)
                stamp(0f, color, alpha)
            })
        }
        // The square under the finger, and the piece on it.
        val under = dragAt?.let { squareAt(it, flipped, side) } ?: letGo?.first
        val gone = if (dragAt != null) 0f else letGo?.let { (since(it.second) / 160f).coerceIn(0f, 1f) } ?: 1f
        if (under != null && gone < 1) clipRect {
            drawCircle(Color.Black.copy(alpha = 0.2f * (1 - gone)), side * (1 + 0.2f * gone), squareTopLeft(under, flipped, side) + Offset(side / 2, side / 2))
        }
        val inHand = selected?.let { board[it] }
        if (inHand != null && held != null && motion.now >= 0) draw(inHand, Pose(held.at, HELD_SCALE, held.angle)) // reading the clock has it drawn again
    }

    if (promotions.isNotEmpty()) {
        Dialog(onDismissRequest = { promotions = emptyList() }) {
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(palette.bar).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Promote to", color = palette.textPrimary, style = Type.strong)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (move in promotions.sortedBy { "qrbn".indexOf(it[4]) }) {
                        val piece = if (white) move[4].uppercaseChar() else move[4]
                        Image(look.pieces.getValue(piece), contentDescription = "Promote to ${name(move[4])}",
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(look.theme.dark)
                                .clickable { promotions = emptyList(); onMove(move) })
                    }
                }
                TextButton(onClick = { promotions = emptyList() }, modifier = Modifier.padding(top = 4.dp)) { Text("Cancel") }
            }
        }
    }
}

private val CHECKED = Color(0x8FE43845)

/** The tint of a move's two squares: its verdict's colour, or the board's own. */
fun moveTint(uci: String?, verdict: MoveClass?, theme: BoardTheme): Map<Int, Color> {
    if (uci == null) return emptyMap()
    val color = verdict?.look?.color?.copy(alpha = 0.5f) ?: theme.highlight
    return mapOf(fromSquare(uci) to color, toSquare(uci) to color)
}
