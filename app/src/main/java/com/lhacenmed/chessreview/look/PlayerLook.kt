package com.lhacenmed.chessreview.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import com.lhacenmed.chessreview.platform.download
import com.lhacenmed.chessreview.settings.Store
import java.io.File
import java.io.IOException
import org.json.JSONObject

/** What a player has chosen on their platform: the name of each thing, with the addresses of its files. A thing the app
 *  comes with has the app's name for it, so that it is not loaded. A part that could not be read is null. background: no address for its plain one; colors: the
 *  board's; pieces: by "wp", "bk"...; sounds: by name. */
data class Look(val background: Pair<String, String?>?, val board: Pair<String, String>?, val colors: JSONObject?, val pieces: Pair<String, Map<String, String>>?, val sounds: Pair<String, Map<String, String>>?)

// The sounds the app has a use for, by the names of their files, in the order of Sound.
val SOUND_FILES = listOf("move-self", "capture", "move-check", "castle", "promote", "game-end", "puzzle-correct", "puzzle-wrong", "game-start")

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
            Part.BACKGROUND -> download(look.background!!.second ?: throw IOException("No picture"), partial)
            Part.BOARD -> { download(look.board!!.second, partial); loaded(context, part).mkdirs(); loaded(context, part, look.board.first + COLORS).writeText("${look.colors}") }
            Part.SOUNDS -> for ((name, url) in look.sounds!!.second) download(url, File(partial, name))
            Part.PIECES -> { // into one picture, as the app's own sets are
                val images = PIECE_LETTERS.map { letter ->
                    download(look.pieces!!.second["${if (letter.isUpperCase()) 'w' else 'b'}${letter.lowercaseChar()}"] ?: throw IOException("No picture of $letter"), partial)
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
