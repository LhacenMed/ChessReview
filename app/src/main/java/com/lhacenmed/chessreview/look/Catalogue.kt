package com.lhacenmed.chessreview.look

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What a look is made of. folder: its name in the catalogue, the assets and the phone's files. */
enum class Part(val title: String, val folder: String) {
    BOARD("Board", "boards"), PIECES("Pieces", "pieces"), BACKGROUND("Background", "backgrounds"), SOUNDS("Sounds", "sounds")
}

/** Something to choose for a part, by the id its setting keeps. about: what else the catalogue says of it. */
class Item(val id: String, val name: String, val about: JSONObject = JSONObject())

class Group(val title: String, val items: List<Item>)

/** Parts that go together, by their ids. One that Chess.com has and the app does not is left out. */
class Theme(val name: String, val parts: Map<Part, String>)

/** Everything that comes with the app to choose from, in the order it is shown: assets/looks, as scripts/build-looks.py makes it. */
class Catalogue(json: JSONObject) {
    val groups: Map<Part, List<Group>> = Part.entries.associateWith { part ->
        json.getJSONArray(part.folder).objects().map { group ->
            Group(group.getString("title"), group.getJSONArray("items").objects().map { Item(slug(it.getString("name"))!!, it.getString("name"), it) })
        }
    }
    val themes: List<Theme> = json.getJSONArray("themes").objects().map { theme ->
        Theme(theme.getString("name"), Part.entries.filter { theme.has(it.folder) }.associateWith { theme.getString(it.folder) })
    }

    fun item(part: Part, id: String): Item? = groups.getValue(part).firstNotNullOfOrNull { group -> group.items.firstOrNull { it.id == id } }

    /** The themes something belongs to, the one called like it first. What is there when nothing was chosen goes with
     *  nearly all of them, and says nothing. */
    fun themesWith(part: Part, id: String): List<Theme> =
        if (part != Part.BOARD && id == DEFAULTS[part]) emptyList()
        else themes.filter { it.parts[part] == id }.sortedBy { it.name != item(part, id)?.name }

    companion object {
        val DEFAULTS = mapOf(Part.BOARD to "green", Part.PIECES to "neo", Part.BACKGROUND to "standard", Part.SOUNDS to "default")
        private var read: Catalogue? = null

        fun of(context: Context): Catalogue =
            read ?: Catalogue(JSONObject(context.assets.open("$LOOKS/catalogue.json").bufferedReader().use { it.readText() })).also { read = it }
    }
}

internal const val LOOKS = "looks"

private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)

/** "Game Room" as "game_room", as files are named; null if nothing is left. */
internal fun slug(name: String) = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { null }

fun titled(name: String) = name.split('_', ' ', '-').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

/** Goes before the name of what was loaded from Chess.com, for a player who uses something the app does not come with. */
const val LOADED = "web:"

/** Where that is kept. */
fun loaded(context: Context, part: Part, name: String = "") = File(context.filesDir, "$LOOKS/${part.folder}/$name")

/** All there is to choose from for a part. */
fun choices(context: Context, part: Part): List<Group> {
    val own = loaded(context, part).list().orEmpty().filterNot { it.endsWith(COLORS) }.sorted()
        .map { Item(LOADED + it, if (it.startsWith("custom_")) "Custom" else titled(it)) }
    return Catalogue.of(context).groups.getValue(part) + listOfNotNull(Group("From your account", own).takeIf { own.isNotEmpty() })
}

internal const val COLORS = ".json" // a loaded board's, next to its picture
