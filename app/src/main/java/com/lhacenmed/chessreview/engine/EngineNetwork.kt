package com.lhacenmed.chessreview.engine

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Where the engine's network stands on this phone. */
sealed interface NetworkState {
    data object Missing : NetworkState
    /** In bytes; total: 0 while not known. */
    data class Loading(val done: Long, val total: Long) : NetworkState
    data class Failed(val reason: String) : NetworkState
    data object Ready : NetworkState
}

/** The neural network Stockfish judges positions with: nearly all there is to its size, so it is not in the app but loaded
 *  once, as the Stockfish project publishes it. Only data may come this way: Android runs no program an app loads, so
 *  Stockfish itself is in the app. folder: kept for this alone. */
class EngineNetwork(
    private val folder: File, private val scope: CoroutineScope, private val sources: List<String> = SOURCES, private val sha256: String = SHA256,
    private val name: String = "nn-${sha256.take(12)}.nnue", // as Stockfish calls it
) {
    val file = File(folder, name)

    private val _state = MutableStateFlow(if (file.exists()) NetworkState.Ready else NetworkState.Missing)
    val state: StateFlow<NetworkState> = _state
    private var loading: Job? = null

    init {
        // Of a version of Stockfish that is gone.
        folder.listFiles()?.filterNot { it.name.startsWith(name) }?.forEach(File::delete)
    }

    /** Waits until it is there. It is not loaded for that: the user is asked first. */
    suspend fun ready() { state.first { it == NetworkState.Ready } }

    /** Loads it, going on from where it was stopped. */
    fun load() {
        if (_state.value == NetworkState.Ready || loading?.isActive == true) return
        _state.value = NetworkState.Loading(0, 0)
        val stopped = loading
        loading = scope.launch(Dispatchers.IO) {
            stopped?.join() // it may still be writing
            var failure: IOException? = null
            for ((i, source) in sources.withIndex()) {
                val part = File(folder, "$name.$i")
                try {
                    folder.mkdirs()
                    fetch(source, part)
                    unpack(part)
                    folder.listFiles()?.filterNot { it == file }?.forEach(File::delete)
                    _state.value = NetworkState.Ready
                    return@launch
                } catch (error: IOException) { failure = failure ?: error }
            }
            ensureActive()
            _state.value = NetworkState.Failed(if (folder.usableSpace < ROOM) "There is not enough room on the phone: it takes 200 MB while it loads."
                else if (failure is Damaged) "What came was damaged. Try again." else "The download stopped. Check the connection and try again: it goes on from there.")
        }
    }

    /** Stops loading it. What came so far is kept. */
    fun cancel() {
        loading?.cancel()
        _state.compareAndSet(_state.value as? NetworkState.Loading ?: return, NetworkState.Missing)
    }

    private suspend fun fetch(source: String, part: File) {
        val job = currentCoroutineContext()
        job.ensureActive()
        val connection = URL(source).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "ChessReview-Android")
            connection.setRequestProperty("Accept-Encoding", "gzip") // a fifth less, kept as it comes
            if (part.length() > 0) connection.setRequestProperty("Range", "bytes=${part.length()}-")
            val code = connection.responseCode
            if (code == 416) return // there already, whole
            if (code != 200 && code != 206) throw IOException("The server answered $code")
            var done = if (code == 206) part.length() else 0
            val total = connection.contentLengthLong.let { if (it > 0) done + it else 0 }
            var told = 0L
            connection.inputStream.use { from ->
                FileOutputStream(part, code == 206).use { to ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val count = from.read(buffer)
                        job.ensureActive()
                        if (count < 0) break
                        to.write(buffer, 0, count)
                        done += count
                        if (done - told >= TELL_EVERY) { told = done; _state.value = NetworkState.Loading(done, total) }
                    }
                }
            }
            if (done < total) throw IOException("The connection closed early")
        } finally {
            connection.disconnect()
        }
    }

    /** Puts what was loaded in its place, if it is what it has to be; else it is thrown away. */
    private fun unpack(part: File) {
        val whole = File(folder, "$name.whole")
        val digest = MessageDigest.getInstance("SHA-256")
        val packed = part.inputStream().use { it.read() == 0x1f && it.read() == 0x8b }
        try {
            part.inputStream().buffered().let { if (packed) GZIPInputStream(it, 1 shl 16) else it }.use { from ->
                whole.outputStream().use { to ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val count = from.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                        to.write(buffer, 0, count)
                    }
                }
            }
        } catch (error: IOException) {
            if (folder.usableSpace < ROOM) throw error // nothing wrong with it
            part.delete()
            throw Damaged()
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != sha256) { part.delete(); throw Damaged() }
        if (!whole.renameTo(file)) throw IOException("The file could not be put in its place")
    }

    private class Damaged : IOException()

    companion object {
        const val MEGABYTES = 79 // to load
        private const val ROOM = 100_000_000L // bytes; the network takes this much
        private const val TELL_EVERY = 256 * 1024L

        // The one Stockfish 19 is made for, and where its own build takes it from. See scripts/build-stockfish.sh.
        private const val SHA256 = "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2"
        private val SOURCES = listOf("https://tests.stockfishchess.org/api/nn/nn-${SHA256.take(12)}.nnue",
            "https://github.com/official-stockfish/networks/raw/master/nn-${SHA256.take(12)}.nnue")

        /** Maia-2's, for what players of a rating play (see [Maia]): its rapid network as CSSLab published it, its weights
         *  kept at half precision for half the size and widened again when loaded. Made by scripts/maia2-onnx.py. */
        fun maia(folder: File, scope: CoroutineScope) = EngineNetwork(folder, scope, listOf(MAIA_SOURCE), MAIA_SHA256, "maia2-rapid-${MAIA_SHA256.take(12)}.onnx")
        private const val MAIA_SHA256 = "b4d8ce81d84e955bad6d88706d6f344d0ba2e49f1bb8d848a570ed29563c7d99"
        private const val MAIA_SOURCE = "https://github.com/LhacenMed/ChessReview/releases/download/maia2-rapid-1/maia2-rapid-half.onnx"
    }
}
