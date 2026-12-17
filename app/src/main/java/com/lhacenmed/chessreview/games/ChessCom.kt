package com.lhacenmed.chessreview.games

import com.lhacenmed.chessreview.chess.parsePgn
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import org.json.JSONObject

/** A player as Chess.com shows them. country: two letters, null if unknown; membership: "gold", "platinum", "diamond" or
 *  another of its words; flair: the address of the picture they chose to have by their name, flairName: what it is;
 *  joined: in seconds. */
data class Player(val username: String, val avatar: String?, val country: String?, val title: String?, val membership: String? = null, val flair: String? = null,
                  val flairName: String? = null, val name: String? = null, val joined: Long? = null, val followers: Int? = null)

/** Something a player is on Chess.com. id: "staff", "titled", "diamond"...; more: "International Master", "Since Nov 29, 2021". */
data class Badge(val id: String, val name: String, val more: String?)

/** Days in a row with a game. flame: the address of the picture Chess.com has for that many; color: that of its card. */
data class Streak(val days: Int, val flame: String, val color: Int)

/** What a player's page on Chess.com shows. friends: null if they keep those to themselves; puzzles: the tier ("stone") and
 *  the level in it; league: its code ("silver") and its name; ratings: by time class, and "puzzles", in the page's order. */
data class About(val location: String?, val status: String?, val views: Int?, val friends: Int?, val badges: List<Badge>,
                 val streak: Streak?, val puzzles: Pair<String, Int>?, val league: Pair<String, String>?, val ratings: List<Pair<String, Int>>)

/** A finished game, as listed. winner: 'w', 'b', or null for a draw; ending: how, in Chess.com's word ("checkmated").
 *  fen: the final position; chessComAccuracy: Chess.com's own, for games reviewed there. */
data class Game(
    val url: String, val endTime: Long, val timeClass: String, val timeControl: String, val rated: Boolean,
    val white: String, val whiteRating: Int, val black: String, val blackRating: Int,
    val winner: Char?, val ending: String, val fen: String,
    val chessComAccuracy: Pair<Double, Double>? = null,
    val accuracy: Pair<Double, Double>? = null, // this app's, once reviewed
) {
    val result get() = when (winner) { 'w' -> "1-0"; 'b' -> "0-1"; else -> if (ending == UNFINISHED) "*" else "1/2-1/2" }
    /** From a PGN the user had, so not one of the linked player's, and its players need not be on Chess.com. */
    val imported get() = url.startsWith(IMPORTED)
    fun isWhite(username: String) = white.equals(username, ignoreCase = true)
}

const val IMPORTED = "pgn:"
const val UNFINISHED = "unfinished"

// What PGNs say of how a game ended, to Chess.com's words for it.
private val TERMINATIONS = listOf("checkmate" to "checkmated", "resign" to "resigned", "vs insufficient" to "timevsinsufficient", "insufficient" to "insufficient", "time" to "timeout", "abandon" to "abandoned",
    "agreement" to "agreed", "repetition" to "repetition", "stalemate" to "stalemate", "50" to "50move")

/** A game from a PGN, by whoever wrote it: all but the moves can be missing. Throws IllegalArgumentException if it cannot be read. */
internal fun importedGame(pgn: String, now: Long): Game {
    val parsed = parsePgn(pgn)
    require(parsed.positions.size > 1) { "There are no moves in this PGN" }
    val headers = parsed.headers
    val last = parsed.positions.last()
    val result = last.gameOver?.result ?: headers["Result"]?.takeIf { it != "*" } ?: pgn.trim().substringAfterLast(' ')
    val winner = when (result) { "1-0" -> 'w'; "0-1" -> 'b'; else -> null }
    val told = last.gameOver?.reason ?: headers["Termination"].orEmpty().substringAfterLast(" won ") // the name before it can be any word
    val ending = when {
        winner == null && result != "1/2-1/2" -> UNFINISHED
        told.equals("normal", ignoreCase = true) -> if (winner == null) "agreed" else "resigned" // all that is left, as the board doesn't show it
        else -> (TERMINATIONS.firstOrNull { (word) -> told.contains(word, ignoreCase = true) }?.second ?: "lose")
            .let { if (it == "timeout" && winner == null) "timevsinsufficient" else it }
    }
    val control = headers["TimeControl"].orEmpty()
    val (base, more) = control.split('+').map { it.toIntOrNull() }.let { it[0] to (it.getOrNull(1) ?: 0) }
    return Game(
        url = IMPORTED + UUID.nameUUIDFromBytes(pgn.toByteArray()), endTime = now,
        timeClass = when { '/' in control -> "daily"; base == null -> "rapid"; base + 40 * more < 180 -> "bullet"; base + 40 * more < 600 -> "blitz"; else -> "rapid" },
        timeControl = control, rated = false,
        white = headers["White"]?.ifBlank { null } ?: "White", whiteRating = headers["WhiteElo"]?.toIntOrNull() ?: 0,
        black = headers["Black"]?.ifBlank { null } ?: "Black", blackRating = headers["BlackElo"]?.toIntOrNull() ?: 0,
        winner = winner, ending = ending, fen = last.fen,
    )
}

