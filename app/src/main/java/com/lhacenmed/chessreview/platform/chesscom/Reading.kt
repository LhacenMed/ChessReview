package com.lhacenmed.chessreview.platform.chesscom

import com.lhacenmed.chessreview.games.About
import com.lhacenmed.chessreview.games.Badge
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.Player
import com.lhacenmed.chessreview.games.Streak
import org.json.JSONObject

// What the answers of the site say, in the app's terms. Its words for endings and time classes are the app's too.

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
        platformAccuracy = accuracies?.let { it.getDouble("white") to it.getDouble("black") },
    ) to pgn
}
