package com.lhacenmed.chessreview.games

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.lhacenmed.chessreview.chess.firstGame
import com.lhacenmed.chessreview.chess.parsePgn
import com.lhacenmed.chessreview.look.applyLook
import com.lhacenmed.chessreview.look.readLook
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.review.PvLine
import com.lhacenmed.chessreview.settings.STANDARD
import com.lhacenmed.chessreview.settings.Store
import com.lhacenmed.chessreview.settings.read
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Games read from the phone at a time. */
const val PAGE = 60
private const val CHECK_KEEPS = 5 * 60_000L // milliseconds; how long Chess.com is not asked again unless the user wants it
private const val PLAYER_KEEPS = 3 * 24 * 3600_000L // milliseconds; pictures and flairs change

/** Which games to list. Null or empty: any. */
data class GameFilter(val timeClass: String? = null, val outcome: Outcome? = null, val reviewed: Boolean = false, val opponent: String = "")

enum class Outcome(val title: String) { WON("Won"), LOST("Lost"), DRAWN("Drawn") }

/** What the games on the phone say. ratings: the linked player's latest by time class, the last played first. */
data class Standing(val games: Int, val ratings: List<Pair<String, Int>>)

/** How loading games goes. done of total: months. */
data class Sync(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val error: String? = null)

/** The linked player's games and the reviews made of them, kept on the phone. */
class Library(private val context: Context, private val store: Store, private val scope: CoroutineScope) {
    private val db = Database(context)
    private var syncing: Job? = null

    private val _sync = MutableStateFlow(Sync())
    val sync: StateFlow<Sync> = _sync
    private val _changes = MutableStateFlow(0)
    /** Goes up whenever the games or their reviews change, for lists to read them again. */
    val changes: StateFlow<Int> = _changes

    private val _about = MutableStateFlow<About?>(null)
    /** The linked player's page, as last seen. */
    val about: StateFlow<About?> = _about

    // What was last shown of the games, for showing it again from the first frame on.
    @Volatile private var listed: Triple<GameFilter, Int, List<Game>>? = null
    @Volatile var knownStanding: Standing? = null
        private set

    fun knownGames(filter: GameFilter, limit: Int): List<Game>? = listed?.takeIf { it.first == filter && it.second == limit }?.third

    /** Links a Chess.com player and starts loading their games. Throws with the reason if there is no such player. */
    suspend fun link(username: String) {
        val player = withContext(Dispatchers.IO) { ChessCom.player(username).also { db.savePlayer(it, 0) } }
        store.changeSettings { it.copy(account = player.username) }
        refresh(asked = true)
    }

    /** Forgets the player and their games; the reviews too, as they are of those games. */
    suspend fun unlink() {
        syncing?.cancel()
        syncing?.join()
        withContext(Dispatchers.IO) { db.clear() }
        store.changeSettings { it.copy(account = null, lookApplied = null) }
        _sync.value = Sync()
        _about.value = null
        listed = null
        knownStanding = null
        _changes.update { it + 1 }
    }

    /** Loads what is new: the player's page, then every month not yet kept whole, the latest first, so recent games show at
     *  once. asked: the user wants it now; else it is done only if the last time is a while ago, and fails without a word. */
    fun refresh(asked: Boolean = false) {
        val username = store.settings.value.account ?: return
        if (syncing?.isActive == true) return
        syncing = scope.launch(Dispatchers.IO) {
            val (page, last) = db.about(username)
            if (!asked && System.currentTimeMillis() - last < CHECK_KEEPS) {
                if (store.settings.value.lookApplied == null) follow(username, page) // it failed the last time
                return@launch
            }
            _sync.value = Sync(running = true)
            try {
                val now = try { // parts that are missing this time stay as they were
                    ChessCom.about(username).also { new -> for (part in ABOUT) if (!new.has(part)) page.opt(part)?.let { new.put(part, it) } }
                } catch (_: Exception) { page } // not to be had: the games are
                db.saveAbout(username, now, last)
                _about.value = readAbout(now)
                follow(username, now)
                val months = ChessCom.months(username)
                val kept = db.wholeMonths()
                val missing = months.filter { it !in kept }.reversed()
                missing.forEachIndexed { i, month ->
                    coroutineContext.ensureActive()
                    _sync.value = Sync(running = true, done = i, total = missing.size)
                    // The newest month may still get games; the ones before it are done.
                    db.saveMonth(month, ChessCom.games(username, month), whole = month != months.last())
                    _changes.update { it + 1 }
                }
                db.saveAbout(username, now, System.currentTimeMillis()) // only now, so that what was cut short goes on next time
                _sync.value = Sync()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _sync.value = if (!asked && last > 0) Sync() else Sync(error = (error as? ChessComError)?.message ?: "No connection to Chess.com")
            }
        }
    }

