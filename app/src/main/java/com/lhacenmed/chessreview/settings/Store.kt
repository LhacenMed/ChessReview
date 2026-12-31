package com.lhacenmed.chessreview.settings

import android.content.Context
import androidx.core.content.edit
import com.lhacenmed.chessreview.analysis.Capture
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.GameMemory
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.look.Catalogue
import com.lhacenmed.chessreview.look.LOADED
import com.lhacenmed.chessreview.look.Part
import com.lhacenmed.chessreview.platform.PLATFORMS
import com.lhacenmed.chessreview.platform.Platform
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.updateAndGet
import org.json.JSONArray
import org.json.JSONObject

/** How many nodes are searched in each position of a review, and what that is called. */
const val STANDARD = 250_000
val STRENGTHS = listOf(80_000 to "Fast", STANDARD to "Standard", 1_000_000 to "Deep", 3_000_000 to "Maximum")
fun strength(depth: Int) = STRENGTHS.firstOrNull { it.first == depth }?.second ?: "Custom"

data class Settings(
    val bottom: Char, // the colour at the bottom of the phone's board: read from its coordinates, else the user's
    val seconds: Int, // how long to keep thinking about a position; 0: until the next one
    val power: Int = 2, // Stockfish's threads: 1 light, 2 balanced, 0 full (see threadsFor)
    val engineOn: Boolean = true, // off: no analysis until turned back on
    val platform: Platform = PLATFORMS.first(), // of the linked player
    val account: String? = null, // the linked player's name there
    // Looks
    val followLook: Boolean = true, // takes over the linked player's board, pieces, background and sounds
    val lookApplied: String? = null, // the last of those taken over; they are again once they change there
    val mode: String = "system", // "light" or "dark", or as the system is
    // By their ids, see look/Catalogue
    val background: String = Catalogue.DEFAULTS.getValue(Part.BACKGROUND),
    val board: String = Catalogue.DEFAULTS.getValue(Part.BOARD),
    val pieces: String = Catalogue.DEFAULTS.getValue(Part.PIECES),
    val sounds: String = Catalogue.DEFAULTS.getValue(Part.SOUNDS),
    val soundOn: Boolean = true,
    val coordinates: Boolean = true,
    val legalMoves: Boolean = true, // dots where a picked piece can go
    val highlightLastMove: Boolean = true,
    val animation: String = DYNAMIC, // how pieces move, as chess.com names its piece animations: see PIECE_ANIMATIONS
    val expressive: Boolean = false, // Material 3 Expressive springs for pages, transitions and pieces, not the standard ones
    // Game review
    val depth: Int = STANDARD, // nodes searched per position
    val bestArrows: Boolean = true,
    val coachArrows: Boolean = true,
    val keyMoves: String = "both", // whose the linked player's games are reviewed for: "me" or "both"
    val sides: Map<String, Char> = emptyMap(), // by their URL, the other games that are reviewed for one side, 'w' or 'b'
    val badges: Boolean = true, // verdicts on the board
    val evalBar: Boolean = true,
    val evalBeside: Boolean = false, // down the board's side, not across the top
    val autoplay: Boolean = true, // Show plays its line by itself
    val autoplayDelay: Int = 900, // milliseconds between its moves
    val coachImage: String = "", // "" for Levy, see coachPicture
    val coach: Boolean = true, // the coach's picture
    val voice: Boolean = false, // the coach reads aloud
    // Analysis board
    val engineLines: Boolean = true,
    val liveVerdicts: Boolean = true,
    val boardArrow: Boolean = true, // to the best move
    // Play
    val botLevel: Int = 1, // 1 to 25, see LEVELS
    val botTime: String = "", // "15+10", minutes and seconds added a move; "": no timer
    val friendTime: String = "",
    val rotates: Boolean = false, // between two people the board turns to the side to move; else the pieces do, for across a table
    val playEvalBar: Boolean = false, val playThreats: Boolean = false, val playSuggestions: Boolean = false,
    val playFeedback: Boolean = false, val playEngine: Boolean = false, val playHints: Boolean = true, val playTakebacks: Boolean = true,
) {
    /** Whom a game is reviewed for: true for White, false for Black, null for both. */
    fun reviewedSide(game: Game): Boolean? {
        val own = game.sideOf(account)
        return if (own != null) own.takeIf { keyMoves == "me" } else sides[game.url]?.let { it == 'w' }
    }

    operator fun get(part: Part) = when (part) { Part.BOARD -> board; Part.PIECES -> pieces; Part.BACKGROUND -> background; Part.SOUNDS -> sounds }
    fun with(part: Part, id: String) = when (part) {
        Part.BOARD -> copy(board = id); Part.PIECES -> copy(pieces = id); Part.BACKGROUND -> copy(background = id); Part.SOUNDS -> copy(sounds = id)
    }
}

