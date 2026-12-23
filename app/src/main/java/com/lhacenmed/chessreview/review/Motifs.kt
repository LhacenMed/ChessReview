package com.lhacenmed.chessreview.review

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.play
import kotlin.math.abs

/**
 * The patterns of a line of play, named and told apart as Lichess tags its puzzles (the rules of its puzzle tagger,
 * github.com/ornicar/lichess-puzzler, tagger/cook.py), so they can be scored against the themes of its puzzles: see
 * MotifScore in the tests.
 */
enum class Motif(val theme: String) {
    MATE("mate"), MATE_IN_1("mateIn1"), MATE_IN_2("mateIn2"), MATE_IN_3("mateIn3"), MATE_IN_4("mateIn4"), MATE_IN_5("mateIn5"),
    SMOTHERED_MATE("smotheredMate"), BACK_RANK_MATE("backRankMate"), ANASTASIA_MATE("anastasiaMate"), HOOK_MATE("hookMate"),
    ARABIAN_MATE("arabianMate"), BODEN_MATE("bodenMate"), DOUBLE_BISHOP_MATE("doubleBishopMate"), DOVETAIL_MATE("dovetailMate"),
    ATTRACTION("attraction"), DEFLECTION("deflection"), ADVANCED_PAWN("advancedPawn"), DOUBLE_CHECK("doubleCheck"),
    QUIET_MOVE("quietMove"), SACRIFICE("sacrifice"), X_RAY("xRayAttack"), FORK("fork"), HANGING_PIECE("hangingPiece"),
    TRAPPED_PIECE("trappedPiece"), DISCOVERED_ATTACK("discoveredAttack"), SKEWER("skewer"), INTERFERENCE("interference"),
    INTERMEZZO("intermezzo"), PIN("pin"), ATTACKING_F2_F7("attackingF2F7"), CLEARANCE("clearance"), EN_PASSANT("enPassant"),
    CASTLING("castling"), PROMOTION("promotion"), UNDER_PROMOTION("underPromotion"), CAPTURING_DEFENDER("capturingDefender"),
    PAWN_ENDGAME("pawnEndgame"), QUEEN_ENDGAME("queenEndgame"), ROOK_ENDGAME("rookEndgame"), BISHOP_ENDGAME("bishopEndgame"),
    KNIGHT_ENDGAME("knightEndgame"), QUEEN_ROOK_ENDGAME("queenRookEndgame"),
    ONE_MOVE("oneMove"), SHORT("short"), LONG("long"), VERY_LONG("veryLong"),
    OPENING("opening"), MIDDLEGAME("middlegame"), ENDGAME("endgame");

    companion object {
        val byTheme = entries.associateBy { it.theme }
    }
}

/**
 * The patterns of `line`, moves in UCI that start with the move of the side to move in `start`, best play for both as
 * far as it goes. `start.before`, when there is one, is where the opponent's last move came from: some patterns look
 * back at it. A move that is not legal ends the line.
 */
fun motifs(start: Explored, line: List<String>): Set<Motif> = Line(start, line).motifs()

/**
 * Nodes are numbered as Lichess numbers a puzzle's: node 0 is the opponent's last move, the one that set the position
 * up, and node n is the n-th move of the line, so the player's moves are the odd nodes.
 */
private class Line(start: Explored, line: List<String>) {
    val positions: List<Explored> = buildList {
        add(start)
        for (uci in line) { if (uci !in last().legalMoves) break; add(play(last(), uci)) }
    }
    val grids = positions.map { Grid(it.fen) }
    val setup: Grid? = start.before?.let { Grid(it.fen) }
    val us = start.whiteToMove
    val nodes = positions.size // nodes, node 0 among them
    val players = (1 until nodes step 2).toList()
    val later = players.filter { it >= 3 } // the player's moves after the first