    suspend fun games(filter: GameFilter, limit: Int): List<Game> = withContext(Dispatchers.IO) {
        db.games(store.settings.value.account.orEmpty(), filter, limit).also { listed = Triple(filter, limit, it) }
    }

    /** Keeps the first game of a PGN, like one of the player's own. Returns where it is; one of theirs that is here already is
     *  that one. Throws IllegalArgumentException, saying why, if it cannot be read. */
    suspend fun import(text: String): String = withContext(Dispatchers.IO) {
        val pgn = firstGame(text)
        val game = importedGame(pgn, System.currentTimeMillis() / 1000)
        parsePgn(pgn).headers["Link"]?.takeIf { db.game(it) != null }?.let { return@withContext it }
        db.saveGame(game, pgn)
        _changes.update { it + 1 }
        game.url
    }

    fun isLinked(username: String) = username.equals(store.settings.value.account, ignoreCase = true)

    suspend fun standing(): Standing = withContext(Dispatchers.IO) { db.standing(store.settings.value.account.orEmpty()).also { knownStanding = it } }

    suspend fun game(url: String): Pair<Game, String>? = withContext(Dispatchers.IO) { db.game(url) }

    /** How a player's rating changed with `game`, from their game before it in the same time class; null if that is not
     *  known. ask: the opponent's games are asked from Chess.com, the first time. */
    suspend fun ratingChange(game: Game, white: Boolean, ask: Boolean = true): Int? = withContext(Dispatchers.IO) {
        if (!game.rated) return@withContext null
        val username = if (white) game.white else game.black
        fun rating(of: Game) = if (of.isWhite(username)) of.whiteRating else of.blackRating
        if (username.equals(store.settings.value.account, ignoreCase = true)) return@withContext db.ratedBefore(game)?.let { rating(game) - rating(it) }
        db.rivalChange(game.url) ?: if (!ask) null else runCatching {
            // shortcut: looks in the month of the game only, so an opponent's first game of a month has no change
            ChessCom.games(username, Instant.ofEpochSecond(game.endTime).atZone(ZoneOffset.UTC).let { "%d/%02d".format(it.year, it.monthValue) })
                .map { it.first }.filter { it.rated && it.timeClass == game.timeClass && it.endTime < game.endTime }.maxByOrNull { it.endTime }
                ?.let { rating(game) - rating(it) }?.also { db.saveRivalChange(game.url, it) }
        }.getOrNull()
    }

    private val asking = Mutex() // a list of games asks for many players at once
    private val players = ConcurrentHashMap<String, Pair<Player, Long>>() // and when each was asked for
    private var membersOpen = true

    /** The player if already read, for showing them from the first frame on. */
    fun knownPlayer(username: String): Player? = players[username.lowercase()]?.first

    /** The pictures the profile shows first: the player's own, and those of the latest opponents. */
    fun knownPictures(): List<String> {
        val username = store.settings.value.account ?: return emptyList()
        val shown = listOf(username) + listed?.third.orEmpty().take(8).map { if (it.isWhite(username)) it.black else it.white }
        return shown.mapNotNull(::knownPlayer).flatMap { listOfNotNull(it.avatar, it.flair) } + listOfNotNull(about.value?.streak?.flame)
    }

    private fun upToDate(username: String) = players[username.lowercase()]?.takeIf { System.currentTimeMillis() - it.second < PLAYER_KEEPS }?.first

    /** The player as kept, then as Chess.com has them now where that was long ago. Nothing if neither is to be had. */
    fun player(username: String): Flow<Player> = flow {
        kept(username)?.let { emit(it) }
        if (upToDate(username) == null) asking.withLock { upToDate(username) ?: ask(username) }?.let { emit(it) }
    }.flowOn(Dispatchers.IO)

    private fun kept(username: String): Player? = knownPlayer(username) ?: db.player(username)?.also { players[username.lowercase()] = it }?.first

