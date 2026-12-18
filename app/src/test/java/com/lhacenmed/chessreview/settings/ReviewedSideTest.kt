package com.lhacenmed.chessreview.settings

import com.lhacenmed.chessreview.games.importedGame
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewedSideTest {
    private val game = importedGame("[White \"Ann\"]\n[Black \"Bob\"]\n\n1. e4 e5 1-0", 5)
    private fun settings(account: String?, keyMoves: String, sides: Map<String, Char> = emptyMap()) =
        Settings(bottom = 'w', seconds = 30, account = account, keyMoves = keyMoves, sides = sides)

    @Test fun ownGamesFollowTheSetting() {
        assertEquals(true, settings("ann", "me").reviewedSide(game))
        assertEquals(false, settings("BOB", "me").reviewedSide(game))
        assertEquals(null, settings("bob", "both", mapOf(game.url to 'w')).reviewedSide(game))
    }

    @Test fun otherGamesHaveTheirOwn() {
        for (account in listOf(null, "carl")) {
            assertEquals(null, settings(account, "me").reviewedSide(game))
            assertEquals(false, settings(account, "me", mapOf(game.url to 'b')).reviewedSide(game))
            assertEquals(true, settings(account, "both", mapOf(game.url to 'w')).reviewedSide(game))
        }
    }
}