    fun move(n: Int): String? = positions[n].move
    fun from(n: Int) = fromSquare(move(n)!!)
    fun to(n: Int) = toSquare(move(n)!!)
    /** The board before node n's move. */
    fun before(n: Int): Grid? = if (n == 0) setup else grids[n - 1]
    /** The kind of piece that made node n's move, as it is after it: a pawn that promotes is its new piece. */
    fun moved(n: Int) = grids[n].at[to(n)]!!.lowercaseChar()
    fun promotion(n: Int) = move(n)!!.getOrNull(4)
    fun capture(n: Int): Boolean {
        val board = before(n) ?: return false
        return board.at[to(n)] != null || (board.at[from(n)]?.lowercaseChar() == 'p' && from(n) % 8 != to(n) % 8)
    }
    fun mated(n: Int) = positions[n].gameOver?.reason == "checkmate"
    fun check(n: Int) = positions[n].check
    fun enPassant(n: Int) = moved(n) == 'p' && from(n) % 8 != to(n) % 8 && before(n)!!.at[to(n)] == null
    fun castles(n: Int) = moved(n) == 'k' && distance(from(n), to(n)) > 1
    fun diff(n: Int) = grids[n].material(us) - grids[n].material(!us)
    fun ours(piece: Char) = piece.isUpperCase() == us

    fun motifs(): Set<Motif> = buildSet {
        if (nodes < 2) return@buildSet
        if (mated(nodes - 1)) {
            add(listOf(Motif.MATE_IN_1, Motif.MATE_IN_2, Motif.MATE_IN_3, Motif.MATE_IN_4).getOrElse(nodes / 2 - 1) { Motif.MATE_IN_5 })
            add(Motif.MATE)
            mate()?.let(::add)
        }
        if (attraction()) add(Motif.ATTRACTION)
        if (deflection()) add(Motif.DEFLECTION)
        if (players.any { advancedPawn(it, very = true) }) add(Motif.ADVANCED_PAWN)
        if (players.any { checkers(it).size > 1 }) add(Motif.DOUBLE_CHECK)
        if (quietMove()) add(Motif.QUIET_MOVE)
        if (sacrifice()) add(Motif.SACRIFICE)
        if (xRay()) add(Motif.X_RAY)
        if (fork()) add(Motif.FORK)
        if (hangingPiece()) add(Motif.HANGING_PIECE)
        if (trappedPiece()) add(Motif.TRAPPED_PIECE)
        if (discoveredAttack()) add(Motif.DISCOVERED_ATTACK)
        if (skewer()) add(Motif.SKEWER)
        if (interference()) add(Motif.INTERFERENCE)
        if (intermezzo()) add(Motif.INTERMEZZO)
        if (pin()) add(Motif.PIN)
        if (attackingF2F7()) add(Motif.ATTACKING_F2_F7)
        if (clearance()) add(Motif.CLEARANCE)
        if (players.any(::enPassant)) add(Motif.EN_PASSANT)
        if (players.any(::castles)) add(Motif.CASTLING)
        if (players.any { promotion(it) != null }) add(Motif.PROMOTION)
        if (underPromotion()) add(Motif.UNDER_PROMOTION)
        if (capturingDefender()) add(Motif.CAPTURING_DEFENDER)
        endgame()?.let(::add)
        add(when (nodes) { 2 -> Motif.ONE_MOVE; 4 -> Motif.SHORT; in 8..Int.MAX_VALUE -> Motif.VERY_LONG; else -> Motif.LONG })
        add(phase())
    }

    // ── Board facts ───────────────────────────────────────────────────────────────────────────────────────────────
    /** Our pieces giving check after node n. */
    fun checkers(n: Int): List<Int> = grids[n].let { board -> board.attackers(board.king(!us), us) }

    fun white(board: Grid, square: Int) = board.at[square]!!.isUpperCase()

    /** Guarded by its own side, or by one behind an enemy long-range piece that would take on the same line. */
    fun defended(board: Grid, square: Int): Boolean {
        val side = white(board, square)
        if (board.attackers(square, side).isNotEmpty()) return true
        return board.attackers(square, !side).any { attacker ->
            board.at[attacker]!!.lowercaseChar() in "brq" && Grid(board.at.copyOf().also { it[attacker] = null }).attackers(square, side).isNotEmpty()
        }
    }

    fun hanging(board: Grid, square: Int) = !defended(board, square)

    fun takenByLower(board: Grid, square: Int): Boolean {
        val piece = board.at[square]!!
        return board.attackers(square, !piece.isUpperCase()).any { board.at[it]!!.lowercaseChar() != 'k' && Grid.value(board.at[it]!!) < Grid.value(piece) }
    }

    /** Attacked, and either loose or attacked by something worth less. */
    fun badSpot(board: Grid, square: Int) =
        board.attackers(square, !white(board, square)).isNotEmpty() && (hanging(board, square) || takenByLower(board, square))

