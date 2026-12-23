package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.play
import java.io.File
import java.util.Locale
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Scores [motifs] against the themes Lichess gave its puzzles: for each, how many of the puzzles it names have the
 * theme (precision) and how many of those with the theme it names (recall). Skipped without the puzzles, a sample of
 * Lichess's puzzle database (database.lichess.org, public domain):
 *   zstd -dc lichess_db_puzzle.csv.zst | head -20001 > ~/.cache/chessreview/puzzles.csv
 * Run: ./gradlew :app:testDebugUnitTest --tests '*MotifScore*' -i
 */
class MotifScore {
    @Test fun `score against the Lichess themes`() {
        val file = File(System.getProperty("puzzles") ?: "${System.getProperty("user.home")}/.cache/chessreview/puzzles.csv")
        assumeTrue("no puzzles at $file", file.exists())
        val limit = System.getProperty("limit")?.toInt() ?: 20_000
        val hit = mutableMapOf<Motif, Int>()
        val named = mutableMapOf<Motif, Int>()
        val tagged = mutableMapOf<Motif, Int>()
        val misses = mutableMapOf<Motif, MutableList<String>>()
        val wrong = mutableMapOf<Motif, MutableList<String>>()
        var count = 0
        file.useLines { lines ->
            for (line in lines.drop(1).take(limit)) {
                val fields = line.split(',')
                val (id, fen, moves) = Triple(fields[0], fields[1], fields[2].split(' '))
                val themes = fields[7].split(' ').mapNotNull { Motif.byTheme[it] }.toSet()
                val start = play(explore(fen), moves[0])
                val found = runCatching { motifs(start, moves.drop(1)) }.getOrElse { error ->
                    throw AssertionError("puzzle $id: $error", error)
                }
                for (motif in Motif.entries) {
                    val has = motif in themes
                    val says = motif in found
                    if (has) tagged.merge(motif, 1, Int::plus)
                    if (says) named.merge(motif, 1, Int::plus)
                    if (has && says) hit.merge(motif, 1, Int::plus)
                    if (has && !says) misses.getOrPut(motif) { mutableListOf() }.takeIf { it.size < 3 }?.add(id)
                    if (!has && says) wrong.getOrPut(motif) { mutableListOf() }.takeIf { it.size < 3 }?.add(id)
                }
                count++
            }
        }
        println("Scored $count puzzles")
        println(String.format(Locale.US, "%-20s %7s %7s %7s %6s %6s %6s  %s", "theme", "tagged", "named", "both", "prec", "recall", "F1", "missed / wrongly named"))
        for (motif in Motif.entries.sortedByDescending { tagged[it] ?: 0 }) {
            val t = tagged[motif] ?: 0
            val n = named[motif] ?: 0
            val b = hit[motif] ?: 0
            val precision = if (n == 0) 0.0 else b.toDouble() / n
            val recall = if (t == 0) 0.0 else b.toDouble() / t
            val f1 = if (precision + recall == 0.0) 0.0 else 2 * precision * recall / (precision + recall)
            println(String.format(Locale.US, "%-20s %7d %7d %7d %6.2f %6.2f %6.2f  %s / %s", motif.theme, t, n, b, precision, recall, f1,
                misses[motif].orEmpty().joinToString(" "), wrong[motif].orEmpty().joinToString(" ")))
        }
    }
}
