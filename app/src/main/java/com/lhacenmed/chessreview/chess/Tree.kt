package com.lhacenmed.chessreview.chess

/** A game and the variations tried beside it. Positions go by number: 0 is the start, and one that follows another has
 *  a higher number. The first move from a position is the game's, or the variation's, own; the others branch off. */
class Tree private constructor(val nodes: List<Node>) {
    class Node(val position: Explored, val parent: Int, val children: List<Int> = emptyList())

    operator fun get(at: Int) = nodes[at].position
    fun next(at: Int): Int? = nodes[at].children.firstOrNull()
    /** The positions from the start through `at`. */
    fun path(at: Int): List<Int> = generateSequence(at) { nodes[it].parent.takeIf { parent -> parent >= 0 } }.toList().asReversed()
    /** `at` and what follows it, without the branches. */
    fun line(at: Int = 0): List<Int> = generateSequence(at, ::next).toList()

    /** With `position` following `from`, and its number: the one it has if that move was there already. */
    fun add(from: Int, position: Explored): Pair<Tree, Int> {
        if (position.move != null) nodes[from].children.firstOrNull { nodes[it].position.move == position.move }?.let { return this to it }
        val parent = nodes[from]
        val grown = nodes + Node(position, from)
        return Tree(grown.toMutableList().also { it[from] = Node(parent.position, parent.parent, parent.children + nodes.size) }) to nodes.size
    }

    companion object {
        fun of(line: List<Explored>) = Tree(line.mapIndexed { i, position -> Node(position, i - 1, if (i < line.lastIndex) listOf(i + 1) else emptyList()) })
    }
}

/** A numbered line of the move list: White's and Black's moves, and what else was tried instead of either. */
class MoveRow(val number: Int, val white: Int?, val black: Int?, val variations: List<Variation>) {
    operator fun contains(at: Int) = at == white || at == black || variations.any { at in it.moves }
}

/** depth: 0 beside the game, 1 beside such a variation, and so on. */
class Variation(val depth: Int, val moves: List<Int>)

fun moveNumber(position: Explored) = position.fen.split(' ')[5].toInt()

fun Tree.rows(): List<MoveRow> {
    fun besides(at: Int, depth: Int): List<Variation> = nodes[at].children.drop(1).flatMap { first ->
        val moves = line(first)
        listOf(Variation(depth, moves)) + moves.flatMap { besides(it, depth + 1) }
    }
    val moves = line().drop(1)
    return buildList {
        var i = 0
        while (i < moves.size) {
            val before = nodes[moves[i]].parent
            val white = moves[i].takeIf { this@rows[before].whiteToMove }
            if (white != null) i++
            // A gap in a captured game can leave the same side to move: Black's place stays empty then.
            val black = moves.getOrNull(i)?.takeIf { !this@rows[nodes[it].parent].whiteToMove }
            if (black != null) i++
            add(MoveRow(moveNumber(this@rows[before]), white, black, listOfNotNull(white, black).flatMap { besides(nodes[it].parent, 0) }))
        }
    }
}

/** The game as PGN, variations in brackets. One with a gap in it starts after the last one: PGN cannot skip moves. */
fun Tree.pgn(headers: Map<String, String>): String {
    val first = line().last { it == 0 || this[it].move == null }
    val words = mutableListOf<String>()
    fun write(at: Int, numbered: Boolean) {
        val before = this[nodes[at].parent]
        if (before.whiteToMove) words += "${moveNumber(before)}." else if (numbered) words += "${moveNumber(before)}..."
        words += this[at].san!!
    }
    fun follow(from: Int, start: Boolean) {
        var at = from
        var numbered = start
        while (true) {
            val next = next(at) ?: return
            write(next, numbered)
            val others = nodes[at].children.drop(1)
            for (other in others) {
                words += "("
                write(other, true)
                follow(other, false)
                words += ")"
            }
            numbered = others.isNotEmpty()
            at = next
        }
    }
    follow(first, true)
    val start = this[first].fen
    val all = headers + if (start == START_FEN) emptyMap() else mapOf("SetUp" to "1", "FEN" to start)
    return all.entries.joinToString("") { (name, value) -> "[$name \"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\"]\n" } + "\n" +
        (words + (headers["Result"] ?: "*")).joinToString(" ").replace("( ", "(").replace(" )", ")") + "\n"
}
