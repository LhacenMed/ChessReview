package com.lhacenmed.chessreview.capture

import android.content.Context
import android.graphics.BitmapFactory
import com.lhacenmed.chessreview.capture.reading.Knowledge
import com.lhacenmed.chessreview.capture.reading.Picture
import com.lhacenmed.chessreview.capture.reading.Pieces
import com.lhacenmed.chessreview.capture.reading.knownBoard
import com.lhacenmed.chessreview.capture.reading.pieceSet
import com.lhacenmed.chessreview.platform.PLATFORMS
import com.lhacenmed.chessreview.platform.download
import java.io.File
import java.io.IOException

// Platforms bring out new boards and pieces for their events. Those that the app did not come with are loaded by themselves.

private const val DAY = 24 * 60 * 60 * 1000L

private fun newcomers(context: Context) = File(context.filesDir, "reading-more.bin")

/** All boards and pieces known so far. */
fun knowledge(context: Context): Knowledge {
    val own = context.assets.open("reading.bin").use(Knowledge::read).let { Knowledge(it.sets, it.boards, it.glyphs, context.assets.open("pieces.bin").use(Pieces::read)) }
    val more = newcomers(context)
    return if (!more.exists()) own else runCatching { own + more.inputStream().use(Knowledge::read) }.getOrElse { more.delete(); own }
}

/** Looks for new ones, once a day. The ones that could not be loaded are tried again the next time. Null if there are none. */
fun withNewcomers(context: Context, known: Knowledge): Knowledge? {
    val file = newcomers(context)
    val checked = File(context.filesDir, "reading-checked")
    if (System.currentTimeMillis() - checked.lastModified() in 0 until DAY) return null
    val artwork = PLATFORMS.map { it.artwork() }
    val partial = File(context.cacheDir, "newcomer")
    fun picture(url: String): Picture {
        if (!url.startsWith("https://")) throw IOException("Not a safe address")
        download(url, partial)
        val bitmap = BitmapFactory.decodeFile(partial.path) ?: throw IOException("Not a picture")
        return Picture(bitmap.width, bitmap.height, IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) })
            .also { bitmap.recycle() }
    }
    val had = (known.sets.map { it.source } + known.boards.map { it.source }).toSet()
    val sets = artwork.flatMap { it.sets }.filter { (_, pictures) -> pictures[0] !in had }
        .mapNotNull { (name, pictures) -> runCatching { pieceSet(name, pictures[0], pictures.map(::picture)) }.getOrNull() }
    val boards = artwork.flatMap { it.boards }.filter { it.picture !in had }
        .mapNotNull { runCatching { knownBoard(it.name, it.picture, picture(it.picture), it.highlight) }.getOrNull() }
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
