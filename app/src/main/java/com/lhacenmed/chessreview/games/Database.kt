package com.lhacenmed.chessreview.games

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.PvLine
import com.lhacenmed.chessreview.settings.STANDARD
import org.json.JSONArray
import org.json.JSONObject

/** Where the library is kept: one linked player at a time, so nothing in it says which platform it is from. */
internal class Database(context: Context) : SQLiteOpenHelper(context, "library.db", null, 7) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE games (url TEXT PRIMARY KEY, end_time INTEGER NOT NULL, time_class TEXT NOT NULL,
            time_control TEXT NOT NULL, rated INTEGER NOT NULL, white TEXT NOT NULL COLLATE NOCASE, white_rating INTEGER NOT NULL,
            black TEXT NOT NULL COLLATE NOCASE, black_rating INTEGER NOT NULL, winner TEXT, ending TEXT NOT NULL, fen TEXT NOT NULL,
            white_accuracy REAL, black_accuracy REAL, pgn TEXT NOT NULL)""")
        db.execSQL("CREATE INDEX games_by_time ON games (end_time DESC)")
        db.execSQL("CREATE TABLE months (month TEXT PRIMARY KEY)")
        db.execSQL("""CREATE TABLE players (username TEXT PRIMARY KEY COLLATE NOCASE, avatar TEXT, country TEXT, title TEXT, membership TEXT, flair TEXT, asked INTEGER NOT NULL DEFAULT 0,
            flair_name TEXT, name TEXT, joined INTEGER, followers INTEGER)""")
        // Only the engine's findings are kept: verdicts are worked out from them, so better rules reach old reviews.
        createReviews(db)
        createRivalChanges(db)
        createAbout(db)
    }

    /** The linked player's page, and when all there is of them was last looked through. */
    private fun createAbout(db: SQLiteDatabase) = db.execSQL("CREATE TABLE about (username TEXT PRIMARY KEY COLLATE NOCASE, page TEXT NOT NULL, asked INTEGER NOT NULL)")

    /** What games did to the ratings of the linked player's opponents. */
    private fun createRivalChanges(db: SQLiteDatabase) = db.execSQL("CREATE TABLE rival_changes (url TEXT PRIMARY KEY, change INTEGER NOT NULL)")

    /** A review for each strength a game was searched at. depth: its nodes per position. */
    private fun createReviews(db: SQLiteDatabase) = db.execSQL("""CREATE TABLE reviews (url TEXT NOT NULL, depth INTEGER NOT NULL,
        evals TEXT NOT NULL, white_accuracy REAL NOT NULL, black_accuracy REAL NOT NULL, PRIMARY KEY (url, depth))""")

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        if (from < 2) {
            db.execSQL("ALTER TABLE reviews RENAME TO old_reviews") // these did not say how strong they were: standard, most likely
            createReviews(db)
            db.execSQL("INSERT INTO reviews SELECT url, $STANDARD, evals, white_accuracy, black_accuracy FROM old_reviews")
            db.execSQL("DROP TABLE old_reviews")
        }
        if (from < 3) createRivalChanges(db)
        if (from < 4) db.execSQL("DELETE FROM players WHERE country IS NULL") // some were left out: they are asked again
        if (from < 5) for (column in listOf("membership TEXT", "flair TEXT", "asked INTEGER NOT NULL DEFAULT 0")) db.execSQL("ALTER TABLE players ADD COLUMN $column")
        if (from < 6) {
            for (column in listOf("flair_name TEXT", "name TEXT", "joined INTEGER", "followers INTEGER")) db.execSQL("ALTER TABLE players ADD COLUMN $column")
            db.execSQL("UPDATE players SET asked = 0") // for these
        }
        createAbout(db)
    }

    /** All but the games that were imported, which are not the linked player's. */
    fun clear() = writableDatabase.transaction {
        for (table in listOf("months", "players", "rival_changes", "about")) delete(table, null, null)
        for (table in listOf("games", "reviews")) delete(table, "url NOT LIKE '$IMPORTED%'", null)
    }

    fun wholeMonths(): Set<String> = readableDatabase.rawQuery("SELECT month FROM months", null).rows { getString(0) }.toSet()

    fun saveMonth(month: String, games: List<Pair<Game, String>>, whole: Boolean) = writableDatabase.transaction {
        for ((game, pgn) in games) insertGame(game, pgn)
        if (whole) insertWithOnConflict("months", null, ContentValues().apply { put("month", month) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun saveGame(game: Game, pgn: String) = writableDatabase.insertGame(game, pgn)

    private fun SQLiteDatabase.insertGame(game: Game, pgn: String) {
        insertWithOnConflict("games", null, ContentValues().apply {
            put("url", game.url); put("end_time", game.endTime); put("time_class", game.timeClass)
            put("time_control", game.timeControl); put("rated", game.rated)
            put("white", game.white); put("white_rating", game.whiteRating)
            put("black", game.black); put("black_rating", game.blackRating)
            put("winner", game.winner?.toString()); put("ending", game.ending); put("fen", game.fen)
            put("white_accuracy", game.platformAccuracy?.first); put("black_accuracy", game.platformAccuracy?.second)
            put("pgn", pgn)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private val columns = "g.url, g.end_time, g.time_class, g.time_control, g.rated, g.white, g.white_rating, g.black, " +
        "g.black_rating, g.winner, g.ending, g.fen, g.white_accuracy, g.black_accuracy, r.white_accuracy, r.black_accuracy"
    // The strongest review's accuracy: SQLite takes the other columns from the row that has the maximum.
    private val source = "games g LEFT JOIN (SELECT url, white_accuracy, black_accuracy, MAX(depth) FROM reviews GROUP BY url) r ON r.url = g.url"

    private fun Cursor.game() = Game(
        getString(0), getLong(1), getString(2), getString(3), getInt(4) != 0, getString(5), getInt(6), getString(7), getInt(8),
        getString(9)?.firstOrNull(), getString(10), getString(11),
        if (isNull(12)) null else getDouble(12) to getDouble(13), if (isNull(14)) null else getDouble(14) to getDouble(15),
    )

    fun games(username: String, filter: GameFilter, limit: Int): List<Game> {
        // Games of others opened from their profiles are kept here too: the list is the player's own.
        val where = mutableListOf("g.url NOT LIKE '$IMPORTED%'", "(g.white = ? COLLATE NOCASE OR g.black = ? COLLATE NOCASE)")
        val values = mutableListOf(username, username)
        fun add(condition: String, vararg with: String) { where += condition; values += with }
        filter.timeClass?.let { add("g.time_class = ?", it) }
        when (filter.outcome) {
            Outcome.DRAWN -> add("g.winner IS NULL")
            Outcome.WON -> add("((g.winner = 'w' AND g.white = ?) OR (g.winner = 'b' AND g.black = ?))", username, username)
            Outcome.LOST -> add("((g.winner = 'b' AND g.white = ?) OR (g.winner = 'w' AND g.black = ?))", username, username)
            null -> {}
        }
        if (filter.reviewed) add("r.url IS NOT NULL")
        if (filter.opponent.isNotBlank()) {
            val like = "%" + filter.opponent.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            add("(CASE WHEN g.white = ? THEN g.black ELSE g.white END) LIKE ? ESCAPE '\\'", username, like)
        }
        return readableDatabase.rawQuery("SELECT $columns FROM $source WHERE ${where.joinToString(" AND ")} " +
            "ORDER BY g.end_time DESC LIMIT $limit", values.toTypedArray()).rows { game() }
    }

    fun standing(username: String): Standing {
        // SQLite takes the other columns from the row that has the maximum.
        val theirs = "(white = ? COLLATE NOCASE OR black = ? COLLATE NOCASE)"
        val ratings = readableDatabase.rawQuery("SELECT time_class, CASE WHEN white = ? THEN white_rating ELSE black_rating END, MAX(end_time) AS last FROM games WHERE rated = 1 " +
            "AND $theirs GROUP BY time_class ORDER BY last DESC", arrayOf(username, username, username)).rows { getString(0) to getInt(1) }
        val count = readableDatabase.rawQuery("SELECT COUNT(*) FROM games WHERE url NOT LIKE '$IMPORTED%' AND $theirs", arrayOf(username, username)).rows { getInt(0) }.first()
        return Standing(count, ratings)
    }

    fun about(username: String): Pair<JSONObject, Long> = readableDatabase.rawQuery("SELECT page, asked FROM about WHERE username = ?", arrayOf(username))
        .rows { JSONObject(getString(0)) to getLong(1) }.firstOrNull() ?: (JSONObject() to 0L)

    fun saveAbout(username: String, page: JSONObject, asked: Long) {
        writableDatabase.insertWithOnConflict("about", null, ContentValues().apply { put("username", username); put("page", page.toString()); put("asked", asked) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun game(url: String): Pair<Game, String>? =
        readableDatabase.rawQuery("SELECT $columns, g.pgn FROM $source WHERE g.url = ?", arrayOf(url)).rows { game() to getString(16) }.firstOrNull()

    fun imported(): List<Pair<Game, String>> = readableDatabase.rawQuery("SELECT $columns, g.pgn FROM $source WHERE g.url LIKE '$IMPORTED%'", null).rows { game() to getString(16) }

    fun ratedBefore(game: Game, username: String): Game? = readableDatabase.rawQuery("SELECT $columns FROM $source WHERE g.time_class = ? AND g.rated = 1 " +
        "AND g.end_time < ? AND (g.white = ? COLLATE NOCASE OR g.black = ? COLLATE NOCASE) ORDER BY g.end_time DESC LIMIT 1",
        arrayOf(game.timeClass, "${game.endTime}", username, username)).rows { game() }.firstOrNull()

    fun rivalChange(url: String): Int? = readableDatabase.rawQuery("SELECT change FROM rival_changes WHERE url = ?", arrayOf(url)).rows { getInt(0) }.firstOrNull()

    fun saveRivalChange(url: String, change: Int) {
        writableDatabase.insertWithOnConflict("rival_changes", null, ContentValues().apply { put("url", url); put("change", change) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** The player, and when they were asked for. */
    fun player(username: String): Pair<Player, Long>? = readableDatabase.rawQuery("SELECT username, avatar, country, title, membership, flair, asked, flair_name, name, joined, followers FROM players WHERE username = ?",
        arrayOf(username)).rows { Player(getString(0), getString(1), getString(2), getString(3), getString(4), getString(5),
            getString(7), getString(8), if (isNull(9)) null else getLong(9), if (isNull(10)) null else getInt(10)) to getLong(6) }.firstOrNull()

    /** asked: when, in milliseconds; 0 without their membership and flair, to ask again for those. */
    fun savePlayer(player: Player, asked: Long) {
        writableDatabase.insertWithOnConflict("players", null, ContentValues().apply {
            put("username", player.username); put("avatar", player.avatar); put("country", player.country); put("title", player.title)
            put("membership", player.membership); put("flair", player.flair); put("asked", asked)
            put("flair_name", player.flairName); put("name", player.name); put("joined", player.joined); put("followers", player.followers)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun review(url: String, depth: Int): Pair<Int, List<PositionEval>>? =
        readableDatabase.rawQuery("SELECT depth, evals FROM reviews WHERE url = ? ORDER BY depth = $depth DESC, depth DESC LIMIT 1", arrayOf(url))
            .rows { getInt(0) to readEvals(getString(1)) }.firstOrNull()

    fun saveReview(url: String, depth: Int, evals: List<PositionEval>, accuracy: Pair<Double, Double>) {
        writableDatabase.insertWithOnConflict("reviews", null, ContentValues().apply {
            put("url", url); put("depth", depth); put("evals", writeEvals(evals)); put("white_accuracy", accuracy.first); put("black_accuracy", accuracy.second)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
}

private fun <T> Cursor.rows(read: Cursor.() -> T): List<T> = use { buildList { while (moveToNext()) add(read()) } }

private fun SQLiteDatabase.transaction(change: SQLiteDatabase.() -> Unit) {
    beginTransaction()
    try {
        change()
        setTransactionSuccessful()
    } finally {
        endTransaction()
    }
}

/** Each position as [depth, cp, mate or null, [cp, mate or null, moves], ...]. */
internal fun writeEvals(evals: List<PositionEval>): String = JSONArray(evals.map { position ->
    JSONArray().put(position.depth).put(position.eval.cp).put(position.eval.mate).also { json ->
        position.lines.forEach { json.put(JSONArray().put(it.eval.cp).put(it.eval.mate).put(it.moves.joinToString(" "))) }
    }
}).toString()

internal fun readEvals(text: String): List<PositionEval> {
    val json = JSONArray(text)
    fun eval(of: JSONArray, at: Int) = Eval(of.getInt(at), if (of.isNull(at + 1)) null else of.getInt(at + 1))
    return (0 until json.length()).map { i ->
        val position = json.getJSONArray(i)
        PositionEval(eval(position, 1), (3 until position.length()).map { at ->
            position.getJSONArray(at).let { PvLine(eval(it, 0), it.getString(2).split(' ')) }
        }, position.getInt(0))
    }
}