// Where version 1.0.0 had one under another name.
private val RENAMED = mapOf("boards/blue" to "dark_blue", "boards/cornflower" to "blue", "boards/rose" to "pink", "boards/deep_sea" to "sky_and_sea",
    "pieces/porcelain" to "neo", "backgrounds/space" to "cosmos")

private const val KEPT_POSITIONS = 400 // of a game's positions, the latest kept between runs

/** The latest capture and the game memory from before it: what the board shows after a restart. game: the game's
 *  positions through the capture (empty if it is not legal); before: how many of them came before it; scan: what it is kept as,
 *  see Analyses. */
data class Saved(val capture: Capture, val earlier: GameMemory?, val game: List<Explored> = emptyList(), val before: Int = 0, val scan: Long? = null)

/** What the app keeps between runs, in its private files, as state the screen and the capture service share. */
class Store(private val context: Context) {
    private val captureFile = File(context.filesDir, "capture.json")
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val writer = Executors.newSingleThreadExecutor() // files are written in order, off the main thread

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<Settings> = _settings
    val saved: Saved? = runCatching { loadSaved() }.getOrNull()

    init { // what earlier versions had, in another form
        writer.execute { File(context.filesDir, "look").deleteRecursively(); File(context.filesDir, "board-profile.bin").delete() }
    }

    /** Whether the games pasted into version 1.2 and before, which were in the history, are saved analyses now. */
    var importsSaved: Boolean
        get() = prefs.getBoolean("importsSaved", false)
        set(done) = prefs.edit { putBoolean("importsSaved", done) }

    fun changeSettings(change: (Settings) -> Settings) {
        val settings = _settings.updateAndGet(change)
        prefs.edit {
            putString("bottom", settings.bottom.toString()); putInt("thinkSeconds", settings.seconds)
            putInt("power", settings.power); putBoolean("engineOn", settings.engineOn)
            putString("platform", settings.platform.id); putString("account", settings.account); putBoolean("followLook", settings.followLook); putString("lookApplied", settings.lookApplied)
            putString("mode", settings.mode); putString("coachImage", settings.coachImage)
            for (part in Part.entries) putString("look ${part.folder}", settings[part])
            putBoolean("soundOn", settings.soundOn)
            putBoolean("coordinates", settings.coordinates); putBoolean("legalMoves", settings.legalMoves)
            putBoolean("highlightLastMove", settings.highlightLastMove); putString("pieceAnimation", settings.animation); putBoolean("expressive", settings.expressive)
            putInt("depth", settings.depth); putBoolean("bestArrows", settings.bestArrows); putBoolean("coachArrows", settings.coachArrows)
            putString("keyMoves", settings.keyMoves); putStringSet("sides", settings.sides.mapTo(mutableSetOf()) { (url, side) -> "$side$url" }); putBoolean("badges", settings.badges); putBoolean("evalBar", settings.evalBar); putBoolean("evalBeside", settings.evalBeside)
            putBoolean("autoplay", settings.autoplay); putInt("autoplayDelay", settings.autoplayDelay)
            putBoolean("coach", settings.coach); putBoolean("voice", settings.voice)
            putBoolean("engineLines", settings.engineLines); putBoolean("liveVerdicts", settings.liveVerdicts); putBoolean("boardArrow", settings.boardArrow)
            putInt("botLevel", settings.botLevel); putString("botTime", settings.botTime); putString("friendTime", settings.friendTime); putBoolean("rotates", settings.rotates)
            putBoolean("playEvalBar", settings.playEvalBar); putBoolean("playThreats", settings.playThreats); putBoolean("playSuggestions", settings.playSuggestions)
            putBoolean("playFeedback", settings.playFeedback); putBoolean("playEngine", settings.playEngine); putBoolean("playHints", settings.playHints); putBoolean("playTakebacks", settings.playTakebacks)
        }
    }

