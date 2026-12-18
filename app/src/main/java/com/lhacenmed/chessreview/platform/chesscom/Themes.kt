package com.lhacenmed.chessreview.platform.chesscom

import com.lhacenmed.chessreview.capture.reading.LETTERS
import com.lhacenmed.chessreview.look.Look
import com.lhacenmed.chessreview.look.SOUND_FILES
import com.lhacenmed.chessreview.look.slug
import com.lhacenmed.chessreview.platform.Artwork
import org.json.JSONArray
import org.json.JSONObject

private val PIECE_NAMES = mapOf('p' to "Pawn", 'n' to "Knight", 'b' to "Bishop", 'r' to "Rook", 'q' to "Queen", 'k' to "King")
private val NOT_CHESS = Regex("^Checkers( -|\\s\\d)|^Blindfold$|^Green [46]x") // as in scripts/build-reading.py

/** The theme a player has. The app's boards, pieces and sounds are called as they are here. */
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
            val files = listOf("white", "black").flatMap { color -> PIECE_NAMES.map { (letter, piece) -> "${color[0]}$letter" to (images.address("$color$piece") ?: return@let null) } }
            name to files.toMap()
        },
        sounds = part("soundSet")?.let { (name, it) ->
            val files = it.optJSONObject("soundFiles")?.optJSONObject("mp3") ?: return@let null
            val found = SOUND_FILES.mapNotNull { sound -> files.address(sound)?.let { url -> sound to url } }.toMap()
            if (SOUND_FILES[0] in found) name to found else null
        },
    )
}

internal fun readArtwork(themes: JSONObject): Artwork {
    fun <T> all(list: String, one: (JSONObject, String) -> T): List<T> {
        val all = themes.optJSONArray(list) ?: JSONArray()
        return (0 until all.length()).mapNotNull(all::optJSONObject).filter { !NOT_CHESS.containsMatchIn(it.optString("name")) }
            .mapNotNull { runCatching { one(it, it.getString("name")) }.getOrNull() }
    }
    return Artwork(
        sets = all("pieceSets") { set, name ->
            name to set.getJSONObject("images").let { images -> LETTERS.map { images.getString((if (it.isUpperCase()) "white" else "black") + PIECE_NAMES.getValue(it.lowercaseChar())) } }
        },
        boards = all("boardStyles") { board, name ->
            Artwork.Board(name, board.optJSONObject("image")?.getString("url") ?: board.getString("image"), board.getString("highlightColor").removePrefix("#").take(6).toInt(16))
        },
    )
}