    /** The side to move's piece on `square` is attacked badly and has nowhere better to go. */
    fun trapped(position: Explored, board: Grid, square: Int): Boolean {
        val piece = board.at[square] ?: return false
        if (position.check || pinLine(board, square) != null || piece.lowercaseChar() in "pk" || !badSpot(board, square)) return false
        for (escape in position.legalMoves.filter { fromSquare(it) == square }) {
            val taken = board.at[toSquare(escape)]
            if (taken != null && Grid.value(taken) >= Grid.value(piece)) return false
            if (!badSpot(Grid(play(position, escape).fen), toSquare(escape))) return false
        }
        return true
    }

    /** The whole line through the king of the piece on `square` and the piece that pins it there; null when not pinned. */
    fun pinLine(board: Grid, square: Int): Set<Int>? {
        val side = white(board, square)
        val king = board.king(side)
        if (king < 0 || king == square) return null
        val (x, y) = square % 8 - king % 8 to square / 8 - king / 8
        if (x != 0 && y != 0 && abs(x) != abs(y)) return null
        val direction = Integer.signum(x) to Integer.signum(y)
        if (board.ray(king, direction).lastOrNull() != square) return null
        val sniper = board.ray(square, direction).lastOrNull()?.let { board.at[it] } ?: return null
        if (sniper.isUpperCase() == side || sniper.lowercaseChar() !in (if (x == 0 || y == 0) "rq" else "bq")) return null
        return (-7..7).mapNotNull { Grid.step(king, direction.first * it, direction.second * it) }.toSet()
    }

    fun advancedPawn(n: Int, very: Boolean = false): Boolean {
        if (promotion(n) != null) return true
        if (moved(n) != 'p') return false
        val rank = to(n) / 8
        return if (white(grids[n], to(n))) rank > (if (very) 5 else 4) else rank < (if (very) 2 else 3)
    }

    /** The other side's pieces the piece on `square` attacks. */
    fun attacked(board: Grid, square: Int) = board.attacksFrom(square).filter { target -> board.at[target]?.let { !ours(it) } == true }

    /** Where the piece on `square` could go, its king's safety aside. */
    fun steps(board: Grid, square: Int): List<Int> {
        val piece = board.at[square]!!
        val side = piece.isUpperCase()
        val pawn = piece.lowercaseChar() == 'p'
        val reached = board.attacksFrom(square).filter { target -> board.at[target]?.let { it.isUpperCase() != side } ?: !pawn }
        if (!pawn) return reached
        val forward = if (side) 1 else -1
        val ahead = Grid.step(square, 0, forward)?.takeIf { board.at[it] == null }
        val twice = ahead?.takeIf { square / 8 == (if (side) 1 else 6) }?.let { Grid.step(it, 0, forward) }?.takeIf { board.at[it] == null }
        return reached + listOfNotNull(ahead, twice)
    }

