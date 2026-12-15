package com.brushmaster.app.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Reads characters aloud in Mandarin with the phone's built-in (offline-capable) text-to-speech voice. */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private var hasChinese = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val r = tts.setLanguage(Locale.SIMPLIFIED_CHINESE)
            hasChinese = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            tts.setSpeechRate(0.8f)
            ready = true
        }
    }

    /** @return false when no Chinese voice is available, so the caller can explain how to add one. */
    fun speak(text: String): Boolean {
        if (!ready || !hasChinese) return false
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "brushmaster")
        return true
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
