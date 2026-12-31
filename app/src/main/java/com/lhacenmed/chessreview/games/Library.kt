package com.lhacenmed.chessreview.games

import android.content.Context
import com.lhacenmed.chessreview.chess.firstGame
import com.lhacenmed.chessreview.chess.parsePgn
import com.lhacenmed.chessreview.look.applyLook
import com.lhacenmed.chessreview.platform.PLATFORMS
import com.lhacenmed.chessreview.platform.Platform
import com.lhacenmed.chessreview.platform.PlatformError
import com.lhacenmed.chessreview.platform.told
import com.lhacenmed.chessreview.review.PositionEval
import com.lhacenmed.chessreview.settings.Store
import java.io.Closeable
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Games read from the phone at a time. */
const val PAGE = 60
private const val VISITED_MONTHS = 2 // of someone else's games: the latest, and the one before for early in a month
private const val CHECK_KEEPS = 5 * 60_000L // milliseconds; how long the platform is not asked again unless the user wants it
private const val PLAYER_KEEPS = 3 * 24 * 3600_000L // milliseconds; pictures and flairs change

/** What the games on the phone say. ratings: the linked player's latest by time class, the last played first. */
data class Standing(val games: Int, val ratings: List<Pair<String, Int>>)

/** Where games can be looked for: the linked player's, or those of someone who is visited. */
interface Games {
    /** Whose they are: how they went is told from their side. */
    val of: String
    suspend fun games(filter: GameFilter, limit: Int): List<Game>
    suspend fun tally(filter: GameFilter): Tally
}

/** Someone else's page, if it could be had, and their games, which are not kept: the latest months first, older ones as they
 *  are asked for. */
class Visit internal constructor(override val of: String, val about: About?, private val platform: Platform, private val months: List<String>, private val db: Database) : Games, Closeable {
    private val loaded = MutableStateFlow(emptySet<String>())
    /** Goes up as games come in. */
    val changes: Flow<Int> = loaded.map { it.size }

    /** The latest month not loaded yet that such games can be of; null if there is none. */
    fun next(filter: GameFilter = GameFilter()): String? = months.lastOrNull { it !in loaded.value && filter.mayHave(it) }

    suspend fun load(month: String) = withContext(Dispatchers.IO) {
        db.saveMonth(month, platform.games(of, month), whole = true)
        loaded.update { it + month }
    }

    override suspend fun games(filter: GameFilter, limit: Int) = withContext(Dispatchers.IO) { db.games(of, filter, limit) }
    override suspend fun tally(filter: GameFilter) = withContext(Dispatchers.IO) { db.tally(of, filter) }
    suspend fun game(url: String): Pair<Game, String>? = withContext(Dispatchers.IO) { db.game(url) }
    override fun close() = db.close()
}

/** How loading games goes. done of total: months. */
data class Sync(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val error: String? = null)

/** The linked player's games and the reviews made of them, kept on the phone. */
class Library(private val context: Context, private val store: Store, private val scope: CoroutineScope) : Games {
    private val db = Database(context)
    private var syncing: Job? = null
    private val platform get() = store.settings.value.platform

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

