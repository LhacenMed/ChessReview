package com.lhacenmed.chessreview.platform.chesscom

import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.Tree
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.pgn
import com.lhacenmed.chessreview.chess.play
import com.lhacenmed.chessreview.chess.squareName
import com.lhacenmed.chessreview.games.About
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.Player
import com.lhacenmed.chessreview.look.Look
import com.lhacenmed.chessreview.platform.Artwork
import com.lhacenmed.chessreview.platform.Platform
import com.lhacenmed.chessreview.platform.PlatformError
import com.lhacenmed.chessreview.platform.Web
import java.net.URLEncoder
import org.json.JSONObject

private const val API = "https://api.chess.com/pub"
private const val SITE = "https://www.chess.com"
private const val SERVICE = "$SITE/service"
private const val THEMES = "$SITE/rpc/chesscom.themes.v2.ThemesService"
private val GAME_LINK = Regex("""chess\.com/(?:analysis/)?(?:game/)?(live|computer)/(?:game/)?(\d+)""") // games against people, and against bots
private val CASTLED = mapOf("e1h1" to "e1g1", "e1a1" to "e1c1", "e8h8" to "e8g8", "e8a8" to "e8c8") // games against bots castle as the king taking its rook
private const val TCN = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?{~}(^)[_]@#$,./&-*++="
private val PAGE_PARTS = listOf("profileOverview", "accolades", "stats", "friends") // what is kept of a player's page

/** Chess.com, by its public API, and by what its site uses where that has nothing. No sign-in. */
object ChessCom : Platform {
    override val id = "chesscom"
    override val name = "Chess.com"
    private val web = Web(name)

    override fun player(username: String): Player {
        val json = web.get("$API/player/${encode(username)}") ?: throw PlatformError("There is no player called $username on $name")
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

    /** Not from the public API, which has neither, but from what the site shows over a player's name: it
     *  may go away. */
    override fun member(player: Player): Player {
        return player.member(web.get("$SITE/callback/user/popup/${encode(player.username)}") ?: return player)
    }

    /** Like [member] it is the site's own, not the public API's. Has no "friends" if that could not be found out, and null there
     *  if the player hides them. */
    override fun page(username: String, before: JSONObject): JSONObject {
        val page = JSONObject(web.ask("$SERVICE/profile-gateway/chesscom.profile_gateway.v1.ProfileGatewayService/GetProfilePageByUsername",
            JSONObject().put("username", username)) ?: return before)
        val now = JSONObject()
        for (part in PAGE_PARTS) page.opt(part)?.let { now.put(part, it) }
        runCatching {
            val shown = "friendsAreVisible: true" in web.ask("$SITE/member/${encode(username)}").orEmpty()
            now.put("friends", if (!shown) JSONObject.NULL else JSONObject(web.ask("$SERVICE/friends-search/idl/chesscom.friends_search.v2.FriendsSearchService/GetFriendsCount",
                JSONObject().put("uuid", page.id()!!))!!).getInt("friendCount"))
        }
        for (part in PAGE_PARTS) if (!now.has(part)) before.opt(part)?.let { now.put(part, it) }
        return now
    }

    override fun about(page: JSONObject): About = readAbout(page)

    override val hasLooks get() = true

    override fun look(username: String, page: JSONObject): Look? {
        val id = page.id() ?: web.get("$SITE/callback/user/popup/${encode(username)}")?.optString("uuid")?.ifEmpty { null } ?: return null
        return web.ask("$THEMES/GetActiveTheme", JSONObject().put("userId", id).put("platform", "PLATFORM_ANDROID").put("boardSize", 200).put("piecesSize", 150))
            ?.let { JSONObject(it).optJSONObject("theme") }?.let(::readLook)
    }

    override fun artwork(): Artwork =
        readArtwork(JSONObject(web.ask("$THEMES/ListAllThemeElements", JSONObject().put("boardSize", 200).put("piecesSize", 150)) ?: throw PlatformError("$name has no list of its boards")))

    override fun months(username: String): List<String> {
        val archives = web.get("$API/player/${encode(username)}/games/archives")?.getJSONArray("archives") ?: return emptyList()
        return (0 until archives.length()).map { archives.getString(it).takeLast(7) }
    }

    override fun games(username: String, month: String): List<Pair<Game, String>> {
        val games = web.get("$API/player/${encode(username)}/games/$month")?.getJSONArray("games") ?: return emptyList()
        return (0 until games.length()).mapNotNull { parseGame(games.getJSONObject(it)) }
    }

    /** By the site's own callbacks, as the public API has no games against bots. */
    override fun game(text: String): String? {
        val (kind, id) = GAME_LINK.find(text)?.destructured ?: return null
        val game = (web.get(if (kind == "computer") "$SITE/computer/callback/game/$id" else "$SITE/callback/live/game/$id")
            ?: throw PlatformError("There is no such game on $name")).getJSONObject("game")
        require(game.optString("type") == "chess") { "Only standard chess can be loaded" }
        val told = game.getJSONObject("pgnHeaders")
        val headers = told.keys().asSequence().associateWith { told.get(it).toString() }
        val positions = tcnGame(headers["FEN"] ?: START_FEN, game.getString("moveList"))
        return Tree.of(positions).pgn(headers - setOf("SetUp", "FEN") + ("Link" to "$SITE/game/$kind/$id")) // the start goes back in if it is another
    }

    private fun encode(text: String) = URLEncoder.encode(text.trim().lowercase(), "UTF-8")

    private fun JSONObject.id() = optJSONObject("profileOverview")?.optJSONObject("userView")?.optString("id")?.ifEmpty { null }
}

/** The positions of a game in the site's own short notation, from `start`. */
internal fun tcnGame(start: String, moves: String): List<Explored> =
    tcnMoves(moves).runningFold(explore(start)) { at, uci -> play(at, CASTLED[uci]?.takeIf { uci !in at.legalMoves } ?: uci) }

/** The moves of the site's own short notation, two characters each, as UCI. */
internal fun tcnMoves(moves: String): List<String> = moves.chunked(2).map { pair ->
    val from = TCN.indexOf(pair[0])
    val to = TCN.indexOf(pair[1])
    if (to < 64) return@map squareName(from) + squareName(to)
    // A promotion: which piece, and whether the pawn went straight on or took to the left or right.
    squareName(from) + squareName(from + (if (from < 16) -8 else 8) + (to - 1) % 3 - 1) + "qnrbkp"[(to - 64) / 3]
}