    // ── Themes ────────────────────────────────────────────────────────────────────────────────────────────────────
    fun mate(): Motif? {
        val n = nodes - 1
        val board = grids[n]
        val king = board.king(!us)
        val around = (0 until 64).filter { distance(it, king) == 1 }
        val theirs = { square: Int -> board.at[square]?.let { !ours(it) } == true }
        // Smothered: checked by a knight, every square around the king held by its own pieces.
        if (board.attackers(king, us).any { board.at[it]!!.lowercaseChar() == 'n' } && around.all(theirs)) return Motif.SMOTHERED_MATE
        // Back rank: on its first rank, the squares in front its own and unguarded, checked along the rank.
        val back = if (us) 7 else 0
        if (king / 8 == back) {
            val front = listOf(0, -1, 1).mapNotNull { Grid.step(king, it, if (us) -1 else 1) }
            if (front.all { theirs(it) && board.attackers(it, us).isEmpty() } && board.attackers(king, us).any { it / 8 == back }) return Motif.BACK_RANK_MATE
        }
        // Anastasia: on an edge file, a rook or queen mates down it, the king's own piece beside it and our knight beyond.
        if (king % 8 in listOf(0, 7) && king / 8 !in listOf(0, 7) && to(n) % 8 == king % 8 && moved(n) in "qr") {
            val inward = if (king % 8 == 0) 1 else -1
            val blocker = board.at[Grid.step(king, inward, 0)!!]
            val knight = board.at[Grid.step(king, 3 * inward, 0)!!]
            if (blocker != null && !ours(blocker) && knight != null && ours(knight) && knight.lowercaseChar() == 'n') return Motif.ANASTASIA_MATE
        }
        // Hook: a rook beside the king, held by a knight beside it too, itself held by a pawn.
        if (moved(n) == 'r' && distance(to(n), king) == 1 && board.attackers(to(n), us).any { knight ->
                board.at[knight]!!.lowercaseChar() == 'n' && distance(knight, king) == 1 && board.attackers(knight, us).any { board.at[it]!!.lowercaseChar() == 'p' }
            }) return Motif.HOOK_MATE
        // Arabian: the king in a corner, a rook beside it held by a knight two squares off on both axes.
        if (king in listOf(0, 7, 56, 63) && moved(n) == 'r' && distance(to(n), king) == 1 && board.attackers(to(n), us).any { knight ->
                board.at[knight]!!.lowercaseChar() == 'n' && abs(knight / 8 - king / 8) == 2 && abs(knight % 8 - king % 8) == 2
            }) return Motif.ARABIAN_MATE
        // Two bishops: of the squares around and under the king, the ones we attack only bishops attack.
        val bishops = board.squares(us).filter { board.at[it]!!.lowercaseChar() == 'b' }
        if (bishops.size >= 2 && (0 until 64).filter { distance(it, king) < 2 }.all { square -> board.attackers(square, us).all { board.at[it]!!.lowercaseChar() == 'b' } })
            return if ((bishops[0] % 8 < king % 8) == (bishops[1] % 8 > king % 8)) Motif.BODEN_MATE else Motif.DOUBLE_BISHOP_MATE
        // Dovetail: off the edges, the queen diagonally beside the king; the squares only it covers are empty, the rest unattacked.
        if (king % 8 in 1..6 && king / 8 in 1..6 && moved(n) == 'q' && to(n) % 8 != king % 8 && to(n) / 8 != king / 8 && distance(to(n), king) <= 1 &&
            around.filter { it != to(n) }.all { square ->
                val by = board.attackers(square, us)
                if (by == listOf(to(n))) board.at[square] == null else by.isEmpty()
            }) return Motif.DOVETAIL_MATE
        return null
    }

    /** We go to a square, they take there with king, queen or rook, and we hit it there: a check, or a capture later. */
    fun attraction() = players.any { n ->
        if (n + 2 >= nodes || to(n + 1) != to(n)) return@any false
        val drawn = moved(n + 1)
        if (drawn !in "kqr" || to(n + 2) !in grids[n + 2].attackers(to(n + 1), us)) return@any false
        drawn == 'k' || (n + 4 < nodes && to(n + 4) == to(n + 1))
    }

    /** A capture or promotion on a square their last move stopped guarding, having had to answer our check or capture. */
    fun deflection() = later.any { n ->
        val taken = before(n)!!.at[to(n)]
        if (taken == null && promotion(n) == null) return@any false
        if (taken != null && Grid.value(taken) > Grid.value(moved(n))) return@any false
        val square = to(n)
        val earlier = before(n - 2)!!.at[to(n - 2)]
        // Lichess weighs what our earlier move took against the kind of piece that took (1 pawn to 6 king): kept as it is.
        (earlier == null || Grid.value(earlier) < "pnbrqk".indexOf(moved(n - 2)) + 1) &&
            square != to(n - 1) && square != to(n - 2) &&
            (to(n - 1) == to(n - 2) || check(n - 2)) &&
            (square in grids[n - 2].attacksFrom(from(n - 1)) ||
                (promotion(n) != null && to(n) % 8 == from(n - 1) % 8 && from(n) in grids[n - 2].attacksFrom(from(n - 1)))) &&
            square !in grids[n - 1].attacksFrom(to(n - 1))
    }

    /** One of our moves before the last that checks nothing, takes nothing, attacks nothing and is no pawn push or king move. */
    fun quietMove() = players.any { n ->
        n != nodes - 1 && !check(n) && !check(n - 1) && !capture(n) && attacked(grids[n], to(n)).isEmpty() && !advancedPawn(n) && moved(n) != 'k'
    }

    /** Two or more down from where we started, after one of our later moves, and not to promote. */
    fun sacrifice() = later.any { diff(it) - diff(0) <= -2 } && (2 until nodes step 2).none { promotion(it) != null }

