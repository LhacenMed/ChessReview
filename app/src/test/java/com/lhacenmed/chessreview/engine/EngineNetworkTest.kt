package com.lhacenmed.chessreview.engine

import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineNetworkTest {
    private val content = Random(1).nextBytes(700_000)
    private val packed = ByteArrayOutputStream().also { to -> GZIPOutputStream(to).use { it.write(content) } }.toByteArray()
    private val sha256 = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
    private val folder = Files.createTempDirectory("network").toFile()
    private val asked = mutableListOf<String?>() // the ranges

    /** Serves `body`, closing the first connection after `cut` bytes. */
    private fun serve(body: ByteArray, cut: Int = body.size): String {
        val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            var first = true
            while (true) server.accept().use { socket ->
                val range = socket.getInputStream().bufferedReader().lineSequence().takeWhile { it.isNotEmpty() }.firstOrNull { it.startsWith("Range:") }?.substringAfter("bytes=")
                synchronized(asked) { asked += range }
                val from = range?.substringBefore('-')?.toInt() ?: 0
                val to = socket.getOutputStream()
                to.write("HTTP/1.1 ${if (range == null) "200 OK" else "206 Partial Content"}\r\nContent-Length: ${body.size - from}\r\nConnection: close\r\n\r\n".toByteArray())
                to.write(body, from, (if (first) cut else body.size) - from)
                to.flush()
                first = false
            }
        }
        return "http://${server.inetAddress.hostAddress}:${server.localPort}/"
    }

    private fun EngineNetwork.loaded(): NetworkState = runBlocking {
        load()
        withTimeout(20_000) { state.first { it is NetworkState.Ready || it is NetworkState.Failed } }
    }

    private fun network(vararg sources: String) = EngineNetwork(folder, CoroutineScope(Dispatchers.IO), sources.toList(), sha256)

    @Test
    fun goesOnFromWhereItWasCutOff() {
        val network = network(serve(packed, cut = 300_000))
        assertTrue(network.loaded() is NetworkState.Failed)
        assertFalse(network.file.exists())
        assertEquals(NetworkState.Ready, network.loaded())
        assertEquals(listOf(null, "300000-"), asked)
        assertArrayEquals(content, network.file.readBytes())
        assertEquals("nothing else is left", listOf(network.file), folder.listFiles()!!.toList())
        assertEquals("there the next time", NetworkState.Ready, network("http://nowhere.invalid/").state.value)
    }

    @Test
    fun takesTheNextSourceWhenWhatCameIsNotTheNetwork() {
        val network = network(serve(Random(2).nextBytes(1000)), serve(content))
        assertEquals(NetworkState.Ready, network.loaded())
        assertArrayEquals(content, network.file.readBytes())
    }

    @Test
    fun neverKeepsWhatIsNotTheNetwork() {
        val network = network(serve(Random(2).nextBytes(1000)))
        assertTrue(network.loaded() is NetworkState.Failed)
        assertFalse(network.file.exists())
    }
}