    private fun ask(username: String): Player? {
        val now = System.currentTimeMillis()
        val player = try { ChessCom.player(username) } catch (_: Exception) { return null }
        val member = if (!membersOpen) null else try { ChessCom.member(player) }
            catch (_: ChessComError) { membersOpen = false; null } // refused: not asked again until the app starts anew
            catch (_: Exception) { null } // no connection, or an answer of another kind
        return (member ?: player).also {
            db.savePlayer(it, if (member != null) now else 0)
            players[username.lowercase()] = it to now
        }
    }

    /** The review of a game at this strength, or else its strongest, with the strength it has. */
    suspend fun review(url: String, depth: Int): Pair<Int, List<PositionEval>>? = withContext(Dispatchers.IO) { db.review(url, depth) }

    suspend fun saveReview(url: String, depth: Int, evals: List<PositionEval>, accuracy: Pair<Double, Double>) = withContext(Dispatchers.IO) {
        db.saveReview(url, depth, evals, accuracy)
        _changes.update { it + 1 }
    }

    /** Has the app look as the player has Chess.com look, if the user wants that. Where that fails it is tried
     *  again, some times now and then at every refresh. */
    private suspend fun follow(username: String, page: JSONObject) {
        if (!store.settings.value.followLook) return
        for (attempt in 1..3) {
            try {
                val id = page.optJSONObject("profileOverview")?.optJSONObject("userView")?.optString("id")?.ifEmpty { null } ?: ChessCom.id(username)
                val look = id?.let(ChessCom::look)
                if (look != null && applyLook(context, store, readLook(look))) return
            } catch (_: IOException) {
            } catch (_: ChessComError) {
            } catch (_: JSONException) {}
            delay(attempt * 1_000L)
        }
    }

    /** Turns following the player's look on Chess.com on, which takes it over at once, or off, which leaves things as they are. */
    fun followLook(on: Boolean) {
        store.changeSettings { it.copy(followLook = on, lookApplied = null) }
        val username = store.settings.value.account ?: return
        if (on) scope.launch(Dispatchers.IO) { follow(username, db.about(username).first) }
    }

    /** Reads what the profile shows first. Last here, as it needs all of the above. */
    val opened: Job = scope.launch(Dispatchers.IO) {
        val username = store.settings.value.account ?: return@launch
        val (page, last) = db.about(username)
        if (last > 0) _about.compareAndSet(null, readAbout(page))
        standing()
        kept(username)
        for (game in games(GameFilter(), PAGE)) if (!game.imported) kept(if (game.isWhite(username)) game.black else game.white)
    }
}

private class Database(context: Context) : SQLiteOpenHelper(context, "library.db", null, 7) {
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

    /** The linked player's page, and when all that Chess.com has of them was last looked through. */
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
            put("white_accuracy", game.chessComAccuracy?.first); put("black_accuracy", game.chessComAccuracy?.second)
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
        val where = mutableListOf("1 = 1")
        val values = mutableListOf<String>()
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
        val ratings = readableDatabase.rawQuery("SELECT time_class, CASE WHEN white = ? THEN white_rating ELSE black_rating END, MAX(end_time) AS last FROM games WHERE rated = 1 " +
            "GROUP BY time_class ORDER BY last DESC", arrayOf(username)).rows { getString(0) to getInt(1) }
        fun count(what: String) = readableDatabase.rawQuery("SELECT COUNT(*) FROM $what", null).rows { getInt(0) }.first()
        return Standing(count("games"), ratings)
    }

    fun about(username: String): Pair<JSONObject, Long> = readableDatabase.rawQuery("SELECT page, asked FROM about WHERE username = ?", arrayOf(username))
        .rows { JSONObject(getString(0)) to getLong(1) }.firstOrNull() ?: (JSONObject() to 0L)

    fun saveAbout(username: String, page: JSONObject, asked: Long) {
        writableDatabase.insertWithOnConflict("about", null, ContentValues().apply { put("username", username); put("page", page.toString()); put("asked", asked) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun game(url: String): Pair<Game, String>? =
        readableDatabase.rawQuery("SELECT $columns, g.pgn FROM $source WHERE g.url = ?", arrayOf(url)).rows { game() to getString(16) }.firstOrNull()

    fun ratedBefore(game: Game): Game? = readableDatabase.rawQuery("SELECT $columns FROM $source WHERE g.time_class = ? AND g.rated = 1 " +
        "AND g.end_time < ? ORDER BY g.end_time DESC LIMIT 1", arrayOf(game.timeClass, "${game.endTime}")).rows { game() }.firstOrNull()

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
