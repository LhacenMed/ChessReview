package com.lhacenmed.chessreview.data

import android.content.Context
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.GameMemory
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.vision.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.updateAndGet
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class Settings(
    val bottom: Char, // the colour at the bottom of the phone's board: read from its coordinates, else the user's
    val seconds: Int, // how long to keep thinking about a position; 0: until the next one
    val learnNext: Boolean, // the next tap of the floating button learns the board instead of reading a position
    val power: Int = 2, // Stockfish's threads: 1 light, 2 balanced, 0 full (see threadsFor)
    val engineOn: Boolean = true, // off: no analysis until turned back on
)

private const val KEPT_POSITIONS = 400 // of a game's positions, the latest kept between runs

/** The latest capture and the game memory from before it: what the board shows after a restart. game: the game's
 *  positions through the capture (empty if it is not legal); before: how many of them came before it. */
data class Saved(val capture: Capture, val earlier: GameMemory?, val game: List<Explored> = emptyList(), val before: Int = 0)

/** What the app keeps between runs, in its private files, as state the screen and the capture service share. */
class Store(context: Context) {
    private val captureFile = File(context.filesDir, "capture.json")
    private val profileFile = File(context.filesDir, "board-profile.bin")
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val writer = Executors.newSingleThreadExecutor() // files are written in order, off the main thread

    private val _profile = MutableStateFlow(runCatching { Profile.load(profileFile) }.getOrNull())
    val profile: StateFlow<Profile?> = _profile
    private val _settings = MutableStateFlow(Settings(
        bottom = prefs.getString("bottom", "w")!!.first(),
        seconds = prefs.getInt("thinkSeconds", 30),
        learnNext = prefs.getBoolean("learnNext", false),
        power = prefs.getInt("power", 2),
        engineOn = prefs.getBoolean("engineOn", true),
    ))
    val settings: StateFlow<Settings> = _settings
    val saved: Saved? = runCatching { loadSaved() }.getOrNull()

    fun learned(profile: Profile) {
        _profile.value = profile
        writer.execute { profile.save(profileFile) }
        changeSettings { it.copy(learnNext = false) }
    }

    fun changeSettings(change: (Settings) -> Settings) {
        val settings = _settings.updateAndGet(change)
        prefs.edit().putString("bottom", settings.bottom.toString()).putInt("thinkSeconds", settings.seconds)
            .putBoolean("learnNext", settings.learnNext).putInt("power", settings.power)
            .putBoolean("engineOn", settings.engineOn).apply()
    }

    fun save(saved: Saved) {
        val json = JSONObject()
            .put("symbols", saved.capture.symbols.joinToString("") { (it ?: '.').toString() })
            .put("highlighted", saved.capture.highlighted.joinToString("") { if (it) "1" else "0" })
            .put("labelsFlipped", saved.capture.labelsFlipped ?: JSONObject.NULL)
            .put("side", saved.capture.side?.toString() ?: JSONObject.NULL)
            .put("castling", saved.capture.castling ?: JSONObject.NULL)
            .put("enPassant", saved.capture.enPassant ?: JSONObject.NULL)
            .put("custom", saved.capture.custom)
            .put("earlierBoard", saved.earlier?.board ?: JSONObject.NULL)
            .put("earlierLost", saved.earlier?.lostCastling ?: JSONObject.NULL)
            .put("game", JSONArray(saved.game.takeLast(KEPT_POSITIONS).map { position ->
                JSONObject().put("fen", position.fen).put("move", position.move ?: JSONObject.NULL)
                    .put("san", position.san ?: JSONObject.NULL).put("marked", JSONArray(position.marked.toList()))
            }))
            .put("before", (saved.before - maxOf(0, saved.game.size - KEPT_POSITIONS)).coerceAtLeast(0))
        writer.execute {
            val partial = File(captureFile.path + ".part")
            partial.writeText(json.toString())
            partial.renameTo(captureFile) // a crash mid-write leaves the previous capture whole
        }
    }

    private fun loadSaved(): Saved? {
        if (!captureFile.exists()) return null
        val json = JSONObject(captureFile.readText())
        fun text(key: String) = if (json.isNull(key)) null else json.getString(key)
        val capture = Capture(
            symbols = json.getString("symbols").map { if (it == '.') null else it },
            highlighted = json.getString("highlighted").map { it == '1' },
            labelsFlipped = if (json.isNull("labelsFlipped")) null else json.getBoolean("labelsFlipped"),
            side = text("side")?.first(),
            castling = text("castling"),
            enPassant = text("enPassant"),
            custom = json.optBoolean("custom", false),
        )
        val positions = json.optJSONArray("game") ?: JSONArray()
        val game = (0 until positions.length()).map { i ->
            val position = positions.getJSONObject(i)
            val marked = position.getJSONArray("marked")
            fun field(key: String) = if (position.isNull(key)) null else position.getString(key)
            explore(position.getString("fen"), field("move"), field("san"), (0 until marked.length()).map { marked.getInt(it) }.toSet())
        }
        return Saved(capture, text("earlierBoard")?.let { GameMemory(it, text("earlierLost") ?: "") }, game,
            json.optInt("before", 0))
    }
}