    private fun loadSettings(): Settings {
        val default = Settings(bottom = 'w', seconds = 30)
        fun text(key: String, default: String) = prefs.getString(key, default)!!
        val ids = Part.entries.associateWith { prefs.getString("look ${it.folder}", null) ?: before(it) }
        return Settings(
            bottom = text("bottom", "w").first(), seconds = prefs.getInt("thinkSeconds", default.seconds),
            power = prefs.getInt("power", default.power),
            engineOn = prefs.getBoolean("engineOn", true), platform = prefs.getString("platform", null).let { id -> PLATFORMS.firstOrNull { it.id == id } } ?: default.platform, account = prefs.getString("account", null),
            followLook = prefs.getBoolean("followLook", true), lookApplied = prefs.getString("lookApplied", null).takeIf { null !in ids.values }, // what is not there is loaded again
            mode = text("mode", if (prefs.getString("theme", null) == "light") "light" else default.mode), // a theme of its own once
            coachImage = text("coachImage", default.coachImage).takeIf { "levy" !in it }.orEmpty(),
            soundOn = prefs.getBoolean("soundOn", prefs.getString("sounds", null) != ""),
            coordinates = prefs.getBoolean("coordinates", true), legalMoves = prefs.getBoolean("legalMoves", true),
            highlightLastMove = prefs.getBoolean("highlightLastMove", true), animation = prefs.getString("pieceAnimation", null) ?: when (prefs.getInt("animation", 200)) { 0 -> "none"; 120 -> "fast"; 350 -> "slow"; else -> DYNAMIC },
            expressive = prefs.getBoolean("expressive", false),
            depth = prefs.getInt("depth", default.depth), bestArrows = prefs.getBoolean("bestArrows", true),
            coachArrows = prefs.getBoolean("coachArrows", true), keyMoves = text("keyMoves", default.keyMoves),
            sides = prefs.getStringSet("sides", null).orEmpty().associate { it.drop(1) to it.first() },
            badges = prefs.getBoolean("badges", true), evalBar = prefs.getBoolean("evalBar", true), evalBeside = prefs.getBoolean("evalBeside", false),
            autoplay = prefs.getBoolean("autoplay", true), autoplayDelay = prefs.getInt("autoplayDelay", default.autoplayDelay),
            coach = prefs.getBoolean("coach", true), voice = prefs.getBoolean("voice", false),
            engineLines = prefs.getBoolean("engineLines", true), liveVerdicts = prefs.getBoolean("liveVerdicts", true),
            boardArrow = prefs.getBoolean("boardArrow", prefs.getBoolean("bestArrows", true)), // they were one setting
            botLevel = prefs.getInt("botLevel", default.botLevel).coerceIn(1, 25), botTime = text("botTime", default.botTime), friendTime = text("friendTime", default.friendTime),
            rotates = prefs.getBoolean("rotates", false), playEvalBar = prefs.getBoolean("playEvalBar", false), playThreats = prefs.getBoolean("playThreats", false),
            playSuggestions = prefs.getBoolean("playSuggestions", false), playFeedback = prefs.getBoolean("playFeedback", false), playEngine = prefs.getBoolean("playEngine", false),
            playHints = prefs.getBoolean("playHints", true), playTakebacks = prefs.getBoolean("playTakebacks", true),
        ).let { ids.entries.fold(it) { settings, (part, id) -> if (id == null) settings else settings.with(part, id) } }
    }

    /** What was chosen for a part in version 1.0.0, if it is still here. */
    private fun before(part: Part): String? {
        val key = when (part) { Part.BOARD -> "boardTheme"; Part.BACKGROUND -> "background"; else -> part.folder }
        val kept = prefs.getString(key, null)?.ifEmpty { null } ?: return Catalogue.DEFAULTS[part]
        val id = kept.substringAfter(':')
        val now = when { // what it loaded itself has its name of today already
            kept.startsWith(LOADED) -> id
            part == Part.BACKGROUND && id == "classic" -> "standard"
            else -> RENAMED["${part.folder}/$id"] ?: id
        }
        return now.takeIf { Catalogue.of(context).item(part, it) != null }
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
            .put("scan", saved.scan ?: JSONObject.NULL)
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
            json.optInt("before", 0), if (json.isNull("scan")) null else json.getLong("scan"))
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

const val DYNAMIC = "dynamic"
const val PLAYFUL = "playful"

/**
 * Chess.com's piece animations, by their names there, with the milliseconds a piece takes: Dynamic adds a trail, ripples
 * and the rest; Playful times each move by its length, 80 to 200 ms, which the board works out (200 keeps its clock in ms).
 */
val PIECE_ANIMATIONS = listOf("none" to 0, "slow" to 500, "medium" to 180, "fast" to 100, DYNAMIC to 180, PLAYFUL to 200)