    /** We take on a square they took on after our capture there, through the piece they took with. */
    fun xRay() = later.any { n ->
        capture(n) && to(n - 1) == to(n) && moved(n - 1) != 'k' && to(n - 2) == to(n - 1) && from(n - 1) in squaresBetween(from(n), to(n))
    }

    /** From a safe square, one of our moves before the last attacks two pieces: bigger than it, or loose and not guarding it. */
    fun fork() = players.dropLast(1).any { n ->
        val board = grids[n]
        if (badSpot(board, to(n))) return@any false
        attacked(board, to(n)).count { square ->
            val piece = board.at[square]!!
            piece.lowercaseChar() != 'p' && (Grid.value(piece) > Grid.value(moved(n)) || (hanging(board, square) && square !in board.attackers(to(n), !us)))
        } > 1
    }

    /** Our first move takes a loose piece, not one their last move gave for as much, and keeps what it won. */
    fun hangingPiece(): Boolean {
        val square = to(1)
        val taken = grids[0].at[square]
        if (check(0) && (taken == null || taken.lowercaseChar() == 'p')) return false
        if (taken == null || taken.lowercaseChar() == 'p' || !hanging(grids[0], square)) return false
        val traded = move(0)?.let { setup?.at?.get(toSquare(it)) }
        if (traded != null && Grid.value(traded) >= Grid.value(taken) && toSquare(move(0)!!) == square) return false
        return nodes < 4 || diff(3) >= diff(1)
    }

    /** We take a piece that, when they had the move before, had nowhere safe to go. */
    fun trappedPiece() = later.any { n ->
        val taken = before(n)!!.at[to(n)] ?: return@any false
        if (taken.lowercaseChar() == 'p') return@any false
        trapped(positions[n - 2], grids[n - 2], if (to(n - 1) == to(n)) from(n - 1) else to(n))
    }

    /** A check by a piece that did not move, or a capture along a line one of our pieces stepped off the move before. */
    fun discoveredAttack(): Boolean {
        if (players.any { n -> checkers(n).let { it.isNotEmpty() && to(n) !in it } }) return true
        for (n in later) {
            if (!capture(n)) continue
            if (to(n - 1) == to(n)) return false
            if (from(n - 2) in squaresBetween(from(n), to(n)) && to(n) != to(n - 2) && from(n) != to(n - 2) && !castles(n - 2)) return true
        }
        return false
    }

    /** A long-range piece of ours takes what stood behind a bigger piece that had to step off its line. */
    fun skewer() = later.any { n ->
        val taken = before(n)!!.at[to(n)] ?: return@any false
        moved(n) in "brq" && !mated(n) && to(n - 1) != to(n) && from(n - 1) in squaresBetween(from(n), to(n)) &&
            Grid.value(moved(n - 1)) > Grid.value(taken) && badSpot(grids[n - 1], to(n))
    }

    /** We take a loose piece whose long-range guard was cut off: by their own last move, or by ours the move before. */
    fun interference() = later.any { n ->
        val square = to(n)
        val board = grids[n - 1]
        if (board.at[square] == null || !hanging(board, square)) return@any false
        val side = white(board, square)
        fun cut(at: Grid, by: Int) = at.attackers(square, side).firstOrNull()?.takeIf { at.at[it]!!.lowercaseChar() in "brq" }?.let { by in squaresBetween(square, it) } == true
        cut(grids[n - 2], to(n - 1)) || (square != to(n - 1) && cut(grids[n - 3], to(n - 2)))
    }

    /** They took; we did not take back at once but played something else first, and take back now. */
    fun intermezzo(): Boolean {
        for (n in later) {
            if (!capture(n)) continue
            val square = to(n)
            if (from(n - 1) in grids[n - 2].attackers(square, !us) || to(n - 2) == square) continue
            return to(n - 3) == square && capture(n - 3) && move(n)!! in positions[n - 3].legalMoves
        }
        return false
    }

    /** After one of our moves, a pinned piece of theirs cannot take what it attacks, or cannot step out of an attack. */
    fun pin() = players.any { n ->
        val board = grids[n]
        board.squares(!us).any { square ->
            val line = pinLine(board, square) ?: return@any false
            val piece = board.at[square]!!
            board.attacksFrom(square).any { target ->
                val hit = board.at[target]
                hit != null && ours(hit) && target !in line && (Grid.value(hit) > Grid.value(piece) || hanging(board, target))
            } || board.attackers(square, us).filter { it in line }.any { attacker ->
                Grid.value(piece) > Grid.value(board.at[attacker]!!) ||
                    (hanging(board, square) && square !in board.attackers(attacker, !us) && steps(board, square).any { it !in line })
            }
        }
    }

