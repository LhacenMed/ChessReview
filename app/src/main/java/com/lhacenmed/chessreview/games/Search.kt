package com.lhacenmed.chessreview.games

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// Looking for games: what is looked for, how the database finds it, and what words typed for it mean.

enum class Outcome(val title: String) { WON("Won"), LOST("Lost"), DRAWN("Drawn") }

/** How a game was decided. codes: the platforms' words for it, see Game.ending. */
enum class Ended(val title: String, vararg val codes: String) {
    MATE("Checkmate", "checkmated"), RESIGNED("Resignation", "resigned"), TIME("On time", "timeout"), LEFT("Abandoned", "abandoned"),
    STALEMATE("Stalemate", "stalemate"), REPETITION("Repetition", "repetition"), AGREED("Agreement", "agreed"),
    MATERIAL("No material", "insufficient", "timevsinsufficient"), FIFTY("50 moves", "50move"),
}

/** names: how often its SQL asks for the player's name. */
enum class Order(val title: String, internal val sql: String, internal val names: Int = 0) {
    NEWEST("Newest first", "g.end_time DESC"), OLDEST("Oldest first", "g.end_time"),
    STRONGEST("Strongest opponent", "CASE WHEN g.white = ? THEN g.black_rating ELSE g.white_rating END DESC, g.end_time DESC", 1),
}

/** How many games there are, and how they went. */
data class Tally(val games: Int, val won: Int, val drawn: Int) { val lost get() = games - won - drawn }

/** Which games to list. Null or empty: any. words: each is in the opponent's name or the opening's; ratings: the opponent's; from,
 *  to: the first day and the last. */
data class GameFilter(
    val words: List<String> = emptyList(), val outcome: Outcome? = null, val ended: Ended? = null, val timeClass: String? = null, val white: Boolean? = null,
    val rated: Boolean? = null, val ratings: IntRange? = null, val from: LocalDate? = null, val to: LocalDate? = null, val reviewed: Boolean = false, val order: Order = Order.NEWEST,
) {
    /** This, and what the other says where it says something. */
    operator fun plus(more: GameFilter) = GameFilter(words + more.words, more.outcome ?: outcome, more.ended ?: ended, more.timeClass ?: timeClass, more.white ?: white,
        more.rated ?: rated, more.ratings ?: ratings, if (more.dated) more.from else from, if (more.dated) more.to else to, reviewed || more.reviewed,
        if (more.order == Order.NEWEST) order else more.order)

    val dated get() = from != null || to != null

    /** Whether a month, as "2025/03", can have such games. */
    internal fun mayHave(month: String): Boolean {
        val of = month.split('/').let { (year, number) -> YearMonth.of(year.toInt(), number.toInt()) }
        // The platform's months are not in the user's time zone: a day more on either side.
        return (from == null || of.atEndOfMonth() >= from.minusDays(1)) && (to == null || of.atDay(1) <= to.plusDays(1))
    }

    /** The condition on the games `g` with their reviews `r`, and what its question marks stand for. */
    internal fun where(username: String): Pair<String, List<String>> {
        // Games of others opened from their profiles are kept in the same place: the list is the player's own.
        val where = mutableListOf("g.url NOT LIKE '$IMPORTED%'", "(g.white = ? COLLATE NOCASE OR g.black = ? COLLATE NOCASE)")
        val values = mutableListOf(username, username)
        fun add(condition: String, vararg with: String) { where += condition; values += with }
        val opponent = "(CASE WHEN g.white = ? THEN g.black ELSE g.white END)"
        for (word in words) {
            val like = word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            // The opening's name is in the PGN, in the address of its page: "openings/Sicilian-Defense-...".
            add("($opponent LIKE ? ESCAPE '\\' OR g.pgn LIKE ? ESCAPE '\\')", username, "%$like%", "%/openings/%$like%\"]%")
        }
        when (outcome) {
            Outcome.DRAWN -> add("g.winner IS NULL")
            Outcome.WON -> add("g.winner = (CASE WHEN g.white = ? THEN 'w' ELSE 'b' END)", username)
            Outcome.LOST -> add("g.winner = (CASE WHEN g.white = ? THEN 'b' ELSE 'w' END)", username)
            null -> {}
        }
        ended?.let { add("g.ending IN (${it.codes.joinToString { "?" }})", *it.codes) }
        timeClass?.let { add("g.time_class = ?", it) }
        white?.let { add(if (it) "g.white = ?" else "g.black = ?", username) }
        rated?.let { add("g.rated = ${if (it) 1 else 0}") }
        ratings?.let { add("(CASE WHEN g.white = ? THEN g.black_rating ELSE g.white_rating END) BETWEEN ${it.first} AND ${it.last}", username) }
        fun start(day: LocalDate) = day.atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
        from?.let { add("g.end_time >= ${start(it)}") }
        to?.let { add("g.end_time < ${start(it.plusDays(1))}") }
        if (reviewed) add("r.url IS NOT NULL")
        return where.joinToString(" AND ") to values
    }
}

