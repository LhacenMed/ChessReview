package com.lhacenmed.chessreview.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** What a player has chosen on Chess.com, by the names its things have there, with the addresses of their files. A part
 *  that could not be read is null. background: no address for its plain one; pieces: by "wp", "bk"...; sounds: by name. */
data class Look(val background: Pair<String, String?>?, val board: Pair<String, String>?, val pieces: Pair<String, Map<String, String>>?, val sounds: Pair<String, Map<String, String>>?)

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

/** "Game Room" as "game_room", as files are named; null if nothing is left. */
private fun slug(name: String) = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { null }

/** Where something loaded from Chess.com is kept. kind: "boards", "pieces", "backgrounds" or "sounds"; "web:" goes before its
 *  name in the settings, as "extra:" does for what came with the app. */
fun loaded(context: Context, kind: String, name: String = "") = File(context.filesDir, "look/$kind/$name")
const val LOADED = "web:"

// Chess.com's names for what is here under another.
private const val PLAIN_BACKGROUND = "classic"
private val OTHER_NAMES = mapOf("pieces/neo" to "porcelain")

/** Has the app look and sound as `look`: with what came with the app where it has that, else loaded once. A part that
 *  cannot be loaded keeps none of the others back. Returns whether all are there; if not, it is to be tried again. */
internal fun applyLook(context: Context, store: Store, look: Look): Boolean {
    val chosen = listOf(look.background?.first, look.board?.first, look.pieces?.first, look.sounds?.first).joinToString(" ")
    if (chosen == store.settings.value.lookApplied) return true // what was changed in the app since then stays
    /** The id of the thing, loaded if need be. files: the addresses by the files' names in its folder; by "" if it is a single one. */
    fun load(kind: String, name: String, probe: String, files: Map<String, String>): String {
        val own = OTHER_NAMES["$kind/$name"] ?: name
        if (runCatching { context.assets.open("extra/$kind/$own$probe").close() }.isSuccess) return "extra:$own"
        val single = files.keys.singleOrNull() == ""
        val to = loaded(context, kind, if (single) "$name.webp" else name)
        if (!to.exists()) {
            val partial = loaded(context, "partial")
            partial.deleteRecursively()
            for ((file, url) in files) ChessCom.load(url, if (single) partial else File(partial, file))
            to.parentFile!!.mkdirs()
            if (!partial.renameTo(to)) throw IOException("No room for $name")
        }
        return LOADED + name
    }
    var whole = true
    fun place(kind: String, name: String, probe: String, files: Map<String, String>) =
        try { load(kind, name, probe, files) } catch (_: IOException) { whole = false; null }
    val theme = look.background?.let { (name, url) -> if (url == null) PLAIN_BACKGROUND else place("backgrounds", name, ".webp", mapOf("" to url)) }
    val board = look.board?.let { (name, url) -> place("boards", name, ".webp", mapOf("" to url)) }
    val pieces = look.pieces?.let { (name, files) -> place("pieces", name, "/wk.webp", files.mapKeys { "${it.key}.webp" }) }
    val sounds = look.sounds?.let { (name, files) -> place("sounds", name, "/${SOUND_FILES[0]}.wav", files.mapKeys { "${it.key}.mp3" }) }
    store.changeSettings { it.copy(theme = theme ?: it.theme, boardTheme = board ?: it.boardTheme, pieces = pieces ?: it.pieces, sounds = sounds ?: it.sounds, lookApplied = if (whole) chosen else null) }
    return whole
}
