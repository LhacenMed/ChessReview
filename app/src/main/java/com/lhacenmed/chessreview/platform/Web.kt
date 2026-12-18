package com.lhacenmed.chessreview.platform

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/** Something went wrong that the user is to know, in words for them. */
class PlatformError(message: String) : IOException(message)

/** What to tell the user when asking a platform failed. */
fun Exception.told(platform: Platform) = (this as? PlatformError)?.message ?: "No connection to ${platform.name}"

private const val ATTEMPTS = 4

/** Asks a platform. name: what the user knows it as. */
internal class Web(private val name: String) {
    fun get(address: String): JSONObject? = ask(address)?.let(::JSONObject)

    /** The answer, or null if there is nothing at `address`. Waits and tries again when asked to slow down. question: sent along. */
    fun ask(address: String, question: JSONObject? = null): String? {
        for (attempt in 1..ATTEMPTS) {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", "ChessReview-Android")
                if (question != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(question.toString().toByteArray()) }
                }
                when (val code = connection.responseCode) {
                    200 -> return connection.inputStream.bufferedReader().use { it.readText() }
                    404, 410 -> return null
                    429 -> Thread.sleep(attempt * 2_000L)
                    else -> if (attempt == ATTEMPTS || code in 400..499) throw PlatformError("$name answered with an error ($code)")
                }
            } finally {
                connection.disconnect()
            }
        }
        throw PlatformError("$name is busy. Try again in a minute")
    }
}

fun download(url: String, to: File) {
    to.parentFile!!.mkdirs()
    val connection = URL(url).openConnection().apply { connectTimeout = 15_000; readTimeout = 30_000 }
    connection.getInputStream().use { from -> to.outputStream().use(from::copyTo) }
}