/** What some of the words typed mean. at: where they are in the text. */
class Meant(val at: IntRange, val filter: GameFilter)

private val WORDS: Map<String, GameFilter> = buildMap {
    fun all(filter: GameFilter, words: String) = words.split(' ').forEach { put(it, filter) }
    all(GameFilter(outcome = Outcome.WON), "won win wins winning victory victories")
    all(GameFilter(outcome = Outcome.LOST), "lost loss losses lose loses losts defeat defeats")
    all(GameFilter(outcome = Outcome.DRAWN), "draw draws drawn drew tie ties tied")
    all(GameFilter(ended = Ended.MATE), "checkmate checkmates checkmated mate mates mated")
    all(GameFilter(ended = Ended.RESIGNED), "resign resigns resigned resignation resigning")
    all(GameFilter(ended = Ended.TIME), "time timeout timeouts flag flagged")
    all(GameFilter(ended = Ended.LEFT), "abandoned abandon abandonment")
    all(GameFilter(ended = Ended.STALEMATE), "stalemate stalemated")
    all(GameFilter(ended = Ended.REPETITION), "repetition threefold")
    all(GameFilter(ended = Ended.AGREED), "agreement agreed")
    all(GameFilter(ended = Ended.MATERIAL), "insufficient")
    for (kind in listOf("bullet", "blitz", "rapid", "daily")) put(kind, GameFilter(timeClass = kind))
    put("white", GameFilter(white = true))
    put("black", GameFilter(white = false))
    put("rated", GameFilter(rated = true))
    all(GameFilter(rated = false), "unrated casual friendly")
    put("reviewed", GameFilter(reviewed = true))
    put("oldest", GameFilter(order = Order.OLDEST))
    all(GameFilter(order = Order.STRONGEST), "strongest hardest")
}

/** Words that say nothing by themselves: "won by resignation against someone in March". */
private val FILLERS = "by on in as with against vs versus from since the a an game games opponent rating of and played during at".split(' ').toSet()
private const val LEAST_RATING = 100
private const val MOST_RATING = 4000
private const val FIRST_YEAR = 2005 // before any of the platforms had games
private val ABOVE = Regex("""(?:(\d{3,4})\+|>=?(\d{3,4}))""")
private val BELOW = Regex("""<=?(\d{3,4})""")
private val BETWEEN = Regex("""(\d{3,4})[-–](\d{3,4})""")
private val DAY = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
private val MONTH = Regex("""(\d{4})-(\d{1,2})""")
private val PLACE = Regex(""""[^"]*"?|\S+""")

private fun monthOf(word: String): Int? = if (word.length < 3) null else (1..12).firstOrNull { number ->
    val name = java.time.Month.of(number).getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase()
    word == name || word == name.take(3) || number == 9 && word == "sept"
}

private fun days(from: LocalDate?, to: LocalDate?) = GameFilter(from = from, to = to)

/** What was typed, in its parts. What is not known stands for a name: the opponent's, or the opening's; so does anything in
 *  quotes. today: for the days that are told from it. */
fun meant(text: String, today: LocalDate = LocalDate.now()): List<Meant> {
    val places = PLACE.findAll(text).toList()
    val words = places.map { it.value.lowercase().trim(',', '.', ';') }
    val found = mutableListOf<Meant>()
    var i = 0
    while (i < places.size) {
        val (count, filter) = dates(words, i, today) ?: numbers(words[i]) ?: (1 to when {
            places[i].value.startsWith('"') -> places[i].value.trim('"').trim().let { if (it.isEmpty()) null else GameFilter(listOf(it)) }
            words[i] in FILLERS || words[i].isEmpty() -> null
            else -> WORDS[words[i]] ?: GameFilter(listOf(words[i]))
        })
        if (filter != null) found += Meant(places[i].range.first..places[i + count - 1].range.last, filter)
        i += count
    }
    return found
}