class ChessComError(message: String) : IOException(message)

private const val API = "https://api.chess.com/pub"
private const val ATTEMPTS = 4
private const val SERVICE = "https://www.chess.com/service"
internal val ABOUT = listOf("profileOverview", "accolades", "stats", "friends") // what is kept of a player's page

/** Chess.com's public data: no sign-in, finished games only. It asks for one request at a time, which callers keep to. */
object ChessCom {
    fun player(username: String): Player {
        val json = get("$API/player/${encode(username)}") ?: throw ChessComError("There is no player called $username on Chess.com")
        return Player(
            username = json.optString("url").substringAfterLast('/').ifEmpty { json.getString("username") }, // spelled their way
            avatar = json.optString("avatar").ifEmpty { null },
            country = json.optString("country").substringAfterLast('/').takeIf { it.length == 2 },
            title = json.optString("title").ifEmpty { null },
            name = json.optString("name").ifEmpty { null },
            joined = json.optLong("joined").takeIf { it > 0 },
            followers = json.optInt("followers", -1).takeIf { it >= 0 },
        )
    }

    /** The membership and the flair of a player. Not from the public API, which has neither, but from what the site shows
     *  over a player's name: it may go away. */
    fun member(player: Player): Player {
        return player.member(get("https://www.chess.com/callback/user/popup/${encode(player.username)}") ?: return player)
    }

    /** What the player's page is made from, for [readAbout]. Like [member] it is the site's own, not the public API's. Has no
     *  "friends" if that could not be found out, and null there if the player hides them. */
    fun about(username: String): JSONObject {
        val page = JSONObject(ask("$SERVICE/profile-gateway/chesscom.profile_gateway.v1.ProfileGatewayService/GetProfilePageByUsername",
            JSONObject().put("username", username)) ?: return JSONObject())
        val kept = JSONObject()
        for (part in ABOUT) page.opt(part)?.let { kept.put(part, it) }
        runCatching {
            val shown = "friendsAreVisible: true" in ask("https://www.chess.com/member/${encode(username)}").orEmpty()
            val id = page.getJSONObject("profileOverview").getJSONObject("userView").getString("id")
            kept.put("friends", if (!shown) JSONObject.NULL else JSONObject(ask("$SERVICE/friends-search/idl/chesscom.friends_search.v2.FriendsSearchService/GetFriendsCount",
                JSONObject().put("uuid", id))!!).getInt("friendCount"))
        }
        return kept
    }

    /** The player's id, where [about] does not have it. */
    fun id(username: String): String? = get("https://www.chess.com/callback/user/popup/${encode(username)}")?.optString("uuid")?.ifEmpty { null }

    /** The theme a player has on Chess.com, for [readLook], or null. id: theirs, from [about]. */
    fun look(id: String): JSONObject? = ask("https://www.chess.com/rpc/chesscom.themes.v2.ThemesService/GetActiveTheme",
        JSONObject().put("userId", id).put("platform", "PLATFORM_ANDROID").put("boardSize", 200).put("piecesSize", 150))?.let { JSONObject(it).optJSONObject("theme") }

    /** All boards and pieces there are, or null. */
    fun looks(): JSONObject? = ask("https://www.chess.com/rpc/chesscom.themes.v2.ThemesService/ListAllThemeElements",
        JSONObject().put("boardSize", 200).put("piecesSize", 150))?.let(::JSONObject)

    fun load(url: String, to: File) {
        to.parentFile!!.mkdirs()
        val connection = URL(url).openConnection().apply { connectTimeout = 15_000; readTimeout = 30_000 }
        connection.getInputStream().use { from -> to.outputStream().use(from::copyTo) }
    }

    /** The months the player has games in, as "2026/11", oldest first. */
    fun months(username: String): List<String> {
        val archives = get("$API/player/${encode(username)}/games/archives")?.getJSONArray("archives") ?: return emptyList()
        return (0 until archives.length()).map { archives.getString(it).takeLast(7) }
    }

    /** A month's games of standard chess, each with its PGN. */
    fun games(username: String, month: String): List<Pair<Game, String>> {
        val games = get("$API/player/${encode(username)}/games/$month")?.getJSONArray("games") ?: return emptyList()
        return (0 until games.length()).mapNotNull { parseGame(games.getJSONObject(it)) }
    }

    private fun encode(text: String) = URLEncoder.encode(text.trim().lowercase(), "UTF-8")

