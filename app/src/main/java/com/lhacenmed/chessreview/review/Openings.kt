package com.lhacenmed.chessreview.review

/** Known opening positions, from the Lichess opening names: every position on the way to a named one is book. */
object Openings {
    private val names: Map<String, String> by lazy {
        Openings::class.java.getResourceAsStream("/openings.tsv")!!.bufferedReader().useLines { lines ->
            lines.associate { it.substringBefore('\t') to it.substringAfter('\t') }
        }
    }

    private fun key(fen: String) = fen.split(' ').take(2).joinToString(" ")

    fun isBook(fen: String) = key(fen) in names

    /** The name of the opening at `fen`, or null if it has none of its own. */
    fun nameOf(fen: String) = names[key(fen)]?.ifEmpty { null }
}