private fun numbers(word: String): Pair<Int, GameFilter?>? {
    fun rating(text: String) = text.toInt().coerceIn(LEAST_RATING, MOST_RATING)
    ABOVE.matchEntire(word)?.let { return 1 to GameFilter(ratings = rating(it.groupValues[1] + it.groupValues[2])..MOST_RATING) }
    BELOW.matchEntire(word)?.let { return 1 to GameFilter(ratings = LEAST_RATING..rating(it.groupValues[1])) }
    BETWEEN.matchEntire(word)?.let { (a, b) -> return listOf(rating(a), rating(b)).sorted().let { (low, high) -> 1 to GameFilter(ratings = low..high) } }
    return null
}
private operator fun MatchResult.component1() = groupValues[1]
private operator fun MatchResult.component2() = groupValues[2]

/** The days that the words from `i` on stand for, and how many words those are. */
private fun dates(words: List<String>, i: Int, today: LocalDate): Pair<Int, GameFilter>? {
    val word = words[i]
    val next = words.getOrNull(i + 1).orEmpty()
    fun year(text: String) = text.toIntOrNull()?.takeIf { text.length == 4 && it in FIRST_YEAR..today.year }
    fun month(of: YearMonth) = days(of.atDay(1), of.atEndOfMonth())
    fun day(year: Int, month: Int, day: Int) = try { LocalDate.of(year, month, day) } catch (_: DateTimeException) { null }
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    when (word) {
        "today" -> return 1 to days(today, today)
        "yesterday" -> return 1 to today.minusDays(1).let { days(it, it) }
        "this" -> when (next) {
            "week" -> return 2 to days(monday, today)
            "month" -> return 2 to days(today.withDayOfMonth(1), today)
            "year" -> return 2 to days(today.withDayOfYear(1), today)
        }
        "last", "past" -> when (next) {
            "week" -> return 2 to days(monday.minusWeeks(1), monday.minusDays(1))
            "month" -> return 2 to month(YearMonth.from(today).minusMonths(1))
            "year" -> return 2 to days(LocalDate.of(today.year - 1, 1, 1), LocalDate.of(today.year - 1, 12, 31))
            else -> next.toLongOrNull()?.takeIf { it in 1..999 }?.let { count -> when (words.getOrNull(i + 2)) {
                "days", "day" -> return 3 to days(today.minusDays(count - 1), today)
                "weeks", "week" -> return 3 to days(today.minusWeeks(count).plusDays(1), today)
                "months", "month" -> return 3 to days(today.minusMonths(count).plusDays(1), today)
                "years", "year" -> return 3 to days(today.minusYears(count).plusDays(1), today)
            } }
        }
        "since", "after" -> dates(words, i + 1, today, words.size)?.let { (count, filter) -> return count + 1 to days(filter.from, null) }
        "before", "until" -> dates(words, i + 1, today, words.size)?.let { (count, filter) ->
            return count + 1 to days(null, if (word == "before") filter.from?.minusDays(1) else filter.to) }
    }
    DAY.matchEntire(word)?.let { match -> val (y, m, d) = match.destructured; return day(y.toInt(), m.toInt(), d.toInt())?.let { 1 to days(it, it) } }
    MONTH.matchEntire(word)?.let { match -> val (y, m) = match.destructured; return if (year(y) != null && m.toInt() in 1..12) 1 to month(YearMonth.of(y.toInt(), m.toInt())) else null }
    // "March", "March 2025", "14 March", "March 14 2025": without a year, the last there was.
    val dayFirst = word.toIntOrNull()?.takeIf { it in 1..31 && monthOf(next) != null }
    val named = monthOf(if (dayFirst != null) next else word)
    if (named != null) {
        var used = if (dayFirst != null) 2 else 1
        val inMonth = dayFirst ?: words.getOrNull(i + 1)?.toIntOrNull()?.takeIf { it in 1..31 }?.also { used++ }
        val ofYear = words.getOrNull(i + used)?.let(::year)?.also { used++ }
        val at = YearMonth.of(ofYear ?: today.year, named).let { if (ofYear == null && it > YearMonth.from(today)) it.minusYears(1) else it }
        if (inMonth == null) return used to month(at)
        return day(at.year, named, inMonth)?.let { if (ofYear == null && it > today) it.minusYears(1) else it }?.let { used to days(it, it) }
    }
    return year(word)?.let { 1 to days(LocalDate.of(it, 1, 1), LocalDate.of(it, 12, 31)) }
}

private fun dates(words: List<String>, i: Int, today: LocalDate, size: Int) = if (i < size) dates(words, i, today) else null
