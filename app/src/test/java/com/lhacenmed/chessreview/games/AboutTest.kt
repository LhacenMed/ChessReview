package com.lhacenmed.chessreview.games

import com.lhacenmed.chessreview.look.Look
import com.lhacenmed.chessreview.look.readLook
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
