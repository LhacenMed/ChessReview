package com.lhacenmed.chessreview.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.data.LOADED
import com.lhacenmed.chessreview.data.SOUND_FILES
import com.lhacenmed.chessreview.data.Settings
import com.lhacenmed.chessreview.data.loaded
import com.lhacenmed.chessreview.review.Grid
import com.lhacenmed.chessreview.review.fromSquare
import com.lhacenmed.chessreview.review.toSquare
import com.lhacenmed.chessreview.ui.titled
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** CORRECT and WRONG: of a move tried again in a review; START: of a game at its start. The app's own sets have none of them. */
enum class Sound { MOVE, CAPTURE, CHECK, CASTLE, PROMOTE, END, CORRECT, WRONG, START }

/** A set of sounds by the name its setting keeps, in the order of Sound: the app's own files, or ones in a
 *  folder of the assets, or of the phone if it starts with a slash. */
class SoundSet(val id: String, val title: String, private val files: List<Int> = emptyList(), private val folder: String? = null) {
    /** Has the pool load a sound, and gives its number there; null if the set has none. */
    fun load(pool: SoundPool, context: Context, sound: Sound): Int? {
        if (folder == null) return files.getOrNull(sound.ordinal)?.let { pool.load(context, it, 1) }
        val files = if (folder.startsWith("/")) File(folder).list() else context.assets.list(folder)
        val there = files.orEmpty().associateBy { it.substringBeforeLast('.') }
        val file = there[SOUND_FILES[sound.ordinal]] ?: if (sound == Sound.START) return null else there[SOUND_FILES[0]]
        if (folder.startsWith("/")) return pool.load("$folder/$file", 1)
        return context.assets.openFd("$folder/$file").use { pool.load(it, 1) }
    }
}

private val SOUND_SETS = listOf(
    SoundSet("", "Off"),
    SoundSet("wood", "Wood", listOf(R.raw.wood_move, R.raw.wood_capture, R.raw.wood_check, R.raw.wood_castle, R.raw.wood_promote, R.raw.wood_end)),
    SoundSet("piano", "Piano", listOf(R.raw.piano_move, R.raw.piano_capture, R.raw.piano_check, R.raw.piano_move, R.raw.piano_promote, R.raw.piano_end)),
    SoundSet("arcade", "Arcade", listOf(R.raw.arcade_move, R.raw.arcade_capture, R.raw.arcade_check, R.raw.arcade_move, R.raw.arcade_promote, R.raw.arcade_end)),
)

// More sets can be put in assets/extra/sounds (see the README), a folder each, with files of these names for each Sound.
private const val EXTRA = "extra/sounds"

fun soundSets(context: Context): List<SoundSet> = SOUND_SETS + context.assets.list(EXTRA).orEmpty().sorted()
    .filter { context.assets.list("$EXTRA/$it").orEmpty().any { file -> file.startsWith(SOUND_FILES[0]) } }
    .map { SoundSet("extra:$it", titled(it), folder = "$EXTRA/$it") } +
    loaded(context, "sounds").list().orEmpty().sorted().map { SoundSet(LOADED + it, titled(it), folder = loaded(context, "sounds", it).path) }

/**
 * Plays the chosen set's sounds, at once: they are loaded ahead, and while the app is on screen a silent one goes on
 * playing, as the phone's audio falls asleep between sounds and takes a moment to wake. The files are 48 kHz, what phones
 * play at, with nothing before the sound: others would take the slow way through the mixer.
 */
class Sounds(private val context: Context, private val settings: StateFlow<Settings>) {
    private val pool = SoundPool.Builder().setMaxStreams(5).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    val sets get() = soundSets(context)
    private var ready: String? = null // the id of the set in the pool
    private var ids: List<Int?> = emptyList() // the sounds' numbers in the pool
    private var sample: Int? = null // that of the last sound tried out
    private var waiting = 0 // the number of one asked for before it was ready
    private val brilliant = try { context.assets.openFd("$EXTRA/brilliant.wav").use { pool.load(it, 1) } } catch (_: IOException) { null } // it need not be there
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
        val wanted = onScreen && settings.value.sounds.isNotEmpty()
        if (wanted && awake == 0) awake = pool.play(silence, 0f, 0f, 2, -1, 1f) // 2: before the others, which may cut each other off
        else if (!wanted && awake != 0) { pool.stop(awake); awake = 0 }
    }

    /** The set in use: the chosen one, or the app's own if that is not there. */
    fun chosen(): SoundSet = sets.firstOrNull { it.id == settings.value.sounds } ?: SOUND_SETS[1]

    private fun load() {
        val id = settings.value.sounds
        if (id == ready) return
        val wanted = chosen()
        ids.forEach { if (it != null) pool.unload(it) }
        ids = Sound.entries.map { wanted.load(pool, context, it) }
        ready = id
        stayAwake()
    }

    fun play(sound: Sound) {
        load()
        val id = ids[sound.ordinal] ?: return
        if (pool.play(id, 1f, 1f, 1, 0, 1f) == 0) waiting = id
    }

    /** Plays a sound of a set that need not be the chosen one. */
    fun tryOut(set: SoundSet, sound: Sound) {
        sample?.let(pool::unload)
        sample = set.load(pool, context, sound)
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
        if (brilliant != null && settings.value.sounds.isNotEmpty()) pool.play(brilliant, 1f, 1f, 1, 0, 1f)
    }

    private companion object {
        val KINGS = setOf('K', 'k')
        val PAWNS = setOf('P', 'p')
    }
}
