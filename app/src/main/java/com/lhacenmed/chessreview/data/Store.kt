package com.lhacenmed.chessreview.data

import android.content.Context
import androidx.core.content.edit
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

/** How many nodes are searched in each position of a review, and what that is called. */
const val STANDARD = 250_000
val STRENGTHS = listOf(80_000 to "Fast", STANDARD to "Standard", 1_000_000 to "Deep", 3_000_000 to "Maximum")
fun strength(depth: Int) = STRENGTHS.firstOrNull { it.first == depth }?.second ?: "Custom"

data class Settings(
    val bottom: Char, // the colour at the bottom of the phone's board: read from its coordinates, else the user's
    val seconds: Int, // how long to keep thinking about a position; 0: until the next one
    val learnNext: Boolean, // the next tap of the floating button learns the board instead of reading a position
    val power: Int = 2, // Stockfish's threads: 1 light, 2 balanced, 0 full (see threadsFor)
    val engineOn: Boolean = true, // off: no analysis until turned back on
    val account: String? = null, // the linked Chess.com player
    // Looks; what is not set is as on Chess.com
    val followLook: Boolean = true, // takes over the linked player's board, pieces, background and sounds from Chess.com
    val lookApplied: String? = null, // the last of those taken over; they are again once they change there
    val mode: String = "system", // "light" or "dark", or as the system is
    val theme: String = "classic", // the background
    val boardTheme: String = "extra:green", // green where that one is not there
    val pieces: String = "extra:porcelain", // modern where that one is not there
    val coordinates: Boolean = true,
    val legalMoves: Boolean = true, // dots where a picked piece can go
    val highlightLastMove: Boolean = true,
    val animation: Int = 200, // milliseconds a piece takes to its square; 0: at once
    // Sounds
    val sounds: String = "extra:default", // "" for none; wood where the set is not there
    // Game review
    val depth: Int = STANDARD, // nodes searched per position
    val bestArrows: Boolean = true,
    val coachArrows: Boolean = true,
    val keyMoves: String = "both", // whose "Next" stops at: "me", "opponent" or "both"
    val badges: Boolean = true, // verdicts on the board
    val evalBar: Boolean = true,
    val evalBeside: Boolean = false, // down the board's side, not across the top
    val autoplay: Boolean = true, // Show plays its line by itself
    val autoplayDelay: Int = 900, // milliseconds between its moves
    val coachImage: String = "", // see coachPicture
    val coach: Boolean = true, // the coach's picture
    val voice: Boolean = false, // the coach reads aloud
    // Analysis board
    val engineLines: Boolean = true,
    val liveVerdicts: Boolean = true,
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
    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<Settings> = _settings
    val saved: Saved? = runCatching { loadSaved() }.getOrNull()

    fun learned(profile: Profile) {
        _profile.value = profile
        writer.execute { profile.save(profileFile) }
        changeSettings { it.copy(learnNext = false) }
    }

    fun changeSettings(change: (Settings) -> Settings) {
        val settings = _settings.updateAndGet(change)
        prefs.edit {
            putString("bottom", settings.bottom.toString()); putInt("thinkSeconds", settings.seconds)
            putBoolean("learnNext", settings.learnNext); putInt("power", settings.power); putBoolean("engineOn", settings.engineOn)
            putString("account", settings.account); putBoolean("followLook", settings.followLook); putString("lookApplied", settings.lookApplied)
            putString("mode", settings.mode); putString("background", settings.theme); putString("coachImage", settings.coachImage); putString("boardTheme", settings.boardTheme); putString("pieces", settings.pieces)
            putBoolean("coordinates", settings.coordinates); putBoolean("legalMoves", settings.legalMoves)
            putBoolean("highlightLastMove", settings.highlightLastMove); putInt("animation", settings.animation)
            putString("sounds", settings.sounds)
            putInt("depth", settings.depth); putBoolean("bestArrows", settings.bestArrows); putBoolean("coachArrows", settings.coachArrows)
            putString("keyMoves", settings.keyMoves); putBoolean("badges", settings.badges); putBoolean("evalBar", settings.evalBar); putBoolean("evalBeside", settings.evalBeside)
            putBoolean("autoplay", settings.autoplay); putInt("autoplayDelay", settings.autoplayDelay)
            putBoolean("coach", settings.coach); putBoolean("voice", settings.voice)
            putBoolean("engineLines", settings.engineLines); putBoolean("liveVerdicts", settings.liveVerdicts)
        }
    }

    private fun loadSettings(): Settings {
        val default = Settings(bottom = 'w', seconds = 30, learnNext = false)
        fun text(key: String, default: String) = prefs.getString(key, default)!!
        return Settings(
            bottom = text("bottom", "w").first(), seconds = prefs.getInt("thinkSeconds", default.seconds),
            learnNext = prefs.getBoolean("learnNext", false), power = prefs.getInt("power", default.power),
            engineOn = prefs.getBoolean("engineOn", true), account = prefs.getString("account", null),
            followLook = prefs.getBoolean("followLook", true), lookApplied = prefs.getString("lookApplied", null),
            mode = text("mode", if (prefs.getString("theme", null) == "light") "light" else default.mode), // a theme of its own once
            theme = text("background", prefs.getString("theme", null)?.takeIf { it != "dark" && it != "light" } ?: default.theme),
            coachImage = text("coachImage", default.coachImage), boardTheme = text("boardTheme", default.boardTheme), pieces = text("pieces", default.pieces),
            coordinates = prefs.getBoolean("coordinates", true), legalMoves = prefs.getBoolean("legalMoves", true),
            highlightLastMove = prefs.getBoolean("highlightLastMove", true), animation = prefs.getInt("animation", default.animation),
            sounds = text("sounds", default.sounds),
            depth = prefs.getInt("depth", default.depth), bestArrows = prefs.getBoolean("bestArrows", true),
            coachArrows = prefs.getBoolean("coachArrows", true), keyMoves = text("keyMoves", default.keyMoves),
            badges = prefs.getBoolean("badges", true), evalBar = prefs.getBoolean("evalBar", true), evalBeside = prefs.getBoolean("evalBeside", false),
            autoplay = prefs.getBoolean("autoplay", true), autoplayDelay = prefs.getInt("autoplayDelay", default.autoplayDelay),
            coach = prefs.getBoolean("coach", true), voice = prefs.getBoolean("voice", false),
            engineLines = prefs.getBoolean("engineLines", true), liveVerdicts = prefs.getBoolean("liveVerdicts", true),
        )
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
            .put("game", JSONArray(saved.game.takeLast(KEPT_POSITIONS).map(::write)))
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
        val game = (0 until positions.length()).fold(emptyList<Explored>()) { line, i -> line + read(positions.getJSONObject(i), line.lastOrNull()) }
        return Saved(capture, text("earlierBoard")?.let { GameMemory(it, text("earlierLost") ?: "") }, game,
            json.optInt("before", 0))
    }
}

internal fun write(position: Explored): JSONObject = JSONObject().put("fen", position.fen).put("move", position.move ?: JSONObject.NULL)
    .put("san", position.san ?: JSONObject.NULL).put("marked", JSONArray(position.marked.toList()))

/** before: the position it was reached from, if it was by a move. */
internal fun read(json: JSONObject, before: Explored? = null): Explored {
    val marked = json.getJSONArray("marked")
    fun field(key: String) = if (json.isNull(key)) null else json.getString(key)
    return explore(json.getString("fen"), field("move"), field("san"), (0 until marked.length()).map { marked.getInt(it) }.toSet(),
        before.takeUnless { json.isNull("move") })
}
