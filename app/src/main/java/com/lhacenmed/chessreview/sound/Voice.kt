package com.lhacenmed.chessreview.sound

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Reads the coach's words aloud with the phone's own voice, started the first time it is asked to. */
class Voice(private val context: Context) {
    private var speech: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    fun say(text: String) {
        if (speech == null) speech = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                speech?.language = Locale.US
                waiting?.let(::say)
            }
        }
        if (ready) speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "coach") else waiting = text
    }

    fun stop() {
        waiting = null
        speech?.stop()
    }

    fun close() {
        speech?.shutdown()
        speech = null
        ready = false
    }
}
