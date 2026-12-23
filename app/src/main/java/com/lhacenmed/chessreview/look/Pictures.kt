package com.lhacenmed.chessreview.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.lhacenmed.chessreview.settings.Settings
import org.json.JSONObject

/** image: the whole board as a picture, for one that is more than two colours; these are then its coordinates'. */
class BoardTheme(val light: Color, val dark: Color, val highlight: Color, val image: ImageBitmap? = null)

/** How boards look, from the settings. pieces: the images by FEN letter. */
class BoardLook(val theme: BoardTheme, val pieces: Map<Char, ImageBitmap>, val coordinates: Boolean, val legalMoves: Boolean, val animation: String, val expressive: Boolean)

@Composable
fun rememberBoardLook(settings: Settings): BoardLook {
    val context = LocalContext.current
    val theme = remember(settings.board) { shared(context, Part.BOARD, settings.board) { boardTheme(context, settings.board) } }
    val pieces = remember(settings.pieces) { shared(context, Part.PIECES, settings.pieces) { pieceSet(context, settings.pieces) } }
    return remember(theme, pieces, settings.coordinates, settings.legalMoves, settings.animation, settings.expressive) {
        BoardLook(theme, pieces, settings.coordinates, settings.legalMoves, settings.animation, settings.expressive)
    }
}

// The board and set in use, unpacked once for the whole app, ahead of time: each screen with a board would else unpack them
// again, on the main thread, and hold up going to it and back. One of each, so that trying others keeps nothing.
private val unpacked = HashMap<Part, Pair<String, Any>>()

@Suppress("UNCHECKED_CAST")
private fun <T : Any> shared(context: Context, part: Part, id: String, unpack: () -> T): T {
    // A player's own may be replaced under the same name.
    val key = if (id.startsWith(LOADED)) "$id ${loaded(context, part, id.removePrefix(LOADED)).lastModified()}" else id
    synchronized(unpacked) { unpacked[part]?.takeIf { it.first == key }?.let { return it.second as T } }
    return unpack().also { synchronized(unpacked) { unpacked[part] = key to it } }
}

/** Unpacks the settings' board and set, off the main thread, for screens to have them at once. */
fun unpackLooks(context: Context, settings: Settings) {
    shared(context, Part.BOARD, settings.board) { boardTheme(context, settings.board) }
    shared(context, Part.PIECES, settings.pieces) { pieceSet(context, settings.pieces) }
}

/** A part's picture, null if it has none or is not there. It is only unpacked here, when it is shown: on the phone it
 *  takes no more room than in the app. smaller: how many times smaller to read it. */
private fun picture(context: Context, part: Part, id: String, smaller: Int = 1): Bitmap? = runCatching {
    val options = BitmapFactory.Options().apply { inSampleSize = smaller }
    if (!id.startsWith(LOADED)) return context.assets.open("$LOOKS/${part.folder}/$id.webp").use { BitmapFactory.decodeStream(it, null, options) }
    val path = loaded(context, part, id.removePrefix(LOADED)).path
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
    while (minOf(size.outWidth, size.outHeight) / options.inSampleSize > 2500) options.inSampleSize *= 2 // a player's own can be of any size
    BitmapFactory.decodeFile(path, options)
}.getOrNull()

fun boardTheme(context: Context, id: String, smaller: Int = 1): BoardTheme {
    val about = if (id.startsWith(LOADED)) runCatching { JSONObject(loaded(context, Part.BOARD, id.removePrefix(LOADED) + COLORS).readText()) }.getOrNull()
        else Catalogue.of(context).item(Part.BOARD, id)?.about
    val image = if (about == null || (!id.startsWith(LOADED) && !about.has("picture"))) null else picture(context, Part.BOARD, id, smaller)
    if (about == null || (image == null && id.startsWith(LOADED))) return boardTheme(context, Catalogue.DEFAULTS.getValue(Part.BOARD))
    fun color(name: String) = Color(android.graphics.Color.parseColor(about.getString(name)))
    return BoardTheme(color("light"), color("dark"), color("highlight").copy(alpha = 0.5f), image?.asImageBitmap())
}

/** A background's picture, null for the plain one. */
fun background(context: Context, id: String, smaller: Int = 1): ImageBitmap? =
    if (id == Catalogue.DEFAULTS[Part.BACKGROUND]) null else picture(context, Part.BACKGROUND, id, smaller)?.asImageBitmap()

// A set is one picture: White's pieces in a row and Black's under them, in this order.
internal const val PIECE_LETTERS = "KQRBNPkqrbnp"

private fun cut(sheet: Bitmap, letter: Char): ImageBitmap {
    val (width, height) = sheet.width / 6 to sheet.height / 2
    val place = PIECE_LETTERS.indexOf(letter)
    return Bitmap.createBitmap(sheet, place % 6 * width, place / 6 * height, width, height).asImageBitmap()
}

private fun sheet(context: Context, id: String) = picture(context, Part.PIECES, id) ?: picture(context, Part.PIECES, Catalogue.DEFAULTS.getValue(Part.PIECES))!!

fun pieceSet(context: Context, id: String): Map<Char, ImageBitmap> = sheet(context, id).let { sheet -> PIECE_LETTERS.associateWith { cut(sheet, it) } }

/** One piece, for showing what a set is like. */
fun piece(context: Context, id: String, letter: Char): ImageBitmap = cut(sheet(context, id), letter)
