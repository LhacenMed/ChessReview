package com.lhacenmed.chessreview.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutTest {
    @Test fun `what a player's page shows`() {
        val about = readAbout(JSONObject("""{"friends": 8090,
            "profileOverview": {"views": 470376, "userProfile": {"location": "Bay Area, CA", "bio": "Just doin' chess stuff."},
                "badges": [{"id": "BADGE_ID_STAFF", "name": "Chess.com Staff"}, {"id": "BADGE_ID_TWITCH_STREAMER", "name": "Twitch Streamer", "extra": "twitch.tv/a"}, {"name": "?"}]},
            "accolades": {"streak": {"currentStreak": 1240, "streak": {"currentStreak": 1240, "display": {"flameIcon": {"url": "https://a/streak_1000.webp"}, "accoladeBackgroundColor": "#81B64C"}}},
                "puzzlePath": {"puzzlePathUserStats": {"currentTier": "PUZZLE_TIER_STONE", "currentLevel": 7}},
                "league": {"userLeagueStanding": {"leagueName": "Silver", "leagueCode": "silver"}}},
            "stats": {"gamesStatsTile": [{"statType": "STAT_TYPE_BLITZ", "rating": 1912, "displayRating": 1912}, {"statType": "STAT_TYPE_DAILY", "displayRating": 400}]}}"""))
        assertEquals(About("Bay Area, CA", "Just doin' chess stuff.", 470376, 8090,
            listOf(Badge("staff", "Chess.com Staff", null), Badge("twitch_streamer", "Twitch Streamer", "twitch.tv/a")),
            Streak(1240, "https://a/streak_1000.webp", 0x81B64C), "stone" to 7, "silver" to "Silver", listOf("blitz" to 1912)), about)
    }

    @Test fun `what is missing, hidden or of another kind is left out`() {
        val nothing = About(null, null, null, null, emptyList(), null, null, null, emptyList())
        assertEquals(nothing, readAbout(JSONObject("{}")))
        assertEquals(nothing, readAbout(JSONObject("""{"friends": null, "profileOverview": {"userProfile": {"location": "", "bio": null}, "badges": 3},
            "accolades": {"streak": {"streak": {"currentStreak": 0}}, "puzzlePath": {"puzzlePathUserStats": {"currentTier": 2}}, "league": []}, "stats": {}}""")))
    }
}

class LookTest {
    @Test fun `a theme's parts, with what cannot be read left out`() {
        val pieces = listOf("white", "black").flatMap { c -> listOf("Pawn", "Knight", "Bishop", "Rook", "Queen", "King").map { "\"$c$it\": \"https://a/$c$it.png\"" } }
        val look = readLook(JSONObject("""{"background": {"id": "5f-1", "name": "Game Room", "image": {"url": "https://a/room.png"}}, "boardStyle": {"name": "../8-Bit", "image": "https://a/b.png"},
            "pieceSet": {"name": "Neo", "images": {${pieces.joinToString()}}}, "soundSet": {"name": "Default", "soundFiles": {"mp3": {"move-self": "https://a/m.mp3", "boom": "https://a/boom.mp3"}}}}"""))
        assertEquals("game_room" to "https://a/room.png", look.background)
        assertEquals("8_bit" to "https://a/b.png", look.board)
        assertEquals(listOf("neo", 12, "https://a/blackKnight.png"), look.pieces!!.let { listOf(it.first, it.second.size, it.second["bn"]) })
        assertEquals("default" to mapOf("move-self" to "https://a/m.mp3"), look.sounds)
        // A player's own picture has no id, and the same name as everyone else's.
        fun own(url: String) = readLook(JSONObject("""{"background": {"id": "0000-00", "name": "Custom", "image": {"url": "$url"}}}""")).background!!.first
        assertTrue(own("https://a/1.png").startsWith("custom_") && own("https://a/1.png") != own("https://a/2.png"))
        assertEquals("standard" to null, readLook(JSONObject("""{"background": {"name": "Standard", "color": {"hexCode": "#302E2B"}}}""")).background)
        assertEquals(Look(null, null, null, null), readLook(JSONObject("""{"background": {"name": "X"}, "boardStyle": {"name": "Y", "image": "http://a"}, "pieceSet": {"name": "Z", "images": {}}, "soundSet": {"name": "!"}}""")))
    }
}
