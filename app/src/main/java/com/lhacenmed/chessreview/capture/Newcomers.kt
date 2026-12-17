package com.lhacenmed.chessreview.capture

import android.content.Context
import android.graphics.BitmapFactory
import com.lhacenmed.chessreview.capture.reading.Knowledge
import com.lhacenmed.chessreview.capture.reading.LETTERS
import com.lhacenmed.chessreview.capture.reading.Picture
import com.lhacenmed.chessreview.capture.reading.knownBoard
import com.lhacenmed.chessreview.capture.reading.pieceSet
import com.lhacenmed.chessreview.games.ChessCom
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

// Chess.com brings out new boards and pieces for its events. Those that the app did not come with are loaded by themselves.

private const val DAY = 24 * 60 * 60 * 1000L
private val NOT_CHESS = Regex("^Checkers( -|\\s\\d)|^Blindfold$|^Green [46]x") // as in scripts/build-reading.py
private val NAMES = mapOf('k' to "King", 'q' to "Queen", 'r' to "Rook", 'b' to "Bishop", 'n' to "Knight", 'p' to "Pawn")

private fun newcomers(context: Context) = File(context.filesDir, "reading-more.bin")

/** All boards and pieces known so far. */
fun knowledge(context: Context): Knowledge {
    val own = context.assets.open("reading.bin").use(Knowledge::read)
    val more = newcomers(context)
    return if (!more.exists()) own else runCatching { own + more.inputStream().use(Knowledge::read) }.getOrElse { more.delete(); own }
}

/** Looks for new ones, once a day. The ones that could not be loaded are tried again the next time. Null if there are none. */
fun withNewcomers(context: Context, known: Knowledge): Knowledge? {
    val file = newcomers(context)
    val checked = File(context.filesDir, "reading-checked")
    if (System.currentTimeMillis() - checked.lastModified() in 0 until DAY) return null
    val looks = ChessCom.looks() ?: return null
    val partial = File(context.cacheDir, "newcomer")
    fun picture(url: String): Picture {
        if (!url.startsWith("https://")) throw IOException("Not a safe address")
        ChessCom.load(url, partial)
        val bitmap = BitmapFactory.decodeFile(partial.path) ?: throw IOException("Not a picture")
        return Picture(bitmap.width, bitmap.height, IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) })
            .also { bitmap.recycle() }
    }
    fun <T> load(list: String, one: (JSONObject, String) -> T?): List<T> {
        val all = looks.optJSONArray(list) ?: JSONArray()
        return (0 until all.length()).mapNotNull(all::optJSONObject).filter { !NOT_CHESS.containsMatchIn(it.optString("name")) }
            .mapNotNull { runCatching { one(it, it.getString("name")) }.getOrNull() }
    }
    val had = (known.sets.map { it.source } + known.boards.map { it.source }).toSet()
    val sets = load("pieceSets") { set, name ->
        val images = set.getJSONObject("images").let { all -> LETTERS.map { all.getString((if (it.isUpperCase()) "white" else "black") + NAMES.getValue(it.lowercaseChar())) } }
        if (images[0] in had) null else pieceSet(name, images[0], images.map(::picture))
    }
    val boards = load("boardStyles") { board, name ->
        val url = board.optJSONObject("image")?.getString("url") ?: board.getString("image")
        if (url in had) null else knownBoard(name, url, picture(url), board.getString("highlightColor").removePrefix("#").take(6).toInt(16))
    }
    partial.delete()
    checked.writeText("")
    checked.setLastModified(System.currentTimeMillis())
    if (sets.isEmpty() && boards.isEmpty()) return null
    val new = Knowledge(sets, boards, emptyList())
    val before = if (file.exists()) runCatching { file.inputStream().use(Knowledge::read) }.getOrNull() else null
    val written = File(file.path + ".part")
    (if (before == null) new else before + new).write(written.outputStream())
    if (!written.renameTo(file)) written.delete()
    return known + new
}
