package com.lhacenmed.chessreview.look

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CatalogueTest {
    private val assets = File("src/main/assets/looks")
    private val catalogue = Catalogue(JSONObject(File(assets, "catalogue.json").readText()))
    private fun all(part: Part) = catalogue.groups.getValue(part).flatMap { it.items }

    @Test fun `everything has its file, and every file is something's`() {
        assertEquals(listOf(37, 40, 28, 14), Part.entries.map { all(it).size })
        val pictures = all(Part.BOARD).filter { it.about.has("picture") }.map { "boards/${it.id}.webp" } + all(Part.PIECES).map { "pieces/${it.id}.webp" } +
            all(Part.BACKGROUND).filter { it.id != "standard" }.map { "backgrounds/${it.id}.webp" }
        val sounds = all(Part.SOUNDS).flatMap { set -> set.about.getJSONArray("files").let { files -> assertEquals(SOUND_FILES.size, files.length()); List(files.length()) { "sounds/${files.getString(it)}.ogg" } } }
        val there = assets.walk().filter { it.isFile }.map { it.relativeTo(assets).path }.toSet()
        assertEquals((pictures + sounds + "sounds/brilliant.ogg" + "catalogue.json").toSortedSet(), there.toSortedSet())
    }

    @Test fun `no file is there twice`() {
        val files = assets.walk().filter { it.isFile }.toList()
        assertEquals(files.size, files.distinctBy { it.readBytes().contentHashCode() }.size)
    }

    @Test fun `themes are made of what there is`() {
        for (theme in catalogue.themes) for ((part, id) in theme.parts) assertTrue("${theme.name}: $id", catalogue.item(part, id) != null)
        for ((part, id) in Catalogue.DEFAULTS) assertTrue(catalogue.item(part, id) != null)
    }

    @Test fun `what is chosen brings the theme called like it, then the others it is in`() {
        assertEquals(mapOf(Part.BOARD to "metal", Part.PIECES to "metal", Part.BACKGROUND to "metal", Part.SOUNDS to "metal"), catalogue.themesWith(Part.BOARD, "metal").single().parts)
        assertEquals("Marble", catalogue.themesWith(Part.SOUNDS, "marble").first().name)
        assertEquals(listOf("Wood", "Wood Angle", "Game Room", "Dark Wood"), catalogue.themesWith(Part.BOARD, "wood").map { it.name })
        assertTrue(catalogue.themesWith(Part.PIECES, "neo").isEmpty() && catalogue.themesWith(Part.BOARD, "tan").isEmpty())
    }
}