    private fun get(address: String): JSONObject? = ask(address)?.let(::JSONObject)

    /** The answer, or null if there is nothing at `address`. Waits and tries again when asked to slow down. question: sent along. */
    private fun ask(address: String, question: JSONObject? = null): String? {
        for (attempt in 1..ATTEMPTS) {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", "ChessReview-Android")
                if (question != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(question.toString().toByteArray()) }
                }
                when (val code = connection.responseCode) {
                    200 -> return connection.inputStream.bufferedReader().use { it.readText() }
                    404, 410 -> return null
                    429 -> Thread.sleep(attempt * 2_000L)
                    else -> if (attempt == ATTEMPTS || code in 400..499) throw ChessComError("Chess.com answered with an error ($code)")
                }
            } finally {
                connection.disconnect()
            }
        }
        throw ChessComError("Chess.com is busy. Try again in a minute")
    }
}

internal fun Player.member(json: JSONObject): Player {
    val images = json.optJSONObject("flair")?.optJSONObject("images")
    return copy(flairName = json.optJSONObject("flair")?.optString("description")?.ifEmpty { null }, membership = json.optJSONObject("membership")?.optString("code"),
        flair = listOf("webp", "png").firstNotNullOfOrNull { images?.optString(it)?.takeIf { address -> address.startsWith("https://") } })
}

/** Whatever is missing or of another kind is left out: the site may change its page. */
internal fun readAbout(json: JSONObject): About {
    fun JSONObject.at(vararg path: String) = path.fold(this as JSONObject?) { on, name -> on?.optJSONObject(name) }
    fun JSONObject.text(name: String) = if (isNull(name)) null else optString(name).ifBlank { null }
    fun JSONObject.number(name: String) = optInt(name, -1).takeIf { it >= 0 }
    fun JSONObject.all(name: String) = optJSONArray(name)?.let { list -> (0 until list.length()).mapNotNull(list::optJSONObject) }.orEmpty()
    fun JSONObject.word(name: String, prefix: String) = text(name)?.removePrefix(prefix)?.lowercase()

    val top = json.at("profileOverview")
    val profile = top?.at("userProfile")
    val streak = json.at("accolades", "streak", "streak")
    val puzzles = json.at("accolades", "puzzlePath", "puzzlePathUserStats")
    val league = json.at("accolades", "league", "userLeagueStanding")
    return About(
        location = profile?.text("location"), status = profile?.text("bio"), views = top?.number("views"), friends = json.number("friends"),
        badges = top?.all("badges").orEmpty().mapNotNull { Badge(it.word("id", "BADGE_ID_") ?: return@mapNotNull null, it.text("name").orEmpty(), it.text("extra")) },
        streak = streak?.number("currentStreak")?.takeIf { it > 0 }?.let { days ->
            val display = streak.at("display")
            val flame = display?.at("flameIcon")?.text("url")?.takeIf { it.startsWith("https://") }
            val color = display?.text("accoladeBackgroundColor")?.removePrefix("#")?.takeIf { it.length == 6 }?.toIntOrNull(16)
            if (flame == null || color == null) null else Streak(days, flame, color)
        },
        puzzles = puzzles?.word("currentTier", "PUZZLE_TIER_")?.let { tier -> puzzles.number("currentLevel")?.let { tier to it } },
        league = league?.text("leagueCode")?.let { it to (league.text("leagueName") ?: return@let null) },
        // "displayRating" has a number for what was never played as well.
        ratings = json.at("stats")?.all("gamesStatsTile").orEmpty().mapNotNull { tile -> tile.number("rating")?.let { (tile.word("statType", "STAT_TYPE_") ?: return@mapNotNull null) to it } },
    )
}

/** A game of the monthly list, or null for a variant or a game without moves. */
internal fun parseGame(json: JSONObject): Pair<Game, String>? {
    val pgn = json.optString("pgn")
    if (json.optString("rules") != "chess" || "1. " !in pgn) return null
    val white = json.getJSONObject("white")
    val black = json.getJSONObject("black")
    val winner = when ("win") { white.getString("result") -> 'w'; black.getString("result") -> 'b'; else -> null }
    val accuracies = json.optJSONObject("accuracies")
    return Game(
        url = json.getString("url"), endTime = json.getLong("end_time"), timeClass = json.getString("time_class"),
        timeControl = json.optString("time_control"), rated = json.optBoolean("rated"),
        white = white.getString("username"), whiteRating = white.optInt("rating"),
        black = black.getString("username"), blackRating = black.optInt("rating"),
        winner = winner, ending = (if (winner == 'w') black else white).getString("result"), fen = json.optString("fen"),
        chessComAccuracy = accuracies?.let { it.getDouble("white") to it.getDouble("black") },
    ) to pgn
}