    /** Links a player and starts loading their games. Throws with the reason if there is no such player. */
    suspend fun link(platform: Platform, username: String) {
        val player = withContext(Dispatchers.IO) { platform.player(username).also { db.savePlayer(it, 0) } }
        store.changeSettings { it.copy(platform = platform, account = player.username) }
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
        players.clear() // the next account may be on another platform
        membersOpen = true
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
                val now = try { platform.page(username, page) } catch (_: Exception) { page } // not to be had: the games are
                db.saveAbout(username, now, last)
                _about.value = platform.about(now)
                follow(username, now)
                val months = platform.months(username)
                val kept = db.wholeMonths()
                val missing = months.filter { it !in kept }.reversed()
                missing.forEachIndexed { i, month ->
                    coroutineContext.ensureActive()
                    _sync.value = Sync(running = true, done = i, total = missing.size)
                    // The newest month may still get games; the ones before it are done.
                    db.saveMonth(month, platform.games(username, month), whole = month != months.last())
                    _changes.update { it + 1 }
                }
                db.saveAbout(username, now, System.currentTimeMillis()) // only now, so that what was cut short goes on next time
                _sync.value = Sync()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _sync.value = if (!asked && last > 0) Sync() else Sync(error = error.told(platform))
            }
        }
    }

    override val of get() = store.settings.value.account.orEmpty()

    override suspend fun tally(filter: GameFilter): Tally = withContext(Dispatchers.IO) { db.tally(of, filter) }

    override suspend fun games(filter: GameFilter, limit: Int): List<Game> = withContext(Dispatchers.IO) {
        db.games(of, filter, limit).also { listed = Triple(filter, limit, it) }
    }

    /** Keeps the first game of a PGN, for its review, out of the player's history. Returns where it is; one of theirs that is
     *  here already is that one. Throws IllegalArgumentException, saying why, if it cannot be read. */
    suspend fun import(text: String): String = withContext(Dispatchers.IO) {
        val linked = PLATFORMS.firstNotNullOfOrNull { platform ->
            try { platform.game(text) } catch (failed: IOException) { throw IllegalArgumentException(failed.told(platform)) }
        }
        val pgn = firstGame(linked ?: text)
        val game = importedGame(pgn, System.currentTimeMillis() / 1000)
        parsePgn(pgn).headers["Link"]?.takeIf { db.game(it) != null }?.let { return@withContext it }
        db.saveGame(game, pgn)
        game.url
    }

    /** The games that were pasted, with their PGNs. */
    suspend fun imported(): List<Pair<Game, String>> = withContext(Dispatchers.IO) { db.imported() }

    fun isLinked(username: String) = username.equals(store.settings.value.account, ignoreCase = true)

    suspend fun standing(): Standing = withContext(Dispatchers.IO) { db.standing(store.settings.value.account.orEmpty()).also { knownStanding = it } }

    suspend fun game(url: String): Pair<Game, String>? = withContext(Dispatchers.IO) { db.game(url) }

    /** How a player's rating changed with `game`, from their game before it in the same time class; null if that is not
     *  known. ask: the opponent's games are asked for, the first time. */
    suspend fun ratingChange(game: Game, white: Boolean, ask: Boolean = true): Int? = withContext(Dispatchers.IO) {
        if (!game.rated) return@withContext null
        val username = if (white) game.white else game.black
        fun rating(of: Game) = if (of.isWhite(username)) of.whiteRating else of.blackRating
        if (username.equals(store.settings.value.account, ignoreCase = true)) return@withContext db.ratedBefore(game, username)?.let { rating(game) - rating(it) }
        db.rivalChange(game.url) ?: if (!ask) null else runCatching {
            // shortcut: looks in the month of the game only, so an opponent's first game of a month has no change
            platform.games(username, Instant.ofEpochSecond(game.endTime).atZone(ZoneOffset.UTC).let { "%d/%02d".format(it.year, it.monthValue) })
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

    /** The player as kept, then as their platform has them now where that was long ago. Nothing if neither is to be had. */
    fun player(username: String): Flow<Player> = flow {
        kept(username)?.let { emit(it) }
        if (upToDate(username) == null) asking.withLock { upToDate(username) ?: ask(username) }?.let { emit(it) }
    }.flowOn(Dispatchers.IO)

    private fun kept(username: String): Player? = knownPlayer(username) ?: db.player(username)?.also { players[username.lowercase()] = it }?.first

    private fun ask(username: String): Player? {
        val now = System.currentTimeMillis()
        val player = try { platform.player(username) } catch (_: Exception) { return null }
        val member = if (!membersOpen) null else try { platform.member(player) }
            catch (_: PlatformError) { membersOpen = false; null } // refused: not asked again until the app starts anew
            catch (_: Exception) { null } // no connection, or an answer of another kind
        return (member ?: player).also {
            db.savePlayer(it, if (member != null) now else 0)
            players[username.lowercase()] = it to now
        }
    }

    /** Someone else's page and latest games, as their platform has them now: shown, not kept. Throws with the reason if
     *  the games cannot be had. */
    suspend fun visit(username: String): Visit = withContext(Dispatchers.IO) {
        val about = try { platform.about(platform.page(username, JSONObject())) } catch (_: Exception) { null } // the games are what matters
        val months = platform.months(username).ifEmpty { platform.player(username); emptyList() } // says so if there is no such player
        Visit(username, about, platform, months, Database(context, null)).also { visit -> // in memory: it goes with the page
            try { repeat(VISITED_MONTHS) { visit.next()?.let { visit.load(it) } } } catch (failed: Throwable) { visit.close(); throw failed }
        }
    }

    /** Keeps a game seen on someone's page, to open and review it as any other. Not one of the linked player's list. */
    suspend fun keep(game: Game, pgn: String) = withContext(Dispatchers.IO) { if (db.game(game.url) == null) db.saveGame(game, pgn) }

    /** The review of a game at this strength, or else its strongest, with the strength it has. */
    suspend fun review(url: String, depth: Int): Pair<Int, List<PositionEval>>? = withContext(Dispatchers.IO) { db.review(url, depth) }

    suspend fun saveReview(url: String, depth: Int, evals: List<PositionEval>, accuracy: Pair<Double, Double>) = withContext(Dispatchers.IO) {
        db.saveReview(url, depth, evals, accuracy)
        _changes.update { it + 1 }
    }

    /** Has the app look as the player has their platform look, if the user wants that. Where that fails it is tried
     *  again, some times now and then at every refresh. */
    private suspend fun follow(username: String, page: JSONObject) {
        if (!platform.hasLooks || !store.settings.value.followLook) return
        for (attempt in 1..3) {
            try {
                val look = platform.look(username, page)
                if (look != null && applyLook(context, store, look)) return
            } catch (_: IOException) {
            } catch (_: JSONException) {}
            delay(attempt * 1_000L)
        }
    }

    /** Turns following the player's look on their platform on, which takes it over at once, or off, which leaves things as they are. */
    fun followLook(on: Boolean) {
        store.changeSettings { it.copy(followLook = on, lookApplied = null) }
        val username = store.settings.value.account ?: return
        if (on) scope.launch(Dispatchers.IO) { follow(username, db.about(username).first) }
    }

    /** Reads what the profile shows first. Last here, as it needs all of the above. */
    val opened: Job = scope.launch(Dispatchers.IO) {
        val username = store.settings.value.account ?: return@launch
        val (page, last) = db.about(username)
        if (last > 0) _about.compareAndSet(null, platform.about(page))
        standing()
        kept(username)
        for (game in games(GameFilter(), PAGE)) kept(if (game.isWhite(username)) game.black else game.white)
    }
}
