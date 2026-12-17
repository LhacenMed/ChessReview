package com.lhacenmed.chessreview.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.look.Catalogue
import com.lhacenmed.chessreview.look.LOADED
import com.lhacenmed.chessreview.look.LOOKS
import com.lhacenmed.chessreview.look.Part
import com.lhacenmed.chessreview.look.SOUND_FILES
import com.lhacenmed.chessreview.look.loaded
import com.lhacenmed.chessreview.review.Grid
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.settings.Settings
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow

/** CORRECT and WRONG: of a move tried again in a review; START: of a game at its start. */
enum class Sound { MOVE, CAPTURE, CHECK, CASTLE, PROMOTE, END, CORRECT, WRONG, START }

/** Where the sounds of a set are, in the order of Sound: in the assets, or on the phone if it starts with a slash. */
private fun files(context: Context, set: String): List<String?> {
    Catalogue.of(context).item(Part.SOUNDS, set)?.let { item -> return item.about.getJSONArray("files").let { files -> List(files.length()) { "$FOLDER/${files.getString(it)}.ogg" } } }
    val folder = loaded(context, Part.SOUNDS, set.removePrefix(LOADED))
    val there = folder.list().orEmpty().toSet()
    if (SOUND_FILES[0] !in there) return files(context, Catalogue.DEFAULTS.getValue(Part.SOUNDS))
    return SOUND_FILES.mapIndexed { i, file -> if (file in there) "$folder/$file" else if (i == Sound.START.ordinal) null else "$folder/${SOUND_FILES[0]}" }
}

private const val FOLDER = "$LOOKS/sounds"

/**
 * Plays the chosen set's sounds, at once: they are loaded ahead, and while the app is on screen a silent one goes on
 * playing, as the phone's audio falls asleep between sounds and takes a moment to wake. The files are 48 kHz, what phones
 * play at, with nothing before the sound: others would take the slow way through the mixer.
 */
class Sounds(private val context: Context, private val settings: StateFlow<Settings>) {
    private val pool = SoundPool.Builder().setMaxStreams(5).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private var ready: String? = null // the id of the set in the pool
    private var ids: List<Int?> = emptyList() // the sounds' numbers in the pool
    private var sample: Int? = null // that of the last sound tried out
    private var waiting = 0 // the number of one asked for before it was ready
    private val brilliant = load("$FOLDER/brilliant.ogg")
    private val silence = pool.load(context, R.raw.silence, 1)
    private var awake = 0 // the silent one's stream, 0 when it is not playing
    private var onScreen = false

    init {
        pool.setOnLoadCompleteListener { _, id, _ ->
            if (id == silence) stayAwake() else if (id == waiting) { waiting = 0; pool.play(id, 1f, 1f, 1, 0, 1f) }
        }
        load() // ready before the first move
    }

    /** The app came on screen, or left it. */
    fun setVisible(visible: Boolean) {
        onScreen = visible
        stayAwake()
    }

    private fun stayAwake() {
        val wanted = onScreen && settings.value.soundOn
        if (wanted && awake == 0) awake = pool.play(silence, 0f, 0f, 2, -1, 1f) // 2: before the others, which may cut each other off
        else if (!wanted && awake != 0) { pool.stop(awake); awake = 0 }
    }

    private fun load(path: String): Int = if (path.startsWith("/")) pool.load(path, 1) else context.assets.openFd(path).use { pool.load(it, 1) }

    private fun load() {
        val id = settings.value.sounds
        if (id == ready) return
        ids.forEach { if (it != null) pool.unload(it) }
        ids = files(context, id).map { path -> path?.let(::load) }
        ready = id
    }

    fun play(sound: Sound) {
        stayAwake() // it may have been turned on or off
        if (!settings.value.soundOn) return
        load()
        val id = ids[sound.ordinal] ?: return
        if (pool.play(id, 1f, 1f, 1, 0, 1f) == 0) waiting = id
    }

    /** Plays a sound of a set that need not be the chosen one. */
    fun tryOut(set: String, sound: Sound) {
        sample?.let(pool::unload)
        sample = files(context, set)[sound.ordinal]?.let(::load)
        waiting = sample ?: 0
    }

    /** The sound of a game's last move; that of a promotion is heard with it. */
    fun end(last: Explored) {
        if (last.move?.length == 5) play(Sound.PROMOTE)
        play(Sound.END)
    }

    /** The sound of the move that led to `next`. */
    fun move(position: Explored, next: Explored) {
        val uci = next.move ?: return
        if (next.gameOver != null) return end(next)
        val board = Grid(position.fen).at
        val piece = board[fromSquare(uci)]
        play(when {
            next.check -> Sound.CHECK
            uci.length == 5 -> Sound.PROMOTE
            piece in KINGS && abs(fromSquare(uci) - toSquare(uci)) == 2 -> Sound.CASTLE
            board[toSquare(uci)] != null || (piece in PAWNS && fromSquare(uci) % 8 != toSquare(uci) % 8) -> Sound.CAPTURE
            else -> Sound.MOVE
        })
    }

    /** The sound of coming to a place in a line, from either side: that of the move that led there, or of the start.
     *  finished: it is a whole game, whose last move ends it however it was decided. */
    fun step(line: List<Explored>, to: Int, finished: Boolean = false) = when {
        to == 0 -> play(Sound.START)
        finished && to == line.lastIndex -> end(line[to])
        else -> move(line[to - 1], line[to])
    }

    /** Goes over the move's own sound. */
    fun brilliant() {
        if (settings.value.soundOn) pool.play(brilliant, 1f, 1f, 1, 0, 1f)
    }

    private companion object {
        val KINGS = setOf('K', 'k')
        val PAWNS = setOf('P', 'p')
    }
}
