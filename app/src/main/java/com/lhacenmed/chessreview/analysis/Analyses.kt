package com.lhacenmed.chessreview.analysis

import com.lhacenmed.chessreview.chess.Tree
import com.lhacenmed.chessreview.settings.read
import com.lhacenmed.chessreview.settings.write
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** An analysis board put aside. id: when it was first saved. url: the chess platform game it is of. */
class SavedAnalysis(val id: Long, val title: String, val url: String?, val tree: Tree, val at: Int)

/** The analyses the user saved, a file each in `folder`. */
class Analyses(private val folder: File) {
    private fun file(id: Long) = File(folder, "$id.json")

    suspend fun save(analysis: SavedAnalysis) = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val positions = analysis.tree.nodes.map { write(it.position).put("parent", it.parent) }
        val partial = File(folder, "${analysis.id}.part")
        partial.writeText(JSONObject().put("title", analysis.title).put("url", analysis.url ?: JSONObject.NULL).put("at", analysis.at)
            .put("positions", JSONArray(positions)).toString())
        partial.renameTo(file(analysis.id)) // a crash mid-write leaves the one before it whole
    }

    /** Ids and titles, the latest first. */
    suspend fun all(): List<Pair<Long, String>> = withContext(Dispatchers.IO) {
        folder.listFiles().orEmpty().mapNotNull { file ->
            val id = file.name.removeSuffix(".json").toLongOrNull() ?: return@mapNotNull null
            runCatching { id to JSONObject(file.readText()).getString("title") }.getOrNull()
        }.sortedByDescending { it.first }
    }

    /** Null if it cannot be read. */
    suspend fun open(id: Long): SavedAnalysis? = withContext(Dispatchers.IO) {
        runCatching {
            val json = JSONObject(file(id).readText())
            val positions = json.getJSONArray("positions")
            var tree = Tree.of(listOf(read(positions.getJSONObject(0))))
            for (i in 1 until positions.length()) tree = positions.getJSONObject(i).let { it.getInt("parent").let { parent -> tree.add(parent, read(it, tree[parent])).first } }
            SavedAnalysis(id, json.getString("title"), if (json.isNull("url")) null else json.getString("url"), tree, json.getInt("at"))
        }.getOrNull()
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) { file(id).delete() }
}
