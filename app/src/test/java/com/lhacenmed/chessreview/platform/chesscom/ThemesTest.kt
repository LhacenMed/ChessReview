package com.lhacenmed.chessreview.platform.chesscom

import com.lhacenmed.chessreview.look.Look
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesTest {
    @Test fun `a theme's parts, with what cannot be read left out`() {
        val pieces = listOf("white", "black").flatMap { c -> listOf("Pawn", "Knight", "Bishop", "Rook", "Queen", "King").map { "\"$c$it\": \"https://a/$c$it.png\"" } }
        val look = readLook(JSONObject("""{"background": {"id": "5f-1", "name": "Game Room", "image": {"url": "https://a/room.png"}}, "boardStyle": {"name": "../8-Bit", "image": "https://a/b.png", "coordinateColorLight": "#f3f3f4", "coordinateColorDark": "#6a9b41", "highlightColor": "red"},
            "pieceSet": {"name": "Neo", "images": {${pieces.joinToString()}}}, "soundSet": {"name": "Default", "soundFiles": {"mp3": {"move-self": "https://a/m.mp3", "boom": "https://a/boom.mp3"}}}}"""))
        assertEquals("game_room" to "https://a/room.png", look.background)
        assertEquals("8_bit" to "https://a/b.png", look.board)
        assertEquals(listOf("#f3f3f4", "#6a9b41", "#808080"), listOf("light", "dark", "highlight").map(look.colors!!::getString))
        assertEquals(listOf("neo", 12, "https://a/blackKnight.png"), look.pieces!!.let { listOf(it.first, it.second.size, it.second["bn"]) })
        assertEquals("default" to mapOf("move-self" to "https://a/m.mp3"), look.sounds)
        // A player's own picture has no id, and the same name as everyone else's.
        fun own(url: String) = readLook(JSONObject("""{"background": {"id": "0000-00", "name": "Custom", "image": {"url": "$url"}}}""")).background!!.first
        assertTrue(own("https://a/1.png").startsWith("custom_") && own("https://a/1.png") != own("https://a/2.png"))
        assertEquals("standard" to null, readLook(JSONObject("""{"background": {"name": "Standard", "color": {"hexCode": "#302E2B"}}}""")).background)
        assertEquals(Look(null, null, null, null, null), readLook(JSONObject("""{"background": {"name": "X"}, "boardStyle": {"name": "Y", "image": "http://a"}, "pieceSet": {"name": "Z", "images": {}}, "soundSet": {"name": "!"}}""")))
    }

    @Test fun `new boards and pieces, without those of other games and what cannot be read`() {
        val images = listOf("white", "black").flatMap { c -> listOf("Pawn", "Knight", "Bishop", "Rook", "Queen", "King").map { "\"$c$it\": \"https://a/$c$it.png\"" } }.joinToString()
        val artwork = readArtwork(JSONObject("""{"pieceSets": [{"name": "Neo", "images": {$images}}, {"name": "Blindfold", "images": {$images}}, {"name": "Half", "images": {}}],
            "boardStyles": [{"name": "Green", "image": {"url": "https://a/g.png"}, "highlightColor": "#FFFF33"}, {"name": "Sky", "image": "https://a/s.png", "highlightColor": "#102030FF"}, {"name": "None"}]}"""))
        assertEquals(listOf("Neo"), artwork.sets.map { it.first })
        assertEquals(listOf("https://a/whiteKing.png", "https://a/blackPawn.png"), artwork.sets[0].second.let { listOf(it.first(), it.last()) })
        assertEquals(listOf(listOf("Green", "https://a/g.png", 0xFFFF33), listOf("Sky", "https://a/s.png", 0x102030)), artwork.boards.map { listOf(it.name, it.picture, it.highlight) })
    }
}
