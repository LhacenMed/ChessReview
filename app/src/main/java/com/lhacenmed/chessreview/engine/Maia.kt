package com.lhacenmed.chessreview.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.lhacenmed.chessreview.chess.Explored
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.exp

/**
 * Maia-2 (CSSLab, MIT), trained on rapid games: what players of given ratings play, as a chance for each legal move. It is
 * the network only; the board goes in as Maia-2's own Python puts it (maia2/utils.py, inference.py): from the side to
 * move's view, the board turned for Black. file: the network, loaded like the engine's, see [EngineNetwork].
 */
class Maia(file: File) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val session = env.createSession(file.path, OrtSession.SessionOptions())

    /** For each position, with the rating of the side to move and of the other side: the chance of each of its legal moves. */
    fun chances(asked: List<Asked>): List<Map<String, Float>> {
        if (asked.isEmpty()) return emptyList()
        val n = asked.size.toLong()
        val boards = FloatArray(asked.size * PLANES).also { all -> asked.forEachIndexed { i, it -> maiaBoard(it.position).copyInto(all, i * PLANES) } }
        fun ratings(of: (Asked) -> Int) = OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(asked.size) { ratingBucket(of(asked[it])).toLong() }), longArrayOf(n))
        OnnxTensor.createTensor(env, FloatBuffer.wrap(boards), longArrayOf(n, 18, 8, 8)).use { board ->
            ratings { it.rating }.use { self ->
                ratings { it.opponent }.use { other ->
                    session.run(mapOf("board" to board, "elo_self" to self, "elo_oppo" to other), setOf("policy")).use { out ->
                        @Suppress("UNCHECKED_CAST") val policy = out[0].value as Array<FloatArray>
                        return asked.mapIndexed { i, it -> legalChances(it.position, policy[i]) }
                    }
                }
            }
        }
    }

    override fun close() = session.close()

    class Asked(val position: Explored, val rating: Int, val opponent: Int)
}

private const val PLANES = 18 * 64

/** The moves Maia-2 scores, in its order: a queen's and then a knight's from each square on an empty board, the squares
 *  they reach from the last, as python-chess lists them; then the promotions, each only from White's side. */
internal val MAIA_MOVES: List<String> = buildList {
    fun name(square: Int) = "${'a' + square % 8}${square / 8 + 1}"
    for (from in 0 until 64) {
        val (file, rank) = from % 8 to from / 8
        fun reach(ways: List<Pair<Int, Int>>, slides: Boolean) = ways.flatMap { (df, dr) ->
            generateSequence(1) { it + 1 }.take(if (slides) 7 else 1).map { file + df * it to rank + dr * it }
                .takeWhile { (f, r) -> f in 0..7 && r in 0..7 }.toList()
        }.map { (f, r) -> r * 8 + f }.sortedDescending()
        val queen = listOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1)
        val knight = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        reach(queen, true).forEach { add(name(from) + name(it)) }
        reach(knight, false).forEach { add(name(from) + name(it)) }
    }
    for (file in "abcdefgh") for (to in listOf(file, file - 1, file + 1).filter { it in 'a'..'h' }) for (piece in "qrbn") add("${file}7${to}8$piece")
}
private val MAIA_INDEX = MAIA_MOVES.withIndex().associate { (i, move) -> move to i }

/** Maia-2's rating groups: under 1100, each hundred to 1999, and 2000 up. */
internal fun ratingBucket(rating: Int) = ((rating - 1000) / 100).coerceIn(0, 10)

/** A move as Maia-2 sees it: Black's turned, rank 1 for rank 8. */
internal fun maiaMove(uci: String, white: Boolean) =
    if (white) uci.lowercase() else "${uci[0]}${'9' - uci[1].digitToInt()}${uci[2]}${'9' - uci[3].digitToInt()}${uci.drop(4).lowercase()}"

/** The board as Maia-2 takes it: for each of 18 planes, 64 squares, rank 1 first. Planes 0-5 the side to move's pawns,
 *  knights, bishops, rooks, queens and king; 6-11 the other side's; 12 whose turn it is (always the side to move's, the
 *  board being turned for Black); 13-16 castling, own side first; 17 the en passant square, after any two-square pawn move. */
internal fun maiaBoard(position: Explored): FloatArray {
    val planes = FloatArray(PLANES)
    val fields = position.fen.split(' ')
    val white = fields[1] == "w"
    fun row(rank: Int) = if (white) rank else 7 - rank // rank 0 is rank 1
    fields[0].split('/').forEachIndexed { i, line ->
        var file = 0
        for (c in line) {
            if (c.isDigit()) { file += c.digitToInt(); continue }
            val own = c.isUpperCase() == white
            planes[("pnbrqk".indexOf(c.lowercaseChar()) + if (own) 0 else 6) * 64 + row(7 - i) * 8 + file] = 1f
            file++
        }
    }
    fun fill(plane: Int) = planes.fill(1f, plane * 64, plane * 64 + 64)
    fill(12)
    val castling = fields[2]
    (if (white) "KQkq" else "kqKQ").forEachIndexed { i, right -> if (right in castling) fill(13 + i) }
    val passant = fields[3].takeIf { it != "-" } ?: position.move?.takeIf { move -> // python-chess, which Maia-2 learned from, has it after every one
        val pawn = fields[0].split('/')[8 - move[3].digitToInt()].flatMap { if (it.isDigit()) List(it.digitToInt()) { '.' } else listOf(it) }[move[2] - 'a'] in "Pp"
        pawn && move[0] == move[2] && kotlin.math.abs(move[1] - move[3]) == 2
    }?.let { "${it[0]}${(it[1].digitToInt() + it[3].digitToInt()) / 2}" }
    passant?.let { planes[17 * 64 + row(it[1].digitToInt() - 1) * 8 + (it[0] - 'a')] = 1f }
    return planes
}

/** Each legal move's chance: the network's scores of them alone, made to add up to 1. */
internal fun legalChances(position: Explored, policy: FloatArray): Map<String, Float> {
    val white = position.whiteToMove
    val scores = position.legalMoves.associateWith { policy[MAIA_INDEX.getValue(maiaMove(it, white))] }
    val top = scores.values.maxOrNull() ?: return emptyMap()
    val raised = scores.mapValues { exp(it.value - top) }
    val sum = raised.values.sum()
    return raised.mapValues { it.value / sum }
}
