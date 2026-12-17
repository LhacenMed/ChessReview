package com.lhacenmed.chessreview.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import com.lhacenmed.chessreview.games.ChessCom
import com.lhacenmed.chessreview.settings.Store
import java.io.File
import java.io.IOException
import org.json.JSONObject

/** What a player has chosen on Chess.com, by the names its things have there, with the addresses of their files. A part
 *  that could not be read is null. background: no address for its plain one; colors: the
 *  board's; pieces: by "wp", "bk"...; sounds: by name. */
data class Look(val background: Pair<String, String?>?, val board: Pair<String, String>?, val colors: JSONObject?, val pieces: Pair<String, Map<String, String>>?, val sounds: Pair<String, Map<String, String>>?)

// The sounds the app has a use for, as Chess.com names them, in the order of Sound.
val SOUND_FILES = listOf("move-self", "capture", "move-check", "castle", "promote", "game-end", "puzzle-correct", "puzzle-wrong", "game-start")
private val PIECE_NAMES = mapOf("Pawn" to "p", "Knight" to "n", "Bishop" to "b", "Rook" to "r", "Queen" to "q", "King" to "k")

internal fun readLook(theme: JSONObject): Look {
    fun part(name: String) = theme.optJSONObject(name)?.let { part -> slug(part.optString("name"))?.let { it to part } }
    fun JSONObject.address(name: String) = optString(name).takeIf { it.startsWith("https://") }
    return Look(
        background = part("background")?.let { (name, it) -> if (it.has("color")) name to null else it.optJSONObject("image")?.address("url")?.let { url ->
            (if (it.optString("id").any { digit -> digit in '1'..'f' }) name else "${name}_${Integer.toHexString(url.hashCode())}") to url // players' own pictures are all called the same
        } },
        board = part("boardStyle")?.let { (name, it) -> it.address("image")?.let { url -> name to url } },
        colors = theme.optJSONObject("boardStyle")?.takeIf { it.address("image") != null }?.let { board ->
            JSONObject(mapOf("light" to "coordinateColorLight", "dark" to "coordinateColorDark", "highlight" to "highlightColor").mapValues { (_, name) ->
                board.optString(name).takeIf(Regex("#[0-9A-Fa-f]{6}")::matches) ?: "#808080"
            })
        },
        pieces = part("pieceSet")?.let { (name, it) ->
            val images = it.optJSONObject("images") ?: return@let null
            val files = listOf("white", "black").flatMap { color -> PIECE_NAMES.map { (piece, letter) -> "${color[0]}$letter" to (images.address("$color$piece") ?: return@let null) } }
            name to files.toMap()
        },
        sounds = part("soundSet")?.let { (name, it) ->
            val files = it.optJSONObject("soundFiles")?.optJSONObject("mp3") ?: return@let null
            val found = SOUND_FILES.mapNotNull { sound -> files.address(sound)?.let { url -> sound to url } }.toMap()
            if (SOUND_FILES[0] in found) name to found else null
        },
    )
}

/** Has the app look and sound as `look`: with what came with the app where it has that, else loaded once. A part that
 *  cannot be loaded keeps none of the others back. Returns whether all are there; if not, it is to be tried again. */
internal fun applyLook(context: Context, store: Store, look: Look): Boolean {
    val names = mapOf(Part.BACKGROUND to look.background?.first, Part.BOARD to look.board?.first, Part.PIECES to look.pieces?.first, Part.SOUNDS to look.sounds?.first)
    val chosen = names.values.joinToString(" ")
    if (chosen == store.settings.value.lookApplied) return true // what was changed in the app since then stays
    val partial = loaded(context, Part.SOUNDS).resolveSibling("partial")
    /** Loads the thing into `partial`. */
    fun load(part: Part) {
        when (part) {
            Part.BACKGROUND -> ChessCom.load(look.background!!.second ?: throw IOException("No picture"), partial)
            Part.BOARD -> { ChessCom.load(look.board!!.second, partial); loaded(context, part).mkdirs(); loaded(context, part, look.board.first + COLORS).writeText("${look.colors}") }
            Part.SOUNDS -> for ((name, url) in look.sounds!!.second) ChessCom.load(url, File(partial, name))
            Part.PIECES -> { // into one picture, as the app's own sets are
                val images = PIECE_LETTERS.map { letter ->
                    ChessCom.load(look.pieces!!.second["${if (letter.isUpperCase()) 'w' else 'b'}${letter.lowercaseChar()}"] ?: throw IOException("No picture of $letter"), partial)
                    BitmapFactory.decodeFile(partial.path) ?: throw IOException("Not a picture")
                }
                val (width, height) = images.maxOf { it.width } to images.maxOf { it.height }
                val sheet = Bitmap.createBitmap(width * 6, height * 2, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(sheet)
                images.forEachIndexed { i, image -> canvas.drawBitmap(image, (i % 6 * width).toFloat(), (i / 6 * height + height - image.height).toFloat(), null) }
                partial.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
    var whole = true
    val ids = names.mapNotNull { (part, name) ->
        if (name == null) return@mapNotNull null
        if (Catalogue.of(context).item(part, name) != null) return@mapNotNull part to name
        val to = loaded(context, part, name)
        try {
            if (!to.exists()) {
                partial.deleteRecursively()
                load(part)
                to.parentFile!!.mkdirs()
                if (!partial.renameTo(to)) throw IOException("No room for $name")
            }
            part to LOADED + name
        } catch (_: IOException) { whole = false; null }
    }
    store.changeSettings { ids.fold(it) { settings, (part, id) -> settings.with(part, id) }.copy(lookApplied = if (whole) chosen else null) }
    return whole
}