    fun attackingF2F7(): Boolean {
        val f2 = square("f2")
        val f7 = square("f7")
        for (n in players) {
            val target = to(n)
            if (before(n)!!.at[target] == null || target !in listOf(f2, f7)) continue
            val king = grids[n].at[square(if (target == f7) "e8" else "e1")]
            return king != null && king.lowercaseChar() == 'k' && !ours(king)
        }
        return false
    }

    /** Our piece leaves a square or line, and the next move a long-range piece of ours goes there or through it, to an empty square. */
    fun clearance() = later.any { n ->
        if (before(n)!!.at[to(n)] != null || grids[n].at[to(n)]!!.lowercaseChar() !in "brq") return@any false
        val p = n - 2
        promotion(p) == null && to(p) != from(n) && to(p) != to(n) && !check(n - 1) && (!check(n) || moved(n - 1) != 'k') &&
            (from(p) == to(n) || from(p) in squaresBetween(from(n), to(n))) &&
            (grids[p - 1].at[to(p)] == null || badSpot(grids[p], to(p)))
    }

    fun underPromotion(): Boolean {
        for (n in players) {
            if (mated(n)) return promotion(n) == 'n'
            if (promotion(n) != null && promotion(n) != 'q') return true
        }
        return false
    }

    /** We take a piece that guarded one we then take, loose, with a piece worth no less (or mate). */
    fun capturingDefender() = later.any { n ->
        val taken = before(n)!!.at[to(n)]
        val counts = mated(n) || (taken != null && moved(n) != 'k' && Grid.value(taken) <= Grid.value(moved(n)) &&
            hanging(before(n)!!, to(n)) && to(n - 1) != to(n))
        if (!counts || check(n - 2) || to(n - 2) == from(n)) return@any false
        val board = grids[n - 3]
        val defender = board.at[to(n - 2)] ?: return@any false
        to(n - 2) in board.attackers(to(n), defender.isUpperCase()) && !check(n - 3)
    }

    fun endgame(): Motif? {
        val kinds = listOf(grids[0], grids[1]).map { board -> board.at.filterNotNull().map { it.lowercaseChar() } }
        fun only(kind: Char) = kinds.all { k -> kind in k && k.all { it in "kp" || it == kind } }
        return when {
            only('p') -> Motif.PAWN_ENDGAME
            only('q') -> Motif.QUEEN_ENDGAME
            only('r') -> Motif.ROOK_ENDGAME
            only('b') -> Motif.BISHOP_ENDGAME
            only('n') -> Motif.KNIGHT_ENDGAME
            kinds.all { k -> k.count { it == 'q' } == 1 && 'r' in k && k.all { it in "qrpk" } } -> Motif.QUEEN_ROOK_ENDGAME
            else -> null
        }
    }

    /**
     * As Lichess divides a game: the endgame once six pieces or fewer are left besides kings and pawns, the opening while
     * more than ten are and both back ranks still hold four. shortcut: leaves out Lichess's measure of how mixed the
     * armies are, which ends some openings sooner; add it if the opening tag is to be relied on.
     */
    fun phase(): Motif {
        val board = setup ?: grids[0]
        val pieces = board.at.count { it != null && it.lowercaseChar() !in "kp" }
        val sparse = (0..7).count { board.at[it]?.isUpperCase() == true } < 4 || (56..63).count { board.at[it]?.isLowerCase() == true } < 4
        return when {
            pieces <= 6 -> Motif.ENDGAME
            pieces > 10 && !sparse -> Motif.OPENING
            else -> Motif.MIDDLEGAME
        }
    }
}

/** The squares strictly between two on a line, empty when they share none. */
internal fun squaresBetween(a: Int, b: Int): List<Int> {
    val dx = b % 8 - a % 8
    val dy = b / 8 - a / 8
    if (!(dx == 0 || dy == 0 || abs(dx) == abs(dy)) || a == b) return emptyList()
    val step = Integer.signum(dx) + 8 * Integer.signum(dy)
    return (1 until maxOf(abs(dx), abs(dy))).map { a + it * step }
}
