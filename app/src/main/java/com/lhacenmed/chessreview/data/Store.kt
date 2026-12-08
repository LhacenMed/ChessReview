package com.lhacenmed.chessreview.data

import android.content.Context
import com.lhacenmed.chessreview.chess.GameMemory
import com.lhacenmed.chessreview.vision.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.updateAndGet
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class Settings(
    val bottom: Char, // the colour at the bottom of the phone's board: read from its coordinates, else the user's
    val seconds: Int, // think time per position
    val learnNext: Boolean, // the next tap of the floating button learns the board instead of reading a position
)

/** The latest capture and the game memory from before it: what the board shows after a restart. */
data class Saved(val capture: Capture, val earlier: GameMemory?)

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
        seconds = prefs.getInt("seconds", 3),
        learnNext = prefs.getBoolean("learnNext", false),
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
        prefs.edit().putString("bottom", settings.bottom.toString()).putInt("seconds", settings.seconds)
            .putBoolean("learnNext", settings.learnNext).apply()
    }

    fun save(saved: Saved) {
        val json = JSONObject()
            .put("symbols", saved.capture.symbols.joinToString("") { (it ?: '.').toString() })
            .put("highlighted", saved.capture.highlighted.joinToString("") { if (it) "1" else "0" })
            .put("labelsFlipped", saved.capture.labelsFlipped ?: JSONObject.NULL)
            .put("side", saved.capture.side?.toString() ?: JSONObject.NULL)
            .put("castling", saved.capture.castling ?: JSONObject.NULL)
            .put("enPassant", saved.capture.enPassant ?: JSONObject.NULL)
            .put("earlierBoard", saved.earlier?.board ?: JSONObject.NULL)
            .put("earlierLost", saved.earlier?.lostCastling ?: JSONObject.NULL)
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
        )
        return Saved(capture, text("earlierBoard")?.let { GameMemory(it, text("earlierLost") ?: "") })
    }
}
