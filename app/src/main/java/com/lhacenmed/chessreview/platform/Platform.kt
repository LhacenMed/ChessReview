package com.lhacenmed.chessreview.platform

import com.lhacenmed.chessreview.games.About
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.Player
import com.lhacenmed.chessreview.look.Look
import com.lhacenmed.chessreview.platform.chesscom.ChessCom
import org.json.JSONObject

/** A site people play chess on, whose players can be linked. Everything particular to one stays in its own package: here
 *  its data is in the app's own terms. All of it is public, asked for off the main thread and one request at a time, and
 *  fails with an IOException, a [PlatformError] where there is something to tell the user. What has an answer already here
 *  is what not every platform has. */
interface Platform {
    /** Kept with the account: never to be changed. */
    val id: String
    val name: String

    /** Throws a PlatformError if there is no such player. */
    fun player(username: String): Player

    /** The player with what takes a further request: their membership and flair. */
    fun member(player: Player): Player = player

    /** The months the player has games in, as "2026/11", oldest first. */
    fun months(username: String): List<String>

    /** A month's finished games of standard chess, each with its PGN. */
    fun games(username: String, month: String): List<Pair<Game, String>>

    /** What the player's page is made from, to be kept as it is and read by [about]. before: the one kept, for the parts
     *  that are missing this time. */
    fun page(username: String, before: JSONObject): JSONObject = before

    fun about(page: JSONObject): About = About()

    /** Whether players choose a board, pieces, background and sounds there, for [look]. */
    val hasLooks: Boolean get() = false

    /** What the player has chosen, or null if it is not to be had. page: theirs, from [page]. */
    fun look(username: String, page: JSONObject): Look? = null

    /** The boards and pieces it has now, for the board reader to know. */
    fun artwork(): Artwork = Artwork(emptyList(), emptyList())

    /** The PGN of the game of this platform that `text` has a link to, or null if it has none. */
    fun game(text: String): String? = null
}

/** sets: by name, the addresses of the pictures in the order of LETTERS. */
class Artwork(val sets: List<Pair<String, List<String>>>, val boards: List<Board>) {
    /** picture: the address of the empty board; highlight: the colour of the last move. */
    class Board(val name: String, val picture: String, val highlight: Int)
}

/** Those that can be linked. */
val PLATFORMS: List<Platform> = listOf(ChessCom)
